#!/usr/bin/env python3
"""GymPlayer automated APK build & Firebase Storage release script.

Zero third-party dependencies (Python 3.8+ standard library only).
Supports macOS, Windows, and Ubuntu/Linux.

Firebase Storage layout (matching AppUpdateManager.kt):
  - app_releases/latest.json
  - app_releases/gymplayer-ver<versionCode>.apk
"""

from __future__ import annotations

import argparse
import base64
import datetime as dt
import json
import os
import platform
import re
import shutil
import subprocess
import sys
import tempfile
import urllib.error
import urllib.parse
import urllib.request
from dataclasses import dataclass
from pathlib import Path
from typing import Any, Dict, List, Optional, Sequence, Tuple


RELEASES_DIR = "app_releases"
LATEST_METADATA_PATH = f"{RELEASES_DIR}/latest.json"
APK_NAME_TEMPLATE = "gymplayer-ver{version_code}.apk"
APK_VERSION_REGEX = re.compile(r"^gymplayer-ver(\d+)\.apk$", re.IGNORECASE)

ACTION_NEW_RELEASE = "NEW_RELEASE"
ACTION_OVERWRITE = "OVERWRITE"
ACTION_DOWNGRADE_BLOCKED = "DOWNGRADE_BLOCKED"


class ReleaseError(RuntimeError):
    """User-facing error with actionable troubleshooting guidance."""


@dataclass(frozen=True)
class LocalVersionInfo:
    version_code: int
    version_name: str
    has_release_signing: bool


@dataclass(frozen=True)
class RemoteReleaseInfo:
    version_code: int
    version_name: str
    apk_path: str = ""
    download_url: str = ""
    release_notes: str = ""


@dataclass(frozen=True)
class ReleaseDecision:
    action: str  # NEW_RELEASE | OVERWRITE | DOWNGRADE_BLOCKED
    reason: str
    local_version_code: int
    local_version_name: str
    remote: Optional[RemoteReleaseInfo]


# ---------------------------------------------------------------------------
# Project / Gradle metadata parsing
# ---------------------------------------------------------------------------

def detect_project_root(explicit_root: Optional[str] = None) -> Path:
    """Locate the GymPlayer repository root."""
    if explicit_root:
        root = Path(explicit_root).expanduser().resolve()
        if not (root / "app" / "build.gradle.kts").is_file():
            raise ReleaseError(f"指定的项目目录缺少 app/build.gradle.kts: {root}")
        return root

    script_dir = Path(__file__).resolve().parent
    candidates = [
        script_dir.parent.parent,
        Path.cwd(),
    ]
    for cand in candidates:
        if (cand / "app" / "build.gradle.kts").is_file():
            return cand.resolve()

    raise ReleaseError(
        "无法自动定位项目根目录（未找到 app/build.gradle.kts）。请通过 --project-root 指定。"
    )


def _strip_kotlin_comments(text: str) -> str:
    """Remove // and /* ... */ comments from Kotlin DSL text."""
    text = re.sub(r"/\*.*?\*/", "", text, flags=re.DOTALL)
    text = re.sub(r"//[^\n]*", "", text)
    return text


def parse_gradle_version_info(build_gradle_path: Path) -> LocalVersionInfo:
    """Parse versionCode, versionName, and release signing configuration from app/build.gradle.kts."""
    if not build_gradle_path.is_file():
        raise ReleaseError(f"未找到 Gradle 配置文件: {build_gradle_path}")

    raw = build_gradle_path.read_text(encoding="utf-8")
    cleaned = _strip_kotlin_comments(raw)

    code_match = re.search(r"\bversionCode\s*=?\s*(\d+)\b", cleaned)
    if not code_match:
        raise ReleaseError(f"无法从 {build_gradle_path} 解析 versionCode")
    version_code = int(code_match.group(1))

    name_match = re.search(r'\bversionName\s*=?\s*"([^"]+)"', cleaned)
    if not name_match:
        raise ReleaseError(f"无法从 {build_gradle_path} 解析 versionName")
    version_name = name_match.group(1).strip()

    # Check whether a release signingConfig is configured in app/build.gradle.kts
    has_signing_configs = bool(re.search(r"\bsigningConfigs\s*\{", cleaned))
    has_release_signing_ref = bool(
        re.search(r"\bsigningConfig\s*=\s*signingConfigs\b", cleaned)
    )
    has_release_signing = has_signing_configs and has_release_signing_ref

    return LocalVersionInfo(
        version_code=version_code,
        version_name=version_name,
        has_release_signing=has_release_signing,
    )


def detect_storage_bucket(project_root: Path, explicit_bucket: Optional[str] = None) -> str:
    """Detect Firebase Storage bucket from CLI flag, env var, google-services.json, or .firebaserc."""
    if explicit_bucket and explicit_bucket.strip():
        return _normalize_bucket_name(explicit_bucket)

    env_bucket = os.environ.get("FIREBASE_STORAGE_BUCKET", "").strip()
    if env_bucket:
        return _normalize_bucket_name(env_bucket)

    google_services_path = project_root / "app" / "google-services.json"
    if google_services_path.is_file():
        try:
            data = json.loads(google_services_path.read_text(encoding="utf-8"))
            bucket = data.get("project_info", {}).get("storage_bucket", "").strip()
            if bucket:
                return _normalize_bucket_name(bucket)
            project_id = data.get("project_info", {}).get("project_id", "").strip()
            if project_id:
                return f"{project_id}.firebasestorage.app"
        except (OSError, ValueError) as exc:
            print(f"[警告] 解析 {google_services_path} 失败: {exc}", file=sys.stderr)

    firebaserc_path = project_root / ".firebaserc"
    if firebaserc_path.is_file():
        try:
            data = json.loads(firebaserc_path.read_text(encoding="utf-8"))
            project_id = data.get("projects", {}).get("default", "").strip()
            if project_id:
                return f"{project_id}.firebasestorage.app"
        except (OSError, ValueError) as exc:
            print(f"[警告] 解析 {firebaserc_path} 失败: {exc}", file=sys.stderr)

    raise ReleaseError(
        "无法自动识别 Firebase Storage Bucket。\n"
        "请确保 app/google-services.json 或 .firebaserc 存在，或通过 --bucket / FIREBASE_STORAGE_BUCKET 指定。"
    )


