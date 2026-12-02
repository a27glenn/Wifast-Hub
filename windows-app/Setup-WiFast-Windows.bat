@echo off
setlocal EnableExtensions
cd /d "%~dp0"
set "ELECTRON_RUN_AS_NODE="

echo ========================================================
echo   WiFast Repair Hub - Windows Setup Wizard
echo ========================================================
echo.

call :EnsureNode
if errorlevel 1 (
  pause
  exit /b 1
)

for /f "delims=" %%v in ('node -p "process.versions.node.split('.')[0]"') do set "NODE_MAJOR=%%v"
set /a NODE_MAJOR_NUM=%NODE_MAJOR% 2>nul
if %NODE_MAJOR_NUM% LSS 18 (
  echo [ERROR] Node.js v18 or newer is required ^(found v%NODE_MAJOR%^).
  echo Please install Node.js LTS from https://nodejs.org/ and re-run Setup-WiFast-Windows.bat.
  pause
  exit /b 1
)
echo [1/4] Node.js v%NODE_MAJOR% verified.

set "APPDATA_DIR=%APPDATA%\WiFastRepairHub"
if not exist "%APPDATA_DIR%" mkdir "%APPDATA_DIR%" >nul 2>&1

if not exist "assets\icon.ico" (
  echo [ERROR] Missing assets\icon.ico in "%~dp0".
  pause
  exit /b 1
)
if not exist "renderer\index.html" (
  echo [ERROR] Missing renderer\index.html in "%~dp0".
  pause
  exit /b 1
)
echo [2/4] Application assets ^& renderer files verified.

if not exist "node_modules\electron\dist\electron.exe" (
  if exist "node_modules\electron" (
    echo [3/4] Repairing incomplete Electron installation...
    rmdir /s /q "node_modules\electron" >nul 2>&1
  ) else (
    echo [3/4] Installing desktop dependencies ^(npm install^)...
  )
  call npm install --foreground-scripts
  if exist "scripts\ensure-electron.js" (
    call node scripts\ensure-electron.js
  ) else if not exist "node_modules\electron\dist\electron.exe" (
    echo [3/4] Downloading Electron desktop runtime binary...
    call node node_modules\electron\install.js
  )
  if not exist "node_modules\electron\dist\electron.exe" (
    echo [ERROR] Electron runtime could not be downloaded. Check antivirus/network and retry.
    pause
    exit /b 1
  )
) else (
  echo [3/4] Electron desktop runtime verified.
)

if exist "Create-Desktop-Shortcut.bat" (
  call "Create-Desktop-Shortcut.bat" --silent
)
echo [4/4] Desktop ^& Start Menu shortcuts verified ^(session preserved in %APPDATA_DIR%^).

echo.
echo ========================================================
echo   Setup Complete! Choose what you want to do next:
echo ========================================================
echo   [1] Launch WiFast Repair Hub now
echo   [2] Build ^& Install standalone Windows app (.exe)
echo   [3] Exit (launch later from Desktop icon)
echo.
set /p "SETUP_CHOICE=Enter choice [1/2/3] (default 1): "
if "%SETUP_CHOICE%"=="" set "SETUP_CHOICE=1"

if "%SETUP_CHOICE%"=="1" (
  start "" /D "%~dp0" "%~dp0Launch-WiFast-Windows.bat"
  exit /b 0
)
if "%SETUP_CHOICE%"=="2" (
  call "%~dp0Build-Windows-Installer.bat"
  exit /b %errorlevel%
)
exit /b 0

:EnsureNode
where node >nul 2>&1
if not errorlevel 1 exit /b 0

for %%P in ("%ProgramFiles%\nodejs" "%ProgramFiles(x86)%\nodejs" "%LocalAppData%\Programs\nodejs") do (
  if exist "%%~P\node.exe" (
    set "PATH=%%~P;%PATH%"
    exit /b 0
  )
)

echo [INFO] Node.js 18+ was not found on PATH.
where winget >nul 2>&1
if not errorlevel 1 (
  set /p "INSTALL_NODE=Install Node.js LTS automatically with winget? [Y/N]: "
  if /i "%INSTALL_NODE%"=="Y" (
    winget install -e --id OpenJS.NodeJS.LTS --accept-package-agreements --accept-source-agreements
    for %%P in ("%ProgramFiles%\nodejs" "%ProgramFiles(x86)%\nodejs" "%LocalAppData%\Programs\nodejs") do (
      if exist "%%~P\node.exe" (
        set "PATH=%%~P;%PATH%"
        exit /b 0
      )
    )
  )
)

echo [ERROR] Please install Node.js LTS ^(v18+^) from https://nodejs.org/ and re-run Setup-WiFast-Windows.bat.
exit /b 1
