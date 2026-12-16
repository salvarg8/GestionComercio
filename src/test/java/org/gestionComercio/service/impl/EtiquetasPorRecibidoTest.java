package org.gestionComercio.service.impl;

import org.gestionComercio.dto.etiqueta.SolicitudEtiquetas;
import org.gestionComercio.enums.UnidadMedida;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** Cuántas etiquetas se proponen para lo recibido en una compra. */
class EtiquetasPorRecibidoTest {

    private static int etiquetas(UnidadMedida unidad, String cantidad) {
        return EtiquetaServiceImpl.etiquetasPorRecibido(unidad, cantidad == null ? null : new BigDecimal(cantidad));
    }

    @Test
    @DisplayName("una etiqueta por unidad recibida")
    void unaPorUnidad() {
        assertThat(etiquetas(UnidadMedida.UNIDAD, "12")).isEqualTo(12);
        assertThat(etiquetas(UnidadMedida.CAJA, "1")).isEqualTo(1);
        assertThat(etiquetas(UnidadMedida.GRAMO, "250")).isEqualTo(250);
    }

    @Test
    @DisplayName("en kilo, litro o metro, una sola etiqueta por producto")
    void fraccionables() {
        assertThat(etiquetas(UnidadMedida.KILOGRAMO, "3.750")).isEqualTo(1);
        assertThat(etiquetas(UnidadMedida.LITRO, "20")).isEqualTo(1);
        assertThat(etiquetas(UnidadMedida.METRO, "0.5")).isEqualTo(1);
    }

    @Test
    @DisplayName("se acota al máximo por producto y nunca propone menos de una")
    void limites() {
        assertThat(etiquetas(UnidadMedida.UNIDAD, "100000")).isEqualTo(SolicitudEtiquetas.COPIAS_MAX);
        assertThat(etiquetas(UnidadMedida.UNIDAD, "2.2")).isEqualTo(3);
        assertThat(etiquetas(UnidadMedida.UNIDAD, "0")).isEqualTo(1);
        assertThat(etiquetas(UnidadMedida.UNIDAD, null)).isEqualTo(1);
        assertThat(etiquetas(null, "4")).isEqualTo(4);
    }
}
