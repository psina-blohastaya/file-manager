@echo off
setlocal
cd /d "%~dp0"
java -jar "build/install/file-manager/lib/file-manager.jar"
if errorlevel 1 pause
