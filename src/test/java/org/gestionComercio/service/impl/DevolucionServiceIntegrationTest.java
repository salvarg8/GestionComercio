package org.gestionComercio.service.impl;

import jakarta.persistence.EntityManager;
import org.gestionComercio.arca.AlmacenClaveEnMemoria;
import org.gestionComercio.arca.ArcaConfig;
import org.gestionComercio.arca.ClaveCertificadoArca;
import org.gestionComercio.config.AuditorProvider;
import org.gestionComercio.config.JpaAuditingConfig;
import org.gestionComercio.dto.cuentacorriente.MovimientoCuentaCorrienteDto;
import org.gestionComercio.dto.cuentacorriente.PagoCuentaCorrienteDto;
import org.gestionComercio.dto.venta.CreditoDevolucion;
import org.gestionComercio.dto.venta.DetalleVentaDto;
import org.gestionComercio.dto.venta.DevolucionDto;
import org.gestionComercio.dto.venta.NuevaDevolucion;
import org.gestionComercio.dto.venta.PagoVentaDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.entity.Caja;
import org.gestionComercio.entity.Categoria;
import org.gestionComercio.entity.Cliente;
import org.gestionComercio.entity.CobroQr;
import org.gestionComercio.entity.DetalleCobroQr;
import org.gestionComercio.entity.Empresa;
import org.gestionComercio.entity.Marca;
import org.gestionComercio.entity.MovimientoCaja;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.entity.Proveedor;
import org.gestionComercio.entity.Rol;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.CondicionIVA;
import org.gestionComercio.enums.EstadoCaja;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.enums.EstadoReembolso;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.EstadoVenta;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.TipoComprobante;
import org.gestionComercio.enums.TipoDocumento;
import org.gestionComercio.enums.TipoMovimientoCaja;
import org.gestionComercio.enums.TipoMovimientoCuentaCorriente;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.exception.AuthorizationException;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.licencia.ModulosTodosHabilitados;
import org.gestionComercio.mapper.ClienteMapperImpl;
import org.gestionComercio.mapper.ComprobanteArcaMapperImpl;
import org.gestionComercio.mapper.ConfiguracionMapperImpl;
import org.gestionComercio.mapper.DetalleVentaMapperImpl;
import org.gestionComercio.mapper.EmpresaMapperImpl;
import org.gestionComercio.mapper.MovimientoInventarioMapperImpl;
import org.gestionComercio.mapper.ProductoMapperImpl;
import org.gestionComercio.mapper.VentaMapperImpl;
import org.gestionComercio.mercadopago.ClienteMercadoPagoSimulado;
import org.gestionComercio.mercadopago.CredencialMercadoPago;
import org.gestionComercio.mercadopago.PedidoOrder;
import org.gestionComercio.precio.PreciosVigentes;
import org.gestionComercio.repository.MovimientoCajaRepository;
import org.gestionComercio.repository.NumeradorComprobanteRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.CuentaCorrienteService;
import org.gestionComercio.service.DevolucionService;
import org.gestionComercio.service.InventarioService;
import org.gestionComercio.service.VentaService;
import org.gestionComercio.service.impl.arca.ConfiguracionArcaVigente;
import org.gestionComercio.service.impl.arca.EmisionComprobantesArca;
import org.gestionComercio.service.impl.mercadopago.ConfiguracionMercadoPagoVigente;
import org.gestionComercio.support.PostgresTestcontainersConfig;
import org.gestionComercio.validation.VentaValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * Prueba las devoluciones contra un PostgreSQL real: importes, dinero, stock,
 * cuenta corriente y el crédito para cambios. La nota de crédito se prueba en
 * {@link FacturacionElectronicaIntegrationTest}.
 */
