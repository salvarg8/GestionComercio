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

Mientras escribe (desde la segunda letra), debajo del buscador van apareciendo
los productos que coinciden, con su código, el stock disponible y el precio.
Primero salen los que empiezan con lo escrito.

- Baje con la **flecha abajo** hasta el producto y presione **Enter**, o haga
  clic sobre él, para agregarlo.
- **Escape** cierra la lista.
- Si presiona **Enter** sin marcar ninguno, el sistema busca lo escrito como
  siempre. Por eso el lector de código de barras funciona igual que antes.

![Productos sugeridos mientras se escribe en el buscador](img/sugerencias-producto.png)

Para agregar más de una unidad, escriba la cantidad en **Cantidad** antes de
agregar el producto.

La columna **Disponible** muestra el stock. Si un producto no alcanza, el
sistema lo avisa y no deja confirmar hasta corregir la cantidad (salvo que el
producto permita vender sin stock).

### Productos por peso, volumen o largo

Los productos cargados por **kilogramo**, **litro** o **metro** (fiambres,
quesos, productos sueltos, cables, telas) se venden con la cantidad que se
lleva el cliente. Para que funcione, el producto tiene que tener esa **Unidad
de medida** y el **precio por kilo, litro o metro** (ver capítulo
**Productos**).

1. Escanee o busque el producto como cualquier otro.
2. Se abre la ventana **¿Cuánto se vende?** con el precio por kilo (o litro,
   o metro).
3. Escriba la cantidad y vea el subtotal antes de agregarla. Puede escribirla:
   - en la unidad del producto: `0,350` (350 gramos de un producto por kilo);
   - o con la unidad al final: `350 g`, `750 ml`, `80 cm`, `1,5 kg`.
4. Presione **Enter** o **Agregar**.

![Ventana para indicar cuánto se vende de un producto por kilo](img/cantidad-por-peso.png)

Si ya escribió la cantidad en **Cantidad** antes de agregar el producto (por
ejemplo `0,350` o `350 g`), el sistema no pregunta: lo agrega directamente.

En la venta, la cantidad y el precio muestran la unidad: `0,35 kg` a
`$ 14.500,00 /kg`. Para corregir la cantidad, use **F3** y escriba la nueva,
también con unidad si quiere (`400 g`).

Las unidades que se pueden escribir son **kg**, **g**, **l**, **ml**, **m** y
**cm**, siempre de la misma clase que la del producto: a un producto por kilo
no se le pueden indicar mililitros.

### Etiquetas de la balanza

Si está configurado (capítulo **Primeros pasos**, *Balanza*), escanee la etiqueta
que imprimió la balanza y el producto se agrega sin escribir nada:

- **Etiqueta con peso:** agrega ese peso. Si el producto ya está en la venta, lo
  suma.
- **Etiqueta con importe:** cada etiqueta es un renglón que vale lo que dice. Si
  después cambia la cantidad a mano, pasa a valer cantidad por precio.

Si la etiqueta no sirve (mal leída o sin un producto con ese código), el sistema
muestra el motivo y no agrega nada.

### Modificar la venta

- **Cambiar la cantidad:** seleccione el renglón y presione **F3**, o use las
  teclas **+** y **−** para sumar o restar una unidad.
- **Quitar un producto:** seleccione el renglón y presione **Supr**.
- **Vaciar la venta:** **Vaciar venta** (**F8**) quita todos los productos.

### Cliente

Por defecto la venta es a **Consumidor final**. Para venderle a un cliente
cargado, use el campo **Cliente** (**F4**) y escriba parte de su nombre o
documento. El cliente es necesario para emitir factura A, para vender en
cuenta corriente o para identificar al comprador en ventas grandes.

Si el cliente tiene una **lista de precios**, los precios ya cargados se
recalculan y la pantalla muestra qué lista se usa (capítulo **Listas de
precios**).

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

**Cuenta corriente** (fiado) exige elegir el **Cliente** (**F4**): sin
cliente, el sistema lo avisa y no deja confirmar. El botón dice **Cargar a
cuenta corriente**. La venta se suma a lo que debe el cliente, no mueve la
caja y queda **Pendiente** hasta que la pague; si el cliente tenía saldo a
favor que la cubre, queda **Pagada**. Ver el capítulo **Cuenta corriente de
clientes**.

### Combinar formas de pago

Para cobrar una venta con más de una forma de pago (por ejemplo, parte en
efectivo y parte con tarjeta):

