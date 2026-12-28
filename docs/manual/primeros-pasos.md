# Primeros pasos

Este capítulo lleva de la instalación a la primera venta. Se hace una sola vez,
normalmente con quien le instala el sistema.

1. Instalar el sistema en el servidor y en cada terminal.
2. Ingresar con el usuario administrador y elegir su contraseña.
3. Revisar la licencia.
4. Cargar los datos de la empresa.
5. Ajustar los parámetros del sistema y elegir la impresora de cada PC.
6. Crear los usuarios de los empleados.
7. Cargar los productos (capítulo **Productos y precios**).
8. Si factura con CAE, configurar la facturación electrónica (capítulo
   **Facturación electrónica**).
9. Configurar la copia de seguridad fuera de la PC (capítulo **Copias de
   seguridad**).
10. Opcional: configurar el correo, para que cada usuario pueda recuperar su
    contraseña (ver *Correo*).

## Instalación

El instalador es un único archivo, `GestionComercio-<versión>-instalador.exe`,
para Windows 10 u 11 de 64 bits. Incluye todo lo necesario: no hace falta
instalar nada más. Se ejecuta con un usuario administrador de Windows y
pregunta el tipo de instalación:

| Tipo | En qué PC | Qué hace |
|------|-----------|----------|
| **Servidor o PC única** | La PC que guarda los datos (o la única PC del comercio) | Instala la base de datos y el sistema, y activa las copias de seguridad automáticas. Al terminar muestra los datos para instalar las terminales: anótelos. |
| **Terminal** | Cada caja o PC adicional | Instala sólo el sistema. Pide el nombre o la IP del servidor, el puerto y la **clave de conexión** que mostró la instalación del servidor. |

- Instale primero el servidor y después las terminales.
- El servidor tiene que quedar encendido mientras se use el sistema en otras PC.
  Conviene pedirle a quien administra la red que le reserve una IP fija.
- Para **actualizar** a una versión nueva, ejecute el instalador nuevo en cada
  PC (primero en el servidor, y antes haga una copia de seguridad). No
  pregunta nada y conserva la información.
- Actualice **todas las PC juntas**. Las que queden con una versión anterior
  muestran la franja **Hay que actualizar el sistema en esta PC**: se puede
  seguir trabajando, pero instale cuanto antes la misma versión. Si la versión
  nueva cambió la base de datos, una PC sin actualizar puede no abrir el sistema,
  y un mensaje lo explica.

Si al abrir el sistema aparece la pantalla **No se puede conectar con la base de
datos**, vea *El sistema no se conecta con la base de datos* en **Preguntas
frecuentes**.

## Ingresar al sistema

![Pantalla de ingreso](img/login.png)

1. Abra **GestionComercio** desde el acceso directo del escritorio o del menú Inicio.
2. Escriba su **Usuario** y su **Contraseña**. Con **Mostrar contraseña** puede
   ver lo que escribe.
3. Presione **Ingresar** (o Enter).

En una instalación nueva, el usuario es **admin** y la contraseña **admin123**.
Al ingresar, el sistema pide elegir otra.

### Elegir una contraseña nueva al ingresar

La primera vez que ingresa con la contraseña inicial, o con una que le asignó un
administrador, se abre la ventana **Elija una contraseña nueva**:

![Elegir una contraseña nueva al ingresar](img/password-obligatoria.png)

1. Escriba dos veces una contraseña que sólo usted conozca (mínimo 6
   caracteres). **admin123** no se acepta.
2. Presione **Cambiar e ingresar**.

Si cancela, no se ingresa. Un encargado que todavía no eligió la suya tampoco
puede autorizar retiros de caja ni ventas que superan el límite de crédito.

### Si olvidó su contraseña

Hace falta que el comercio tenga configurado el correo (ver *Correo*) y que
usted haya cargado su **Email** en **Mi perfil**.