def _normalize_bucket_name(bucket: str) -> str:
    b = bucket.strip()
    if b.startswith("gs://"):
        b = b[5:]
    return b.strip("/")


# ---------------------------------------------------------------------------
# Version comparison & metadata payload
# ---------------------------------------------------------------------------

def build_apk_remote_path(version_code: int) -> str:
    return f"{RELEASES_DIR}/{APK_NAME_TEMPLATE.format(version_code=version_code)}"


def build_latest_metadata_payload(
    version_code: int,
    version_name: str,
    release_notes: str = "",
    download_url: str = "",
) -> Dict[str, Any]:
    """Build latest.json payload matching AppUpdateManager.kt's parseReleaseMetadataJson()."""
    return {
        "versionCode": int(version_code),
        "versionName": str(version_name),
        "apkPath": build_apk_remote_path(version_code),
        "downloadUrl": str(download_url),
        "releaseNotes": str(release_notes),
        "updatedAt": dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
    }


def parse_remote_metadata_json(raw_json: str) -> Optional[RemoteReleaseInfo]:
    """Parse app_releases/latest.json identically to AppUpdateManager.kt."""
    try:
        data = json.loads(raw_json)
    except ValueError:
        return None
    if not isinstance(data, dict):
        return None
    raw_code = data.get("versionCode")
    try:
        version_code = int(raw_code)
    except (TypeError, ValueError):
        return None
    if version_code <= 0:
        return None

    version_name = str(data.get("versionName") or "").strip() or f"v{version_code}"
    apk_path = str(data.get("apkPath") or data.get("fileName") or "").strip()
    download_url = str(data.get("downloadUrl") or "").strip()
    release_notes = str(data.get("releaseNotes") or "").strip()
    return RemoteReleaseInfo(
        version_code=version_code,
        version_name=version_name,
        apk_path=apk_path,
        download_url=download_url,
        release_notes=release_notes,
    )


def decide_release_action(
    local_version_code: int,
    local_version_name: str,
    remote: Optional[RemoteReleaseInfo],
) -> ReleaseDecision:
    """Compare local versionCode against remote versionCode and decide action."""
    if remote is None:
        return ReleaseDecision(
            action=ACTION_NEW_RELEASE,
            reason="云端尚无 app_releases/latest.json，将执行首次发布 / 新版本上传。",
            local_version_code=local_version_code,
            local_version_name=local_version_name,
            remote=None,
        )

    if local_version_code > remote.version_code:
        return ReleaseDecision(
            action=ACTION_NEW_RELEASE,
            reason=(
                f"本地版本 (versionCode={local_version_code}, v{local_version_name}) "
                f"高于云端版本 (versionCode={remote.version_code}, v{remote.version_name})，"
                "将执行【更新替换】。"
            ),
            local_version_code=local_version_code,
            local_version_name=local_version_name,
            remote=remote,
        )

    if local_version_code == remote.version_code:
        name_note = ""
        if local_version_name != remote.version_name:
            name_note = f"（注意：versionName 不同，本地 v{local_version_name} vs 云端 v{remote.version_name}）"
        return ReleaseDecision(
            action=ACTION_OVERWRITE,
            reason=(
                f"本地版本与云端版本相同 (versionCode={local_version_code}){name_note}，"
                "将执行【同版本覆盖】。"
            ),
            local_version_code=local_version_code,
            local_version_name=local_version_name,
            remote=remote,
        )

    return ReleaseDecision(
        action=ACTION_DOWNGRADE_BLOCKED,
        reason=(
            f"本地版本 (versionCode={local_version_code}, v{local_version_name}) "
            f"落后于云端版本 (versionCode={remote.version_code}, v{remote.version_name})！"
            "默认中止发布，防止降级覆盖。"
        ),
        local_version_code=local_version_code,
        local_version_name=local_version_name,
        remote=remote,
    )


# ---------------------------------------------------------------------------
# Environment / Gradle auto-detection & APK build
# ---------------------------------------------------------------------------

def detect_java_home() -> Optional[str]:
    """Auto-detect JAVA_HOME across macOS, Linux, and Windows."""
    existing = os.environ.get("JAVA_HOME", "").strip()
    if existing and _is_valid_java_home(Path(existing)):
        return existing

    system = platform.system().lower()
    candidates: List[Path] = []
    home = Path.home()

    if system == "darwin":
        candidates.extend([
            Path("/Applications/Android Studio.app/Contents/jbr/Contents/Home"),
            home / "Applications/Android Studio.app/Contents/jbr/Contents/Home",
            Path("/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"),
            Path("/usr/local/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"),
        ])
        for cmd in (["/usr/libexec/java_home", "-v", "17"], ["/usr/libexec/java_home"]):
            try:
                out = subprocess.check_output(cmd, stderr=subprocess.DEVNULL, text=True).strip()
                if out:
                    candidates.append(Path(out))
            except (OSError, subprocess.CalledProcessError):
                pass
    elif system == "windows":
        program_files = Path(os.environ.get("ProgramFiles", r"C:\Program Files"))
        local_app_data = Path(os.environ.get("LOCALAPPDATA", str(home / "AppData/Local")))
        candidates.extend([
            program_files / "Android" / "Android Studio" / "jbr",
            local_app_data / "Programs" / "Android Studio" / "jbr",
        ])
        for base in (program_files / "Eclipse Adoptium", program_files / "Java", program_files / "Microsoft"):
            if base.is_dir():
                candidates.extend(sorted(base.glob("jdk-17*"), reverse=True))
                candidates.extend(sorted(base.glob("jdk-*"), reverse=True))
    else:
        candidates.extend([
            Path("/opt/android-studio/jbr"),
            home / "android-studio/jbr",
            Path("/snap/android-studio/current/android-studio/jbr"),
            Path("/usr/local/android-studio/jbr"),
            Path("/usr/lib/jvm/java-17-openjdk-amd64"),
            Path("/usr/lib/jvm/java-17-openjdk-arm64"),
            Path("/usr/lib/jvm/default-java"),
        ])

    for cand in candidates:
        if _is_valid_java_home(cand):
            return str(cand)

    return None


