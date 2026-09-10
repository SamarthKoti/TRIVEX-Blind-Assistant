$ErrorActionPreference = 'Stop'
$taskRoot = Split-Path -Parent $PSScriptRoot
$taskPython = Join-Path $taskRoot 'work/model-venv/Scripts/python.exe'
if (-not (Test-Path -LiteralPath $taskPython)) { throw 'Project Python runtime missing. Install Python, then run: python -m http.server 8080 --bind 127.0.0.1 --directory preview' }
Write-Host 'TRIVEX interface preview: http://127.0.0.1:8080 (Ctrl+C to stop)'
& $taskPython -m http.server 8080 --bind 127.0.0.1 --directory (Join-Path $taskRoot 'preview')
