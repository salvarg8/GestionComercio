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

## Límite de crédito

A cada cliente se le puede poner un **límite de crédito**: lo máximo que
puede deber. Se carga en el formulario del cliente (**Clientes** › **Editar**),
en **Límite de crédito (cuenta corriente)**:

- **Vacío:** sin límite, puede deber cualquier importe.
- **0:** sin crédito, no puede comprar en cuenta corriente sin autorización.
- **Un importe:** lo que puede deber como máximo.

Si el cliente tiene saldo a favor, ese dinero se suma a lo que puede comprar.

Cuando una venta en cuenta corriente haría que el cliente deba más que su
límite, el sistema no la registra y muestra el límite, lo que debe, el total
de la venta y en cuánto se pasa:

![Venta que supera el límite de crédito](img/limite-credito.png)

- Si usted tiene permiso para autorizarlo, presione **Autorizar y
  registrar**.
- Si no, un encargado escribe su **Usuario** y su **Contraseña** y presiona
  **Autorizar y registrar**. La venta queda a nombre de quien vende; en el
  detalle de la venta figura quién autorizó superar el límite.
- Si no corresponde, presione **Cancelar** y cobre con otra forma de pago.

Cambiar el límite de un cliente también requiere ese permiso: sin él, el
campo se ve pero no se puede modificar.

## Ver la cuenta de un cliente

Presione **Cuenta corriente** en el menú y elija el cliente en **Cliente**:
escriba parte de su nombre o documento. También se llega desde **Clientes**,
con el botón **Ver cuenta corriente** de la fila del cliente.

![Cuenta corriente de un cliente](img/cuenta-corriente.png)

Arriba se ve:

- **Debe** (en rojo), **Saldo a favor** o **Al día**, con el importe.
- **Ventas en cuenta corriente:** cuántas compras siguen pendientes de pago.
- **Último pago:** importe y fecha.
- **Límite de crédito:** el límite del cliente y cuánto le queda disponible
  para comprar (o en cuánto se pasó, si se autorizó superarlo).

Abajo, los **movimientos**, del más reciente al más antiguo:

| Columna | Qué muestra |
|---------|-------------|
| **Tipo** | *Venta*, *Pago*, *Anulación de venta*, *Anulación de pago* o *Recargo* |
| **Debe** | Lo que el movimiento sumó a la deuda (las compras, los recargos y las anulaciones de pagos) |
| **Haber** | Lo que la descontó (los pagos y las anulaciones de ventas) |
| **Saldo** | Cómo quedó la cuenta después de ese movimiento |
| **Estado** | En las ventas, *Pendiente* o *Pagada*; en los pagos anulados, *Anulado* |

En la lista de **Clientes**, la columna **Cuenta corriente** muestra el saldo
de cada uno, para ver de un vistazo quién debe. Para ver todos los deudores
juntos, con desde cuándo debe cada uno, use el reporte **Deudores de cuenta
corriente** (capítulo **Reportes**).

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

Si devuelve sólo algunos productos, use **Devolver productos** (capítulo
**Ventas**, *Devolver o cambiar productos*): lo devuelto se descuenta de la deuda
de la misma forma.

## Resumen de cuenta

El **resumen de cuenta** es el estado de cuenta para entregarle al cliente:
cuánto debía al empezar el período, cada compra y cada pago del período, y
cuánto debe al terminar. No es una factura.

1. En la cuenta del cliente, presione **Resumen de cuenta**.
2. Elija el período: **Desde** y **Hasta** (propone el mes en curso). Deje
   vacío **Desde** para incluir todos los movimientos desde el principio.
3. Presione **Generar PDF** y elija dónde guardarlo.
4. El resumen se abre en el visor de PDF: desde ahí se imprime o se envía al
   cliente.

![Elegir el período del resumen de cuenta](img/resumen-cuenta.png)

El resumen trae los datos del comercio y del cliente, el **Saldo anterior**
(lo que debía al empezar el período), los movimientos con lo que sumó
(**Debe**) o descontó (**Haber**) cada uno y el saldo que dejó, los totales
del período y el saldo final. Si el período llega hasta hoy, el saldo final es
el mismo que muestra la pantalla. Los pagos anulados aparecen marcados como
*(anulado)*, junto con su anulación.

## Actualizar la deuda (recargo)

Cuando una deuda queda vieja, se puede **actualizar** con un recargo por
porcentaje sobre lo que el cliente debe hoy.

1. En la cuenta del cliente, presione **Actualizar deuda** (sólo se habilita
   si el cliente debe).
2. Escriba el **Recargo (%)**, por ejemplo **5** o **2,5**.
3. Revise la vista previa: el **Recargo** en pesos y cuánto va a deber
   (**Debe después**).
4. Si quiere, escriba una **Observación** (por ejemplo, "actualización de
   diciembre").
5. Presione **Aplicar recargo**.

![Actualizar la deuda con un recargo](img/recargo.png)

El recargo queda en los movimientos como **Recargo**, con el porcentaje y
sobre qué importe se calculó: así queda el historial de cada actualización.
Suma deuda y **no mueve la caja**. Los pagos siguientes cubren primero las
compras más viejas y después los recargos.

El recargo **no se puede anular**: revise bien el porcentaje antes de
aplicarlo. No es un comprobante fiscal; consulte con su contador si
corresponde emitir una nota de débito.

## Permisos

La cuenta corriente tiene su propio grupo de permisos en el rol
(**Configuración › Usuarios y roles**):

- **Ver** el saldo y los movimientos, y sacar el resumen de cuenta. Sin este
  permiso, el botón **Cuenta corriente** del menú y la columna de saldo en
  **Clientes** no aparecen.
- **Registrar pagos.** Sin él, no aparece **Registrar pago**.
- **Anular pagos.** Sin él, no aparece **Anular pago**.
- **Recargos:** actualizar la deuda de los clientes. Sin él, no aparece
  **Actualizar deuda**.
- **Límite de crédito:** modificar el límite de los clientes y autorizar las
  ventas que lo superan. Sin él, hace falta que un encargado autorice esas
  ventas con su usuario y contraseña.

Vender en cuenta corriente sólo requiere poder vender (y, si supera el límite
del cliente, la autorización). El reporte **Deudores de cuenta corriente**
tiene su propio permiso, en el grupo **Reportes**.
