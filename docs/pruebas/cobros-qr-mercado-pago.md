# Pruebas de los cobros con QR de Mercado Pago (COM52)

Registro de los casos de prueba del circuito completo de cobro con QR antes de
usarlo con cobros reales: cobro desde el punto de venta (COM49), recuperación
de cobros pendientes o sin venta (COM50) y reembolso al anular una venta
(COM51), sobre la integración con la API de Orders (COM46 y COM47).

Hay dos partes:

- **A. Pruebas automáticas:** corren con `mvn test` contra un Mercado Pago
  simulado y un PostgreSQL propio (Testcontainers). Cubren la lógica, la
  idempotencia y la concurrencia.
- **B. Pruebas de punta a punta:** se hacen a mano, en el ambiente de prueba de
  Mercado Pago, con la aplicación real, un celular y dos PC. Son las que valen
  para habilitar producción.

Cada caso lleva su resultado: **OK**, **Falla** (con el detalle y la tarjeta
que lo corrige) o **Pendiente** (todavía no se ejecutó).

## A. Pruebas automáticas

Ejecución: `mvn test` (los `*IntegrationTest` necesitan Docker en marcha).

Última corrida: 16/12/2026, sobre el commit `10aaf6e` más los cambios de
COM52. `mvn test` completo: **1018 tests, 0 fallas, 0 errores**. Del circuito
QR pasaron los de integración (`CobrosQrIntegrationTest` 58,
`VentaServiceIntegrationTest` 53, `MigracionesIntegrationTest` 15) y los
unitarios (`ClienteMercadoPagoOrdersTest` 36,
`SeguimientoCobroQrTest` 8, `RecuperacionCobrosQrTest` 6,
`MercadoPagoHttpTest` 11, `SucursalesMercadoPagoServiceImplTest` 9,
`SucursalesMercadoPagoHttpTest` 5, `VerificadorMercadoPagoHttpTest` 4,
`CifradoTokenTest` 5, `EstadoCobroQrTest` 11, `CobroQrFormatoTest` 8,
`EsperaCobroQrDialogTest` 5, `OpcionPagoTest` 3, `VentaFormatoTest` 7,
`MercadoPagoConfigControllerTest` 3).

| Escenario | Tests | Resultado |
|-----------|-------|-----------|
| Creación de la order (QR híbrido en la caja de la PC, referencia como `external_reference` y `X-Idempotency-Key`, vencimiento, ítem) | `ClienteMercadoPagoOrdersTest.crear`, `cuerpoEstable`, `validaciones` | OK |
| Pago acreditado: una sola venta, con lo cobrado aunque cambie el precio, sin efectivo en la caja | `CobrosQrIntegrationTest.acreditacion`, `unaSolaVenta`, `preciosFijos`; `VentaServiceIntegrationTest.ventaDeCobroQr`, `unaSolaVentaPorCobroQr` | OK |
| Importe pagado distinto del cobrado | `CobrosQrIntegrationTest.importeDistinto`; `ClienteMercadoPagoOrdersTest.importe` | OK |
| Rechazo del pedido o del pago | `CobrosQrIntegrationTest.rechazo`, `rechazoAlReintentar`; `SeguimientoCobroQrTest.estadosFinales` | OK |
| Vencimiento | `CobrosQrIntegrationTest.vencido`; `ClienteMercadoPagoOrdersTest.vencida`; `SeguimientoCobroQrTest.vencidoSinConfirmar` | OK |
| Cancelación (también sin confirmar, y de una order ya pagada) | `CobrosQrIntegrationTest.cancelar`, `cancelacionSinConfirmar`, `cancelarSinOrder`; `ClienteMercadoPagoOrdersTest.cancelada`, `cancelarPagada`, `cancelarBloqueada` | OK |
| Cobro cancelado: no se registra la venta ni se mueve la caja; se cobra con otro medio (COM53) | `VentaServiceIntegrationTest.cobroQrCanceladoYCobradoEnEfectivo`, `cobroQrSinAcreditar`; `OpcionPagoTest.accion`; `VentaFormatoTest.cobroQrSinVenta` | OK |
| Pago tardío (el cliente paga después de cancelar o de cerrar la ventana) | `CobrosQrIntegrationTest.cancelacionSinConfirmar`, `pagoConLaAplicacionCerrada`; `ClienteMercadoPagoOrdersTest.cancelarPagada` | OK |
| Corte de internet al crear la order (no se duplica) y al consultar | `CobrosQrIntegrationTest.resultadoDesconocidoSinDuplicar`, `sinConexion`, `consultaFallida`; `ClienteMercadoPagoOrdersTest.corteDespuesDeCrear`, `reintentoNoDuplica`; `SeguimientoCobroQrTest.resultadoDesconocido` | OK |
| Cierre de la aplicación y recuperación al iniciar | `CobrosQrIntegrationTest.pagoConLaAplicacionCerrada`, `recuperacionSinDuplicar`, `listaSinResolver`; `RecuperacionCobrosQrTest` | OK |
| Reembolso de un cobro sin venta (rechazado, sin respuesta, que no llegó, simultáneo) | `CobrosQrIntegrationTest.reembolso`, `reembolsoNoCorresponde`, `reembolsoRechazado`, `reembolsoSinRespuesta`, `reembolsoQueNoLlego`, `reembolsoSimultaneo` | OK |
| Reembolso al anular una venta | `VentaServiceIntegrationTest.anularVentaCobradaConQr`, `anularVentaConCobroYaReembolsado`; `CobrosQrIntegrationTest.reembolsoDeVentaAnulada*` | OK |
| Varias PC a la vez (una venta y un reembolso por cobro, recuperación desde otra PC) | `VentaServiceIntegrationTest.cobroQrSimultaneo`; `CobrosQrIntegrationTest.reembolsoSimultaneo`, `reembolsoDeVentaAnuladaSimultaneo`, `recuperacionDesdeOtraPc`, `cajaPorPc`, `referenciaYOrderUnicas` | OK |
| Stock, caja cerrada y permisos | `CobrosQrIntegrationTest.sinStock`, `permisoDeCobro`, `permisosDeResolucion`; `VentaServiceIntegrationTest.cobroQrConCajaCerrada`, `cobroQrSinStockOReembolsando`, `cobroQrRequierePermiso` | OK |
| Configuración, cifrado del token y prueba de conexión | `CobrosQrIntegrationTest.tokenCifrado`, `tokenFueraDeLosLogs`, `prueba*`; `CifradoTokenTest`; `VerificadorMercadoPagoHttpTest`; `SucursalesMercadoPagoHttpTest` | OK |
| Migraciones V11 a V14 sobre una base existente | `MigracionesIntegrationTest` | OK |

