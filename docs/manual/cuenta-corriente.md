# Cuenta corriente de clientes

La **cuenta corriente** es la libreta del fiado: el cliente se lleva la
mercadería y la paga más adelante, de una vez o en partes. El sistema anota
cada compra y cada pago, y lleva el **saldo** de cada cliente.

- Si el cliente **debe**, el saldo es lo que falta pagar.
- Si pagó de más, le queda **saldo a favor**, que se usa solo en sus próximas
  compras.

Para vender en cuenta corriente, el cliente tiene que estar cargado en
**Clientes** (capítulo **Ventas**).

## Vender en cuenta corriente

1. En el **Punto de venta**, cargue los productos como siempre.
2. Elija el **Cliente** (**F4**). Sin cliente no se puede vender en cuenta
   corriente: el sistema lo avisa y no deja confirmar.
3. En **Forma de pago** (**F5**) elija **Cuenta corriente**.
4. Presione **Cargar a cuenta corriente** (**F12**), revise el resumen y
   confirme.

La venta se suma a lo que debe el cliente y **no mueve la caja**: el dinero
todavía no entró. Queda en estado **Pendiente** hasta que se pague. Si el
cliente tenía saldo a favor que alcanza para cubrirla, queda **Pagada** en el
momento.

Se puede emitir el comprobante que corresponda (ticket, remito o factura):
la factura se emite al vender, aunque el cliente la pague después.

## Ver la cuenta de un cliente

Presione **Cuenta corriente** en el menú y elija el cliente en **Cliente**:
escriba parte de su nombre o documento. También se llega desde **Clientes**,
con el botón **Ver cuenta corriente** de la fila del cliente.

![Cuenta corriente de un cliente](img/cuenta-corriente.png)

Arriba se ve:

- **Debe** (en rojo), **Saldo a favor** o **Al día**, con el importe.
- **Ventas en cuenta corriente:** cuántas compras siguen pendientes de pago.
- **Último pago:** importe y fecha.

Abajo, los **movimientos**, del más reciente al más antiguo:

| Columna | Qué muestra |
|---------|-------------|
| **Tipo** | *Venta*, *Pago*, *Anulación de venta* o *Anulación de pago* |
| **Debe** | Lo que el movimiento sumó a la deuda (las compras) |
| **Haber** | Lo que la descontó (los pagos) |
| **Saldo** | Cómo quedó la cuenta después de ese movimiento |
| **Estado** | En las ventas, *Pendiente* o *Pagada*; en los pagos anulados, *Anulado* |

En la lista de **Clientes**, la columna **Cuenta corriente** muestra el saldo
de cada uno, para ver de un vistazo quién debe.

Un cliente dado de baja sigue apareciendo para elegir: puede seguir debiendo.

## Registrar un pago

El cliente paga contra **todo lo que debe**, no contra una compra en
particular. Puede pagar una parte, todo, o más de lo que debe.

1. En la cuenta del cliente, presione **Registrar pago**.
2. El **Importe** propone lo que debe: déjelo o escriba lo que paga.
3. Elija la **Forma de pago**.
4. Si quiere, escriba una **Observación** (por ejemplo, el número de
   operación de una transferencia).
5. Revise el **Saldo después del pago** y presione **Registrar pago**.
6. El sistema ofrece **Imprimir** el comprobante para entregarle al cliente.

![Registrar un pago del cliente](img/registrar-pago.png)

Qué hace el sistema con el pago:

- Lo descuenta de la deuda empezando por las **compras más viejas**. Cada
  compra que queda cubierta por completo pasa a **Pagada**.
- Si sobra, queda como **saldo a favor** para las próximas compras.
- En **efectivo**, el dinero ingresa a **su caja abierta** como un *Cobro*.
  Si la configuración exige caja abierta para vender y no tiene una, primero
  ábrala (capítulo **Caja**).
- Con tarjeta, transferencia o Mercado Pago no se mueve la caja. Mercado Pago
  se registra a mano: el sistema no genera un cobro con QR, así que verifique
  en Mercado Pago que el dinero se acreditó.

## Comprobante del pago

El comprobante del pago (**Recibo de pago**) muestra el importe pagado, la
forma de pago, quién lo recibió y el saldo del cliente **antes y después** del
pago. No es una factura.

Sale por la impresora de comprobantes de esta PC, en el mismo formato que los
tickets (**Configuración › Sistema**), o se abre en el visor de PDF si no hay
impresora elegida. Para reimprimirlo, presione **Imprimir comprobante del
pago** en la fila del pago. Si el pago se anuló, sale marcado como
**ANULADO**.

## Anular un pago

Un pago mal cargado se **anula**: no se borra, queda en la cuenta marcado
como anulado, con quién, cuándo y por qué.

1. En la fila del pago, presione **Anular pago**.
2. Revise los datos y escriba el **Motivo de la anulación**.
3. Presione **Anular pago**.

![Anular un pago](img/anular-pago.png)

Al anular:

- El cliente **vuelve a deber** ese importe, y las compras que el pago
  cubría vuelven a quedar **Pendientes**.
- Si el pago fue en **efectivo**, el dinero **sale de la caja** (hay que
  devolvérselo al cliente): de la caja del pago si sigue abierta o, si ya se
  cerró, de **su caja abierta**. Tiene que tener una caja abierta con
  efectivo suficiente.
- Con otros medios, la devolución del dinero se hace por fuera del sistema.

La anulación no se puede deshacer.

## Anular una venta en cuenta corriente

Se anula desde el listado de ventas, como cualquier otra (capítulo
**Ventas**, *Anular una venta*). Los productos vuelven al stock, no se mueve
la caja y el importe se **descuenta de la deuda** del cliente. Si el cliente
ya había pagado algo de esa compra, ese dinero no se pierde: cubre sus otras
compras pendientes o le queda como **saldo a favor**.

## Permisos

La cuenta corriente tiene su propio grupo de permisos en el rol
(**Configuración › Usuarios y roles**):

- **Ver** el saldo y los movimientos. Sin este permiso, el botón
  **Cuenta corriente** del menú y la columna de saldo en **Clientes** no
  aparecen.
- **Registrar pagos.** Sin él, no aparece **Registrar pago**.
- **Anular pagos.** Sin él, no aparece **Anular pago**.

Vender en cuenta corriente sólo requiere poder vender.
