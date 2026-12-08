@echo off
chcp 65001 >nul
cd /d "%~dp0"
if exist out rmdir /s /q out
javac -encoding UTF-8 -d out ..\src\FileOps.java FileOpsTest.java
java -Dfile.encoding=UTF-8 -cp out FileOpsTest > test_out_windows.txt 2>&1
type test_out_windows.txt
pause