@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.show-sql=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({
        PostgresTestcontainersConfig.class,
        VentaServiceImpl.class,
        DevolucionServiceImpl.class,
        ClienteMercadoPagoSimulado.class,
        AutorizadorEncargado.class,
        AuthenticationServiceImpl.class,
        IntentosIngreso.class,
        BCryptPasswordService.class,
        ControlEfectivoCaja.class,
        ConfiguracionServiceImpl.class,
        ConfiguracionMapperImpl.class,
        NumeradorComprobanteRepository.class,
        ComprobanteVentaServiceImpl.class,
        EmpresaMapperImpl.class,
        VentaValidator.class,
        PreciosVigentes.class,
        EmisionComprobantesArca.class,
        ConfiguracionArcaVigente.class,
        ModulosTodosHabilitados.class,
        ClaveCertificadoArca.class,
        AlmacenClaveEnMemoria.class,
        ArcaConfig.class,
        ComprobanteArcaMapperImpl.class,
        VentaMapperImpl.class,
        DetalleVentaMapperImpl.class,
        ProductoMapperImpl.class,
        ClienteMapperImpl.class,
        LibroCuentaCorriente.class,
        CuentaCorrienteServiceImpl.class,
        InventarioServiceImpl.class,
        InventarioComprobanteServiceImpl.class,
        RegistradorMovimientosInventario.class,
        MovimientoInventarioMapperImpl.class,
        SesionUsuario.class,
        JpaAuditingConfig.class,
        AuditorProvider.class
})
class DevolucionServiceIntegrationTest {

    private static final AtomicLong SECUENCIA = new AtomicLong(System.currentTimeMillis() % 1_000_000);

    private static final CredencialMercadoPago CREDENCIAL =
            new CredencialMercadoPago("TEST-token", "CAJA001");

    @Autowired private DevolucionService devolucionService;
    @Autowired private VentaService ventaService;
    @Autowired private CuentaCorrienteService cuentaCorrienteService;
    @Autowired private InventarioService inventarioService;
    @Autowired private MovimientoCajaRepository movimientoCajaRepository;
    @Autowired private ClienteMercadoPagoSimulado mercadoPago;
    @Autowired private SesionUsuario sesionUsuario;
    @Autowired private EntityManager entityManager;
    @Autowired private PlatformTransactionManager transactionManager;
    @MockitoBean private ConfiguracionMercadoPagoVigente configuracionMercadoPago;

    private TransactionTemplate transaccion;
    private String sufijo;
    private Usuario usuario;
    private Categoria categoria;
    private Marca marca;
    private Proveedor proveedor;

    @BeforeEach
    void setUp() {
        transaccion = new TransactionTemplate(transactionManager);
        mercadoPago.reiniciar();
        when(configuracionMercadoPago.credencialParaResolver()).thenReturn(CREDENCIAL);
        sesionUsuario.cerrarSesion();

        sufijo = String.valueOf(SECUENCIA.incrementAndGet());

        usuario = transaccion.execute(status -> {
            Empresa empresa = Empresa.builder()
                    .razonSocial("Empresa " + sufijo).cuit("30" + sufijo)
                    .condicionIva(CondicionIVA.RESPONSABLE_INSCRIPTO)
                    .build();
            Rol rol = Rol.builder().nombre("ROL" + sufijo).build();
            Usuario u = Usuario.builder()
                    .usuario("user" + sufijo).password("x").nombre("Ana").apellido("Pérez")
                    .empresa(empresa).rol(rol).tipoDocumento(TipoDocumento.DNI).documento(sufijo)
                    .build();
            categoria = Categoria.builder().nombre("Categoria " + sufijo).build();
            marca = Marca.builder().nombre("Marca " + sufijo).build();
            proveedor = Proveedor.builder().razonSocial("Proveedor " + sufijo).build();
            entityManager.persist(empresa);
            entityManager.persist(rol);
            entityManager.persist(u);
            entityManager.persist(categoria);
            entityManager.persist(marca);
            entityManager.persist(proveedor);
            return u;
        });

        sesionUsuario.iniciarSesion(usuario, EnumSet.allOf(PermisoCodigo.class));
    }

    private Long abrirCaja() {
        return transaccion.execute(status -> {
            Caja caja = Caja.builder()
                    .fechaApertura(LocalDateTime.now())
                    .saldoInicial(new BigDecimal("1000.00"))
                    .estadoCaja(EstadoCaja.ABIERTA)
                    .usuario(entityManager.merge(usuario))
                    .usuarioApertura(entityManager.merge(usuario))
                    .build();
            entityManager.persist(caja);
            return caja.getId();
        });
    }

    private Long crearProducto(String nombre, String precio, String stock, UnidadMedida unidad, boolean manejaStock) {
        Long id = transaccion.execute(status -> {
            Producto producto = Producto.builder()
                    .codigo(nombre + sufijo).nombre(nombre + " " + sufijo).unidadMedida(unidad)
                    .precioVenta(new BigDecimal(precio))
                    .manejaStock(manejaStock)
                    .categoria(entityManager.merge(categoria))
                    .marca(entityManager.merge(marca))
                    .proveedor(entityManager.merge(proveedor))
                    .build();
            entityManager.persist(producto);
            return producto.getId();
        });

        if (new BigDecimal(stock).signum() > 0) {
            inventarioService.registrarEntrada(id, new BigDecimal(stock), "Stock inicial");
        }

        return id;
    }

