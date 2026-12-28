package org.gestionComercio.dto.venta;

import java.math.BigDecimal;

/**
 * Lo que un cliente tiene a favor por una devolución, para usarlo como pago
 * de otra venta.
 *
 * @param devolucionId número de la devolución
 * @param saldo        lo que queda sin usar
 * @param cliente      el de la venta original
 */
public record CreditoDevolucion(Long devolucionId, BigDecimal saldo, String cliente) {
}
