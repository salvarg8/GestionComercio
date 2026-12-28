# Copias de seguridad

Una copia de seguridad guarda **toda** la información del sistema (productos,
ventas, cajas, clientes, configuración) en un archivo. Si la PC servidor se
rompe o se pierde información, con una copia se recupera.

## Copias automáticas

La PC servidor hace sola una copia **por día** y otra **después de cada cierre
de caja**, y conserva las últimas. No hay que hacer nada, pero esas copias
quedan en la misma PC: si el disco se rompe, se pierden con ella. Por eso
conviene configurar la **copia fuera de la PC**.

## Copia fuera de la PC

El sistema puede guardar cada copia automática también en una segunda carpeta:
de OneDrive o Google Drive, de otra PC de la red o de un disco externo.

1. En la **PC servidor**, abra **Configuración › Copias de seguridad**.
2. En **Copia fuera de la PC**, elija la carpeta. Use una **sólo para este
   comercio**.
3. Indique cuántas **copias se conservan ahí**.
4. Presione **Guardar y copiar ahora** y verifique que figure como correcta.

- La pantalla muestra la última copia correcta y, si falla, el motivo. El sistema
  reintenta cada 5 minutos.
- Inicio avisa si la copia falla o si la última correcta tiene más de 3 días.
- Al superar la cantidad, se borran sólo las más viejas que dejó el sistema (con
  `_automatica` en el nombre).
- Con OneDrive o Google Drive, el sistema deja el archivo en la carpeta, pero **no
  controla que haya terminado de subir** a la nube: verifíquelo cada tanto en ese
  programa.
- **Quitar** deja de copiar ahí, sin borrar las copias que ya están.

## Crear una copia

Desde **Configuración › Copias de seguridad**:

1. En **Crear una copia**, presione **Elegir carpeta…** y elija dónde guardarla
   (por ejemplo, un pendrive o una carpeta de Google Drive, OneDrive o
   Dropbox).
2. Presione **Crear copia de seguridad**.

![Copias de seguridad](img/backup.png)

La copia se puede hacer aunque haya otras PC trabajando. El archivo se llama
`gestion_comercio_<fecha>_<hora>.backup`.

> **Recomendación:** si no configuró la copia fuera de la PC, haga una copia en
> un pendrive o en la nube al menos una vez por semana, y guarde el pendrive
> fuera del local.

## Restaurar una copia

Restaurar **reemplaza toda la información actual** por la de la copia: lo
cargado después de esa copia se pierde. Úselo sólo para recuperar información
(por ejemplo, después de cambiar la PC servidor).

1. Asegúrese de que nadie esté por registrar operaciones importantes: las
   demás PC se van a desconectar.
2. En **Restaurar una copia**, presione **Elegir archivo…** y elija el archivo
   `.backup`. También puede elegir una de la lista de **Copias automáticas** y
   presionar **Usar la seleccionada para restaurar**.
3. Presione **Restaurar…** y confirme.
4. Espere a que termine, sin apagar la PC ni cerrar el sistema.
5. Al terminar, el sistema se cierra. Vuelva a abrirlo en esta PC y en todas
   las demás.

Antes de restaurar, el sistema guarda automáticamente una copia de la
información actual (figura en la lista como *Antes de restaurar*). Si la
restauración falla, la información queda como estaba.

Después de restaurar, revise la carpeta de la **copia fuera de la PC**: vuelve a
ser la que estaba configurada cuando se hizo la copia.