Las pruebas automáticas no reemplazan a las de punta a punta: el Mercado Pago
simulado responde como dice la documentación, no necesariamente como responde
el real (estados intermedios, tiempos, mensajes de error).

## B. Pruebas de punta a punta en el ambiente de prueba

### Preparación

1. **Cuentas de prueba.** En Mercado Pago Developers › Tus integraciones ›
   la aplicación › Cuentas de prueba, crear una cuenta **vendedor** y una
   **comprador**. Las dos tienen que ser de prueba: un usuario real no puede
   pagar a una cuenta de prueba ni al revés.
2. **Access Token de prueba.** Iniciar sesión en Mercado Pago Developers con
   la cuenta vendedor de prueba, crear su aplicación (pagos presenciales con
   código QR) y copiar el Access Token de sus credenciales.
3. **Celular.** Instalar la app de Mercado Pago e iniciar sesión con la cuenta
   comprador de prueba. Cargarle una tarjeta de prueba (las publica Mercado
   Pago en "Tarjetas de prueba"). El nombre del titular decide el resultado del
   pago: `APRO` aprobado, `OTHE` rechazado, `CONT` pendiente. Si se usa dinero
   en cuenta, cargar saldo desde el panel de cuentas de prueba.
4. **Sistema.** Licencia con el módulo `COBRO_QR` (o período de prueba).
   Configuración › Mercado Pago con ambiente **Prueba** y el Access Token del
   punto 2, una sucursal y **dos cajas** (por ejemplo `SUC001CAJA1` y
   `SUC001CAJA2`), la caja 1 en la PC 1 y la caja 2 en la PC 2, prueba de
   conexión correcta y cobros habilitados. Imprimir (o abrir en pantalla) el QR
   de cada caja.
5. **Dos PC** con la misma base, cada una con la clave del token cargada, y
   usuarios con `VENTA_CREAR`, `VENTA_ANULAR` y `COBRO_QR_RESOLVER`.
6. **Productos** con stock y una caja abierta en cada PC.
7. Para revisar después, dejar el log en `DEBUG`:
   `logging.level.org.gestionComercio.mercadopago=DEBUG`.

En cada caso anotar la referencia del cobro (`GC-…`), lo que muestra el
sistema, lo que muestra la actividad de la cuenta vendedor en Mercado Pago y el
resultado.

### Casos

