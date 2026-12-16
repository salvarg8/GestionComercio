<#
.SYNOPSIS
    Configura una PC de GestionComercio durante la instalación (COM34).

.DESCRIPTION
    Lo ejecuta el instalador (GestionComercio.iss) con permisos de administrador,
    después de copiar la aplicación. Se puede volver a ejecutar a mano desde
    "<carpeta de la aplicación>\instalador" para reparar una instalación.

    Modo Servidor (o PC única):
      - Instala PostgreSQL 17 como servicio de Windows con el instalador oficial
        (o usa uno ya instalado en esta PC).
      - Crea el usuario de la aplicación (gestion_app) con una contraseña generada
        y la base gestion_comercio, de la que es dueño.
      - Deja PostgreSQL escuchando en la red, pero en pg_hba.conf sólo admite al
        usuario de la aplicación desde la red local (samenet), y abre el puerto en
        el firewall de Windows sólo para la subred local.
      - Configura el inicio automático del servicio.
      - Genera conexion.properties (perfil prod, COM33) con las copias
        automáticas activadas.

    Modo Terminal (PC adicional):
      - Genera conexion.properties apuntando a la PC servidor.

    Las contraseñas no se pasan por la línea de comandos: llegan en variables de
    entorno (GC_CLAVE_APP: la del usuario de la aplicación, en modo Terminal;
    GC_CLAVE_POSTGRES: la del superusuario de un PostgreSQL existente) y a psql
    por PGPASSWORD y la entrada estándar.

    Devuelve 0 si terminó bien. Deja el detalle en <Datos>\logs\instalacion.log
    (sin contraseñas) y un resumen para mostrar al final de la instalación.
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory)] [ValidateSet('Servidor', 'Terminal')] [string] $Modo,
    [Parameter(Mandatory)] [string] $AppDir,
    [string] $Datos = (Join-Path $env:ProgramData 'GestionComercio'),
    [string] $Resumen,

    # Terminal: PC servidor.
    [string] $Servidor,
    [int] $Puerto = 5432,

    # Servidor: instalar PostgreSQL con este instalador, o usar el existente.
    [string] $InstaladorPostgres,
    [string] $Superusuario = 'postgres',
    [string] $PostgresBin,

    [string] $Base = 'gestion_comercio',
    [string] $Usuario = 'gestion_app'
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version 3

$ReglaFirewall = 'GestionComercio - PostgreSQL'
$ServicioNuevo = 'postgresql-x64-17'
$CarpetaPostgresNuevo = Join-Path $env:ProgramFiles 'PostgreSQL\17'
$Psql = Join-Path $AppDir 'pgsql\bin\psql.exe'
$Avisos = New-Object System.Collections.Generic.List[string]

# ---------------------------------------------------------------- utilidades

function Escribir-Log([string] $Texto) {
    $linea = '{0:yyyy-MM-dd HH:mm:ss}  {1}' -f (Get-Date), $Texto
    Add-Content -Path $script:Log -Value $linea -Encoding UTF8
    Write-Host $linea
}

function Nueva-Clave([int] $Largo = 24) {
    # Sólo letras y números: se pueden escribir sin problemas en SQL, en
    # .properties y a mano en una terminal. Sin caracteres que se confunden (0/O, 1/l/I).
    $caracteres = 'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789'.ToCharArray()
    $bytes = New-Object byte[] ($Largo * 4)
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    $clave = New-Object System.Text.StringBuilder
    for ($i = 0; $i -lt $Largo; $i++) {
        $n = [BitConverter]::ToUInt32($bytes, $i * 4)
        [void] $clave.Append($caracteres[$n % $caracteres.Length])
    }
    $clave.ToString()
}

