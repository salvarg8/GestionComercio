; Instalador de GestionComercio (COM34). Lo compila construir-instalador.ps1,
; que arma antes la imagen de la aplicación con jpackage (incluye el runtime de
; Java) y le pasa estas definiciones:
;
;   Version            versión de la aplicación (la del pom.xml)
;   ImagenApp          carpeta de la imagen de jpackage (GestionComercio.exe, app, runtime)
;   PgsqlBin           psql, pg_dump y pg_restore que se instalan con la aplicación
;   InstaladorPostgres instalador oficial de PostgreSQL 17 (EDB)
;   Icono              icono de la aplicación (.ico)
;   Salida             carpeta donde queda el instalador
;
; Modos:
;   - Servidor (o PC única): instala PostgreSQL (o usa uno existente), crea la
;     base y el usuario de la aplicación, abre el firewall sólo a la red local.
;   - Terminal (PC adicional): sólo la aplicación, apuntando a la PC servidor.
; Si la PC ya tiene conexion.properties es una actualización: sólo se
; reemplaza la aplicación y se conservan la configuración y los datos (las
; migraciones de Flyway se aplican al abrirla).

#ifndef Version
  #error Falta /DVersion: compilar con construir-instalador.ps1
#endif

#define Nombre "GestionComercio"
#define Ejecutable "GestionComercio.exe"
#define PuertoPorDefecto 5432

