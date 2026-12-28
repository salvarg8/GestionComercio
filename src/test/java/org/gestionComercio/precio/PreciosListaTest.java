package org.gestionComercio.precio;

import org.gestionComercio.enums.Redondeo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PreciosListaTest {

    private static PreciosLista lista(String porcentaje, Redondeo redondeo) {
        return new PreciosLista("Mayorista", new BigDecimal(porcentaje), redondeo,
                Map.of(7L, new BigDecimal("123.45")));
    }

    @ParameterizedTest(name = "{0} con {1} % y {2} = {3}")
    @CsvSource({
            "1000, -15, SIN_REDONDEO, 850.00",
            "999.99, -15, SIN_REDONDEO, 849.99",
            "1500, -15, CIEN_PESOS, 1300.00",
            "1000, 7.5, DIEZ_PESOS, 1080.00",
            "70, -15, CIEN_PESOS, 59.50",
            "1234.56, 0, CIEN_PESOS, 1234.56"})
    @DisplayName("Aplica el porcentaje y el redondeo configurado, salvo a los precios menores que el múltiplo")
    void calculado(String precio, String porcentaje, Redondeo redondeo, String esperado) {
        assertThat(lista(porcentaje, redondeo).precio(1L, new BigDecimal(precio)))
                .isEqualTo(new BigDecimal(esperado));
    }

    @Test
    @DisplayName("El precio fijo vale en lugar del porcentaje y no se redondea")
    void fijo() {
        assertThat(lista("-15", Redondeo.CIEN_PESOS).precio(7L, new BigDecimal("1000"))).isEqualTo("123.45");
    }

    @Test
    @DisplayName("Sin lista queda el precio de venta")
    void sinLista() {
        BigDecimal precio = new BigDecimal("1234.56");
        assertThat(PreciosLista.SIN_LISTA.precio(7L, precio)).isSameAs(precio);
        assertThat(PreciosLista.SIN_LISTA.esLista()).isFalse();
    }

}
