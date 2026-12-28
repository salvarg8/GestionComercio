package org.gestionComercio.service.impl;

import jakarta.persistence.EntityManager;
import org.gestionComercio.config.AuditorProvider;
import org.gestionComercio.config.JpaAuditingConfig;
import org.gestionComercio.dto.reporte.ColumnaReporte;
import org.gestionComercio.dto.reporte.Reporte;
import org.gestionComercio.entity.Caja;
import org.gestionComercio.entity.Categoria;
import org.gestionComercio.entity.Cliente;
import org.gestionComercio.entity.Compra;
import org.gestionComercio.entity.ComprobanteArca;
import org.gestionComercio.entity.DetalleDevolucion;
import org.gestionComercio.entity.DetalleVenta;
import org.gestionComercio.entity.Devolucion;
import org.gestionComercio.entity.Empresa;
import org.gestionComercio.entity.IvaComprobanteArca;
import org.gestionComercio.entity.Marca;
import org.gestionComercio.entity.MovimientoCaja;
import org.gestionComercio.entity.MovimientoCuentaCorriente;
import org.gestionComercio.entity.MovimientoProveedor;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.entity.Proveedor;
import org.gestionComercio.entity.ReintegroDevolucion;
import org.gestionComercio.entity.Rol;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.entity.Venta;
import org.gestionComercio.enums.AmbienteArca;
import org.gestionComercio.enums.CondicionIVA;
import org.gestionComercio.enums.EstadoCaja;
import org.gestionComercio.enums.EstadoCompra;
import org.gestionComercio.enums.EstadoComprobanteArca;
import org.gestionComercio.enums.EstadoVenta;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.TipoComprobante;
import org.gestionComercio.enums.TipoDocumento;
import org.gestionComercio.enums.TipoMovimientoCaja;
import org.gestionComercio.enums.TipoReporte;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.exception.AuthorizationException;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.mapper.ClienteMapperImpl;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.ReporteService;
import org.gestionComercio.support.PostgresTestcontainersConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Genera los reportes contra un PostgreSQL real (Testcontainers) y verifica
 * que los totales coincidan con los datos cargados, que las ventas y compras
 * anuladas o canceladas no sumen y que se exijan los permisos.
 *
 * <p>Cada test carga sus datos en días propios del año 2000, así que los
 * reportes por período no ven datos de otros tests. Todo se revierte al
 * terminar cada test.
 */
@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.show-sql=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({
        PostgresTestcontainersConfig.class,
        ReporteServiceImpl.class,
        ClienteMapperImpl.class,
        SesionUsuario.class,
        JpaAuditingConfig.class,
        AuditorProvider.class
})
class ReporteServiceIntegrationTest {

    private static final AtomicLong SECUENCIA = new AtomicLong(System.currentTimeMillis() % 1_000_000);

    /** Cada test usa un bloque de días distinto. */
    private static final AtomicLong BLOQUE = new AtomicLong();

    @Autowired
    private ReporteService reporteService;

    @Autowired
    private SesionUsuario sesionUsuario;

    @Autowired
    private EntityManager entityManager;

    private String sufijo;
    private LocalDate dia1;
    private LocalDate dia2;

    private Usuario ana;
    private Usuario beto;
    private Caja cajaAna;
    private Categoria categoria;
    private Marca marca;
    private Proveedor proveedor;

    @BeforeEach
    void setUp() {
        sesionUsuario.cerrarSesion();

        sufijo = String.valueOf(SECUENCIA.incrementAndGet());
        dia1 = LocalDate.of(2000, 1, 1).plusDays(BLOQUE.getAndIncrement() * 10);
        dia2 = dia1.plusDays(1);

        Empresa empresa = Empresa.builder()
                .razonSocial("Empresa " + sufijo).cuit("30" + sufijo)
                .condicionIva(CondicionIVA.RESPONSABLE_INSCRIPTO)
                .build();
        Rol rol = Rol.builder().nombre("ROL" + sufijo).build();
        entityManager.persist(empresa);
        entityManager.persist(rol);

        ana = usuario(empresa, rol, "Ana", "Pérez", "a");
        beto = usuario(empresa, rol, "Beto", "Gómez", "b");

        categoria = Categoria.builder().nombre("Categoria " + sufijo).build();
        marca = Marca.builder().nombre("Marca " + sufijo).build();
        proveedor = Proveedor.builder().razonSocial("Proveedor " + sufijo).build();
        entityManager.persist(categoria);
        entityManager.persist(marca);
        entityManager.persist(proveedor);

        cajaAna = Caja.builder()
                .fechaApertura(dia1.atTime(8, 0))
                .saldoInicial(new BigDecimal("1000.00"))
                .estadoCaja(EstadoCaja.ABIERTA)
                .usuario(ana)
                .usuarioApertura(ana)
                .build();
        entityManager.persist(cajaAna);

        sesionUsuario.iniciarSesion(ana, EnumSet.allOf(PermisoCodigo.class));
    }

    // ------------------------------------------------------------------
    // Ventas
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Ventas por período: un renglón por día, sin anuladas ni canceladas ni ventas fuera del período")
    void ventasPorPeriodo() {
        cargarVentas();

        Reporte reporte = reporteService.generar(TipoReporte.VENTAS_POR_PERIODO, dia1, dia2);

        assertThat(reporte.filas()).hasSize(2);

        List<Object> primero = reporte.filas().get(0);
        assertThat(primero.get(0)).isEqualTo(dia1);
        assertThat(primero.get(1)).isEqualTo(2L);
        assertImporte(primero.get(2), "1600");
        assertImporte(primero.get(3), "100");
        assertImporte(primero.get(4), "0");
        assertImporte(primero.get(5), "1500");

        List<Object> segundo = reporte.filas().get(1);
        assertThat(segundo.get(0)).isEqualTo(dia2);
        assertThat(segundo.get(1)).isEqualTo(1L);
        assertImporte(segundo.get(5), "300");

        assertThat(reporte.totales().get(1)).isEqualTo(3L);
        assertImporte(reporte.totales().get(2), "1900");
        assertImporte(reporte.totales().get(3), "100");
        assertImporte(reporte.totales().get(4), "0");
        assertImporte(reporte.totales().get(5), "1800");
        assertThat(reporte.filtros()).isEqualTo("Del " + fecha(dia1) + " al " + fecha(dia2));
        assertThat(reporte.empresa()).isNotNull();
    }

