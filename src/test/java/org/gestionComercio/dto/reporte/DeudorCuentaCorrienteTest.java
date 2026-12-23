package org.gestionComercio.dto.reporte;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DeudorCuentaCorrienteTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 23);

    private static DeudorCuentaCorriente deudor(String cliente, String saldo, Integer haceDias) {
        return new DeudorCuentaCorriente(cliente, "", null, new BigDecimal(saldo),
                haceDias == null ? null : HOY.minusDays(haceDias));
    }

    @Test
    @DisplayName("Los tramos de antigüedad cortan en 30, 60 y 90 días, incluidos")
    void tramos() {
        assertThat(deudor("A", "1", 0).tramo(HOY)).isEqualTo("Hasta 30 días");
        assertThat(deudor("A", "1", 30).tramo(HOY)).isEqualTo("Hasta 30 días");
        assertThat(deudor("A", "1", 31).tramo(HOY)).isEqualTo("31 a 60 días");
        assertThat(deudor("A", "1", 60).tramo(HOY)).isEqualTo("31 a 60 días");
        assertThat(deudor("A", "1", 61).tramo(HOY)).isEqualTo("61 a 90 días");
        assertThat(deudor("A", "1", 90).tramo(HOY)).isEqualTo("61 a 90 días");
        assertThat(deudor("A", "1", 91).tramo(HOY)).isEqualTo("Más de 90 días");
    }

    @Test
    @DisplayName("Sin ventas pendientes no hay días ni tramo")
    void sinVentaPendiente() {
        assertThat(deudor("A", "1", null).dias(HOY)).isNull();
        assertThat(deudor("A", "1", null).tramo(HOY)).isEmpty();
    }

    @Test
    @DisplayName("Orden: la deuda más vieja primero, a igual fecha el que más debe, sin venta pendiente al final")
    void orden() {
        List<DeudorCuentaCorriente> deudores = new ArrayList<>(List.of(
                deudor("Sin venta", "9000", null),
                deudor("Nuevo", "100", 5),
                deudor("Viejo chico", "100", 50),
                deudor("Viejo grande", "900", 50)));

        deudores.sort(DeudorCuentaCorriente.POR_ANTIGUEDAD);

        assertThat(deudores).extracting(DeudorCuentaCorriente::cliente)
                .containsExactly("Viejo grande", "Viejo chico", "Nuevo", "Sin venta");
    }
}