1. En la pantalla de ingreso, presione **¿Olvidó su contraseña?**
2. Escriba su **Usuario** y presione **Enviar código**.
3. Revise su email, también el correo no deseado, y escriba el **Código
   recibido**. Vence a los 15 minutos y sirve una sola vez.
4. Escriba dos veces la contraseña nueva y presione **Cambiar contraseña**.
5. Ingrese con la contraseña nueva.

![Recuperar la contraseña](img/recuperar-password.png)

El sistema responde lo mismo aunque el usuario no exista, esté inactivo o no
tenga email: si el código no llega, revise que haya escrito bien su usuario.
Para pedir otro código, espere un minuto; el anterior deja de servir.

**Sin email o sin internet,** pídale a un administrador que le asigne una
contraseña nueva (ver *Usuarios y roles*). Si usted es el único administrador:

1. En la misma ventana, escriba su usuario y presione **Pedir ayuda a soporte**.
2. Pásele a soporte su usuario y el **Número de solicitud**, que vale por 48
   horas. No le pase ninguna contraseña.
3. **Deje la ventana abierta**: si la cierra, hay que pedir otro número.
4. Escriba el **Código que le dio soporte**, elija la contraseña nueva y presione
   **Cambiar contraseña**.

### El botón de perfil

Arriba a la derecha está el botón de perfil, con sus iniciales y su nombre.
Al presionarlo se despliega un menú:

![Menú del botón de perfil](img/menu-perfil.png)

- **Mi perfil:** sus datos y su teléfono y email.
- **Cambiar contraseña.**
- **Cerrar sesión.**

Cualquier usuario puede usar estas tres opciones: no dependen del rol.

### Mi perfil

En **Mi perfil** cada usuario carga su **Teléfono** y su **Email** (los dos
son opcionales) y presiona **Guardar**. Para borrar uno, déjelo vacío y
guarde.

Cargue su **Email**: ahí llega el código para recuperar la contraseña si la
olvida. Si el comercio tiene configurado el correo, Inicio se lo recuerda
mientras le falte.

![Mi perfil](img/mi-perfil.png)

El nombre, el usuario, el documento y el rol se ven pero no se pueden cambiar
desde acá: los cambia un administrador desde **Configuración › Usuarios y
roles** (ver más abajo).

### Cambiar la contraseña

Cada usuario cambia la suya desde el botón de perfil › **Cambiar contraseña**:
escriba la contraseña actual y dos veces la nueva (mínimo 6 caracteres), y
presione **Cambiar contraseña**.

![Cambiar contraseña](img/cambiar-password.png)

Si la olvidó, vea *Si olvidó su contraseña*, más arriba.

### Cerrar sesión

Al terminar el turno, o si otra persona va a usar la PC, presione el botón de
perfil › **Cerrar sesión**. Cerrar sesión no cierra la caja: la caja se cierra
aparte (capítulo **Caja**).

## Licencia

Recién instalado, el sistema funciona completo durante **30 días de prueba**.
El encabezado muestra los días que quedan. Para seguir usándolo después hay que
activar una licencia, que le entrega su proveedor.

Se ve y se activa en **Configuración › Licencia** (sólo administradores):

![Configuración de la licencia](img/licencia.png)

- La pantalla muestra el estado, el cliente, la modalidad (pago único o abono
  con vencimiento), los **módulos** incluidos (por ejemplo, Facturación
  electrónica o Cobros con QR) y las PC habilitadas.
- **Código de esta PC:** cada PC tiene un código. Para habilitar una PC (o
  reemplazar una que se cambió), presione **Copiar** y envíe a su proveedor el
  código de cada PC que va a usar el sistema.

### Activar una licencia

1. Abra **Configuración › Licencia**.
2. Presione **Cargar archivo…** y elija el archivo `.lic` que recibió, o pegue
   la clave en el cuadro (empieza con `GC1.`).
3. Presione **Activar licencia**.

