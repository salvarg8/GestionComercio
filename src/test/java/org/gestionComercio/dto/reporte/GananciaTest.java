package org.gestionComercio.dto.reporte;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class GananciaTest {

    private static RenglonVendido renglon(long venta, String producto, String importe, String costo,
                                          String subtotalVenta, String totalVenta) {
        return new RenglonVendido(venta, producto, producto, "Almacén", BigDecimal.ONE, new BigDecimal(importe),
                costo == null ? null : new BigDecimal(costo),
                new BigDecimal(subtotalVenta), new BigDecimal(totalVenta));
    }

    private static Map<String, Ganancia> porProducto(RenglonVendido... renglones) {
        return Ganancia.agrupar(List.of(renglones), RenglonVendido::producto);
    }

    @Test
    @DisplayName("El descuento general se reparte y la suma da exactamente lo cobrado")
    void descuentoRepartidoAlCentavo() {

        Map<String, Ganancia> grupos = porProducto(
                renglon(1, "A", "10", "1", "30", "20"),
                renglon(1, "B", "10", "1", "30", "20"),
                renglon(1, "C", "10", "1", "30", "20"));

        assertThat(grupos.values()).extracting(Ganancia::ventas)
                .containsExactly(new BigDecimal("6.67"), new BigDecimal("6.66"), new BigDecimal("6.67"));
    }

    @Test
    @DisplayName("El reparto empieza de nuevo en cada venta")
    void variasVentas() {

        Map<String, Ganancia> grupos = porProducto(
                renglon(1, "A", "100", "60", "100", "90"),
                renglon(2, "A", "100", "70", "100", "100"));

        assertThat(grupos.get("A").ventas()).isEqualByComparingTo("190");
        assertThat(grupos.get("A").costo()).isEqualByComparingTo("130");
        assertThat(grupos.get("A").ganancia()).isEqualByComparingTo("60");
        assertThat(grupos.get("A").margen()).isEqualByComparingTo("0.3158");
    }

    @Test
    @DisplayName("Lo vendido sin costo va aparte y no suma ganancia ni margen")
    void sinCosto() {

        Ganancia ganancia = porProducto(renglon(1, "A", "100", null, "100", "100")).get("A");

        assertThat(ganancia.sinCosto()).isEqualByComparingTo("100");
        assertThat(ganancia.ganancia()).isEqualByComparingTo("0");
        assertThat(ganancia.margen()).isNull();
    }

    @Test
    @DisplayName("Vender por debajo del costo da ganancia negativa, y una venta en cero no falla")
    void perdida() {

        assertThat(porProducto(renglon(1, "A", "80", "100", "80", "80")).get("A").margen())
                .isEqualByComparingTo("-0.25");
        assertThat(porProducto(renglon(1, "A", "0", "100", "0", "0")).get("A").ganancia())
                .isEqualByComparingTo("-100");
    }

    @Test
    @DisplayName("Se ordena de mayor a menor ganancia")
    void orden() {

        Map<String, Ganancia> grupos = porProducto(
                renglon(1, "Poca", "100", "90", "100", "100"),
                renglon(2, "Mucha", "100", "10", "100", "100"));

        assertThat(Ganancia.ordenar(grupos)).extracting(Map.Entry::getKey).containsExactly("Mucha", "Poca");
    }
}
