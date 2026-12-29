package org.gestionComercio.util;

import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.util.CalculoDevolucion.Parte;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CalculoDevolucionTest {

    private static BigDecimal n(String numero) {
        return new BigDecimal(numero);
    }

    private static Parte parte(FormaPago forma, String importe) {
        return new Parte(forma, n(importe));
    }

    @Test
    @DisplayName("Devolver de a una unidad suma exactamente el total de la venta, aunque no divida justo")
    void sinDiferenciaDeCentavos() {

        // 3 unidades por 100,00 con 9,99 de descuento: 90,01.
        BigDecimal subtotales = BigDecimal.ZERO;
        BigDecimal importes = BigDecimal.ZERO;

        for (int i = 0; i < 3; i++) {
            BigDecimal subtotal = CalculoDevolucion.subtotal(n("3"), n("100.00"), BigDecimal.valueOf(i), n("1"));
            BigDecimal importe = CalculoDevolucion.importe(n("100.00"), n("9.99"), subtotales, importes, subtotal);
            assertThat(importe).isBetween(n("30.00"), n("30.01"));
            subtotales = subtotales.add(subtotal);
            importes = importes.add(importe);
        }

        assertThat(subtotales).isEqualByComparingTo("100.00");
        assertThat(importes).isEqualByComparingTo("90.01");
    }

    @Test
    @DisplayName("Una venta sin cargo no devuelve dinero")
    void sinCargo() {
        assertThat(CalculoDevolucion.importe(n("50.00"), n("50.00"), n("0"), n("0"), n("25.00")))
                .isEqualByComparingTo("0");
        assertThat(CalculoDevolucion.importe(n("0.00"), n("0.00"), n("0"), n("0"), n("0.00")))
                .isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Lo repartido entre los renglones suma el importe")
    void repartir() {
        List<BigDecimal> partes = CalculoDevolucion.repartir(n("10.00"), List.of(n("1"), n("1"), n("1")));
        assertThat(partes.stream().reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("10.00");
        assertThat(partes).allSatisfy(p -> assertThat(p).isBetween(n("3.33"), n("3.34")));
    }

    @Test
    @DisplayName("Se devuelve en lo mismo que se pagó: primero el efectivo, y sin pasar de cada pago")
    void reintegros() {

        List<Parte> pagos = List.of(parte(FormaPago.TARJETA_DEBITO, "300"), parte(FormaPago.TARJETA_DEBITO, "200"),
                parte(FormaPago.EFECTIVO, "100"));

        List<Parte> primera = CalculoDevolucion.reintegros(pagos, List.of(), n("60"));
        assertThat(primera).containsExactly(parte(FormaPago.EFECTIVO, "60"));

        assertThat(CalculoDevolucion.reintegros(pagos, primera, n("540")))
                .containsExactly(parte(FormaPago.EFECTIVO, "40"), parte(FormaPago.TARJETA_DEBITO, "500"));

        assertThatThrownBy(() -> CalculoDevolucion.reintegros(pagos, primera, n("540.01")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Lo que quedó a favor para un cambio no descuenta de lo pagado con otras formas")
    void cambioAnterior() {
        assertThat(CalculoDevolucion.reintegros(List.of(parte(FormaPago.EFECTIVO, "100")),
                List.of(parte(FormaPago.CREDITO_DEVOLUCION, "60")), n("40")))
                .containsExactly(parte(FormaPago.EFECTIVO, "40"));
    }

}
