package org.gestionComercio.service.impl;

import jakarta.persistence.EntityManager;
import org.gestionComercio.config.AuditorProvider;
import org.gestionComercio.config.JpaAuditingConfig;
import org.gestionComercio.dto.cuentacorriente.MovimientoCuentaCorrienteDto;
import org.gestionComercio.dto.cuentacorriente.PagoCuentaCorrienteDto;
import org.gestionComercio.dto.cuentacorriente.RecargoCuentaCorrienteDto;
import org.gestionComercio.dto.cuentacorriente.ResumenCuentaCorrienteDto;
import org.gestionComercio.report.ResumenCuentaPdf;
import org.gestionComercio.util.DateUtils;
import org.gestionComercio.entity.Caja;
import org.gestionComercio.entity.Cliente;
import org.gestionComercio.entity.Empresa;
import org.gestionComercio.entity.MovimientoCaja;
import org.gestionComercio.entity.MovimientoCuentaCorriente;
import org.gestionComercio.entity.Rol;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.entity.Venta;
import org.gestionComercio.enums.CondicionIVA;
import org.gestionComercio.enums.EstadoCaja;
import org.gestionComercio.enums.EstadoVenta;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.TipoComprobante;
import org.gestionComercio.enums.TipoDocumento;
import org.gestionComercio.enums.TipoMovimientoCaja;
import org.gestionComercio.enums.TipoMovimientoCuentaCorriente;
import org.gestionComercio.exception.AuthorizationException;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.EntityNotFoundException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.mapper.ClienteMapperImpl;
import org.gestionComercio.mapper.ConfiguracionMapperImpl;
import org.gestionComercio.mapper.EmpresaMapperImpl;
import org.gestionComercio.util.CurrencyUtils;
import org.gestionComercio.repository.MovimientoCajaRepository;
import org.gestionComercio.repository.MovimientoCuentaCorrienteRepository;
import org.gestionComercio.repository.NumeradorComprobanteRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.CuentaCorrienteService;
import org.gestionComercio.support.PostgresTestcontainersConfig;
import org.junit.jupiter.api.AfterEach;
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
import java.util.Map;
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
 * Prueba la cuenta corriente contra un PostgreSQL real (Testcontainers): saldo,
 * historial, pagos imputados a las ventas más viejas, caja y anulaciones.
 *
 * <p>Las ventas en cuenta corriente se cargan directamente (venta pendiente y
 * su movimiento de deuda), para probar los pagos sin pasar por el registro de
 * ventas; venderlas y anularlas se prueba en {@link VentaServiceIntegrationTest}.
 */
@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.show-sql=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({
        PostgresTestcontainersConfig.class,
        CuentaCorrienteServiceImpl.class,
        LibroCuentaCorriente.class,
        ConfiguracionServiceImpl.class,
        ConfiguracionMapperImpl.class,
        ClienteMapperImpl.class,
        EmpresaMapperImpl.class,
        NumeradorComprobanteRepository.class,
        SesionUsuario.class,
        JpaAuditingConfig.class,
        AuditorProvider.class
})
class CuentaCorrienteServiceIntegrationTest {

    private static final AtomicLong SECUENCIA = new AtomicLong(System.currentTimeMillis() % 1_000_000 + 500_000);

    @Autowired
    private CuentaCorrienteService cuentaCorrienteService;

    @Autowired
    private MovimientoCuentaCorrienteRepository movimientoRepository;

    @Autowired
    private MovimientoCajaRepository movimientoCajaRepository;

    @Autowired
    private NumeradorComprobanteRepository numeradorComprobanteRepository;

    @Autowired
    private SesionUsuario sesionUsuario;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate transaccion;

    private String sufijo;

    private Usuario usuario;

