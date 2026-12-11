package org.gestionComercio.controller.mercadopago;

import org.gestionComercio.controller.mercadopago.CobroQrFormato.Situacion;
import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.enums.EstadoCobroQr;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/** Situación y acciones de un cobro con QR sin resolver. */
class CobroQrFormatoTest {

    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 12, 11, 12, 0);

    private static CobroQrDto cobro(EstadoCobroQr estado, Long ventaId, LocalDateTime vencimiento) {
        return CobroQrDto.builder().id(1L).estado(estado).ventaId(ventaId).vencimiento(vencimiento).build();
    }

    @Test
    @DisplayName("un cobro acreditado sin venta se puede registrar o reembolsar, y nada más")
    void pagadoSinVenta() {
        CobroQrDto cobro = cobro(EstadoCobroQr.ACREDITADO, null, AHORA.minusMinutes(5));

        assertThat(CobroQrFormato.situacion(cobro, AHORA)).isEqualTo(Situacion.PAGADO_SIN_VENTA);
        assertThat(CobroQrFormato.puedeRegistrarVenta(cobro)).isTrue();
        assertThat(CobroQrFormato.puedeReembolsar(cobro)).isTrue();
        assertThat(CobroQrFormato.puedeCancelar(cobro)).isFalse();
        assertThat(CobroQrFormato.puedeConsultar(cobro)).isFalse();
        assertThat(CobroQrFormato.puedeDescartar(cobro, AHORA)).isFalse();
    }

    @Test
    @DisplayName("con venta registrada está resuelto: no se registra ni se reembolsa desde acá")
    void conVenta() {
        CobroQrDto cobro = cobro(EstadoCobroQr.ACREDITADO, 10L, AHORA.minusMinutes(5));

        assertThat(CobroQrFormato.situacion(cobro, AHORA)).isEqualTo(Situacion.RESUELTO);
        assertThat(CobroQrFormato.puedeRegistrarVenta(cobro)).isFalse();
        assertThat(CobroQrFormato.puedeReembolsar(cobro)).isFalse();
    }

    @Test
    @DisplayName("esperando el pago se consulta o se cancela; pasado el vencimiento y el margen, está vencido sin confirmar")
    void esperandoPago() {
        CobroQrDto enPlazo = cobro(EstadoCobroQr.ESPERANDO_PAGO, null, AHORA.plusMinutes(3));
        CobroQrDto vencido = cobro(EstadoCobroQr.ESPERANDO_PAGO, null, AHORA.minusMinutes(10));

        assertThat(CobroQrFormato.situacion(enPlazo, AHORA)).isEqualTo(Situacion.ESPERANDO_PAGO);
        assertThat(CobroQrFormato.situacion(vencido, AHORA)).isEqualTo(Situacion.VENCIDO_SIN_CONFIRMAR);
        assertThat(CobroQrFormato.puedeConsultar(enPlazo)).isTrue();
        assertThat(CobroQrFormato.puedeCancelar(enPlazo)).isTrue();
        assertThat(CobroQrFormato.puedeDescartar(vencido, AHORA)).isFalse();
        assertThat(CobroQrFormato.puedeReembolsar(enPlazo)).isFalse();
    }

    @Test
    @DisplayName("el que no se sabe si se creó se consulta, y se descarta recién vencido")
    void creacionSinConfirmar() {
        CobroQrDto enPlazo = cobro(EstadoCobroQr.RESULTADO_DESCONOCIDO, null, AHORA.plusMinutes(3));
        CobroQrDto vencido = cobro(EstadoCobroQr.CREANDO, null, AHORA.minusMinutes(1));

        assertThat(CobroQrFormato.situacion(enPlazo, AHORA)).isEqualTo(Situacion.CREACION_SIN_CONFIRMAR);
        assertThat(CobroQrFormato.puedeConsultar(enPlazo)).isTrue();
        assertThat(CobroQrFormato.puedeCancelar(enPlazo)).isFalse();
        assertThat(CobroQrFormato.puedeDescartar(enPlazo, AHORA)).isFalse();
        assertThat(CobroQrFormato.puedeDescartar(vencido, AHORA)).isTrue();
    }

    @Test
    @DisplayName("con el reembolso en proceso se consulta o se repite el pedido")
    void reembolsoEnProceso() {
        CobroQrDto cobro = cobro(EstadoCobroQr.REEMBOLSO_EN_PROCESO, null, AHORA.minusHours(1));

        assertThat(CobroQrFormato.situacion(cobro, AHORA)).isEqualTo(Situacion.REEMBOLSO_EN_PROCESO);
        assertThat(CobroQrFormato.puedeConsultar(cobro)).isTrue();
        assertThat(CobroQrFormato.puedeReembolsar(cobro)).isTrue();
        assertThat(CobroQrFormato.puedeRegistrarVenta(cobro)).isFalse();
    }

    @Test
    @DisplayName("la caja se muestra abierta, cerrada o sin caja")
    void caja() {
        assertThat(CobroQrFormato.caja(CobroQrDto.builder().cajaAbierta(true).build())).isEqualTo("Abierta");
        assertThat(CobroQrFormato.caja(CobroQrDto.builder().cajaAbierta(false).build())).isEqualTo("Cerrada");
        assertThat(CobroQrFormato.caja(CobroQrDto.builder().build())).isEqualTo("Sin caja");
    }

}
