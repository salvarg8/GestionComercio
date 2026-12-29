package org.gestionComercio.promocion;

import org.gestionComercio.enums.TipoPromocion;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.precio.PreciosLista;
import org.gestionComercio.promocion.ImporteRenglon.ProductoVendido;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ImporteRenglonTest {

    private static final BigDecimal CIEN = new BigDecimal("100.00");

    private static ReglaPromocion porcentaje(long id, TipoPromocion tipo, String porcentaje) {
        return new ReglaPromocion(id, "P" + id, tipo, new BigDecimal(porcentaje), null, null, 1L, null, null);
    }

    private static ReglaPromocion llevaPaga(long id, int lleva, int paga) {
        return new ReglaPromocion(id, "P" + id, TipoPromocion.LLEVA_PAGA, null, lleva, paga, 1L, null, null);
    }

    private static ImporteRenglon calcular(UnidadMedida unidad, String cantidad, ReglaPromocion... promociones) {
        return ImporteRenglon.calcular(List.of(promociones), PreciosLista.SIN_LISTA, new ProductoVendido(1L, 10L, 20L, unidad),
                new BigDecimal(cantidad), CIEN, null);
    }

    @ParameterizedTest(name = "{0} unidades: 2x1 {1}, 3x2 {2}, segunda al 50 % {3}")
    @CsvSource({"1, 0, 0, 0", "2, 100, 0, 50", "3, 100, 100, 50", "4, 200, 100, 100", "7, 300, 200, 150"})
    @DisplayName("Las promociones por unidades cuentan grupos completos")
    void porUnidades(String cantidad, String dosPorUno, String tresPorDos, String segunda) {
        assertThat(calcular(UnidadMedida.UNIDAD, cantidad, llevaPaga(1, 2, 1)).descuento())
                .isEqualByComparingTo(dosPorUno);
        assertThat(calcular(UnidadMedida.UNIDAD, cantidad, llevaPaga(1, 3, 2)).descuento())
                .isEqualByComparingTo(tresPorDos);
        assertThat(calcular(UnidadMedida.UNIDAD, cantidad, porcentaje(1, TipoPromocion.SEGUNDA_UNIDAD, "50"))
                .descuento()).isEqualByComparingTo(segunda);
    }

    @Test
    @DisplayName("Lo que se vende por peso sólo lleva porcentaje, aunque la cantidad sea entera")
    void porPeso() {
        for (UnidadMedida unidad : List.of(UnidadMedida.KILOGRAMO, UnidadMedida.GRAMO)) {
            assertThat(calcular(unidad, "4", llevaPaga(1, 2, 1)).promocion()).isNull();
            assertThat(calcular(unidad, "4", porcentaje(1, TipoPromocion.PORCENTAJE, "12.5")).subtotal())
                    .isEqualByComparingTo("350");
        }
    }

    @Test
    @DisplayName("El porcentaje se aplica al importe de la etiqueta de balanza y se redondea al centavo")
    void conEtiqueta() {
        ImporteRenglon importe = ImporteRenglon.calcular(
                List.of(porcentaje(1, TipoPromocion.PORCENTAJE, "15")),
                PreciosLista.SIN_LISTA, new ProductoVendido(1L, null, null, UnidadMedida.KILOGRAMO),
                new BigDecimal("0.137"), new BigDecimal("8990"), new BigDecimal("1234.50"));

        assertThat(importe.descuento()).isEqualTo(new BigDecimal("185.18"));
        assertThat(importe.subtotal()).isEqualTo(new BigDecimal("1049.32"));
    }

    @Test
    @DisplayName("La promoción se calcula sobre el precio de la lista, que deja sin efecto el importe de la etiqueta")
    void conLista() {
        ProductoVendido queso = new ProductoVendido(1L, null, null, UnidadMedida.KILOGRAMO);
        List<ReglaPromocion> diez = List.of(porcentaje(1, TipoPromocion.PORCENTAJE, "10"));
        PreciosLista mitad = new PreciosLista("Mitad", new BigDecimal("-50"), null, Map.of());

        ImporteRenglon importe = ImporteRenglon.calcular(diez, mitad, queso,
                new BigDecimal("0.500"), new BigDecimal("8000"), new BigDecimal("4001"));
        assertThat(importe.precio()).isEqualByComparingTo("4000");
        assertThat(importe.bruto()).isEqualByComparingTo("2000");
        assertThat(importe.subtotal()).isEqualByComparingTo("1800");

        // Con el mismo precio, la etiqueta vale.
        PreciosLista igual = new PreciosLista("Igual", BigDecimal.ZERO, null, Map.of());
        assertThat(ImporteRenglon.calcular(List.of(), igual, queso, new BigDecimal("0.500"),
                new BigDecimal("8000"), new BigDecimal("4001")).subtotal()).isEqualByComparingTo("4001");
    }

    @Test
    @DisplayName("Se aplica la que más descuenta según la cantidad; a igual descuento, la más antigua")
    void masConveniente() {
        ReglaPromocion treinta = porcentaje(5, TipoPromocion.PORCENTAJE, "30");
        ReglaPromocion dosPorUno = llevaPaga(9, 2, 1);

        assertThat(calcular(UnidadMedida.UNIDAD, "1", treinta, dosPorUno).promocion()).isEqualTo("P5");
        assertThat(calcular(UnidadMedida.UNIDAD, "2", treinta, dosPorUno).promocion()).isEqualTo("P9");

        ReglaPromocion cincuenta = porcentaje(3, TipoPromocion.PORCENTAJE, "50");
        assertThat(calcular(UnidadMedida.UNIDAD, "2", dosPorUno, cincuenta).promocion()).isEqualTo("P3");
        assertThat(calcular(UnidadMedida.UNIDAD, "2", cincuenta, dosPorUno).promocion()).isEqualTo("P3");
    }

    @Test
    @DisplayName("Vale para el producto, la categoría o la marca indicada, y no para otros")
    void alcance() {
        BigDecimal diez = BigDecimal.TEN;
        ReglaPromocion categoria = new ReglaPromocion(1L, "C", TipoPromocion.PORCENTAJE, diez, null, null,
                null, 10L, null);
        ReglaPromocion marca = new ReglaPromocion(1L, "M", TipoPromocion.PORCENTAJE, diez, null, null,
                null, null, 20L);
        ReglaPromocion otroProducto = new ReglaPromocion(1L, "O", TipoPromocion.PORCENTAJE, diez, null, null,
                2L, null, null);

        assertThat(calcular(UnidadMedida.UNIDAD, "1", categoria).promocion()).isEqualTo("C");
        assertThat(calcular(UnidadMedida.UNIDAD, "1", marca).promocion()).isEqualTo("M");
        assertThat(calcular(UnidadMedida.UNIDAD, "1", otroProducto).promocion()).isNull();
    }

}
