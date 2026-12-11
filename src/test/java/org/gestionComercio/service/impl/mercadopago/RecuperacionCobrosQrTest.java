package org.gestionComercio.service.impl.mercadopago;

import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.CobroQrService;
import org.gestionComercio.service.impl.mercadopago.RecuperacionCobrosQr.Resumen;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Recuperación de cobros con QR sin resolver: cuándo consulta y qué avisa. */
class RecuperacionCobrosQrTest {

    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 12, 11, 12, 0);

    private final CobroQrService cobros = mock(CobroQrService.class);
    private final ConfiguracionMercadoPagoVigente mercadoPago = mock(ConfiguracionMercadoPagoVigente.class);
    private final SeguimientoCobroQr seguimiento = mock(SeguimientoCobroQr.class);
    private final SesionUsuario sesion = new SesionUsuario();

    private RecuperacionCobrosQr recuperacion;

    @BeforeEach
    void setUp() {
        sesion.iniciarSesion(Usuario.builder().nombre("Ana").build(), EnumSet.of(PermisoCodigo.VENTA_CREAR));
        when(mercadoPago.moduloHabilitado()).thenReturn(true);
        when(seguimiento.cobrosEnSeguimiento()).thenReturn(Set.of());
        recuperacion = new RecuperacionCobrosQr(cobros, seguimiento, mercadoPago, sesion, Duration.ofHours(1));
    }

    @AfterEach
    void tearDown() {
        recuperacion.cerrar();
    }

    private static CobroQrDto cobro(long id, EstadoCobroQr estado, Long ventaId, LocalDateTime acreditado,
                                    LocalDateTime vencimiento) {
        return CobroQrDto.builder()
                .id(id).referencia("GC-" + id).estado(estado).ventaId(ventaId)
                .importe(new BigDecimal("1000.00"))
                .fechaAcreditacion(acreditado)
                .vencimiento(vencimiento)
                .build();
    }

    @Test
    @DisplayName("cuenta los pagados sin venta, salvo los recién acreditados y los que sigue esta PC")
    void pagadosSinVenta() {
        List<CobroQrDto> sinResolver = List.of(
                cobro(1, EstadoCobroQr.ACREDITADO, null, AHORA.minusMinutes(10), AHORA.minusMinutes(5)),
                cobro(2, EstadoCobroQr.ACREDITADO, null, AHORA.minusMinutes(10), AHORA.minusMinutes(5)),
                // Su punto de venta lo está registrando.
                cobro(3, EstadoCobroQr.ACREDITADO, null, AHORA.minusSeconds(10), AHORA.plusMinutes(5)),
                cobro(4, EstadoCobroQr.ACREDITADO, null, AHORA.minusMinutes(10), AHORA.minusMinutes(5)));

        Resumen resumen = Resumen.de(sinResolver, Set.of(4L), AHORA);

        assertThat(resumen.pagadosSinVenta()).isEqualTo(2);
        assertThat(resumen.importePagado()).isEqualByComparingTo("2000");
        assertThat(resumen.sinConfirmar()).isZero();
    }

    @Test
    @DisplayName("sin confirmar sólo cuenta los vencidos; los que están en plazo o reembolsándose no se avisan")
    void sinConfirmar() {
        List<CobroQrDto> sinResolver = List.of(
                cobro(1, EstadoCobroQr.ESPERANDO_PAGO, null, null, AHORA.plusMinutes(5)),
                cobro(2, EstadoCobroQr.ESPERANDO_PAGO, null, null, AHORA.minusMinutes(30)),
                cobro(3, EstadoCobroQr.RESULTADO_DESCONOCIDO, null, null, AHORA.minusMinutes(30)),
                cobro(4, EstadoCobroQr.REEMBOLSO_EN_PROCESO, null, AHORA.minusHours(1), AHORA.minusMinutes(30)));

        Resumen resumen = Resumen.de(sinResolver, Set.of(), AHORA);

        assertThat(resumen.sinConfirmar()).isEqualTo(2);
        assertThat(resumen.pagadosSinVenta()).isZero();
        assertThat(resumen.hayAvisos()).isTrue();
        assertThat(Resumen.VACIO.hayAvisos()).isFalse();
    }

    @Test
    @DisplayName("una venta anulada sin reembolsar se avisa aparte: ni pagada sin venta ni sin confirmar")
    void reembolsosPendientes() {
        CobroQrDto sinReembolsar = cobro(1, EstadoCobroQr.ACREDITADO, 10L, AHORA.minusHours(1), AHORA.minusMinutes(30));
        sinReembolsar.setVentaAnulada(true);
        CobroQrDto reembolsando = cobro(2, EstadoCobroQr.REEMBOLSO_EN_PROCESO, 11L, AHORA.minusHours(1),
                AHORA.minusMinutes(30));
        reembolsando.setVentaAnulada(true);

        Resumen resumen = Resumen.de(List.of(sinReembolsar, reembolsando), Set.of(), AHORA);

        assertThat(resumen.reembolsosPendientes()).isEqualTo(1);
        assertThat(resumen.pagadosSinVenta()).isZero();
        assertThat(resumen.sinConfirmar()).isZero();
        assertThat(resumen.hayAvisos()).isTrue();
    }

    @Test
    @DisplayName("al iniciar consulta enseguida, sin los cobros que sigue esta PC, y avisa el resumen")
    void consultaAlIniciar() throws InterruptedException {
        CobroQrDto pagado = cobro(1, EstadoCobroQr.ACREDITADO, null, LocalDateTime.now().minusHours(1),
                LocalDateTime.now().minusMinutes(50));
        when(seguimiento.cobrosEnSeguimiento()).thenReturn(Set.of(9L));
        when(cobros.actualizarPendientes(Set.of(9L))).thenReturn(List.of(pagado));

        LinkedBlockingQueue<Resumen> avisos = new LinkedBlockingQueue<>();
        recuperacion.iniciar(avisos::add);

        Resumen resumen = avisos.poll(5, TimeUnit.SECONDS);
        assertThat(resumen).isNotNull();
        assertThat(resumen.pagadosSinVenta()).isEqualTo(1);
        assertThat(recuperacion.ultimo()).isEqualTo(resumen);
    }

    @Test
    @DisplayName("sin sesión, sin permiso o sin el módulo no consulta a Mercado Pago")
    void sinPermisoNoConsulta() throws InterruptedException {
        sesion.iniciarSesion(Usuario.builder().nombre("Luis").build(), EnumSet.of(PermisoCodigo.VENTA_VER));

        CountDownLatch avisado = new CountDownLatch(1);
        recuperacion.iniciar(resumen -> avisado.countDown());

        assertThat(avisado.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(recuperacion.ultimo()).isEqualTo(Resumen.VACIO);
        verify(cobros, never()).actualizarPendientes(any());
    }

    @Test
    @DisplayName("un error al consultar no corta la recuperación ni avisa")
    void errorNoCorta() {
        when(cobros.actualizarPendientes(any())).thenThrow(new IllegalStateException("sin base"));

        recuperacion.recuperar();

        assertThat(recuperacion.ultimo()).isEqualTo(Resumen.VACIO);
    }

}
