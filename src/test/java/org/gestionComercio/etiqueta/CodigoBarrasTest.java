package org.gestionComercio.etiqueta;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CodigoBarrasTest {

    @Test
    @DisplayName("el EAN-13 interno empieza con 20, tiene 13 dígitos y un dígito verificador válido")
    void ean13Interno() {
        assertThat(CodigoBarras.ean13Interno(1)).isEqualTo("2000000000015");
        assertThat(CodigoBarras.ean13Interno(1234567890)).startsWith("201234567890").hasSize(13);

        for (long n = 1; n <= 2000; n++) {
            String codigo = CodigoBarras.ean13Interno(n);
            assertThat(codigo).startsWith(CodigoBarras.PREFIJO_INTERNO).hasSize(13);
            assertThat(CodigoBarras.esGtinValido(codigo)).as(codigo).isTrue();
        }
    }

    @Test
    @DisplayName("números distintos generan códigos distintos")
    void ean13InternoSinRepetidos() {
        Set<String> codigos = new HashSet<>();
        for (long n = 1; n <= 10_000; n++) {
            codigos.add(CodigoBarras.ean13Interno(n));
        }
        assertThat(codigos).hasSize(10_000);
    }

    @Test
    @DisplayName("un número fuera de rango no genera código")
    void ean13InternoFueraDeRango() {
        assertThatThrownBy(() -> CodigoBarras.ean13Interno(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CodigoBarras.ean13Interno(CodigoBarras.NUMERO_INTERNO_MAXIMO + 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(CodigoBarras.ean13Interno(CodigoBarras.NUMERO_INTERNO_MAXIMO)).isEqualTo("2099999999998");
    }

    @ParameterizedTest
    @CsvSource({
            "4006381333931, EAN_13",
            "7790895000782, EAN_13",
            "96385074, EAN_8",
            "036000291452, UPC_A",
            "2000000000015, EAN_13"
    })
    @DisplayName("los códigos de fábrica válidos se imprimen en su simbología")
    void simbologiaDeFabrica(String codigo, Simbologia esperada) {
        assertThat(CodigoBarras.de(codigo)).get()
                .extracting(CodigoBarras::getSimbologia)
                .isEqualTo(esperada);
    }

    @ParameterizedTest
    @ValueSource(strings = {"4006381333932", "96385075", "P-0001", "abc", "12345", "ART 15/B"})
    @DisplayName("un código que no es EAN/UPC válido se imprime en Code 128")
    void code128(String codigo) {
        assertThat(CodigoBarras.de(codigo)).get()
                .extracting(CodigoBarras::getSimbologia)
                .isEqualTo(Simbologia.CODE_128);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Ñandú", "CAFÉ-1", "", "   "})
    @DisplayName("un texto vacío o con caracteres fuera de ASCII no se puede imprimir")
    void noImprimible(String codigo) {
        assertThat(CodigoBarras.de(codigo)).isEmpty();
        assertThat(CodigoBarras.de(null)).isEmpty();
    }

    @Test
    @DisplayName("el ancho incluye las zonas blancas y los bordes son blancos")
    void anchoEnModulos() {
        CodigoBarras ean13 = CodigoBarras.de("4006381333931").orElseThrow();
        assertThat(ean13.getAnchoEnModulos()).isEqualTo(11 + 95 + 7);
        assertThat(ean13.esBarra(0)).isFalse();
        assertThat(ean13.esBarra(10)).isFalse();
        assertThat(ean13.esBarra(11)).isTrue();
        assertThat(ean13.esBarra(ean13.getAnchoEnModulos() - 1)).isFalse();

        CodigoBarras ean8 = CodigoBarras.de("96385074").orElseThrow();
        assertThat(ean8.getAnchoEnModulos()).isEqualTo(7 + 67 + 7);

        CodigoBarras corto = CodigoBarras.de("A1").orElseThrow();
        CodigoBarras largo = CodigoBarras.de("ARTICULO-0000000001").orElseThrow();
        assertThat(largo.getAnchoEnModulos()).isGreaterThan(corto.getAnchoEnModulos());
    }

    @Test
    @DisplayName("el dígito verificador sigue la regla GS1 de módulo 10")
    void digitoVerificador() {
        assertThat(CodigoBarras.digitoVerificador("400638133393")).isEqualTo(1);
        assertThat(CodigoBarras.digitoVerificador("9638507")).isEqualTo(4);
        assertThat(CodigoBarras.digitoVerificador("03600029145")).isEqualTo(2);
        assertThat(CodigoBarras.esGtinValido("400638133393X")).isFalse();
        assertThat(CodigoBarras.esGtinValido("123")).isFalse();
    }
}
