# Inventario

El stock de cada producto se actualiza solo con cada venta, compra y
anulación. Este capítulo explica cómo consultarlo y cómo corregirlo cuando no
coincide con lo que hay en el local.

Cada cambio de stock queda registrado como un **movimiento**, con la fecha, el
usuario, el stock anterior, el resultante y el motivo.

## Consultar el stock

**Stock** del menú muestra el stock actual y el mínimo de cada producto, y su
situación: **Normal**, **Stock bajo** (en el mínimo o por debajo), **Sin
stock** o **No maneja stock**.

![Consulta de stock](img/stock.png)

- El buscador encuentra por nombre, código o código de barras.
- Las listas de arriba filtran por categoría y por situación: todos los
  productos, sólo los de stock bajo o sólo los que no tienen stock. Sirven
  para armar el pedido a los proveedores.
- Arriba se ve cuántos productos tienen stock bajo y cuántos están sin stock.
  La pantalla de Inicio también lo muestra.

Los íconos de la columna **Acciones** de cada fila (al pasar el mouse muestran
su nombre) son: **Ver movimientos**, **Registrar entrada**, **Registrar
salida** y **Ajustar stock**.

## Registrar una entrada o una salida

Para la mercadería que entra o sale sin ser una compra ni una venta (por
ejemplo, una devolución de un cliente o un consumo interno):

1. En **Stock**, presione **Registrar entrada** o **Registrar salida** en la
   fila del producto.
2. Escriba la **Cantidad** y el **Motivo**. La pantalla muestra cómo queda el
   stock.
3. Confirme.

![Registrar una entrada de stock](img/entrada-stock.png)

La mercadería que se le compra a un proveedor se registra mejor como
**compra** (capítulo **Compras a proveedores**): además del stock, queda el
costo y el pago.

## Ajustar el stock

Cuando el stock del sistema no coincide con lo que hay (después de contar, por
una rotura, un vencimiento o un robo), se hace un **ajuste**:

1. En **Stock**, presione **Ajustar stock** en la fila del producto.
2. En **Stock real** escriba la cantidad que hay realmente. El sistema muestra
   la **Diferencia** (sobrante o faltante).
3. Elija el **Motivo**: Recuento físico, Rotura, Vencimiento, Robo o pérdida,
   Consumo interno u Otro.
4. Si el motivo es **Otro**, describa el detalle (es obligatorio).
5. Confirme.

![Ajustar el stock de un producto](img/ajuste-stock.png)

Se recomienda hacer un recuento físico periódico (por ejemplo, una categoría
por semana) y ajustar las diferencias.

## Historial de movimientos

**Movimientos** del menú lista todos los cambios de stock: fecha, producto,
tipo (entrada, salida o ajuste), cantidad, stock anterior, stock resultante,
motivo, origen (venta, compra, ajuste…) y usuario.

![Historial de movimientos de stock](img/movimientos.png)

- Se filtra por fechas (**Desde** / **Hasta**) y por producto. Desde **Stock**,
  **Ver movimientos** abre el historial ya filtrado por ese producto.
- **Más antiguos primero** ordena de forma cronológica, para seguir cómo fue
  cambiando el stock de un producto.
