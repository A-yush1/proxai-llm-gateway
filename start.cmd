@echo off
rem Starts everything.
cd /d "%~dp0"

if not exist .env (
    echo Please copy .env.example to .env and change the passwords first.
    pause
    exit /b 1
)

rem The secret that signs the logins. It is made once, at the first start.
findstr /b "JWT_SECRET=" .env >nul || powershell -NoProfile -Command "Add-Content .env ([Environment]::NewLine + 'JWT_SECRET=' + [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N'))"

docker compose up -d --build --wait
if errorlevel 1 (
    echo Could not start the containers. Is Docker Desktop running?
    pause
    exit /b 1
)

echo.
echo ProxAI:       http://localhost:8501
echo Company app:  http://localhost:8502
echo.

cd gateway
call .\mvnw.cmd spring-boot:run
pause