    private Long clienteId;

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
            entityManager.persist(empresa);
            entityManager.persist(rol);
            entityManager.persist(u);
            return u;
        });

        clienteId = crearCliente();

        sesionUsuario.iniciarSesion(usuario, EnumSet.allOf(PermisoCodigo.class));
    }

    @AfterEach
    void restaurarConfiguracion() {
        configurar("venta_exige_caja = true");
    }

    // ------------------------------------------------------------------
    // Datos de prueba
    // ------------------------------------------------------------------

    private void configurar(String asignaciones) {
        transaccion.executeWithoutResult(status ->
                entityManager.createNativeQuery("update configuracion set " + asignaciones).executeUpdate());
    }

    private Long crearCliente() {
        return transaccion.execute(status -> {
            Cliente cliente = Cliente.builder()
                    .nombre("Juan").apellido("Gómez")
                    .tipoDocumento(TipoDocumento.DNI).numeroDocumento("3" + sufijo + SECUENCIA.incrementAndGet())
                    .build();
            entityManager.persist(cliente);
            return cliente.getId();
        });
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
            caja.setUsuarioCierre(entityManager.merge(usuario));
        });
    }

    /** Una venta en cuenta corriente pendiente, con su movimiento de deuda. */
    private Long ventaEnCuentaCorriente(Long cliente, String total) {
        return transaccion.execute(status -> {
            Venta venta = Venta.builder()
                    .fecha(LocalDateTime.now())
                    .tipoComprobante(TipoComprobante.TICKET)
                    .numeroComprobante(numeradorComprobanteRepository.siguiente(TipoComprobante.TICKET))
                    .formaPago(FormaPago.CUENTA_CORRIENTE)
                    .estadoVenta(EstadoVenta.PENDIENTE)
                    .cliente(entityManager.find(Cliente.class, cliente))
                    .usuario(entityManager.merge(usuario))
                    .subtotal(new BigDecimal(total))
                    .descuento(BigDecimal.ZERO)
                    .total(new BigDecimal(total))
                    .build();
            entityManager.persist(venta);
            movimientoRepository.save(MovimientoCuentaCorriente.venta(
                    venta, "Venta " + venta.getId(), entityManager.merge(usuario)));
            return venta.getId();
        });
    }

    private EstadoVenta estadoDe(Long ventaId) {
        return transaccion.execute(status -> entityManager.find(Venta.class, ventaId).getEstadoVenta());
    }

    private List<MovimientoCaja> movimientosDeCaja(Long cajaId) {
        return movimientoCajaRepository.findByCajaIdOrderByFechaAscIdAsc(cajaId);
    }

    private MovimientoCuentaCorrienteDto pagar(String importe, FormaPago formaPago) {
        return cuentaCorrienteService.registrarPago(PagoCuentaCorrienteDto.builder()
                .clienteId(clienteId).importe(new BigDecimal(importe)).formaPago(formaPago).build());
    }

    // ------------------------------------------------------------------
    // Saldo e historial
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Sin movimientos el saldo es cero y el historial está vacío")
    void clienteSinMovimientos() {
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("0");
        assertThat(cuentaCorrienteService.historial(clienteId)).isEmpty();
    }

    @Test
    @DisplayName("Un cliente que no existe se informa")
    void clienteInexistente() {
        assertThatThrownBy(() -> cuentaCorrienteService.saldo(-1L)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> cuentaCorrienteService.historial(-1L)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> cuentaCorrienteService.registrarPago(PagoCuentaCorrienteDto.builder()
                .clienteId(-1L).importe(BigDecimal.TEN).formaPago(FormaPago.TRANSFERENCIA).build()))
                .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    @DisplayName("El historial muestra cada movimiento con el saldo que dejó, el estado de la venta y si fue anulado")
    void historialConSaldoAcumulado() {
        configurar("venta_exige_caja = false");
        Long v1 = ventaEnCuentaCorriente(clienteId, "1000");
        Long v2 = ventaEnCuentaCorriente(clienteId, "500");
        MovimientoCuentaCorrienteDto pago = pagar("1200", FormaPago.TRANSFERENCIA);
        cuentaCorrienteService.anularPago(pago.getId(), "Transferencia rechazada");
        pagar("1000", FormaPago.TARJETA_DEBITO);

        List<MovimientoCuentaCorrienteDto> historial = cuentaCorrienteService.historial(clienteId);

        assertThat(historial).extracting(MovimientoCuentaCorrienteDto::getTipo).containsExactly(
                TipoMovimientoCuentaCorriente.VENTA, TipoMovimientoCuentaCorriente.VENTA,
                TipoMovimientoCuentaCorriente.PAGO, TipoMovimientoCuentaCorriente.ANULACION_PAGO,
                TipoMovimientoCuentaCorriente.PAGO);
        assertThat(historial).extracting(MovimientoCuentaCorrienteDto::getSaldo)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("1000"), new BigDecimal("1500"), new BigDecimal("300"),
                        new BigDecimal("1500"), new BigDecimal("500"));
        assertThat(historial).extracting(MovimientoCuentaCorrienteDto::isAnulado)
                .containsExactly(false, false, true, false, false);
        assertThat(historial.get(3).getMovimientoAnuladoId()).isEqualTo(pago.getId());
        assertThat(historial.get(0).getVentaId()).isEqualTo(v1);
        assertThat(historial.get(0).getVentaEstado()).isEqualTo(EstadoVenta.PAGADA);
        assertThat(historial.get(1).getVentaEstado()).isEqualTo(EstadoVenta.PENDIENTE);
        assertThat(historial.get(4).getUsuarioNombreCompleto()).isEqualTo("Ana Pérez");
        assertThat(estadoDe(v2)).isEqualTo(EstadoVenta.PENDIENTE);

        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("500");
    }

    // ------------------------------------------------------------------
    // Pagos
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Un pago parcial cancela primero las ventas más viejas: pasan a pagadas sólo las cubiertas por completo")
    void pagoParcialImputaALasMasViejas() {
        configurar("venta_exige_caja = false");
        Long v1 = ventaEnCuentaCorriente(clienteId, "1000");
        Long v2 = ventaEnCuentaCorriente(clienteId, "500");
        Long v3 = ventaEnCuentaCorriente(clienteId, "300");

        MovimientoCuentaCorrienteDto pago = pagar("1200", FormaPago.TRANSFERENCIA);

        assertThat(pago.getTipo()).isEqualTo(TipoMovimientoCuentaCorriente.PAGO);
        assertThat(pago.getImporte()).isEqualByComparingTo("-1200");
        assertThat(pago.getFormaPago()).isEqualTo(FormaPago.TRANSFERENCIA);
        assertThat(pago.getDescripcion()).isEqualTo("Pago (Transferencia)");
        assertThat(pago.getCajaId()).isNull();

        assertThat(estadoDe(v1)).isEqualTo(EstadoVenta.PAGADA);
        assertThat(estadoDe(v2)).isEqualTo(EstadoVenta.PENDIENTE);
        assertThat(estadoDe(v3)).isEqualTo(EstadoVenta.PENDIENTE);
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("600");

        // El segundo pago completa la segunda venta (le faltaban 300) y deja 100 a cuenta de la tercera.
        pagar("400", FormaPago.MERCADO_PAGO);

        assertThat(estadoDe(v2)).isEqualTo(EstadoVenta.PAGADA);
        assertThat(estadoDe(v3)).isEqualTo(EstadoVenta.PENDIENTE);
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("200");
    }

    @Test
    @DisplayName("Lo que sobra queda como saldo a favor y cubre las próximas deudas")
    void saldoAFavor() {
        configurar("venta_exige_caja = false");
        Long v1 = ventaEnCuentaCorriente(clienteId, "1000");

        pagar("1500", FormaPago.TARJETA_CREDITO);

        assertThat(estadoDe(v1)).isEqualTo(EstadoVenta.PAGADA);
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("-500");

        // Un pago sin deuda también queda a favor.
        pagar("100", FormaPago.TRANSFERENCIA);
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("-600");

        // La próxima venta se imputa con el saldo a favor al registrar el siguiente pago.
        Long v2 = ventaEnCuentaCorriente(clienteId, "400");
        pagar("0.01", FormaPago.TRANSFERENCIA);

        assertThat(estadoDe(v2)).isEqualTo(EstadoVenta.PAGADA);
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("-200.01");
    }

    @Test
    @DisplayName("Un pago en efectivo ingresa a la caja abierta del usuario como Cobro; los otros medios no mueven caja")
    void pagoEnEfectivoMueveCaja() {
        Long cajaId = abrirCaja("1000.00");
        ventaEnCuentaCorriente(clienteId, "800");

        MovimientoCuentaCorrienteDto efectivo = pagar("500", FormaPago.EFECTIVO);
        pagar("300", FormaPago.TARJETA_DEBITO);

        assertThat(efectivo.getCajaId()).isEqualTo(cajaId);

        List<MovimientoCaja> movimientos = movimientosDeCaja(cajaId);
        assertThat(movimientos).singleElement().satisfies(m -> {
            assertThat(m.getTipo()).isEqualTo(TipoMovimientoCaja.COBRO);
            assertThat(m.getImporte()).isEqualByComparingTo("500");
            assertThat(m.getDescripcion()).isEqualTo("Cobro de cuenta corriente: Gómez, Juan");
        });
    }

    @Test
    @DisplayName("Sin caja abierta, el pago en efectivo se rechaza si la configuración la exige y si no, no mueve caja")
    void pagoEnEfectivoSinCaja() {
        long movimientosAntes = movimientoCajaRepository.count();

        assertThatThrownBy(() -> pagar("500", FormaPago.EFECTIVO))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("caja abierta");
        assertThat(cuentaCorrienteService.historial(clienteId)).isEmpty();

        // Los otros medios no necesitan caja.
        pagar("100", FormaPago.TRANSFERENCIA);

        configurar("venta_exige_caja = false");
        MovimientoCuentaCorrienteDto pago = pagar("500", FormaPago.EFECTIVO);

        assertThat(pago.getCajaId()).isNull();
        assertThat(movimientoCajaRepository.count()).isEqualTo(movimientosAntes);
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("-600");
    }

    @Test
    @DisplayName("El pago se valida: importe positivo con hasta dos decimales, forma de pago distinta de cuenta corriente")
    void validacionesDelPago() {
        configurar("venta_exige_caja = false");

        assertThatThrownBy(() -> cuentaCorrienteService.registrarPago(null))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> cuentaCorrienteService.registrarPago(PagoCuentaCorrienteDto.builder()
                .importe(BigDecimal.TEN).formaPago(FormaPago.EFECTIVO).build()))
                .isInstanceOf(BusinessException.class).hasMessage("Debe indicar el cliente.");
        assertThatThrownBy(() -> pagar("0", FormaPago.EFECTIVO))
                .isInstanceOf(BusinessException.class).hasMessageContaining("mayor que cero");
        assertThatThrownBy(() -> pagar("-5", FormaPago.EFECTIVO))
                .isInstanceOf(BusinessException.class).hasMessageContaining("mayor que cero");
        assertThatThrownBy(() -> pagar("10.001", FormaPago.EFECTIVO))
                .isInstanceOf(BusinessException.class).hasMessageContaining("2 decimales");
        assertThatThrownBy(() -> pagar("10", null))
                .isInstanceOf(BusinessException.class).hasMessage("Debe indicar la forma de pago.");
        assertThatThrownBy(() -> pagar("10", FormaPago.CREDITO_DEVOLUCION))
                .isInstanceOf(BusinessException.class).hasMessageContaining("crédito de una devolución");
        assertThatThrownBy(() -> pagar("10", FormaPago.CUENTA_CORRIENTE))
                .isInstanceOf(BusinessException.class).hasMessageContaining("cuenta corriente");

        assertThat(cuentaCorrienteService.historial(clienteId)).isEmpty();
    }

    @Test
    @DisplayName("La observación se agrega a la descripción del pago")
    void observacionEnLaDescripcion() {
        MovimientoCuentaCorrienteDto pago = cuentaCorrienteService.registrarPago(PagoCuentaCorrienteDto.builder()
                .clienteId(clienteId).importe(BigDecimal.TEN).formaPago(FormaPago.MERCADO_PAGO)
                .observacion("  operación 1234  ").build());

        assertThat(pago.getDescripcion()).isEqualTo("Pago (Mercado Pago): operación 1234");
    }

    // ------------------------------------------------------------------
    // Anulación de pagos
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Anular un pago en efectivo devuelve el efectivo de su caja, vuelve a sumar la deuda y deja pendiente la venta")
    void anularPagoEnEfectivo() {
        Long cajaId = abrirCaja("0.00");
        Long v1 = ventaEnCuentaCorriente(clienteId, "1000");
        MovimientoCuentaCorrienteDto pago = pagar("1000", FormaPago.EFECTIVO);
        assertThat(estadoDe(v1)).isEqualTo(EstadoVenta.PAGADA);

        MovimientoCuentaCorrienteDto anulacion = cuentaCorrienteService.anularPago(pago.getId(), "  Billete falso  ");

        assertThat(anulacion.getTipo()).isEqualTo(TipoMovimientoCuentaCorriente.ANULACION_PAGO);
        assertThat(anulacion.getImporte()).isEqualByComparingTo("1000");
        assertThat(anulacion.getMovimientoAnuladoId()).isEqualTo(pago.getId());
        assertThat(anulacion.getDescripcion()).isEqualTo("Anulación de Pago (Efectivo): Billete falso");

        assertThat(estadoDe(v1)).isEqualTo(EstadoVenta.PENDIENTE);
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("1000");

        assertThat(movimientosDeCaja(cajaId)).extracting(MovimientoCaja::getTipo)
                .containsExactly(TipoMovimientoCaja.COBRO, TipoMovimientoCaja.ANULACION_COBRO);
        assertThat(movimientosDeCaja(cajaId).get(1).getImporte()).isEqualByComparingTo("1000");
    }

    @Test
    @DisplayName("Si la caja del pago se cerró, el efectivo se devuelve de la caja abierta de quien anula; sin caja no se anula")
    void anularPagoConCajaCerrada() {
        Long cajaDelPago = abrirCaja("0.00");
        MovimientoCuentaCorrienteDto pago = pagar("300", FormaPago.EFECTIVO);
        cerrarCaja(cajaDelPago);

        assertThatThrownBy(() -> cuentaCorrienteService.anularPago(pago.getId(), "Error"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("caja ya está cerrada");
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("-300");

        Long otraCaja = abrirCaja("500.00");
        cuentaCorrienteService.anularPago(pago.getId(), "Error");

        assertThat(movimientosDeCaja(otraCaja)).singleElement()
                .satisfies(m -> assertThat(m.getTipo()).isEqualTo(TipoMovimientoCaja.ANULACION_COBRO));
        assertThat(movimientosDeCaja(cajaDelPago)).hasSize(1);
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("No se anula un pago en efectivo si el efectivo de la caja no alcanza")
    void anularPagoSinEfectivoSuficiente() {
        Long cajaId = abrirCaja("0.00");
        MovimientoCuentaCorrienteDto pago = pagar("300", FormaPago.EFECTIVO);
        transaccion.executeWithoutResult(status -> movimientoCajaRepository.save(MovimientoCaja.builder()
                .fecha(LocalDateTime.now()).tipo(TipoMovimientoCaja.RETIRO).descripcion("Retiro")
                .importe(new BigDecimal("200")).caja(entityManager.find(Caja.class, cajaId))
                .usuario(entityManager.merge(usuario)).build()));

        assertThatThrownBy(() -> cuentaCorrienteService.anularPago(pago.getId(), "Error"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("No hay efectivo suficiente");
        assertThat(cuentaCorrienteService.historial(clienteId)).hasSize(1);
    }

    @Test
    @DisplayName("Un pago que no fue en efectivo se anula sin mover caja")
    void anularPagoSinCaja() {
        Long cajaId = abrirCaja("0.00");
        MovimientoCuentaCorrienteDto pago = pagar("300", FormaPago.TRANSFERENCIA);

        cuentaCorrienteService.anularPago(pago.getId(), "Transferencia rechazada");

        assertThat(movimientosDeCaja(cajaId)).isEmpty();
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Sólo se anulan pagos, una sola vez y con motivo")
    void validacionesDeLaAnulacion() {
        configurar("venta_exige_caja = false");
        ventaEnCuentaCorriente(clienteId, "1000");
        MovimientoCuentaCorrienteDto pago = pagar("300", FormaPago.TRANSFERENCIA);
        Long movimientoVenta = cuentaCorrienteService.historial(clienteId).get(0).getId();

        assertThatThrownBy(() -> cuentaCorrienteService.anularPago(pago.getId(), "  "))
                .isInstanceOf(BusinessException.class).hasMessageContaining("motivo");
        assertThatThrownBy(() -> cuentaCorrienteService.anularPago(pago.getId(), "x".repeat(256)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("255");
        assertThatThrownBy(() -> cuentaCorrienteService.anularPago(null, "Error"))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> cuentaCorrienteService.anularPago(-1L, "Error"))
                .isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> cuentaCorrienteService.anularPago(movimientoVenta, "Error"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Sólo se pueden anular pagos");

        MovimientoCuentaCorrienteDto anulacion = cuentaCorrienteService.anularPago(pago.getId(), "Error");

        assertThatThrownBy(() -> cuentaCorrienteService.anularPago(pago.getId(), "Otra vez"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("ya está anulado");
        assertThatThrownBy(() -> cuentaCorrienteService.anularPago(anulacion.getId(), "Error"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Sólo se pueden anular pagos");

        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("1000");
    }

    @Test
    @DisplayName("Dos anulaciones del mismo pago a la vez: una se registra y la otra se rechaza")
    void anulacionesSimultaneas() throws Exception {
        configurar("venta_exige_caja = false");
        MovimientoCuentaCorrienteDto pago = pagar("300", FormaPago.TRANSFERENCIA);

        CountDownLatch largada = new CountDownLatch(1);
        Callable<Boolean> anular = () -> {
            sesionUsuario.iniciarSesion(usuario, EnumSet.allOf(PermisoCodigo.class));
            largada.await();
            try {
                cuentaCorrienteService.anularPago(pago.getId(), "Error");
                return true;
            } catch (BusinessException e) {
                return false;
            }
        };

        ExecutorService ejecutor = Executors.newFixedThreadPool(2);
        try {
            List<Future<Boolean>> resultados = new ArrayList<>();
            resultados.add(ejecutor.submit(anular));
            resultados.add(ejecutor.submit(anular));
            largada.countDown();

            int exitosas = 0;
            for (Future<Boolean> resultado : resultados) {
                if (resultado.get(30, TimeUnit.SECONDS)) {
                    exitosas++;
                }
            }

            assertThat(exitosas).isEqualTo(1);
        } finally {
            ejecutor.shutdownNow();
        }

        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("0");
    }

    // ------------------------------------------------------------------
    // Saldos, clientes y comprobante del pago (pantalla de cuenta corriente)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Los saldos de todos los clientes salen juntos; los clientes sin movimientos no aparecen")
    void saldosDeTodosLosClientes() {
        configurar("venta_exige_caja = false");
        ventaEnCuentaCorriente(clienteId, "1000");
        pagar("400", FormaPago.TRANSFERENCIA);

        Long aFavor = crearCliente();
        cuentaCorrienteService.registrarPago(PagoCuentaCorrienteDto.builder()
                .clienteId(aFavor).importe(new BigDecimal("250")).formaPago(FormaPago.EFECTIVO).build());

        Long sinMovimientos = crearCliente();

        Map<Long, BigDecimal> saldos = cuentaCorrienteService.saldos();

        assertThat(saldos.get(clienteId)).isEqualByComparingTo("600");
        assertThat(saldos.get(aFavor)).isEqualByComparingTo("-250");
        assertThat(saldos).doesNotContainKey(sinMovimientos);
    }

    @Test
    @DisplayName("Para elegir la cuenta se listan también los clientes dados de baja")
    void clientesIncluyeDadosDeBaja() {
        Long dadoDeBaja = crearCliente();
        transaccion.executeWithoutResult(status ->
                entityManager.find(Cliente.class, dadoDeBaja).setEstadoRegistro(EstadoRegistro.INACTIVO));

        assertThat(cuentaCorrienteService.listarClientes()).extracting(ClienteDto::getId)
                .contains(clienteId, dadoDeBaja);
    }

    @Test
    @DisplayName("El comprobante del pago muestra el importe y el saldo antes y después; anulado, sale marcado")
    void comprobanteDelPago() throws Exception {
        configurar("venta_exige_caja = false");
        ventaEnCuentaCorriente(clienteId, "1500");
        MovimientoCuentaCorrienteDto pago = pagar("1200", FormaPago.TRANSFERENCIA);
        ventaEnCuentaCorriente(clienteId, "100");

        String texto = texto(cuentaCorrienteService.generarComprobantePago(pago.getId()));

        assertThat(texto)
                .contains("RECIBO DE PAGO")
                .contains("Gómez")
                .contains("Forma de pago: Transferencia")
                .contains("Saldo anterior " + CurrencyUtils.format(new BigDecimal("1500")))
                .contains(CurrencyUtils.format(new BigDecimal("1200")))
                // El saldo que dejó el pago, no el de hoy (después hubo otra venta).
                .contains("Saldo después del pago " + CurrencyUtils.format(new BigDecimal("300")))
                .doesNotContain("ANULADO");

        cuentaCorrienteService.anularPago(pago.getId(), "Se cargó dos veces");

        assertThat(texto(cuentaCorrienteService.generarComprobantePago(pago.getId())))
                .contains("ANULADO")
                .contains("Se cargó dos veces");
    }

    @Test
    @DisplayName("Sólo los pagos tienen comprobante")
    void comprobanteSoloDePagos() {
        configurar("venta_exige_caja = false");
        ventaEnCuentaCorriente(clienteId, "1000");
        Long venta = cuentaCorrienteService.historial(clienteId).get(0).getId();

        assertThatThrownBy(() -> cuentaCorrienteService.generarComprobantePago(venta))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> cuentaCorrienteService.generarComprobantePago(-1L))
                .isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> cuentaCorrienteService.generarComprobantePago(null))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("Saldos, clientes y comprobante requieren poder ver la cuenta (el comprobante, también quien cobra)")
    void permisosDeLaPantalla() {
        configurar("venta_exige_caja = false");
        MovimientoCuentaCorrienteDto pago = pagar("300", FormaPago.TRANSFERENCIA);

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.CLIENTE_VER));

        assertThatThrownBy(() -> cuentaCorrienteService.saldos()).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> cuentaCorrienteService.listarClientes()).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> cuentaCorrienteService.generarComprobantePago(pago.getId()))
                .isInstanceOf(AuthorizationException.class);

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.CUENTA_CORRIENTE_REGISTRAR_PAGO));
        assertThat(cuentaCorrienteService.generarComprobantePago(pago.getId())).isNotEmpty();

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.CUENTA_CORRIENTE_VER));
        assertThat(cuentaCorrienteService.saldos()).containsKey(clienteId);
        assertThat(cuentaCorrienteService.listarClientes()).isNotEmpty();
        assertThat(cuentaCorrienteService.generarComprobantePago(pago.getId())).isNotEmpty();
    }

    // ------------------------------------------------------------------
    // Resumen de cuenta (COM63)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("El resumen hasta hoy termina con el mismo saldo que la pantalla, con todos los movimientos")
    void resumenCoincideConElSaldo() throws Exception {
        configurar("venta_exige_caja = false");
        ventaEnCuentaCorriente(clienteId, "1500.00");
        ventaEnCuentaCorriente(clienteId, "800.00");
        pagar("1000", FormaPago.TRANSFERENCIA);

        LocalDate hoy = LocalDate.now();
        ResumenCuentaCorrienteDto resumen = cuentaCorrienteService.resumen(clienteId, hoy, hoy);

        assertThat(resumen.saldoFinal()).isEqualByComparingTo(cuentaCorrienteService.saldo(clienteId));
        assertThat(resumen.saldoFinal()).isEqualByComparingTo("1300.00");
        assertThat(resumen.saldoAnterior()).isEqualByComparingTo("0");
        assertThat(resumen.movimientos()).hasSize(3);
        assertThat(resumen.totalDebe()).isEqualByComparingTo("2300.00");
        assertThat(resumen.totalHaber()).isEqualByComparingTo("1000.00");
        assertThat(resumen.cliente().getId()).isEqualTo(clienteId);

        // Sin fechas: desde el primer movimiento hasta hoy.
        ResumenCuentaCorrienteDto completo = cuentaCorrienteService.resumen(clienteId, null, null);
        assertThat(completo.hasta()).isEqualTo(hoy);
        assertThat(completo.movimientos()).hasSize(3);
        assertThat(completo.saldoFinal()).isEqualByComparingTo("1300.00");

        String texto = texto(cuentaCorrienteService.generarResumenPdf(clienteId, hoy, hoy));
        assertThat(texto).contains(ResumenCuentaPdf.TITULO)
                .contains("Saldo a pagar al " + DateUtils.format(hoy) + ": "
                        + CurrencyUtils.format(new BigDecimal("1300.00")));
    }

    @Test
    @DisplayName("Un período posterior a los movimientos arranca y termina con el saldo de entonces; uno anterior, en cero")
    void resumenFueraDelPeriodo() {
        configurar("venta_exige_caja = false");
        ventaEnCuentaCorriente(clienteId, "1500.00");

        LocalDate manana = LocalDate.now().plusDays(1);
        ResumenCuentaCorrienteDto despues = cuentaCorrienteService.resumen(clienteId, manana, manana.plusDays(5));
        assertThat(despues.movimientos()).isEmpty();
        assertThat(despues.saldoAnterior()).isEqualByComparingTo("1500.00");
        assertThat(despues.saldoFinal()).isEqualByComparingTo("1500.00");

        LocalDate ayer = LocalDate.now().minusDays(1);
        ResumenCuentaCorrienteDto antes = cuentaCorrienteService.resumen(clienteId, null, ayer);
        assertThat(antes.movimientos()).isEmpty();
        assertThat(antes.saldoFinal()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("El resumen rechaza un período al revés, un cliente inexistente y exige poder ver la cuenta")
    void resumenValidaciones() {
        LocalDate hoy = LocalDate.now();

        assertThatThrownBy(() -> cuentaCorrienteService.resumen(clienteId, hoy, hoy.minusDays(1)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("posterior");
        assertThatThrownBy(() -> cuentaCorrienteService.resumen(-1L, null, null))
                .isInstanceOf(EntityNotFoundException.class);

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.CUENTA_CORRIENTE_REGISTRAR_PAGO));
        assertThatThrownBy(() -> cuentaCorrienteService.resumen(clienteId, null, null))
                .isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> cuentaCorrienteService.generarResumenPdf(clienteId, null, null))
                .isInstanceOf(AuthorizationException.class);
    }

    // ------------------------------------------------------------------
    // Actualización de deudas: recargo (COM64)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("La vista previa calcula el recargo sobre lo que debe sin registrar nada")
    void vistaPreviaDelRecargo() {
        ventaEnCuentaCorriente(clienteId, "1500.00");

        RecargoCuentaCorrienteDto recargo = cuentaCorrienteService.previsualizarRecargo(clienteId, new BigDecimal("5"));

        assertThat(recargo.saldo()).isEqualByComparingTo("1500.00");
        assertThat(recargo.importe()).isEqualByComparingTo("75.00");
        assertThat(recargo.saldoDespues()).isEqualByComparingTo("1575.00");
        assertThat(cuentaCorrienteService.historial(clienteId)).hasSize(1);
    }

    @Test
    @DisplayName("El recargo queda como un movimiento propio que suma deuda, sin mover caja")
    void recargoSumaDeudaSinMoverCaja() {
        Long cajaId = abrirCaja("1000.00");
        ventaEnCuentaCorriente(clienteId, "1500.00");

        MovimientoCuentaCorrienteDto recargo = cuentaCorrienteService.aplicarRecargo(
                clienteId, new BigDecimal("5"), "  Actualización de diciembre  ");

        assertThat(recargo.getTipo()).isEqualTo(TipoMovimientoCuentaCorriente.RECARGO);
        assertThat(recargo.getImporte()).isEqualByComparingTo("75.00");
        assertThat(recargo.getSaldo()).isEqualByComparingTo("1575.00");
        assertThat(recargo.getFormaPago()).isNull();
        assertThat(recargo.getCajaId()).isNull();
        assertThat(recargo.getUsuarioId()).isEqualTo(usuario.getId());
        assertThat(recargo.getDescripcion()).isEqualTo("Recargo del 5 % sobre "
                + CurrencyUtils.format(new BigDecimal("1500.00")) + ": Actualización de diciembre");

        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("1575.00");
        assertThat(cuentaCorrienteService.historial(clienteId)).last()
                .satisfies(m -> assertThat(m.getTipo()).isEqualTo(TipoMovimientoCuentaCorriente.RECARGO));
        assertThat(movimientosDeCaja(cajaId)).isEmpty();
    }

    @Test
    @DisplayName("El recargo se redondea a centavos y admite porcentajes con decimales")
    void recargoRedondeado() {
        ventaEnCuentaCorriente(clienteId, "333.33");

        assertThat(cuentaCorrienteService.previsualizarRecargo(clienteId, new BigDecimal("3.33")).importe())
                .isEqualByComparingTo("11.10");
        assertThat(cuentaCorrienteService.aplicarRecargo(clienteId, new BigDecimal("2.5"), null).getDescripcion())
                .isEqualTo("Recargo del 2,5 % sobre " + CurrencyUtils.format(new BigDecimal("333.33")));
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("341.66");
    }

    @Test
    @DisplayName("Los pagos cubren primero la venta y después el recargo, que es más nuevo")
    void pagoCubreVentaYRecargo() {
        configurar("venta_exige_caja = false");
        Long venta = ventaEnCuentaCorriente(clienteId, "1000.00");
        cuentaCorrienteService.aplicarRecargo(clienteId, new BigDecimal("10"), null);

        pagar("1000", FormaPago.TRANSFERENCIA);

        assertThat(estadoDe(venta)).isEqualTo(EstadoVenta.PAGADA);
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName("Sin deuda, con saldo a favor o con un porcentaje inválido no se aplica recargo; tampoco se anula")
    void recargoValidaciones() {
        configurar("venta_exige_caja = false");

        assertThatThrownBy(() -> cuentaCorrienteService.aplicarRecargo(clienteId, BigDecimal.TEN, null))
                .isInstanceOf(BusinessException.class).hasMessageContaining("no debe nada");

        pagar("100", FormaPago.TRANSFERENCIA);
        assertThatThrownBy(() -> cuentaCorrienteService.previsualizarRecargo(clienteId, BigDecimal.TEN))
                .isInstanceOf(BusinessException.class).hasMessageContaining("no debe nada");

        ventaEnCuentaCorriente(clienteId, "1000.00");
        for (String invalido : List.of("0", "-5", "100.01", "1.234")) {
            assertThatThrownBy(() -> cuentaCorrienteService.aplicarRecargo(
                    clienteId, new BigDecimal(invalido), null)).isInstanceOf(BusinessException.class);
        }
        assertThatThrownBy(() -> cuentaCorrienteService.aplicarRecargo(clienteId, null, null))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> cuentaCorrienteService.aplicarRecargo(-1L, BigDecimal.TEN, null))
                .isInstanceOf(EntityNotFoundException.class);

        MovimientoCuentaCorrienteDto recargo = cuentaCorrienteService.aplicarRecargo(clienteId, BigDecimal.TEN, null);
        assertThatThrownBy(() -> cuentaCorrienteService.anularPago(recargo.getId(), "Error"))
                .isInstanceOf(BusinessException.class);
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("990.00");
    }

    @Test
    @DisplayName("Aplicar o previsualizar un recargo requiere su permiso")
    void recargoRequierePermiso() {
        ventaEnCuentaCorriente(clienteId, "1000.00");
        EnumSet<PermisoCodigo> sinRecargo = EnumSet.allOf(PermisoCodigo.class);
        sinRecargo.remove(PermisoCodigo.CUENTA_CORRIENTE_RECARGO);
        sesionUsuario.iniciarSesion(usuario, sinRecargo);

        assertThatThrownBy(() -> cuentaCorrienteService.previsualizarRecargo(clienteId, BigDecimal.TEN))
                .isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> cuentaCorrienteService.aplicarRecargo(clienteId, BigDecimal.TEN, null))
                .isInstanceOf(AuthorizationException.class);
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("1000.00");
    }

    private static String texto(byte[] pdf) throws Exception {
        try (PDDocument documento = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(documento);
        }
    }

    // ------------------------------------------------------------------
    // Permisos
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Los permisos se validan en el servicio: ver, registrar pagos y anular pagos por separado")
    void permisos() {
        configurar("venta_exige_caja = false");
        MovimientoCuentaCorrienteDto pago = pagar("300", FormaPago.TRANSFERENCIA);

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.CUENTA_CORRIENTE_VER));

        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("-300");
        assertThat(cuentaCorrienteService.historial(clienteId)).hasSize(1);
        assertThatThrownBy(() -> pagar("10", FormaPago.TRANSFERENCIA)).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> cuentaCorrienteService.anularPago(pago.getId(), "Error"))
                .isInstanceOf(AuthorizationException.class);

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.CUENTA_CORRIENTE_REGISTRAR_PAGO));

        assertThatThrownBy(() -> cuentaCorrienteService.saldo(clienteId)).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> cuentaCorrienteService.historial(clienteId))
                .isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> cuentaCorrienteService.anularPago(pago.getId(), "Error"))
                .isInstanceOf(AuthorizationException.class);
        pagar("10", FormaPago.TRANSFERENCIA);

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.CUENTA_CORRIENTE_ANULAR_PAGO));

        assertThatThrownBy(() -> pagar("10", FormaPago.TRANSFERENCIA)).isInstanceOf(AuthorizationException.class);
        cuentaCorrienteService.anularPago(pago.getId(), "Error");

        sesionUsuario.iniciarSesion(usuario, EnumSet.allOf(PermisoCodigo.class));
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("-10");
    }

}
