param(
    [int]$Port = 8080
)

$root = Split-Path -Parent $PSScriptRoot
$webPath = Join-Path $root "web"

if (-not (Test-Path $webPath))
{
    Write-Error "web directory not found at $webPath"
    exit 1
}

if (Get-Command python -ErrorAction SilentlyContinue)
{
    Write-Host "Serving $webPath at http://localhost:$Port"
    python -m http.server $Port --directory $webPath
    exit $LASTEXITCODE
}

if (Get-Command py -ErrorAction SilentlyContinue)
{
    Write-Host "Serving $webPath at http://localhost:$Port"
    py -m http.server $Port --directory $webPath
    exit $LASTEXITCODE
}

Write-Error "Python was not found in PATH. Install Python or serve the web folder with another static server."
exit 1
