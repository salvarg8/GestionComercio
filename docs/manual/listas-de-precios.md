# Listas de precios

Una **lista de precios** les cobra a algunos clientes un precio distinto del de
venta, por ejemplo uno mayorista. Un cliente sin lista paga el precio de venta.

## Crear una lista

1. Presione **Listas de precios** en el menú y después **Nueva**.
2. Escriba el **Nombre** (por ejemplo, *Mayorista*).
3. Escriba el **Porcentaje sobre el precio de venta**: `-15` rebaja un 15 %,
   `10` aumenta un 10 % y `0` lo deja igual.
4. Opcional: en **Precios fijos**, elija los productos que no siguen el
   porcentaje, escriba su precio y presione **Agregar**.
5. Presione **Guardar**.

![Formulario de una lista de precios](img/lista-precio-form.png)

- Los precios calculados siguen solos al precio de venta. Un **precio fijo no
  cambia solo**.
- Si el comercio redondea los totales (**Configuración › Sistema**), los precios
  calculados se redondean al múltiplo más cercano. Los fijos no.

![Listado de listas de precios](img/listas-precios.png)

## Asignarla a un cliente

En **Clientes**, edite el cliente y elija la **Lista de precios**. El campo
aparece cuando hay al menos una lista cargada, y para cambiarlo hace falta el
permiso de gestionar listas.

## Qué pasa al vender

Al elegir el cliente en el punto de venta (**F4**), los precios ya cargados se
recalculan y la pantalla muestra qué lista se usa. El buscador también muestra
el precio de ese cliente.

- Las **promociones** se aplican sobre el precio de la lista.
- La venta guarda sus precios y el nombre de la lista: cambiarla después no
  modifica las ventas registradas.
- Una etiqueta de balanza con **importe** se imprime con el precio de venta. Si
  el cliente tiene otro precio, se le cobra el peso por el precio de su lista,
  no el importe impreso.

## Actualizar los precios fijos

En **Actualizar precios** (capítulo **Productos y precios**), tilde **Actualizar
también los precios fijos de esos productos en las listas de precios** para
aplicarles el mismo porcentaje. Se ven en la vista previa y en el historial.

## Etiquetas con el precio de una lista

En **Etiquetas**, elija en **Precio que se imprime** si sale el precio de venta
o el de una lista.

## Dar de baja una lista

Sus clientes pasan a pagar el precio de venta. Si se vuelve a habilitar,
recuperan los precios de la lista.
