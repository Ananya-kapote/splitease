# SplitEase Build & Run Script
# Run this script from anywhere - it always resolves to the project root

$scriptDir  = Split-Path -Parent $MyInvocation.MyCommand.Path
$projectRoot = Split-Path -Parent $scriptDir   # one level up from src\

Set-Location $projectRoot
Write-Host "Compiling SplitEase..." -ForegroundColor Cyan

# Ensure output directory exists
if (-not (Test-Path "out")) { New-Item -ItemType Directory -Path "out" | Out-Null }

# Gather all .java source files
$javaFiles = Get-ChildItem -Path "src" -Recurse -Filter "*.java" | Select-Object -ExpandProperty FullName

if ($javaFiles.Count -eq 0) {
    Write-Host "ERROR: No .java files found under src\" -ForegroundColor Red
    exit 1
}

# Build classpath
$libs  = @("lib\okhttp-4.12.0.jar","lib\okio-jvm-3.6.0.jar","lib\gson-2.10.1.jar","lib\kotlin-stdlib-1.9.10.jar")
$classpath = $libs -join ";"

# Compile - pass file list directly (no intermediate file needed)
& javac -cp $classpath -d out $javaFiles

if ($LASTEXITCODE -eq 0) {
    Write-Host "Compiled successfully!" -ForegroundColor Green

    # Copy config.properties onto the runtime classpath
    Copy-Item -Force "properties\config.properties" "out\config.properties"

    Write-Host "Launching SplitEase..." -ForegroundColor Cyan
    & java -cp "out;$classpath" splitease.ui.AuthFrame
} else {
    Write-Host ""
    Write-Host "Compilation failed. Check errors above." -ForegroundColor Red
    Read-Host "Press Enter to close"
}
