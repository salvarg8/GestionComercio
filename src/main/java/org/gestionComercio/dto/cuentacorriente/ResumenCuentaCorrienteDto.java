package org.gestionComercio.dto.cuentacorriente;

import org.gestionComercio.dto.cliente.ClienteDto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Resumen (estado) de la cuenta corriente de un cliente en un período, para
 * entregarle: el saldo con que empezó, los movimientos del período (cada uno
 * con el saldo que dejó) y el saldo con que terminó.
 *
 * @param cliente       el cliente
 * @param desde         primer día del período; null si es desde el primer movimiento
 * @param hasta         último día del período, incluido
 * @param saldoAnterior saldo al empezar el período (cero si no había movimientos antes)
 * @param movimientos   movimientos del período, del más antiguo al más reciente
 * @param saldoFinal    saldo al terminar el período: positivo si debe, negativo si tiene saldo a favor
 */
public record ResumenCuentaCorrienteDto(
        ClienteDto cliente,
        LocalDate desde,
        LocalDate hasta,
        BigDecimal saldoAnterior,
        List<MovimientoCuentaCorrienteDto> movimientos,
        BigDecimal saldoFinal) {

    public ResumenCuentaCorrienteDto {
        Objects.requireNonNull(cliente, "cliente");
        Objects.requireNonNull(hasta, "hasta");
        saldoAnterior = saldoAnterior == null ? BigDecimal.ZERO : saldoAnterior;
        movimientos = List.copyOf(movimientos);
        saldoFinal = saldoFinal == null ? saldoAnterior : saldoFinal;
    }

    /** Lo que sumó deuda en el período (ventas, recargos, anulaciones de pagos). */
    public BigDecimal totalDebe() {
        return movimientos.stream().map(MovimientoCuentaCorrienteDto::getImporte)
                .filter(i -> i.signum() > 0).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Lo que descontó deuda en el período (pagos, anulaciones de ventas), en positivo. */
    public BigDecimal totalHaber() {
        return movimientos.stream().map(MovimientoCuentaCorrienteDto::getImporte)
                .filter(i -> i.signum() < 0).reduce(BigDecimal.ZERO, BigDecimal::add).negate();
    }
}
