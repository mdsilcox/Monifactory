# Builds dist\monifactory-fork.zip: a CurseForge-format modpack zip with this repo's mod list and no overrides.
# Import it in PolyMC (Add Instance > Import from zip), then run link-instance.ps1 on the new instance's minecraft folder.
$ErrorActionPreference = 'Stop'
$repo = Split-Path $PSScriptRoot -Parent
$stage = Join-Path $repo 'dist\fork-import'
$zip = Join-Path $repo 'dist\monifactory-fork.zip'

if (Test-Path $stage) { Remove-Item $stage -Recurse -Force }
New-Item -ItemType Directory -Force (Join-Path $stage 'overrides') | Out-Null

$manifest = Get-Content (Join-Path $repo 'manifest.json') -Raw | ConvertFrom-Json
$manifest.name = 'Monifactory Fork'
$manifest.version = 'fork-' + (git -C $repo rev-parse --short HEAD)
$json = $manifest | ConvertTo-Json -Depth 10
[System.IO.File]::WriteAllText((Join-Path $stage 'manifest.json'), $json, (New-Object System.Text.UTF8Encoding $false))
# The overrides folder must exist in the zip; the real folders are linked in afterwards.
[System.IO.File]::WriteAllText((Join-Path $stage 'overrides\README.txt'), "config, defaultconfigs, config-overrides and kubejs are linked to the repo by fork\link-instance.ps1.")

if (Test-Path $zip) { Remove-Item $zip -Force }
# Not Compress-Archive: on PowerShell 5.1 it writes backslashes into entry names, which other zip readers mishandle.
Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem
$archive = [System.IO.Compression.ZipFile]::Open($zip, 'Create')
try {
    foreach ($entry in 'manifest.json', 'overrides/README.txt') {
        [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive, (Join-Path $stage $entry), $entry) | Out-Null
    }
} finally { $archive.Dispose() }
Write-Output "Built $zip ($($manifest.files.Count) mods, $($manifest.minecraft.modLoaders[0].id))"
