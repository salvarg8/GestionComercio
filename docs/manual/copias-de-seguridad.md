# Copias de seguridad

Una copia de seguridad guarda **toda** la información del sistema (productos,
ventas, cajas, clientes, configuración) en un archivo. Si la PC servidor se
rompe o se pierde información, con una copia se recupera.

## Copias automáticas

La PC servidor hace sola una copia **por día** y otra **después de cada cierre
de caja**, y conserva las últimas. No hay que hacer nada, pero esas copias
quedan en la misma PC: si el disco se rompe, se pierden con ella. Por eso
conviene, además, guardar copias fuera de la PC.

## Crear una copia

Desde **Configuración › Copias de seguridad**:

1. En **Crear una copia**, presione **Elegir carpeta…** y elija dónde guardarla
   (por ejemplo, un pendrive o una carpeta de Google Drive, OneDrive o
   Dropbox).
2. Presione **Crear copia de seguridad**.

![Copias de seguridad](img/backup.png)

La copia se puede hacer aunque haya otras PC trabajando. El archivo se llama
`gestion_comercio_<fecha>_<hora>.backup`.

> **Recomendación:** haga una copia en un pendrive o en la nube al menos una
> vez por semana, y guarde el pendrive fuera del local.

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
