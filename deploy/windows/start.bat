@echo off
chcp 65001 >nul
setlocal
REM Manual foreground start (debug). Use WinSW service for production.
REM
REM 6 env vars are REQUIRED (application.yml uses plain ${ENV_VAR} placeholders, no defaults):
REM   JDBC_URL / JDBC_USERNAME / JDBC_PASSWORD / ERP_BASE_URL / ERP_APPID / ERP_APPSECRET
REM Option 1 (debug): copy env.example.bat to env.bat and fill in values (env.bat is gitignored).
REM Option 2: set Windows system env vars, then reopen this command window.

if exist "%~dp0env.bat" call "%~dp0env.bat"

set "MISSING="
if "%JDBC_URL%"=="" set "MISSING=%MISSING% JDBC_URL"
if "%JDBC_USERNAME%"=="" set "MISSING=%MISSING% JDBC_USERNAME"
if "%JDBC_PASSWORD%"=="" set "MISSING=%MISSING% JDBC_PASSWORD"
if "%ERP_BASE_URL%"=="" set "MISSING=%MISSING% ERP_BASE_URL"
if "%ERP_APPID%"=="" set "MISSING=%MISSING% ERP_APPID"
if "%ERP_APPSECRET%"=="" set "MISSING=%MISSING% ERP_APPSECRET"

if defined MISSING (
    echo [ERROR] Missing required environment variables:%MISSING%
    echo Without them Druid receives the literal ${JDBC_URL} and fails:
    echo   java.sql.SQLException: connect error, url ${JDBC_URL}
    echo Copy env.example.bat to env.bat and fill in, or set system env vars and reopen this window.
    exit /b 1
)

echo [OK] Environment variables ready, starting service...
java -jar "%~dp0bom-drawing-system.jar"
endlocal
