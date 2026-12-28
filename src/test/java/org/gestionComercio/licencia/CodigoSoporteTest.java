package org.gestionComercio.licencia;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class CodigoSoporteTest {

    private static final String SOLICITUD = "ABCD-EFGH-2345";

    private final VerificadorLicencia verificador = LicenciasDePrueba.verificador();

    @Test
    @DisplayName("sirve para la solicitud y el usuario firmados, aunque llegue cortado en renglones")
    void valido() {

        String codigo = LicenciasDePrueba.codigoSoporte(SOLICITUD, "admin");

        assertThat(verificador.esCodigoDeSoporte(codigo, SOLICITUD, "admin")).isTrue();
        assertThat(verificador.esCodigoDeSoporte("  " + codigo.substring(0, 30) + "\r\n " + codigo.substring(30),
                SOLICITUD, "admin")).isTrue();
        // Soporte puede haber copiado la solicitud en minúsculas.
        assertThat(verificador.esCodigoDeSoporte(
                LicenciasDePrueba.codigoSoporte(" abcd-efgh-2345 ", "admin"), SOLICITUD, "admin")).isTrue();
    }

    @Test
    @DisplayName("no sirve para otra solicitud, otro usuario ni firmado por otro proveedor")
    void ajeno() {

        String codigo = LicenciasDePrueba.codigoSoporte(SOLICITUD, "admin");

        assertThat(verificador.esCodigoDeSoporte(codigo, "ABCD-EFGH-2346", "admin")).isFalse();
        assertThat(verificador.esCodigoDeSoporte(codigo, SOLICITUD, "caja")).isFalse();
        assertThat(LicenciasDePrueba.verificadorDeOtroProveedor()
                .esCodigoDeSoporte(codigo, SOLICITUD, "admin")).isFalse();
    }

    @Test
    @DisplayName("un texto cualquiera o una licencia no son un código")
    void invalido() {

        String licencia = LicenciasDePrueba.firmar(LicenciasDePrueba.licencia(LocalDate.of(2027, 1, 1)));

        for (String codigo : new String[]{null, "", "GCR1.", "GCR1.###", "GCR1.AAAA", "12345678", licencia}) {
            assertThat(verificador.esCodigoDeSoporte(codigo, SOLICITUD, "admin")).as("%s", codigo).isFalse();
        }
    }
}
