#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"

# 1. Auto-detect JAVA_HOME (Android Studio JBR -> OpenJDK 17 -> default-java)
if [[ -z "${JAVA_HOME:-}" || ! -x "${JAVA_HOME}/bin/java" ]]; then
  for candidate in \
    "/opt/android-studio/jbr" \
    "$HOME/android-studio/jbr" \
    "/snap/android-studio/current/android-studio/jbr" \
    "/usr/local/android-studio/jbr" \
    "/usr/lib/jvm/java-17-openjdk-amd64" \
    "/usr/lib/jvm/java-17-openjdk-arm64" \
    "/usr/lib/jvm/default-java"; do
    if [[ -x "$candidate/bin/java" ]]; then
      export JAVA_HOME="$candidate"
      break
    fi
  done
fi

if [[ -z "${JAVA_HOME:-}" || ! -x "${JAVA_HOME}/bin/java" ]]; then
  if command -v java >/dev/null 2>&1; then
    JAVA_REAL="$(readlink -f "$(command -v java)" 2>/dev/null || true)"
    if [[ -n "$JAVA_REAL" ]]; then
      JAVA_CANDIDATE="$(dirname "$(dirname "$JAVA_REAL")")"
      if [[ -x "$JAVA_CANDIDATE/bin/java" ]]; then
        export JAVA_HOME="$JAVA_CANDIDATE"
      fi
    fi
  fi
fi

if [[ -n "${JAVA_HOME:-}" && -d "${JAVA_HOME}/bin" ]]; then
  export PATH="${JAVA_HOME}/bin:${PATH}"
fi

# 2. Auto-detect ANDROID_HOME / ANDROID_SDK_ROOT
if [[ -z "${ANDROID_HOME:-}" && -n "${ANDROID_SDK_ROOT:-}" ]]; then
  export ANDROID_HOME="$ANDROID_SDK_ROOT"
fi
if [[ -z "${ANDROID_HOME:-}" ]]; then
  for candidate in "$HOME/Android/Sdk" "/opt/android-sdk"; do
    if [[ -d "$candidate" ]]; then
      export ANDROID_HOME="$candidate"
      break
    fi
  done
fi
if [[ -z "${ANDROID_HOME:-}" && -f "$REPO_ROOT/local.properties" ]]; then
  SDK_DIR_LINE="$(grep -E '^sdk\.dir=' "$REPO_ROOT/local.properties" | head -n 1 || true)"
  SDK_DIR_VAL="${SDK_DIR_LINE#sdk.dir=}"
  if [[ -n "$SDK_DIR_VAL" && -d "$SDK_DIR_VAL" ]]; then
    export ANDROID_HOME="$SDK_DIR_VAL"
  fi
fi
if [[ -n "${ANDROID_HOME:-}" ]]; then
  export ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-$ANDROID_HOME}"
fi

# 3. Auto-detect Gradle (handle missing gradle/wrapper/gradle-wrapper.jar gracefully)
if [[ -z "${GYMPLAYER_GRADLE_BIN:-}" ]]; then
  if [[ -f "$REPO_ROOT/gradle/wrapper/gradle-wrapper.jar" && -x "$REPO_ROOT/gradlew" ]]; then
    export GYMPLAYER_GRADLE_BIN="$REPO_ROOT/gradlew"
  elif command -v gradle >/dev/null 2>&1; then
    export GYMPLAYER_GRADLE_BIN="$(command -v gradle)"
  else
    GRADLE_DISTS_DIR="${GRADLE_USER_HOME:-$HOME/.gradle}/wrapper/dists"
    if [[ -d "$GRADLE_DISTS_DIR" ]]; then
      WRAPPER_VER=""
      if [[ -f "$REPO_ROOT/gradle/wrapper/gradle-wrapper.properties" ]]; then
        WRAPPER_VER="$(sed -nE 's/.*gradle-([0-9.]+)-(bin|all)\.zip.*/\1/p' "$REPO_ROOT/gradle/wrapper/gradle-wrapper.properties" | head -n 1 || true)"
      fi
      CACHED_GRADLE=""
      if [[ -n "$WRAPPER_VER" ]]; then
        CACHED_GRADLE="$(find "$GRADLE_DISTS_DIR" -type f -path "*/gradle-${WRAPPER_VER}*/bin/gradle" 2>/dev/null | sort -r | head -n 1 || true)"
      fi
      if [[ -z "$CACHED_GRADLE" ]]; then
        CACHED_GRADLE="$(find "$GRADLE_DISTS_DIR" -type f -path '*/bin/gradle' 2>/dev/null | sort -r | head -n 1 || true)"
      fi
      if [[ -n "$CACHED_GRADLE" && -x "$CACHED_GRADLE" ]]; then
        export GYMPLAYER_GRADLE_BIN="$CACHED_GRADLE"
      fi
    fi
  fi
fi

# 4. Locate Python 3 and run release_apk.py
PYTHON_BIN="$(command -v python3 || true)"
if [[ -z "$PYTHON_BIN" ]]; then
  echo "[错误] 未找到 python3。请先安装 Python 3（例如: sudo apt update && sudo apt install -y python3）。" >&2
  exit 1
fi

exec "$PYTHON_BIN" "$SCRIPT_DIR/release_apk.py" "$@"
