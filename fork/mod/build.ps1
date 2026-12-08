# Builds the companion mod in Docker (Gradle 8.10; Gradle fetches the JDKs it needs), so nothing but Docker is needed on the host.
# The jar lands in fork\mod\build\libs\forkres-<version>.jar. The first build downloads and sets up Minecraft
# (a few minutes); later builds reuse the Gradle cache in the Docker volume forkres-gradle.
#   .\fork\mod\build.ps1            build the jar
#   .\fork\mod\build.ps1 -Install <game dir>   also copy it into <game dir>\mods (a throwaway instance only)
param([string]$Install)
# Not 'Stop': Windows PowerShell turns any stderr line of a native command (docker's pull progress) into an error.
# Failures are caught from $LASTEXITCODE instead.
$ErrorActionPreference = 'Continue'
$mod = $PSScriptRoot
docker run --rm -v "${mod}:/src" -v forkres-gradle:/home/gradle/.gradle -w /src gradle:8.10.2-jdk21 `
    gradle build --no-daemon --console=plain -q
if ($LASTEXITCODE -ne 0) { throw "Gradle build failed ($LASTEXITCODE)" }
$version = (Select-String -Path (Join-Path $mod 'gradle.properties') -Pattern '^mod_version=(.+)$').Matches[0].Groups[1].Value
$jar = Join-Path $mod "build\libs\forkres-$version.jar"
if (-not (Test-Path $jar)) { throw "Expected $jar after the build" }
Write-Output "Built $jar"
if ($Install) {
    $mods = Join-Path $Install 'mods'
    if (-not (Test-Path $mods)) { throw "No mods folder in '$Install'" }
    Get-ChildItem $mods -Filter 'forkres-*.jar' | Remove-Item
    Copy-Item $jar $mods
    Write-Output "Installed into $mods"
}
