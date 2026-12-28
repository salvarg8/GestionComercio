package org.gestionComercio.dto.venta;

import java.math.BigDecimal;
import java.util.List;

/**
 * Lo que se informa para registrar una devolución.
 *
 * @param ventaId    la venta de la que se devuelven productos
 * @param motivo     por qué (obligatorio)
 * @param paraCambio true para dejar el importe a favor del cliente y usarlo en
 *                   otra venta, en lugar de devolverle el dinero
 * @param renglones  lo que se devuelve de cada renglón de la venta
 */
public record NuevaDevolucion(Long ventaId, String motivo, boolean paraCambio, List<Renglon> renglones) {

    /**
     * @param detalleVentaId el renglón de la venta
     * @param cantidad       cuánto se devuelve, en la unidad del producto
     * @param reingresaStock false si no se puede volver a vender (por ejemplo, volvió roto)
     */
    public record Renglon(Long detalleVentaId, BigDecimal cantidad, boolean reingresaStock) {
    }

}