[Setup]
; No cambiar el AppId: identifica la instalación para actualizarla.
AppId={{6C1E9F4A-3B57-4E2D-9A1C-2F8B7D5E4C31}
AppName={#Nombre}
AppVersion={#Version}
AppVerName={#Nombre} {#Version}
AppPublisher=SRG Soft
VersionInfoVersion={#Version}
DefaultDirName={autopf}\{#Nombre}
DisableProgramGroupPage=yes
DisableDirPage=auto
PrivilegesRequired=admin
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0
OutputDir={#Salida}
OutputBaseFilename={#Nombre}-{#Version}-instalador
SetupIconFile={#Icono}
UninstallDisplayIcon={app}\{#Ejecutable}
UninstallDisplayName={#Nombre}
Compression=lzma2
SolidCompression=yes
WizardStyle=modern
CloseApplications=yes
RestartApplications=no
ShowLanguageDialog=no

[Languages]
Name: "es"; MessagesFile: "compiler:Languages\Spanish.isl"

[Tasks]
Name: "escritorio"; Description: "Crear un acceso directo en el escritorio"; GroupDescription: "Accesos directos:"

[InstallDelete]
; Los jar y el runtime de la versión anterior: si no, quedarían los que ya no se usan.
Type: filesandordirs; Name: "{app}\app"
Type: filesandordirs; Name: "{app}\runtime"

[Files]
Source: "{#ImagenApp}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs
; Copias de seguridad (pg_dump, pg_restore) y configuración (psql), en todas las PC.
Source: "{#PgsqlBin}\*"; DestDir: "{app}\pgsql\bin"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "configurar-instalacion.ps1"; DestDir: "{app}\instalador"; Flags: ignoreversion
Source: "{#InstaladorPostgres}"; DestDir: "{tmp}"; DestName: "instalar-postgresql.exe"; Flags: deleteafterinstall; Check: DebeInstalarPostgres

[Icons]
Name: "{autoprograms}\{#Nombre}"; Filename: "{app}\{#Ejecutable}"; WorkingDir: "{app}"
Name: "{autodesktop}\{#Nombre}"; Filename: "{app}\{#Ejecutable}"; WorkingDir: "{app}"; Tasks: escritorio

[Run]
Filename: "{app}\{#Ejecutable}"; Description: "Abrir {#Nombre}"; WorkingDir: "{app}"; Flags: nowait postinstall skipifsilent

[UninstallDelete]
Type: filesandordirs; Name: "{app}\instalador"

[Messages]
es.FinishedLabel=La instalación de [name] terminó. Se puede abrir desde el acceso directo.

[Code]
const
  CLAVE_POSTGRES = 'SOFTWARE\PostgreSQL\Installations';
  SERVICIOS_POSTGRES = 'SOFTWARE\PostgreSQL\Services';

var
  PaginaModo: TInputOptionWizardPage;
  PaginaPostgres: TInputOptionWizardPage;
  PaginaPostgresExistente: TInputQueryWizardPage;
  PaginaTerminal: TInputQueryWizardPage;
  PaginaResumen: TOutputMsgMemoWizardPage;

  EsActualizacion: Boolean;
  PostgresDetectado: Boolean;
  PostgresDetectadoBin: String;
  PostgresDetectadoPuerto: String;
  PostgresDetectadoVersion: String;
  TextoResumen: String;

function SetEnvironmentVariable(lpName: String; lpValue: String): BOOL;
  external 'SetEnvironmentVariableW@kernel32.dll stdcall';

function ArchivoConexion: String;
begin
  Result := ExpandConstant('{commonappdata}\{#Nombre}\conexion.properties');
end;

function EsServidor: Boolean;
begin
  Result := PaginaModo.SelectedValueIndex = 0;
end;

function UsaPostgresExistente: Boolean;
begin
  Result := PaginaPostgres.SelectedValueIndex = 1;
end;

{ Check de [Files]: el instalador de PostgreSQL sólo se extrae si se va a usar. }
function DebeInstalarPostgres: Boolean;
begin
  Result := (not EsActualizacion) and EsServidor and (not UsaPostgresExistente);
end;

{ PostgreSQL instalado con el instalador de EDB: el de versión más alta. }
procedure DetectarPostgres;
var
  Instalaciones: TArrayOfString;
  I: Integer;
  Base, Version, Puerto: String;
  PuertoNumero: Cardinal;
begin
  PostgresDetectado := False;
  if not RegGetSubkeyNames(HKLM64, CLAVE_POSTGRES, Instalaciones) then
    Exit;
  for I := 0 to GetArrayLength(Instalaciones) - 1 do
  begin
    if RegQueryStringValue(HKLM64, CLAVE_POSTGRES + '\' + Instalaciones[I], 'Base Directory', Base) then
    begin
      Version := '';
      RegQueryStringValue(HKLM64, CLAVE_POSTGRES + '\' + Instalaciones[I], 'Version', Version);
      if (not PostgresDetectado) or (CompareStr(Version, PostgresDetectadoVersion) > 0) then
      begin
        { El instalador de EDB guarda el puerto como DWORD. }
        if RegQueryDWordValue(HKLM64, SERVICIOS_POSTGRES + '\' + Instalaciones[I], 'Port', PuertoNumero) then
          Puerto := IntToStr(PuertoNumero)
        else if not RegQueryStringValue(HKLM64, SERVICIOS_POSTGRES + '\' + Instalaciones[I], 'Port', Puerto) then
          Puerto := '{#PuertoPorDefecto}';
        PostgresDetectado := True;
        PostgresDetectadoBin := AddBackslash(Base) + 'bin';
        PostgresDetectadoVersion := Version;
        PostgresDetectadoPuerto := Puerto;
      end;
    end;
  end;
end;

procedure InitializeWizard;
begin
  EsActualizacion := FileExists(ArchivoConexion);
  DetectarPostgres;

  PaginaModo := CreateInputOptionPage(wpSelectDir,
    'Tipo de instalación', '¿Qué función cumple esta PC en el comercio?',
    'Si el comercio tiene una sola PC, o ésta es la que guarda los datos, elegí Servidor. ' +
    'Las demás PC (cajas, depósito) se instalan como Terminal y se conectan al servidor por la red local.',
    True, False);
  PaginaModo.Add('Servidor o PC única: instala la base de datos (PostgreSQL) en esta PC');
  PaginaModo.Add('Terminal: se conecta a la base de datos de otra PC (el servidor)');
  PaginaModo.SelectedValueIndex := 0;

  PaginaPostgres := CreateInputOptionPage(PaginaModo.ID,
    'Base de datos', 'PostgreSQL en esta PC',
    'GestionComercio guarda los datos en PostgreSQL, que queda instalado como servicio de Windows ' +
    'y arranca solo al encender la PC.',
    True, False);
  PaginaPostgres.Add('Instalar PostgreSQL 17 (recomendado)');
  PaginaPostgres.Add('Usar un PostgreSQL ya instalado en esta PC');
  if PostgresDetectado then
  begin
    PaginaPostgres.SelectedValueIndex := 1;
    PaginaPostgres.SubCaptionLabel.Caption := PaginaPostgres.SubCaptionLabel.Caption + #13#10#13#10 +
      'Se encontró PostgreSQL ' + PostgresDetectadoVersion + ' instalado en esta PC.';
  end
  else
    PaginaPostgres.SelectedValueIndex := 0;

  PaginaPostgresExistente := CreateInputQueryPage(PaginaPostgres.ID,
    'Base de datos', 'PostgreSQL ya instalado',
    'Se crearán la base gestion_comercio y su usuario (gestion_app) con una contraseña generada. ' +
    'Para eso se necesita el superusuario de PostgreSQL; su contraseña no se guarda.');
  PaginaPostgresExistente.Add('Puerto:', False);
  PaginaPostgresExistente.Add('Superusuario:', False);
  PaginaPostgresExistente.Add('Contraseña del superusuario:', True);
  if PostgresDetectado then
    PaginaPostgresExistente.Values[0] := PostgresDetectadoPuerto
  else
    PaginaPostgresExistente.Values[0] := '{#PuertoPorDefecto}';
  PaginaPostgresExistente.Values[1] := 'postgres';

  PaginaTerminal := CreateInputQueryPage(PaginaModo.ID,
    'Conexión con el servidor', '¿Dónde está la base de datos?',
    'Ingresá el nombre o la dirección IP de la PC servidor y la clave de conexión. ' +
    'Ambos datos se muestran al terminar la instalación del servidor (la clave también está en ' +
    'C:\ProgramData\GestionComercio\conexion.properties de esa PC).');
  PaginaTerminal.Add('Servidor (nombre o IP, por ejemplo 192.168.0.10):', False);
  PaginaTerminal.Add('Puerto:', False);
  PaginaTerminal.Add('Clave de conexión:', True);
  PaginaTerminal.Values[1] := '{#PuertoPorDefecto}';

  PaginaResumen := CreateOutputMsgMemoPage(wpInstalling,
    'Configuración', 'Datos de esta instalación',
    'Guardá estos datos: se necesitan para instalar las demás PC.', '');
end;

function ShouldSkipPage(PageID: Integer): Boolean;
begin
  Result := False;
  if EsActualizacion and ((PageID = PaginaModo.ID) or (PageID = PaginaPostgres.ID) or
     (PageID = PaginaPostgresExistente.ID) or (PageID = PaginaTerminal.ID) or (PageID = PaginaResumen.ID)) then
    Result := True
  else if PageID = PaginaPostgres.ID then
    Result := not EsServidor
  else if PageID = PaginaPostgresExistente.ID then
    Result := not (EsServidor and UsaPostgresExistente)
  else if PageID = PaginaTerminal.ID then
    Result := EsServidor
  else if PageID = PaginaResumen.ID then
    Result := TextoResumen = '';
end;

function PuertoValido(Texto: String): Boolean;
var
  N: Integer;
begin
  N := StrToIntDef(Trim(Texto), -1);
  Result := (N > 0) and (N < 65536);
end;

function NextButtonClick(CurPageID: Integer): Boolean;
begin
  Result := True;
  if CurPageID = PaginaPostgresExistente.ID then
  begin
    if not PuertoValido(PaginaPostgresExistente.Values[0]) then
    begin
      MsgBox('El puerto no es válido.', mbError, MB_OK);
      Result := False;
    end
    else if (Trim(PaginaPostgresExistente.Values[1]) = '') or (PaginaPostgresExistente.Values[2] = '') then
    begin
      MsgBox('Ingresá el superusuario de PostgreSQL y su contraseña.', mbError, MB_OK);
      Result := False;
    end;
  end
  else if CurPageID = PaginaTerminal.ID then
  begin
    if Trim(PaginaTerminal.Values[0]) = '' then
    begin
      MsgBox('Ingresá el nombre o la dirección IP de la PC servidor.', mbError, MB_OK);
      Result := False;
    end
    else if not PuertoValido(PaginaTerminal.Values[1]) then
    begin
      MsgBox('El puerto no es válido.', mbError, MB_OK);
      Result := False;
    end
    else if PaginaTerminal.Values[2] = '' then
    begin
      MsgBox('Ingresá la clave de conexión que mostró la instalación del servidor.', mbError, MB_OK);
      Result := False;
    end;
  end;
end;

function UpdateReadyMemo(Space, NewLine, MemoUserInfoInfo, MemoDirInfo, MemoTypeInfo,
  MemoComponentsInfo, MemoGroupInfo, MemoTasksInfo: String): String;
begin
  Result := MemoDirInfo + NewLine + NewLine;
  if EsActualizacion then
    Result := Result + 'Actualización a la versión {#Version}:' + NewLine + Space +
      'se conservan la configuración de esta PC y los datos.' + NewLine +
      Space + 'La base se actualiza al abrir la aplicación.'
  else if EsServidor then
  begin
    Result := Result + 'Tipo de instalación:' + NewLine + Space + 'Servidor o PC única' + NewLine;
    if UsaPostgresExistente then
      Result := Result + Space + 'Usa el PostgreSQL instalado (puerto ' + Trim(PaginaPostgresExistente.Values[0]) + ')'
    else
      Result := Result + Space + 'Instala PostgreSQL 17 (puede tardar unos minutos)';
    Result := Result + NewLine + Space + 'Firewall: PostgreSQL sólo accesible desde la red local';
  end
  else
    Result := Result + 'Tipo de instalación:' + NewLine + Space + 'Terminal, conectada a ' +
      Trim(PaginaTerminal.Values[0]) + ':' + Trim(PaginaTerminal.Values[1]);
  if MemoTasksInfo <> '' then
    Result := Result + NewLine + NewLine + MemoTasksInfo;
end;

function ComillasPs(Texto: String): String;
begin
  StringChangeEx(Texto, '"', '\"', True);
  Result := '"' + Texto + '"';
end;

procedure Configurar;
var
  Parametros, ArchivoResumen: String;
  Lineas: TArrayOfString;
  I, Codigo: Integer;
begin
  ArchivoResumen := ExpandConstant('{tmp}\resumen.txt');
  Parametros := '-NoProfile -NonInteractive -ExecutionPolicy Bypass -File ' +
    ComillasPs(ExpandConstant('{app}\instalador\configurar-instalacion.ps1')) +
    ' -AppDir ' + ComillasPs(ExpandConstant('{app}')) +
    ' -Datos ' + ComillasPs(ExpandConstant('{commonappdata}\{#Nombre}')) +
    ' -Resumen ' + ComillasPs(ArchivoResumen);

  if EsServidor then
  begin
    Parametros := Parametros + ' -Modo Servidor';
    if UsaPostgresExistente then
    begin
      Parametros := Parametros + ' -Puerto ' + Trim(PaginaPostgresExistente.Values[0]) +
        ' -Superusuario ' + ComillasPs(Trim(PaginaPostgresExistente.Values[1]));
      if PostgresDetectado then
        Parametros := Parametros + ' -PostgresBin ' + ComillasPs(PostgresDetectadoBin);
      { Las contraseñas van por variables de entorno, no por la línea de comandos. }
      SetEnvironmentVariable('GC_CLAVE_POSTGRES', PaginaPostgresExistente.Values[2]);
    end
    else
      Parametros := Parametros + ' -InstaladorPostgres ' + ComillasPs(ExpandConstant('{tmp}\instalar-postgresql.exe'));
    WizardForm.StatusLabel.Caption := 'Configurando la base de datos (instalar PostgreSQL puede tardar unos minutos)...';
  end
  else
  begin
    Parametros := Parametros + ' -Modo Terminal -Servidor ' + ComillasPs(Trim(PaginaTerminal.Values[0])) +
      ' -Puerto ' + Trim(PaginaTerminal.Values[1]);
    SetEnvironmentVariable('GC_CLAVE_APP', PaginaTerminal.Values[2]);
    WizardForm.StatusLabel.Caption := 'Configurando la conexión con el servidor...';
  end;

  WizardForm.ProgressGauge.Style := npbstMarquee;
  try
    if not Exec(ExpandConstant('{sys}\WindowsPowerShell\v1.0\powershell.exe'), Parametros, '',
                SW_HIDE, ewWaitUntilTerminated, Codigo) then
      Codigo := -1;
  finally
    WizardForm.ProgressGauge.Style := npbstNormal;
    SetEnvironmentVariable('GC_CLAVE_POSTGRES', '');
    SetEnvironmentVariable('GC_CLAVE_APP', '');
  end;

  TextoResumen := '';
  if LoadStringsFromFile(ArchivoResumen, Lineas) then
    for I := 0 to GetArrayLength(Lineas) - 1 do
      TextoResumen := TextoResumen + Lineas[I] + #13#10;
  DeleteFile(ArchivoResumen);

  if Codigo <> 0 then
  begin
    if TextoResumen = '' then
      TextoResumen := 'No se pudo completar la configuración (código ' + IntToStr(Codigo) + '). ' +
        'Detalle en ' + ExpandConstant('{commonappdata}\{#Nombre}\logs\instalacion.log') + '.';
    SuppressibleMsgBox(TextoResumen, mbError, MB_OK, IDOK);
  end;
  PaginaResumen.RichEditViewer.Text := TextoResumen;
end;

procedure CurStepChanged(CurStep: TSetupStep);
begin
  if (CurStep = ssPostInstall) and not EsActualizacion then
    Configurar;
end;
