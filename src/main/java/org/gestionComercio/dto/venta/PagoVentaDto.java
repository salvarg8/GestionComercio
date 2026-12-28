package org.gestionComercio.dto.venta;

import org.gestionComercio.enums.FormaPago;

import java.math.BigDecimal;

/**
 * Parte de una venta pagada con una forma de pago.
 *
 * @param importe lo que se cobró, sin el vuelto
 */
public record PagoVentaDto(FormaPago formaPago, BigDecimal importe, Long devolucionId) {

    public PagoVentaDto(FormaPago formaPago, BigDecimal importe) {
        this(formaPago, importe, null);
    }
}
