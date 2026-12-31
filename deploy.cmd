@echo off
rem Copies the project to a server and starts it there. Run it again after every change.
cd /d "%~dp0"
if "%~1"=="" (
    echo Usage: deploy.cmd user@server [file with the SSH key]
    exit /b 1
)
set KEY=
if not "%~2"=="" set KEY=-i "%~2"
for /f "tokens=2 delims=@" %%s in ("%~1") do set SITE=%%s

rem The file .env stays here. The server makes its own passwords.
tar -cz --exclude=.env --exclude=target --exclude=__pycache__ --exclude=docs -f - . | ssh %KEY% %1 "mkdir -p proxai && tar -xz -C proxai -f - && sh proxai/hosting/server.sh %SITE%"
