$ErrorActionPreference = "Stop"

$repoRoot = Resolve-Path "$PSScriptRoot\.."
$targetDir = Join-Path $env:USERPROFILE ".runelite\sideloaded-plugins"

Push-Location $repoRoot
try {
    if (Test-Path ".\gradlew.bat") {
        .\gradlew.bat clean shadowJar
    } elseif (Get-Command gradle -ErrorAction SilentlyContinue) {
        gradle clean shadowJar
    } else {
        throw "No Gradle wrapper or gradle command found."
    }
}
finally {
    Pop-Location
}

$jar = Get-ChildItem (Join-Path $repoRoot "build\libs") -Filter "*-all.jar" |
    Sort-Object LastWriteTime -Descending |
    Select-Object -First 1

if (-not $jar) {
    throw "No shadow JAR found in build\libs"
}

New-Item -ItemType Directory -Path $targetDir -Force | Out-Null
Copy-Item $jar.FullName -Destination (Join-Path $targetDir $jar.Name) -Force
Write-Host "Installed $($jar.Name) to $targetDir"
Write-Host "Launch RuneLite with --developer-mode to load sideloaded plugins."
