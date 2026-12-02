@echo off
setlocal EnableExtensions
cd /d "%~dp0"
set "ELECTRON_RUN_AS_NODE="
set "FLAG_FILE=%APPDATA%\WiFastRepairHub\.shortcut-created"
set "LOCAL_FLAG=%~dp0.shortcut-created"

if not exist "%FLAG_FILE%" if not exist "%LOCAL_FLAG%" (
  if exist "Create-Desktop-Shortcut.bat" (
    call "Create-Desktop-Shortcut.bat" --silent >nul 2>&1
  )
)

if exist "dist\win-unpacked\WiFast Repair Hub.exe" (
  echo [WiFast Repair Hub] Launching installed Windows application...
  start "" /D "%~dp0dist\win-unpacked" "%~dp0dist\win-unpacked\WiFast Repair Hub.exe"
  if errorlevel 1 (
    echo [ERROR] Could not launch WiFast Repair Hub.exe.
    pause
    exit /b 1
  )
  exit /b 0
)

where node >nul 2>&1
if errorlevel 1 (
  for %%P in ("%ProgramFiles%\nodejs" "%ProgramFiles(x86)%\nodejs" "%LocalAppData%\Programs\nodejs") do (
    if exist "%%~P\node.exe" set "PATH=%%~P;%PATH%"
  )
)

where node >nul 2>&1
if errorlevel 1 (
  echo [WiFast Repair Hub] Node.js 18+ is required on Windows.
  echo Run Setup-WiFast-Windows.bat or install Node.js LTS from https://nodejs.org/.
  pause
  exit /b 1
)

if not exist "node_modules\electron\dist\electron.exe" (
  echo [WiFast Repair Hub] Installing Electron desktop runtime for first run...
  if exist "scripts\ensure-electron.js" (
    call node scripts\ensure-electron.js
  )
  if not exist "node_modules\electron\dist\electron.exe" (
    if exist "node_modules\electron" rmdir /s /q "node_modules\electron" >nul 2>&1
    call npm install --foreground-scripts
  )
  if not exist "node_modules\electron\dist\electron.exe" (
    call node node_modules\electron\install.js
  )
  if not exist "node_modules\electron\dist\electron.exe" (
    echo [ERROR] Electron runtime binary is missing. Re-run Setup-WiFast-Windows.bat.
    pause
    exit /b 1
  )
)

echo [WiFast Repair Hub] Starting WiFast Repair Hub Desktop...
start "" /D "%~dp0" "%~dp0node_modules\electron\dist\electron.exe" "%~dp0."
if errorlevel 1 (
  echo [ERROR] Electron failed to launch. Trying fallback npm start...
  call npm start
  if errorlevel 1 (
    echo [ERROR] Launch failed. Please run Setup-WiFast-Windows.bat.
    pause
    exit /b 1
  )
)
exit /b 0