    @Test
    @DisplayName("Ventas por forma de pago: totales y porcentajes sobre lo vendido, sin anuladas")
    void ventasPorFormaPago() {
        cargarVentas();

        Reporte reporte = reporteService.generar(TipoReporte.VENTAS_POR_FORMA_PAGO, dia1, dia2);

        assertThat(reporte.filas()).hasSize(2);
        assertThat(reporte.filas().get(0)).element(0).isEqualTo(FormaPago.EFECTIVO.getDescripcion());
        assertThat(reporte.filas().get(0).get(1)).isEqualTo(2L);
        assertImporte(reporte.filas().get(0).get(2), "1500");
        assertImporte(reporte.filas().get(0).get(3), "0.8333");
        assertThat(reporte.filas().get(1)).element(0).isEqualTo(FormaPago.TARJETA_DEBITO.getDescripcion());
        assertImporte(reporte.filas().get(1).get(3), "0.1667");

        assertThat(reporte.totales().get(1)).isEqualTo(3L);
        assertImporte(reporte.totales().get(2), "1800");
        assertImporte(reporte.totales().get(3), "1");
    }

    @Test
    @DisplayName("Ventas por forma de pago: una venta combinada reparte su importe y en el total cuenta una vez")
    void ventasPorFormaPagoCombinada() {
        Producto yerba = producto("Yerba", "100", "150", "0", true);
        venta(ana, dia1.atTime(10, 0), FormaPago.EFECTIVO, "0", EstadoVenta.PAGADA, renglon(yerba, "1", "200"));
        venta(ana, dia1.atTime(11, 0), null, "0", EstadoVenta.PAGADA, renglon(yerba, "3", "200"));
        flush();

        Reporte reporte = reporteService.generar(TipoReporte.VENTAS_POR_FORMA_PAGO, dia1, dia2);

        assertThat(reporte.filas()).hasSize(2);
        assertThat(reporte.filas().get(0).subList(0, 2))
                .containsExactly(FormaPago.TARJETA_DEBITO.getDescripcion(), 1L);
        assertImporte(reporte.filas().get(0).get(2), "500");
        assertThat(reporte.filas().get(1).subList(0, 2)).containsExactly(FormaPago.EFECTIVO.getDescripcion(), 2L);
        assertImporte(reporte.filas().get(1).get(2), "300");
        assertThat(reporte.totales().get(1)).isEqualTo(2L);
        assertImporte(reporte.totales().get(2), "800");
    }

    @Test
    @DisplayName("Ventas por usuario: lo vendido por cada vendedor y su promedio por venta")
    void ventasPorUsuario() {
        cargarVentas();

        Reporte reporte = reporteService.generar(TipoReporte.VENTAS_POR_USUARIO, dia1, dia2);

        assertThat(reporte.filas()).hasSize(2);
        assertThat(reporte.filas().get(0)).element(0).isEqualTo("Ana Pérez");
        assertThat(reporte.filas().get(0).get(1)).isEqualTo(2L);
        assertImporte(reporte.filas().get(0).get(2), "1300");
        assertImporte(reporte.filas().get(0).get(3), "650");
        assertThat(reporte.filas().get(1)).element(0).isEqualTo("Beto Gómez");
        assertImporte(reporte.filas().get(1).get(2), "500");

        assertThat(reporte.totales().get(1)).isEqualTo(3L);
        assertImporte(reporte.totales().get(2), "1800");
        assertImporte(reporte.totales().get(3), "600");
    }

    @Test
    @DisplayName("Productos más vendidos: ordenados por cantidad, sin los renglones de ventas anuladas")
    void productosMasVendidos() {
        cargarVentas();

        Reporte reporte = reporteService.generar(TipoReporte.PRODUCTOS_MAS_VENDIDOS, dia1, dia2);

        assertThat(reporte.filas()).hasSize(2);
        assertThat(reporte.filas().get(0).get(0)).isEqualTo(1L);
        assertThat(reporte.filas().get(0).get(2)).isEqualTo("Yerba " + sufijo);
        assertImporte(reporte.filas().get(0).get(4), "5");
        assertImporte(reporte.filas().get(0).get(5), "1000");
        assertThat(reporte.filas().get(1).get(2)).isEqualTo("Queso " + sufijo);
        assertImporte(reporte.filas().get(1).get(4), "1.5");
        assertImporte(reporte.filas().get(1).get(5), "900");

        assertImporte(reporte.totales().get(5), "1900");
    }

    /**
     * Yerba y queso, de categorías distintas y con un costo distinto del precio
     * de compra actual: 600 + 500 − 100 de descuento general. Aparte, una yerba
     * sin costo registrado y ventas que no cuentan.
     */
    private void cargarVentasConCosto() {
        Producto yerba = producto("Yerba", "100", "999", "0", true);
        Producto queso = producto("Queso", "100", "999", "0", true);
        Categoria fiambres = Categoria.builder().nombre("Fiambres " + sufijo).build();
        entityManager.persist(fiambres);
        queso.setCategoria(fiambres);

        venta(ana, dia1.atTime(10, 0), FormaPago.EFECTIVO, "100", EstadoVenta.PAGADA,
                renglon(yerba, "3", "200", "150"), renglon(queso, "0.5", "1000", "400"));
        venta(beto, dia2.atTime(23, 59, 59), FormaPago.EFECTIVO, "0", EstadoVenta.PAGADA,
                renglon(yerba, "1", "200"));
        venta(ana, dia1.atTime(12, 0), FormaPago.EFECTIVO, "0", EstadoVenta.ANULADA,
                renglon(yerba, "40", "200", "1"));
        venta(beto, dia1.atTime(13, 0), FormaPago.EFECTIVO, "0", EstadoVenta.CANCELADA,
                renglon(queso, "10", "700", "1"));
        venta(ana, dia2.plusDays(1).atStartOfDay(), FormaPago.EFECTIVO, "0", EstadoVenta.PAGADA,
                renglon(yerba, "99", "200", "1"));
        flush();
    }

