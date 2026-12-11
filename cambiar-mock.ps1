param([Parameter(Mandatory=$true)][string]$Archivo, [string]$Adb = "adb")
$ErrorActionPreference = "Stop"
$path = (Resolve-Path -LiteralPath $Archivo).Path
$contenido = Get-Content -Raw -LiteralPath $path -Encoding UTF8
$null = $contenido | ConvertFrom-Json
# Base64 evita alteraciones de encoding o comillas al transmitir por PowerShell.
$base64 = [Convert]::ToBase64String([System.Text.Encoding]::UTF8.GetBytes($contenido))
$remote = "run-as ar.edu.dai.robotmonitor sh -c 'mkdir -p files && base64 -d > files/mock_config.json.tmp && mv files/mock_config.json.tmp files/mock_config.json'"
$base64 | & $Adb shell -T $remote
if ($LASTEXITCODE -ne 0) { throw "No se pudo instalar la configuracion. Verificar dispositivo, adb y build Debug." }
Write-Host "Configuracion instalada. Pulsar Actualizar o Consultar operador."
