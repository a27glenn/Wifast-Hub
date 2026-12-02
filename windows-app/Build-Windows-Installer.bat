@echo off
setlocal EnableExtensions
cd /d "%~dp0"
set "ELECTRON_RUN_AS_NODE="

where node >nul 2>&1
if errorlevel 1 (
  for %%P in ("%ProgramFiles%\nodejs" "%ProgramFiles(x86)%\nodejs" "%LocalAppData%\Programs\nodejs") do (
    if exist "%%~P\node.exe" set "PATH=%%~P;%PATH%"
  )
)

where node >nul 2>&1
if errorlevel 1 (
  echo [WiFast Repair Hub] Node.js 18+ is required to build the Windows installer.
  echo Install Node.js LTS from https://nodejs.org/ and retry.
  pause
  exit /b 1
)

if not exist "node_modules\electron\dist\electron.exe" goto NeedInstall
if not exist "node_modules\electron-builder" goto NeedInstall
goto RunBuild

:NeedInstall
echo [WiFast Repair Hub] Installing Electron and Windows installer builder...
call npm install
if errorlevel 1 (
  echo [WiFast Repair Hub] npm install failed. Check your network connection and retry.
  pause
  exit /b 1
)
if not exist "node_modules\electron\dist\electron.exe" (
  call node node_modules\electron\install.js
)

:RunBuild
echo [WiFast Repair Hub] Building Windows Setup.exe and Portable.exe in dist\ ...
call npm run build:win
if errorlevel 1 (
  echo [WiFast Repair Hub] Build failed. Check logs above.
  pause
  exit /b 1
)

if exist "Create-Desktop-Shortcut.bat" (
  call "Create-Desktop-Shortcut.bat" --silent >nul 2>&1
)

set "SETUP_EXE="
for %%F in ("dist\WiFast Repair Hub Setup*.exe") do set "SETUP_EXE=%%~fF"

echo.
echo [WiFast Repair Hub] Build finished!
if defined SETUP_EXE (
  echo Installer ready: "%SETUP_EXE%"
  set /p "RUN_INSTALLER=Run the Windows Setup Installer now? [Y/N]: "
  if /i "%RUN_INSTALLER%"=="Y" (
    start "" "%SETUP_EXE%"
    exit /b 0
  )
) else (
  echo Check the dist\ folder for your Windows .exe files.
)
pause
exit /b 0
