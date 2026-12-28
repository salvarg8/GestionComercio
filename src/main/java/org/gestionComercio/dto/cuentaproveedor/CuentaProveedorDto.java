package org.gestionComercio.dto.cuentaproveedor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * La cuenta de un proveedor.
 *
 * @param saldo             positivo si se le debe, negativo si hay saldo a favor
 * @param vencido           lo que falta pagar de deudas ya vencidas
 * @param proximoVencimiento el de la próxima deuda por vencer, o null
 * @param movimientos       del más antiguo al más reciente
 */
public record CuentaProveedorDto(
        BigDecimal saldo,
        BigDecimal vencido,
        LocalDate proximoVencimiento,
        List<MovimientoProveedorDto> movimientos) {
}
