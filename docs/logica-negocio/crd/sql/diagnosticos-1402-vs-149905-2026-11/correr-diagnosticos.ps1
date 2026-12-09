# =====================================================================================================
# Corre en SQL*Plus (dentro del contenedor Oracle) los .sql de diagnostico de esta carpeta y guarda cada salida
# en un .txt con el mismo nombre. SOLO LECTURA: se niega a correr un .sql que tenga UPDATE/INSERT/DELETE/MERGE/
# DDL/COMMIT, y termina cada sesion con ROLLBACK (EXITCOMMIT OFF).
#
# Uso (PowerShell como Administrador, en el servidor):
#   cd D:\cuadre\comparativos\cuadreNoviembre
#   powershell -ExecutionPolicy Bypass -File .\correr-diagnosticos.ps1
#   (solo uno: ... -File .\correr-diagnosticos.ps1 -Archivos DIAG2_1402_VS_149905_LIBRO_30NOV2026.sql)
# =====================================================================================================
param(
    [string]$Carpeta    = $PSScriptRoot,
    [string[]]$Archivos = @(),
    [string]$Contenedor = 'saa-oracle-23ai',
    [string]$Conexion   = $env:SAA_DIAG_CONEXION
)
$ErrorActionPreference = 'Stop'
if (-not $Conexion) { Write-Host 'Falta la conexion: pasa -Conexion usuario/clave@servicio o define la variable SAA_DIAG_CONEXION. No se guarda en el repositorio.' -ForegroundColor Red; exit 1 }
$utf8 = New-Object System.Text.UTF8Encoding($false)
if ($Archivos.Count -eq 0) { $Archivos = Get-ChildItem -Path $Carpeta -Filter 'DIAG*.sql' | Sort-Object Name | ForEach-Object { $_.Name } }
$prohibido ='(?im)^\s*(UPDATE|INSERT|DELETE|MERGE|ALTER|DROP|CREATE|TRUNCATE|GRANT|REVOKE|COMMIT|BEGIN|DECLARE)\b'

foreach ($nombre in $Archivos) {
    $ruta = Join-Path $Carpeta $nombre
    if (-not (Test-Path $ruta)) { Write-Host "NO EXISTE: $ruta" -ForegroundColor Red; continue }
    $sql = [System.IO.File]::ReadAllText($ruta)
    if ($sql -match $prohibido) {
        Write-Host "SE NIEGA: $nombre tiene una sentencia de escritura ($($Matches[1])). No se corre." -ForegroundColor Red
        continue
    }
    $base = [System.IO.Path]::GetFileNameWithoutExtension($nombre)
    $envoltorio = @"
SET DEFINE OFF
SET SQLBLANKLINES ON
SET EXITCOMMIT OFF
SET ECHO ON
SET FEEDBACK ON
SET HEADING ON
SET PAGESIZE 50000
SET LINESIZE 32767
SET TRIMOUT ON
SET TRIMSPOOL ON
SET TAB OFF
SET COLSEP '|'
SET NUMWIDTH 16
SET LONG 100000
SET SERVEROUTPUT OFF
ALTER SESSION SET NLS_NUMERIC_CHARACTERS = '.,';
ALTER SESSION SET NLS_DATE_FORMAT = 'YYYY-MM-DD';
$($sql -replace "`r`n", "`n")
ROLLBACK;
EXIT ROLLBACK
"@
    $tmp = Join-Path $env:TEMP "$base.run.sql"
    [System.IO.File]::WriteAllText($tmp, ($envoltorio -replace "`r`n", "`n"), $utf8)
    $destinoCont = "/tmp/$base.run.sql"
    docker cp $tmp "${Contenedor}:$destinoCont" | Out-Null
    $salida = Join-Path $Carpeta "$base.txt"
    Write-Host "Corriendo $nombre ..." -ForegroundColor Cyan
    $texto = docker exec -e NLS_LANG=AMERICAN_AMERICA.AL32UTF8 $Contenedor sqlplus -s -L $Conexion "@$destinoCont" 2>&1 | Out-String
    [System.IO.File]::WriteAllText($salida, $texto, $utf8)
    docker exec -u root $Contenedor rm -f $destinoCont 2>$null | Out-Null
    Remove-Item $tmp -Force
    $errores = ([regex]::Matches($texto, 'ORA-\d{5}')).Count
    Write-Host "  -> $salida ($errores errores ORA)" -ForegroundColor $(if ($errores) { 'Yellow' } else { 'Green' })
}
Write-Host "Listo. Pasa los .txt (o pega su contenido)." -ForegroundColor Cyan
