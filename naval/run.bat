@echo off
cd /d "%~dp0"
if not exist out mkdir out
javac -d out src\*.java || (pause & exit /b)
java -cp "out;lib/*" App
pause
