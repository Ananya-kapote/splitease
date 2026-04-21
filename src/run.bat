@echo off
echo Compiling SplitEase...

REM Always run from the project root (splitease\), regardless of where this bat lives
cd /d "%~dp0\.."

if not exist out mkdir out

REM Use PowerShell to build sources.txt with properly quoted paths
powershell -NoProfile -Command "Get-ChildItem -Path 'src' -Recurse -Filter '*.java' | ForEach-Object { '\"' + $_.FullName + '\"' } | Set-Content sources.txt"

REM Set classpath to include all JARs in lib\
set LIB=lib\okhttp-4.12.0.jar;lib\okio-jvm-3.6.0.jar;lib\gson-2.10.1.jar;lib\kotlin-stdlib-1.9.10.jar

javac -cp "%LIB%" -d out @sources.txt

if %errorlevel% == 0 (
    del sources.txt
    echo Compiled successfully!

    REM Copy config.properties so it is on the runtime classpath
    copy /Y properties\config.properties out\config.properties >nul

    echo Launching SplitEase...
    java -cp "out;%LIB%" splitease.ui.AuthFrame
) else (
    del sources.txt
    echo.
    echo Compilation failed. Check errors above.
)
pause