def _is_valid_java_home(path: Path) -> bool:
    exe = "java.exe" if platform.system().lower() == "windows" else "java"
    return (path / "bin" / exe).is_file()


def detect_android_home(project_root: Path) -> Optional[str]:
    """Auto-detect ANDROID_HOME / ANDROID_SDK_ROOT."""
    for env_key in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        val = os.environ.get(env_key, "").strip()
        if val and Path(val).is_dir():
            return val

    # Fallback: read sdk.dir from local.properties (read-only, never modify)
    local_props = project_root / "local.properties"
    if local_props.is_file():
        try:
            for line in local_props.read_text(encoding="utf-8").splitlines():
                line = line.strip()
                if line.startswith("sdk.dir="):
                    sdk_dir = line.split("=", 1)[1].strip()
                    sdk_dir = sdk_dir.replace(r"\:", ":").replace(r"\\", "\\")
                    if sdk_dir and Path(sdk_dir).is_dir():
                        return sdk_dir
        except OSError:
            pass

    system = platform.system().lower()
    home = Path.home()
    candidates: List[Path] = []
    if system == "darwin":
        candidates.append(home / "Library" / "Android" / "sdk")
    elif system == "windows":
        local_app_data = Path(os.environ.get("LOCALAPPDATA", str(home / "AppData/Local")))
        candidates.append(local_app_data / "Android" / "Sdk")
    else:
        candidates.extend([home / "Android" / "Sdk", Path("/opt/android-sdk")])

    for cand in candidates:
        if cand.is_dir():
            return str(cand)
    return None


def _parse_wrapper_gradle_version(project_root: Path) -> Optional[str]:
    props = project_root / "gradle" / "wrapper" / "gradle-wrapper.properties"
    if not props.is_file():
        return None
    try:
        text = props.read_text(encoding="utf-8")
    except OSError:
        return None
    m = re.search(r"gradle-([0-9.]+)-(?:bin|all)\.zip", text)
    return m.group(1) if m else None


def detect_gradle_command(project_root: Path) -> List[str]:
    """Detect runnable Gradle command, handling missing gradle-wrapper.jar gracefully."""
    is_win = platform.system().lower() == "windows"

    env_gradle = os.environ.get("GYMPLAYER_GRADLE_BIN", "").strip()
    if env_gradle and Path(env_gradle).is_file():
        return [env_gradle]

    wrapper_jar = project_root / "gradle" / "wrapper" / "gradle-wrapper.jar"
    wrapper_script = project_root / ("gradlew.bat" if is_win else "gradlew")
    if wrapper_jar.is_file() and wrapper_script.is_file():
        return [str(wrapper_script)]

    # Fallback 1: gradle on PATH
    gradle_on_path = shutil.which("gradle")
    if gradle_on_path:
        return [gradle_on_path]

    # Fallback 2: cached Gradle distribution in ~/.gradle/wrapper/dists
    gradle_user_home = Path(os.environ.get("GRADLE_USER_HOME", str(Path.home() / ".gradle")))
    dists_dir = gradle_user_home / "wrapper" / "dists"
    exe_name = "gradle.bat" if is_win else "gradle"
    preferred_ver = _parse_wrapper_gradle_version(project_root)

    if dists_dir.is_dir():
        found: List[Path] = []
        if preferred_ver:
            for pattern in (
                f"gradle-{preferred_ver}-bin/*/gradle-{preferred_ver}/bin/{exe_name}",
                f"gradle-{preferred_ver}-all/*/gradle-{preferred_ver}/bin/{exe_name}",
            ):
                found.extend(sorted(dists_dir.glob(pattern)))
        if not found:
            found.extend(sorted(dists_dir.glob(f"gradle-*/**/bin/{exe_name}"), reverse=True))
        for cand in found:
            if cand.is_file():
                return [str(cand)]

    raise ReleaseError(
        "未找到可用的 Gradle（gradle/wrapper/gradle-wrapper.jar 缺失，且 PATH 与 ~/.gradle/wrapper/dists 中均无 Gradle）。\n"
        "解决方法（任选其一）：\n"
        "  1. 安装 Gradle 并加入 PATH（例如 macOS: brew install gradle / Ubuntu: sudo apt install gradle）\n"
        "  2. 在 Android Studio 中打开一次本项目，自动缓存 Gradle 分发包\n"
        "  3. 运行 `gradle wrapper` 生成 gradle/wrapper/gradle-wrapper.jar"
    )


