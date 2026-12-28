package org.gestionComercio.dto.cuentaproveedor;

import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.TipoMovimientoProveedor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Un movimiento de la cuenta de un proveedor.
 *
 * @param importe     con signo: positivo suma deuda, negativo la descuenta
 * @param vencimiento de la deuda, o null
 * @param formaPago   sólo en los pagos
 * @param conCaja     true si es un pago en efectivo que salió de una caja
 * @param anulado     true si otro movimiento lo anuló
 * @param pendiente   lo que falta pagar de la deuda; null si no es una deuda vigente
 * @param saldo       el de la cuenta después del movimiento
 * @param usuario     nombre y apellido de quien lo registró
 */
public record MovimientoProveedorDto(
        Long id,
        TipoMovimientoProveedor tipo,
        LocalDateTime fecha,
        String descripcion,
        BigDecimal importe,
        LocalDate vencimiento,
        FormaPago formaPago,
        boolean conCaja,
        boolean anulado,
        BigDecimal pendiente,
        BigDecimal saldo,
        String usuario) {
}
