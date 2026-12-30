@echo off
setlocal
cd /d "%~dp0"
pwsh.exe -NoProfile -File "%~dp0scripts\courseweave\Demo.ps1" Start
if errorlevel 1 (
    pause
    exit /b 1
)
choice /M "Copy demo password for demo01 and demoTeacher to your clipboard"
if errorlevel 2 exit /b 0
pwsh.exe -NoProfile -File "%~dp0scripts\courseweave\Demo.ps1" Password
if errorlevel 1 pause
