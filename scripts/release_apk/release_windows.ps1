#Requires -Version 5.1
$ErrorActionPreference = "Stop"

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$RepoRoot = (Resolve-Path (Join-Path $ScriptDir "..\..")).Path

# 1. Auto-detect JAVA_HOME (Android Studio JBR -> Eclipse Adoptium / Java JDK)
if (-not $env:JAVA_HOME -or -not (Test-Path (Join-Path $env:JAVA_HOME "bin\java.exe"))) {
    $javaCandidates = @(
        (Join-Path $env:ProgramFiles "Android\Android Studio\jbr"),
        (Join-Path $env:LOCALAPPDATA "Programs\Android Studio\jbr")
    )
    foreach ($base in @(
        (Join-Path $env:ProgramFiles "Eclipse Adoptium"),
        (Join-Path $env:ProgramFiles "Java"),
        (Join-Path $env:ProgramFiles "Microsoft")
    )) {
        if (Test-Path $base) {
            $javaCandidates += Get-ChildItem -Path $base -Directory -Filter "jdk-17*" -ErrorAction SilentlyContinue |
                Sort-Object Name -Descending | ForEach-Object { $_.FullName }
            $javaCandidates += Get-ChildItem -Path $base -Directory -Filter "jdk-*" -ErrorAction SilentlyContinue |
                Sort-Object Name -Descending | ForEach-Object { $_.FullName }
        }
    }
    foreach ($cand in $javaCandidates) {
        if ($cand -and (Test-Path (Join-Path $cand "bin\java.exe"))) {
            $env:JAVA_HOME = $cand
            break
        }
    }
}

if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin"))) {
    $env:PATH = "$(Join-Path $env:JAVA_HOME 'bin');$env:PATH"
}

# 2. Auto-detect ANDROID_HOME / ANDROID_SDK_ROOT
if (-not $env:ANDROID_HOME -and $env:ANDROID_SDK_ROOT) {
    $env:ANDROID_HOME = $env:ANDROID_SDK_ROOT
}
if (-not $env:ANDROID_HOME) {
    $defaultSdk = Join-Path $env:LOCALAPPDATA "Android\Sdk"
    if (Test-Path $defaultSdk) {
        $env:ANDROID_HOME = $defaultSdk
    }
}
if ($env:ANDROID_HOME) {
    if (-not $env:ANDROID_SDK_ROOT) {
        $env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
    }
}

# 3. Auto-detect Gradle (handle missing gradle/wrapper/gradle-wrapper.jar gracefully)
if (-not $env:GYMPLAYER_GRADLE_BIN) {
    $wrapperJar = Join-Path $RepoRoot "gradle\wrapper\gradle-wrapper.jar"
    $wrapperBat = Join-Path $RepoRoot "gradlew.bat"
    if ((Test-Path $wrapperJar) -and (Test-Path $wrapperBat)) {
        $env:GYMPLAYER_GRADLE_BIN = $wrapperBat
    } else {
        $gradleCmd = Get-Command gradle.bat, gradle -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($gradleCmd) {
            $env:GYMPLAYER_GRADLE_BIN = $gradleCmd.Source
        } else {
            $gradleUserHome = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { Join-Path $env:USERPROFILE ".gradle" }
            $distsDir = Join-Path $gradleUserHome "wrapper\dists"
            if (Test-Path $distsDir) {
                $wrapperVer = $null
                $propsPath = Join-Path $RepoRoot "gradle\wrapper\gradle-wrapper.properties"
                if (Test-Path $propsPath) {
                    $propsText = Get-Content -Path $propsPath -Raw -ErrorAction SilentlyContinue
                    if ($propsText -match "gradle-([0-9.]+)-(?:bin|all)\.zip") {
                        $wrapperVer = $Matches[1]
                    }
                }
                $cached = $null
                if ($wrapperVer) {
                    $cached = Get-ChildItem -Path $distsDir -Recurse -Filter "gradle.bat" -ErrorAction SilentlyContinue |
                        Where-Object { $_.FullName -like "*gradle-$wrapperVer*" } |
                        Sort-Object FullName -Descending | Select-Object -First 1
                }
                if (-not $cached) {
                    $cached = Get-ChildItem -Path $distsDir -Recurse -Filter "gradle.bat" -ErrorAction SilentlyContinue |
                        Sort-Object FullName -Descending | Select-Object -First 1
                }
                if ($cached) {
                    $env:GYMPLAYER_GRADLE_BIN = $cached.FullName
                }
            }
        }
    }
}

# 4. Locate Python 3 and run release_apk.py
$pyScript = Join-Path $ScriptDir "release_apk.py"
if (Get-Command py -ErrorAction SilentlyContinue) {
    & py -3 $pyScript @args
    exit $LASTEXITCODE
} elseif (Get-Command python -ErrorAction SilentlyContinue) {
    & python $pyScript @args
    exit $LASTEXITCODE
} elseif (Get-Command python3 -ErrorAction SilentlyContinue) {
    & python3 $pyScript @args
    exit $LASTEXITCODE
} else {
    Write-Error "[错误] 未找到 Python 3。请先从 https://www.python.org/downloads/ 安装 Python 3 并勾选 Add Python to PATH。"
    exit 1
}
