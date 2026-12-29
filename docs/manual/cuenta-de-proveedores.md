# Cuenta de proveedores

La **cuenta de proveedores** muestra lo que el comercio les debe a sus
proveedores: las compras a pagar, cuándo vencen y los pagos hechos.

- Si el comercio **debe**, el saldo es lo que falta pagar.
- Si pagó de más, queda **saldo a favor**, que cubre las próximas compras.

## Comprar en cuenta corriente

Al registrar una compra (capítulo **Compras a proveedores**), elija la forma de
pago **Cuenta corriente** y, si quiere, el **Vencimiento**. La compra suma la
deuda al proveedor y **no saca dinero de la caja**. Si la mercadería queda
pendiente de recepción, la deuda se suma igual al registrar la compra.

> Las compras en cuenta corriente cargadas antes de que existiera esta pantalla
> no figuran como deuda, porque el sistema no registraba si se habían pagado.
> Lo que todavía se deba se agrega con **Cargar deuda anterior**.

## Ver la cuenta de un proveedor

Presione **Cuenta de proveedores** en el menú y elija el **Proveedor**. También
se llega desde **Proveedores**, con el botón **Ver cuenta corriente** de la
fila.

![Cuenta de un proveedor](img/cuenta-proveedor.png)

Arriba se ve lo que **se le debe**, lo **Vencido** y el **Próximo vencimiento**.
Abajo, los movimientos, con su vencimiento, lo que sumaron (**Deuda**) o
descontaron (**Pago**), el **Saldo** que dejaron y su estado.

## Registrar un pago

Se paga contra todo lo que se le debe al proveedor, no contra una compra en
particular. Se puede pagar una parte, todo o más de lo que se debe.

1. En la cuenta del proveedor, presione **Registrar pago**.
2. Escriba el **Importe** y elija la **Forma de pago**.
3. Opcional: una **Observación** (por ejemplo, el número de recibo o de
   transferencia).
4. Revise el **Saldo después del pago** y presione **Registrar pago**.

![Registrar un pago a un proveedor](img/pago-proveedor.png)

- El pago cubre primero la deuda que **vence antes**. Lo que sobra queda a
  favor.
- En **efectivo**, el dinero sale de **su caja abierta**, que tiene que tener
  saldo suficiente. Con otra forma de pago no se mueve la caja.

## Cargar una deuda anterior

Para lo que se debía antes de usar esta pantalla:

1. En la cuenta del proveedor, presione **Cargar deuda anterior**.
2. Escriba el **Importe**, el **Detalle** (por ejemplo, el número de factura) y,
   opcional, el **Vencimiento**.
3. Presione **Cargar deuda**.

No cambia el stock ni la caja.

## Anular un pago o una deuda anterior

En la fila del movimiento, presione **Anular**, escriba el **Motivo** y
confirme. El movimiento queda en la cuenta, marcado como anulado. Si el pago
fue en efectivo, el dinero vuelve a la caja. La anulación no se puede deshacer.

Las compras se anulan sólo desde el listado de **Compras**, para corregir
también el stock. Lo que ya se hubiera pagado queda como saldo a favor.

## Ver todo lo que se debe

El reporte **Deuda con proveedores** (capítulo **Reportes**) lista lo que falta
pagar a todos los proveedores: primero lo vencido y después lo que vence antes.
Señala lo que vence en los próximos 7 días.

## Permisos

En el grupo **Cuenta de proveedores** del rol: ver la cuenta, registrar pagos y
cargar deudas anteriores, y anular. El reporte tiene su propio permiso, en el
grupo **Reportes**.
