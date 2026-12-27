# GymPlayer APK 自动发布脚本 (`scripts/release_apk`)

一键完成 **读取当前版本号 -> 自动编译 APK -> 对比 Firebase Storage 云端版本 -> 上传 APK 并更新 `app_releases/latest.json`**。

核心脚本 `release_apk.py` **仅使用 Python 3 标准库（无需 `pip install`）**，跨平台支持 macOS、Windows 和 Ubuntu/Linux。

---

## 目录文件说明

| 文件 | 用途 |
| :--- | :--- |
| `release_apk.py` | 核心跨平台 Python 3 发布脚本（零第三方依赖） |
| `release_mac.sh` | macOS 一键入口（自动检测 Android Studio JBR / JDK、`ANDROID_HOME`、Gradle） |
| `release_ubuntu.sh` | Ubuntu / Linux 一键入口（自动检测 JBR / OpenJDK、`ANDROID_HOME`、Gradle） |
| `release_windows.bat` | Windows CMD / 双击一键入口 |
| `release_windows.ps1` | Windows PowerShell 一键入口 |
| `test_release_apk.py` | 自动化单元测试（`python3 -m unittest`） |
| `README.md` | 本使用说明 |

---

## 快速开始（各平台运行方式）

### 1. macOS

```bash
# 首次运行如无执行权限可先赋权（仓库已默认带执行权限）
chmod +x scripts/release_apk/release_mac.sh

# 试运行（推荐首次使用，只检查与编译，不上传）
./scripts/release_apk/release_mac.sh --dry-run

# 正式一键发布（可附带更新日志）
./scripts/release_apk/release_mac.sh --notes "修复已知问题，优化播放体验"
```

### 2. Ubuntu / Linux

```bash
chmod +x scripts/release_apk/release_ubuntu.sh

# 试运行
./scripts/release_apk/release_ubuntu.sh --dry-run

# 正式发布
./scripts/release_apk/release_ubuntu.sh --notes "修复已知问题，优化播放体验"
```

### 3. Windows

**方式 A：直接双击运行**
- 在资源管理器中双击 `scripts\release_apk\release_windows.bat` 即可开始发布（执行结束后会自动暂停以便查看结果）。

**方式 B：PowerShell 运行**
```powershell
.\scripts\release_apk\release_windows.ps1 --dry-run
.\scripts\release_apk\release_windows.ps1 --notes "修复已知问题，优化播放体验"
```

**方式 C：CMD 运行**
```bat
scripts\release_apk\release_windows.bat --dry-run
scripts\release_apk\release_windows.bat --notes "修复已知问题，优化播放体验"
```

> **关于 Gradle Wrapper**：如果仓库中缺少 `gradle/wrapper/gradle-wrapper.jar`，脚本会自动降级查找系统 `PATH` 中的 `gradle` 或 `~/.gradle/wrapper/dists/` 下已缓存的 Gradle（例如 Android Studio 自动下载过的版本），无需手动修复即可正常构建。

---

## 一次性 Firebase 认证配置

由于 `storage.rules` 中 `app_releases/{fileName}` 只允许公开读取、禁止匿名写入，上传 APK 需要拥有该 Firebase 项目写入权限的账号或服务账号。**只需配置以下任一种方式（一次配置，长期有效）：**

### 方式 1：Google Cloud CLI 登录（推荐，最简单）