    private Long crearCliente(EstadoRegistro estado) {
        return transaccion.execute(status -> {
            Cliente cliente = Cliente.builder()
                    .nombre("Juan").apellido("Gómez")
                    .tipoDocumento(TipoDocumento.DNI).numeroDocumento("2" + sufijo)
                    .build();
            cliente.setEstadoRegistro(estado);
            entityManager.persist(cliente);
            return cliente.getId();
        });
    }

    private BigDecimal stockDe(Long productoId) {
        return transaccion.execute(status -> entityManager.find(Producto.class, productoId).getStock());
    }

    private List<MovimientoCaja> movimientosDeCaja(Long cajaId) {
        return movimientoCajaRepository.findByCajaIdOrderByFechaAscIdAsc(cajaId);
    }

    private static DetalleVentaDto renglon(Long productoId, String cantidad) {
        return DetalleVentaDto.builder().productoId(productoId).cantidad(new BigDecimal(cantidad)).build();
    }

    private static VentaDto venta(FormaPago formaPago, DetalleVentaDto... renglones) {
        return VentaDto.builder()
                .formaPago(formaPago)
                .detalles(new ArrayList<>(List.of(renglones)))
                .build();
    }

    private void cerrarCaja(Long cajaId) {
        transaccion.executeWithoutResult(status -> {
            Caja caja = entityManager.find(Caja.class, cajaId);
            caja.setEstadoCaja(EstadoCaja.CERRADA);
            caja.setFechaCierre(LocalDateTime.now());
            caja.setUsuarioCierre(caja.getUsuario());
        });
    }

    private Long gaseosa(String precio) {
        return crearProducto("Gaseosa", precio, "10", UnidadMedida.UNIDAD, true);
    }

    private VentaDto vender(FormaPago forma, String descuento, DetalleVentaDto... renglones) {
        VentaDto dto = venta(forma, renglones);
        dto.setDescuento(new BigDecimal(descuento));
        return ventaService.registrar(dto);
    }

    private VentaDto venderCombinado(Long producto, String cantidad, PagoVentaDto... pagos) {
        VentaDto dto = venta(null, renglon(producto, cantidad));
        dto.setPagos(List.of(pagos));
        return ventaService.registrar(dto);
    }

    private VentaDto venderEnCuenta(Long clienteId, Long producto, String cantidad) {
        VentaDto dto = venta(FormaPago.CUENTA_CORRIENTE, renglon(producto, cantidad));
        dto.setClienteId(clienteId);
        return ventaService.registrar(dto);
    }

    private static PagoVentaDto pago(FormaPago forma, String importe) {
        return new PagoVentaDto(forma, new BigDecimal(importe));
    }

    private static PagoVentaDto credito(DevolucionDto devolucion, String importe) {
        return new PagoVentaDto(FormaPago.CREDITO_DEVOLUCION, new BigDecimal(importe), devolucion.id());
    }

    /** Devuelve esas cantidades de los primeros renglones de la venta, que vuelven al stock. */
    private DevolucionDto devolver(VentaDto venta, String... cantidades) {
        return devolucionService.registrar(pedido(venta, false, true, cantidades));
    }

    private DevolucionDto cambiar(VentaDto venta, String cantidad) {
        return devolucionService.registrar(pedido(venta, true, true, cantidad));
    }

    private static NuevaDevolucion pedido(VentaDto venta, boolean paraCambio, boolean stock, String... cantidades) {
        List<NuevaDevolucion.Renglon> renglones = new ArrayList<>();
        for (int i = 0; i < cantidades.length; i++) {
            renglones.add(new NuevaDevolucion.Renglon(
                    venta.getDetalles().get(i).getId(), new BigDecimal(cantidades[i]), stock));
        }
        return new NuevaDevolucion(venta.getId(), "  No le sirvió ", paraCambio, renglones);
    }

    private static void assertReintegros(DevolucionDto devolucion, PagoVentaDto... esperados) {
        assertThat(devolucion.reintegros()).extracting(PagoVentaDto::formaPago)
                .containsExactly(Arrays.stream(esperados).map(PagoVentaDto::formaPago).toArray(FormaPago[]::new));
        for (PagoVentaDto esperado : esperados) {
            assertThat(devolucion.reintegradoCon(esperado.formaPago())).isEqualByComparingTo(esperado.importe());
        }
    }

