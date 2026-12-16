package org.gestionComercio.controller.etiqueta;

import org.gestionComercio.dto.etiqueta.FormatoEtiquetaDto;
import org.gestionComercio.enums.TipoEtiqueta;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class ResumenFormatoTest {

    private static FormatoEtiquetaDto hoja(String ancho, String alto, int filas, int columnas,
                                           String margenSuperior, String separacionVertical) {
        return FormatoEtiquetaDto.builder()
                .tipo(TipoEtiqueta.HOJA_A4)
                .ancho(new BigDecimal(ancho)).alto(new BigDecimal(alto))
                .filas(filas).columnas(columnas)
                .margenSuperior(new BigDecimal(margenSuperior)).margenIzquierdo(BigDecimal.ZERO)
                .separacionHorizontal(BigDecimal.ZERO).separacionVertical(new BigDecimal(separacionVertical))
                .build();
    }

    @Test
    @DisplayName("rollo: una etiqueta por página")
    void rollo() {
        FormatoEtiquetaDto rollo = FormatoEtiquetaDto.builder().tipo(TipoEtiqueta.ROLLO_TERMICO)
                .ancho(new BigDecimal("50")).alto(new BigDecimal("25.5")).build();

        assertThat(ResumenFormato.de(rollo)).isEqualTo("Una etiqueta por página, de 50 x 25,5 mm.");
    }

    @Test
    @DisplayName("hoja: etiquetas por hoja y espacio ocupado con márgenes")
    void hoja() {
        assertThat(ResumenFormato.de(hoja("70", "37", 8, 3, "0.5", "0")))
                .isEqualTo("24 etiquetas por hoja. Con los márgenes ocupan 210 x 296,5 mm de los 210 x 297 mm de la hoja.");
    }

    @Test
    @DisplayName("hoja: avisa si no entran")
    void noEntran() {
        assertThat(ResumenFormato.de(hoja("52.5", "29.7", 10, 4, "0", "1")))
                .contains("306").endsWith("No entran en la hoja.");
    }

    @Test
    @DisplayName("sin datos suficientes no muestra nada")
    void incompleto() {
        assertThat(ResumenFormato.de(FormatoEtiquetaDto.builder().tipo(TipoEtiqueta.HOJA_A4).build())).isEmpty();
        assertThat(ResumenFormato.de(hoja("70", "37", 0, 3, "0", "0"))).isEmpty();
    }
}
