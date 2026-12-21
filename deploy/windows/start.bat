@echo off
chcp 65001 >nul
setlocal
REM Manual foreground start (debug). Use WinSW service for production.
REM
REM Configuration: application.yml (plain text, includes secrets) must sit next to
REM the jar. Spring Boot loads it automatically and overrides jar-internal defaults.
REM No environment variables and no repackaging needed.
REM Copy application.example.yml to application.yml and fill in real values.

if not exist "%~dp0application.yml" (
    echo [ERROR] application.yml not found in %~dp0
    echo Copy application.example.yml to application.yml and fill in the real values.
    echo The jar-internal defaults have empty passwords, so startup will fail without it.
    exit /b 1
)
echo [OK] External config found, starting service...
java -jar "%~dp0bom-drawing-system.jar"
endlocal
