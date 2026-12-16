package org.gestionComercio.etiqueta;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class DisenoEtiquetaTest {

    private static final int MODULOS_EAN13 = 113;

    @Test
    @DisplayName("una etiqueta de 50 x 25 mm lleva un EAN-13 legible")
    void etiquetaComun() {
        DisenoEtiqueta diseno = DisenoEtiqueta.de(50, 25, true);

        assertThat(diseno.barrasLegibles()).isTrue();
        assertThat(diseno.entra(MODULOS_EAN13)).isTrue();
        assertThat(diseno.altoBarrasMm()).isGreaterThanOrEqualTo(DisenoEtiqueta.ALTO_BARRAS_MINIMO_MM);
        assertThat(diseno.altoContenidoMm()).isLessThanOrEqualTo(diseno.altoUtilMm() + 1e-9);
    }

    @Test
    @DisplayName("en rollo térmico cada barra mide una cantidad entera de puntos de la impresora")
    void moduloTermicoEnPuntosEnteros() {
        for (double ancho = 32; ancho <= 100; ancho += 0.5) {
            double modulo = DisenoEtiqueta.de(ancho, 25, true).moduloMm(MODULOS_EAN13);
            double puntos = modulo / DisenoEtiqueta.PUNTO_TERMICO_MM;
            assertThat(puntos).as("ancho " + ancho).isCloseTo(Math.rint(puntos), within(1e-6));
            assertThat(modulo).isGreaterThanOrEqualTo(DisenoEtiqueta.MODULO_MINIMO_MM);
        }
    }

    @Test
    @DisplayName("el módulo no supera el máximo aunque sobre ancho")
    void moduloMaximo() {
        assertThat(DisenoEtiqueta.de(110, 40, false).moduloMm(MODULOS_EAN13))
                .isEqualTo(DisenoEtiqueta.MODULO_MAXIMO_MM);
    }

    @Test
    @DisplayName("una etiqueta angosta no lleva un EAN-13 legible")
    void angosta() {
        double minimo = DisenoEtiqueta.anchoMinimoMm(MODULOS_EAN13, false);

        assertThat(minimo).isCloseTo(113 * 0.25 + 3, within(1e-9));
        assertThat(DisenoEtiqueta.de(minimo, 25, false).entra(MODULOS_EAN13)).isTrue();
        assertThat(DisenoEtiqueta.de(minimo - 0.1, 25, false).entra(MODULOS_EAN13)).isFalse();

        double minimoTermico = DisenoEtiqueta.anchoMinimoMm(MODULOS_EAN13, true);
        assertThat(DisenoEtiqueta.de(minimoTermico, 25, true).entra(MODULOS_EAN13)).isTrue();
        assertThat(DisenoEtiqueta.de(minimoTermico - 0.1, 25, true).entra(MODULOS_EAN13)).isFalse();
    }

    @Test
    @DisplayName("una etiqueta baja no deja alto suficiente para las barras")
    void baja() {
        double minimo = DisenoEtiqueta.altoMinimoMm();

        assertThat(minimo).isBetween(15.0, 25.0);
        assertThat(DisenoEtiqueta.de(50, minimo, false).barrasLegibles()).isTrue();
        assertThat(DisenoEtiqueta.de(50, minimo - 0.1, false).barrasLegibles()).isFalse();
        assertThat(DisenoEtiqueta.de(50, 12, false).barrasLegibles()).isFalse();
    }

    @Test
    @DisplayName("en una etiqueta alta los textos crecen, las barras tienen tope y el contenido se centra")
    void alta() {
        DisenoEtiqueta chica = DisenoEtiqueta.de(60, 25, false);
        DisenoEtiqueta grande = DisenoEtiqueta.de(100, 150, false);

        assertThat(grande.tamanioPrecio()).isGreaterThan(chica.tamanioPrecio());
        assertThat(grande.altoBarrasMm()).isEqualTo(DisenoEtiqueta.ALTO_BARRAS_MAXIMO_MM);
        assertThat(grande.altoContenidoMm()).isLessThan(grande.altoUtilMm());
    }
}
