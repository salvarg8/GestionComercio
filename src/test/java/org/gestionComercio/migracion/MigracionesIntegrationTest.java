package org.gestionComercio.migracion;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.gestionComercio.support.PostgresTestcontainersConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifica las migraciones de Flyway contra un PostgreSQL vacío: que alcanzan
 * para crear el esquema (Hibernate lo valida al levantar el contexto, con
 * ddl-auto=validate), que las restricciones de V1 se cumplen y que una
 * migración fallida no deja nada a medias.
 *
 * <p>Sin transacción de test: cada sentencia se confirma sola, así una
 * violación de restricción no aborta las siguientes.</p>
 */
@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.show-sql=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresTestcontainersConfig.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class MigracionesIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DataSource dataSource;

    private long categoriaId;
    private long marcaId;
    private long proveedorId;

    @BeforeEach
    void setUp() {
        jdbc.update("delete from productos");
        jdbc.update("delete from categorias");
        jdbc.update("delete from marcas");
        jdbc.update("delete from proveedores");

        categoriaId = insertarMaestro("categorias", "nombre", "Bebidas");
        marcaId = insertarMaestro("marcas", "nombre", "Marca");
        proveedorId = insertarMaestro("proveedores", "razon_social", "Proveedor SA");
    }

    // ------------------------------------------------------------------
    // Esquema
    // ------------------------------------------------------------------

    @Test
    @DisplayName("la base se crea sólo con las migraciones y queda registrada en el historial de Flyway")
    void esquemaCreadoPorFlyway() {
        List<String> versiones = jdbc.queryForList(
                "select version from flyway_schema_history where success order by installed_rank",
                String.class);

        assertTrue(versiones.contains("1"));
        assertTrue(versiones.contains("2"));
        assertTrue(versiones.contains("3"));
        assertEquals(0, jdbc.queryForObject(
                "select count(*) from flyway_schema_history where not success", Integer.class));
    }

    // ------------------------------------------------------------------
    // Índices únicos parciales
    // ------------------------------------------------------------------

    @Test
    @DisplayName("V2 agrega los datos de anulación de ventas con sus restricciones")
    void anulacionDeVentas() {
        List<String> restricciones = jdbc.queryForList(
                "select conname from pg_constraint where conrelid = 'ventas'::regclass", String.class);

        assertTrue(restricciones.containsAll(List.of(
                "fk_ventas_usuario_anulacion", "ck_ventas_motivo_anulacion", "ck_ventas_anulacion")));
    }

    @Test
    @DisplayName("V3 agrega el comprobante de venta, único por tipo y número")
    void comprobanteDeVenta() {
        List<String> restricciones = jdbc.queryForList(
                "select conname from pg_constraint where conrelid = 'ventas'::regclass", String.class);

        assertTrue(restricciones.containsAll(List.of("uk_ventas_comprobante", "ck_ventas_numero_comprobante")));
        assertTrue(existeTabla("public", "numeradores_comprobante"));
    }

    @Test
    @DisplayName("V3 numera como tickets las ventas existentes y deja el numerador en el último número")
    void comprobanteDeVentasExistentes() {
        // En un esquema aparte: hasta V2, se cargan ventas y recién entonces se aplica V3.
        String esquema = "prueba_v3";

        try {
            flyway(esquema).target("2").load().migrate();

            // Sin controles de claves foráneas: sólo interesan las ventas.
            String venta = "('ACTIVO', now(), now(), now(), 10, 0, 10, 'EFECTIVO', 'PAGADA', 1, 1)";
            jdbc.execute("set session_replication_role = replica; "
                    + "insert into " + esquema + ".ventas (estado_registro, fecha_creacion, fecha_modificacion, "
                    + "fecha, subtotal, descuento, total, forma_pago, estado_venta, usuario_id, caja_id) "
                    + "values " + venta + ", " + venta + ", " + venta + "; "
                    + "set session_replication_role = origin");

            flyway(esquema).load().migrate();

            assertEquals(List.of(1L, 2L, 3L), jdbc.queryForList("select numero_comprobante from " + esquema
                    + ".ventas where tipo_comprobante = 'TICKET' order by id", Long.class));
            assertEquals(3L, jdbc.queryForObject("select ultimo_numero from " + esquema
                    + ".numeradores_comprobante where tipo_comprobante = 'TICKET'", Long.class));
        } finally {
            jdbc.execute("drop schema if exists " + esquema + " cascade");
        }
    }

    @Test
    @DisplayName("V6 agrega a la caja el usuario que la abrió y el que la cerró")
    void cajaDeOtroUsuario() {
        List<String> restricciones = jdbc.queryForList(
                "select conname from pg_constraint where conrelid = 'cajas'::regclass", String.class);

        assertTrue(restricciones.containsAll(List.of(
                "fk_cajas_usuario_apertura", "fk_cajas_usuario_cierre", "ck_cajas_usuario_cierre")));
    }

    @Test
    @DisplayName("V6 toma al responsable como quien abrió y cerró las cajas existentes")
    void cajaDeOtroUsuarioEnCajasExistentes() {
        // En un esquema aparte: hasta V5, se cargan cajas y recién entonces se aplica V6.
        String esquema = "prueba_v6";

        try {
            flyway(esquema).target("5").load().migrate();

            // Sin controles de claves foráneas al insertar: sólo interesan las cajas. Los usuarios
            // tienen que existir porque V6 crea claves foráneas hacia ellos.
            jdbc.execute("set session_replication_role = replica; "
                    + "insert into " + esquema + ".usuarios (id, estado_registro, fecha_creacion, "
                    + "fecha_modificacion, usuario, password, nombre, apellido, estado_usuario, empresa_id, "
                    + "rol_id, tipo_documento, documento) values "
                    + "(5, 'ACTIVO', now(), now(), 'cajero1', 'x', 'Ana', 'Pérez', 'ACTIVO', 1, 1, 'DNI', '1'), "
                    + "(6, 'ACTIVO', now(), now(), 'cajero2', 'x', 'Luis', 'Gómez', 'ACTIVO', 1, 1, 'DNI', '2'); "
                    + "insert into " + esquema + ".cajas (estado_registro, fecha_creacion, fecha_modificacion, "
                    + "fecha_apertura, saldo_inicial, estado_caja, usuario_id) values "
                    + "('ACTIVO', now(), now(), now(), 0, 'CERRADA', 5), "
                    + "('ACTIVO', now(), now(), now(), 0, 'ABIERTA', 6); "
                    + "set session_replication_role = origin");

            flyway(esquema).load().migrate();

            assertEquals(List.of(5L, 6L), jdbc.queryForList("select usuario_apertura_id from " + esquema
                    + ".cajas order by id", Long.class));
            assertEquals(Arrays.asList(5L, null), jdbc.queryForList("select usuario_cierre_id from " + esquema
                    + ".cajas order by id", Long.class));
        } finally {
            jdbc.execute("drop schema if exists " + esquema + " cascade");
        }
    }

    @Test
    @DisplayName("V10 agrega el control del efectivo en caja sin control en las empresas existentes")
    void controlEfectivoEnEmpresasExistentes() {
        // En un esquema aparte: hasta V9, se carga una empresa y recién entonces se aplica V10.
        String esquema = "prueba_v10";

        try {
            flyway(esquema).target("9").load().migrate();

            jdbc.execute("insert into " + esquema + ".empresas (estado_registro, fecha_creacion, "
                    + "fecha_modificacion, razon_social, cuit, condicion_iva) "
                    + "values ('ACTIVO', now(), now(), 'Empresa', '30000000007', 'RESPONSABLE_INSCRIPTO')");

            flyway(esquema).load().migrate();

            assertEquals(Arrays.asList(null, null, false), jdbc.queryForList("select monto_maximo_caja, "
                    + "clientes_antes_de_bloqueo, retiro_requiere_confirmacion from " + esquema + ".empresas")
                    .stream()
                    .flatMap(fila -> fila.values().stream())
                    .toList());

            // Clientes antes de bloquear sólo con monto máximo, y ninguno de los dos negativo.
            String actualizar = "update " + esquema + ".empresas set ";
            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(actualizar + "clientes_antes_de_bloqueo = 3"));
            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(actualizar + "monto_maximo_caja = 0"));
            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(actualizar + "monto_maximo_caja = 1000, clientes_antes_de_bloqueo = -1"));
            assertEquals(1, jdbc.update(actualizar + "monto_maximo_caja = 1000, clientes_antes_de_bloqueo = 0"));

            List<String> restricciones = jdbc.queryForList("select conname from pg_constraint "
                    + "where conrelid = '" + esquema + ".movimientos_caja'::regclass", String.class);
            assertTrue(restricciones.contains("fk_movimientos_caja_usuario_autorizacion"));
        } finally {
            jdbc.execute("drop schema if exists " + esquema + " cascade");
        }
    }

    @Test
    @DisplayName("V11 crea los cobros con QR sobre una base existente, con sus restricciones")
    void cobrosQrSobreBaseExistente() {
        // En un esquema aparte: hasta V10, se cargan datos y recién entonces se aplica V11.
        String esquema = "prueba_v11";

        try {
            flyway(esquema).target("10").load().migrate();

            long empresa = jdbc.queryForObject("insert into " + esquema + ".empresas (estado_registro, "
                    + "fecha_creacion, fecha_modificacion, razon_social, cuit, condicion_iva) values ('ACTIVO', "
                    + "now(), now(), 'Empresa', '30000000007', 'RESPONSABLE_INSCRIPTO') returning id", Long.class);
            long rol = jdbc.queryForObject("insert into " + esquema + ".roles (estado_registro, fecha_creacion, "
                    + "fecha_modificacion, nombre) values ('ACTIVO', now(), now(), 'ADMIN') returning id", Long.class);
            long usuario = jdbc.queryForObject("insert into " + esquema + ".usuarios (estado_registro, "
                    + "fecha_creacion, fecha_modificacion, usuario, password, nombre, apellido, estado_usuario, "
                    + "empresa_id, rol_id, tipo_documento, documento) values ('ACTIVO', now(), now(), 'cajero', "
                    + "'x', 'Ana', 'Pérez', 'ACTIVO', ?, ?, 'DNI', '1') returning id", Long.class, empresa, rol);
            long venta = jdbc.queryForObject("insert into " + esquema + ".ventas (estado_registro, "
                    + "fecha_creacion, fecha_modificacion, fecha, tipo_comprobante, numero_comprobante, subtotal, "
                    + "descuento, total, forma_pago, estado_venta, usuario_id) values ('ACTIVO', now(), now(), "
                    + "now(), 'TICKET', 1, 100, 0, 100, 'MERCADO_PAGO', 'PAGADA', ?) returning id",
                    Long.class, usuario);

            flyway(esquema).load().migrate();

            assertTrue(existeTabla(esquema, "configuracion_mercado_pago"));
            assertTrue(existeTabla(esquema, "cobros_qr"));
            assertTrue(existeTabla(esquema, "cobros_qr_detalle"));
            // Las ventas existentes no cambian: siguen siendo Mercado Pago sin cobro (manual).
            assertEquals("MERCADO_PAGO", jdbc.queryForObject("select forma_pago from " + esquema
                    + ".ventas where id = ?", String.class, venta));

            // Configuración: habilitada sólo con token. La caja de Mercado Pago es de cada PC, no está acá.
            assertFalse(existeColumna(esquema, "configuracion_mercado_pago", "external_pos_id"));
            String configuracion = "insert into " + esquema + ".configuracion_mercado_pago (estado_registro, "
                    + "fecha_creacion, fecha_modificacion, access_token, habilitada) "
                    + "values ('ACTIVO', now(), now(), ?, ?)";
            assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(configuracion, null, true));
            assertEquals(1, jdbc.update(configuracion, new byte[]{1}, true));

            String cobro = "insert into " + esquema + ".cobros_qr (estado_registro, fecha_creacion, "
                    + "fecha_modificacion, referencia, order_id, external_pos_id, estado, importe, vencimiento, "
                    + "fecha_acreditacion, usuario_id, venta_id, tipo_comprobante, subtotal, descuento) values "
                    + "('ACTIVO', now(), now(), ?, ?, ?, ?, ?, now(), ?, " + usuario + ", ?, 'TICKET', 100, 0)";
            java.sql.Timestamp ahora = new java.sql.Timestamp(System.currentTimeMillis());

            // Sin caja o con una caja inválida; esperando el pago sin order, importe que no cierra con los
            // totales, venta sin pago acreditado.
            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(cobro, "GC-1", null, null, "CREANDO", 100, null, null));
            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(cobro, "GC-1", null, "CAJA 1", "CREANDO", 100, null, null));
            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(cobro, "GC-1", null, "CAJA001", "ESPERANDO_PAGO", 100, null, null));
            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(cobro, "GC-1", "ORD1", "CAJA001", "ESPERANDO_PAGO", 90, null, null));
            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(cobro, "GC-1", "ORD1", "CAJA001", "ESPERANDO_PAGO", 100, null, venta));
            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(cobro, "GC-1", "ORD1", "CAJA001", "ACREDITADO", 100, null, venta));

            assertEquals(1, jdbc.update(cobro, "GC-1", null, "CAJA001", "CREANDO", 100, null, null));
            assertEquals(1, jdbc.update(cobro, "GC-2", "ORD2", "CAJA001", "ACREDITADO", 100, ahora, venta));
            // Misma referencia, misma order o misma venta: no.
            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(cobro, "GC-1", null, "CAJA001", "CREANDO", 100, null, null));
            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(cobro, "GC-3", "ORD2", "CAJA001", "ESPERANDO_PAGO", 100, null, null));
            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(cobro, "GC-3", "ORD3", "CAJA001", "ACREDITADO", 100, ahora, venta));
        } finally {
            jdbc.execute("drop schema if exists " + esquema + " cascade");
        }
    }

    @Test
    void ambienteMercadoPagoSobreBaseExistente() {
        // Una configuración de Mercado Pago guardada antes de V12 queda en el ambiente de prueba.
        String esquema = "prueba_v12";

        try {
            flyway(esquema).target("11").load().migrate();

            jdbc.update("insert into " + esquema + ".configuracion_mercado_pago (estado_registro, fecha_creacion, "
                    + "fecha_modificacion, access_token, habilitada) values ('ACTIVO', now(), now(), ?, true)",
                    (Object) new byte[]{1});

            flyway(esquema).load().migrate();

            assertEquals("PRUEBA", jdbc.queryForObject("select ambiente from " + esquema
                    + ".configuracion_mercado_pago", String.class));
            assertEquals(1, jdbc.update("update " + esquema + ".configuracion_mercado_pago set ambiente = "
                    + "'PRODUCCION'"));
            assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update " + esquema
                    + ".configuracion_mercado_pago set ambiente = 'OTRO'"));
        } finally {
            jdbc.execute("drop schema if exists " + esquema + " cascade");
        }
    }

    @Test
    @DisplayName("V16 carga las ventas pendientes: el saldo de cada cliente es la suma de sus ventas pendientes")
    void cuentaCorrienteSobreBaseExistente() {
        // En un esquema aparte: hasta V15, se cargan clientes y ventas y recién entonces se aplica V16.
        String esquema = "prueba_v16";
        String e = esquema + ".";

        try {
            flyway(esquema).target("15").load().migrate();

            long empresa = jdbc.queryForObject("insert into " + e + "empresas (estado_registro, fecha_creacion, "
                    + "fecha_modificacion, razon_social, cuit, condicion_iva) values ('ACTIVO', now(), now(), "
                    + "'Empresa', '30000000007', 'RESPONSABLE_INSCRIPTO') returning id", Long.class);
            long rol = jdbc.queryForObject("insert into " + e + "roles (estado_registro, fecha_creacion, "
                    + "fecha_modificacion, nombre) values ('ACTIVO', now(), now(), 'ADMIN') returning id", Long.class);
            long usuario = jdbc.queryForObject("insert into " + e + "usuarios (estado_registro, fecha_creacion, "
                    + "fecha_modificacion, usuario, password, nombre, apellido, estado_usuario, empresa_id, rol_id, "
                    + "tipo_documento, documento) values ('ACTIVO', now(), now(), 'cajero', 'x', 'Ana', 'Pérez', "
                    + "'ACTIVO', ?, ?, 'DNI', '1') returning id", Long.class, empresa, rol);

            String cliente = "insert into " + e + "clientes (estado_registro, fecha_creacion, fecha_modificacion, "
                    + "nombre, tipo_documento, numero_documento, condicion_iva) values ('ACTIVO', now(), now(), ?, "
                    + "'DNI', ?, 'CONSUMIDOR_FINAL') returning id";
            long conTickets = jdbc.queryForObject(cliente, Long.class, "Con tickets", "1");
            long conFactura = jdbc.queryForObject(cliente, Long.class, "Con factura", "2");
            long alDia = jdbc.queryForObject(cliente, Long.class, "Al día", "3");

            String venta = "insert into " + e + "ventas (estado_registro, fecha_creacion, fecha_modificacion, "
                    + "fecha, tipo_comprobante, numero_comprobante, subtotal, descuento, total, forma_pago, "
                    + "estado_venta, cliente_id, usuario_id) values ('ACTIVO', now(), now(), "
                    + "now() - make_interval(days => ?), ?, ?, ?, 0, ?, ?, ?, ?, " + usuario + ") returning id";

            long ticket1 = jdbc.queryForObject(venta, Long.class,
                    5, "TICKET", 1, 1000, 1000, "CUENTA_CORRIENTE", "PENDIENTE", conTickets);
            long ticket2 = jdbc.queryForObject(venta, Long.class,
                    3, "TICKET", 2, 500.50, 500.50, "CUENTA_CORRIENTE", "PENDIENTE", conTickets);
            jdbc.queryForObject(venta, Long.class, 2, "TICKET", 3, 300, 300, "EFECTIVO", "PAGADA", conTickets);
            long factura = jdbc.queryForObject(venta, Long.class,
                    1, "FACTURA_B", null, 2000, 2000, "CUENTA_CORRIENTE", "PENDIENTE", conFactura);
            jdbc.queryForObject(venta, Long.class, 1, "TICKET", 4, 700, 700, "TARJETA_DEBITO", "PAGADA", alDia);
            // Sin cliente o sin importe: no se cargan.
            jdbc.queryForObject(venta, Long.class, 1, "TICKET", 5, 900, 900, "CUENTA_CORRIENTE", "PENDIENTE", null);
            jdbc.queryForObject(venta, Long.class, 1, "REMITO", 1, 0, 0, "CUENTA_CORRIENTE", "PENDIENTE", alDia);
            // Una venta en cuenta corriente ya anulada no se debe.
            long anulada = jdbc.queryForObject(venta, Long.class,
                    1, "TICKET", 6, 800, 800, "CUENTA_CORRIENTE", "PENDIENTE", conTickets);
            jdbc.update("update " + e + "ventas set estado_venta = 'ANULADA', fecha_anulacion = now(), "
                    + "motivo_anulacion = 'Error', usuario_anulacion_id = ? where id = ?", usuario, anulada);

            jdbc.update("insert into " + e + "comprobantes_arca (estado_registro, fecha_creacion, "
                    + "fecha_modificacion, venta_id, tipo_comprobante, estado, ambiente, cuit_emisor, punto_venta, "
                    + "numero, fecha, importe_total) values ('ACTIVO', now(), now(), ?, 'FACTURA_B', 'ENVIADO', "
                    + "'HOMOLOGACION', '30000000007', 3, 123, current_date, 2000)", factura);

            flyway(esquema).load().migrate();

            // Criterio de aceptación: saldo de cada cliente = suma de sus ventas pendientes.
            assertEquals(0, jdbc.queryForObject("select count(*) from " + e + "clientes c where "
                    + "(select coalesce(sum(m.importe), 0) from " + e + "movimientos_cuenta_corriente m "
                    + "where m.cliente_id = c.id) <> "
                    + "(select coalesce(sum(v.total), 0) from " + e + "ventas v "
                    + "where v.cliente_id = c.id and v.estado_venta = 'PENDIENTE')", Integer.class));

            String saldo = "select coalesce(sum(importe), 0) from " + e + "movimientos_cuenta_corriente "
                    + "where cliente_id = ?";
            assertEquals(0, new java.math.BigDecimal("1500.50")
                    .compareTo(jdbc.queryForObject(saldo, java.math.BigDecimal.class, conTickets)));
            assertEquals(0, new java.math.BigDecimal("2000")
                    .compareTo(jdbc.queryForObject(saldo, java.math.BigDecimal.class, conFactura)));
            assertEquals(0, jdbc.queryForObject("select count(*) from " + e + "movimientos_cuenta_corriente "
                    + "where cliente_id = ?", Integer.class, alDia));

            // Un movimiento de venta por venta pendiente, del más viejo al más nuevo, con su referencia.
            List<String> movimientos = jdbc.queryForList("select tipo || '|' || venta_id || '|' || descripcion "
                    + "|| '|' || usuario_id from " + e + "movimientos_cuenta_corriente order by id", String.class);
            assertEquals(List.of(
                    "VENTA|" + ticket1 + "|Ticket N° 00000001|" + usuario,
                    "VENTA|" + ticket2 + "|Ticket N° 00000002|" + usuario,
                    "VENTA|" + factura + "|Factura B N° 0003-00000123|" + usuario), movimientos);
            assertEquals(0, jdbc.queryForObject("select count(*) from " + e + "movimientos_cuenta_corriente m "
                    + "join " + e + "ventas v on v.id = m.venta_id where m.fecha <> v.fecha", Integer.class));

            // Ningún movimiento se edita ni se borra.
            assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update " + e
                    + "movimientos_cuenta_corriente set importe = 1 where venta_id = ?", ticket1));
            assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("delete from " + e
                    + "movimientos_cuenta_corriente where venta_id = ?", ticket1));

            // Restricciones: signo por tipo, forma de pago sólo en pagos, una venta suma deuda una vez,
            // cada movimiento se anula una sola vez y con la venta que anula.
            String movimiento = "insert into " + e + "movimientos_cuenta_corriente (estado_registro, "
                    + "fecha_creacion, fecha_modificacion, cliente_id, tipo, importe, fecha, descripcion, venta_id, "
                    + "forma_pago, movimiento_anulado_id, usuario_id) values ('ACTIVO', now(), now(), "
                    + conTickets + ", ?, ?, now(), 'Movimiento', ?, ?, ?, " + usuario + ")";
            long ventaTicket1 = jdbc.queryForObject("select id from " + e + "movimientos_cuenta_corriente "
                    + "where venta_id = ?", Long.class, ticket1);

            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(movimiento, "PAGO", 100, null, "EFECTIVO", null));
            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(movimiento, "PAGO", -100, null, null, null));
            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(movimiento, "PAGO", -100, null, "CUENTA_CORRIENTE", null));
            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(movimiento, "RECARGO", 100, null, "EFECTIVO", null));
            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(movimiento, "RECARGO", -100, null, null, null));
            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(movimiento, "VENTA", 1000, ticket1, null, null));
            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(movimiento, "ANULACION_VENTA", -1000, null, null, ventaTicket1));
            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(movimiento, "ANULACION_VENTA", -1000, ticket1, null, null));

            assertEquals(1, jdbc.update(movimiento, "PAGO", -100, null, "EFECTIVO", null));
            assertEquals(1, jdbc.update(movimiento, "RECARGO", 100, null, null, null));
            assertEquals(1, jdbc.update(movimiento, "ANULACION_VENTA", -1000, ticket1, null, ventaTicket1));
            assertThrows(DataIntegrityViolationException.class,
                    () -> jdbc.update(movimiento, "ANULACION_VENTA", -1000, ticket1, null, ventaTicket1));

            // Límite de crédito: opcional y no negativo.
            assertEquals(1, jdbc.update("update " + e + "clientes set limite_credito = 0 where id = ?", alDia));
            assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("update " + e
                    + "clientes set limite_credito = -1 where id = ?", alDia));
            assertEquals(1, jdbc.update("update " + e + "clientes set limite_credito = null where id = ?", alDia));
        } finally {
            jdbc.execute("drop schema if exists " + esquema + " cascade");
        }
    }

    private FluentConfiguration flyway(String esquema) {
        return Flyway.configure()
                .dataSource(dataSource)
                .schemas(esquema)
                .createSchemas(true)
                .locations("classpath:db/migration");
    }

    @Test
    @DisplayName("dos productos activos no pueden tener el mismo código interno, sin distinguir mayúsculas")
    void codigoUnicoEntreActivos() {
        insertarProducto("P001", null, "ACTIVO", "0", false);

        assertThrows(DataIntegrityViolationException.class,
                () -> insertarProducto("p001", null, "ACTIVO", "0", false));
    }

    @Test
    @DisplayName("un producto dado de baja libera su código interno y su código de barras")
    void codigosLiberadosAlDarDeBaja() {
        insertarProducto("P001", "7790001000011", "INACTIVO", "0", false);
        insertarProducto("P001", "7790001000011", "INACTIVO", "0", false);

        insertarProducto("P001", "7790001000011", "ACTIVO", "0", false);

        assertEquals(3, jdbc.queryForObject("select count(*) from productos", Integer.class));
    }

    @Test
    @DisplayName("dos productos activos no pueden tener el mismo código de barras")
    void codigoBarrasUnicoEntreActivos() {
        insertarProducto("P001", "7790001000011", "ACTIVO", "0", false);

        assertThrows(DataIntegrityViolationException.class,
                () -> insertarProducto("P002", "7790001000011", "ACTIVO", "0", false));
    }

    // ------------------------------------------------------------------
    // Restricciones CHECK
    // ------------------------------------------------------------------

    @Test
    @DisplayName("el stock no puede ser negativo salvo que el producto lo permita")
    void stockNegativo() {
        assertThrows(DataIntegrityViolationException.class,
                () -> insertarProducto("P001", null, "ACTIVO", "-1", false));

        insertarProducto("P002", null, "ACTIVO", "-1", true);
    }

    @Test
    @DisplayName("los precios de un producto no pueden ser negativos")
    void precioNegativo() {
        long id = insertarProducto("P001", null, "ACTIVO", "0", false);

        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("update productos set precio_venta = -1 where id = ?", id));
    }

    @Test
    @DisplayName("V23 crea a cada venta existente su pago por el total, incluidas las de total cero")
    void pagosDeVentasExistentes() {
        String esquema = "prueba_v23";

        try {
            flyway(esquema).target("22").load().migrate();

            // Sin controles de claves foráneas: sólo interesan las ventas.
            String columnas = " (estado_registro, fecha_creacion, fecha_modificacion, fecha, subtotal, descuento, "
                    + "total, forma_pago, estado_venta, usuario_id, tipo_comprobante, numero_comprobante) values ";
            jdbc.execute("set session_replication_role = replica; "
                    + "insert into " + esquema + ".ventas" + columnas
                    + "('ACTIVO', now(), now(), now(), 100, 10, 90, 'EFECTIVO', 'PAGADA', 1, 'TICKET', 1), "
                    + "('ACTIVO', now(), now(), now(), 50, 0, 50, 'CUENTA_CORRIENTE', 'PENDIENTE', 1, 'TICKET', 2), "
                    + "('ACTIVO', now(), now(), now(), 50, 50, 0, 'TARJETA_DEBITO', 'PAGADA', 1, 'TICKET', 3); "
                    + "set session_replication_role = origin");

            flyway(esquema).load().migrate();

            assertEquals(List.of("EFECTIVO 90.00", "CUENTA_CORRIENTE 50.00", "TARJETA_DEBITO 0.00"),
                    jdbc.queryForList("select forma_pago || ' ' || importe from " + esquema
                            + ".pagos_venta order by venta_id", String.class));
        } finally {
            jdbc.execute("drop schema if exists " + esquema + " cascade");
        }
    }

    // ------------------------------------------------------------------
    // Migración fallida
    // ------------------------------------------------------------------

    @Test
    @DisplayName("una migración que falla se revierte entera")
    void migracionFallidaSeRevierte() {
        // En un esquema aparte, para no tocar el que usan los demás tests.
        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .schemas("prueba_migracion_fallida")
                .createSchemas(true)
                .locations("classpath:db/migration", "classpath:db/migracion-fallida")
                .load();

        try {
            assertThrows(FlywayException.class, flyway::migrate);

            assertFalse(existeTabla("prueba_migracion_fallida", "tabla_de_prueba"),
                    "La tabla creada por la migración fallida no debería existir");
            assertTrue(existeTabla("prueba_migracion_fallida", "productos"),
                    "Las migraciones reales deberían haberse aplicado completas");
            // V999 es la rota: la versión actual queda en la última migración real.
            assertFalse(flyway.info().current().getVersion().isAtLeast("999"));
        } finally {
            jdbc.execute("drop schema if exists prueba_migracion_fallida cascade");
        }
    }

    // ------------------------------------------------------------------
    // Auxiliares
    // ------------------------------------------------------------------

    private boolean existeTabla(String esquema, String tabla) {
        return jdbc.queryForObject(
                "select exists (select 1 from information_schema.tables where table_schema = ? and table_name = ?)",
                Boolean.class, esquema, tabla);
    }

    private boolean existeColumna(String esquema, String tabla, String columna) {
        return jdbc.queryForObject(
                "select exists (select 1 from information_schema.columns where table_schema = ? "
                        + "and table_name = ? and column_name = ?)",
                Boolean.class, esquema, tabla, columna);
    }

    private long insertarMaestro(String tabla, String columna, String valor) {
        return jdbc.queryForObject(
                "insert into " + tabla + " (estado_registro, fecha_creacion, fecha_modificacion, " + columna + ") "
                        + "values ('ACTIVO', now(), now(), ?) returning id",
                Long.class, valor);
    }

    private long insertarProducto(String codigo, String codigoBarras, String estado, String stock,
                                  boolean permiteStockNegativo) {
        return jdbc.queryForObject("""
                        insert into productos (
                            estado_registro, fecha_creacion, fecha_modificacion,
                            codigo, nombre, codigo_barras, precio_compra, precio_venta,
                            stock, stock_minimo, maneja_stock, permite_stock_negativo,
                            unidad_medida, alicuotaiva, categoria_id, marca_id, proveedor_id)
                        values (?, now(), now(), ?, 'Producto', ?, 0, 0,
                                cast(? as numeric), 0, true, ?,
                                'UNIDAD', 'IVA_21', ?, ?, ?)
                        returning id
                        """,
                Long.class, estado, codigo, codigoBarras, stock, permiteStockNegativo,
                categoriaId, marcaId, proveedorId);
    }
}
