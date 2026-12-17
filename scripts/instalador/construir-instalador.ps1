<#
.SYNOPSIS
    Genera el instalador de GestionComercio para Windows (COM34).

.DESCRIPTION
    1. Compila con Maven (perfil "instalador"): el jar y sus dependencias quedan
       en target\instalador\app.
    2. Arma con jpackage la imagen de la aplicación con su propio runtime de Java
       (la PC donde se instala no necesita Java).
    3. Copia psql, pg_dump y pg_restore desde pgsql\bin (ver README, "Copias de
       seguridad") para instalarlos con la aplicación.
    4. Descarga (una sola vez) el instalador oficial de PostgreSQL 17 y verifica su firma.
    5. Compila GestionComercio.iss con Inno Setup.
    6. Genera el manual de usuario en PDF, para entregarlo junto con el
       instalador (la aplicación lo abre también desde Ayuda).

    Resultado: target\instalador\salida\GestionComercio-<versión>-instalador.exe
    y "Manual de usuario - GestionComercio <versión>.pdf".

    Requisitos: JDK 21 (con jpackage), Maven, Inno Setup 6 y pgsql\bin con las
    herramientas de PostgreSQL 17.

.EXAMPLE
    .\scripts\instalador\construir-instalador.ps1
.EXAMPLE
    .\scripts\instalador\construir-instalador.ps1 -OmitirTests
#>
[CmdletBinding()]
param(
    # No correr los tests (más rápido; por ejemplo, si Docker no está en marcha).
    [switch] $OmitirTests,
    # Versión del instalador oficial de PostgreSQL (EDB) que se incluye.
    [string] $VersionPostgres = '17.12',
    # Carpeta del JDK 21 (por defecto, JAVA_HOME o C:\Program Files\Java\jdk-21).
    [string] $JdkHome,
    # ISCC.exe de Inno Setup 6 (por defecto, se busca donde lo instala winget o el instalador).
    [string] $Iscc
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version 3

$Raiz = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$Destino = Join-Path $Raiz 'target\instalador'
$Descargas = Join-Path $PSScriptRoot 'descargas'
$Nombre = 'GestionComercio'

# Módulos de Java que necesita la aplicación (Spring, JPA, JavaFX desde el
# classpath, HTTPS a ARCA y Mercado Pago, formatos de Argentina).
$Modulos = @(
    'java.base', 'java.datatransfer', 'java.desktop', 'java.instrument', 'java.logging',
    'java.management', 'java.naming', 'java.net.http', 'java.prefs', 'java.scripting',
    'java.security.jgss', 'java.security.sasl', 'java.sql', 'java.transaction.xa', 'java.xml',
    'java.xml.crypto', 'jdk.charsets', 'jdk.crypto.cryptoki', 'jdk.crypto.ec', 'jdk.crypto.mscapi',
    'jdk.localedata', 'jdk.management', 'jdk.naming.dns', 'jdk.net', 'jdk.unsupported', 'jdk.zipfs'
) -join ','

# Herramientas de PostgreSQL que se instalan con la aplicación (más sus DLL).
$HerramientasPostgres = @('psql.exe', 'pg_dump.exe', 'pg_restore.exe', 'pg_isready.exe')

function Paso([string] $Texto) { Write-Host "`n==> $Texto" -ForegroundColor Cyan }

function Ejecutar([string] $Programa, [string[]] $Argumentos) {
    & $Programa @Argumentos
    if ($LASTEXITCODE -ne 0) { throw "$Programa terminó con código $LASTEXITCODE." }
}

function Buscar-Jdk {
    $candidatos = @($JdkHome, $env:JAVA_HOME, (Join-Path $env:ProgramFiles 'Java\jdk-21')) | Where-Object { $_ }
    foreach ($c in $candidatos) {
        if (Test-Path (Join-Path $c 'bin\jpackage.exe')) { return $c }
    }
    throw 'No se encontró un JDK 21 con jpackage. Indicá su carpeta con -JdkHome.'
}

function Buscar-Iscc {
    $candidatos = @(
        $Iscc,
        (Join-Path $env:LOCALAPPDATA 'Programs\Inno Setup 6\ISCC.exe'),
        (Join-Path ${env:ProgramFiles(x86)} 'Inno Setup 6\ISCC.exe'),
        (Join-Path $env:ProgramFiles 'Inno Setup 6\ISCC.exe')
    ) | Where-Object { $_ }
    foreach ($c in $candidatos) {
        if (Test-Path $c) { return $c }
    }
    throw 'No se encontró Inno Setup 6. Instalalo (winget install JRSoftware.InnoSetup) o indicá ISCC.exe con -Iscc.'
}

# Versión del pom.xml, sin sufijos (jpackage y Windows sólo aceptan números).
function Leer-Version {
    [xml] $pom = Get-Content (Join-Path $Raiz 'pom.xml') -Raw
    $version = $pom.project.version
    if ($version -notmatch '^(\d+\.\d+\.\d+)') { throw "Versión del pom.xml no válida: $version" }
    $Matches[1]
}

# .ico con varios tamaños (PNG adentro, válido desde Windows Vista) a partir del logo.
function Generar-Icono([string] $Png, [string] $Ico) {
    Add-Type -AssemblyName System.Drawing
    $original = [System.Drawing.Image]::FromFile($Png)
    try {
        $tamanios = 16, 24, 32, 48, 64, 128, 256
        $imagenes = foreach ($t in $tamanios) {
            $bmp = New-Object System.Drawing.Bitmap $t, $t
            $g = [System.Drawing.Graphics]::FromImage($bmp)
            $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
            $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
            $g.Clear([System.Drawing.Color]::Transparent)
            # Centrado, conservando la proporción.
            $escala = [Math]::Min($t / $original.Width, $t / $original.Height)
            $w = [int] ($original.Width * $escala); $h = [int] ($original.Height * $escala)
            $g.DrawImage($original, [int] (($t - $w) / 2), [int] (($t - $h) / 2), $w, $h)
            $g.Dispose()
            $ms = New-Object System.IO.MemoryStream
            $bmp.Save($ms, [System.Drawing.Imaging.ImageFormat]::Png)
            $bmp.Dispose()
            , $ms.ToArray()
        }
    } finally {
        $original.Dispose()
    }

    $salida = New-Object System.IO.MemoryStream
    $w = New-Object System.IO.BinaryWriter $salida
    $w.Write([uint16] 0); $w.Write([uint16] 1); $w.Write([uint16] $tamanios.Count)
    $offset = 6 + 16 * $tamanios.Count
    for ($i = 0; $i -lt $tamanios.Count; $i++) {
        $t = $tamanios[$i]
        $w.Write([byte] ($t % 256)); $w.Write([byte] ($t % 256))  # 256 se escribe como 0
        $w.Write([byte] 0); $w.Write([byte] 0)
        $w.Write([uint16] 1); $w.Write([uint16] 32)
        $w.Write([uint32] $imagenes[$i].Length); $w.Write([uint32] $offset)
        $offset += $imagenes[$i].Length
    }
    foreach ($img in $imagenes) { $w.Write($img) }
    $w.Flush()
    [System.IO.File]::WriteAllBytes($Ico, $salida.ToArray())
}

function Preparar-HerramientasPostgres([string] $Jdk, [string] $Carpeta) {
    $origen = Join-Path $Raiz 'pgsql\bin'
    if (-not (Test-Path (Join-Path $origen 'pg_dump.exe'))) {
        throw "Faltan las herramientas de PostgreSQL en $origen. Copiá ahí la carpeta pgsql\bin de la " +
              'distribución de binarios de PostgreSQL 17 (ver README, "Copias de seguridad").'
    }
    $version = & (Join-Path $origen 'pg_dump.exe') --version
    if ($version -notmatch '\s(\d+)\.') { throw "No se pudo leer la versión de pg_dump: ${version}" }
    if ([int] $Matches[1] -lt 17) { throw "pg_dump es ${version}: hace falta PostgreSQL 17 o más nuevo." }
    Write-Host "Herramientas: $version"

    New-Item -ItemType Directory -Force -Path $Carpeta | Out-Null
    foreach ($h in $HerramientasPostgres) { Copy-Item (Join-Path $origen $h) $Carpeta }
    Copy-Item (Join-Path $origen '*.dll') $Carpeta

    # Runtime de Visual C++ que usan: una terminal no tiene por qué tenerlo
    # instalado. Se toma del JDK (distribución local de la aplicación).
    foreach ($dll in 'vcruntime140.dll', 'vcruntime140_1.dll', 'msvcp140.dll') {
        $destino = Join-Path $Carpeta $dll
        $delJdk = Join-Path $Jdk "bin\$dll"
        if (-not (Test-Path $destino) -and (Test-Path $delJdk)) { Copy-Item $delJdk $destino }
    }
}

function Obtener-InstaladorPostgres {
    $archivo = Join-Path $Descargas "postgresql-$VersionPostgres-1-windows-x64.exe"
    if (-not (Test-Path $archivo)) {
        New-Item -ItemType Directory -Force -Path $Descargas | Out-Null
        $url = "https://get.enterprisedb.com/postgresql/postgresql-$VersionPostgres-1-windows-x64.exe"
        Write-Host "Descargando $url (unos 400 MB, una sola vez)..."
        $parcial = "$archivo.part"
        $ProgressPreference = 'SilentlyContinue'
        Invoke-WebRequest -Uri $url -OutFile $parcial -UseBasicParsing
        Move-Item $parcial $archivo -Force
    }
    $firma = Get-AuthenticodeSignature $archivo
    if ($firma.Status -ne 'Valid' -or $firma.SignerCertificate.Subject -notmatch 'O=EnterpriseDB Corporation') {
        throw "La firma de $archivo no es válida ($($firma.Status)). Borralo para volver a descargarlo."
    }
    Write-Host "PostgreSQL: $archivo (firma de EnterpriseDB verificada)"
    $archivo
}

# ------------------------------------------------------------------ principal

$version = Leer-Version
$jdk = Buscar-Jdk
$iscc = Buscar-Iscc
Write-Host "GestionComercio $version | JDK: $jdk | Inno Setup: $iscc"

Paso 'Compilando con Maven'
if (Test-Path $Destino) { Remove-Item $Destino -Recurse -Force }
$argumentosMaven = @('-Pinstalador', 'package')
if ($OmitirTests) { $argumentosMaven += '-DskipTests' }
Push-Location $Raiz
try { Ejecutar 'mvn' $argumentosMaven } finally { Pop-Location }
$jar = "$Nombre-$version.jar"
if (-not (Test-Path (Join-Path $Destino "app\$jar"))) { throw "No se generó $jar en $Destino\app." }

Paso 'Generando el icono'
$icono = Join-Path $Destino "$Nombre.ico"
Generar-Icono (Join-Path $Raiz 'src\main\resources\org\gestionComercio\images\srg_ico.png') $icono

Paso 'Armando la aplicación con jpackage'
Ejecutar (Join-Path $jdk 'bin\jpackage.exe') @(
    '--type', 'app-image',
    '--name', $Nombre,
    '--app-version', $version,
    '--vendor', 'SRG Soft',
    '--description', 'Gestión comercial',
    '--icon', $icono,
    '--input', (Join-Path $Destino 'app'),
    '--main-jar', $jar,
    '--main-class', 'org.gestionComercio.Lanzador',
    '--add-modules', $Modulos,
    '--jlink-options', '--strip-debug --no-header-files --no-man-pages --strip-native-commands',
    '--dest', (Join-Path $Destino 'imagen')
)
$imagen = Join-Path $Destino "imagen\$Nombre"

Paso 'Preparando las herramientas de PostgreSQL'
$pgsqlBin = Join-Path $Destino 'pgsql\bin'
Preparar-HerramientasPostgres $jdk $pgsqlBin

Paso 'Instalador de PostgreSQL'
$instaladorPostgres = Obtener-InstaladorPostgres

Paso 'Compilando el instalador con Inno Setup'
$salida = Join-Path $Destino 'salida'
Ejecutar $iscc @(
    '/Qp',
    "/DVersion=$version",
    "/DImagenApp=$imagen",
    "/DPgsqlBin=$pgsqlBin",
    "/DInstaladorPostgres=$instaladorPostgres",
    "/DIcono=$icono",
    "/DSalida=$salida",
    (Join-Path $PSScriptRoot "$Nombre.iss")
)

Paso 'Generando el manual de usuario en PDF'
$manual = Join-Path $salida "Manual de usuario - $Nombre $version.pdf"
Ejecutar (Join-Path $jdk 'bin\java.exe') @(
    '-cp', (Join-Path $Destino 'app\*'),
    'org.gestionComercio.manual.GeneradorManualPdf', $manual, $version
)

$resultado = Join-Path $salida "$Nombre-$version-instalador.exe"
Write-Host "`nListo: $resultado ($([Math]::Round((Get-Item $resultado).Length / 1MB)) MB)" -ForegroundColor Green
Write-Host "Manual: $manual" -ForegroundColor Green
