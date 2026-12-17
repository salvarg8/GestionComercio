package org.gestionComercio.util;

import org.gestionComercio.enums.UnidadMedida;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CantidadConUnidadTest {

    @Test
    @DisplayName("Vacío no es una cantidad")
    void vacio() {
        assertThat(CantidadConUnidad.leer(null)).isNull();
        assertThat(CantidadConUnidad.leer("   ")).isNull();
        assertThat(CantidadConUnidad.leer(" ", UnidadMedida.KILOGRAMO)).isNull();
    }

    @ParameterizedTest(name = "\"{0}\" en {1} = {2}")
    @CsvSource(delimiter = ';', value = {
            "2;              UNIDAD;     2",
            "0,250;          KILOGRAMO;  0.25",
            "250g;           KILOGRAMO;  0.25",
            "250 gr;         KILOGRAMO;  0.25",
            "250 Grs.;       KILOGRAMO;  0.25",
            "1,5 kg;         KILOGRAMO;  1.5",
            "1,5 kilos;      KILOGRAMO;  1.5",
            "0,5 kg;         GRAMO;      500",
            "750 ml;         LITRO;      0.75",
            "750cc;          LITRO;      0.75",
            "2 l;            MILILITRO;  2000",
            "80 cm;          METRO;      0.8",
            "3 mts;          METRO;      3",
            "1 g;            KILOGRAMO;  0.001",
    })
    @DisplayName("Lee la cantidad y la pasa a la unidad del producto")
    void convierte(String texto, UnidadMedida producto, String esperado) {
        assertThat(CantidadConUnidad.leer(texto, producto)).isEqualByComparingTo(esperado);
    }

    @Test
    @DisplayName("Sin unidad de producto se toma como unidad")
    void productoSinUnidad() {
        assertThat(CantidadConUnidad.leer("3", null)).isEqualByComparingTo("3");
        assertThatThrownBy(() -> CantidadConUnidad.leer("300 g", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("se vende por unidad");
    }

    @Test
    @DisplayName("Una unidad de otra magnitud se rechaza")
    void otraMagnitud() {
        assertThatThrownBy(() -> CantidadConUnidad.leer("500 ml", UnidadMedida.KILOGRAMO))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El producto se vende por kilogramo: no se puede indicar la cantidad en ml.");
    }

    @Test
    @DisplayName("Una unidad desconocida se rechaza indicando las aceptadas")
    void unidadDesconocida() {
        assertThatThrownBy(() -> CantidadConUnidad.leer("3 docenas"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("No se reconoce la unidad \"docenas\"")
                .hasMessageContaining("kg, g, l, ml, m o cm");
    }

    @Test
    @DisplayName("Un texto que no es número se rechaza")
    void noEsNumero() {
        assertThatThrownBy(() -> CantidadConUnidad.leer("abc")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CantidadConUnidad.leer("1,2,3")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("El negativo se lee: lo rechaza la validación de la cantidad")
    void negativo() {
        assertThat(CantidadConUnidad.leer("-2", UnidadMedida.UNIDAD)).isEqualByComparingTo("-2");
    }

    @Test
    @DisplayName("La conversión no deja escala negativa")
    void sinEscalaNegativa() {
        assertThat(UnidadMedida.KILOGRAMO.convertir(new java.math.BigDecimal("250"), UnidadMedida.GRAMO).scale())
                .isGreaterThanOrEqualTo(0);
    }
}
