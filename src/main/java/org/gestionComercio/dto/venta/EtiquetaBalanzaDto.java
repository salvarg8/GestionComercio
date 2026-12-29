package org.gestionComercio.dto.venta;

import org.gestionComercio.dto.producto.ProductoDto;

import java.math.BigDecimal;

/**
 * Lo que agrega a la venta una etiqueta de balanza.
 *
 * @param cantidad en la unidad del producto
 * @param importe  lo que tiene que valer el renglón; null si la etiqueta trae el peso
 */
public record EtiquetaBalanzaDto(ProductoDto producto, BigDecimal cantidad, BigDecimal importe) {
}
