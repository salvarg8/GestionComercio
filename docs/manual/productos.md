# Productos y precios

Cada producto pertenece a una **categoría**, una **marca** y un **proveedor**.
Por eso conviene cargar primero esas tres listas y después los productos.

## Categorías, marcas y proveedores

Se cargan desde **Categorías**, **Marcas** y **Proveedores** del menú. Las tres
pantallas funcionan igual:

1. Presione **Nuevo**.
2. Complete los datos (en categorías y marcas, el **Nombre** y opcionalmente
   una descripción; en proveedores, la **Razón social o nombre** y, opcional,
   CUIT, teléfono, email, dirección y observaciones).
3. Presione **Guardar**.

![Formulario de un proveedor](img/proveedor-form.png)

Con los botones de cada fila se **edita** o se **da de baja** (en categorías,
**Eliminar**). Una marca o un proveedor dado de baja no se borra: deja de
ofrecerse en las pantallas, pero se conserva en las operaciones registradas, y
se puede **volver a habilitar**.

Para una instalación nueva, las categorías típicas del rubro se pueden crear de
una vez desde **Configuración › Sistema** (*Datos iniciales por rubro*).

## Productos

**Productos** lista los productos con su código, código de barras, categoría,
marca, precios, stock y estado. El buscador encuentra por nombre, código o
código de barras, y se puede elegir ver los activos, los dados de baja o todos.

![Lista de productos](img/productos.png)

### Cargar un producto

1. En **Productos**, presione **Nuevo**.
2. Complete:
   - **Código interno**: un código propio, por ejemplo `BEB-001`.
   - **Código de barras**: escanéelo con el lector (opcional; si no tiene, se
     le puede asignar uno al imprimir etiquetas).
   - **Nombre** (el que sale en el ticket) y, opcional, una descripción.
   - **Categoría**, **Marca** y **Proveedor**.
   - **Precio de compra** y **Precio de venta**. Debajo se ve el margen sobre
     el costo.
   - **Alícuota de IVA** (la que se informa en las facturas).
   - **Unidad de medida**: unidad, kilogramo, litro, metro, etc. Los productos
     por kilo, litro o metro se venden con decimales y, al venderlos, el
     sistema pregunta cuánto se lleva el cliente. Para los productos sueltos
     o fraccionados elija **Kilogramo**, **Litro** o **Metro** (no Gramo ni
     Mililitro) y cargue el precio por kilo, litro o metro.
   - **Stock mínimo**: con este stock o menos, el producto aparece como *stock
     bajo*.
   - **Controlar el stock de este producto**: destíldelo para servicios o
     productos que no se cuentan.
   - **Permitir vender sin stock**: deja vender aunque el stock quede negativo.
3. Presione **Guardar**.

![Formulario de un producto](img/producto-form.png)

Un producto nuevo empieza con stock cero. El stock se carga con una **compra**
(capítulo **Compras a proveedores**), con una **entrada** o con un **ajuste**
(capítulo **Inventario**). El **Stock actual** no se escribe a mano en el
formulario.

### Modificar o dar de baja un producto

- **Editar** (botón del lápiz): cambia cualquier dato. El nuevo precio rige
  desde la próxima venta, en todas las PC.
- **Dar de baja**: el producto deja de aparecer en el punto de venta y en las
  operaciones nuevas; las ventas y compras registradas se conservan. Se puede
  **volver a habilitar**.

## Actualizar precios

Para aplicar un aumento (o una rebaja) a muchos productos a la vez, use
**Actualizar precios** del menú:

1. Escriba el **Porcentaje**: `15` para aumentar un 15 %, `-10` para rebajar
   un 10 %.
2. Elija el **Precio a actualizar**: el de venta, el de compra o ambos.
3. Opcional: tilde **Redondear los precios nuevos** y elija el múltiplo (por
   ejemplo, al peso o a los 10 pesos).
4. Elija a qué productos se aplica: una **Categoría**, una **Marca**, un
   **Proveedor** o una combinación. Sin elegir ninguno, se aplica a todos los
   productos activos.
5. Presione **Vista previa** y revise los precios actuales y nuevos de cada
   producto.
6. Presione **Aplicar** y confirme.

![Actualización de precios con la vista previa](img/actualizar-precios.png)

- Si cambia cualquier dato del criterio, la vista previa se descarta y hay que
  generarla de nuevo.
- Si alguien modificó un precio mientras tanto, el sistema no aplica nada y
  pide generar la vista previa otra vez.
- Cada actualización queda en el **Historial** de la misma pantalla, con quién
  y cuándo la hizo. Doble clic en una muestra los precios anteriores y nuevos.
- Al terminar, el sistema ofrece **Reetiquetar** los productos que cambiaron
  de precio (ver *Etiquetas*).

## Etiquetas

**Etiquetas** imprime etiquetas para las góndolas o los productos, con el
nombre, el precio de venta y el código de barras.

![Impresión de etiquetas](img/etiquetas.png)

1. Busque los productos por nombre o código, o filtre por categoría, marca o
   proveedor, y presione **Buscar**.
2. Elija **Cantidad de cada uno** y presione **Agregar a la lista** (o doble
   clic en el producto). Se pueden elegir varios con Ctrl o Shift.
3. En **Etiquetas a imprimir**, revise los productos y las cantidades.
4. Elija el **Formato** de etiqueta.
5. Presione **Vista previa** para ver el PDF, o **Imprimir**.

Opciones:

- **Productos sin código de barras:** se puede **generar un código EAN-13
  interno** (queda guardado en el producto y el punto de venta lo reconoce al
  escanearlo) o **imprimir el código interno** del producto.
- **Empezar en la etiqueta N.º:** para aprovechar una hoja A4 ya empezada.
- Los productos que se venden por kilo, litro o metro llevan una sola etiqueta.

También se llega a esta pantalla con la lista ya cargada desde una **compra**
(*Imprimir etiquetas de lo que entró*) y desde **Actualizar precios**
(*Reetiquetar*).

### Formatos e impresora de etiquetas

En **Configuración › Etiquetas** (o **Configurar formatos e impresora** desde
la pantalla de etiquetas):

- **Impresora de etiquetas de esta PC:** se elige aparte de la de
  comprobantes. Presione **Guardar impresora**. Con **Imprimir prueba** se
  verifica que las medidas coincidan con el papel.
- **Formatos de etiqueta:** el sistema trae los rollos y las hojas A4 más
  comunes. Con **Nuevo** se crea otro indicando el tipo (rollo térmico u hoja
  A4), el ancho y el alto de la etiqueta en milímetros y, en hojas, las filas,
  columnas, márgenes y separaciones. **Marcar como predeterminado** elige el
  formato que viene seleccionado al imprimir.

![Formatos e impresora de etiquetas](img/etiquetas-config.png)