1. Presione **Combinar formas de pago** (**F10**).
2. Elija la primera forma de pago, escriba su importe y presione **Agregar**.
3. Repita con las demás. El sistema propone siempre lo que falta cubrir.
4. Si hay una parte en efectivo, escriba con cuánto paga para ver el **Vuelto**.
5. Con el total cubierto, presione **Registrar venta**.

![Combinar formas de pago](img/pago-combinado.png)

- Sólo la parte en efectivo suma a la caja.
- El QR de Mercado Pago y la cuenta corriente **no se combinan** con otras formas
  de pago.
- El comprobante, el detalle y el reporte por forma de pago muestran cada parte.
- Si la venta se anula, a la caja vuelve sólo la parte en efectivo; el sistema
  indica cuánto devolver por fuera.

### Promociones

Las promociones vigentes se aplican solas: aparecen debajo del producto, con lo
que descuentan (capítulo **Promociones**). Si el sistema avisa que **cambió una
promoción o un precio** mientras cargaba la venta, revise el total y confirme de
nuevo.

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
| **F10** | Combinar formas de pago |
| **F11** | Guardar como presupuesto |
| **F12** | Confirmar la venta |

### Avisos del punto de venta

- **No tiene una caja abierta:** presione **Ir a la caja** y ábrala. Para hacer
  un presupuesto no hace falta: presione **Armar un presupuesto**.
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

Si una venta en cuenta corriente superó el límite de crédito del cliente, el
detalle muestra quién la autorizó (**Límite superado, autorizó**).

## Devolver o cambiar productos

Para devolver **algunos** productos de una venta, o cambiarlos por otros, sin
anularla entera:

1. En el listado de ventas, presione **Ver detalle** y después **Devolver
   productos**.
2. Escriba cuánto se **devuelve** de cada producto, o presione **Devolver todo lo
   que queda**.
3. Destilde **Vuelve al stock** en los productos que no se pueden volver a vender.
4. Escriba el **Motivo**.
5. Elija qué hacer con el importe:
   - **Devolver el importe**, o
   - **Cambio: usarlo en una venta nueva**.
6. Revise lo que le corresponde al cliente y presione **Registrar devolución**.

![Devolver productos de una venta](img/devolucion.png)

El importe tiene en cuenta los descuentos de la venta. El dinero vuelve en lo
mismo que se pagó:

- **Efectivo:** sale de la caja.
- **Cuenta corriente:** se descuenta de la deuda; si ya estaba pagada, queda
  saldo a favor.
- **QR de Mercado Pago:** se reembolsa esa parte por Mercado Pago. Si no se pudo
  confirmar, use **Consultar el reembolso** o **Pedir el reembolso** en el
  detalle de la venta.
- **Tarjeta, transferencia y Mercado Pago sin QR:** se devuelve por fuera del
  sistema.

Si la venta tenía factura, se emite una **nota de crédito** por lo devuelto. Para
devolver, la factura tiene que estar autorizada por ARCA.

### Usar un cambio en otra venta

Al registrar un cambio se abre el punto de venta con el importe ya a favor: cargue
los productos nuevos y cobre la diferencia, si la hay. Para usarlo más tarde, en
**Combinar formas de pago** (**F10**) escriba el **N° de devolución** y presione
**Usar devolución**. Lo que sobra sigue disponible. No se combina con QR ni con
cuenta corriente, y no se ofrece en ventas hechas en cuenta corriente.

> Una venta con devoluciones ya **no se puede anular**: devuelva lo que queda.

Hace falta el permiso **Registrar devoluciones y cambios de productos vendidos**.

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
- Si fue en **cuenta corriente**, el importe se descuenta de la deuda del
  cliente y no se mueve la caja. Lo que el cliente ya hubiera pagado de esa
  venta queda como **saldo a favor** (o cubre sus otras compras pendientes).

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
6. Opcional: el **Límite de crédito (cuenta corriente)**, es decir, cuánto
   puede deber como máximo. Vacío, no tiene límite; en 0, no puede comprar en
   cuenta corriente (capítulo **Cuenta corriente de clientes**, *Límite de
   crédito*).
7. Presione **Guardar**.

![Formulario de un cliente](img/cliente-form.png)

Un cliente que ya no se usa se **da de baja** (no se borra: sus ventas se
conservan) y se puede **volver a habilitar** cuando haga falta.

Quien tiene permiso para ver las cuentas corrientes ve además la columna
**Cuenta corriente**, con lo que debe cada cliente (o su saldo a favor), y el
botón **Ver cuenta corriente** en cada fila (capítulo **Cuenta corriente de
clientes**).