| # | Caso | Pasos | Resultado esperado | Resultado |
|---|------|-------|--------------------|-----------|
| E2E-01 | Configuración y prueba de conexión | Hacer la preparación del punto 4 desde cero en la PC 1; en la PC 2 sólo cargar la clave y elegir la caja 2 | La prueba de conexión informa token válido, cuenta de prueba y caja existente; el QR de la caja abre. La PC 2 ofrece el cobro con QR sin volver a cargar el token | Pendiente |
| E2E-02 | Pago aprobado con el QR de la pantalla | Vender 2 productos, elegir "Mercado Pago QR", F12, escanear el QR de la ventana "Esperando pago" y pagar con titular `APRO` | La ventana pasa a "Pago acreditado" en segundos (intervalo de consulta), la venta se registra con forma de pago Mercado Pago, baja el stock y la caja no suma efectivo. En la actividad de Mercado Pago figura el pago con la referencia | OK (16/12/2026): cobro `GC-8e23066c…` (order `ORDTST01M9ZFXXWJK9CWH29CZPQ5XCBE`, caja CAJA001), $ 1.000 (subtotal $ 2.000, descuento $ 1.000), acreditado a los 12 s (`processed/accredited`); venta 9, ticket N° 6, forma de pago Mercado Pago, con los mismos renglones que el cobro; stock del producto 1 de 85 a 84; sin movimiento en la caja 3. Falta confirmar en la actividad de Mercado Pago y si se escaneó el QR de la pantalla o el impreso |
| E2E-03 | Pago aprobado con el QR impreso de la caja | Igual que E2E-02 pero escaneando el QR impreso de la caja 1 | La app muestra el importe de la venta; mismo resultado que E2E-02 | Pendiente |
| E2E-04 | Pago rechazado | Pagar con titular `OTHE` | La app informa el rechazo. El sistema no registra venta; el cobro sigue esperando el pago y el cliente puede volver a intentar con otro medio dentro del plazo. Si se deja vencer, queda vencido (sin venta, sin aviso) | Pendiente |
| E2E-05 | Pago pendiente | Pagar con titular `CONT` | No se registra la venta mientras Mercado Pago no acredite; si no acredita antes del vencimiento, el cobro queda sin confirmar y aparece en "Cobros con QR sin resolver" | Pendiente |
| E2E-06 | Vencimiento | Con `MERCADOPAGO_VENCIMIENTO_COBRO=2m`, iniciar el cobro y no pagar | Al terminar el tiempo la ventana informa el vencimiento, no hay venta; escanear después muestra que el cobro ya no está disponible | Pendiente |
| E2E-07 | Cancelación | Iniciar el cobro y cancelar con Esc antes de escanear | Se confirma la cancelación en Mercado Pago: el cobro queda cancelado y el QR ya no cobra | Pendiente |
| E2E-08 | Pago tardío | Escanear y dejar el pago listo en el celular; cancelar en la PC; confirmar el pago en el celular enseguida | Si Mercado Pago aceptó el pago, el cobro queda "Pagado sin venta" (no cancelado): aviso en rojo en el encabezado, Inicio y Ventas. Desde "Cobros con QR sin resolver" se registra la venta o se reembolsa | Pendiente |
| E2E-09 | Corte de internet durante la espera | Iniciar el cobro, desconectar la red de la PC, pagar desde el celular (con datos móviles), reconectar | Mientras no hay red la ventana sigue esperando y lo informa; al volver la conexión detecta el pago y registra la venta | Pendiente |
| E2E-10 | Corte de internet al crear el cobro | Desconectar la red y confirmar con QR | El cobro queda "Sin confirmar si se creó" y no se registra venta. Al reconectar, "Consultar de nuevo" (o la recuperación) lo crea con la misma referencia: en Mercado Pago hay una sola order | Pendiente |
| E2E-11 | Cierre de la aplicación con el cobro pagado | Iniciar el cobro, cerrar la aplicación (o terminar el proceso), pagar desde el celular, volver a abrir e iniciar sesión | Al iniciar sesión la recuperación encuentra el pago: aviso de cobro pagado sin venta. Al volver a confirmar la misma venta en el punto de venta se ofrece "Registrar su venta"; se registra una sola vez | Pendiente |
| E2E-12 | Cierre de la aplicación sin pago | Iniciar el cobro, cerrar la aplicación y no pagar | Al volver, el cobro sigue esperando o vencido según el tiempo; antes de volver a cobrar se ofrece "Retomar cobro". Vencido no deja aviso pendiente | Pendiente |
| E2E-13 | Reembolso de un cobro sin venta | Con un cobro pagado sin venta (E2E-08), "Reembolsar el cobro" desde "Cobros con QR sin resolver" | Mercado Pago devuelve el total: el cobro queda reembolsado, deja de avisarse y en la app del comprador figura la devolución | Pendiente |
| E2E-14 | Reembolso al anular una venta | Anular la venta de E2E-02 | El diálogo avisa el importe a devolver; la venta queda anulada, el stock vuelve y Mercado Pago devuelve el total. El detalle de la venta muestra el reembolso como hecho sólo cuando Mercado Pago lo confirma | Pendiente |
| E2E-15 | Reembolso al anular sin internet | Anular una venta cobrada con QR sin red | La venta se anula y el reembolso queda pedido; pasados 2 minutos sin enviarse queda "Venta anulada sin reembolsar" con aviso. Con red, "Pedir el reembolso de nuevo" lo hace una sola vez | Pendiente |
| E2E-16 | Dos PC cobrando a la vez | La PC 1 y la PC 2 inician un cobro al mismo tiempo (cajas distintas) y el comprador paga los dos | Cada PC registra sólo su venta; cada pago queda en su caja en Mercado Pago | Pendiente |
| E2E-17 | Dos PC resolviendo el mismo cobro | Con un cobro pagado sin venta, abrir "Cobros con QR sin resolver" en las dos PC; en una "Registrar la venta" y en la otra "Reembolsar el cobro" casi a la vez | Gana una sola acción: o se registra la venta o se reembolsa, nunca las dos. La otra PC informa que el cobro cambió | Pendiente |
| E2E-18 | Recuperación desde otra PC | Iniciar un cobro en la PC 1, cerrarla, pagar | La PC 2 detecta el pago en la recuperación (1 minuto) y avisa; lo puede resolver aunque no sea su caja | Pendiente |
| E2E-19 | Reembolso hecho desde Mercado Pago | Devolver desde la cuenta vendedor un pago con venta; después anular la venta en el sistema | La recuperación lo muestra reembolsado; anular la venta no pide otro reembolso | Pendiente |
| E2E-20 | Sin el módulo o deshabilitado | Deshabilitar los cobros con QR en la configuración | El punto de venta no ofrece "Mercado Pago QR"; los cobros sin resolver se siguen resolviendo | Pendiente |

