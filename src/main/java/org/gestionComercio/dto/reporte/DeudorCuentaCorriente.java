package org.gestionComercio.dto.reporte;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;

/**
 * Un cliente que debe en cuenta corriente, para el reporte de deudores.
 *
 * @param cliente          "Apellido, Nombre" o la razón social
 * @param documento        documento formateado
 * @param telefono         teléfono, o null
 * @param saldo            lo que debe (mayor que cero)
 * @param ventaMasVieja    fecha de la venta más vieja que todavía no terminó de pagar; null si la
 *                         deuda no viene de ventas pendientes (por ejemplo, un recargo)
 */
public record DeudorCuentaCorriente(
        String cliente,
        String documento,
        String telefono,
        BigDecimal saldo,
        LocalDate ventaMasVieja) {

    /** La deuda más vieja primero; sin venta pendiente, al final; a igual fecha, el que más debe. */
    public static final Comparator<DeudorCuentaCorriente> POR_ANTIGUEDAD =
            Comparator.comparing(DeudorCuentaCorriente::ventaMasVieja,
                            Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(DeudorCuentaCorriente::saldo, Comparator.reverseOrder())
                    .thenComparing(DeudorCuentaCorriente::cliente);

    /** Días desde la venta más vieja sin pagar hasta hoy; null si no tiene ventas pendientes. */
    public Long dias(LocalDate hoy) {
        return ventaMasVieja == null ? null : Math.max(0, ChronoUnit.DAYS.between(ventaMasVieja, hoy));
    }

    /** "Hasta 30 días", "31 a 60 días", "61 a 90 días", "Más de 90 días", o "" sin ventas pendientes. */
    public String tramo(LocalDate hoy) {

        Long dias = dias(hoy);

        if (dias == null) {
            return "";
        }

        return dias <= 30 ? "Hasta 30 días"
                : dias <= 60 ? "31 a 60 días"
                : dias <= 90 ? "61 a 90 días"
                : "Más de 90 días";
    }
}
