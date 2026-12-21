@echo off
REM ============================================================
REM BOM Drawing System - environment variable template
REM
REM Usage: copy this file to env.bat in the same directory, fill in
REM        real values, then run start.bat (it loads env.bat automatically).
REM env.bat is gitignored - NEVER commit it (contains DB / ERP secrets).
REM
REM application.yml uses plain ${ENV_VAR} placeholders with NO defaults.
REM Missing vars make Druid receive the literal ${JDBC_URL} and fail with:
REM   java.sql.SQLException: connect error, url ${JDBC_URL}
REM ============================================================

set "JDBC_URL=jdbc:sqlserver://localhost:1433;databaseName=BOM_DB;encrypt=false;trustServerCertificate=true;sendStringParametersAsUnicode=true"
set "JDBC_USERNAME=sa"
set "JDBC_PASSWORD=<provided by DBA>"
set "ERP_BASE_URL=http://10.1.1.10:860"
set "ERP_APPID=<provided by ERP admin>"
set "ERP_APPSECRET=<provided by ERP admin>"
