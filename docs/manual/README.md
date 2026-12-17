# Manual de usuario: cómo mantenerlo

El manual de usuario (COM39) se escribe en Markdown en esta carpeta. La
aplicación lo trae adentro y lo abre en PDF con el botón **Ayuda** del menú o la
tecla **F1**. El script del instalador deja además el PDF junto al instalador,
para entregarlo.

| Archivo | Contenido |
|---------|-----------|
| `capitulos.txt` | Orden de los capítulos. Un capítulo que no está acá no entra en el PDF. |
| `*.md` | Un capítulo por archivo. Empieza con un único título `#`; los `##` van al índice. |
| `img/*.png` | Capturas de pantalla. Las genera `scripts/manual/generar-capturas.ps1`, salvo las del sitio de ARCA (`arca-*.png`). |

Este `README.md` no entra en el manual.

## Escribir

- Para el comerciante y sus empleados: sin términos técnicos, en "usted", con
  los nombres de botones y pantallas en **negrita** tal como aparecen.
- Cada tarea frecuente con su paso a paso numerado y su captura.
- Para nombrar otro capítulo, escriba su nombre en negrita (**Caja**): los
  enlaces entre archivos `.md` quedan como texto en el PDF.
- Una captura se inserta con `![Descripción](img/nombre.png)`. Si el archivo
  todavía no existe, el PDF muestra un aviso de *captura pendiente* en su
  lugar; `GeneradorManualPdfTest` falla si falta alguna que no sea de ARCA.

## Regenerar las capturas

Cuando una versión cambia pantallas, regenere las capturas y revise el texto
de los capítulos afectados (es parte del criterio de aceptación de COM39: el
manual se actualiza con cada versión que cambie pantallas).

```powershell
.\scripts\manual\generar-capturas.ps1
```

Requiere Docker en marcha. Levanta la aplicación contra un PostgreSQL vacío,
carga datos de ejemplo de un almacén (`DatosDeEjemplo`), ingresa como `admin` y
recorre las pantallas (`GuionCapturas`). Mientras corre, la aplicación se abre
y se maneja sola: no use el mouse ni el teclado. Tarda unos minutos.

Para una captura nueva: agregue el paso en `GuionCapturas` con el mismo nombre
de archivo que usa el capítulo.

Las tres capturas del sitio de ARCA (`arca-punto-de-venta.png`,
`arca-certificados.png` y `arca-relaciones.png`) se sacan a mano con la clave
fiscal del comercio, tapando el CUIT y los datos personales.

## Ver el PDF

- Desde la aplicación: **Ayuda** o **F1** (en desarrollo, `mvn javafx:run`).
- Sin abrir la aplicación, después de compilar:

```powershell
mvn -q compile exec:java "-Dexec.mainClass=org.gestionComercio.manual.GeneradorManualPdf" "-Dexec.args=target/manual.pdf"
```