    @Test
    @DisplayName("Lo devuelto se resta en la fecha de la devolución, y el costo sólo si volvió al stock")
    void devoluciones() {
        Producto yerba = producto("Yerba", "100", "999", "0", true);
        // 4 × 200 − 80 = 720; costo 150.
        Venta venta = venta(ana, dia1.atTime(10, 0), FormaPago.EFECTIVO, "80", EstadoVenta.PAGADA,
                renglon(yerba, "4", "200", "150"));
        devolucion(venta, beto, dia2.atTime(9, 0), "1", "200", "180", true);
        devolucion(venta, beto, dia2.atTime(9, 30), "1", "200", "180", false);
        flush();

        // El día de la venta no cambia; el de las devoluciones aparece aunque no se vendió.
        Reporte periodo = reporteService.generar(TipoReporte.VENTAS_POR_PERIODO, dia1, dia2);
        assertThat(periodo.filas()).hasSize(2);
        assertImporte(periodo.filas().get(0).get(5), "720");
        assertThat(periodo.filas().get(1).get(0)).isEqualTo(dia2);
        assertImporte(periodo.filas().get(1).get(4), "360");
        assertImporte(periodo.filas().get(1).get(5), "-360");
        assertImporte(periodo.totales().get(5), "360");

        Reporte forma = reporteService.generar(TipoReporte.VENTAS_POR_FORMA_PAGO, dia1, dia2);
        assertThat(forma.filas()).hasSize(1);
        assertImporte(forma.filas().get(0).get(2), "360");

        // Se le resta a quien vendió, no a quien registró la devolución.
        Reporte usuarios = reporteService.generar(TipoReporte.VENTAS_POR_USUARIO, dia1, dia2);
        assertThat(usuarios.filas()).hasSize(1);
        assertThat(usuarios.filas().get(0)).contains("Ana Pérez");
        assertImporte(usuarios.filas().get(0).get(2), "360");

        Reporte productos = reporteService.generar(TipoReporte.PRODUCTOS_MAS_VENDIDOS, dia1, dia2);
        List<Object> vendido = filaDe(productos, 1, yerba.getCodigo());
        assertThat(vendido).filteredOn(BigDecimal.class::isInstance)
                .usingElementComparator((a, b) -> ((BigDecimal) a).compareTo((BigDecimal) b))
                .contains(new BigDecimal("2"), new BigDecimal("400"));

        // Vendido 720 − 360; costo 600 − 150 (el que volvió roto se perdió).
        Reporte ganancia = reporteService.generar(TipoReporte.GANANCIA_POR_PRODUCTO, dia1, dia2);
        assertThat(filaDe(ganancia, 0, yerba.getCodigo())).filteredOn(BigDecimal.class::isInstance)
                .usingElementComparator((a, b) -> ((BigDecimal) a).compareTo((BigDecimal) b))
                .contains(new BigDecimal("360"), new BigDecimal("450"), new BigDecimal("-90"));

        Reporte detalle = reporteService.generar(TipoReporte.DEVOLUCIONES, dia1, dia2);
        assertThat(detalle.filas()).hasSize(2);
        assertThat(detalle.filas().get(0)).contains("Motivo", "Beto Gómez", "Efectivo", "1 × " + yerba.getNombre());
        assertThat((String) detalle.filas().get(1).get(3)).contains("no volvió al stock");
        assertImporte(detalle.totales().get(7), "360");
    }

    private void devolucion(Venta venta, Usuario quien, LocalDateTime fecha, String cantidad, String subtotal,
                            String importe, boolean reingresaStock) {
        Devolucion devolucion = Devolucion.builder()
                .venta(venta).fecha(fecha).motivo("Motivo").usuario(quien).caja(cajaAna)
                .subtotal(new BigDecimal(subtotal)).importe(new BigDecimal(importe))
                .build();
        devolucion.getDetalles().add(DetalleDevolucion.builder()
                .devolucion(devolucion).detalleVenta(venta.getDetalles().get(0))
                .cantidad(new BigDecimal(cantidad)).subtotal(new BigDecimal(subtotal))
                .importe(new BigDecimal(importe)).reingresaStock(reingresaStock)
                .build());
        devolucion.getReintegros().add(ReintegroDevolucion.builder()
                .devolucion(devolucion).formaPago(FormaPago.EFECTIVO).importe(new BigDecimal(importe))
                .build());
        entityManager.persist(devolucion);
    }

    private static void assertGanancia(List<Object> celdas, String... esperados) {
        assertThat(celdas).hasSize(esperados.length);
        for (int i = 0; i < esperados.length; i++) {
            assertImporte(celdas.get(i), esperados[i]);
        }
    }

    @Test
    @DisplayName("Ganancia por producto: con el costo de cada venta, el descuento repartido y lo vendido sin costo aparte")
    void gananciaPorProducto() {
        cargarVentasConCosto();

        Reporte reporte = reporteService.generar(TipoReporte.GANANCIA_POR_PRODUCTO, dia1, dia2);

        assertThat(reporte.filas()).hasSize(2);
        assertThat(reporte.filas().get(0).subList(0, 2)).containsExactly("Queso" + sufijo, "Queso " + sufijo);
        assertGanancia(reporte.filas().get(0).subList(2, 7), "454.55", "200", "254.55", "0.56", "0");
        assertThat(reporte.filas().get(1).subList(0, 2)).containsExactly("Yerba" + sufijo, "Yerba " + sufijo);
        assertGanancia(reporte.filas().get(1).subList(2, 7), "545.45", "450", "95.45", "0.175", "200");
        assertGanancia(reporte.totales().subList(2, 7), "1000", "650", "350", "0.35", "200");
    }

