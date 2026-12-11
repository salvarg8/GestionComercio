package org.gestionComercio.enums;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.gestionComercio.enums.EstadoCobroQr.ACREDITADO;
import static org.gestionComercio.enums.EstadoCobroQr.CANCELADO;
import static org.gestionComercio.enums.EstadoCobroQr.CREANDO;
import static org.gestionComercio.enums.EstadoCobroQr.ERROR;
import static org.gestionComercio.enums.EstadoCobroQr.ESPERANDO_PAGO;
import static org.gestionComercio.enums.EstadoCobroQr.RECHAZADO;
import static org.gestionComercio.enums.EstadoCobroQr.REEMBOLSADO;
import static org.gestionComercio.enums.EstadoCobroQr.REEMBOLSO_EN_PROCESO;
import static org.gestionComercio.enums.EstadoCobroQr.RESULTADO_DESCONOCIDO;
import static org.gestionComercio.enums.EstadoCobroQr.VENCIDO;

class EstadoCobroQrTest {

    @Test
    @DisplayName("ciclo normal: creando, esperando el pago, acreditado, reembolso")
    void cicloNormal() {
        assertThat(CREANDO.puedePasarA(ESPERANDO_PAGO)).isTrue();
        assertThat(ESPERANDO_PAGO.puedePasarA(ACREDITADO)).isTrue();
        assertThat(ACREDITADO.puedePasarA(REEMBOLSO_EN_PROCESO)).isTrue();
        assertThat(REEMBOLSO_EN_PROCESO.puedePasarA(REEMBOLSADO)).isTrue();
    }

    @Test
    @DisplayName("sin respuesta de Mercado Pago el resultado es desconocido, y se resuelve al reintentar")
    void resultadoDesconocido() {
        assertThat(CREANDO.puedePasarA(RESULTADO_DESCONOCIDO)).isTrue();
        assertThat(RESULTADO_DESCONOCIDO.puedePasarA(ESPERANDO_PAGO)).isTrue();
        assertThat(RESULTADO_DESCONOCIDO.puedePasarA(ACREDITADO)).isTrue();
        assertThat(RESULTADO_DESCONOCIDO.puedePasarA(CREANDO)).isFalse();
        assertThat(RESULTADO_DESCONOCIDO.sinOrderConfirmada()).isTrue();
    }

    @Test
    @DisplayName("un cobro con order no vuelve a quedar sin order")
    void noVuelveASinOrder() {
        assertThat(ESPERANDO_PAGO.puedePasarA(RESULTADO_DESCONOCIDO)).isFalse();
        assertThat(ESPERANDO_PAGO.puedePasarA(CREANDO)).isFalse();
        assertThat(ESPERANDO_PAGO.puedePasarA(REEMBOLSADO)).isFalse();
    }

    @Test
    @DisplayName("un pago acreditado sólo pasa a reembolso; un reembolso rechazado vuelve a acreditado")
    void acreditadoSoloReembolso() {
        assertThat(ACREDITADO.puedePasarA(ESPERANDO_PAGO)).isFalse();
        assertThat(ACREDITADO.puedePasarA(CANCELADO)).isFalse();
        assertThat(ACREDITADO.puedePasarA(VENCIDO)).isFalse();
        assertThat(REEMBOLSO_EN_PROCESO.puedePasarA(ACREDITADO)).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = EstadoCobroQr.class, names = {"ERROR", "RECHAZADO", "CANCELADO", "VENCIDO", "REEMBOLSADO"})
    @DisplayName("los estados finales no cambian ni hay que seguirlos")
    void finales(EstadoCobroQr estado) {
        assertThat(estado.esFinal()).isTrue();
        assertThat(estado.pendiente()).isFalse();
        for (EstadoCobroQr otro : EstadoCobroQr.values()) {
            assertThat(estado.puedePasarA(otro)).as("%s → %s", estado, otro).isFalse();
        }
    }

    @Test
    @DisplayName("sólo los cobros con pago pueden tener venta")
    void conPago() {
        assertThat(ACREDITADO.conPago()).isTrue();
        assertThat(REEMBOLSO_EN_PROCESO.conPago()).isTrue();
        assertThat(REEMBOLSADO.conPago()).isTrue();
        assertThat(ESPERANDO_PAGO.conPago()).isFalse();
        assertThat(RECHAZADO.conPago()).isFalse();
        assertThat(ERROR.conPago()).isFalse();
    }

    @Test
    @DisplayName("ningún estado pasa a sí mismo ni a null")
    void mismoEstado() {
        for (EstadoCobroQr estado : EstadoCobroQr.values()) {
            assertThat(estado.puedePasarA(estado)).isFalse();
            assertThat(estado.puedePasarA(null)).isFalse();
        }
    }

}
