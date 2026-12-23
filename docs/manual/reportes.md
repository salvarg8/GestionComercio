# Reportes

**Reportes** del menú reúne la información para seguir el negocio. Cada usuario
ve los reportes que su rol le permite.

![Pantalla de reportes con un reporte generado](img/reportes.png)

1. Elija el **Reporte**.
2. Si el reporte es de un período, elija las fechas **Desde** y **Hasta**.
3. Presione **Actualizar**. El reporte se muestra en pantalla.
4. Para guardarlo o enviarlo, presione **Exportar a PDF** o **Exportar a
   Excel** y elija dónde guardarlo. El archivo se abre al terminar.

## Reportes disponibles

| Reporte | Qué muestra |
|---------|-------------|
| **Ventas por período** | Las ventas de cada día del período. |
| **Ventas por forma de pago** | Cuánto se vendió en efectivo, con tarjeta, transferencia, etc. |
| **Ventas por usuario** | Cuánto vendió cada vendedor. |
| **Productos más vendidos** | Cantidad vendida de cada producto, de mayor a menor. |
| **Valorización del inventario** | Stock actual de cada producto multiplicado por su precio de compra: cuánto vale la mercadería. |
| **Productos con stock bajo y sin stock** | Para armar el pedido a los proveedores. |
| **Compras por proveedor** | Cuánto se le compró a cada proveedor en el período. |
| **Movimientos de caja** | Ingresos y egresos de efectivo de todas las cajas en el período. |
| **Deudores de cuenta corriente** | Quién debe, cuánto y desde cuándo (ver abajo). |

Los reportes de ventas y compras no incluyen las operaciones anuladas.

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