    private void assertRechazo(NuevaDevolucion pedido, String mensaje) {
        assertThatThrownBy(() -> devolucionService.registrar(pedido))
                .isInstanceOf(BusinessException.class).hasMessageContaining(mensaje);
    }

    // ------------------------------------------------------------------
    // Registro
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Una devolución en efectivo respeta el descuento, saca la plata de la caja, repone stock y no toca la venta")
    void devolucionEnEfectivo() {
        Long cajaId = abrirCaja();
        Long gaseosa = gaseosa("1000.00");
        Long queso = crearProducto("Queso", "8000.00", "5", UnidadMedida.KILOGRAMO, true);
        // 4000 + 4000 − 800 (10 %) = 7200
        VentaDto venta = vender(FormaPago.EFECTIVO, "800", renglon(gaseosa, "4"), renglon(queso, "0.5"));

        DevolucionDto devolucion = devolver(venta, "1", "0.125");

        assertThat(devolucion.subtotal()).isEqualByComparingTo("2000");
        assertThat(devolucion.importe()).isEqualByComparingTo("1800");
        assertThat(devolucion.motivo()).isEqualTo("No le sirvió");
        assertThat(devolucion.usuario()).isEqualTo("Ana Pérez");
        assertThat(devolucion.fecha()).isNotNull();
        assertThat(devolucion.estadoReembolso()).isNull();
        assertReintegros(devolucion, pago(FormaPago.EFECTIVO, "1800"));

        assertThat(stockDe(gaseosa)).isEqualByComparingTo("7");
        assertThat(stockDe(queso)).isEqualByComparingTo("4.625");

        MovimientoCaja egreso = movimientosDeCaja(cajaId).get(1);
        assertThat(egreso.getTipo()).isEqualTo(TipoMovimientoCaja.DEVOLUCION_VENTA);
        assertThat(egreso.getImporte()).isEqualByComparingTo("1800");
        assertThat(egreso.getDescripcion()).contains("Devolución N° " + devolucion.id(), "No le sirvió");

        VentaDto actual = ventaService.obtener(venta.getId());
        assertThat(actual.getEstadoVenta()).isEqualTo(EstadoVenta.PAGADA);
        assertThat(actual.getTotal()).isEqualByComparingTo("7200");
        assertThat(actual.getImporteDevuelto()).isEqualByComparingTo("1800");
        assertThat(actual.getDetalles().get(0).getCantidad()).isEqualByComparingTo("4");
        assertThat(actual.getDevoluciones()).hasSize(1);
        assertThat(actual.getDevoluciones().get(0).renglones()).hasSize(2);
    }

