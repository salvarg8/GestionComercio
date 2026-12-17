<#
.SYNOPSIS
    Saca las capturas de pantalla del manual de usuario (COM39).

.DESCRIPTION
    Levanta la aplicación contra un PostgreSQL vacío en Docker (Testcontainers),
    carga datos de ejemplo de un almacén, ingresa como administrador y recorre
    las pantallas, guardando cada una en docs\manual\img con el nombre que usan
    los capítulos. No toca la base de desarrollo ni imprime nada.

    Mientras corre (unos minutos), la aplicación se abre y se maneja sola: no
    use el mouse ni el teclado.

    Las capturas del sitio de ARCA (img\arca-*.png) no se generan: se sacan a
    mano con la clave fiscal del comercio.

    Requisitos: Docker en marcha, JDK 21 y Maven.

.PARAMETER Destino
    Carpeta donde se guardan las capturas (por defecto, docs\manual\img).

.EXAMPLE
    .\scripts\manual\generar-capturas.ps1
#>
param(
    [string] $Destino = 'docs\manual\img'
)

$ErrorActionPreference = 'Stop'
$Raiz = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path

Push-Location $Raiz
try {
    # Los avisos de JavaFX y del log salen por stderr: el resultado lo da el código de salida.
    $ErrorActionPreference = 'Continue'
    & mvn -q test-compile exec:exec `
        '-Dexec.classpathScope=test' `
        '-Dexec.executable=java' `
        "-Dexec.args=-classpath %classpath org.gestionComercio.manual.CapturasManual $Destino"
    if ($LASTEXITCODE -ne 0) { throw "No se pudieron generar las capturas (código $LASTEXITCODE)." }
} finally {
    Pop-Location
}

Write-Host "Capturas guardadas en $Destino. Revíselas antes de confirmar los cambios." -ForegroundColor Green
