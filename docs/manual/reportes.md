# Reportes

**Reportes** del menú reúne la información para seguir el negocio. Cada usuario
ve los reportes que su rol le permite.

![Pantalla de reportes con un reporte generado](img/reportes.png)

1. Elija el **Reporte**.
2. Si el reporte es de un período, elija las fechas **Desde** y **Hasta**.
3. Presione **Actualizar**. El reporte se muestra en pantalla.
4. Para guardarlo o enviarlo, presione **Exportar a PDF** o **Exportar a
   Excel** y elija dónde guardarlo. El archivo se abre al terminar.

La pantalla, el PDF y el Excel explican qué incluye cada reporte.

## Reportes disponibles

| Reporte | Qué muestra |
|---------|-------------|
| **Ventas por período** | Las ventas de cada día del período, con sus devoluciones. |
| **Ventas por forma de pago** | Cuánto se vendió en efectivo, con tarjeta, transferencia, etc. |
| **Ventas por usuario** | Cuánto vendió cada vendedor. |
| **Devoluciones y cambios** | Los productos devueltos, el motivo y cómo se devolvió el importe. |
| **Productos más vendidos** | Cantidad vendida de cada producto, de mayor a menor. |
| **Ganancia por producto** y **por categoría** | Ventas, costo, ganancia y margen (ver abajo). |
| **Libro IVA ventas** | Los comprobantes electrónicos del período, para el contador (ver abajo). |
| **Valorización del inventario** | Stock actual de cada producto multiplicado por su precio de compra: cuánto vale la mercadería. |
| **Productos con stock bajo y sin stock** | Para armar el pedido a los proveedores. |
| **Compras por proveedor** | Cuánto se le compró a cada proveedor en el período. |
| **Movimientos de caja** | Ingresos y egresos de efectivo de todas las cajas en el período. |
| **Deudores de cuenta corriente** | Quién debe, cuánto y desde cuándo (ver abajo). |
| **Deuda con proveedores** | Lo que falta pagar a cada proveedor, vencido y por vencer (capítulo **Cuenta de proveedores**). |

Los reportes de ventas y compras no incluyen las operaciones anuladas. Los de
ventas restan lo devuelto en la fecha de la devolución.

## Ganancia

**Ganancia por producto** y **Ganancia por categoría** comparan lo cobrado con el
costo que tenía cada producto al venderlo.

- El descuento general de cada venta se reparte entre sus productos.
- Lo **vendido sin costo registrado** va en su propia columna y no suma ganancia.
  Ahí quedan las ventas anteriores a que el sistema guardara el costo.
- El **IVA no se separa**: cargue el precio de compra y el de venta los dos con
  IVA o los dos sin IVA. Si no, la ganancia no es real.

Como muestran los costos, tienen su propio permiso en el rol.

## Libro IVA ventas

Lista las facturas y notas de crédito autorizadas por ARCA en el período, con el
**neto** y el **IVA** de cada alícuota, lo **exento** y el **total**.

1. Elija **Libro IVA ventas** y las fechas del mes.
2. Presione **Actualizar**.
3. Si avisa que hay comprobantes **sin CAE**, resuélvalos antes (capítulo
   **Facturación electrónica**, *Comprobantes pendientes de CAE*): no están
   incluidos.
4. Expórtelo a Excel o PDF y envíeselo al contador.

- Las notas de crédito **restan**.
- Los comprobantes C no discriminan IVA: su importe va en **Sin discriminar (C)**.
- No incluye tickets, remitos ni comprobantes de prueba.
- Es sólo de ventas: no hay libro de IVA de compras.

Tiene su propio permiso en el rol.

## Deudores de cuenta corriente

Muestra los clientes que deben en cuenta corriente al momento de generarlo
(no usa fechas). Los clientes al día o con saldo a favor no aparecen.

![Reporte de deudores de cuenta corriente](img/reporte-deudores.png)

| Columna | Qué muestra |
|---------|-------------|
| **Venta más vieja sin pagar** | La compra más antigua que el cliente todavía no terminó de pagar. Como los pagos cubren primero las compras más viejas, es desde cuándo debe. |
| **Días** | Cuántos días pasaron desde esa compra. |
| **Antigüedad** | El tramo: *Hasta 30 días*, *31 a 60 días*, *61 a 90 días* o *Más de 90 días*. |
| **Debe** | Lo que debe en total. |

Los clientes que deben hace más tiempo aparecen primero. Abajo, la cantidad
de deudores y el total que se le debe al comercio. Para ver el detalle de un
cliente, use su **Cuenta corriente** (capítulo **Cuenta corriente de
clientes**).

Este reporte tiene su propio permiso en el rol.

## El resumen del día

Para un vistazo rápido sin generar reportes, la pantalla de **Inicio** muestra
las ventas del día, el estado de su caja, las ventas de hoy de cada caja y los
productos con stock bajo o sin stock. **Actualizar** vuelve a consultar los
datos.
