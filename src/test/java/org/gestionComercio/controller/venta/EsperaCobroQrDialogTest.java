package org.gestionComercio.controller.venta;

import org.gestionComercio.controller.venta.EsperaCobroQrDialog.Situacion;
import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.enums.EstadoCobroQr;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class EsperaCobroQrDialogTest {

    private static CobroQrDto cobro(EstadoCobroQr estado) {
        return CobroQrDto.builder().estado(estado).build();
    }

    @Test
    @DisplayName("sólo un cobro acreditado termina la espera con pago")
    void acreditado() {
        assertThat(EsperaCobroQrDialog.situacion(cobro(EstadoCobroQr.ACREDITADO), true))
                .isEqualTo(Situacion.ACREDITADO);
        assertThat(EsperaCobroQrDialog.situacion(cobro(EstadoCobroQr.ACREDITADO), false))
                .isEqualTo(Situacion.ACREDITADO);
    }

    @Test
    @DisplayName("un cobro pendiente se espera mientras se consulta y queda sin confirmar si no")
    void pendiente() {
        for (EstadoCobroQr estado : new EstadoCobroQr[]{EstadoCobroQr.CREANDO, EstadoCobroQr.RESULTADO_DESCONOCIDO,
                EstadoCobroQr.ESPERANDO_PAGO, EstadoCobroQr.REEMBOLSO_EN_PROCESO}) {
            assertThat(EsperaCobroQrDialog.situacion(cobro(estado), true)).isEqualTo(Situacion.ESPERANDO);
            assertThat(EsperaCobroQrDialog.situacion(cobro(estado), false)).isEqualTo(Situacion.SIN_CONFIRMAR);
        }
    }

    @Test
    @DisplayName("cancelado, vencido, rechazado, con error o reembolsado terminan sin pago")
    void sinPago() {
        for (EstadoCobroQr estado : new EstadoCobroQr[]{EstadoCobroQr.CANCELADO, EstadoCobroQr.VENCIDO,
                EstadoCobroQr.RECHAZADO, EstadoCobroQr.ERROR, EstadoCobroQr.REEMBOLSADO}) {
            assertThat(EsperaCobroQrDialog.situacion(cobro(estado), true)).isEqualTo(Situacion.SIN_PAGO);
        }
    }

    @Test
    @DisplayName("la instrucción menciona el QR en pantalla y el impreso de la caja")
    void instruccion() {
        assertThat(EsperaCobroQrDialog.instruccion(true, "CAJA001"))
                .contains("escanee este QR").contains("QR impreso de la caja CAJA001");
        assertThat(EsperaCobroQrDialog.instruccion(false, "CAJA001"))
                .doesNotContain("este QR").contains("QR impreso de la caja CAJA001");
    }

    @Test
    @DisplayName("tiempo restante hasta el vencimiento")
    void restante() {
        LocalDateTime ahora = LocalDateTime.of(2026, 12, 11, 10, 0, 0);

        assertThat(EsperaCobroQrDialog.restante(ahora.plusMinutes(4).plusSeconds(59), ahora)).isEqualTo("04:59");
        assertThat(EsperaCobroQrDialog.restante(ahora.plusSeconds(5), ahora)).isEqualTo("00:05");
        assertThat(EsperaCobroQrDialog.restante(ahora.plusHours(1).plusMinutes(2).plusSeconds(3), ahora))
                .isEqualTo("1:02:03");
        assertThat(EsperaCobroQrDialog.restante(ahora, ahora)).isEqualTo("Vencido");
        assertThat(EsperaCobroQrDialog.restante(ahora.minusMinutes(1), ahora)).isEqualTo("Vencido");
        assertThat(EsperaCobroQrDialog.restante(null, ahora)).isEqualTo("—");
    }

}
