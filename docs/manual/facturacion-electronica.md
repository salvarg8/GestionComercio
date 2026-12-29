# Facturación electrónica

Con la facturación electrónica, el sistema emite facturas A, B o C con CAE de
ARCA al confirmar cada venta, y la nota de crédito al anularla. Para usarla, la
licencia tiene que incluir el módulo **Facturación electrónica**.

Sin facturación electrónica el sistema funciona igual: vende con ticket o
remito.

## Qué hace falta

- **Clave fiscal nivel 3** del comercio en ARCA.
- Un **punto de venta exclusivo para web services**, distinto del que use en
  "Comprobantes en línea" o con controlador fiscal.
- Un **certificado digital** del comercio. El sistema genera el pedido; el
  certificado se obtiene en el sitio de ARCA.

Los pasos que se hacen en el sitio de ARCA los puede hacer usted o su
contador.

## Configurar la facturación

La configura un administrador desde **Configuración › Facturación
electrónica**. La pantalla muestra el estado actual y guía los pasos en orden:
cada paso indica si está hecho, y los que se hacen en ARCA tienen las
instrucciones en pantalla y un botón para abrir el sitio.

![Guía de configuración de la facturación electrónica](img/facturacion-config.png)

### Paso 1. Datos de la empresa

La razón social, el CUIT, la condición frente al IVA y el inicio de actividades
tienen que estar completos en **Configuración › Empresa**. El botón **Ir a los
datos de la empresa** lleva a esa pantalla.

### Paso 2. Clave del certificado en esta PC

El certificado se guarda en la base de datos protegido con una clave que no
queda en la base: así, quien tenga una copia de la base no puede facturar a
nombre del comercio.

- En la primera PC, elija una clave de al menos 8 caracteres, repítala y
  presione **Guardar la clave en esta PC**. **Anótela en un lugar seguro.**
- En cada PC que vaya a facturar se escribe una vez la misma clave.
- Si la pierde, hay que generar un certificado nuevo en ARCA (**Perdí la clave…**).

### Paso 3. Ambiente

**Homologación** es el ambiente de pruebas de ARCA: las facturas no tienen
validez fiscal. Conviene configurar y probar todo primero en homologación y
después pasar a **Producción**. Cada ambiente usa su propio certificado: al
cambiar de ambiente se repiten los pasos 5 a 8.

### Paso 4. Punto de venta

En homologación alcanza con escribir cualquier número (por ejemplo, 1) y
presionar **Guardar punto de venta**. En producción hay que crearlo antes en
ARCA:

1. Ingrese a ARCA con el CUIT y la clave fiscal del comercio.
2. Abra el servicio **Administración de puntos de venta y domicilios** y elija
   la empresa.
3. Entre en **A/B/M de puntos de venta** y presione **Agregar**.
4. Escriba un número que no use (por ejemplo, 3) y elija el sistema **RECE para
   aplicativo y web services** (responsable inscripto o exento) o **Factura
   Electrónica - Monotributo - Web Services** (monotributista). Elija el
   domicilio y acepte.
5. Vuelva al sistema, escriba ese número y presione **Guardar punto de venta**.

![Alta del punto de venta en el sitio de ARCA](img/arca-punto-de-venta.png)

### Paso 5. Generar el pedido de certificado

Presione **Generar y guardar el pedido (.csr)…** y elija dónde guardarlo. El
sistema genera la clave privada del comercio (queda guardada y protegida, nunca
sale del sistema) y el archivo del pedido, que además queda copiado para
pegarlo en ARCA.

### Paso 6. Obtener el certificado en ARCA

**En producción:**

1. Ingrese a ARCA con el CUIT y la clave fiscal del comercio.
2. Abra el servicio **Administración de Certificados Digitales**. Si no
   aparece, agréguelo desde **Administrador de Relaciones de Clave Fiscal ›
   Adherir servicio › ARCA › Servicios interactivos**.
3. Presione **Agregar alias**. En **Alias** escriba el nombre que indica la
   pantalla del sistema, elija el archivo `.csr` del paso 5 y presione
   **Agregar alias**.
4. Presione **Ver** en ese alias y descargue el certificado (archivo `.crt`).

![Administración de Certificados Digitales en el sitio de ARCA](img/arca-certificados.png)

**En homologación** se usa el servicio **WSASS - Autogestión Certificados
Homologación**: **Nuevo certificado**, se escribe el nombre que indica la
pantalla, se pega el pedido y se presiona **Crear DN y obtener certificado**.
El certificado que aparece se copia en el Bloc de notas y se guarda como
`certificado.crt`.

### Paso 7. Importar el certificado

