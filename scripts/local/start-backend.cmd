@echo off
rem Starts the WorkTrack backend with the local database "worktracklocal". It never uses another database,
rem also when other WORKTRACK_ variables are set on this computer. Stop it with Ctrl+C.
setlocal
cd /d "%~dp0..\.."

set "WORKTRACK_DB_URL=jdbc:mysql://localhost:3306/worktracklocal?allowPublicKeyRetrieval=true"
set "WORKTRACK_DB_USERNAME=worktracklocal"
set "WORKTRACK_CORS_ORIGINS=http://localhost:5173"

rem Settings of this computer or an application-local.properties must not lead to another database
set "SPRING_PROFILES_ACTIVE="
set "SPRING_FLYWAY_URL="
set "SPRING_DATASOURCE_URL=%WORKTRACK_DB_URL%"
set "SPRING_DATASOURCE_USERNAME=%WORKTRACK_DB_USERNAME%"

rem Creates the tables in the new database at the first start, and does nothing afterwards
set "WORKTRACK_FLYWAY_ENABLED=true"
set "WORKTRACK_FLYWAY_BASELINE_ON_MIGRATE=false"
set "WORKTRACK_FLYWAY_TABLE=flyway_schema_history"
set "WORKTRACK_FLYWAY_LOCATIONS=classpath:db/migration"

rem A new signing secret for every start: after a restart everyone signs in again
set "WORKTRACK_JWT_SECRET="
for /f %%s in ('powershell -NoProfile -Command "[guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')"') do set "WORKTRACK_JWT_SECRET=%%s"
if not defined WORKTRACK_JWT_SECRET (
    echo Could not create a signing secret with PowerShell.
    exit /b 1
)

set "WORKTRACK_DB_PASSWORD="
set /p "WORKTRACK_DB_PASSWORD=Password that MySQL generated for worktracklocal: "
if not defined WORKTRACK_DB_PASSWORD (
    echo No password entered.
    exit /b 1
)

rem Starting with the variable itself, not its text, keeps special characters in the password intact
set "SPRING_DATASOURCE_PASSWORD=${WORKTRACK_DB_PASSWORD}"

call mvnw.cmd spring-boot:run "-Dspring-boot.run.jvmArguments=-Duser.timezone=UTC"
