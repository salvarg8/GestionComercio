# Presupuestos

Un **presupuesto** le ofrece precios a un cliente por un tiempo. Se arma en el
punto de venta, se entrega en PDF y, si el cliente acepta, se convierte en
venta.

Guardarlo **no descuenta stock ni mueve la caja**. No hace falta tener la caja
abierta ni mercadería disponible.

## Hacer un presupuesto

1. En el **Punto de venta**, cargue los productos y, si quiere, el cliente y el
   descuento. Si no tiene la caja abierta, presione antes **Armar un
   presupuesto**.
2. Presione **Guardar presupuesto** (**F11**).
3. Revise **Válido hasta** (propone 15 días) y, opcional, escriba
   **Observaciones**, que salen en el PDF (por ejemplo, el plazo de entrega).
4. Presione **Guardar presupuesto**.

![Guardar un presupuesto](img/guardar-presupuesto.png)

El PDF sale en A4, con la validez y la leyenda *Documento no válido como
factura*.

Los productos cargados con una etiqueta de balanza con **importe** no se pueden
presupuestar: agréguelos por peso.

## El listado

Se abre con el botón **Presupuestos**, en el punto de venta y en el historial de
ventas. Se filtra por fecha, estado, cliente o número.

![Listado de presupuestos](img/presupuestos.png)

| Estado | Qué significa |
|--------|---------------|
| **Pendiente** | Vigente, todavía no se vendió |
| **Vencido** | Pasó la fecha de validez |
| **Convertido** | Ya se vendió; muestra la venta |
| **Anulado** | No se puede vender |

Botones de cada fila: **Ver detalle**, **Ver el PDF para imprimirlo**, **Guardar
el PDF para enviarlo**, **Convertir en venta** y **Anular**.

## Convertirlo en venta

1. En la fila, presione **Convertir en venta**. Se abre el punto de venta con
   los productos cargados.
2. Revise la venta, elija la forma de pago y confírmela como cualquier otra. A
   partir de acá sí hacen falta la caja abierta y el stock.

- Si está **vigente**, se respetan sus precios, promociones y descuento, aunque
  hayan cambiado.
- Si está **vencido**, se usan los **precios actuales**, sin el descuento que
  tenía. El sistema lo avisa.
- Si cambia una cantidad, se mantiene el precio ofrecido y se aplican las
  promociones de hoy. Los productos que agregue van al precio actual.
- Si tiene cliente, sólo se le puede vender a ese cliente.
- Se convierte **una sola vez**. Si después se anula la venta, haga otro
  presupuesto.

Un presupuesto guardado no se modifica: anúlelo y haga otro.

## Permisos

En el grupo **Presupuestos** del rol: ver (y convertir en venta), crear y
anular. Para crearlos hace falta, además, el permiso de crear ventas.