Registro de la ejecución:

| Fecha | Quién | Versión (commit) | Casos ejecutados | Observaciones |
|-------|-------|------------------|------------------|---------------|
| 16/12/2026 | | `10aaf6e` + cambios de COM52 | E2E-02 | Ambiente de prueba, una PC (CAJA001). Un producto en lugar de dos, con descuento |

## C. Medición de calidad y paso a producción

Según la guía de Mercado Pago para código QR, después de probar la
integración se **mide su calidad** y recién entonces se **sube a producción**.
Las integraciones con código QR no se miden automáticamente: la medición es
manual, desde Mercado Pago Developers › Tus integraciones › la aplicación ›
Calidad de la integración, con el identificador de un pago (la documentación
de Mercado Pago no es uniforme: según la página pide el ID de una order de
prueba o el de un pago con credenciales de producción; usar el que pida el
panel). El resultado tiene puntaje y acciones obligatorias, recomendadas y
buenas prácticas.

Puntos que probablemente marque la medición, y su situación:

| Punto | Situación en el sistema |
|-------|-------------------------|
| Referencia externa (`external_reference`) | Se envía (`GC-…`, la referencia del cobro) |
| Clave de idempotencia | Se envía en la creación y en cada reembolso |
| Vencimiento de la order | Se envía (`expiration_time`, `MERCADOPAGO_VENCIMIENTO_COBRO`) |
| Descripción e ítems | Se envía un único ítem con el total ("Compra $ …"), no el detalle de productos. Si la medición lo marca como obligatorio, abrir una tarjeta: cambiar el cuerpo cambia la clave de idempotencia de los cobros ya iniciados |
| Notificaciones (webhooks) | No se usan: la aplicación de escritorio no tiene dirección pública. El estado se consulta (`GET /v1/orders/{id}`) y la recuperación cubre lo que pasa con la aplicación cerrada. Justificarlo si la medición lo pide |
| Reembolsos y cancelaciones | Implementados desde el sistema |

Resultado de la medición: puntaje ____ · fecha ____ · acciones pendientes ____.

### Checklist para habilitar producción

- [x] COM50 (recuperación de cobros pendientes o sin venta) terminada.
- [x] COM51 (reembolso al anular una venta) terminada.
- [x] Pruebas automáticas en OK (parte A).
- [ ] Casos E2E-01 a E2E-20 en OK (parte B), o con la falla corregida y vuelta a probar.
- [ ] Medición de calidad aprobada (parte C), sin acciones obligatorias pendientes.
- [ ] Credenciales de producción activadas en la aplicación de Mercado Pago del comercio.
- [ ] En Configuración › Mercado Pago: ambiente **Producción**, Access Token de
      producción, sucursal y cajas creadas en la cuenta real (las de prueba no
      existen en producción), caja de cada PC elegida de nuevo, prueba de
      conexión correcta y QR de cada caja impreso de nuevo.
- [ ] Un cobro real de importe bajo, su venta, su anulación y el reembolso,
      verificados en la cuenta del comercio.
- [ ] Usuarios capacitados con el manual (configuración, uso y cobros
      pendientes): [docs/manual/cobros-qr-mercado-pago.md](../manual/cobros-qr-mercado-pago.md).
