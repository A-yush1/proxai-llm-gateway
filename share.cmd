@echo off
rem Gives this laptop a public address, until you press a key. Nobody needs an account for it.
cd /d "%~dp0"
findstr /b "JWT_SECRET=" .env >nul 2>nul || (
    echo Please run start.cmd once first.
    pause
    exit /b 1
)
set COMPOSE_FILE=docker-compose.yml;docker-compose.hosting.yml
set COMPOSE_PROFILES=share
rem Only the tunnel reaches the web server, not the other computers in this network.
set BIND=127.0.0.1

docker compose up -d --build --wait
if errorlevel 1 (
    echo Could not start. Is Docker Desktop running?
    pause
    exit /b 1
)
timeout /t 10 /nobreak >nul
echo.
echo Your public address, new every time. The company app is at the same address with /company
docker compose logs --no-log-prefix tunnel | findstr "trycloudflare.com"
echo.
echo Do not close this window with the X, because then the address stays public.
echo Press a key to stop. Your accounts, projects and keys are kept.
pause >nul
docker compose down