    @Test
    @DisplayName("Ganancia por categoría: los mismos totales que por producto")
    void gananciaPorCategoria() {
        cargarVentasConCosto();

        Reporte reporte = reporteService.generar(TipoReporte.GANANCIA_POR_CATEGORIA, dia1, dia2);

        assertThat(reporte.filas()).hasSize(2);
        assertThat(reporte.filas().get(0).get(0)).isEqualTo("Fiambres " + sufijo);
        assertGanancia(reporte.filas().get(0).subList(1, 6), "454.55", "200", "254.55", "0.56", "0");
        assertThat(reporte.filas().get(1).get(0)).isEqualTo("Categoria " + sufijo);
        assertGanancia(reporte.totales().subList(1, 6), "1000", "650", "350", "0.35", "200");
    }

    @Test
    @DisplayName("Los reportes de ganancia exigen su permiso: el de ventas no alcanza")
    void gananciaRequierePermiso() {
        sesionUsuario.iniciarSesion(ana, EnumSet.of(PermisoCodigo.REPORTE_VENTAS));

        assertThat(reporteService.disponibles())
                .doesNotContain(TipoReporte.GANANCIA_POR_PRODUCTO, TipoReporte.GANANCIA_POR_CATEGORIA);
        assertThatThrownBy(() -> reporteService.generar(TipoReporte.GANANCIA_POR_PRODUCTO, dia1, dia2))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("Un período sin ventas devuelve el reporte vacío con totales en cero")
    void periodoSinVentas() {
        Reporte reporte = reporteService.generar(TipoReporte.VENTAS_POR_PERIODO, dia1, dia2);

        assertThat(reporte.filas()).isEmpty();
        assertThat(reporte.totales().get(1)).isEqualTo(0L);
        assertImporte(reporte.totales().get(4), "0");
    }

    // ------------------------------------------------------------------
    // Libro IVA
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Libro IVA: sólo autorizados en producción, por fecha del comprobante; las notas de crédito restan")
    void libroIvaVentas() {
        ComprobanteArca facturaA = comprobante(TipoComprobante.FACTURA_A, EstadoComprobanteArca.AUTORIZADO,
                AmbienteArca.PRODUCCION, dia1,
                "1331.00", "1100.00", "231.00", "0", new IvaComprobanteArca(5, bd("1100.00"), bd("231.00")));
        comprobante(TipoComprobante.FACTURA_B, EstadoComprobanteArca.AUTORIZADO, AmbienteArca.PRODUCCION, dia2,
                "281.50", "200.00", "31.50", "50.00", new IvaComprobanteArca(4, bd("100.00"), bd("10.50")),
                new IvaComprobanteArca(5, bd("100.00"), bd("21.00")));
        asociada = facturaA;
        comprobante(TipoComprobante.NOTA_CREDITO_A, EstadoComprobanteArca.AUTORIZADO, AmbienteArca.PRODUCCION, dia2,
                "121.00", "100.00", "21.00", "0", new IvaComprobanteArca(5, bd("100.00"), bd("21.00")));
        asociada = null;
        // Afuera: de prueba, de otro período, sin CAE y cancelado.
        comprobante(TipoComprobante.FACTURA_B, EstadoComprobanteArca.AUTORIZADO, AmbienteArca.HOMOLOGACION, dia1,
                "9000", "9000", "0", "0");
        comprobante(TipoComprobante.FACTURA_B, EstadoComprobanteArca.AUTORIZADO, AmbienteArca.PRODUCCION,
                dia2.plusDays(1), "9000", "9000", "0", "0");
        comprobante(TipoComprobante.FACTURA_B, EstadoComprobanteArca.RECHAZADO, AmbienteArca.PRODUCCION, dia1,
                "9000", "9000", "0", "0");
        comprobante(TipoComprobante.FACTURA_B, EstadoComprobanteArca.ENVIADO, AmbienteArca.PRODUCCION, dia2,
                "9000", "9000", "0", "0");
        comprobante(TipoComprobante.FACTURA_B, EstadoComprobanteArca.CANCELADO, AmbienteArca.PRODUCCION, dia2,
                "9000", "9000", "0", "0");
        comprobante(TipoComprobante.FACTURA_B, EstadoComprobanteArca.PENDIENTE, AmbienteArca.HOMOLOGACION, dia2,
                "9000", "9000", "0", "0");
        flush();

        Reporte reporte = reporteService.generar(TipoReporte.LIBRO_IVA_VENTAS, dia1, dia2);

        assertThat(reporte.columnas()).extracting(ColumnaReporte::titulo).endsWith(
                "Condición IVA", "Neto 10.5%", "IVA 10.5%", "Neto 21%", "IVA 21%", "Exento", "Total");
        assertThat(reporte.filas()).extracting(f -> f.get(1))
                .containsExactlyInAnyOrder("Factura A", "Factura B", "Nota de crédito A");
        assertImportes(reporte.totales(), "100.00", "10.50", "1100.00", "231.00", "50.00", "1491.50");
        assertThat(reporte.aviso()).contains("Hay 2 comprobantes del período sin CAE");
        assertThat(reporte.empresa()).contains("CUIT");
        assertThat(reporteService.generar(TipoReporte.LIBRO_IVA_VENTAS, dia1.minusDays(1), dia1.minusDays(1)).aviso())
                .isNull();
    }

    @Test
    @DisplayName("Libro IVA: una factura que nunca se envió cuenta como pendiente el día en que se creó")
    void libroIvaPendienteSinFecha() {
        comprobante(TipoComprobante.FACTURA_B, EstadoComprobanteArca.PENDIENTE, AmbienteArca.PRODUCCION, null,
                null, null, null, null);
        flush();

        LocalDate hoy = LocalDate.now();
        assertThat(reporteService.generar(TipoReporte.LIBRO_IVA_VENTAS, hoy, hoy).aviso())
                .contains("Hay 1 comprobante del período sin CAE");
    }

    /** La factura de la próxima nota de crédito. */
    private ComprobanteArca asociada;

    private ComprobanteArca comprobante(TipoComprobante tipo, EstadoComprobanteArca estado, AmbienteArca ambiente,
                             LocalDate fecha, String total, String neto, String iva, String exento,
                             IvaComprobanteArca... alicuotas) {
        Venta venta = asociada != null ? asociada.getVenta()
                : venta(ana, dia1.atTime(10, 0), FormaPago.EFECTIVO, "0", EstadoVenta.PAGADA);
        ComprobanteArca comprobante = ComprobanteArca.builder()
                .venta(venta).comprobanteAsociado(asociada).tipoComprobante(tipo).estado(estado).ambiente(ambiente)
                .cuitEmisor("30712345671").puntoVenta(3)
                .numero(estado == EstadoComprobanteArca.AUTORIZADO || estado == EstadoComprobanteArca.ENVIADO
                        ? SECUENCIA.incrementAndGet() : null)
                .cae(estado == EstadoComprobanteArca.AUTORIZADO ? "71234567890123" : null)
                .vencimientoCae(estado == EstadoComprobanteArca.AUTORIZADO ? fecha.plusDays(10) : null)
                .fecha(fecha).docTipo(99).docNro(0L).condicionIvaReceptor(5)
                .importeTotal(bd(total)).importeNeto(bd(neto)).importeIva(bd(iva)).importeExento(bd(exento))
                .alicuotas(new ArrayList<>(List.of(alicuotas)))
                .build();
        entityManager.persist(comprobante);
        return comprobante;
    }

    private static BigDecimal bd(String valor) {
        return valor == null ? null : new BigDecimal(valor);
    }

    private static void assertImportes(List<Object> fila, String... importes) {
        for (int i = 0; i < importes.length; i++) {
            assertImporte(fila.get(LibroIvaVentas.PRIMER_IMPORTE + i), importes[i]);
        }
    }

    // ------------------------------------------------------------------
    // Inventario
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Valorización: stock × precio de compra de los productos con stock; el total es la suma de las filas")
    void valorizacionInventario() {
        producto("Arroz", "10", "250.50", "2", true);
        producto("Harina", "2.5", "100", "1", true);
        producto("SinStock", "0", "999", "1", true);
        producto("Servicio", "5", "999", "0", false);
        flush();

        Reporte reporte = reporteService.generar(TipoReporte.VALORIZACION_INVENTARIO, null, null);

        assertThat(filaDe(reporte, 1, "Arroz " + sufijo).get(5)).satisfies(v -> assertImporte(v, "2505"));
        assertThat(filaDe(reporte, 1, "Harina " + sufijo).get(5)).satisfies(v -> assertImporte(v, "250"));
        assertThat(reporte.filas()).noneMatch(f -> f.get(1).equals("SinStock " + sufijo)
                || f.get(1).equals("Servicio " + sufijo));

        BigDecimal suma = reporte.filas().stream()
                .map(f -> (BigDecimal) f.get(5))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertImporte(reporte.totales().get(5), suma.toPlainString());
        assertThat(reporte.filtros()).startsWith("Situación al ");
    }

    @Test
    @DisplayName("Stock bajo: incluye los productos en el mínimo o debajo y los sin stock")
    void stockBajo() {
        producto("Normal", "10", "1", "2", true);
        producto("Bajo", "2", "1", "2", true);
        producto("Agotado", "0", "1", "2", true);
        flush();

        Reporte reporte = reporteService.generar(TipoReporte.STOCK_BAJO, null, null);

        assertThat(filaDe(reporte, 1, "Bajo " + sufijo).get(5)).isEqualTo("Stock bajo");
        assertThat(filaDe(reporte, 1, "Agotado " + sufijo).get(5)).isEqualTo("Sin stock");
        assertThat(reporte.filas()).noneMatch(f -> f.get(1).equals("Normal " + sufijo));
    }

    // ------------------------------------------------------------------
    // Compras y caja
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Compras por proveedor: sin compras anuladas ni canceladas")
    void comprasPorProveedor() {
        Proveedor otro = Proveedor.builder().razonSocial("Otro " + sufijo).build();
        entityManager.persist(otro);

        compra(proveedor, dia1.atTime(9, 0), "1000", EstadoCompra.RECIBIDA);
        compra(proveedor, dia2.atTime(9, 0), "500", EstadoCompra.RECIBIDA);
        compra(proveedor, dia2.atTime(10, 0), "7000", EstadoCompra.ANULADA);
        compra(otro, dia2.atTime(11, 0), "200", EstadoCompra.RECIBIDA);
        compra(otro, dia2.atTime(12, 0), "300", EstadoCompra.CANCELADA);
        compra(otro, dia2.plusDays(1).atTime(9, 0), "9000", EstadoCompra.RECIBIDA);
        flush();

        Reporte reporte = reporteService.generar(TipoReporte.COMPRAS_POR_PROVEEDOR, dia1, dia2);

        assertThat(reporte.filas()).hasSize(2);
        assertThat(reporte.filas().get(0).get(0)).isEqualTo("Proveedor " + sufijo);
        assertThat(reporte.filas().get(0).get(2)).isEqualTo(2L);
        assertImporte(reporte.filas().get(0).get(3), "1500");
        assertThat(reporte.filas().get(1).get(0)).isEqualTo("Otro " + sufijo);
        assertImporte(reporte.filas().get(1).get(3), "200");

        assertThat(reporte.totales().get(2)).isEqualTo(3L);
        assertImporte(reporte.totales().get(3), "1700");
    }

    @Test
    @DisplayName("Movimientos de caja: ingresos y egresos del período, sin la apertura, con su neto")
    void movimientosCaja() {
        movimiento(dia1.atTime(8, 0), TipoMovimientoCaja.APERTURA, "1000");
        movimiento(dia1.atTime(9, 0), TipoMovimientoCaja.VENTA, "1500");
        movimiento(dia1.atTime(10, 0), TipoMovimientoCaja.GASTO, "200");
        movimiento(dia2.atTime(9, 0), TipoMovimientoCaja.ANULACION_VENTA, "300");
        movimiento(dia2.atTime(10, 0), TipoMovimientoCaja.INGRESO_MANUAL, "50");
        movimiento(dia2.plusDays(1).atTime(9, 0), TipoMovimientoCaja.VENTA, "9999");
        flush();

        Reporte reporte = reporteService.generar(TipoReporte.MOVIMIENTOS_CAJA, dia1, dia2);

        assertThat(reporte.filas()).hasSize(4);
        assertThat(reporte.filas()).extracting(f -> f.get(2)).containsExactly(
                "Venta", "Gasto", "Anulación de venta", "Ingreso manual");
        assertThat(reporte.filas().get(0).get(1)).isEqualTo("Ana Pérez");
        assertImporte(reporte.filas().get(0).get(5), "1500");
        assertThat(reporte.filas().get(0).get(6)).isNull();
        assertImporte(reporte.filas().get(1).get(6), "200");

        assertImporte(reporte.totales().get(5), "1550");
        assertImporte(reporte.totales().get(6), "500");
        assertThat((String) reporte.totales().get(3)).startsWith("Neto: ").contains("1.050,00");
    }

    // ------------------------------------------------------------------
    // Permisos y validaciones
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Sólo se ofrecen y se generan los reportes cuyo permiso tiene el usuario")
    void permisos() {
        sesionUsuario.iniciarSesion(ana, EnumSet.of(PermisoCodigo.REPORTE_INVENTARIO));

        assertThat(reporteService.disponibles())
                .containsExactly(TipoReporte.VALORIZACION_INVENTARIO, TipoReporte.STOCK_BAJO);

        assertThatThrownBy(() -> reporteService.generar(TipoReporte.VENTAS_POR_PERIODO, dia1, dia2))
                .isInstanceOf(AuthorizationException.class);

        sesionUsuario.cerrarSesion();

        assertThat(reporteService.disponibles()).isEmpty();
        assertThatThrownBy(() -> reporteService.generar(TipoReporte.STOCK_BAJO, null, null))
                .isInstanceOf(AuthorizationException.class);
    }

    @Test
    @DisplayName("Rechaza un período con la fecha desde posterior a la fecha hasta")
    void periodoInvalido() {
        assertThatThrownBy(() -> reporteService.generar(TipoReporte.VENTAS_POR_PERIODO, dia2, dia1))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("posterior");

        assertThatThrownBy(() -> reporteService.generar(null, dia1, dia2))
                .isInstanceOf(BusinessException.class);
    }

    // ------------------------------------------------------------------
    // Datos
    // ------------------------------------------------------------------

    /**
     * Día 1, en efectivo: Ana vende 600 + 500 − 100 de descuento = 1000 y
     * Beto 200 + 300 = 500; además, una venta anulada y una cancelada.
     * Día 2 (a las 23:59:59): Ana vende 200 + 100 = 300 con débito. Día 3,
     * fuera del período: una venta grande.
     *
     * <p>Yerba vendida: 3 + 1 + 1 = 5 por 1000; queso: 0,5 × 3 = 1,5 por 900.
     */
    private void cargarVentas() {
        Producto yerba = producto("Yerba", "100", "150", "0", true);
        Producto queso = producto("Queso", "100", "400", "0", true);

        venta(ana, dia1.atTime(10, 0), FormaPago.EFECTIVO, "100", EstadoVenta.PAGADA,
                renglon(yerba, "3", "200"), renglon(queso, "0.5", "1000"));
        venta(beto, dia1.atTime(11, 0), FormaPago.EFECTIVO, "0", EstadoVenta.PAGADA,
                renglon(yerba, "1", "200"), renglon(queso, "0.5", "600"));
        venta(ana, dia1.atTime(12, 0), FormaPago.EFECTIVO, "0", EstadoVenta.ANULADA,
                renglon(yerba, "40", "200"));
        venta(beto, dia1.atTime(13, 0), FormaPago.TARJETA_CREDITO, "0", EstadoVenta.CANCELADA,
                renglon(queso, "10", "700"));
        venta(ana, dia2.atTime(23, 59, 59), FormaPago.TARJETA_DEBITO, "0", EstadoVenta.PAGADA,
                renglon(yerba, "1", "200"), renglon(queso, "0.5", "200"));
        venta(ana, dia2.plusDays(1).atStartOfDay(), FormaPago.EFECTIVO, "0", EstadoVenta.PAGADA,
                renglon(yerba, "99", "200"));
        flush();
    }

    private Usuario usuario(Empresa empresa, Rol rol, String nombre, String apellido, String letra) {
        Usuario usuario = Usuario.builder()
                .usuario("user" + letra + sufijo).password("x").nombre(nombre).apellido(apellido)
                .empresa(empresa).rol(rol).tipoDocumento(TipoDocumento.DNI).documento(letra + sufijo)
                .build();
        entityManager.persist(usuario);
        return usuario;
    }

    private Producto producto(String nombre, String stock, String precioCompra, String minimo, boolean manejaStock) {
        Producto producto = Producto.builder()
                .codigo(nombre + sufijo).nombre(nombre + " " + sufijo)
                .unidadMedida(UnidadMedida.UNIDAD)
                .precioCompra(new BigDecimal(precioCompra))
                .precioVenta(new BigDecimal("1"))
                .stock(new BigDecimal(stock))
                .stockMinimo(new BigDecimal(minimo))
                .manejaStock(manejaStock)
                .categoria(categoria).marca(marca).proveedor(proveedor)
                .build();
        entityManager.persist(producto);
        return producto;
    }

    private record Renglon(Producto producto, BigDecimal cantidad, BigDecimal precio, BigDecimal costo) {
    }

    private static Renglon renglon(Producto producto, String cantidad, String precio, String costo) {
        return new Renglon(producto, new BigDecimal(cantidad), new BigDecimal(precio), new BigDecimal(costo));
    }

    private static Renglon renglon(Producto producto, String cantidad, String precio) {
        return new Renglon(producto, new BigDecimal(cantidad), new BigDecimal(precio), null);
    }

    private Venta venta(Usuario vendedor, LocalDateTime fecha, FormaPago formaPago, String descuento,
                       EstadoVenta estado, Renglon... renglones) {

        Venta venta = Venta.builder()
                .fecha(fecha)
                .tipoComprobante(TipoComprobante.TICKET)
                .numeroComprobante(SECUENCIA.incrementAndGet() * 100)
                .formaPago(formaPago)
                .usuario(vendedor)
                .caja(cajaAna)
                .estadoVenta(estado)
                .descuento(new BigDecimal(descuento))
                .build();

        BigDecimal subtotal = BigDecimal.ZERO;

        for (Renglon renglon : renglones) {
            BigDecimal importe = DetalleVenta.calcularSubtotal(renglon.cantidad(), renglon.precio());
            venta.getDetalles().add(DetalleVenta.builder()
                    .venta(venta).producto(renglon.producto())
                    .cantidad(renglon.cantidad()).precioUnitario(renglon.precio()).subtotal(importe)
                    .costoUnitario(renglon.costo())
                    .build());
            subtotal = subtotal.add(importe);
        }

        venta.setSubtotal(subtotal);
        venta.setTotal(subtotal.subtract(venta.getDescuento()));

        if (formaPago == null) {
            // Combinada: 100 en efectivo y el resto con tarjeta.
            venta.agregarPago(FormaPago.EFECTIVO, new BigDecimal("100"));
            venta.agregarPago(FormaPago.TARJETA_DEBITO, venta.getTotal().subtract(new BigDecimal("100")));
        } else {
            venta.agregarPago(formaPago, venta.getTotal());
        }

        if (estado == EstadoVenta.ANULADA) {
            venta.setFechaAnulacion(fecha.plusMinutes(5));
            venta.setMotivoAnulacion("Prueba");
            venta.setUsuarioAnulacion(vendedor);
        }

        entityManager.persist(venta);
        return venta;
    }

    private void compra(Proveedor deQuien, LocalDateTime fecha, String total, EstadoCompra estado) {

        Compra compra = Compra.builder()
                .fecha(fecha)
                .subtotal(new BigDecimal(total))
                .total(new BigDecimal(total))
                .formaPago(FormaPago.TRANSFERENCIA)
                .proveedor(deQuien)
                .usuario(ana)
                .estadoCompra(estado)
                .build();

        if (estado == EstadoCompra.ANULADA) {
            compra.setFechaAnulacion(fecha.plusMinutes(5));
            compra.setMotivoAnulacion("Prueba");
            compra.setUsuarioAnulacion(ana);
        }

        entityManager.persist(compra);
    }

    private void movimiento(LocalDateTime fecha, TipoMovimientoCaja tipo, String importe) {
        entityManager.persist(MovimientoCaja.builder()
                .fecha(fecha).tipo(tipo).descripcion(tipo.getDescripcion())
                .importe(new BigDecimal(importe))
                .caja(cajaAna).usuario(ana)
                .build());
    }

    private void flush() {
        entityManager.flush();
        entityManager.clear();
    }

    // ------------------------------------------------------------------
    // Cuenta corriente
    // ------------------------------------------------------------------

    private Cliente cliente(String apellido) {
        Cliente cliente = Cliente.builder()
                .nombre("Juan").apellido(apellido + sufijo).telefono("351 555-" + apellido.length())
                .tipoDocumento(TipoDocumento.DNI).numeroDocumento(SECUENCIA.incrementAndGet() + "9")
                .build();
        entityManager.persist(cliente);
        return cliente;
    }

    /** Una venta en cuenta corriente de hace unos días, con su movimiento de deuda. */
    private void ventaFiada(Cliente cliente, int haceDias, String total, EstadoVenta estado) {
        Venta venta = Venta.builder()
                .fecha(LocalDate.now().minusDays(haceDias).atTime(10, 0))
                .tipoComprobante(TipoComprobante.TICKET)
                .numeroComprobante(SECUENCIA.incrementAndGet() * 100)
                .formaPago(FormaPago.CUENTA_CORRIENTE)
                .usuario(ana)
                .cliente(cliente)
                .estadoVenta(estado)
                .subtotal(new BigDecimal(total))
                .descuento(BigDecimal.ZERO)
                .total(new BigDecimal(total))
                .build();
        entityManager.persist(venta);
        entityManager.persist(MovimientoCuentaCorriente.venta(venta, "Venta " + venta.getId(), ana));
    }

    private void pagoFiado(Cliente cliente, String importe) {
        entityManager.persist(MovimientoCuentaCorriente.pago(
                cliente, new BigDecimal(importe), FormaPago.EFECTIVO, "Pago", ana));
    }

    @Test
    @DisplayName("Deudores: sólo los que deben, de la deuda más vieja a la más nueva, con antigüedad desde la venta "
            + "más vieja sin pagar")
    void deudoresCuentaCorriente() {
        Cliente viejo = cliente("Viejo");
        ventaFiada(viejo, 100, "1000", EstadoVenta.PENDIENTE);
        ventaFiada(viejo, 10, "500", EstadoVenta.PENDIENTE);

        Cliente alDia = cliente("AlDia");
        ventaFiada(alDia, 45, "800", EstadoVenta.PAGADA);
        pagoFiado(alDia, "800");

        Cliente parcial = cliente("Parcial");
        ventaFiada(parcial, 90, "300", EstadoVenta.PAGADA);
        ventaFiada(parcial, 40, "1000", EstadoVenta.PENDIENTE);
        pagoFiado(parcial, "600");

        Cliente aFavor = cliente("AFavor");
        pagoFiado(aFavor, "200");

        Cliente nuevo = cliente("Nuevo");
        ventaFiada(nuevo, 5, "300", EstadoVenta.PENDIENTE);
        flush();

        Reporte reporte = reporteService.generar(TipoReporte.DEUDORES_CUENTA_CORRIENTE, null, null);

        // La base la comparten otros tests: se miran sólo los clientes de éste.
        List<List<Object>> propias = reporte.filas().stream()
                .filter(f -> f.get(0).toString().contains(sufijo))
                .toList();

        assertThat(propias).extracting(f -> f.get(0)).containsExactly(
                "Viejo" + sufijo + ", Juan", "Parcial" + sufijo + ", Juan", "Nuevo" + sufijo + ", Juan");

        assertThat(propias.get(0).get(3)).isEqualTo(LocalDate.now().minusDays(100));
        assertThat(propias.get(0).get(4)).isEqualTo(100L);
        assertThat(propias.get(0).get(5)).isEqualTo("Más de 90 días");
        assertImporte(propias.get(0).get(6), "1500");
        assertThat(propias.get(0).get(2)).isEqualTo("351 555-5");

        // La venta de hace 90 días ya está pagada: la antigüedad cuenta desde la pendiente.
        assertThat(propias.get(1).get(4)).isEqualTo(40L);
        assertThat(propias.get(1).get(5)).isEqualTo("31 a 60 días");
        assertImporte(propias.get(1).get(6), "700");

        assertThat(propias.get(2).get(5)).isEqualTo("Hasta 30 días");
        assertImporte(propias.get(2).get(6), "300");

        BigDecimal suma = reporte.filas().stream()
                .map(f -> (BigDecimal) f.get(6)).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertImporte(reporte.totales().get(6), suma.toPlainString());
        assertThat(reporte.totales().get(1)).isEqualTo(reporte.filas().size()
                + (reporte.filas().size() == 1 ? " cliente" : " clientes"));
        assertThat(reporte.filtros()).startsWith("Situación al ");
    }

    @Test
    @DisplayName("El reporte de deudores exige su permiso")
    void deudoresRequierePermiso() {
        sesionUsuario.iniciarSesion(ana, EnumSet.of(PermisoCodigo.REPORTE_VENTAS, PermisoCodigo.CUENTA_CORRIENTE_VER));

        assertThat(reporteService.disponibles()).doesNotContain(TipoReporte.DEUDORES_CUENTA_CORRIENTE);
        assertThatThrownBy(() -> reporteService.generar(TipoReporte.DEUDORES_CUENTA_CORRIENTE, null, null))
                .isInstanceOf(AuthorizationException.class);
    }

    @Test
    @DisplayName("Deuda con proveedores: lo que falta pagar, primero lo vencido, con su situación y el total")
    void deudaProveedores() {
        LocalDate hoy = LocalDate.now();
        deudaProveedor("Sin fecha", "50", null);
        deudaProveedor("Lejana", "400", hoy.plusDays(30));
        deudaProveedor("Próxima", "300", hoy.plusDays(7));
        deudaProveedor("Vencida", "200", hoy.minusDays(2));
        deudaProveedor("Pagada", "100", hoy.minusDays(9));
        entityManager.persist(MovimientoProveedor.pago(
                proveedor, new BigDecimal("150"), FormaPago.TRANSFERENCIA, null, "Pago", ana));
        flush();

        Reporte reporte = reporteService.generar(TipoReporte.DEUDA_PROVEEDORES, null, null);

        List<List<Object>> propias = reporte.filas().stream()
                .filter(f -> f.get(0).equals("Proveedor " + sufijo)).toList();

        assertThat(propias).extracting(f -> f.get(2)).containsExactly("Vencida", "Próxima", "Lejana", "Sin fecha");
        assertThat(propias).extracting(f -> f.get(5)).containsExactly("Vencida hace 2 días",
                "Próxima a vencer: en 7 días", "Vence en 30 días", "Sin vencimiento");
        assertImporte(propias.get(0).get(6), "200");
        assertImporte(propias.get(0).get(7), "150");

        BigDecimal suma = reporte.filas().stream()
                .map(f -> (BigDecimal) f.get(7)).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertImporte(reporte.totales().get(7), suma.toPlainString());
    }

    private void deudaProveedor(String detalle, String importe, LocalDate vencimiento) {
        entityManager.persist(MovimientoProveedor.deudaAnterior(
                proveedor, new BigDecimal(importe), vencimiento, detalle, ana));
    }

    @Test
    @DisplayName("El reporte de deuda con proveedores exige su permiso")
    void deudaProveedoresRequierePermiso() {
        sesionUsuario.iniciarSesion(ana, EnumSet.of(PermisoCodigo.CUENTA_PROVEEDOR_VER));

        assertThatThrownBy(() -> reporteService.generar(TipoReporte.DEUDA_PROVEEDORES, null, null))
                .isInstanceOf(AuthorizationException.class);
    }

    private static List<Object> filaDe(Reporte reporte, int columna, String valor) {
        return reporte.filas().stream()
                .filter(f -> Objects.equals(f.get(columna), valor))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No está la fila de " + valor));
    }

    private static void assertImporte(Object valor, String esperado) {
        assertThat((BigDecimal) valor).isEqualByComparingTo(esperado);
    }

    private static String fecha(LocalDate dia) {
        return String.format("%02d/%02d/%d", dia.getDayOfMonth(), dia.getMonthValue(), dia.getYear());
    }
}