1. 安装 [Google Cloud CLI (`gcloud`)](https://cloud.google.com/sdk/docs/install)
2. 在终端运行：
   ```bash
   gcloud auth login
   # 可选：同时设置 ADC（便于其他工具复用）
   gcloud auth application-default login
   ```
3. 登录拥有 `gymplayer-2bc5b` 项目权限的 Google 账号后，直接运行发布脚本即可（脚本会自动调用 `gcloud storage cp`）。

### 方式 2：使用 Service Account JSON（适合 CI 或未安装 `gcloud` 的机器）

1. 打开 [Firebase Console](https://console.firebase.google.com/) -> 进入项目 -> **项目设置 (Project Settings)** -> **服务账号 (Service accounts)** -> 点击 **生成新的私钥 (Generate new private key)**，下载 JSON 文件（**请勿提交到 Git！**）。
2. 设置环境变量 `GOOGLE_APPLICATION_CREDENTIALS` 指向该 JSON 文件：
   - **macOS / Ubuntu**：
     ```bash
     export GOOGLE_APPLICATION_CREDENTIALS="/path/to/service-account.json"
     ./scripts/release_apk/release_mac.sh --notes "版本更新"
     ```
   - **Windows PowerShell**：
     ```powershell
     $env:GOOGLE_APPLICATION_CREDENTIALS = "C:\keys\service-account.json"
     .\scripts\release_apk\release_windows.ps1 --notes "版本更新"
     ```
   - **Windows CMD**：
     ```bat
     set GOOGLE_APPLICATION_CREDENTIALS=C:\keys\service-account.json
     scripts\release_apk\release_windows.bat --notes "版本更新"
     ```
3. 脚本会直接通过 Firebase / GCS JSON REST API（使用本机 `openssl` 签名 OAuth2 JWT）完成上传，无需安装 `gcloud` 或任何 Python 第三方库。

### 方式 3：使用 `gsutil` 或临时 OAuth Token

- 如已安装旧版 `gsutil` 并完成认证，脚本会自动回退使用 `gsutil`。
- 也可以直接传入临时 OAuth Token：
  ```bash
  export GOOGLE_ACCESS_TOKEN="$(gcloud auth print-access-token)"
  ./scripts/release_apk/release_mac.sh --uploader rest
  ```

---

## 版本比对机制（更新替换 vs 同版本覆盖 vs 降级保护）

脚本会自动读取 `app/build.gradle.kts` 中的 `versionCode` 与 `versionName`，并与 Firebase Storage 中的 `app_releases/latest.json` 进行对比：

| 对比结果 | 判定动作 | 行为说明 |
| :--- | :--- | :--- |
| 云端无 `latest.json` **或** `本地 versionCode > 云端 versionCode` | **`NEW_RELEASE`（更新替换）** | 上传新 APK `app_releases/gymplayer-ver<versionCode>.apk`，成功后更新 `app_releases/latest.json`。默认保留旧版 APK 以便回滚（传 `--prune-old` 可自动清理旧版）。 |
| `本地 versionCode == 云端 versionCode` | **`OVERWRITE`（同版本覆盖）** | 明确提示云端已存在该版本，需输入 `y` 确认（或传 `--yes` 自动确认）后，覆盖同路径 APK 和 `latest.json`。 |
| `本地 versionCode < 云端 versionCode` | **`DOWNGRADE_BLOCKED`（本地版本落后）** | 发出警告并**默认中止**，防止误将旧包覆盖线上新版本。请先递增 `app/build.gradle.kts` 中的 `versionCode`；若确实需要强制降级，需同时传 `--force` 并确认。 |

### Firebase Storage 目录结构（与 `AppUpdateManager.kt` 严格一致）

```text
gs://<bucket>/
└── app_releases/
    ├── latest.json
    └── gymplayer-ver<versionCode>.apk
```

`latest.json` 示例：
```json
{
  "versionCode": 4,
  "versionName": "2.1",
  "apkPath": "app_releases/gymplayer-ver4.apk",
  "downloadUrl": "",
  "releaseNotes": "修复已知问题，优化播放体验",
  "updatedAt": "2026-12-27T14:00:00Z"
}
```

> **安全上传顺序**：脚本总是先上传 APK 文件，确认 APK 上传成功后才更新 `latest.json`，避免客户端读到指向不存在 APK 的元数据。

---

## 常用命令行参数

| 参数 | 说明 |
| :--- | :--- |
| `--dry-run` | 试运行模式：执行版本检查、构建/定位 APK 和比对，**不实际上传** |
| `--build-type auto\|debug\|release` | 构建类型。默认 `auto`：若 `app/build.gradle.kts` 配置了 release `signingConfigs` 则编译 `release`，否则自动编译可安装的 `debug` APK 并提示 |
| `--notes "更新说明"` | 写入 `latest.json` 的 `releaseNotes` 字段，将在 App 更新弹窗中展示 |
| `--yes` / `-y` | 自动确认同版本覆盖 / 强制发布提示（适合 CI 脚本） |
| `--skip-build` | 跳过 Gradle 编译，直接使用 `app/build/outputs/apk/<type>/` 下已有的 APK |
| `--apk /path/to/app.apk` | 手动指定要上传的 APK 文件（指定后自动跳过编译） |
| `--force` | 允许在本地 `versionCode < 云端 versionCode` 时强制上传（仍需确认，除非加 `--yes`） |
| `--bucket <bucket>` | 手动覆盖自动识别的 Storage Bucket（默认自动从 `app/google-services.json` -> `.firebaserc` -> `FIREBASE_STORAGE_BUCKET` 读取） |
| `--uploader auto\|gcloud\|gsutil\|rest` | 指定上传后端（默认 `auto`） |
| `--prune-old` | 新版本发布成功后，自动删除云端旧版 `gymplayer-ver*.apk` |

---

## 注意事项：部署 `storage.rules`

如果尚未将仓库根目录的 `storage.rules` 部署到 Firebase，请先执行一次：

```bash
firebase deploy --only storage
```

`storage.rules` 中已配置 `match /app_releases/{fileName} { allow read: if true; allow write, delete: if false; }`，确保：
1. App 启动时（用户登录前）即可匿名检查更新并下载 APK；
2. 任何客户端都无法篡改或删除 `app_releases/` 下的安装包，只有具备管理员/服务账号权限的发布脚本或 Firebase Console 可以写入。
