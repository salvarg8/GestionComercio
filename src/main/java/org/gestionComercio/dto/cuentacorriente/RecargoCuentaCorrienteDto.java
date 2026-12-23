package org.gestionComercio.dto.cuentacorriente;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Vista previa de un recargo por actualización de la deuda: un porcentaje
 * sobre lo que el cliente debe hoy.
 *
 * @param saldo        lo que debe antes del recargo (mayor que cero)
 * @param porcentaje   el porcentaje de recargo (ej.: 5 = 5 %)
 * @param importe      el recargo: saldo × porcentaje / 100, redondeado a centavos
 * @param saldoDespues lo que va a deber con el recargo
 */
public record RecargoCuentaCorrienteDto(
        BigDecimal saldo,
        BigDecimal porcentaje,
        BigDecimal importe,
        BigDecimal saldoDespues) {

    /** El porcentaje más alto que se puede aplicar de una vez. */
    public static final BigDecimal PORCENTAJE_MAXIMO = new BigDecimal("100");

    /** El recargo de {@code porcentaje} sobre {@code saldo}; no valida los datos. */
    public static RecargoCuentaCorrienteDto calcular(BigDecimal saldo, BigDecimal porcentaje) {

        Objects.requireNonNull(saldo, "saldo");
        Objects.requireNonNull(porcentaje, "porcentaje");

        BigDecimal importe = saldo.multiply(porcentaje).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);

        return new RecargoCuentaCorrienteDto(saldo, porcentaje, importe, saldo.add(importe));
    }
}
