package org.gestionComercio.dto.cuentacorriente;

import org.gestionComercio.entity.MovimientoCuentaCorriente;
import org.gestionComercio.enums.TipoMovimientoCuentaCorriente;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Lo que hace falta de un movimiento de cuenta corriente para imputar los
 * pagos a las deudas. Se consulta como proyección, sin cargar entidades.
 *
 * @param importe            con signo, como en el movimiento
 * @param ventaId            la venta, en el movimiento de una venta y en su anulación
 * @param movimientoAnuladoId el movimiento que éste anula; sólo en las anulaciones
 */
public record MovimientoImputable(
        Long id,
        TipoMovimientoCuentaCorriente tipo,
        BigDecimal importe,
        LocalDateTime fecha,
        Long ventaId,
        Long movimientoAnuladoId) {

    /** El mismo movimiento ya cargado como entidad. */
    public static MovimientoImputable de(MovimientoCuentaCorriente m) {
        return new MovimientoImputable(m.getId(), m.getTipo(), m.getImporte(), m.getFecha(),
                m.getVenta() == null ? null : m.getVenta().getId(),
                m.getMovimientoAnulado() == null ? null : m.getMovimientoAnulado().getId());
    }

    /** @return true si este movimiento anula a otro. */
    public boolean esAnulacion() {
        return movimientoAnuladoId != null;
    }

}