# Valor para un .properties de Java (ISO-8859-1: lo demás va como \uXXXX).
function Escapar-Propiedad([string] $Valor) {
    $sb = New-Object System.Text.StringBuilder
    for ($i = 0; $i -lt $Valor.Length; $i++) {
        $c = $Valor[$i]
        switch ($c) {
            '\' { [void] $sb.Append('\\'); continue }
            "`t" { [void] $sb.Append('\t'); continue }
            "`n" { [void] $sb.Append('\n'); continue }
            "`r" { [void] $sb.Append('\r'); continue }
            default {
                if ($i -eq 0 -and ($c -eq ' ' -or $c -eq '#' -or $c -eq '!')) {
                    [void] $sb.Append('\').Append($c)
                } elseif ([int] $c -lt 0x20 -or [int] $c -gt 0x7E) {
                    [void] $sb.AppendFormat('\u{0:X4}', [int] $c)
                } else {
                    [void] $sb.Append($c)
                }
            }
        }
    }
    $sb.ToString()
}

function Escribir-Conexion([System.Collections.Specialized.OrderedDictionary] $Valores) {
    $archivo = Join-Path $Datos 'conexion.properties'
    $lineas = @(
        '# Conexion a la base de datos de GestionComercio (perfil prod).',
        '# Lo genero el instalador. Contiene la contrasena: no compartir.'
    )
    foreach ($clave in $Valores.Keys) {
        $lineas += '{0}={1}' -f $clave, (Escapar-Propiedad ([string] $Valores[$clave]))
    }
    [System.IO.File]::WriteAllLines($archivo, [string[]] $lineas, [System.Text.Encoding]::GetEncoding('ISO-8859-1'))
    Escribir-Log "Se generó $archivo."
}

# Ejecuta SQL con psql como superusuario (el SQL va por la entrada estándar).
function Ejecutar-Sql([string] $Sql, [string] $BaseDestino = 'postgres') {
    $env:PGPASSWORD = $script:ClavePostgres
    $env:PGCLIENTENCODING = 'UTF8'
    # Con 'Stop', PowerShell 5.1 corta ante cualquier línea de stderr de psql (avisos incluidos).
    $ErrorActionPreference = 'Continue'
    try {
        $salida = $Sql | & $Psql -X -q -t -A -v ON_ERROR_STOP=1 -h localhost -p $Puerto -U $Superusuario -d $BaseDestino -f - 2>&1
        $codigo = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = 'Stop'
        Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
    }
    if ($codigo -ne 0) {
        throw "psql terminó con código ${codigo}: $($salida -join ' ')"
    }
    ($salida | ForEach-Object { "$_" }) -join "`n"
}

function Puerto-EnUso([int] $Numero) {
    $cliente = New-Object System.Net.Sockets.TcpClient
    try {
        $intento = $cliente.BeginConnect('127.0.0.1', $Numero, $null, $null)
        $intento.AsyncWaitHandle.WaitOne(1500) -and $cliente.Connected
    } catch {
        $false
    } finally {
        $cliente.Close()
    }
}

function Esperar-Postgres {
    for ($i = 0; $i -lt 60; $i++) {
        if (Puerto-EnUso $Puerto) { return }
        Start-Sleep -Seconds 2
    }
    throw "PostgreSQL no responde en el puerto $Puerto."
}

# Servicio de Windows que corre el PostgreSQL de este puerto (o el único que haya).
function Buscar-ServicioPostgres {
    $servicios = @(Get-CimInstance Win32_Service | Where-Object { $_.PathName -match 'pg_ctl' })
    if ($servicios.Count -eq 1) { return $servicios[0].Name }
    $nuevo = $servicios | Where-Object { $_.Name -eq $ServicioNuevo }
    if ($nuevo) { return $nuevo.Name }
    return $null
}

function Dar-PermisoDeEscrituraALosUsuarios([string] $Carpeta) {
    # Usuarios (S-1-5-32-545): la aplicación corrige conexion.properties y
    # escribe logs, logos y copias con el usuario de Windows de cada uno.
    # Sin /T: lo heredan los archivos que heredan permisos (no postgres-administrador.txt).
    & icacls.exe $Carpeta /grant '*S-1-5-32-545:(OI)(CI)M' /C /Q | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "No se pudieron dar permisos sobre $Carpeta (icacls: $LASTEXITCODE)." }
}

