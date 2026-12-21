@echo off
chcp 65001 >nul
setlocal
set APP_HOME=%~dp0

REM Keep this script ASCII-only: cmd parses .bat with the console code page (cp936
REM on Chinese Windows), so UTF-8 Chinese text would break the syntax.

if not exist "%APP_HOME%bom-drawing-system.jar" (
    echo [ERROR] bom-drawing-system.jar not found in %APP_HOME%
    echo Please put the build artifact in this directory first.
    exit /b 1
)
if not exist "%APP_HOME%bom-drawing-system.exe" (
    echo [ERROR] WinSW executable bom-drawing-system.exe not found.
    echo Download WinSW-x64.exe from https://github.com/winsw/winsw/releases
    echo and rename it to bom-drawing-system.exe in this directory.
    exit /b 1
)

REM Precheck env vars: the WinSW service inherits Windows SYSTEM env vars.
REM Missing vars make Druid receive the literal ${JDBC_URL} and fail on startup.
set "MISSING="
if "%JDBC_URL%"=="" set "MISSING=%MISSING% JDBC_URL"
if "%JDBC_USERNAME%"=="" set "MISSING=%MISSING% JDBC_USERNAME"
if "%JDBC_PASSWORD%"=="" set "MISSING=%MISSING% JDBC_PASSWORD"
if "%ERP_BASE_URL%"=="" set "MISSING=%MISSING% ERP_BASE_URL"
if "%ERP_APPID%"=="" set "MISSING=%MISSING% ERP_APPID"
if "%ERP_APPSECRET%"=="" set "MISSING=%MISSING% ERP_APPSECRET"

if defined MISSING (
    echo [ERROR] Missing system environment variables:%MISSING%
    echo Set them with setx /M as described in DEPLOY.md section 5,
    echo then REOPEN this command window (new vars do not affect open windows),
    echo and run this installer again.
    exit /b 1
)
echo [OK] All required system environment variables are set.

"%APP_HOME%bom-drawing-system.exe" install
if errorlevel 1 ( echo [FAILED] Service install failed & exit /b 1 )

echo Service installed. Start it with:
echo   "%APP_HOME%bom-drawing-system.exe" start
echo or use services.msc -> "BOM Drawing System".
endlocal