Se activa una sola vez, desde cualquier PC incluida, y vale para todas. Los
cambios se aplican al volver a iniciar sesión.

### Modo sólo consulta

Si la licencia vence, termina la prueba, la PC no está incluida en la licencia
o la fecha de la PC está mal, el sistema pasa a **modo sólo consulta**: se
pueden ver y exportar los datos, pero no registrar ventas ni otras operaciones.
El encabezado lo indica en rojo y, al ingresar, un aviso explica el motivo y qué
hacer.

> Si el aviso dice **Fecha de la PC incorrecta**, corrija la fecha y la hora de
> Windows: el sistema detecta cuando el reloj quedó atrasado.

## Datos de la empresa

En **Configuración › Empresa** se cargan los datos que se imprimen en los
comprobantes y reportes:

![Configuración de la empresa](img/empresa.png)

- **Razón social**, **CUIT** y **Condición frente al IVA** son obligatorios.
  La condición frente al IVA define qué factura emite (A y B, o C).
- **Inicio de actividades** e **Ingresos brutos** se imprimen en las facturas.
- **Logo:** presione **Seleccionar…** y elija una imagen PNG, JPG, GIF o BMP de
  hasta 2 MB. Sale en los comprobantes si así se configura en **Sistema**.
- **Control del efectivo en caja:** opcional. Ver *Control del efectivo* en el
  capítulo **Caja**.

Presione **Guardar** para guardar los cambios o **Descartar cambios** para
volver a los datos guardados.

## Parámetros del sistema

En **Configuración › Sistema** se adapta el sistema a la forma de trabajar del
comercio. Los cambios rigen desde la próxima operación en todas las PC, sin
reiniciar.

![Parámetros del sistema](img/configuracion-sistema.png)

| Parámetro | Para qué sirve |
|-----------|----------------|
| Exigir una caja abierta para vender | Si se exige (lo habitual), sólo vende quien tiene su caja abierta. Si no, la venta queda sin caja y su efectivo no se suma a ninguna. |
| Forma de pago por defecto | La que aparece elegida en cada venta nueva. |
| Comprobante por defecto | Factura electrónica (si está habilitada), ticket o remito. |
| Redondeo del total | Redondea el total de cada venta hacia abajo (a los 10 centavos, al peso, a los 10 o 100 pesos). La diferencia se registra como descuento. |
| Balanza | Lee en el punto de venta las etiquetas que imprime la balanza (ver abajo). |
| Permitir vender sin stock | Valor que se propone al crear un producto. |
| Unidad de medida por defecto | Valor que se propone al crear un producto. |
| Formato del ticket | Térmico de 58 u 80 mm, o A4. Las facturas y los remitos salen en A4. |
| Imprimir el logo de la empresa | Si se imprime el logo cargado en **Empresa**. |
| Texto al pie de los comprobantes | Horario, redes, política de cambios. |

### Balanza

Si la balanza del comercio imprime etiquetas con código de barras, el punto de
venta puede leerlas y cargar el producto con su peso o su importe:

1. Tilde **Leer en el punto de venta las etiquetas que imprime la balanza**.
2. Con el manual de la balanza o una etiqueta impresa a mano, elija con qué
   números **empieza** la etiqueta, en qué dígito empieza el código del producto,
   cuántos dígitos tienen el código y el valor, y si **El valor es** el peso o el
   importe.
3. Compare la etiqueta de ejemplo que muestra la pantalla con una real.
4. Presione **Guardar**.
5. En cada producto que se pesa, cargue su **Código de balanza** (capítulo
   **Productos y precios**).

Antes de usarlo con clientes, escanee una etiqueta real y verifique el peso o el
importe.

> Si la etiqueta trae el **importe**, el precio cargado en la balanza tiene que
> ser el mismo que en el sistema. Si no, se cobra lo que dice la etiqueta pero se
> descuenta del stock un peso equivocado.

### Impresora de esta PC

