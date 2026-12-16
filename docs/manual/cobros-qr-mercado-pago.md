# Cobrar con QR de Mercado Pago

> Capítulo del manual de usuario (COM39). Mientras el manual no exista
> completo, este capítulo se usa por separado.

Con el cobro con QR, el cliente paga escaneando un código con la app de
Mercado Pago y el sistema **registra la venta sólo cuando Mercado Pago confirma
el pago**. No hace falta mirar el celular del cliente ni la cuenta de Mercado
Pago para saber si pagó.

El dinero entra en la cuenta de Mercado Pago del comercio. Para usarlo, la
licencia tiene que incluir el módulo **Cobro con QR**.

## 1. Configuración (una sola vez)

La hace un administrador (permiso "Configurar los cobros con QR de Mercado Pago", módulo Cobros con QR de Roles) desde
**Configuración › Mercado Pago**. La pantalla guía los pasos en orden:

1. **Clave del token.** Se elige una clave de al menos 8 caracteres. Protege el
   Access Token guardado en la base. Es la misma en todas las PC: anótela en un
   lugar seguro, porque se escribe una vez en cada PC que cobre con QR. Si se
   pierde, hay que volver a cargar el Access Token.
2. **Ambiente y Access Token.** En Mercado Pago Developers, con la cuenta del
   comercio, se crea una aplicación para pagos presenciales con código QR y se
   copia su Access Token. Use **Prueba** para practicar sin dinero real y
   **Producción** para cobrar de verdad. El Access Token permite cobrar y
   devolver dinero: no lo comparta.
3. **Sucursal y cajas.** Mercado Pago necesita una sucursal (el local) y una
   caja por cada puesto de cobro. Se crean desde esta pantalla. Cada caja tiene
   su QR: ábralo, imprímalo y péguelo en el mostrador de ese puesto.
4. **Caja de esta PC.** En cada PC que cobra, elija su caja con "Usar en esta
   PC". Una PC sin caja no ofrece el cobro con QR.
5. **Probar la conexión.** Verifica el token, el ambiente y la caja.
6. **Habilitar** los cobros con QR.

En cada PC nueva sólo hay que escribir la clave del token y elegir su caja.

## 2. Cobrar una venta

1. Cargue la venta en el **Punto de venta** como siempre.
2. En forma de pago elija **Mercado Pago QR (verificación automática)**.
3. Confirme con **F12**. El sistema controla el stock y la caja y abre la
   ventana **Esperando pago**, con el importe, un QR y el tiempo restante
   (10 minutos).
4. El cliente escanea con la app de Mercado Pago el **QR de la pantalla** o el
   **QR impreso de la caja**, y paga.
5. Cuando Mercado Pago confirma, la ventana muestra **Pago acreditado** y la
   venta queda registrada. Se registra con los precios del momento en que
   empezó el cobro, aunque alguien los haya cambiado mientras tanto.

La venta con QR no suma efectivo a la caja: el dinero está en Mercado Pago.

La opción **Mercado Pago (manual, sin verificación)** sigue existiendo para
cuando el cliente transfiere o paga de otra forma: la venta se registra al
confirmar, sin consultar a Mercado Pago. Úsela sólo si ya vio el pago.

### Si el cliente no paga o se arrepiente

- **Cancelar:** presione **Esc** o "Cancelar cobro". El sistema cancela el
  cobro en Mercado Pago y el QR deja de cobrar. Si el cliente llegó a pagar
  justo antes, no se cancela: queda como *pagado sin venta* (ver el punto 3).
  Con el cobro cancelado **no se registra ninguna venta**: se vuelve al punto
  de venta con la misma venta cargada (productos, cliente, comprobante y
  descuento) y la lista de formas de pago abierta, sin ninguna elegida. Elija
  otro medio y confirme de nuevo. El botón de confirmar dice con qué medio se
  registra ("Registrar venta en efectivo", "Cobrar con QR"…): revíselo antes de
  presionar F12.
- **Se termina el tiempo:** el cobro vence y no se registra nada. Vuelva a
  confirmar para generar un cobro nuevo.
- **Pago rechazado:** la app del cliente le avisa. Puede intentar con otro
  medio mientras no venza el tiempo.
