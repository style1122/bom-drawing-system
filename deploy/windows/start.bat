@echo off
chcp 65001 >nul
setlocal
REM Manual foreground start (debug). Use WinSW service for production.
REM
REM All configuration is built into the jar (BOOT-INF/classes/application.yml).
REM No environment variables and no external config file are needed - just the jar.
REM To change settings, edit backend/src/main/resources/application.yml and repackage.

if not exist "%~dp0bom-drawing-system.jar" (
    echo [ERROR] bom-drawing-system.jar not found in %~dp0
    exit /b 1
)
echo [OK] Starting service with built-in config...
java -jar "%~dp0bom-drawing-system.jar"
endlocal