function Guardar-Restringido([string] $Archivo, [string[]] $Lineas) {
    [System.IO.File]::WriteAllLines($Archivo, $Lineas, (New-Object System.Text.UTF8Encoding $true))
    # Sólo Administradores (S-1-5-32-544) y SYSTEM (S-1-5-18).
    & icacls.exe $Archivo /inheritance:r /grant:r '*S-1-5-32-544:F' '*S-1-5-18:F' /Q | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "No se pudieron restringir los permisos de $Archivo." }
}

# ---------------------------------------------------------------- servidor

function Instalar-Postgres {

    if (Puerto-EnUso $Puerto) {
        throw "El puerto $Puerto ya está en uso en esta PC: probablemente ya hay un PostgreSQL instalado. " +
              "Volvé a ejecutar el instalador y elegí ""Usar un PostgreSQL ya instalado""."
    }

    $script:ClavePostgres = Nueva-Clave
    $opciones = Join-Path $env:TEMP ('gc-postgres-{0}.txt' -f [guid]::NewGuid())
    try {
        # El archivo de opciones evita pasar la contraseña por la línea de comandos.
        [System.IO.File]::WriteAllLines($opciones, [string[]] @(
            'mode=unattended',
            'unattendedmodeui=none',
            "prefix=$CarpetaPostgresNuevo",
            "datadir=$(Join-Path $CarpetaPostgresNuevo 'data')",
            'superaccount=postgres',
            "superpassword=$script:ClavePostgres",
            "serverport=$Puerto",
            "servicename=$ServicioNuevo",
            'enable-components=server,commandlinetools',
            'disable-components=pgAdmin,stackbuilder',
            'install_runtimes=1'
        ), (New-Object System.Text.UTF8Encoding $false))

        Escribir-Log "Instalando PostgreSQL ($InstaladorPostgres) en $CarpetaPostgresNuevo..."
        $proceso = Start-Process -FilePath $InstaladorPostgres -ArgumentList @('--optionfile', "`"$opciones`"") -Wait -PassThru
        if ($proceso.ExitCode -ne 0) {
            throw "El instalador de PostgreSQL terminó con código $($proceso.ExitCode). " +
                  "Su registro está en $env:TEMP (install-postgresql.log / bitrock_installer*.log)."
        }
    } finally {
        Remove-Item $opciones -Force -ErrorAction SilentlyContinue
    }

    $script:Superusuario = 'postgres'
    $script:PostgresBin = Join-Path $CarpetaPostgresNuevo 'bin'

    # La guarda sólo para los administradores: hace falta para mantenimiento
    # (por ejemplo, actualizar PostgreSQL), no para usar la aplicación.
    $archivo = Join-Path $Datos 'postgres-administrador.txt'
    Guardar-Restringido $archivo @(
        'Superusuario de PostgreSQL de GestionComercio (lo genero el instalador).',
        "Servicio: $ServicioNuevo   Puerto: $Puerto   Carpeta: $CarpetaPostgresNuevo",
        'Usuario: postgres',
        "Contrasena: $script:ClavePostgres"
    )
    $script:ArchivoSuperusuario = $archivo
    Escribir-Log "PostgreSQL instalado. La contraseña del superusuario quedó en $archivo (sólo administradores)."
}

function Configurar-BaseYUsuario {

    $existeRol = (Ejecutar-Sql "SELECT count(*) FROM pg_roles WHERE rolname = '$Usuario';").Trim() -eq '1'
    $duenio = (Ejecutar-Sql "SELECT pg_get_userbyid(datdba) FROM pg_database WHERE datname = '$Base';").Trim()
    $existeBase = $duenio -ne ''

    # Una base de otro dueño no se toca: sus tablas no serían del usuario de la aplicación.
    if ($existeBase -and $duenio -ne $Usuario) {
        throw "Ya existe una base $Base en este servidor y su dueño es $duenio, no $Usuario. " +
              'No se modificó. Para usarla, pasá sus objetos a ese usuario (REASSIGN OWNED) o renombrala, y volvé a instalar.'
    }

    # Sin SUPERUSER, CREATEDB ni CREATEROLE: el usuario de la aplicación sólo es dueño de su base.
    if ($existeRol) {
        Ejecutar-Sql "ALTER ROLE $Usuario WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD '$script:ClaveApp';" | Out-Null
        Escribir-Log "El usuario $Usuario ya existía: se le asignó una contraseña nueva."
    } else {
        Ejecutar-Sql "CREATE ROLE $Usuario WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD '$script:ClaveApp';" | Out-Null
        Escribir-Log "Se creó el usuario $Usuario."
    }

    if ($existeBase) {
        # Datos de una instalación anterior: se conservan. Las migraciones de
        # Flyway las aplica la aplicación al arrancar.
        Escribir-Log "La base $Base ya existía: se conserva."
        $script:Avisos.Add("La base $Base ya existía en este servidor: se conservaron sus datos.")
    } else {
        Ejecutar-Sql "CREATE DATABASE $Base OWNER $Usuario ENCODING 'UTF8' TEMPLATE template0;" | Out-Null
        # La restauración de copias renombra el esquema public: lo tiene que poder hacer el dueño de la base.
        Ejecutar-Sql "ALTER SCHEMA public OWNER TO $Usuario;" $Base | Out-Null
        Escribir-Log "Se creó la base $Base."
    }

    # Sólo el usuario de la aplicación (y los superusuarios) se conectan a la base.
    Ejecutar-Sql "REVOKE CONNECT, TEMPORARY ON DATABASE $Base FROM PUBLIC; GRANT CONNECT, TEMPORARY ON DATABASE $Base TO $Usuario;" | Out-Null
}

function Configurar-Red {

    $reiniciar = $false

    $escucha = (Ejecutar-Sql 'SHOW listen_addresses;').Trim()
    if ($escucha -ne '*' -and $escucha -notmatch '0\.0\.0\.0') {
        Ejecutar-Sql "ALTER SYSTEM SET listen_addresses = '*';" | Out-Null
        Escribir-Log "listen_addresses era '$escucha': pasa a '*' (el acceso lo limitan pg_hba.conf y el firewall)."
        $reiniciar = $true
    }

    # pg_hba.conf: el usuario de la aplicación entra a su base sólo desde la
    # red local (samenet: las subredes de esta PC) y con scram-sha-256.
    $hba = (Ejecutar-Sql 'SHOW hba_file;').Trim()
    $marca = '# GestionComercio (instalador COM34)'
    $contenido = Get-Content -Path $hba -Raw
    if ($contenido -notmatch [regex]::Escape($marca)) {
        $bloque = @(
            '',
            $marca,
            '# Las PC del comercio, sólo desde la red local de este servidor.',
            ('host    {0,-20} {1,-20} samenet                 scram-sha-256' -f $Base, $Usuario)
        )
        Add-Content -Path $hba -Value $bloque -Encoding ASCII
        Escribir-Log "Se agregó el acceso desde la red local en $hba."
    }

    # La contraseña nueva del usuario se guarda cifrada con scram-sha-256 (por defecto desde PostgreSQL 14).
    $cifrado = (Ejecutar-Sql 'SHOW password_encryption;').Trim()
    if ($cifrado -ne 'scram-sha-256') {
        $script:Avisos.Add("password_encryption del servidor es '$cifrado': conviene usar scram-sha-256.")
    }

    if ($reiniciar) {
        $servicio = Buscar-ServicioPostgres
        if (-not $servicio) { throw 'No se encontró el servicio de PostgreSQL para reiniciarlo.' }
        Escribir-Log "Reiniciando el servicio $servicio..."
        Restart-Service -Name $servicio -Force
        Esperar-Postgres
    } else {
        Ejecutar-Sql 'SELECT pg_reload_conf();' | Out-Null
    }

    # Reglas que dejan entrar desde cualquier dirección: no las agregó el instalador, sólo se avisa.
    $abiertas = (Ejecutar-Sql ("SELECT count(*) FROM pg_hba_file_rules WHERE type LIKE 'host%' AND error IS NULL " +
            "AND (address = 'all' OR netmask IN ('0.0.0.0', '::'));")).Trim()
    if ($abiertas -ne '0') {
        $script:Avisos.Add("pg_hba.conf ($hba) tiene $abiertas regla(s) que admiten conexiones desde cualquier dirección. " +
                'El firewall las limita a la red local, pero conviene revisarlas.')
    }

    # Firewall de Windows: el puerto de PostgreSQL sólo para la subred local.
    Get-NetFirewallRule -DisplayName $ReglaFirewall -ErrorAction SilentlyContinue | Remove-NetFirewallRule
    New-NetFirewallRule -DisplayName $ReglaFirewall `
        -Description 'PostgreSQL de GestionComercio: sólo PC de la red local (lo creó el instalador).' `
        -Direction Inbound -Action Allow -Protocol TCP -LocalPort $Puerto `
        -RemoteAddress LocalSubnet -Profile Any | Out-Null
    Escribir-Log "Firewall: regla '$ReglaFirewall' (TCP $Puerto, sólo subred local)."
}

function Configurar-Servicio {
    $servicio = Buscar-ServicioPostgres
    if (-not $servicio) {
        $script:Avisos.Add('No se encontró el servicio de Windows de PostgreSQL: verificá que inicie automáticamente.')
        return
    }
    Set-Service -Name $servicio -StartupType Automatic
    if ((Get-Service -Name $servicio).Status -ne 'Running') { Start-Service -Name $servicio }
    Escribir-Log "Servicio $servicio con inicio automático."
}

function Direcciones-Locales {
    try {
        @(Get-NetIPAddress -AddressFamily IPv4 -ErrorAction Stop |
            Where-Object { $_.IPAddress -notlike '127.*' -and $_.IPAddress -notlike '169.254.*' } |
            ForEach-Object { $_.IPAddress })
    } catch {
        @()
    }
}

function Configurar-Servidor {

    if ($InstaladorPostgres) {
        Instalar-Postgres
    } else {
        $script:ClavePostgres = $env:GC_CLAVE_POSTGRES
        if (-not $script:ClavePostgres) { throw 'Falta la contraseña del superusuario de PostgreSQL (GC_CLAVE_POSTGRES).' }
        Escribir-Log "Usando el PostgreSQL existente (puerto $Puerto, superusuario $Superusuario)."
    }

    Esperar-Postgres
    $version = (Ejecutar-Sql 'SHOW server_version;').Trim()
    Escribir-Log "Conectado a PostgreSQL $version."

    $script:ClaveApp = Nueva-Clave
    Configurar-BaseYUsuario
    Configurar-Red
    Configurar-Servicio

    $valores = [ordered] @{
        'db.servidor'       = 'localhost'
        'db.puerto'         = $Puerto
        'db.base'           = $Base
        'db.usuario'        = $Usuario
        'db.contrasena'     = $script:ClaveApp
        # PC servidor: una copia por día y otra después de cada cierre de caja.
        'backup.automatico' = 'true'
    }
    # pg_dump/pg_restore de la misma versión que el servidor.
    if ($script:PostgresBin -and (Test-Path (Join-Path $script:PostgresBin 'pg_dump.exe'))) {
        $valores['backup.herramientas'] = $script:PostgresBin.Replace('\', '/')
    }
    Escribir-Conexion $valores

    $ips = Direcciones-Locales
    $texto = @(
        'Esta PC quedó como SERVIDOR de GestionComercio.',
        '',
        'Para instalar las demás PC (modo Terminal) se necesitan estos datos:',
        '',
        "   Servidor:   $env:COMPUTERNAME" + $(if ($ips) { "   (IP: $($ips -join ', '))" } else { '' }),
        "   Puerto:     $Puerto",
        "   Clave de conexión:   $script:ClaveApp",
        '',
        "La clave también está en $(Join-Path $Datos 'conexion.properties').",
        'Conviene que el servidor tenga una IP fija (reservada en el router).'
    )
    if ($script:ArchivoSuperusuario) {
        $texto += ''
        $texto += "La contraseña del superusuario de PostgreSQL (postgres) quedó en $script:ArchivoSuperusuario (sólo administradores)."
    }
    $texto
}

# ---------------------------------------------------------------- terminal

function Configurar-Terminal {

    if (-not $Servidor) { throw 'Falta la dirección de la PC servidor.' }
    $clave = $env:GC_CLAVE_APP
    if (-not $clave) { throw 'Falta la clave de conexión (GC_CLAVE_APP).' }

    Escribir-Conexion ([ordered] @{
        'db.servidor'   = $Servidor
        'db.puerto'     = $Puerto
        'db.base'       = $Base
        'db.usuario'    = $Usuario
        'db.contrasena' = $clave
    })

    $texto = @(
        'Esta PC quedó como TERMINAL de GestionComercio.',
        '',
        "   Servidor:   $Servidor",
        "   Puerto:     $Puerto",
        ''
    )

    # Prueba rápida: si el servidor no responde, la aplicación lo explica al abrirla y deja corregir los datos.
    $env:PGPASSWORD = $clave
    $env:PGCONNECT_TIMEOUT = '10'
    $ErrorActionPreference = 'Continue'
    try {
        & $Psql -X -q -t -A -h $Servidor -p $Puerto -U $Usuario -d $Base -c 'SELECT 1' 2>&1 | Out-Null
        $ok = $LASTEXITCODE -eq 0
    } catch {
        $ok = $false
    } finally {
        $ErrorActionPreference = 'Stop'
        Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
    }
    if ($ok) {
        Escribir-Log "Prueba de conexión con $Servidor`:$Puerto correcta."
        $texto += 'Se probó la conexión con el servidor: funciona.'
    } else {
        Escribir-Log "La prueba de conexión con $Servidor`:$Puerto falló."
        $texto += 'No se pudo conectar con el servidor ahora. Al abrir la aplicación se pueden revisar y corregir los datos.'
        $texto += 'Verificá que la PC servidor esté encendida y en la misma red, y que la clave de conexión sea la correcta.'
    }
    $texto
}

# ---------------------------------------------------------------- principal

New-Item -ItemType Directory -Force -Path (Join-Path $Datos 'logs') | Out-Null
$script:Log = Join-Path $Datos 'logs\instalacion.log'
$script:ClavePostgres = $null
$script:ClaveApp = $null
$script:ArchivoSuperusuario = $null

$codigo = 0
try {
    Escribir-Log "---- Configuración en modo $Modo (aplicación en $AppDir) ----"
    if (-not (Test-Path $Psql)) { throw "No se encontró $Psql." }

    Dar-PermisoDeEscrituraALosUsuarios $Datos

    $texto = if ($Modo -eq 'Servidor') { Configurar-Servidor } else { Configurar-Terminal }

    if ($Avisos.Count -gt 0) {
        $texto += ''
        $texto += 'Avisos:'
        $Avisos | ForEach-Object { $texto += " - $_"; Escribir-Log "Aviso: $_" }
    }
    Escribir-Log 'Configuración terminada.'

} catch {
    $codigo = 1
    $mensaje = $_.Exception.Message
    Escribir-Log "ERROR: $mensaje"
    $texto = @(
        'La aplicación se instaló, pero no se pudo completar la configuración:',
        '',
        "   $mensaje",
        '',
        "Detalle en $script:Log.",
        "Se puede reintentar ejecutando de nuevo el instalador, o $(Join-Path $AppDir 'instalador\configurar-instalacion.ps1')."
    )
}

if ($Resumen) {
    [System.IO.File]::WriteAllLines($Resumen, [string[]] $texto, (New-Object System.Text.UTF8Encoding $true))
}
exit $codigo
