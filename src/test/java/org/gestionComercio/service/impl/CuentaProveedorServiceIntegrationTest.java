package org.gestionComercio.service.impl;

import jakarta.persistence.EntityManager;
import org.gestionComercio.config.AuditorProvider;
import org.gestionComercio.config.JpaAuditingConfig;
import org.gestionComercio.dto.compra.CompraDto;
import org.gestionComercio.dto.compra.DetalleCompraDto;
import org.gestionComercio.dto.cuentaproveedor.CuentaProveedorDto;
import org.gestionComercio.dto.cuentaproveedor.MovimientoProveedorDto;
import org.gestionComercio.entity.Caja;
import org.gestionComercio.entity.Categoria;
import org.gestionComercio.entity.Compra;
import org.gestionComercio.entity.Empresa;
import org.gestionComercio.entity.Marca;
import org.gestionComercio.entity.MovimientoCaja;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.entity.Proveedor;
import org.gestionComercio.entity.Rol;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.CondicionIVA;
import org.gestionComercio.enums.EstadoCaja;
import org.gestionComercio.enums.EstadoCompra;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.TipoDocumento;
import org.gestionComercio.enums.TipoMovimientoCaja;
import org.gestionComercio.enums.TipoMovimientoProveedor;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.exception.AuthorizationException;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.mapper.CompraMapperImpl;
import org.gestionComercio.mapper.DetalleCompraMapperImpl;
import org.gestionComercio.mapper.MovimientoInventarioMapperImpl;
import org.gestionComercio.mapper.ProductoMapperImpl;
import org.gestionComercio.mapper.ProveedorMapperImpl;
import org.gestionComercio.repository.MovimientoCajaRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.CompraService;
import org.gestionComercio.service.CuentaProveedorService;
import org.gestionComercio.service.InventarioService;
import org.gestionComercio.support.PostgresTestcontainersConfig;
import org.gestionComercio.validation.CompraValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * La cuenta de los proveedores contra un PostgreSQL real (Testcontainers): compras a pagar, pagos,
 * anulaciones y la caja, que se confirman o se revierten juntos.
 */
@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.show-sql=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({
        PostgresTestcontainersConfig.class,
        CompraServiceImpl.class,
        CuentaProveedorServiceImpl.class,
        CompraValidator.class,
        CompraMapperImpl.class,
        DetalleCompraMapperImpl.class,
        ProveedorMapperImpl.class,
        ProductoMapperImpl.class,
        InventarioServiceImpl.class,
        InventarioComprobanteServiceImpl.class,
        RegistradorMovimientosInventario.class,
        MovimientoInventarioMapperImpl.class,
        SesionUsuario.class,
        JpaAuditingConfig.class,
        AuditorProvider.class
})
class CuentaProveedorServiceIntegrationTest {

    private static final AtomicLong SECUENCIA = new AtomicLong(System.currentTimeMillis() % 1_000_000);

    @Autowired
    private CompraService compraService;

    @Autowired
    private CuentaProveedorService cuentaProveedorService;

    @Autowired
    private InventarioService inventarioService;

    @Autowired
    private MovimientoCajaRepository movimientoCajaRepository;

    @Autowired
    private SesionUsuario sesionUsuario;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate transaccion;

    private String sufijo;

    private Usuario usuario;
    private Categoria categoria;
    private Marca marca;
    private Proveedor proveedor;

