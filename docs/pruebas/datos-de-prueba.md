# Datos de prueba para la base de desarrollo (COM67)

Datos para probar a mano ventas, caja, stock, cuentas corrientes, usuarios y
roles sin cargarlos uno por uno. Se **suman** a lo que ya tiene la base de
desarrollo: no borran ni modifican nada.

```powershell
docker compose up -d                              # si el PostgreSQL no está en marcha
.\scripts\datos-prueba\cargar-datos-prueba.ps1     # con la aplicación cerrada
```

Tarda menos de un minuto. Después abra la aplicación como siempre
(`mvn javafx:run`).

- **No pisa datos existentes.** Antes de cargar nada, controla que ningún
  código, código de barras, documento, CUIT, usuario ni rol de prueba exista
  ya en la base. Si alguno choca, no carga nada y dice cuál es.
- **Se puede correr de nuevo.** Si los datos ya están (existe el producto
  `PRB-001`), no hace nada.
- **Para otra base**, defina antes `DB_SERVIDOR`, `DB_PUERTO`, `DB_BASE`,
  `DB_USUARIO` y `DB_CONTRASENA`.
- Para empezar de cero: `docker compose down -v` borra la base entera,
  **incluidos sus propios datos**.

## Usuarios

Contraseña de todos: **`prueba123`**.

| Usuario | Rol | Para probar |
|---------|-----|-------------|
| `encargado.prueba` | ENCARGADO (PRUEBA) | Anular ventas, todas las cajas, retiros, autorizar el límite de crédito, recargos, anular pagos, compras, reportes |
| `cajero.prueba` | CAJERO (PRUEBA) | Vender, su caja (la de **hoy queda abierta**), cobrar cuentas corrientes |
| `cajera2.prueba` | CAJERO (PRUEBA) | Otra cajera, con cajas cerradas con faltante |
| `repositor.prueba` | REPOSITOR (PRUEBA) | Productos, precios, etiquetas, stock y compras; no vende ni ve la caja |
| `inactivo.prueba` | CAJERO (PRUEBA) | Usuario inactivo: no puede ingresar |

Los roles tienen nombre propio (`… (PRUEBA)`) para no mezclarse con los roles
que ya tenga la base.

## Qué carga

**Catálogo.** 25 productos `PRB-001` a `PRB-025` con código de barras propio
(`779999…`), en las categorías y marcas existentes si se llaman igual (si no,
las crea), y 3 proveedores de prueba. Casos especiales:

| Producto | Situación |
|----------|-----------|
| `PRB-013` Queso cremoso | Se vende por kilo |
| `PRB-023` Pilas AA | Stock bajo (5, mínimo 6) |
| `PRB-024` Fósforos | Sin stock (ajustado a cero por recuento) |
| `PRB-025` Bolsa de hielo | No controla stock |
| `PRB-012` Yogur | Ajuste por vencimiento |
| `PRB-016` Chocolate | Salida por rotura |

**Clientes** (DNI `491000xx`):

| Cliente | Situación en la cuenta corriente |
|---------|----------------------------------|
| Pereyra | Debe desde hace 120 días (tramo "Más de 90 días"), con un recargo del 8 % |
| Díaz | Debe desde hace 75 días, con un pago parcial y un pago anulado |
| Sosa | Debe desde hace 45 días |
| Molina | Dos compras fiadas en los últimos 20 días; límite de $ 30.000 |
| Acosta | Límite de $ 15.000, superado con autorización hace 2 días |
| Herrera | Compró fiado y pagó todo: saldo cero |
| Kiosco La Esquina Prueba S.R.L. | Responsable inscripto (CUIT), compra fiada hace 2 días |
| Gómez | Sin deuda; compras con tarjeta |
| Torres | Dado de baja (para probar el filtro y **Habilitar**) |

**Historia.** Compras iniciales hace 130 días y una compra anulada hace 60.
Cajas de los usuarios de prueba cerradas hace 120, 75, 45, 20, 7 y 2 días
(con faltantes de $ 500 y $ 1.200 y un sobrante de $ 200), con ventas en
efectivo, débito, crédito, transferencia y cuenta corriente, un gasto, un
retiro y una venta anulada. Hoy, la caja de `cajero.prueba` queda abierta con
cuatro ventas.

No carga facturación electrónica ni cobros con QR.

## Cómo funciona

`CargarDatosDePrueba` (en `src/test/java/org/gestionComercio/datosprueba`)
levanta la aplicación sin ventanas con el perfil `dev` y registra todo con los
servicios, como si se cargara a mano: las ventas van a cajas propias de los
usuarios de prueba, nunca a las cajas de los usuarios existentes. Si la empresa
tiene un monto máximo de efectivo y una caja queda bloqueada, hace un retiro y
sigue.

Para tener historia, cada día se carga hoy y después se corren hacia atrás las
fechas de lo que se acaba de crear (`Corrimiento`), sólo en las filas con id
mayor al que había antes de ese día. Los movimientos de cuenta corriente son
inmutables (trigger de V16): para correr su fecha se apaga el trigger dentro de
la misma transacción y se vuelve a encender, lo que requiere que el usuario de
la base sea dueño de la tabla, como en la base de desarrollo. La aplicación
nunca hace esto: es sólo una herramienta de desarrollo, y no se debe correr
contra la base de un comercio.

Verificado contra un PostgreSQL vacío en Docker: carga completa, segunda
corrida sin cambios y corte sin cargar nada cuando hay datos que chocan.
