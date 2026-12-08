# Makes a throwaway PolyMC test instance for the resource systems, linked to this checkout (or worktree).
#   .\fork\test-instance\new-instance.ps1 -Name forkres-test-e0 [-Mode normal|hard|expert]
#
# It copies the mod list and launcher settings of the monifactory-fork instance (read only, nothing there changes),
# adds the companion mod from fork\mod\build\libs (build it first with fork\mod\build.ps1), links config, kubejs and
# the rest to this checkout with link-instance.ps1, writes plain video settings (no pause on lost focus, vsync off,
# so FPS can be measured), and creates kubejs\config\forkres_dev.json, which turns on the test pieces (the sample
# render rig). Delete the instance in PolyMC when done; then delete kubejs\config\forkres_dev.json too.
param(
    [Parameter(Mandatory = $true)][string]$Name,
    [ValidateSet('normal', 'hard', 'expert')][string]$Mode = 'normal'
)
$ErrorActionPreference = 'Stop'
$repo = Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$instances = Join-Path $env:APPDATA 'PolyMC\instances'
$source = Join-Path $instances 'monifactory-fork'
$protected = 'Monifactory', 'Monifactory(1)', 'monifactory-fork'
if ($protected -contains $Name) { throw "'$Name' is one of the owner's instances. Pick another name." }
$inst = Join-Path $instances $Name
if (Test-Path $inst) { throw "$inst already exists. Delete it in PolyMC first, or pick another name." }
# forkres_dev.json turns on test blocks in every instance linked to this checkout. In a checkout the owner plays
# from, they could be placed in a real world and vanish from it once the file is gone. So only a git worktree that
# no owner instance links to will do.
if (-not (Test-Path (Join-Path $repo '.git') -PathType Leaf)) {
    throw "$repo is not a git worktree (its .git is not a file). Make one with 'git worktree add' and run this there."
}
$repoKubejs = (Resolve-Path (Join-Path $repo 'kubejs')).Path.TrimEnd('\')
foreach ($owner in $protected) {
    $link = Join-Path $instances "$owner\minecraft\kubejs"
    if (-not (Test-Path $link)) { continue }
    $target = (Get-Item $link -Force).Target
    if ($target -and (([string]$target).TrimEnd('\') -ieq $repoKubejs)) {
        throw "The owner's instance '$owner' is linked to $repo. Run this in your own worktree instead."
    }
}
$jar = Get-ChildItem (Join-Path $repo 'fork\mod\build\libs') -Filter 'forkres-*.jar' -ErrorAction SilentlyContinue |
    Where-Object { $_.Name -notmatch 'sources' } | Select-Object -First 1
if (-not $jar) { throw 'No companion mod jar: run fork\mod\build.ps1 first.' }

$game = Join-Path $inst 'minecraft'
New-Item -ItemType Directory -Force (Join-Path $game 'mods') | Out-Null
Copy-Item (Join-Path $source 'mmc-pack.json') $inst
# Launcher settings: the source's, renamed, not tied to the managed pack, no play time carried over.
$cfg = Get-Content (Join-Path $source 'instance.cfg') | Where-Object { $_ -notmatch '^(name|ManagedPack\w*|lastLaunchTime|lastTimePlayed|totalTimePlayed|notes)=' }
$cfg += "name=$Name", 'ManagedPack=false', 'notes=Throwaway test instance for the fork resource systems. Safe to delete.'
[System.IO.File]::WriteAllLines((Join-Path $inst 'instance.cfg'), [string[]]$cfg)
Copy-Item (Join-Path $source 'minecraft\mods\*.jar') (Join-Path $game 'mods')
Get-ChildItem (Join-Path $game 'mods') -Filter 'forkres-*.jar' | Remove-Item
Copy-Item $jar.FullName (Join-Path $game 'mods')

# Plain settings for testing: keep rendering when the window loses focus, vsync off, a known render distance.
@(
    'pauseOnLostFocus:false', 'enableVsync:false', 'maxFps:260', 'renderDistance:12', 'simulationDistance:8',
    'guiScale:2', 'fullscreen:false', 'tutorialStep:none', 'skipMultiplayerWarning:true', 'joinedFirstServer:true',
    'onboardAccessibility:false'
) | Set-Content -Encoding ascii (Join-Path $game 'options.txt')

& (Join-Path $repo 'fork\link-instance.ps1') -Instance $game -Mode $Mode
$dev = Join-Path $repo 'kubejs\config\forkres_dev.json'
[System.IO.File]::WriteAllText($dev, "{`"note`": `"Test instance marker: turns on the resource systems' test pieces. Never commit.`"}`n")
Write-Output "Made $inst ($Mode mode, $($jar.Name)) linked to $repo; wrote $dev"
Write-Output "Start the test server with fork\resource-checks\run.ps1 --serve, then launch: & 'E:\Backup Documents\PolyMC\polymc.exe' --launch $Name, then join 127.0.0.1:25565 with Direct Connection (not localhost)"