Cada PC elige su impresora de comprobantes en la sección **Impresora de esta
PC** de la misma pantalla: elíjala de la lista y presione **Guardar**. Con
**Imprimir prueba** se imprime un ticket de ejemplo. Sin impresora elegida, los
comprobantes se abren en el visor de PDF, desde donde se imprimen o se guardan.

Si acaba de instalar o conectar la impresora y no aparece, presione
**Actualizar lista**.

### Datos iniciales por rubro

Para una instalación nueva, la sección **Datos iniciales por rubro** crea las
categorías típicas del rubro (almacén, kiosco, verdulería, ferretería,
librería, indumentaria, perfumería…) y propone su unidad de medida para los
productos nuevos. Elija el rubro y presione **Cargar datos iniciales**. No
duplica categorías que ya existan.

## Correo

En **Configuración › Correo** se carga la cuenta de email del comercio desde la
que el sistema envía los códigos para recuperar la contraseña. Vale para todas
las PC.

![Configuración del correo](img/correo-config.png)

1. Tilde **Permitir recuperar la contraseña por email**.
2. Complete el **Servidor de correo (SMTP)**, la **Seguridad** y el **Puerto**
   que indica su servicio de correo. Para Gmail: `smtp.gmail.com`, STARTTLS y
   587.
3. Escriba el **Usuario de la cuenta** y su contraseña. Gmail y otros servicios
   no aceptan la habitual: cree una **contraseña de aplicación** en la
   configuración de seguridad de esa cuenta.
4. En **Remitente**, escriba la dirección desde la que salen los mensajes.
5. En **Enviar una prueba**, escriba su email, presione **Enviar prueba** y
   verifique que llegue.
6. Presione **Guardar**.

La contraseña se guarda cifrada. Si después se cambia la clave de conexión con la
base de datos, hay que volver a cargarla.

## Usuarios y roles

Cada persona que use el sistema tiene que tener **su propio usuario**: así
cada venta, cada caja y cada movimiento queda registrado con quién lo hizo.
Los usuarios se administran en **Configuración › Usuarios y roles**.

![Lista de usuarios](img/usuarios.png)

### Roles

Un **rol** es un conjunto de permisos (por ejemplo, *Cajero*: abrir y cerrar
su caja y vender; *Encargado*: además anular ventas y confirmar retiros). El
rol **ADMIN** tiene todos los permisos.

Para crear un rol:

1. En **Configuración › Usuarios y roles**, abra la sub-pestaña **Roles** y
   presione **Nuevo**.
2. Escriba el **Nombre** y, opcional, una **Descripción**.
3. Tilde los permisos. Los permisos están agrupados por módulo (Ventas, Caja,
   Productos…): tildar el módulo le da todos sus permisos. El buscador filtra
   por módulo o permiso.
4. Presione **Guardar**.

![Formulario de un rol con sus permisos](img/rol-form.png)

### Crear un usuario

1. En la sub-pestaña **Usuarios**, presione **Nuevo**.
2. Complete **Nombre**, **Apellido**, **Tipo de documento** y **Documento**.
   **Teléfono** y **Email** son opcionales; cada usuario puede cargarlos o
   cambiarlos después desde **Mi perfil**.
3. Escriba el **Usuario** con el que va a ingresar (por ejemplo, `jperez`).
4. Elija el **Rol** y el **Estado** (Activo).
5. Escriba la **Contraseña** (mínimo 6 caracteres) y repítala.
6. Presione **Guardar**.

![Formulario de un usuario](img/usuario-form.png)

Para cambiarle la contraseña a un usuario (por ejemplo, si la olvidó), edítelo
con el botón del lápiz y escriba la nueva en **Nueva contraseña**; si la deja
en blanco, conserva la actual. La próxima vez que ese usuario ingrese, el
sistema le pide que elija una propia. Para que alguien deje de ingresar, cambie su
**Estado** a Inactivo.
