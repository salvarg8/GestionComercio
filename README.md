# GestionComercio

Sistema de gestión comercial de escritorio (JavaFX + Spring Boot) sobre PostgreSQL.
Varias PC (cajas, depósito) pueden trabajar a la vez sobre la misma base.

## Requisitos

- Java 21
- Maven 3.9+
- [Docker Desktop](https://www.docker.com/products/docker-desktop/) (para la base de desarrollo y los tests de integración)

## Inicio rápido

Desde cero, con Docker en ejecución:

```bash
git clone https://github.com/salvarg8/GestionComercio.git
cd GestionComercio
docker compose up -d      # PostgreSQL de desarrollo
mvn javafx:run            # compila y abre la aplicación
```

En el primer arranque se crean las tablas y los datos iniciales. Ingresar con
el usuario **`admin`** y la contraseña **`admin123`**: el sistema pide elegir
una nueva antes de entrar.

## Compilar

```bash
mvn clean package         # compila, corre Checkstyle y los tests
mvn clean package -DskipTests
```

Checkstyle ([checkstyle.xml](checkstyle.xml)) corre en la fase `validate`: una
violación corta la compilación.

## Estructura

| Carpeta                              | Contenido                                              |
|--------------------------------------|--------------------------------------------------------|
| `src/main/java/org/gestionComercio`  | Código: `entity`, `repository`, `service`, `controller`, `view`, etc. |
| `src/main/resources`                 | `application*.properties` (por perfil), vistas FXML, estilos y migraciones Flyway |
| `src/test`                           | Tests unitarios y de integración                       |
| `scripts/migracion`                  | Script para pasar datos de SQLite a PostgreSQL         |
| `scripts/instalador`                 | Instalador de Windows (jpackage + Inno Setup)          |
| `scripts/manual`                     | Capturas de pantalla del manual de usuario             |
| `scripts/datos-prueba`               | Datos de prueba para la base de desarrollo (COM67)     |
| `docs/manual`                        | Manual de usuario: capítulos en Markdown y capturas    |
| `data/` (no versionada)              | Datos locales: logos subidos, base SQLite anterior     |

## Base de datos para desarrollo

El archivo [docker-compose.yml](docker-compose.yml) levanta PostgreSQL 17 con la base, el usuario y la contraseña que espera la aplicación:

```bash
docker compose up -d      # levantar (los datos quedan en un volumen)
docker compose ps         # ver el estado
docker compose down       # detener (conserva los datos)
docker compose down -v    # detener y borrar los datos
```

Al arrancar contra una base vacía, Flyway crea las tablas y `DataInitializer`
carga los permisos, la empresa de ejemplo y el usuario `admin` / `admin123`.

Para probar a mano con datos (ventas, cajas, cuentas corrientes, un usuario por
rol), `scripts\datos-prueba\cargar-datos-prueba.ps1` los suma a la base sin
tocar lo que ya hay: ver [docs/pruebas/datos-de-prueba.md](docs/pruebas/datos-de-prueba.md).

## Perfiles de desarrollo y producción (COM33)

| Perfil | Cuándo se usa | Conexión a PostgreSQL | SQL por consola | Log |
|--------|---------------|-----------------------|-----------------|-----|
| `prod` | La aplicación instalada, y siempre que no se indique otro perfil | `conexion.properties` en la carpeta de datos (o variables de entorno) | No | INFO, a archivo |
| `dev`  | `mvn javafx:run` (lo activa el `pom.xml`) | La del `docker-compose.yml` | Sí | Por consola |

Los tests de integración no usan ninguno de los dos: Testcontainers les da la base.

Para correr `App` desde el IDE en desarrollo, agregar la opción de VM
`-Dspring.profiles.active=dev` (o la variable de entorno
`SPRING_PROFILES_ACTIVE=dev`). Sin eso arranca como en producción y pide los
datos de conexión.

Archivos: [application.properties](src/main/resources/application.properties)
(lo común), [application-dev.properties](src/main/resources/application-dev.properties)
y [application-prod.properties](src/main/resources/application-prod.properties).

### Conexión en producción

Los datos de conexión no están en el código ni en el repositorio. Se leen de
`conexion.properties`, en la **carpeta de datos** de la instalación:

- `%PROGRAMDATA%\GestionComercio` en Windows (por ejemplo,
  `C:\ProgramData\GestionComercio`), o la que indique la variable de entorno
  `GESTION_COMERCIO_DATOS`.
- Ahí también quedan los logs (`logs\gestion-comercio.log`, uno por día o cada
  10 MB, 30 días) y las copias automáticas (`backups\`).

```properties
db.servidor=192.168.0.10
db.puerto=5432
db.base=gestion_comercio
db.usuario=gestion
db.contrasena=...
```

El archivo lo genera el instalador ([COM34](#instalador-com34)). En la PC
servidor agrega también `backup.automatico=true` y `backup.herramientas` (las
herramientas del PostgreSQL instalado); al corregir la conexión desde la
aplicación esas claves se conservan. Cada dato se puede reemplazar con
su variable de entorno, que tiene prioridad sobre el archivo: `DB_SERVIDOR`,
`DB_PUERTO`, `DB_BASE`, `DB_USUARIO` y `DB_CONTRASENA` (también en desarrollo).

Si al arrancar no se puede conectar (servidor apagado, sin red, usuario o
contraseña incorrectos, base inexistente, o todavía no hay
`conexion.properties`), la aplicación no muestra el error técnico: explica el
problema y deja corregir los datos. **Guardar y conectar** prueba la conexión,
guarda `conexion.properties` y sigue al login; **Salir** cierra la aplicación.
En desarrollo sólo se puede reintentar.

Para que la aplicación pueda corregir el archivo, los usuarios de Windows de la
PC necesitan permiso de escritura en la carpeta de datos (el instalador lo
otorga al grupo Usuarios: los archivos que crea un administrador en
`ProgramData` son de sólo lectura para el resto).

## Instalador (COM34)

Un único instalador para Windows 10/11 de 64 bits
(`GestionComercio-<versión>-instalador.exe`) que incluye el runtime de Java y
PostgreSQL 17: la PC no necesita tener instalado ninguno de los dos.

### Generarlo

Requisitos en la PC de desarrollo: JDK 21 (trae `jpackage`), Maven,
[Inno Setup 6](https://jrsoftware.org/isinfo.php)
(`winget install JRSoftware.InnoSetup`) y `pgsql/bin` con las herramientas de
PostgreSQL 17 (ver [Copias de seguridad](#copias-de-seguridad)).

```powershell
.\scripts\instalador\construir-instalador.ps1              # con los tests (Docker en marcha)
.\scripts\instalador\construir-instalador.ps1 -OmitirTests
```

Queda en `target\instalador\salida\`. El script:

1. Compila con el perfil Maven `instalador` (el jar y sus dependencias van a `target\instalador\app`).
2. Arma con `jpackage` la imagen de la aplicación con un runtime de Java reducido
   (`--add-modules`) y el icono generado desde `srg_ico.png`. La clase principal
   es `Lanzador`: JavaFX se carga desde el classpath, y una clase principal que
   extiende `Application` no arrancaría así.
3. Copia `psql`, `pg_dump`, `pg_restore` y `pg_isready` (con sus DLL y el
   runtime de Visual C++ del JDK) desde `pgsql\bin`: se instalan en todas las
   PC para las copias de seguridad.
4. Descarga una sola vez el instalador oficial de PostgreSQL
   (`-VersionPostgres`, por defecto 17.12) a `scripts\instalador\descargas` (no
   se versiona) y verifica la firma de EnterpriseDB.
5. Compila [GestionComercio.iss](scripts/instalador/GestionComercio.iss).
6. Genera el manual de usuario en PDF (`Manual de usuario - GestionComercio
   <versión>.pdf`), para entregarlo junto con el instalador.

La versión es la del `pom.xml` (`<version>`): la usan el instalador, Windows
("Aplicaciones instaladas") y la aplicación, que la muestra en el login y en el
pie de la ventana principal (`gestion.version` en `application.properties`, que
completa Maven al compilar). **Para publicar una versión nueva, subir la del
`pom.xml`.**

### Instalar

El instalador pide permisos de administrador y pregunta el tipo de instalación:

| Modo | Qué hace |
|------|----------|
| **Servidor o PC única** | Instala PostgreSQL 17 como servicio de Windows con inicio automático (o usa uno ya instalado: lo detecta y pide su superusuario, cuya contraseña no guarda). Crea el usuario `gestion_app` con una contraseña generada, sin permisos de superusuario, y la base `gestion_comercio`, de la que es dueño y la única que se puede conectar. Activa las copias automáticas. Al terminar muestra los datos para instalar las terminales. |
| **Terminal** | Sólo la aplicación. Pide el servidor (nombre o IP), el puerto y la **clave de conexión** que mostró la instalación del servidor, y prueba la conexión. |

En los dos modos genera `conexion.properties` en `C:\ProgramData\GestionComercio`
y da permiso de escritura en esa carpeta al grupo Usuarios. La configuración la
hace [configurar-instalacion.ps1](scripts/instalador/configurar-instalacion.ps1)
(queda en `<instalación>\instalador` y se puede volver a ejecutar como
administrador), que deja el detalle en `logs\instalacion.log` de la carpeta de
datos, sin contraseñas.

- La clave de conexión también está en `conexion.properties` del servidor. La
  contraseña del superusuario `postgres` que genera el instalador queda en
  `postgres-administrador.txt`, en la misma carpeta, legible sólo por
  administradores (hace falta para mantenimiento, no para usar la aplicación).
- Conviene reservar en el router una IP fija para el servidor.
- Si en el servidor ya existe una base `gestion_comercio` de otro dueño, el
  instalador no la toca y avisa.

**PostgreSQL sólo en la red local:** escucha en todas las interfaces, pero
`pg_hba.conf` sólo admite a `gestion_app` en su base desde las subredes del
servidor (`samenet`, `scram-sha-256`), y la regla del firewall de Windows
"GestionComercio - PostgreSQL" abre el puerto sólo para la subred local
(`LocalSubnet`). Si un PostgreSQL existente tiene en `pg_hba.conf` reglas que
admiten cualquier dirección, el instalador no las cambia y lo avisa.

### Actualizar

Se ejecuta el instalador de la versión nueva. Si la PC ya tiene
`conexion.properties` es una actualización: no pregunta nada, reemplaza la
aplicación (borra los jar y el runtime anteriores) y conserva la configuración,
los logs, los logos, las copias y la base. Al abrir la aplicación, Flyway aplica
las migraciones nuevas. Conviene actualizar primero el servidor y hacer antes
una copia de seguridad. Para cambiar el tipo de instalación de una PC, borrar
`conexion.properties` antes de instalar.

### Desinstalar

Quita la aplicación y sus accesos directos. No toca la carpeta de datos, ni
PostgreSQL, ni la base: PostgreSQL se desinstala aparte desde "Aplicaciones
instaladas" de Windows.

### Carpetas de la instalación

| Carpeta | Contenido |
|---------|-----------|
| `C:\Program Files\GestionComercio` | `GestionComercio.exe`, `app` (jar), `runtime` (Java), `pgsql\bin` |
| `C:\ProgramData\GestionComercio` | `conexion.properties`, `logs`, `backups`, `logos` |
| `C:\Program Files\PostgreSQL\17` | PostgreSQL (servidor, si lo instaló el instalador) y sus datos (`data`) |

En producción, los logos que se cargan desde Configuración > Empresa se copian
a `logos` de la carpeta de datos (en desarrollo, a `data/logos`).

## Migraciones de base de datos (Flyway)

El esquema lo definen sólo los scripts de
[src/main/resources/db/migration](src/main/resources/db/migration), que Flyway
aplica al arrancar la aplicación. Hibernate no crea ni modifica tablas
(`ddl-auto=validate`): si las entidades no coinciden con el esquema, la
aplicación no arranca.

**Regla del equipo:** cada cambio de entidad (tabla, columna, tipo, índice,
restricción) viene en el mismo PR con su script
`V<n>__descripcion.sql`, con `<n>` el siguiente número libre. Un script ya
mergeado no se modifica nunca: un error se corrige con otro script.

- Cada migración corre en una transacción y PostgreSQL tiene DDL transaccional:
  si falla, se revierte entera y la aplicación no arranca.
- Los datos iniciales (permisos, rol y usuario administrador, empresa) los
  mantiene `DataInitializer`, no las migraciones: los permisos salen del enum
  `PermisoCodigo`, así que agregar uno no requiere script.
- Las columnas de enums son `varchar` sin `CHECK` de valores, así que agregar un
  valor a un enum tampoco requiere script (renombrarlo o quitarlo, sí).
- Los tests de integración usan las mismas migraciones.

### Base de desarrollo creada antes de COM31

Si la base del `docker-compose.yml` la creó Hibernate (antes de Flyway), la
aplicación no arranca: Flyway no aplica migraciones sobre un esquema que no
creó. Hay que recrearla:

```bash
docker compose down -v
docker compose up -d
```

y arrancar la aplicación una vez. Para recuperar los datos de la base SQLite
anterior, seguir después la sección siguiente.

## Configuración por comercio

Cada comercio adapta el sistema sin cambiar el código desde **Configuración**,
pestaña **Sistema** (permisos `CONFIGURACION_VER` y
`CONFIGURACION_EDITAR`). Los parámetros se guardan en la tabla `configuracion`
(una sola fila, compartida por todas las PC) y rigen desde la próxima operación,
sin reiniciar.

| Parámetro | Por defecto | Efecto |
|-----------|-------------|--------|
| Exigir caja abierta para vender | Sí | Si no se exige, quien no tiene caja abierta vende igual: la venta queda sin caja y su efectivo no entra a ninguna (en Inicio aparece como "Sin caja"). |
| Forma de pago por defecto | Efectivo | Con la que empieza cada venta en el punto de venta. |
| Comprobante por defecto | Factura (si está habilitada; si no, ticket) | También ticket o remito. |
| Redondeo del total | Sin redondeo | A los 10 centavos, al peso, a los 10 o a los 100 pesos, siempre hacia abajo: la diferencia se suma al descuento de la venta (así también cuadra en ARCA). Un total menor que el múltiplo no se redondea. |
| Permitir vender sin stock | No | Valor que se propone al crear un producto. |
| Unidad de medida por defecto | Unidad | Valor que se propone al crear un producto. |
| Formato del ticket | Térmico de 80 mm | Térmico de 58 u 80 mm, o A4. Facturas y remitos salen siempre en A4. |
| Imprimir el logo | Sí | El logo se carga en **Configuración > Empresa**. |
| Texto al pie | (vacío) | Horario, redes, políticas de cambio: hasta 500 caracteres, se respetan los renglones. |

- **Impresora:** es de cada PC (se guarda en el registro de Windows del
  usuario, no en la base). Sin impresora elegida, los comprobantes se abren en
  el visor de PDF como antes. **Imprimir prueba** manda un ticket de ejemplo
  con el formato que muestra la pantalla, aunque todavía no esté guardado.
- **Datos iniciales por rubro:** para una instalación nueva, crea las
  categorías típicas del rubro (almacén, kiosco, verdulería, ferretería…) y
  fija la unidad de medida por defecto. No duplica categorías existentes.

### Control del efectivo en caja

Se configura en **Configuración > Empresa**, sección "Control del efectivo en caja"
(columnas de `empresas`). Sin monto máximo, la caja funciona sin control.

| Parámetro | Efecto |
|-----------|--------|
| Monto máximo en caja | Cuando el saldo esperado de la caja llega a este monto, Punto de venta y Caja muestran una franja que pide retirar dinero (y un cartel al alcanzarlo). |
| Clientes antes de bloquear | Ventas que se permiten después de alcanzar el monto. Superadas, no se registran ventas hasta que el saldo baje del monto (por ejemplo, con un retiro). Vacío: nunca se bloquea; 0: se bloquea apenas se alcanza. Sólo con monto máximo. |
| Los retiros los debe confirmar un encargado | Un movimiento de tipo Retiro lo confirma un usuario con el permiso `CAJA_CONFIRMAR_RETIRO` (el rol ADMIN lo tiene; al resto se asigna desde Roles). Si el cajero no lo tiene, el diálogo pide usuario y contraseña del encargado sin cerrar su sesión. Quién confirmó se ve en la descripción del movimiento. |

- Se cuentan como clientes las ventas no anuladas ni canceladas de la caja,
  con cualquier forma de pago. Si el saldo baja del monto y vuelve a
  alcanzarlo, la cuenta empieza de nuevo.
- No se guarda estado: avisar, bloqueada y clientes restantes se calculan
  siempre a partir de los movimientos y las ventas de la caja.

### Actualización masiva de precios

Desde **Actualizar precios** (permiso `PRODUCTO_ACTUALIZAR_PRECIOS`) se aumenta
o rebaja por porcentaje el precio de venta, el de compra o ambos de los
productos activos de una categoría, marca y/o proveedor (o de todos), con
redondeo opcional al múltiplo más cercano.

- Primero se genera la **vista previa**; cualquier cambio en el criterio la
  descarta. Al aplicar, el sistema vuelve a calcular: si desde la vista previa
  cambió algún precio o la lista de productos, no aplica nada.
- Cada actualización queda registrada (`actualizaciones_precios` y su detalle)
  con el usuario, la fecha, el criterio y los precios anteriores y nuevos de
  cada producto. El historial se ve en la misma pantalla.

## Copias de seguridad

Desde **Configuración > Copias de seguridad** (permisos `BACKUP_CREAR` y
`BACKUP_RESTAURAR`) se crea una copia de la base en una carpeta a elección y se
restaura una copia anterior.

- **Backup:** `pg_dump` en formato custom (`gestion_comercio_AAAAMMDD_HHMMSS.backup`).
  Es consistente aunque haya usuarios trabajando. Conviene guardar también una
  copia fuera de la PC (pendrive, carpeta en la nube).
- **Restauración:** `pg_restore` previa confirmación. Antes guarda una copia de
  la base actual (`..._antes_de_restaurar.backup`) en la carpeta de copias
  automáticas, avisa a las demás PC (que muestran un aviso y se cierran) y corta
  sus conexiones. Restaura en un esquema vacío en una sola transacción: si
  falla, o si la copia es de una versión más nueva de la aplicación, la base
  queda como estaba. Al terminar hay que volver a abrir la aplicación en todas
  las PC; al arrancar, Flyway aplica las migraciones que le falten a la copia.
- **Copias automáticas:** sólo en la PC servidor (`BACKUP_AUTOMATICO=true`).
  Hace una copia por día y otra después de cada cierre de caja (de cualquier
  PC), y conserva las últimas `BACKUP_RETENCION`.

| Variable de entorno | Valor por defecto | Uso |
|---------------------|-------------------|-----|
| `PG_BIN`            | (vacío)           | Carpeta de `pg_dump`/`pg_restore`. Vacía: se buscan en `pgsql/bin` de la instalación, en `pgsql/bin` del directorio de trabajo y en el `PATH`. En la PC servidor, el instalador la fija en `conexion.properties` (`backup.herramientas`) |
| `BACKUP_CARPETA`    | `data/backups` (en producción, `backups` en la carpeta de datos) | Copias automáticas y copias previas a cada restauración |
| `BACKUP_RETENCION`  | `14`              | Copias automáticas que se conservan |
| `BACKUP_AUTOMATICO` | `false`           | `true` en la PC servidor |

Las herramientas de PostgreSQL tienen que ser de la misma versión mayor que el
servidor (17) o más nuevas. En desarrollo, sin PostgreSQL instalado, se toman
de la [distribución de binarios](https://www.enterprisedb.com/download-postgresql-binaries)
(zip de Windows x64): copiar su carpeta `pgsql/bin` a `pgsql/bin` en la raíz
del proyecto (no se versiona). La aplicación las encuentra ahí sin configurar
`PG_BIN`. El usuario de la base tiene que ser
dueño de la base (la restauración renombra el esquema `public`).

## Facturación electrónica (ARCA)

Las facturas A, B y C y sus notas de crédito se autorizan con los web services
de ARCA (WSAA + WSFEv1). Cada comercio factura con **su propio certificado**:
la clave privada se genera en el sistema y no sale del comercio.

Se configura desde **Configuración > Facturación electrónica** (permiso
`FACTURACION_CONFIGURAR`), con una guía paso a paso: datos de la empresa,
ambiente, punto de venta, pedido e importación del certificado, autorización
en ARCA, prueba de conexión y habilitación. La pantalla avisa cuando el
certificado está por vencer (30 días), igual que la pantalla de Inicio.

Con la facturación habilitada, el punto de venta ofrece la factura que
corresponde al cliente (A, B o C) y pide el CAE al confirmar. Si ARCA no
responde, la venta queda registrada con la factura *pendiente de CAE*. Anular
una venta con factura autorizada emite la nota de crédito asociada. El
listado de ventas muestra el estado de cada factura (facturada, pendiente,
rechazada), y en **Comprobantes pendientes de CAE** (permiso
`FACTURACION_REINTENTAR`) se reintentan los que quedaron sin CAE. Es operación
diaria, así que se abre desde **Ventas** (botón "Pendientes de CAE" del
listado, o el aviso de Inicio), no desde Configuración; quien sólo tiene ese
permiso llega directo con el botón **Ventas** del menú.

El certificado se guarda en la base **cifrado** con una clave que no queda en
la base: se carga desde la pantalla en cada PC que factura y se guarda en el
perfil de Windows del usuario (registro, sin cifrar). Es la misma clave en todas
las PC; la pantalla verifica que abra el certificado guardado. Así, una copia de
la base o de un backup no alcanza para facturar a nombre del comercio. La clave
se puede cambiar desde la misma pantalla (el certificado se vuelve a cifrar y
las demás PC escriben la nueva). Si se pierde, se descarta el certificado y se
genera otro en ARCA.

Requisitos en ARCA (los hace el comercio o su contador): clave fiscal nivel 3,
un **punto de venta exclusivo para web services**, el certificado (se sube el
pedido que genera el sistema en "Administración de Certificados Digitales", o en
WSASS para homologación) y la relación del certificado con el servicio
"Facturación Electrónica" en el Administrador de Relaciones.

| Variable de entorno         | Valor por defecto | Uso |
|-----------------------------|-------------------|-----|
| `ARCA_CLAVE_CERTIFICADO`    | (vacío)           | Clave con que se cifra el certificado guardado en la base. Opcional: si no está, se carga desde la pantalla (paso 2 de la guía). Si está, tiene prioridad |
| `ARCA_TIMEOUT`              | `30s`             | Espera máxima de cada llamada a ARCA |
| `ARCA_MONTO_IDENTIFICACION` | `10000000`        | Desde este total, la factura a consumidor final debe identificar al comprador |

El reloj de las PC tiene que estar sincronizado (ARCA rechaza el pedido de
acceso si la hora no coincide). Para ver en el log los pedidos y respuestas
(sin token, sign ni certificado): `logging.level.org.gestionComercio.arca=DEBUG`.

## Cobros con QR de Mercado Pago

Estado: completo y probado contra un Mercado Pago simulado; **se usa con cobros
reales recién cuando pasa las pruebas de punta a punta y la medición de
calidad** (ver [Pruebas y paso a producción](#pruebas-y-paso-a-producción-com52)).
El uso diario está en el manual:
[docs/manual/cobros-qr-mercado-pago.md](docs/manual/cobros-qr-mercado-pago.md).

Están la base (COM46: configuración, cobros en la tabla `cobros_qr` y cifrado
del Access Token), el cliente de la API de Orders (COM47.1) y la pantalla de
configuración (COM47.2: Configuración › Mercado Pago, con el permiso
`MERCADO_PAGO_CONFIGURAR`), el cobro desde el punto de venta (COM49), la
recuperación de cobros pendientes o sin venta (COM50) y el reembolso al anular
una venta (COM51). Requiere el módulo `COBRO_QR` de la licencia.

En el punto de venta, si esta PC puede cobrar con QR, Mercado Pago se ofrece
como "Mercado Pago QR (verificación automática)" y como "Mercado Pago
(manual, sin verificación)"; la manual se registra como siempre. Con QR, al
confirmar (F12) se controlan la venta, el stock y la caja, se crea el cobro
con los precios del momento y se abre la ventana "Esperando pago" (importe,
QR del cobro para escanear desde la pantalla, estado, tiempo restante; Esc
cancela). La venta se registra recién cuando
Mercado Pago acredita el pago, con lo cobrado aunque los precios hayan
cambiado, y sin movimiento de efectivo en la caja. Al cancelar se vuelve a
consultar el cobro: si no se puede confirmar la cancelación queda pendiente,
y antes de volver a cobrar se ofrece retomarlo.

### Cobros sin resolver (COM50)

Ningún cobro se pierde si se corta la luz o internet, se cierra la
aplicación, falla el registro de la venta o el cliente paga después de
cancelar:

- **Recuperación automática:** al iniciar sesión y después cada
  `MERCADOPAGO_INTERVALO_RECUPERACION` (1 minuto), cada PC vuelve a consultar
  en Mercado Pago los cobros que esperan el pago o el reembolso, de todas las
  PC, salvo los que ella misma está siguiendo en la ventana "Esperando pago".
  No reenvía los cobros de los que no se sabe si Mercado Pago creó la order
  (crearía un cobro nuevo en la caja). Una PC sin la clave del token no
  consulta, sólo avisa.
- **Aviso:** el encabezado muestra en rojo los cobros pagados sin venta (sin
  contar los acreditados hace menos de un minuto: los está registrando su
  punto de venta) y, para quien puede resolverlos, los vencidos sin confirmar.
  También Inicio y el listado de ventas.
- **Pantalla "Cobros con QR sin resolver"** (Ventas, permiso
  `COBRO_QR_RESOLVER`, que se agrega al rol ADMIN y se quita sin el módulo):
  estado, importe, fecha, cajero, caja y detalle de cada cobro, con las
  acciones según el estado: ver productos, consultar de nuevo, cancelar,
  registrar la venta, reembolsar (o reintentar el reembolso) y descartar. Un
  cobro pagado sin venta no desaparece hasta registrar la venta o reembolsarlo.
  Funciona desde cualquier PC con la clave del token, aunque no tenga caja de
  Mercado Pago o los cobros se hayan deshabilitado.

| Situación | Qué pasa |
|-----------|----------|
| La caja del cobro ya se cerró | La venta se registra en la caja abierta de quien la registra (sin movimiento de efectivo: el pago es por Mercado Pago). El vendedor sigue siendo quien cobró. Sin caja abierta, si la configuración exige caja, hay que abrirla. Un cobro iniciado sin caja da una venta sin caja. |
| Falta stock | La venta no se registra. Si el cliente se llevó los productos, el stock del sistema está mal: se corrige con un ajuste y se vuelve a registrar. Si no se los llevó, se reembolsa el cobro. |
| No se sabe si Mercado Pago creó el cobro | Mientras no vence, "Consultar de nuevo" lo reenvía con la misma referencia. Vencido, se busca en la actividad de Mercado Pago por la referencia y, si no hay pago, se descarta (queda como error, con quién y cuándo). |
| El cliente paga después de cancelar | La cancelación consulta el cobro: queda pagado sin venta, no cancelado. |

**Dos PC a la vez:** un cobro genera una sola venta y un solo reembolso.
Registrar la venta sólo asigna un cobro acreditado sin venta; reembolsar
primero marca el cobro como reembolso en proceso (si en el mismo momento se
registró la venta, no lo marca y no llama a Mercado Pago). Desde ese momento
no se le puede registrar la venta. La clave de idempotencia del reembolso
(`GC-R-…`) se guarda (`cobros_qr.clave_reembolso`, migración V14) y se repite
en cada reintento, así Mercado Pago no reembolsa dos veces. Mientras el pedido
puede estar en camino (2 minutos), una consulta que todavía no muestra el
reembolso no devuelve el cobro a "pagado sin venta"; si Mercado Pago lo
rechaza, vuelve a estarlo con el motivo y el próximo intento es un pedido
nuevo. Un cobro que dos PC modifican a la vez se vuelve a leer y a guardar.

### Reembolso al anular una venta (COM51)

Anular una venta cobrada con QR devuelve el dinero al cliente por Mercado Pago
(reembolso total del cobro). El diálogo de anulación avisa el importe que se va
a devolver. Las ventas con Mercado Pago manual (y con tarjeta o transferencia)
se anulan como siempre, avisando que el dinero se devuelve por fuera del
sistema.

- **Sin llamar a Mercado Pago dentro de la anulación:** la anulación (stock,
  caja, nota de crédito de ARCA) corre en una transacción y, como último paso,
  deja el reembolso *pedido*: marca el cobro como reembolso en proceso con su
  clave de idempotencia. Si algo de la anulación falla (por ejemplo, la factura
  se envió a ARCA y no se sabe si se autorizó), no se anula ni se pide nada.
  Recién después de confirmarla se envía el pedido a Mercado Pago, con esa
  clave, y luego se pide el CAE de la nota de crédito.
- **Nunca dos veces:** una venta se anula una sola vez (queda bloqueada al
  anularla), el cobro se marca con una actualización condicional y cada
  reintento repite la misma clave.
- **Reembolsado sólo con confirmación:** la venta muestra el reembolso como
  hecho sólo cuando Mercado Pago lo confirma. Si queda en proceso, la
  recuperación lo sigue consultando.
- **Rechazado o sin enviar:** si Mercado Pago lo rechaza, o el pedido no llegó
  (corte, PC sin la clave del token) y pasan 2 minutos sin que aparezca, el cobro
  queda como **venta anulada sin reembolsar**: se avisa en el encabezado, en
  Inicio y en "Cobros con QR sin resolver", y se vuelve a pedir desde ahí o
  desde el detalle de la venta (pedido nuevo). Nunca se le puede registrar
  otra venta.
- **Detalle de la venta:** muestra la referencia del cobro y el estado del
  reembolso, con el botón para reintentarlo. Lo puede pedir quien anula ventas
  (`VENTA_ANULAR`) o resuelve cobros (`COBRO_QR_RESOLVER`); reembolsar un cobro
  *sin venta* sigue requiriendo `COBRO_QR_RESOLVER`.

### Configuración y funcionamiento

La pantalla guía la configuración: clave del token en esta PC, ambiente
(prueba o producción) y Access Token, sucursal y caja en Mercado Pago, caja
de esta PC (su `external_id`, guardado en las preferencias de Windows como la
impresora), prueba de conexión y habilitación. La prueba de conexión
consulta `GET /users/me` (token válido y si la cuenta es de prueba) y
`GET /v2/pos?external_id=` (que exista la caja), y ofrece abrir el QR de la
caja para imprimirlo.

Mercado Pago no permite crear sucursales ni cajas desde su sitio, sólo con la
API: la pantalla las lista y las da de alta (COM47.3) con el Access Token
guardado (`GET /users/{user_id}/stores/search`, `POST /users/{user_id}/stores`,
`GET /v2/pos` y `POST /v2/pos`). Cada caja se crea con la clave de idempotencia
`GC-CAJA-<external_id>` y una sucursal se busca por su `external_id` antes de
crearla, así reintentar después de un corte no las duplica. Desde la lista se
elige la caja de cada PC ("Usar en esta PC") y se abre su QR para imprimirlo.

Las orders se crean en modo **híbrido**: el sistema crea una order
(`POST /v1/orders`, `type: qr`, `mode: hybrid`) en la caja de la PC
(`external_pos_id`) con el importe de la venta, y el cliente puede escanear
el QR impreso de esa caja o el QR propio del cobro, que el punto de venta
dibuja en pantalla. Mercado Pago devuelve ese QR (`type_response.qr_data`)
sólo al crear la order, así que se guarda en el cobro (`cobros_qr.qr_data`).
La referencia propia del cobro va como `external_reference` y como
`X-Idempotency-Key`, así reintentar la creación no duplica la order.

El pago se confirma consultando la order cada pocos segundos
(`GET /v1/orders/{id}`): la aplicación de escritorio no tiene una dirección
pública para recibir webhooks.

El Access Token de la cuenta del comercio se guarda en la base **cifrado**
(AES-256-GCM) con una clave que no está en la base, igual que el certificado
de ARCA. La clave tiene que ser la misma en todas las PC: si se pierde, hay
que descartar el token y volver a cargarlo.

| Variable de entorno             | Valor por defecto | Uso |
|---------------------------------|-------------------|-----|
| `MERCADOPAGO_CLAVE_TOKEN`       | (vacío)           | Clave con que se cifra el Access Token. Opcional: si no está, se carga desde la pantalla en cada PC. Si está, tiene prioridad |
| `MERCADOPAGO_TIMEOUT`           | `15s`             | Espera máxima de cada llamada a Mercado Pago |
| `MERCADOPAGO_VENCIMIENTO_COBRO` | `10m`             | Tiempo que tiene el cliente para pagar un cobro |
| `MERCADOPAGO_INTERVALO_CONSULTA`| `3s`              | Cada cuánto se consulta si el cliente ya pagó (mínimo 1 s) |
| `MERCADOPAGO_INTERVALO_RECUPERACION` | `1m`         | Cada cuánto se vuelven a consultar los cobros sin resolver mientras la aplicación está abierta (mínimo 15 s) |

Para ver en el log los pedidos y respuestas (sin el Access Token):
`logging.level.org.gestionComercio.mercadopago=DEBUG`.

### Pruebas y paso a producción (COM52)

Los casos de prueba y su resultado están en
[docs/pruebas/cobros-qr-mercado-pago.md](docs/pruebas/cobros-qr-mercado-pago.md):

- **Automáticas** (`mvn test`, con Docker para los `*IntegrationTest`): pago,
  rechazo, vencimiento, cancelación, pago tardío, cortes, cierre de la
  aplicación, reembolsos y varias PC, contra un Mercado Pago simulado.
- **De punta a punta**, a mano en el ambiente de prueba de Mercado Pago, con
  cuentas de prueba vendedor y comprador, la app en un celular y dos PC. Para
  probar el vencimiento sin esperar 10 minutos:
  `MERCADOPAGO_VENCIMIENTO_COBRO=2m`.
- **Medición de calidad** en Mercado Pago Developers (para QR es manual, con
  el ID de un pago) y recién después, credenciales de producción.

Al pasar a producción, las sucursales y cajas se crean de nuevo en la cuenta
real (las de prueba no existen ahí), se elige otra vez la caja de cada PC y se
reimprimen los QR. No se habilita producción sin completar la checklist del
documento de pruebas.

## Licencias

Cada comercio necesita una licencia. Es **por comercio**: vale para todas sus
PC, se guarda en la base (tabla `licencia`) y lista los códigos de las PC
habilitadas. Funciona sin internet.

- **Período de prueba:** sin licencia, el sistema funciona completo durante 30
  días desde la instalación (desde que se creó la base).
- **Modalidades:** pago único (sin vencimiento) o abono (con vencimiento; se
  renueva con una licencia nueva). Avisa desde 15 días antes de vencer.
- **Módulos:** la licencia indica los módulos habilitados
  (`FACTURACION_ELECTRONICA` y `COBRO_QR`). Sin el módulo, se quitan sus
  permisos y no se emiten facturas electrónicas o no se cobra con QR. En la
  prueba están todos.
- **Modo sólo consulta:** al vencer la prueba o el abono, en una PC que no está
  en la licencia, si la licencia fue modificada o si la fecha de la PC es
  anterior a la última en que se usó el sistema, la sesión queda sólo con los
  permisos de consulta: ver datos, reportes y exportaciones, crear copias de
  seguridad y administrar la licencia. No se bloquea el acceso a los datos.
  Se aplica al iniciar sesión.
- **Pantalla:** **Configuración > Licencia** (permiso `LICENCIA_ADMINISTRAR`): estado,
  código de esta PC (para pedir la licencia) y activación desde el archivo
  `.lic` o pegando la clave. Se activa una vez desde cualquier PC incluida.
- **Cambio de PC:** se pide al proveedor una licencia nueva con la lista de
  códigos actualizada, que reemplaza a la anterior. No se acepta una licencia
  emitida antes que la activa. El código cambia también si se reinstala
  Windows.

La clave es un texto firmado con Ed25519 (`GC1.<datos>.<firma>`): la
aplicación sólo tiene la clave pública
([VerificadorLicencia](src/main/java/org/gestionComercio/licencia/VerificadorLicencia.java)),
así que modificar la licencia la invalida. La clave pública está fija en el
código a propósito (no es configurable).

### Emitir licencias (herramienta interna)

[scripts/licencias/GenerarLicencia.java](scripts/licencias/GenerarLicencia.java)
no forma parte de la aplicación. Usa las clases compiladas:

```bash
mvn compile
# Emitir (sin --vence: pago único). Los códigos de equipo los muestra la pantalla Licencia de cada PC.
java -cp target/classes scripts/licencias/GenerarLicencia.java emitir \
     --clave-privada <ruta>/licencias-privada.key \
     --cliente "Almacén Don José SRL" --cuit 30712345679 \
     --equipos A1B2-C3D4-E5F6-0718,9F8E-7D6C-5B4A-3921 \
     --vence 2027-12-31 --modulos FACTURACION_ELECTRONICA \
     --salida licencia_don_jose.lic
# Verificar un archivo con la clave pública de la aplicación
java -cp target/classes scripts/licencias/GenerarLicencia.java ver licencia_don_jose.lic
```

### Recuperar la contraseña de un administrador (herramienta interna)

Si el único administrador olvidó la contraseña y no tiene email o internet, en
el login usa **¿Olvidó su contraseña? > Pedir ayuda a soporte** y pasa el número
de solicitud. **Después de confirmar quién lo pide**, se le envía el código que
devuelve:

```bash
java -cp target/classes scripts/licencias/CodigoRecuperacion.java \
     <ruta>/licencias-privada.key K7QX-M2PD-9RTA admin
```

Sirve una sola vez, sólo para ese usuario y esa solicitud, dentro de las 48
horas. Se firma con la misma clave privada que las licencias.

La **clave privada** (`licencias-privada.key`) no se versiona ni se distribuye
(`*.key` y `*.lic` están en `.gitignore`). Hay que guardarla con copia de
seguridad: sin ella no se pueden emitir licencias que la aplicación acepte. Si
se compromete, se genera otro par (`claves <carpeta>`), se reemplaza
`CLAVE_PUBLICA` y las licencias emitidas antes dejan de valer en las versiones
nuevas.

Si una PC tuvo la fecha adelantada por error y el sistema quedó en sólo
consulta por "fecha de la PC incorrecta", se resuelve activando una licencia
nueva (volver a activar la misma no alcanza).

En desarrollo, una base nueva (`docker compose down -v`) vuelve a tener 30 días
de prueba; para no depender de eso, emitir una licencia para la PC de desarrollo.

Limitación conocida: sin conexión no se puede revocar una licencia. Una licencia
reemplazada sigue siendo válida en otra base que la tenga activada.

## Manual de usuario (COM39)

El manual para el comerciante y sus empleados está en
[docs/manual](docs/manual): un capítulo en Markdown por tema (el orden lo da
`capitulos.txt`) y sus capturas en `img/`. Maven copia la carpeta a los
recursos y la aplicación arma el PDF al presionar **Ayuda** en el menú o
**F1** (`ManualUsuario`, con commonmark y openhtmltopdf); lo guarda en la
carpeta temporal del usuario y lo reabre mientras no cambie. El script del
instalador deja también el PDF junto al instalador.

Las capturas se regeneran solas cuando cambian las pantallas (requiere Docker:
levanta la aplicación contra un PostgreSQL vacío con datos de ejemplo y la
recorre):

```powershell
.\scripts\manual\generar-capturas.ps1
```

Las del sitio de ARCA se sacan a mano. Cómo escribir y mantener el manual:
[docs/manual/README.md](docs/manual/README.md).

## Ejecutar

```bash
mvn javafx:run
```

## Tests

```bash
mvn test
```

Los tests de integración (`*IntegrationTest`) levantan su propio PostgreSQL con
[Testcontainers](https://testcontainers.com/), así que Docker tiene que estar en
ejecución. No usan la base de desarrollo.

## Pasar los datos de la base SQLite anterior (opcional)

Hasta COM40 la aplicación usaba SQLite (`data/gestion-comercio.db`). El script
[scripts/migracion/MigrarSqliteAPostgres.java](scripts/migracion/MigrarSqliteAPostgres.java)
copia esos datos a PostgreSQL:

1. Levantar PostgreSQL y arrancar la aplicación una vez, para que Flyway cree las tablas. Cerrarla.
2. Descargar los drivers al repositorio local de Maven:

   ```bash
   mvn dependency:get -Dartifact=org.xerial:sqlite-jdbc:3.50.3.0
   mvn dependency:get -Dartifact=org.postgresql:postgresql:42.7.7
   ```

3. Ejecutar el script desde la raíz del proyecto.

   Windows (PowerShell):

   ```powershell
   $R = "$env:USERPROFILE\.m2\repository"
   java -cp "$R\org\xerial\sqlite-jdbc\3.50.3.0\sqlite-jdbc-3.50.3.0.jar;$R\org\postgresql\postgresql\42.7.7\postgresql-42.7.7.jar" `
        scripts\migracion\MigrarSqliteAPostgres.java data\gestion-comercio.db
   ```

   Linux/macOS:

   ```bash
   R="$HOME/.m2/repository"
   java -cp "$R/org/xerial/sqlite-jdbc/3.50.3.0/sqlite-jdbc-3.50.3.0.jar:$R/org/postgresql/postgresql/42.7.7/postgresql-42.7.7.jar" \
        scripts/migracion/MigrarSqliteAPostgres.java data/gestion-comercio.db
   ```

   Opcionalmente se pasan URL, usuario y contraseña como argumentos 2, 3 y 4.

El script vacía las tablas de PostgreSQL (incluidos los datos iniciales, pero no
el historial de Flyway), copia
cada tabla en una sola transacción y ajusta las secuencias de los id. Si algo
falla, PostgreSQL queda como estaba.
