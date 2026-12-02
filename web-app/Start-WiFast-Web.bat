@echo off
setlocal
cd /d "%~dp0"

echo.
echo ===================================================
echo   WiFast Repair Hub - Web Application Launcher
echo ===================================================
echo.

where node >nul 2>nul
if errorlevel 1 (
  echo [ERROR] Node.js is not installed or not in PATH.
  echo Install Node.js LTS from https://nodejs.org/ and run this script again.
  pause
  exit /b 1
)

if not defined PORT set PORT=4173
if not defined HOST set HOST=127.0.0.1

echo Starting WiFast Web Server at http://%HOST%:%PORT% ...
start "" "http://%HOST%:%PORT%"
node server.mjs
