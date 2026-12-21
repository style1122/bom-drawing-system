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
if not exist "%APP_HOME%application.yml" (
    echo [ERROR] application.yml not found in %APP_HOME%
    echo Copy application.example.yml to application.yml and fill in the real values.
    echo Spring Boot loads it automatically; no environment variables needed.
    exit /b 1
)
echo [OK] External config found.

"%APP_HOME%bom-drawing-system.exe" install
if errorlevel 1 ( echo [FAILED] Service install failed & exit /b 1 )

echo Service installed. Start it with:
echo   "%APP_HOME%bom-drawing-system.exe" start
echo or use services.msc -> "BOM Drawing System".
endlocal