Presione **Importar certificado (.crt)…** y elija el archivo que descargó de
ARCA. Tiene que corresponder al último pedido generado en el sistema.

Si ya tiene un certificado con su clave privada en un archivo `.p12` o `.pfx`
(generado con otro programa), use **Importar .p12 / .pfx…**.

### Paso 8. Autorizar el certificado para facturar

**En producción:**

1. En ARCA abra **Administrador de Relaciones de Clave Fiscal**.
2. Presione **Nueva relación** y después **Buscar**: elija **ARCA ›
   WebServices › Facturación Electrónica**.
3. En **Representante** presione **Buscar** y elija el computador fiscal con
   el nombre que indica la pantalla del sistema.
4. Presione **Confirmar**.

![Nueva relación en el Administrador de Relaciones de ARCA](img/arca-relaciones.png)

**En homologación**, en **WSASS** elija **Crear autorización a servicio**, el
nombre del certificado y el servicio **wsfe - Facturación Electrónica**.

### Paso 9. Probar la conexión

**Probar conexión con ARCA** verifica que la PC llegue a ARCA, que ARCA acepte
el certificado y que el punto de venta esté habilitado. No emite ningún
comprobante.

### Paso 10. Habilitar

Presione **Habilitar la facturación electrónica** para empezar a facturar. Desde ese momento el punto de
venta ofrece la factura que corresponde a cada cliente.

### En las demás PC

En cada PC que va a facturar sólo hay que abrir **Configuración › Facturación
electrónica** y escribir la clave del paso 2. La fecha y la hora de las PC
tienen que estar bien: ARCA rechaza la conexión si el reloj está desfasado.

## Qué factura se emite

El sistema elige la factura según la condición frente al IVA del comercio y
del cliente:

| Comercio | Cliente | Factura |
|----------|---------|---------|
| Responsable inscripto | Responsable inscripto o monotributista (con CUIT) | A |
| Responsable inscripto | Consumidor final, exento y otros | B |
| Monotributista o exento | Cualquiera | C |

- La factura A requiere un cliente identificado con **CUIT**.
- Las ventas a consumidor final desde el monto que fija ARCA tienen que
  identificar al comprador: elija un cliente con documento.

## Facturar una venta

La venta se carga como siempre (capítulo **Ventas**). Con la factura elegida,
la pantalla avisa *"al confirmar se pide el CAE a ARCA"*. Al confirmar:

- Si ARCA autoriza, el sistema informa el CAE y ofrece imprimir la factura.
- Si ARCA no responde o rechaza, **la venta queda registrada igual**, con la
  factura **pendiente de CAE**. El cliente se puede llevar la mercadería: la
  factura se completa después.

## Comprobantes pendientes de CAE

En el listado de **Ventas**, la columna **Factura electrónica** muestra el
estado de cada factura. Cuando hay comprobantes sin CAE, el botón
**Pendientes de CAE** muestra cuántos son y la pantalla de Inicio lo avisa.

![Comprobantes pendientes de CAE](img/comprobantes-pendientes.png)

| Estado | Qué significa | Qué hacer |
|--------|---------------|-----------|
| **Pendiente de CAE** | No se pudo enviar (por ejemplo, sin internet o ARCA fuera de servicio) | **Reintentar** cuando vuelva la conexión |
| **Enviado, sin respuesta de ARCA** | Se envió y no llegó la respuesta | **Reintentar**: primero se verifica en ARCA, así nunca se duplica |
| **Rechazado por ARCA** | ARCA no la aceptó; el motivo figura en la columna **Motivo / observaciones** | Corrija el motivo (por ejemplo, el CUIT o la condición frente al IVA del cliente) y reintente |

Use **Reintentar el seleccionado** o **Reintentar todos los pendientes**. Desde
el listado de ventas también se puede reintentar una venta puntual con
**Reintentar la autorización en ARCA**.

## Anular una venta facturada

Al anular una venta con factura autorizada, el sistema emite la **nota de
crédito** asociada (A, B o C) y pide su CAE. Si la factura no se había enviado
a ARCA, simplemente se cancela. Ver *Anular una venta* en el capítulo
**Ventas**.

Al devolver sólo algunos productos se emite una nota de crédito por lo devuelto
(capítulo **Ventas**, *Devolver o cambiar productos*).

Para entregarle los comprobantes del mes al contador, use el reporte **Libro IVA
ventas** (capítulo **Reportes**).

## Certificado por vencer

El certificado de ARCA vence (normalmente a los dos años). Treinta días antes,
la pantalla de Inicio y la de facturación avisan. Para renovarlo, repita los
pasos 5 a 8 con **Generar un pedido nuevo**: mientras tanto se sigue
facturando con el certificado actual.