    @Test
    @DisplayName("Devolver todo en varias veces da exactamente el total y no se puede devolver más de lo vendido")
    void variasDevoluciones() {
        abrirCaja();
        VentaDto venta = vender(FormaPago.EFECTIVO, "0.10", renglon(gaseosa("33.33"), "3"));

        BigDecimal devuelto = devolver(venta, "1").importe();
        assertRechazo(pedido(venta, false, true, "3"), "se vendieron 3 y ya se devolvieron 1");
        devuelto = devuelto.add(devolver(venta, "1").importe()).add(devolver(venta, "1").importe());

        assertThat(devuelto).isEqualByComparingTo(venta.getTotal());
        assertRechazo(pedido(venta, false, true, "1"), "ya se devolvió todo");
        assertThat(ventaService.obtener(venta.getId()).getTotalNeto()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Dos devoluciones simultáneas no devuelven juntas más de lo vendido")
    void simultaneas() throws Exception {
        abrirCaja();
        Long gaseosa = gaseosa("100.00");
        VentaDto venta = vender(FormaPago.EFECTIVO, "0", renglon(gaseosa, "3"));

        assertThat(aLaVez(() -> devolver(venta, "2"), () -> devolver(venta, "2"))).isEqualTo(1);
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("9");
    }

    /** @return cuántas de las dos operaciones terminaron bien; la otra tiene que fallar con BusinessException */
    private static int aLaVez(Runnable una, Runnable otra) throws Exception {
        ExecutorService ejecutor = Executors.newFixedThreadPool(2);
        CountDownLatch largada = new CountDownLatch(1);
        int bien = 0;
        try {
            List<Future<?>> tareas = new ArrayList<>();
            for (Runnable operacion : List.of(una, otra)) {
                tareas.add(ejecutor.submit(() -> {
                    largada.await();
                    operacion.run();
                    return null;
                }));
            }
            largada.countDown();
            for (Future<?> tarea : tareas) {
                try {
                    tarea.get(30, TimeUnit.SECONDS);
                    bien++;
                } catch (ExecutionException e) {
                    assertThat(e.getCause()).isInstanceOf(BusinessException.class);
                }
            }
        } finally {
            ejecutor.shutdownNow();
        }
        return bien;
    }

    @Test
    @DisplayName("Lo que no vuelve al stock no lo cambia; un producto dado de baja después de venderlo se puede devolver")
    void stockOpcional() {
        abrirCaja();
        Long gaseosa = gaseosa("100.00");
        VentaDto venta = vender(FormaPago.EFECTIVO, "0", renglon(gaseosa, "3"));

        DevolucionDto rota = devolucionService.registrar(pedido(venta, false, false, "1"));
        assertThat(rota.renglones().get(0).reingresaStock()).isFalse();
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("7");

        transaccion.executeWithoutResult(status ->
                entityManager.find(Producto.class, gaseosa).setEstadoRegistro(EstadoRegistro.INACTIVO));
        devolver(venta, "1");
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("8");
    }

    @Test
    @DisplayName("Un pedido inválido se rechaza sin guardar nada")
    void invalidos() {
        Long cajaId = abrirCaja();
        VentaDto venta = vender(FormaPago.EFECTIVO, "0", renglon(gaseosa("100.00"), "3"));
        Long renglon = venta.getDetalles().get(0).getId();

        assertRechazo(new NuevaDevolucion(venta.getId(), " ", false,
                pedido(venta, false, true, "1").renglones()), "motivo");
        assertRechazo(new NuevaDevolucion(venta.getId(), "x", false, List.of()), "qué productos");
        assertRechazo(pedido(venta, false, true, "0"), "mayor que cero");
        assertRechazo(pedido(venta, false, true, "0.5"), "decimales");
        assertRechazo(new NuevaDevolucion(venta.getId(), "x", false, List.of(
                new NuevaDevolucion.Renglon(renglon, BigDecimal.ONE, true),
                new NuevaDevolucion.Renglon(renglon, BigDecimal.ONE, true))), "no corresponden");
        assertRechazo(new NuevaDevolucion(venta.getId(), "x", false, List.of(
                new NuevaDevolucion.Renglon(-1L, BigDecimal.ONE, true))), "no corresponden");

        ventaService.anular(venta.getId(), "Error");
        assertRechazo(pedido(venta, false, true, "1"), "anulada");

        assertThat(movimientosDeCaja(cajaId)).hasSize(2);
        assertThat(ventaService.obtener(venta.getId()).getDevoluciones()).isEmpty();
    }

    @Test
    @DisplayName("Exige VENTA_DEVOLVER; una venta con devoluciones no se anula entera")
    void permisoYAnulacion() {
        abrirCaja();
        VentaDto venta = vender(FormaPago.EFECTIVO, "0", renglon(gaseosa("100.00"), "3"));

        EnumSet<PermisoCodigo> permisos = EnumSet.allOf(PermisoCodigo.class);
        permisos.remove(PermisoCodigo.VENTA_DEVOLVER);
        sesionUsuario.iniciarSesion(usuario, permisos);
        assertThatThrownBy(() -> devolver(venta, "1")).isInstanceOf(AuthorizationException.class);

        sesionUsuario.iniciarSesion(usuario, EnumSet.allOf(PermisoCodigo.class));
        devolver(venta, "1");
        assertThatThrownBy(() -> ventaService.anular(venta.getId(), "Error"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("tiene devoluciones");
    }

    // ------------------------------------------------------------------
    // Dinero
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Con la caja de la venta cerrada, el egreso va a la caja abierta de quien registra; sin caja o sin efectivo no se hace")
    void caja() {
        Long cajaVenta = abrirCaja();
        Long gaseosa = gaseosa("1500.00");
        VentaDto venta = vender(FormaPago.EFECTIVO, "0", renglon(gaseosa, "4"));
        cerrarCaja(cajaVenta);

        assertRechazo(pedido(venta, false, true, "1"), "Abra una caja");

        Long cajaNueva = abrirCaja();
        assertRechazo(pedido(venta, false, true, "1"), "No hay efectivo suficiente");
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("6");

        vender(FormaPago.EFECTIVO, "0", renglon(gaseosa, "1"));
        devolver(venta, "1");

        assertThat(movimientosDeCaja(cajaVenta)).hasSize(1);
        assertThat(movimientosDeCaja(cajaNueva)).extracting(MovimientoCaja::getTipo)
                .containsExactly(TipoMovimientoCaja.VENTA, TipoMovimientoCaja.DEVOLUCION_VENTA);
    }

    @Test
    @DisplayName("En una venta combinada se devuelve primero el efectivo y el resto en la otra forma de pago")
    void combinada() {
        Long cajaId = abrirCaja();
        VentaDto venta = venderCombinado(gaseosa("100.00"), "5",
                pago(FormaPago.TARJETA_DEBITO, "350"), pago(FormaPago.EFECTIVO, "150"));

        assertReintegros(devolver(venta, "1"), pago(FormaPago.EFECTIVO, "100"));
        assertReintegros(devolver(venta, "2"), pago(FormaPago.EFECTIVO, "50"), pago(FormaPago.TARJETA_DEBITO, "150"));
        assertReintegros(devolver(venta, "2"), pago(FormaPago.TARJETA_DEBITO, "200"));

        assertThat(movimientosDeCaja(cajaId)).extracting(MovimientoCaja::getTipo).containsExactly(
                TipoMovimientoCaja.VENTA, TipoMovimientoCaja.DEVOLUCION_VENTA, TipoMovimientoCaja.DEVOLUCION_VENTA);
    }

    @Test
    @DisplayName("En cuenta corriente se descuenta de la deuda; si la venta ya estaba pagada, queda saldo a favor")
    void cuentaCorriente() {
        Long cajaId = abrirCaja();
        Long clienteId = crearCliente(EstadoRegistro.ACTIVO);
        VentaDto venta = venderEnCuenta(clienteId, gaseosa("100.00"), "5");

        assertRechazo(pedido(venta, true, true, "1"), "cuenta corriente");
        assertReintegros(devolver(venta, "2"), pago(FormaPago.CUENTA_CORRIENTE, "200"));
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("300");
        assertThat(ventaService.obtener(venta.getId()).getEstadoVenta()).isEqualTo(EstadoVenta.PENDIENTE);

        // Alcanza con pagar lo que no devolvió.
        cuentaCorrienteService.registrarPago(PagoCuentaCorrienteDto.builder().clienteId(clienteId)
                .importe(new BigDecimal("300")).formaPago(FormaPago.TRANSFERENCIA).build());
        assertThat(ventaService.obtener(venta.getId()).getEstadoVenta()).isEqualTo(EstadoVenta.PAGADA);

        devolver(venta, "1");
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("-100");
        assertThat(cuentaCorrienteService.historial(clienteId)).extracting(MovimientoCuentaCorrienteDto::getTipo)
                .containsExactly(TipoMovimientoCuentaCorriente.VENTA, TipoMovimientoCuentaCorriente.DEVOLUCION_VENTA,
                        TipoMovimientoCuentaCorriente.PAGO, TipoMovimientoCuentaCorriente.DEVOLUCION_VENTA);
        assertThat(movimientosDeCaja(cajaId)).isEmpty();
    }

    // ------------------------------------------------------------------
    // Cambio
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Un cambio deja crédito para pagar otra venta: no mueve la caja, el resto queda y no se usa de más")
    void cambio() {
        Long cajaId = abrirCaja();
        Long gaseosa = gaseosa("100.00");
        VentaDto venta = vender(FormaPago.EFECTIVO, "0", renglon(gaseosa, "5"));

        DevolucionDto devolucion = cambiar(venta, "3");
        assertReintegros(devolucion, pago(FormaPago.CREDITO_DEVOLUCION, "300"));
        assertThat(movimientosDeCaja(cajaId)).hasSize(1);
        assertThat(devolucionService.credito(devolucion.id()).saldo()).isEqualByComparingTo("300");

        // Lleva 4 (400): 200 del crédito y 200 en efectivo.
        VentaDto nueva = venderCombinado(gaseosa, "4", credito(devolucion, "200"), pago(FormaPago.EFECTIVO, "200"));
        assertThat(nueva.getEstadoVenta()).isEqualTo(EstadoVenta.PAGADA);
        assertThat(movimientosDeCaja(cajaId).get(1).getImporte()).isEqualByComparingTo("200");

        CreditoDevolucion credito = devolucionService.credito(devolucion.id());
        assertThat(credito.saldo()).isEqualByComparingTo("100");
        assertThat(credito.cliente()).isEqualTo(VentaDto.CONSUMIDOR_FINAL);

        assertThatThrownBy(() -> venderCombinado(gaseosa, "2", credito(devolucion, "200")))
                .isInstanceOf(BusinessException.class).hasMessageContaining("a favor");
        venderCombinado(gaseosa, "1", credito(devolucion, "100"));
        assertThatThrownBy(() -> devolucionService.credito(devolucion.id()))
                .isInstanceOf(BusinessException.class).hasMessageContaining("ya se usó");

        // Anular la venta que lo usó lo libera.
        ventaService.anular(nueva.getId(), "Error");
        assertThat(devolucionService.credito(devolucion.id()).saldo()).isEqualByComparingTo("200");
    }

    @Test
    @DisplayName("Dos ventas simultáneas no usan el mismo crédito")
    void creditoSimultaneo() throws Exception {
        abrirCaja();
        Long gaseosa = gaseosa("100.00");
        DevolucionDto devolucion = cambiar(vender(FormaPago.EFECTIVO, "0", renglon(gaseosa, "2")), "2");

        assertThat(aLaVez(() -> venderCombinado(gaseosa, "2", credito(devolucion, "200")),
                () -> venderCombinado(gaseosa, "2", credito(devolucion, "200")))).isEqualTo(1);
    }

    @Test
    @DisplayName("Una devolución en dinero no da crédito; lo pagado con crédito vuelve como crédito")
    void sinCredito() {
        abrirCaja();
        Long gaseosa = gaseosa("100.00");
        VentaDto venta = vender(FormaPago.EFECTIVO, "0", renglon(gaseosa, "3"));
        DevolucionDto enEfectivo = devolver(venta, "1");

        assertThatThrownBy(() -> devolucionService.credito(enEfectivo.id()))
                .isInstanceOf(BusinessException.class).hasMessageContaining("ya se devolvió");
        assertThatThrownBy(() -> devolucionService.credito(-1L))
                .isInstanceOf(BusinessException.class).hasMessageContaining("No existe");

        DevolucionDto cambio = cambiar(venta, "1");
        DevolucionDto segunda = devolver(venderCombinado(gaseosa, "1", credito(cambio, "100")), "1");
        assertReintegros(segunda, pago(FormaPago.CREDITO_DEVOLUCION, "100"));
        assertThat(devolucionService.credito(segunda.id()).saldo()).isEqualByComparingTo("100");
    }

    // ------------------------------------------------------------------
    // Reembolso por Mercado Pago
    // ------------------------------------------------------------------

    /** 3 unidades a 100 cobradas con QR. */
    private VentaDto venderConQr() {
        Long productoId = gaseosa("100.00");
        String referencia = "GC-TEST-" + sufijo + "-" + SECUENCIA.incrementAndGet();
        String orderId = mercadoPago.crear(CREDENCIAL, new PedidoOrder(
                referencia, new BigDecimal("300.00"), "Compra", Duration.ofMinutes(5))).id();
        mercadoPago.pagar(orderId);

        Long cobroId = transaccion.execute(status -> {
            LocalDateTime ahora = LocalDateTime.now();
            CobroQr cobro = CobroQr.builder()
                    .referencia(referencia).orderId(orderId).externalPosId("CAJA001")
                    .estado(EstadoCobroQr.ACREDITADO).importe(new BigDecimal("300.00"))
                    .vencimiento(ahora.plusMinutes(5)).fechaAcreditacion(ahora)
                    .usuario(entityManager.merge(usuario)).tipoComprobante(TipoComprobante.TICKET)
                    .subtotal(new BigDecimal("300.00")).descuento(new BigDecimal("0.00"))
                    .build();
            cobro.getDetalles().add(DetalleCobroQr.builder()
                    .cobro(cobro).producto(entityManager.find(Producto.class, productoId))
                    .cantidad(new BigDecimal("3.000")).precioUnitario(new BigDecimal("100.00"))
                    .subtotal(new BigDecimal("300.00"))
                    .build());
            entityManager.persist(cobro);
            return cobro.getId();
        });

        return ventaService.obtener(ventaService.registrarCobroQr(cobroId).getId());
    }

    private String orderDe(VentaDto venta) {
        return ventaService.obtener(venta.getId()).getCobroQr().getOrderId();
    }

    @Test
    @DisplayName("Lo cobrado con QR se reembolsa por esa parte, una sola vez aunque se pida de nuevo")
    void reembolsoParcial() {
        VentaDto venta = venderConQr();
        DevolucionDto devolucion = devolver(venta, "1");

        assertThat(devolucion.estadoReembolso()).isEqualTo(EstadoReembolso.PENDIENTE);
        assertThat(mercadoPago.parciales(orderDe(venta))).isEmpty();

        assertThat(devolucionService.reembolsar(devolucion.id()).estadoReembolso())
                .isEqualTo(EstadoReembolso.DEVUELTO);
        devolucionService.reembolsar(devolucion.id());

        assertThat(mercadoPago.parciales(orderDe(venta))).hasSize(1);
        assertThat(mercadoPago.parciales(orderDe(venta)).get(0).importe()).isEqualByComparingTo("100");

        // Otra devolución por el mismo importe es otro reembolso.
        assertThat(devolucionService.reembolsar(devolver(venta, "1").id()).estadoReembolso())
                .isEqualTo(EstadoReembolso.DEVUELTO);
        assertThat(mercadoPago.parciales(orderDe(venta))).hasSize(2);
    }

    @Test
    @DisplayName("Si la respuesta no llega, repetirlo encuentra el reembolso hecho; hasta entonces no se pide otro de la venta")
    void reembolsoSinRespuesta() {
        VentaDto venta = venderConQr();
        DevolucionDto primera = devolver(venta, "1");
        DevolucionDto segunda = devolver(venta, "1");

        mercadoPago.cortarProximoParcial();
        DevolucionDto dudosa = devolucionService.reembolsar(primera.id());
        assertThat(dudosa.estadoReembolso()).isEqualTo(EstadoReembolso.PENDIENTE);
        assertThat(dudosa.mensajeReembolso()).contains("no se devuelve dos veces");

        DevolucionDto enEspera = devolucionService.reembolsar(segunda.id());
        assertThat(enEspera.estadoReembolso()).isEqualTo(EstadoReembolso.PENDIENTE);
        assertThat(enEspera.mensajeReembolso()).contains("N° " + primera.id());

        DevolucionDto confirmada = devolucionService.reembolsar(primera.id());
        assertThat(confirmada.estadoReembolso()).isEqualTo(EstadoReembolso.DEVUELTO);
        assertThat(confirmada.mensajeReembolso()).isNull();
        assertThat(mercadoPago.parciales(orderDe(venta))).hasSize(1);

        assertThat(devolucionService.reembolsar(segunda.id()).estadoReembolso()).isEqualTo(EstadoReembolso.DEVUELTO);
        assertThat(mercadoPago.parciales(orderDe(venta))).hasSize(2);
    }

    @Test
    @DisplayName("Un reembolso rechazado se repite con otra clave; uno en proceso se consulta sin pedir otro")
    void reembolsoRechazadoYEnProceso() {
        VentaDto venta = venderConQr();
        DevolucionDto devolucion = devolver(venta, "1");

        mercadoPago.rechazarProximoParcial();
        DevolucionDto rechazada = devolucionService.reembolsar(devolucion.id());
        assertThat(rechazada.estadoReembolso()).isEqualTo(EstadoReembolso.RECHAZADO);
        assertThat(rechazada.faltaReembolsar()).isTrue();

        mercadoPago.reembolsoEnProceso(true);
        assertThat(devolucionService.reembolsar(devolucion.id()).estadoReembolso())
                .isEqualTo(EstadoReembolso.EN_PROCESO);
        assertThat(mercadoPago.reembolsos()).hasSize(2).doesNotHaveDuplicates()
                .allMatch(c -> c.startsWith(DevolucionServiceImpl.PREFIJO_REEMBOLSO));

        mercadoPago.confirmarParciales(orderDe(venta));
        assertThat(devolucionService.reembolsar(devolucion.id()).estadoReembolso())
                .isEqualTo(EstadoReembolso.DEVUELTO);
        assertThat(mercadoPago.reembolsos()).hasSize(2);
    }

    @Test
    @DisplayName("Una devolución que no fue por Mercado Pago no tiene reembolso que pedir")
    void sinReembolso() {
        abrirCaja();
        DevolucionDto devolucion = devolver(
                vender(FormaPago.EFECTIVO, "0", renglon(gaseosa("100.00"), "1")), "1");

        assertThatThrownBy(() -> devolucionService.reembolsar(devolucion.id()))
                .isInstanceOf(BusinessException.class).hasMessageContaining("no tiene un reembolso");
    }

}
