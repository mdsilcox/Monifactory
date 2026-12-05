# Points a game instance's config, defaultconfigs, config-overrides and kubejs folders at this repo (directory junctions),
# so edits here are live in the game. Existing real folders are renamed to <name>.pre-link-<time>, never deleted.
# It also applies a pack mode's overrides to the repo's config folder (those files are gitignored), as a mode switch does.
param(
    [Parameter(Mandatory = $true)][string]$Instance,
    [ValidateSet('normal', 'hard', 'expert')][string]$Mode = 'normal'
)
$ErrorActionPreference = 'Stop'
$repo = Split-Path $PSScriptRoot -Parent
# $Instance is the game folder, the one holding mods\ (in PolyMC: instances\<name>\minecraft).
if (-not (Test-Path (Join-Path $Instance 'mods'))) { throw "No mods folder in '$Instance': pass the game folder (in PolyMC, instances\<name>\minecraft)." }

$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
foreach ($name in 'config', 'defaultconfigs', 'config-overrides', 'kubejs') {
    $link = Join-Path $Instance $name
    $target = Join-Path $repo $name
    $item = Get-Item -LiteralPath $link -Force -ErrorAction SilentlyContinue
    if ($item -and $item.LinkType -eq 'Junction') {
        # DirectoryInfo.Delete() without recursion removes only the junction, never the repo folder it points to.
        $item.Delete()
    } elseif ($item) {
        Rename-Item -LiteralPath $link -NewName "$name.pre-link-$stamp"
        Write-Output "Kept the old $name as $name.pre-link-$stamp"
    }
    New-Item -ItemType Junction -Path $link -Target $target | Out-Null
    Write-Output "Linked $name -> $target"
}

# The Hard mode folder is named hardmode; the other two match their mode names.
$overrideFolder = if ($Mode -eq 'hard') { 'hardmode' } else { $Mode }
robocopy (Join-Path $repo "config-overrides\$overrideFolder") (Join-Path $repo 'config') /E /NFL /NDL /NJH /NJS /NP | Out-Null
if ($LASTEXITCODE -ge 8) { throw "robocopy failed with exit code $LASTEXITCODE" }
$global:LASTEXITCODE = 0
Write-Output "Applied the $Mode pack mode overrides"
