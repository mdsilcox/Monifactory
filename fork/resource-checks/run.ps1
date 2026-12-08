# PowerShell entry point for run.sh, the resource systems' check harness (Git Bash does the work).
#   .\fork\resource-checks\run.ps1                  all three pack modes
#   .\fork\resource-checks\run.ps1 --mode normal    one mode
#   .\fork\resource-checks\run.ps1 --checks-only    rerun checks.py on the last dumps
$ErrorActionPreference = 'Stop'
$bash = Join-Path $env:ProgramFiles 'Git\bin\bash.exe'
if (-not (Test-Path $bash)) { throw "Git Bash not found at $bash" }
& $bash (Join-Path $PSScriptRoot 'run.sh') @args
exit $LASTEXITCODE
