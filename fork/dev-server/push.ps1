# PowerShell entry point for push.sh (Git Bash does the work, because PowerShell 5.1 pipes corrupt binary tar streams).
# Examples:  .\fork\dev-server\push.ps1            .\fork\dev-server\push.ps1 --mods
#            .\fork\dev-server\push.ps1 --logs     .\fork\dev-server\push.ps1 --mode hard
$ErrorActionPreference = 'Stop'
$bash = Join-Path $env:ProgramFiles 'Git\bin\bash.exe'
if (-not (Test-Path $bash)) { throw "Git Bash not found at $bash" }
& $bash (Join-Path $PSScriptRoot 'push.sh') @args
exit $LASTEXITCODE
