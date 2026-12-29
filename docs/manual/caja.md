# Caja

Cada vendedor trabaja con **su propia caja**: la abre al empezar el turno con
el efectivo que tiene, las ventas en efectivo se suman solas, y al terminar la
cierra contando el dinero. El sistema calcula cuánto debería haber y muestra la
diferencia.

Por defecto, para vender hay que tener la caja abierta (se puede cambiar en
**Configuración › Sistema**).

## Abrir la caja

1. Presione **Caja** en el menú.
2. Presione **Abrir caja**.
3. En **Saldo inicial** escriba el efectivo con el que empieza (el cambio).
4. Presione **Abrir caja**.

![Caja sin abrir](img/caja-sin-abrir.png)

![Abrir la caja con el saldo inicial](img/abrir-caja.png)

Un usuario puede tener una sola caja abierta a la vez. Si no tiene permiso para
abrirla, la pantalla lo indica: pídale a un encargado que se la abra con **Abrir
caja a otro usuario** (ver más abajo).

## La caja abierta

Con la caja abierta, la pantalla muestra el **Saldo inicial**, los
**Ingresos**, los **Egresos** y el **Saldo actual** (el efectivo que debería
haber), y la lista de movimientos con su fecha, tipo, descripción, importe y
usuario.

![Caja abierta con sus movimientos](img/caja-abierta.png)

Se suman solos a la caja:

- Las ventas en **efectivo** (tipo *Venta*). Las ventas con tarjeta,
  transferencia o Mercado Pago no suman: ese dinero no está en el cajón.
- Las anulaciones de ventas en efectivo (*Anulación de venta*), que restan.
- Las devoluciones de productos que se pagan en efectivo (*Devolución de
  venta*), que restan.
- Los pagos en efectivo a proveedores (*Pago a proveedor*), al comprar o desde
  la **Cuenta de proveedores**, que restan.
- Los pagos en efectivo de los clientes a su cuenta corriente (*Cobro*), y su
  anulación (*Anulación de cobro*), que resta. Las ventas en cuenta corriente
  y los recargos no suman: el cliente todavía no pagó (capítulo **Cuenta
  corriente de clientes**).

## Registrar un ingreso o un egreso

Para el dinero que entra o sale del cajón por otros motivos:

1. Presione **Registrar ingreso / egreso**.
2. Elija el **Tipo**:
   - **Gasto:** un pago del comercio (flete, limpieza, artículos de librería).
   - **Retiro:** dinero que se saca de la caja (por ejemplo, para llevar al banco).
   - **Ingreso manual:** dinero que se agrega (por ejemplo, más cambio).
   - **Egreso manual:** otra salida de dinero.
3. Escriba el **Importe** y una **Descripción**. La pantalla muestra cómo queda
   el saldo.
4. Presione **Registrar**.

![Registrar un movimiento de caja](img/movimiento-caja.png)

No se puede sacar más dinero que el saldo de la caja.

### Retiros confirmados por un encargado

Si así se configuró (ver *Control del efectivo*), los **retiros** los tiene que
confirmar un encargado. Si el cajero no tiene ese permiso, el diálogo pide el
**usuario y la contraseña del encargado**, sin cerrar la sesión del cajero.
Quién confirmó queda registrado en el movimiento.

## Cerrar la caja

Al terminar el turno:

1. Cuente el efectivo del cajón.
2. En **Caja**, presione **Cerrar caja**.
3. En **Saldo contado** escriba lo que contó. El sistema muestra el **Saldo
   esperado** y la **Diferencia** (sobrante o faltante).
4. Si hay diferencia, explíquela en **Observación** (opcional).
5. Presione **Cerrar caja**.

![Cierre de caja](img/cerrar-caja.png)

Una vez cerrada, la caja no se puede reabrir: para seguir vendiendo se abre una
nueva. En la PC servidor, después de cada cierre se hace una copia de seguridad
automática.

## Historial de cajas

**Historial de cajas** lista las cajas abiertas y cerradas, con su responsable,
saldos, saldo contado y diferencia. Se filtra por **Estado** y por fecha; con
el botón **Ver movimientos** de la fila se ven todos los movimientos de la caja.

![Historial de cajas](img/caja-historial.png)

## Para encargados

- **Abrir caja a otro usuario:** abre la caja de un empleado que no tiene
  permiso para abrirla. Se elige el usuario y el saldo inicial.
- **Cajas abiertas:** lista las cajas abiertas de los demás usuarios, con su
  saldo, y permite **cerrar** la de alguien que se fue sin cerrarla.

## Control del efectivo

Para no acumular demasiado dinero en el cajón, en **Configuración › Empresa**,
sección **Control del efectivo en caja**, se puede indicar:

| Opción | Efecto |
|--------|--------|
| **Monto máximo en caja** | Cuando el saldo llega a este monto, la caja y el punto de venta muestran un aviso para retirar dinero. Vacío: sin control. |
| **Clientes antes de bloquear** | Cuántas ventas más se permiten después de alcanzar el monto. Pasadas, no se registran ventas hasta que se retire dinero. Vacío: nunca se bloquea; 0: se bloquea apenas se alcanza. |
| **Los retiros los debe confirmar un encargado** | Los retiros necesitan la confirmación de un usuario con el permiso *Confirmar los retiros de caja*. |

Cuando la caja está bloqueada, registre un **Retiro**: al bajar el saldo, se
vuelve a vender normalmente.
