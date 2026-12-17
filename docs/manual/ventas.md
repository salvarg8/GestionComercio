# Ventas

Las ventas se cargan en el **Punto de venta**, que está pensado para trabajar
con el lector de código de barras y el teclado, sin usar el mouse.

## Su primera venta, paso a paso

Antes de vender tiene que tener **la caja abierta** (capítulo **Caja**).

1. Presione **Ventas** en el menú. Se abre el **Punto de venta**.
2. **Escanee** el código de barras del producto con el lector. El producto se
   agrega a la venta con cantidad 1. Si no tiene lector, escriba el código o
   parte del nombre y presione Enter.
3. Repita con cada producto. Si escanea dos veces el mismo, suma la cantidad.
4. Revise el **TOTAL**.
5. Elija la **Forma de pago** (**F5**), por ejemplo **Efectivo**.
6. Si paga en efectivo, escriba en **Paga con** (**F7**) el dinero que le
   entregó el cliente: el sistema calcula el **Vuelto**.
7. Presione el botón azul de confirmar (**F12**), que dice con qué forma de pago
   se registra: por ejemplo, **Registrar venta en efectivo**. El sistema
   muestra un resumen (comprobante, cliente, forma de pago, total y vuelto):
   revíselo y presione otra vez **Registrar venta en efectivo** (o Enter).
8. La venta queda registrada. El sistema ofrece **Imprimir** el comprobante.

![Punto de venta con una venta cargada](img/punto-venta.png)

![Confirmación de la venta](img/confirmar-venta.png)

Después de cada venta, la pantalla queda vacía y lista para la siguiente.

## El punto de venta en detalle

### Buscar productos

En el buscador (**F2**) se puede escribir:

- El **código de barras** o el **código interno**: agrega el producto directamente.
- Parte del **nombre**: si coincide un solo producto lo agrega; si coinciden
  varios, se abre una lista para elegir (con las flechas y Enter).

Para agregar más de una unidad, escriba la cantidad en **Cantidad** antes de
agregar el producto. Los productos que se venden por peso o medida (kilo,
litro, metro) admiten decimales, por ejemplo `0,750`.

La columna **Disponible** muestra el stock. Si un producto no alcanza, el
sistema lo avisa y no deja confirmar hasta corregir la cantidad (salvo que el
producto permita vender sin stock).

### Modificar la venta

- **Cambiar la cantidad:** seleccione el renglón y presione **F3**, o use las
  teclas **+** y **−** para sumar o restar una unidad.
- **Quitar un producto:** seleccione el renglón y presione **Supr**.
- **Vaciar la venta:** **Vaciar venta** (**F8**) quita todos los productos.

### Cliente

Por defecto la venta es a **Consumidor final**. Para venderle a un cliente
cargado, use el campo **Cliente** (**F4**) y escriba parte de su nombre o
documento. El cliente es necesario para emitir factura A o para identificar al
comprador en ventas grandes.

### Comprobante

En **Comprobante** (**F9**) se elige **Factura** (si la facturación
electrónica está habilitada), **Ticket** o **Remito**. El sistema propone el
comprobante por defecto y, si se factura, la factura que corresponde al cliente
(ver capítulo **Facturación electrónica**).

### Forma de pago

Las formas de pago son **Efectivo**, **Tarjeta de débito**, **Tarjeta de
crédito**, **Transferencia**, **Mercado Pago** y **Cuenta corriente**. Sólo
el efectivo se suma a la caja.

Si el comercio cobra con QR de Mercado Pago, aparece además **Mercado Pago QR
(verificación automática)**: ver el capítulo **Cobrar con QR de Mercado Pago**.

El botón de confirmar dice con qué forma de pago se va a registrar la venta:
revíselo antes de presionar **F12**.

### Descuento

En **Descuento ($)** (**F6**) se escribe un descuento en pesos sobre el total.
Si el comercio redondea los totales (**Configuración › Sistema**), el redondeo
se suma al descuento.

### Atajos de teclado

