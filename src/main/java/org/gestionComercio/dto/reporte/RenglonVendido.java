package org.gestionComercio.dto.reporte;

import java.math.BigDecimal;

/**
 * Un renglón de una venta con los importes de su venta, para calcular la ganancia.
 *
 * @param ventaId       ID de la venta
 * @param codigo        código interno del producto
 * @param producto      nombre del producto
 * @param categoria     categoría actual del producto
 * @param cantidad      cantidad vendida
 * @param importe       importe del renglón, antes del descuento general de la venta
 * @param costoUnitario costo al registrar la venta, o null si no se conoce
 * @param subtotalVenta suma de los renglones de la venta
 * @param totalVenta    lo que se cobró, con el descuento general y el redondeo
 */
public record RenglonVendido(
        Long ventaId,
        String codigo,
        String producto,
        String categoria,
        BigDecimal cantidad,
        BigDecimal importe,
        BigDecimal costoUnitario,
        BigDecimal subtotalVenta,
        BigDecimal totalVenta) {
}
