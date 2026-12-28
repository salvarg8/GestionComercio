# Promociones

Las promociones son descuentos que el punto de venta **aplica solo**: un
porcentaje, un 2x1 o un descuento en la segunda unidad.

## Crear una promoción

1. Presione **Promociones** en el menú y después **Nueva**.
2. Escriba el **Nombre**: se imprime en el comprobante (por ejemplo, *2x1 en
   gaseosas*).
3. Elija el **Tipo** y complete sus datos:

| Tipo | Qué hace |
|------|----------|
| **Porcentaje de descuento** | Descuenta ese porcentaje de cada producto. |
| **Lleva y paga (2x1, 3x2)** | El cliente lleva una cantidad y paga menos. Para un 3x2: **Lleva** 3 **y paga** 2. |
| **Descuento en la segunda unidad** | Cada dos unidades, una lleva el descuento. |

4. En **Se aplica a**, elija un **Producto**, una **Categoría** o una **Marca**.
5. Elija **Desde** qué fecha vale y, si termina, **Hasta** cuándo (ese día
   inclusive). Vacío: sin vencimiento.
6. Presione **Guardar**.

![Formulario de una promoción](img/promocion-form.png)

> En **Lleva y paga** y en la **segunda unidad** se cuentan las unidades del
> **mismo producto**: un 2x1 en la categoría Gaseosas no junta una cola con una
> naranja. Estos dos tipos no valen para lo que se vende por peso, volumen o
> largo; el porcentaje sí.

## Ver y modificar las promociones

El listado muestra si cada una está **Vigente**, **Programada** (todavía no
empezó) o **Vencida**. Con los botones de la fila se **edita** o se **da de
baja**; dada de baja deja de aplicarse, y se puede **volver a habilitar**.

![Listado de promociones](img/promociones.png)

Cambiar o dar de baja una promoción no modifica las ventas ya registradas.

## Qué pasa al vender

- Debajo del producto aparecen la promoción y lo que descuenta. Se aplica o se
  quita sola al cambiar la cantidad.
- Cerca del total se ve cuánto ahorra el cliente. El ticket, la factura y el
  detalle de la venta también lo muestran.
- Si a un producto le corresponde más de una promoción, se aplica **la que más
  le conviene al cliente**: no se acumulan. El **Descuento ($)** de la venta se
  puede sumar.
- Si el cliente tiene una lista de precios, la promoción se aplica sobre el
  precio de esa lista (capítulo **Listas de precios**).
- Si alguien cambia una promoción mientras se carga la venta, el sistema avisa
  para revisar el total antes de registrarla.

Al **devolver** parte de una promoción se devuelve lo que se pagó en promedio
por cada unidad: de un 2x1 que costó $ 1.000, devolver una son $ 500.

## Permisos

En el grupo **Promociones** del rol: ver, y crear o modificar promociones. Para
vender con promociones no hace falta ninguno de los dos.