| Tecla | Acción |
|-------|--------|
| **F2** | Ir al buscador de productos |
| **F3** | Cambiar la cantidad del renglón seleccionado (o del último) |
| **+** / **−** | Sumar o restar una unidad al renglón seleccionado |
| **Supr** | Quitar el renglón seleccionado |
| **F4** | Elegir el cliente |
| **F5** | Elegir la forma de pago |
| **F6** | Descuento |
| **F7** | Paga con (efectivo) |
| **F8** | Vaciar la venta |
| **F9** | Elegir el comprobante |
| **F12** | Confirmar la venta |

### Avisos del punto de venta

- **No tiene una caja abierta:** presione **Ir a la caja** y ábrala.
- **Retire dinero de la caja:** la caja llegó al monto máximo de efectivo.
  Registre un retiro (capítulo **Caja**).
- **Caja bloqueada:** se superó el límite de ventas después de alcanzar el
  monto máximo. No se puede vender hasta retirar dinero.

## Imprimir el comprobante

Después de registrar la venta, el sistema pregunta si desea imprimir. El
comprobante sale por la impresora elegida en **Configuración › Sistema** o, si
no hay ninguna, se abre en el visor de PDF para imprimirlo o guardarlo.

Si la impresión falla o el cliente lo pide después, se puede reimprimir desde
el listado de ventas.

## Listado de ventas

**Historial de ventas** (en el punto de venta) muestra todas las ventas, con su
comprobante, fecha, cliente, vendedor, forma de pago, total, estado y estado de
la factura electrónica.

![Listado de ventas](img/ventas-listado.png)

- Se filtran por fecha (**Desde** / **Hasta**), cliente y estado. **Limpiar
  filtros** vuelve a mostrar todas.
- Abajo se ve la cantidad de ventas y el importe vendido de lo filtrado.
- Botones de cada fila: **Ver detalle**, **Imprimir comprobante**, **Anular**
  y, si la factura quedó sin CAE, **Reintentar la autorización en ARCA**.

![Detalle de una venta](img/venta-detalle.png)

## Anular una venta

Una venta mal cargada o devuelta se **anula**: no se borra, queda en el
listado marcada como anulada, con quién, cuándo y por qué.

1. En el listado de ventas, presione **Anular** en la fila de la venta.
2. Revise los datos y escriba el **Motivo de la anulación** (por ejemplo,
   "el cliente devolvió la mercadería").
3. Confirme.

![Anular una venta](img/anular-venta.png)

Al anular:

- Los productos **vuelven al stock**.
- Si la venta fue en **efectivo**, el importe se descuenta de la caja (hay que
  devolverle el dinero al cliente). Si la caja de la venta ya se cerró, se
  descuenta de la caja abierta de quien anula: tiene que tener una abierta y
  con efectivo suficiente.
- Si tenía **factura autorizada**, se emite la **nota de crédito**.
- Si se cobró con **QR de Mercado Pago**, se devuelve el dinero al cliente
  por Mercado Pago.
- Con tarjeta o transferencia, el dinero se devuelve por fuera del sistema.

La anulación no se puede deshacer. Anular requiere un permiso especial: si no
ve el botón, pídaselo a un encargado.

## Clientes

Los clientes se cargan en **Clientes** del menú. Hacen falta para emitir
factura A, para identificar al comprador y para ver las ventas de cada uno.

![Lista de clientes](img/clientes.png)

Para cargar un cliente:

1. Presione **Nuevo**.
2. Elija el **Tipo de documento** (DNI, CUIT, CUIL o pasaporte) y escriba el
   **Número de documento**.
3. Complete **Nombre** y **Apellido**. Con CUIT, el cliente puede ser una
   empresa: escriba la razón social en **Nombre o razón social** y deje vacío
   el apellido.
4. Elija la **Condición frente al IVA**. Para factura A, el cliente tiene que
   tener CUIT y ser responsable inscripto o monotributista.
5. Opcional: teléfono, email y dirección.
6. Presione **Guardar**.

![Formulario de un cliente](img/cliente-form.png)

Un cliente que ya no se usa se **da de baja** (no se borra: sus ventas se
conservan) y se puede **volver a habilitar** cuando haga falta.
