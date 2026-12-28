# Compras a proveedores

Registrar las compras mantiene el stock al día, guarda el costo de cada
producto y, si se paga en efectivo, descuenta el pago de la caja.

## Registrar una compra

1. Presione **Compras** en el menú y después **Nueva compra**.
2. Elija el **Proveedor** (escriba parte de la razón social o el CUIT).
3. Opcional: el **N° de factura** del proveedor.
4. Revise la **Fecha** y elija la **Forma de pago**.
   Con **Cuenta corriente** se puede indicar el **Vencimiento**.
5. Agregue cada producto:
   - Escanee o escriba el código o el nombre en el buscador.
   - Escriba la **Cantidad** y el **Costo unitario** (al lado se ve el costo
     actual del producto).
   - Presione **Agregar** (o Enter).
6. Revise el total y presione **Registrar compra**. El sistema muestra un
   resumen para confirmar.

![Nueva compra con productos cargados](img/compra-form.png)

Para corregir un renglón, haga doble clic en la cantidad o el costo; **Supr**
quita el renglón seleccionado.

### Opciones de la compra

- **Actualizar el precio de compra de los productos:** si está tildado, los
  productos cuyo costo cambió quedan con el costo nuevo. Después conviene
  revisar los precios de venta (capítulo **Productos y precios**, *Actualizar
  precios*).
- **Mercadería pendiente de recepción:** para un pedido que todavía no llegó.
  La compra se registra pero **no suma stock** hasta marcarla como recibida.
- **Pago en efectivo:** se registra como *Pago a proveedor* en su caja
  abierta. Hace falta tener la caja abierta y efectivo suficiente.
- **Cuenta corriente:** la compra no mueve la caja y suma la deuda al proveedor
  (capítulo **Cuenta de proveedores**).

### Si el producto no está cargado

Si escanea un artículo que no existe en el sistema, se ofrece **Cargar
artículo**: se abre el formulario de producto con el código de barras (o el
nombre que buscó) ya escrito y, al
guardarlo, se vuelve a la compra sin perder lo cargado. Si no tiene permiso
para crear productos, pídale a quien lo tenga que lo cargue.

### Etiquetas de lo que entró

Al registrar una compra que suma stock, el sistema ofrece **Imprimir
etiquetas** de los productos que entraron, con la cantidad de cada uno ya
cargada. Antes de imprimir se puede revisar la lista (capítulo **Productos y
precios**, *Etiquetas*).

## Listado de compras

**Compras** lista las compras con su número, fecha, proveedor, factura, quién
la registró, forma de pago, total y estado. Se filtran por fecha, proveedor y
estado.

![Listado de compras](img/compras.png)

Botones de cada fila:

- **Ver detalle:** los productos, cantidades y costos.
- **Marcar como recibida:** para una compra pendiente cuando llega la
  mercadería; en ese momento se suma al stock.
- **Imprimir etiquetas de lo que entró.**
- **Anular:** ver abajo.

## Anular una compra

Si una compra se cargó mal o se devolvió la mercadería, se **anula** con un
motivo. Queda en el listado marcada como anulada:

- Si había sumado stock, se descuenta.
- Si se pagó en efectivo, el importe vuelve a la caja (a la de la compra o,
  si ya se cerró, a la caja abierta de quien anula).
- Si fue en cuenta corriente, se descuenta la deuda. Lo que ya se hubiera pagado
  queda a favor.

La anulación no se puede deshacer.
