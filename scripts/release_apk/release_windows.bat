@echo off
setlocal enabledelayedexpansion

set "SCRIPT_DIR=%~dp0"
if "%SCRIPT_DIR:~-1%"=="\" set "SCRIPT_DIR=%SCRIPT_DIR:~0,-1%"
for %%I in ("%SCRIPT_DIR%\..\..") do set "REPO_ROOT=%%~fI"

REM 1. Auto-detect JAVA_HOME
if not defined JAVA_HOME (
    if exist "%ProgramFiles%\Android\Android Studio\jbr\bin\java.exe" (
        set "JAVA_HOME=%ProgramFiles%\Android\Android Studio\jbr"
    ) else if exist "%LOCALAPPDATA%\Programs\Android Studio\jbr\bin\java.exe" (
        set "JAVA_HOME=%LOCALAPPDATA%\Programs\Android Studio\jbr"
    )
)
if defined JAVA_HOME (
    if exist "%JAVA_HOME%\bin\java.exe" (
        set "PATH=%JAVA_HOME%\bin;%PATH%"
    )
)

REM 2. Auto-detect ANDROID_HOME / ANDROID_SDK_ROOT
if not defined ANDROID_HOME (
    if defined ANDROID_SDK_ROOT (
        set "ANDROID_HOME=%ANDROID_SDK_ROOT%"
    ) else if exist "%LOCALAPPDATA%\Android\Sdk" (
        set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
    )
)
if defined ANDROID_HOME (
    if not defined ANDROID_SDK_ROOT set "ANDROID_SDK_ROOT=%ANDROID_HOME%"
)

REM 3. Auto-detect Gradle (handle missing gradle\wrapper\gradle-wrapper.jar gracefully)
if not defined GYMPLAYER_GRADLE_BIN (
    if exist "%REPO_ROOT%\gradle\wrapper\gradle-wrapper.jar" (
        if exist "%REPO_ROOT%\gradlew.bat" (
            set "GYMPLAYER_GRADLE_BIN=%REPO_ROOT%\gradlew.bat"
        )
    )
)
if not defined GYMPLAYER_GRADLE_BIN (
    for /f "delims=" %%G in ('where gradle.bat 2^>nul') do (
        if not defined GYMPLAYER_GRADLE_BIN set "GYMPLAYER_GRADLE_BIN=%%G"
    )
)

REM 4. Locate Python 3 and execute release_apk.py
set "PY_SCRIPT=%SCRIPT_DIR%\release_apk.py"
where py >nul 2>&1
if %ERRORLEVEL%==0 (
    py -3 "%PY_SCRIPT%" %*
    set "EXIT_CODE=%ERRORLEVEL%"
    goto :done
)
where python >nul 2>&1
if %ERRORLEVEL%==0 (
    python "%PY_SCRIPT%" %*
    set "EXIT_CODE=%ERRORLEVEL%"
    goto :done
)
where python3 >nul 2>&1
if %ERRORLEVEL%==0 (
    python3 "%PY_SCRIPT%" %*
    set "EXIT_CODE=%ERRORLEVEL%"
    goto :done
)

echo [错误] 未找到 Python 3。请先从 https://www.python.org/downloads/ 安装 Python 3 并勾选 Add Python to PATH。
set "EXIT_CODE=1"

:done
REM Pause only when launched by double-clicking in Explorer (cmd /c with no arguments)
echo %cmdcmdline% | find /i "/c" >nul 2>&1
if %ERRORLEVEL%==0 (
    if "%~1"=="" pause
)
exit /b %EXIT_CODE%