    @BeforeEach
    void setUp() {
        transaccion = new TransactionTemplate(transactionManager);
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

    private Long abrirCaja(String saldoInicial) {
        return transaccion.execute(status -> {
            Caja caja = Caja.builder()
                    .fechaApertura(LocalDateTime.now())
                    .saldoInicial(new BigDecimal(saldoInicial))
                    .estadoCaja(EstadoCaja.ABIERTA)
                    .usuario(entityManager.merge(usuario))
                    .usuarioApertura(entityManager.merge(usuario))
                    .build();
            entityManager.persist(caja);
            return caja.getId();
        });
    }

    private void cerrarCaja(Long cajaId) {
        transaccion.executeWithoutResult(status -> {
            Caja caja = entityManager.find(Caja.class, cajaId);
            caja.setEstadoCaja(EstadoCaja.CERRADA);
            caja.setFechaCierre(LocalDateTime.now());
            caja.setUsuarioCierre(caja.getUsuario());
        });
    }

    private Long crearProducto(String nombre, String stock, UnidadMedida unidad, boolean manejaStock) {
        Long id = transaccion.execute(status -> {
            Producto producto = Producto.builder()
                    .codigo(nombre + sufijo).nombre(nombre + " " + sufijo).unidadMedida(unidad)
                    .precioVenta(new BigDecimal("2000.00"))
                    .precioCompra(new BigDecimal("1000.00"))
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

    private List<MovimientoCaja> movimientosDeCaja(Long cajaId) {
        return movimientoCajaRepository.findByCajaIdOrderByFechaAscIdAsc(cajaId);
    }

    private static DetalleCompraDto renglon(Long productoId, String cantidad, String precio) {
        return DetalleCompraDto.builder()
                .productoId(productoId)
                .cantidad(new BigDecimal(cantidad))
                .precioCompra(new BigDecimal(precio))
                .build();
    }

    private CompraDto compra(FormaPago formaPago, DetalleCompraDto... renglones) {
        return CompraDto.builder()
                .proveedorId(proveedor.getId())
                .formaPago(formaPago)
                .detalles(new ArrayList<>(List.of(renglones)))
                .build();
    }

    /** Registra una compra a pagar de un renglón y devuelve su id. */
    private Long comprar(String total, LocalDate vencimiento) {
        CompraDto dto = compra(FormaPago.CUENTA_CORRIENTE,
                renglon(crearProducto("P" + SECUENCIA.incrementAndGet(), "0", UnidadMedida.UNIDAD, true), "1", total));
        dto.setFechaVencimiento(vencimiento);
        return compraService.registrar(dto).getId();
    }

    private void pagar(String importe, FormaPago formaPago) {
        cuentaProveedorService.registrarPago(proveedor.getId(), new BigDecimal(importe), formaPago, null);
    }

    /** La cuenta del proveedor; de paso controla que el saldo sea la suma de los movimientos. */
    private CuentaProveedorDto cuenta() {
        CuentaProveedorDto cuenta = cuentaProveedorService.cuenta(proveedor.getId());
        assertThat(cuenta.saldo()).isEqualByComparingTo(cuenta.movimientos().stream()
                .map(MovimientoProveedorDto::importe).reduce(BigDecimal.ZERO, BigDecimal::add));
        return cuenta;
    }

    private MovimientoProveedorDto ultimo() {
        List<MovimientoProveedorDto> movimientos = cuenta().movimientos();
        return movimientos.get(movimientos.size() - 1);
    }

    @Test
    @DisplayName("Una compra a pagar suma deuda con su vencimiento y no mueve la caja")
    void compraAPagar() {
        Long cajaId = abrirCaja("5000.00");
        LocalDate vence = LocalDate.now().plusDays(30);

        Long compraId = comprar("9000", vence);

        assertThat(movimientosDeCaja(cajaId)).isEmpty();
        assertThat(compraService.obtener(compraId).getFechaVencimiento()).isEqualTo(vence);
        assertThat(cuenta().saldo()).isEqualByComparingTo("9000");
        assertThat(cuenta().proximoVencimiento()).isEqualTo(vence);
        assertThat(cuenta().vencido()).isZero();
        assertThat(ultimo().tipo()).isEqualTo(TipoMovimientoProveedor.COMPRA);
        assertThat(ultimo().pendiente()).isEqualByComparingTo("9000");
        assertThat(ultimo().usuario()).isEqualTo("Ana Pérez");
    }

    @Test
    @DisplayName("Una compra pagada al momento no suma deuda ni guarda vencimiento")
    void compraPagada() {
        CompraDto dto = compra(FormaPago.TRANSFERENCIA,
                renglon(crearProducto("Gaseosa", "0", UnidadMedida.UNIDAD, true), "1", "900"));
        dto.setFechaVencimiento(LocalDate.now().plusDays(5));

        assertThat(compraService.registrar(dto).getFechaVencimiento()).isNull();
        assertThat(cuenta().movimientos()).isEmpty();
    }

    @Test
    @DisplayName("El vencimiento no puede ser anterior a la compra")
    void vencimientoAnterior() {
        assertThatThrownBy(() -> comprar("100", LocalDate.now().minusDays(1)))
                .isInstanceOfSatisfying(ValidationException.class, e ->
                        assertThat(e.getValidationResult().getErrors())
                                .extracting(err -> err.getField()).containsExactly("fechaVencimiento"));
        assertThat(cuenta().movimientos()).isEmpty();
    }

    @Test
    @DisplayName("Los pagos parciales cubren primero lo que vence antes; el total deja la cuenta al día")
    void pagosParcialesYTotal() {
        comprar("1000", LocalDate.now().plusDays(20));
        comprar("500", LocalDate.now().plusDays(3));

        pagar("700.50", FormaPago.TRANSFERENCIA);

        CuentaProveedorDto parcial = cuenta();
        assertThat(parcial.saldo()).isEqualByComparingTo("799.50");
        assertThat(parcial.movimientos().get(0).pendiente()).isEqualByComparingTo("799.50");
        assertThat(parcial.movimientos().get(1).pendiente()).isZero();
        assertThat(parcial.proximoVencimiento()).isEqualTo(LocalDate.now().plusDays(20));

        pagar("799.50", FormaPago.TARJETA_DEBITO);

        assertThat(cuenta().saldo()).isZero();
        assertThat(cuenta().proximoVencimiento()).isNull();
    }

    @Test
    @DisplayName("Lo que se paga de más queda a favor y cubre la compra siguiente")
    void pagoDeMas() {
        pagar("300", FormaPago.TRANSFERENCIA);
        assertThat(cuenta().saldo()).isEqualByComparingTo("-300");

        comprar("1000", null);

        assertThat(cuenta().saldo()).isEqualByComparingTo("700");
        assertThat(ultimo().pendiente()).isEqualByComparingTo("700");
    }

    @Test
    @DisplayName("Un pago en efectivo sale de la caja; con otra forma de pago no la toca")
    void pagoYCaja() {
        Long cajaId = abrirCaja("5000.00");
        comprar("3000", null);

        pagar("1000", FormaPago.TRANSFERENCIA);
        assertThat(movimientosDeCaja(cajaId)).isEmpty();

        cuentaProveedorService.registrarPago(proveedor.getId(), new BigDecimal("1200"), FormaPago.EFECTIVO,
                "  Recibo 45 ");

        List<MovimientoCaja> movimientos = movimientosDeCaja(cajaId);
        assertThat(movimientos).hasSize(1);
        assertThat(movimientos.get(0).getTipo()).isEqualTo(TipoMovimientoCaja.PAGO_PROVEEDOR);
        assertThat(movimientos.get(0).getImporte()).isEqualByComparingTo("1200");
        assertThat(movimientos.get(0).getDescripcion()).contains("Proveedor " + sufijo);
        assertThat(ultimo().descripcion()).isEqualTo("Pago (Efectivo): Recibo 45");
        assertThat(ultimo().conCaja()).isTrue();
        assertThat(cuenta().saldo()).isEqualByComparingTo("800");
    }

    @Test
    @DisplayName("En efectivo sin caja o sin saldo suficiente no se registra nada")
    void efectivoSinCajaOSinSaldo() {
        comprar("3000", null);

        assertThatThrownBy(() -> pagar("1000", FormaPago.EFECTIVO))
                .isInstanceOf(BusinessException.class).hasMessageContaining("caja abierta");

        Long cajaId = abrirCaja("999.99");
        assertThatThrownBy(() -> pagar("1000", FormaPago.EFECTIVO))
                .isInstanceOf(BusinessException.class).hasMessageContaining("efectivo suficiente");

        assertThat(movimientosDeCaja(cajaId)).isEmpty();
        assertThat(cuenta().saldo()).isEqualByComparingTo("3000");
    }

    @Test
    @DisplayName("Anular un pago lo conserva, vuelve a sumar la deuda y reintegra el efectivo una sola vez")
    void anularPago() {
        Long cajaId = abrirCaja("5000.00");
        comprar("3000", null);
        pagar("1000", FormaPago.EFECTIVO);
        Long pagoId = ultimo().id();

        cuentaProveedorService.anular(pagoId, "Importe equivocado");

        CuentaProveedorDto cuenta = cuenta();
        assertThat(cuenta.saldo()).isEqualByComparingTo("3000");
        assertThat(cuenta.movimientos()).hasSize(3);
        assertThat(cuenta.movimientos().get(0).pendiente()).isEqualByComparingTo("3000");
        assertThat(cuenta.movimientos().get(1).anulado()).isTrue();
        assertThat(cuenta.movimientos().get(2).descripcion()).contains("Importe equivocado");
        assertThat(movimientosDeCaja(cajaId)).extracting(MovimientoCaja::getTipo)
                .containsExactly(TipoMovimientoCaja.PAGO_PROVEEDOR, TipoMovimientoCaja.ANULACION_PAGO_PROVEEDOR);

        assertThatThrownBy(() -> cuentaProveedorService.anular(pagoId, "Otra vez"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("ya está anulado");
        assertThatThrownBy(() -> cuentaProveedorService.anular(ultimo().id(), "Deshacer"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("no se puede anular");
        assertThat(movimientosDeCaja(cajaId)).hasSize(2);
    }

    @Test
    @DisplayName("Con la caja del pago cerrada, el efectivo vuelve a la caja abierta; sin ninguna no se anula")
    void anularPagoConCajaCerrada() {
        Long cajaId = abrirCaja("5000.00");
        pagar("1000", FormaPago.EFECTIVO);
        Long pagoId = ultimo().id();
        cerrarCaja(cajaId);

        assertThatThrownBy(() -> cuentaProveedorService.anular(pagoId, "Error"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("cerrada");
        assertThat(cuenta().movimientos()).hasSize(1);

        Long nueva = abrirCaja("0.00");
        cuentaProveedorService.anular(pagoId, "Error");

        assertThat(movimientosDeCaja(cajaId)).hasSize(1);
        assertThat(movimientosDeCaja(nueva)).hasSize(1);
        assertThat(cuenta().saldo()).isZero();
    }

    @Test
    @DisplayName("Dos anulaciones simultáneas del mismo pago: sólo una se registra")
    void anulacionesSimultaneas() throws Exception {
        Long cajaId = abrirCaja("5000.00");
        pagar("1000", FormaPago.EFECTIVO);
        Long pagoId = ultimo().id();

        CountDownLatch largada = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        int exitos = 0;

        try {
            Callable<Boolean> anular = () -> {
                largada.await();
                try {
                    cuentaProveedorService.anular(pagoId, "Repetido");
                    return true;
                } catch (BusinessException e) {
                    return false;
                }
            };
            List<Future<Boolean>> resultados = List.of(hilos.submit(anular), hilos.submit(anular));
            largada.countDown();
            for (Future<Boolean> resultado : resultados) {
                exitos += resultado.get(30, TimeUnit.SECONDS) ? 1 : 0;
            }
        } finally {
            hilos.shutdownNow();
        }

        assertThat(exitos).isEqualTo(1);
        assertThat(cuenta().movimientos()).hasSize(2);
        assertThat(movimientosDeCaja(cajaId)).hasSize(2);
    }

    @Test
    @DisplayName("Anular una compra a pagar descuenta su deuda; lo ya pagado queda a favor")
    void anularCompra() {
        Long cajaId = abrirCaja("5000.00");
        Long compraId = comprar("3000", LocalDate.now().plusDays(10));
        Long movimientoId = ultimo().id();
        pagar("1000", FormaPago.TRANSFERENCIA);

        assertThatThrownBy(() -> cuentaProveedorService.anular(movimientoId, "Error"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("listado de compras");

        compraService.anular(compraId, "Mercadería fallada");

        assertThat(cuenta().saldo()).isEqualByComparingTo("-1000");
        assertThat(cuenta().movimientos().get(0).anulado()).isTrue();
        assertThat(cuenta().proximoVencimiento()).isNull();
        assertThat(movimientosDeCaja(cajaId)).isEmpty();
    }

    @Test
    @DisplayName("Una compra a pagar anterior a la cuenta de proveedores se anula sin tocar la cuenta")
    void anularCompraVieja() {
        Long compraId = transaccion.execute(status -> {
            Compra vieja = Compra.builder()
                    .fecha(LocalDateTime.now().minusYears(1))
                    .subtotal(new BigDecimal("500")).total(new BigDecimal("500"))
                    .formaPago(FormaPago.CUENTA_CORRIENTE)
                    .estadoCompra(EstadoCompra.PENDIENTE)
                    .proveedor(entityManager.merge(proveedor)).usuario(entityManager.merge(usuario))
                    .build();
            entityManager.persist(vieja);
            return vieja.getId();
        });

        compraService.anular(compraId, "No llegó");

        assertThat(cuenta().movimientos()).isEmpty();
    }

    @Test
    @DisplayName("La deuda anterior se carga con su detalle, cuenta como vencida y se puede anular")
    void deudaAnterior() {
        cuentaProveedorService.registrarDeudaAnterior(proveedor.getId(), new BigDecimal("2500"),
                LocalDate.now().minusDays(3), "Factura 88");

        assertThat(cuenta().vencido()).isEqualByComparingTo("2500");
        assertThat(ultimo().descripcion()).isEqualTo("Deuda anterior: Factura 88");

        cuentaProveedorService.anular(ultimo().id(), "Ya estaba paga");

        assertThat(cuenta().saldo()).isZero();
        assertThat(cuenta().vencido()).isZero();

        assertThatThrownBy(() -> cuentaProveedorService.registrarDeudaAnterior(
                proveedor.getId(), BigDecimal.TEN, null, " ")).isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("Rechaza importes, formas de pago y motivos inválidos")
    void datosInvalidos() {
        for (String importe : List.of("0", "-5", "1.005", "99999999999")) {
            assertThatThrownBy(() -> pagar(importe, FormaPago.TRANSFERENCIA)).isInstanceOf(BusinessException.class);
        }
        for (FormaPago forma : new FormaPago[]{null, FormaPago.CUENTA_CORRIENTE, FormaPago.CREDITO_DEVOLUCION}) {
            assertThatThrownBy(() -> pagar("10", forma)).isInstanceOf(BusinessException.class);
        }
        pagar("10", FormaPago.TRANSFERENCIA);
        assertThatThrownBy(() -> cuentaProveedorService.anular(ultimo().id(), " "))
                .isInstanceOf(BusinessException.class).hasMessageContaining("motivo");
        assertThat(cuenta().movimientos()).hasSize(1);
    }

    @Test
    @DisplayName("Cada operación exige su permiso")
    void permisos() {
        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.CUENTA_PROVEEDOR_VER));

        assertThat(cuentaProveedorService.listarProveedores()).extracting(p -> p.getId()).contains(proveedor.getId());
        assertThatThrownBy(() -> pagar("10", FormaPago.TRANSFERENCIA)).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> cuentaProveedorService.registrarDeudaAnterior(proveedor.getId(), BigDecimal.TEN,
                null, "x")).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> cuentaProveedorService.anular(1L, "x")).isInstanceOf(AuthorizationException.class);

        EnumSet<PermisoCodigo> sinVer = EnumSet.allOf(PermisoCodigo.class);
        sinVer.remove(PermisoCodigo.CUENTA_PROVEEDOR_VER);
        sesionUsuario.iniciarSesion(usuario, sinVer);

        assertThatThrownBy(this::cuenta).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> cuentaProveedorService.listarProveedores())
                .isInstanceOf(AuthorizationException.class);
    }

    @Test
    @DisplayName("La base impide modificar o borrar un movimiento, también por fuera de la aplicación")
    void libroInmutable() {
        pagar("10", FormaPago.TRANSFERENCIA);
        Long id = ultimo().id();

        for (String sql : List.of("update movimientos_proveedor set importe = -1 where id = ",
                "delete from movimientos_proveedor where id = ")) {
            assertThatThrownBy(() -> transaccion.executeWithoutResult(status ->
                    entityManager.createNativeQuery(sql + id).executeUpdate()))
                    .hasStackTraceContaining("no se pueden modificar ni eliminar");
        }
        assertThat(cuenta().saldo()).isEqualByComparingTo("-10");
    }

}