def resolve_build_type(requested: str, version_info: LocalVersionInfo) -> Tuple[str, Optional[str]]:
    """Resolve effective build type ('debug' or 'release') and optional warning/notice."""
    req = requested.lower().strip()
    if req == "auto":
        if version_info.has_release_signing:
            return "release", None
        return (
            "debug",
            "未在 app/build.gradle.kts 中检测到 release 签名配置 (signingConfigs)，"
            "自动使用 assembleDebug 构建可安装 APK（如需发布签名 Release 包，请先配置 signingConfigs 或传 --build-type release）。",
        )
    if req == "release":
        if not version_info.has_release_signing:
            return (
                "release",
                "[警告] app/build.gradle.kts 未配置 release signingConfigs，"
                "构建产物 app-release-unsigned.apk 未签名，Android 设备可能无法直接安装！",
            )
        return "release", None
    if req == "debug":
        return "debug", None
    raise ReleaseError(f"不支持的 --build-type 值: {requested}（可选: auto, debug, release）")


def build_apk(project_root: Path, build_type: str) -> Path:
    """Run Gradle assemble<BuildType> and locate the resulting APK."""
    gradle_cmd = detect_gradle_command(project_root)
    task = "assembleRelease" if build_type == "release" else "assembleDebug"
    env = os.environ.copy()

    java_home = detect_java_home()
    if java_home:
        env["JAVA_HOME"] = java_home
        env["PATH"] = str(Path(java_home) / "bin") + os.pathsep + env.get("PATH", "")

    android_home = detect_android_home(project_root)
    if android_home:
        env["ANDROID_HOME"] = android_home
        env["ANDROID_SDK_ROOT"] = android_home

    cmd = gradle_cmd + [f":app:{task}"]
    print(f"[构建] 执行命令: {' '.join(cmd)}")
    if java_home:
        print(f"[构建] JAVA_HOME={java_home}")
    if android_home:
        print(f"[构建] ANDROID_HOME={android_home}")

    result = subprocess.run(cmd, cwd=str(project_root), env=env)
    if result.returncode != 0:
        raise ReleaseError(f"Gradle 构建失败 (exit code {result.returncode})。请检查上方编译日志。")

    return locate_built_apk(project_root, build_type)


def locate_built_apk(project_root: Path, build_type: str) -> Path:
    """Find the built APK under app/build/outputs/apk/<build_type>/."""
    apk_dir = project_root / "app" / "build" / "outputs" / "apk" / build_type
    if not apk_dir.is_dir():
        raise ReleaseError(f"未找到 APK 输出目录: {apk_dir}（请先构建或取消 --skip-build）")

    # 1. Check AGP output-metadata.json if present
    meta_file = apk_dir / "output-metadata.json"
    if meta_file.is_file():
        try:
            meta = json.loads(meta_file.read_text(encoding="utf-8"))
            for elem in meta.get("elements", []):
                out_name = str(elem.get("outputFile") or "").strip()
                if out_name and (apk_dir / out_name).is_file():
                    return apk_dir / out_name
        except (OSError, ValueError):
            pass

    # 2. Prefer signed release APK over unsigned if both exist
    preferred_names = (
        ["app-release.apk", "app-release-unsigned.apk"]
        if build_type == "release"
        else ["app-debug.apk"]
    )
    for name in preferred_names:
        cand = apk_dir / name
        if cand.is_file():
            return cand

    # 3. Fallback to newest .apk in the directory
    apks = sorted(apk_dir.glob("*.apk"), key=lambda p: p.stat().st_mtime, reverse=True)
    if apks:
        return apks[0]

    raise ReleaseError(f"在 {apk_dir} 中未找到任何 .apk 文件。")


# ---------------------------------------------------------------------------
# Firebase Storage authentication & API helpers (stdlib-only)
# ---------------------------------------------------------------------------

