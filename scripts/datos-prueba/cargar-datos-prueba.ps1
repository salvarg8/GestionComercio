<#
.SYNOPSIS
    Suma datos de prueba a la base de desarrollo (COM67).

.DESCRIPTION
    Agrega a la base de desarrollo (la del docker-compose, perfil dev) datos
    para probar a mano ventas, caja, stock, cuentas corrientes, usuarios y
    roles. No borra ni modifica lo que ya hay: usa códigos, documentos,
    usuarios y roles propios (PRB-..., ....prueba, ... (PRUEBA)) y controla
    antes de empezar que no choquen con datos existentes. Si ya están
    cargados, no hace nada.

    Cierre la aplicación antes de correrlo. Detalle de lo que carga, usuarios
    y contraseñas: docs\pruebas\datos-de-prueba.md.

    Requisitos: el PostgreSQL de desarrollo en marcha (docker compose up -d),
    JDK 21 y Maven.

    Para otra base, defina antes DB_SERVIDOR, DB_PUERTO, DB_BASE, DB_USUARIO y
    DB_CONTRASENA.

.EXAMPLE
    .\scripts\datos-prueba\cargar-datos-prueba.ps1
#>

$ErrorActionPreference = 'Stop'
$Raiz = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path

Push-Location $Raiz
try {
    # Los avisos de JavaFX y del log salen por stderr: el resultado lo da el código de salida.
    $ErrorActionPreference = 'Continue'
    & mvn -q test-compile exec:exec `
        '-Dexec.classpathScope=test' `
        '-Dexec.executable=java' `
        '-Dexec.args=-classpath %classpath org.gestionComercio.datosprueba.CargarDatosDePrueba'
    if ($LASTEXITCODE -ne 0) { throw "No se pudieron cargar los datos de prueba (código $LASTEXITCODE)." }
} finally {
    Pop-Location
}
