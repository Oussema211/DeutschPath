@echo off
REM One-click launcher: database (Docker) + API (Spring Boot, dev) + web app (Angular), then opens the browser.
REM Parts that are already running are skipped. Close the "DeutschPath API" / "DeutschPath Web" windows to stop.
setlocal
cd /d "%~dp0"
title DeutschPath launcher

echo [1/4] Database (PostgreSQL on 5433)...
call :listening 5433
if errorlevel 1 (
  docker info >nul 2>&1
  if errorlevel 1 (
    echo     Starting Docker Desktop...
    start "" "C:\Program Files\Docker\Docker\Docker Desktop.exe"
    call :waitcmd "docker info" 120 || goto :fail_docker
  )
  docker compose up -d db
  call :waitport 5433 90 || goto :fail_db
)
echo     OK

echo [2/4] API (http://localhost:8088)...
call :listening 8088
if errorlevel 1 (
  start "DeutschPath API" /min cmd /k "cd /d "%~dp0backend" && mvn spring-boot:run -Dspring-boot.run.profiles=dev"
)

echo [3/4] Web app (http://localhost:4200)...
call :listening 4200
if errorlevel 1 (
  if not exist "frontend\node_modules" (
    pushd frontend & call pnpm install & popd
  )
  start "DeutschPath Web" /min cmd /k "cd /d "%~dp0frontend" && pnpm start"
)

echo [4/4] Waiting for everything to answer (first start can take a minute)...
call :waiturl http://localhost:8088/actuator/health 240 || goto :fail_api
call :waiturl http://localhost:4200 240 || goto :fail_web

echo.
echo DeutschPath is running: http://localhost:4200   (admin area: /admin)
start "" http://localhost:4200
timeout /t 5 >nul
exit /b 0

REM ---------- helpers ----------
:listening
netstat -ano | findstr /r /c:":%1 .*LISTENING" >nul
exit /b %errorlevel%

:waitport
for /l %%i in (1,1,%2) do (
  call :listening %1 && exit /b 0
  timeout /t 1 >nul
)
exit /b 1

:waitcmd
for /l %%i in (1,1,%2) do (
  %~1 >nul 2>&1 && exit /b 0
  timeout /t 1 >nul
)
exit /b 1

:waiturl
for /l %%i in (1,1,%2) do (
  curl -s -o nul -f %1 && exit /b 0
  timeout /t 1 >nul
)
exit /b 1

:fail_docker
echo ERROR: Docker Desktop did not start. Start it manually and run this again.
pause & exit /b 1
:fail_db
echo ERROR: the database did not come up on port 5433. Check: docker compose logs db
pause & exit /b 1
:fail_api
echo ERROR: the API did not become healthy. Look at the "DeutschPath API" window.
pause & exit /b 1
:fail_web
echo ERROR: the web app did not start. Look at the "DeutschPath Web" window.
pause & exit /b 1
