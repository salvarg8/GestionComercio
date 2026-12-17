package org.gestionComercio.controller.venta;

import org.gestionComercio.dto.producto.ProductoDto;
import org.gestionComercio.enums.UnidadMedida;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class SugerenciasProductoTest {

    @Test
    @DisplayName("Se sugiere a partir de dos caracteres")
    void debeSugerir() {
        assertThat(SugerenciasProducto.debeSugerir(null)).isFalse();
        assertThat(SugerenciasProducto.debeSugerir("")).isFalse();
        assertThat(SugerenciasProducto.debeSugerir(" y ")).isFalse();
        assertThat(SugerenciasProducto.debeSugerir("ye")).isTrue();
        assertThat(SugerenciasProducto.debeSugerir("yerba")).isTrue();
    }

    @Test
    @DisplayName("El detalle muestra el código y el stock disponible, o que no controla stock")
    void detalle() {
        ProductoDto yerba = ProductoDto.builder()
                .codigo("ALM-004").nombre("Yerba").manejaStock(true)
                .stock(new BigDecimal("21")).unidadMedida(UnidadMedida.UNIDAD).build();
        ProductoDto servicio = ProductoDto.builder()
                .nombre("Envío").manejaStock(false).stock(BigDecimal.ZERO).build();

        assertThat(SugerenciasProducto.detalle(yerba)).isEqualTo("ALM-004 · Disp. 21 (unidad)");
        assertThat(SugerenciasProducto.detalle(servicio)).isEqualTo("Sin control de stock");
    }
}