- Si no se pudo confirmar la cancelación (por ejemplo, sin internet), el cobro
  queda pendiente. Al volver a cobrar la misma venta, el sistema ofrece
  **Retomar cobro** para ver si se pagó o cancelarlo. No elija "Cobrar de
  nuevo igual" si el cliente pudo haber pagado: cobraría dos veces.

## 3. Cobros pendientes: qué hacer

El sistema nunca pierde un cobro, aunque se corte internet o la luz, se cierre
la aplicación o el cliente pague tarde. Cada PC vuelve a consultar los cobros
sin resolver al iniciar sesión y después cada minuto.

Cuando hay algo que resolver aparece un **aviso en rojo** en el encabezado, en
Inicio y en el listado de Ventas. Se resuelve en **Ventas › Cobros con QR sin
resolver** (permiso "Ver los cobros con QR sin resolver…" de Roles), desde cualquier PC:

| Estado | Qué significa | Qué hacer |
|--------|---------------|-----------|
| **Pagado sin venta** | El cliente pagó pero la venta no se registró (corte, cierre, pago después de cancelar, falta de stock) | Si el cliente se llevó los productos: **Registrar la venta**. Si no se los llevó o pagó dos veces: **Reembolsar el cobro** |
| **Esperando pago** / **Vencido sin confirmar** | No se sabe todavía si el cliente pagó | **Consultar de nuevo**. Si sigue sin pago y el cliente se fue, **Cancelar** |
| **Sin confirmar si se creó** | Se cortó la conexión justo al crear el cobro | **Consultar de nuevo**: si no venció, lo termina de crear sin duplicarlo. Vencido y sin pago, **Descartar cobro** |
| **Venta anulada sin reembolsar** | Se anuló la venta pero Mercado Pago no hizo la devolución | **Pedir el reembolso de nuevo** |
| **Reembolso en proceso** | Mercado Pago está procesando la devolución | Esperar: el sistema lo sigue consultando |

Con **Productos del cobro** se ve qué se cobró antes de decidir.

Casos particulares al registrar la venta:

- **La caja del cobro ya se cerró:** la venta va a la caja abierta de quien la
  registra. El vendedor sigue siendo quien cobró.
- **Falta stock:** la venta no se registra. Si el cliente se llevó los
  productos, corrija el stock con un ajuste y vuelva a registrarla; si no, haga
  el reembolso.

Si dos personas resuelven el mismo cobro a la vez, sólo vale la primera
acción: nunca se registran dos ventas ni se devuelve dos veces.

## 4. Anular una venta cobrada con QR

Al **anular** una venta cobrada con QR, el sistema devuelve el total al
cliente por Mercado Pago. El diálogo de anulación avisa el importe que se va a
devolver.

- El **detalle de la venta** muestra la referencia del cobro y el estado del
  reembolso. Figura como hecho sólo cuando Mercado Pago lo confirma.
- Si Mercado Pago lo rechaza o no hay internet, la venta queda anulada igual y
  el cobro pasa a **Venta anulada sin reembolsar**, con aviso. Use "Reintentar
  el reembolso" en el detalle de la venta o en Cobros con QR sin resolver.
- Las ventas con *Mercado Pago manual*, tarjeta o transferencia se anulan como
  siempre: el dinero se devuelve por fuera del sistema.

## 5. Preguntas frecuentes

**El cliente dice que pagó pero la ventana sigue esperando.** Espere unos
segundos: el sistema consulta cada 3 segundos. Si la PC perdió internet, lo
detecta cuando vuelve. No cancele ni cobre de nuevo hasta que el cobro se
resuelva.

**Cerré la aplicación mientras el cliente pagaba.** Ábrala de nuevo: al
iniciar sesión el sistema encuentra el pago y avisa. Registre la venta desde el
aviso o al confirmar de nuevo la venta en el punto de venta (**Registrar su
venta**).

**No aparece la opción Mercado Pago QR.** Revise que la PC tenga caja de
Mercado Pago y la clave del token, que los cobros estén habilitados y que el
usuario tenga permiso para vender.

**Cambié de cuenta de Mercado Pago o pasé de prueba a producción.** Las
sucursales y cajas son de cada cuenta y de cada ambiente: créelas de nuevo,
elija otra vez la caja de cada PC e imprima los QR nuevos.