def _b64url(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode("ascii")


def _mint_service_account_token(sa_json_path: Path) -> str:
    """Obtain an OAuth2 access token from a Google Service Account JSON file.

    Uses google-auth if installed, otherwise signs RS256 JWT via `openssl` CLI (zero pip deps).
    """
    if not sa_json_path.is_file():
        raise ReleaseError(f"GOOGLE_APPLICATION_CREDENTIALS 指向的文件不存在: {sa_json_path}")

    # Fast path if google-auth happens to be installed
    try:
        from google.oauth2 import service_account  # type: ignore
        from google.auth.transport.requests import Request  # type: ignore

        creds = service_account.Credentials.from_service_account_file(
            str(sa_json_path),
            scopes=["https://www.googleapis.com/auth/devstorage.read_write"],
        )
        creds.refresh(Request())
        if creds.token:
            return str(creds.token)
    except Exception:
        pass

    try:
        sa = json.loads(sa_json_path.read_text(encoding="utf-8"))
        client_email = sa["client_email"]
        private_key = sa["private_key"]
        token_uri = sa.get("token_uri", "https://oauth2.googleapis.com/token")
    except (OSError, ValueError, KeyError) as exc:
        raise ReleaseError(f"解析 Service Account JSON 失败 ({sa_json_path}): {exc}") from exc

    openssl_bin = shutil.which("openssl")
    if not openssl_bin:
        raise ReleaseError(
            "使用 GOOGLE_APPLICATION_CREDENTIALS 直连上传需要系统安装 openssl（或安装 gcloud / google-auth）。"
        )

    now = int(dt.datetime.now(dt.timezone.utc).timestamp())
    header = _b64url(json.dumps({"alg": "RS256", "typ": "JWT"}, separators=(",", ":")).encode("utf-8"))
    claims = _b64url(
        json.dumps(
            {
                "iss": client_email,
                "scope": "https://www.googleapis.com/auth/devstorage.read_write",
                "aud": token_uri,
                "iat": now,
                "exp": now + 3600,
            },
            separators=(",", ":"),
        ).encode("utf-8")
    )
    signing_input = f"{header}.{claims}".encode("ascii")

    tmp_key_path: Optional[Path] = None
    try:
        fd, tmp_name = tempfile.mkstemp(prefix="gymplayer_sa_", suffix=".pem")
        tmp_key_path = Path(tmp_name)
        try:
            os.chmod(tmp_name, 0o600)
        except OSError:
            pass
        with os.fdopen(fd, "w", encoding="utf-8") as f:
            f.write(private_key)

        proc = subprocess.run(
            [openssl_bin, "dgst", "-sha256", "-sign", str(tmp_key_path)],
            input=signing_input,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
        )
        if proc.returncode != 0:
            raise ReleaseError(
                f"openssl 签名 Service Account JWT 失败: {proc.stderr.decode('utf-8', errors='replace')}"
            )
        signature = _b64url(proc.stdout)
    finally:
        if tmp_key_path and tmp_key_path.exists():
            try:
                tmp_key_path.unlink()
            except OSError:
                pass

    assertion = f"{header}.{claims}.{signature}"
    body = urllib.parse.urlencode(
        {
            "grant_type": "urn:ietf:params:oauth:grant-type:jwt-bearer",
            "assertion": assertion,
        }
    ).encode("utf-8")

    req = urllib.request.Request(
        token_uri,
        data=body,
        headers={"Content-Type": "application/x-www-form-urlencoded"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=20) as resp:
            payload = json.loads(resp.read().decode("utf-8"))
            token = payload.get("access_token")
            if not token:
                raise ReleaseError(f"OAuth2 返回结果缺少 access_token: {payload}")
            return str(token)
    except urllib.error.HTTPError as exc:
        err_body = exc.read().decode("utf-8", errors="replace")
        raise ReleaseError(f"Service Account 获取 OAuth2 Token 失败 (HTTP {exc.code}): {err_body}") from exc
    except urllib.error.URLError as exc:
        raise ReleaseError(f"连接 Google OAuth2 服务失败: {exc}") from exc


def obtain_access_token() -> Optional[str]:
    """Try to obtain an OAuth2 access token from env, Service Account JSON, or gcloud."""
    direct = os.environ.get("GOOGLE_ACCESS_TOKEN", "").strip()
    if direct:
        return direct

    sa_path = os.environ.get("GOOGLE_APPLICATION_CREDENTIALS", "").strip()
    if sa_path:
        return _mint_service_account_token(Path(sa_path).expanduser())

    gcloud_bin = shutil.which("gcloud")
    if gcloud_bin:
        for args in (
            [gcloud_bin, "auth", "print-access-token"],
            [gcloud_bin, "auth", "application-default", "print-access-token"],
        ):
            try:
                out = subprocess.check_output(args, stderr=subprocess.DEVNULL, text=True).strip()
                if out:
                    return out
            except (OSError, subprocess.CalledProcessError):
                continue
    return None


def fetch_remote_latest_metadata(bucket: str) -> Tuple[Optional[RemoteReleaseInfo], str]:
    """Fetch app_releases/latest.json from Firebase Storage.

    Returns (RemoteReleaseInfo | None, source_description).
    """
    encoded_path = urllib.parse.quote(LATEST_METADATA_PATH, safe="")
    public_url = f"https://firebasestorage.googleapis.com/v0/b/{bucket}/o/{encoded_path}?alt=media"
    req = urllib.request.Request(public_url, headers={"Cache-Control": "no-cache"})
    try:
        with urllib.request.urlopen(req, timeout=15) as resp:
            raw = resp.read().decode("utf-8")
            parsed = parse_remote_metadata_json(raw)
            if parsed is None:
                raise ReleaseError(f"云端 {LATEST_METADATA_PATH} 格式无效，无法解析 versionCode: {raw[:200]}")
            return parsed, "public-read"
    except urllib.error.HTTPError as exc:
        if exc.code == 404:
            return None, "public-read (404 not found)"
        if exc.code not in (401, 403):
            raise ReleaseError(f"读取云端 {LATEST_METADATA_PATH} 失败 (HTTP {exc.code})") from exc
        # 401/403 -> storage.rules may not be deployed yet; fallback to authenticated GCS API
    except urllib.error.URLError as exc:
        raise ReleaseError(f"无法连接 Firebase Storage ({public_url}): {exc}") from exc

    # Authenticated fallback via GCS JSON API
    token = obtain_access_token()
    if token:
        gcs_url = f"https://storage.googleapis.com/storage/v1/b/{bucket}/o/{encoded_path}?alt=media"
        auth_req = urllib.request.Request(
            gcs_url,
            headers={"Authorization": f"Bearer {token}", "Cache-Control": "no-cache"},
        )
        try:
            with urllib.request.urlopen(auth_req, timeout=15) as resp:
                raw = resp.read().decode("utf-8")
                parsed = parse_remote_metadata_json(raw)
                if parsed is None:
                    raise ReleaseError(f"云端 {LATEST_METADATA_PATH} 格式无效: {raw[:200]}")
                return parsed, "gcs-rest-auth"
        except urllib.error.HTTPError as exc:
            if exc.code == 404:
                return None, "gcs-rest-auth (404 not found)"
            raise ReleaseError(
                f"通过鉴权 API 读取云端 {LATEST_METADATA_PATH} 失败 (HTTP {exc.code})。"
                "请检查存储桶权限或是否已部署 storage.rules。"
            ) from exc

    # Authenticated fallback via gcloud / gsutil
    gcloud_bin = shutil.which("gcloud")
    if gcloud_bin:
        proc = subprocess.run(
            [gcloud_bin, "storage", "cat", f"gs://{bucket}/{LATEST_METADATA_PATH}"],
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            text=True,
        )
        if proc.returncode == 0:
            parsed = parse_remote_metadata_json(proc.stdout)
            if parsed is None:
                raise ReleaseError(f"云端 {LATEST_METADATA_PATH} 格式无效: {proc.stdout[:200]}")
            return parsed, "gcloud-storage"
        if "matched no objects" in proc.stderr.lower() or "not found" in proc.stderr.lower():
            return None, "gcloud-storage (not found)"

    raise ReleaseError(
        f"读取云端 {LATEST_METADATA_PATH} 返回权限不足 (401/403)，且本地未配置可用认证凭据。\n"
        "请先运行 `firebase deploy --only storage` 部署 storage.rules，或配置 gcloud / GOOGLE_APPLICATION_CREDENTIALS。"
    )


def select_uploader(requested: str) -> str:
    """Choose upload backend: 'rest', 'gcloud', or 'gsutil'."""
    req = requested.lower().strip()
    if req in ("gcloud", "gsutil", "rest"):
        return req
    if req != "auto":
        raise ReleaseError(f"不支持的 --uploader 值: {requested}（可选: auto, gcloud, gsutil, rest）")

    # If user explicitly configured a Service Account JSON or access token, prefer REST API
    if os.environ.get("GOOGLE_APPLICATION_CREDENTIALS", "").strip() or os.environ.get("GOOGLE_ACCESS_TOKEN", "").strip():
        return "rest"
    if shutil.which("gcloud"):
        return "gcloud"
    if shutil.which("gsutil"):
        return "gsutil"
    return "rest"


def upload_file_to_storage(
    local_path: Path,
    bucket: str,
    remote_path: str,
    content_type: str,
    cache_control: str,
    uploader: str,
) -> None:
    """Upload a local file to Firebase Storage using the selected backend."""
    if not local_path.is_file():
        raise ReleaseError(f"待上传文件不存在: {local_path}")

    size_mb = local_path.stat().st_size / (1024 * 1024)
    print(f"[上传] {local_path.name} ({size_mb:.2f} MB) -> gs://{bucket}/{remote_path} (方式: {uploader})")

    if uploader == "gcloud":
        gcloud_bin = shutil.which("gcloud")
        if not gcloud_bin:
            raise ReleaseError("未找到 gcloud 命令，请安装 Google Cloud CLI 或改用 --uploader rest。")
        cmd = [
            gcloud_bin,
            "storage",
            "cp",
            f"--content-type={content_type}",
            f"--cache-control={cache_control}",
            str(local_path),
            f"gs://{bucket}/{remote_path}",
        ]
        proc = subprocess.run(cmd)
        if proc.returncode != 0:
            raise ReleaseError(
                "gcloud storage 上传失败。\n"
                "如果是未登录或权限不足，请先执行：\n"
                "  gcloud auth login\n"
                "或设置环境变量 GOOGLE_APPLICATION_CREDENTIALS=/path/to/service-account.json"
            )
        return

    if uploader == "gsutil":
        gsutil_bin = shutil.which("gsutil")
        if not gsutil_bin:
            raise ReleaseError("未找到 gsutil 命令，请安装 Google Cloud SDK 或改用 --uploader rest。")
        cmd = [
            gsutil_bin,
            "-h",
            f"Content-Type:{content_type}",
            "-h",
            f"Cache-Control:{cache_control}",
            "cp",
            str(local_path),
            f"gs://{bucket}/{remote_path}",
        ]
        proc = subprocess.run(cmd)
        if proc.returncode != 0:
            raise ReleaseError(
                "gsutil 上传失败。请确认已执行 `gcloud auth login` 且账号拥有该存储桶的写入权限。"
            )
        return

    # REST API upload (GCS JSON API v1, simple media upload + metadata patch for cacheControl)
    token = obtain_access_token()
    if not token:
        raise ReleaseError(
            "未检测到任何 Firebase/GCP 写入凭据，无法上传到 Firebase Storage。\n"
            "请任选以下一种方式完成一次性认证：\n"
            "  方式 1（推荐，最简单）：安装 Google Cloud CLI 后运行 `gcloud auth login`\n"
            "  方式 2（Service Account）：在 Firebase Console -> 项目设置 -> 服务账号 生成私钥 JSON，\n"
            "         设置环境变量 `GOOGLE_APPLICATION_CREDENTIALS=/path/to/service-account.json`\n"
            "  方式 3（临时 Token）：设置环境变量 `GOOGLE_ACCESS_TOKEN=$(gcloud auth print-access-token)`"
        )

    encoded_name = urllib.parse.quote(remote_path, safe="")
    upload_url = (
        f"https://storage.googleapis.com/upload/storage/v1/b/{bucket}/o"
        f"?uploadType=media&name={encoded_name}"
    )
    data = local_path.read_bytes()
    req = urllib.request.Request(
        upload_url,
        data=data,
        headers={
            "Authorization": f"Bearer {token}",
            "Content-Type": content_type,
            "Content-Length": str(len(data)),
        },
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=300) as resp:
            if resp.status not in (200, 201):
                raise ReleaseError(f"上传失败 (HTTP {resp.status})")
    except urllib.error.HTTPError as exc:
        err_body = exc.read().decode("utf-8", errors="replace")
        raise ReleaseError(f"Firebase Storage REST 上传失败 (HTTP {exc.code}): {err_body}") from exc
    except urllib.error.URLError as exc:
        raise ReleaseError(f"网络错误，上传失败: {exc}") from exc

    # Best-effort metadata PATCH to set cacheControl
    patch_url = f"https://storage.googleapis.com/storage/v1/b/{bucket}/o/{encoded_name}"
    patch_body = json.dumps({"cacheControl": cache_control, "contentType": content_type}).encode("utf-8")
    patch_req = urllib.request.Request(
        patch_url,
        data=patch_body,
        headers={
            "Authorization": f"Bearer {token}",
            "Content-Type": "application/json",
        },
        method="PATCH",
    )
    try:
        with urllib.request.urlopen(patch_req, timeout=20):
            pass
    except Exception:
        # Non-fatal: object is already uploaded
        pass


def prune_old_apks(bucket: str, keep_version_code: int, uploader: str) -> None:
    """Optionally delete older app_releases/gymplayer-ver<N>.apk objects."""
    if uploader == "gcloud":
        gcloud_bin = shutil.which("gcloud")
        if not gcloud_bin:
            return
        proc = subprocess.run(
            [gcloud_bin, "storage", "ls", f"gs://{bucket}/{RELEASES_DIR}/"],
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            text=True,
        )
        if proc.returncode != 0:
            return
        for line in proc.stdout.splitlines():
            uri = line.strip()
            name = uri.rsplit("/", 1)[-1]
            m = APK_VERSION_REGEX.match(name)
            if m and int(m.group(1)) < keep_version_code:
                print(f"[清理] 删除旧版 APK: {uri}")
                subprocess.run([gcloud_bin, "storage", "rm", uri])
        return

    token = obtain_access_token()
    if not token:
        return
    list_url = (
        f"https://storage.googleapis.com/storage/v1/b/{bucket}/o"
        f"?prefix={urllib.parse.quote(RELEASES_DIR + '/', safe='')}"
    )
    req = urllib.request.Request(list_url, headers={"Authorization": f"Bearer {token}"})
    try:
        with urllib.request.urlopen(req, timeout=20) as resp:
            payload = json.loads(resp.read().decode("utf-8"))
    except Exception:
        return

    for item in payload.get("items", []):
        obj_name = str(item.get("name", ""))
        base_name = obj_name.rsplit("/", 1)[-1]
        m = APK_VERSION_REGEX.match(base_name)
        if m and int(m.group(1)) < keep_version_code:
            print(f"[清理] 删除旧版 APK: gs://{bucket}/{obj_name}")
            del_url = f"https://storage.googleapis.com/storage/v1/b/{bucket}/o/{urllib.parse.quote(obj_name, safe='')}"
            del_req = urllib.request.Request(
                del_url,
                headers={"Authorization": f"Bearer {token}"},
                method="DELETE",
            )
            try:
                with urllib.request.urlopen(del_req, timeout=20):
                    pass
            except Exception as exc:
                print(f"[警告] 删除旧版 APK 失败 ({obj_name}): {exc}", file=sys.stderr)


# ---------------------------------------------------------------------------
# Interactive confirmation & CLI entry point
# ---------------------------------------------------------------------------

def confirm_prompt(question: str, auto_yes: bool) -> bool:
    if auto_yes:
        print(f"[确认] 已指定 --yes，自动确认: {question}")
        return True
    if not sys.stdin.isatty():
        raise ReleaseError(
            f"当前为非交互式终端，无法等待确认：{question}\n"
            "如需跳过确认，请附加 --yes 参数。"
        )
    try:
        answer = input(f"{question} [y/N]: ").strip().lower()
    except EOFError:
        return False
    return answer in ("y", "yes")


def build_arg_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        prog="release_apk.py",
        description="GymPlayer 一键打包并发布 APK 到 Firebase Storage（支持版本比对：更新替换 / 同版本覆盖 / 降级保护）。",
    )
    parser.add_argument(
        "--build-type",
        choices=("auto", "debug", "release"),
        default="auto",
        help="构建类型：auto（默认，有签名配置用 release，否则用 debug）、debug 或 release。",
    )
    parser.add_argument(
        "--notes",
        default="",
        help="本次发布的更新说明（写入 latest.json 的 releaseNotes 字段）。",
    )
    parser.add_argument(
        "--dry-run",
        action="store_true",
        help="试运行模式：执行版本检查、构建/定位 APK 和比对，但不执行实际上传。",
    )
    parser.add_argument(
        "--yes",
        "-y",
        action="store_true",
        help="自动确认覆盖或强制发布提示（适合 CI 或无人值守运行）。",
    )
    parser.add_argument(
        "--skip-build",
        action="store_true",
        help="跳过 Gradle 编译，直接使用已生成的 APK。",
    )
    parser.add_argument(
        "--apk",
        default=None,
        help="手动指定要上传的 APK 文件路径（指定后自动跳过编译）。",
    )
    parser.add_argument(
        "--force",
        action="store_true",
        help="当本地 versionCode 小于云端时，允许强制覆盖（仍需确认，除非同时传 --yes）。",
    )
    parser.add_argument(
        "--bucket",
        default=None,
        help="覆盖自动识别的 Firebase Storage Bucket 名称。",
    )
    parser.add_argument(
        "--uploader",
        choices=("auto", "gcloud", "gsutil", "rest"),
        default="auto",
        help="上传方式（默认 auto：优先使用 Service Account REST，其次 gcloud / gsutil）。",
    )
    parser.add_argument(
        "--prune-old",
        action="store_true",
        help="新版本上传成功后，自动清理云端旧版 gymplayer-ver*.apk（默认保留旧版以便回滚）。",
    )
    parser.add_argument(
        "--project-root",
        default=None,
        help="指定 GymPlayer 项目根目录（默认自动检测）。",
    )
    return parser


def run_release(argv: Optional[Sequence[str]] = None) -> int:
    parser = build_arg_parser()
    args = parser.parse_args(argv)

    project_root = detect_project_root(args.project_root)
    build_gradle = project_root / "app" / "build.gradle.kts"
    local_info = parse_gradle_version_info(build_gradle)
    bucket = detect_storage_bucket(project_root, args.bucket)
    effective_build_type, build_notice = resolve_build_type(args.build_type, local_info)
    uploader = select_uploader(args.uploader)

    print("============================================================")
    print("  GymPlayer APK 自动发布工具")
    print("============================================================")
    print(f"项目目录   : {project_root}")
    print(f"本地版本   : versionCode={local_info.version_code}, versionName={local_info.version_name}")
    print(f"构建类型   : {effective_build_type} (release signing: {'已配置' if local_info.has_release_signing else '未配置'})")
    print(f"目标 Bucket: gs://{bucket}")
    print(f"上传方式   : {uploader}")
    if args.dry_run:
        print("运行模式   : DRY-RUN（仅预演，不上传）")
    if build_notice:
        print(f"[提示] {build_notice}")
    print("------------------------------------------------------------")

    # 1. Fetch remote version & compare
    print(f"[检查] 正在读取云端版本信息: gs://{bucket}/{LATEST_METADATA_PATH} ...")
    remote_info, fetch_source = fetch_remote_latest_metadata(bucket)
    if remote_info:
        print(
            f"[云端] versionCode={remote_info.version_code}, "
            f"versionName={remote_info.version_name}, "
            f"apkPath={remote_info.apk_path or build_apk_remote_path(remote_info.version_code)} "
            f"(来源: {fetch_source})"
        )
    else:
        print(f"[云端] 尚未找到 {LATEST_METADATA_PATH} (来源: {fetch_source})")

    decision = decide_release_action(
        local_version_code=local_info.version_code,
        local_version_name=local_info.version_name,
        remote=remote_info,
    )
    print(f"[判定] 操作类型: {decision.action}")
    print(f"[判定] {decision.reason}")

    if decision.action == ACTION_DOWNGRADE_BLOCKED:
        if not args.force:
            print(
                "[中止] 请先在 app/build.gradle.kts 中递增 versionCode 和 versionName 后重试，"
                "或确认需要降级时附加 --force。",
                file=sys.stderr,
            )
            return 2
        if not args.dry_run:
            ok = confirm_prompt(
                f"警告：本地 versionCode={local_info.version_code} 小于云端 "
                f"{remote_info.version_code if remote_info else '?'}，确定要强制覆盖吗？",
                args.yes,
            )
            if not ok:
                print("[取消] 用户取消了强制降级发布。")
                return 1
    elif decision.action == ACTION_OVERWRITE and not args.dry_run:
        ok = confirm_prompt(
            f"云端已存在 versionCode={local_info.version_code}，是否覆盖云端 APK 和 latest.json？",
            args.yes,
        )
        if not ok:
            print("[取消] 用户取消了同版本覆盖。")
            return 1

    # 2. Build or locate APK
    if args.apk:
        apk_path = Path(args.apk).expanduser().resolve()
        if not apk_path.is_file():
            raise ReleaseError(f"指定的 APK 文件不存在: {apk_path}")
        print(f"[APK] 使用手动指定的 APK（已跳过构建）: {apk_path}")
    elif args.skip_build:
        apk_path = locate_built_apk(project_root, effective_build_type)
        print(f"[APK] 跳过构建，使用已有 APK: {apk_path}")
    else:
        apk_path = build_apk(project_root, effective_build_type)
        print(f"[APK] 构建完成: {apk_path}")

    # 3. Prepare metadata payload
    remote_apk_path = build_apk_remote_path(local_info.version_code)
    metadata_payload = build_latest_metadata_payload(
        version_code=local_info.version_code,
        version_name=local_info.version_name,
        release_notes=args.notes,
    )
    metadata_json = json.dumps(metadata_payload, ensure_ascii=False, indent=2) + "\n"

    print("------------------------------------------------------------")
    print(f"[计划] APK 上传目标     : gs://{bucket}/{remote_apk_path}")
    print(f"[计划] Metadata 上传目标: gs://{bucket}/{LATEST_METADATA_PATH}")
    print("[计划] latest.json 内容:")
    print(metadata_json.rstrip())
    if args.prune_old and decision.action == ACTION_NEW_RELEASE:
        print("[计划] 上传成功后将清理旧版 gymplayer-ver*.apk")
    else:
        print("[计划] 旧版 APK 将保留在云端（如需自动清理请加 --prune-old）")
    print("------------------------------------------------------------")

    if args.dry_run:
        print("[DRY-RUN] 预演完成，未向 Firebase Storage 上传任何文件。")
        return 0

    # 4. Upload APK first, then latest.json
    upload_file_to_storage(
        local_path=apk_path,
        bucket=bucket,
        remote_path=remote_apk_path,
        content_type="application/vnd.android.package-archive",
        cache_control="public, max-age=3600",
        uploader=uploader,
    )

    tmp_meta: Optional[Path] = None
    try:
        fd, tmp_name = tempfile.mkstemp(prefix="gymplayer_latest_", suffix=".json")
        tmp_meta = Path(tmp_name)
        with os.fdopen(fd, "w", encoding="utf-8") as f:
            f.write(metadata_json)

        upload_file_to_storage(
            local_path=tmp_meta,
            bucket=bucket,
            remote_path=LATEST_METADATA_PATH,
            content_type="application/json; charset=utf-8",
            cache_control="no-cache, max-age=0",
            uploader=uploader,
        )
    finally:
        if tmp_meta and tmp_meta.exists():
            try:
                tmp_meta.unlink()
            except OSError:
                pass

    if args.prune_old and decision.action == ACTION_NEW_RELEASE:
        prune_old_apks(bucket, local_info.version_code, uploader)

    print("============================================================")
    print(f"[完成] 发布成功！动作: {decision.action}")
    print(f"       APK : gs://{bucket}/{remote_apk_path}")
    print(f"       JSON: gs://{bucket}/{LATEST_METADATA_PATH}")
    print("============================================================")
    return 0


def main(argv: Optional[Sequence[str]] = None) -> int:
    try:
        return run_release(argv)
    except ReleaseError as exc:
        print(f"\n[错误] {exc}", file=sys.stderr)
        return 1
    except KeyboardInterrupt:
        print("\n[中断] 用户已中止操作。", file=sys.stderr)
        return 130


if __name__ == "__main__":
    sys.exit(main())
