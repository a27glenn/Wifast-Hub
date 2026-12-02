@echo off
setlocal EnableExtensions
set "RAW_DIR=%~dp0"
if "%RAW_DIR:~-1%"=="\" (set "APP_DIR=%RAW_DIR:~0,-1%") else (set "APP_DIR=%RAW_DIR%")
set "ICON_PATH=%APP_DIR%\assets\icon.ico"
set "TARGET_PATH=%APP_DIR%\Launch-WiFast-Windows.bat"
set "WORK_DIR=%APP_DIR%"
set "FLAG_DIR=%APPDATA%\WiFastRepairHub"

if exist "%APP_DIR%\dist\win-unpacked\WiFast Repair Hub.exe" (
  set "TARGET_PATH=%APP_DIR%\dist\win-unpacked\WiFast Repair Hub.exe"
  set "WORK_DIR=%APP_DIR%\dist\win-unpacked"
)

set "WF_TARGET=%TARGET_PATH%"
set "WF_WORKDIR=%WORK_DIR%"
set "WF_ICON=%ICON_PATH%"

powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$ws = New-Object -ComObject WScript.Shell; " ^
  "$desktop = [Environment]::GetFolderPath('Desktop'); " ^
  "$programs = [Environment]::GetFolderPath('Programs'); " ^
  "foreach ($dir in @($desktop, $programs)) { " ^
  "  if ($dir -and (Test-Path $dir)) { " ^
  "    $lnkPath = Join-Path $dir 'WiFast Repair Hub.lnk'; " ^
  "    $sc = $ws.CreateShortcut($lnkPath); " ^
  "    $sc.TargetPath = $env:WF_TARGET; " ^
  "    $sc.WorkingDirectory = $env:WF_WORKDIR; " ^
  "    $sc.Description = 'WiFast Repair Hub — Cross-Platform Repair & Parts Hub'; " ^
  "    if ($env:WF_ICON -and (Test-Path $env:WF_ICON)) { $sc.IconLocation = ($env:WF_ICON + ',0') }; " ^
  "    if ($env:WF_TARGET -like '*.bat') { $sc.WindowStyle = 7 }; " ^
  "    $sc.Save(); " ^
  "  } " ^
  "}"

if errorlevel 1 (
  echo [WiFast Repair Hub] Could not create Desktop shortcut automatically.
  if "%~1" NEQ "--silent" pause
  exit /b 1
)

if not exist "%FLAG_DIR%" mkdir "%FLAG_DIR%" >nul 2>&1
echo created>"%FLAG_DIR%\.shortcut-created"
echo created>"%APP_DIR%\.shortcut-created"

echo [WiFast Repair Hub] Desktop ^& Start Menu shortcut created with the WiFast logo!
echo Shortcut only created (app was NOT started). Click "WiFast Repair Hub" on your Desktop whenever you want to launch.
if "%~1" NEQ "--silent" pause
exit /b 0
