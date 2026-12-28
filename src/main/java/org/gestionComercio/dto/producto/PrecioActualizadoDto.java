package org.gestionComercio.dto.producto;

import java.math.BigDecimal;

/**
 * Precios de un producto antes y después de una actualización masiva: la
 * propuesta de la vista previa o lo que quedó registrado al aplicarla.
 *
 * @param lista null si son los precios del producto; si no, el nombre de la lista en la que tiene un
 *              precio fijo, que es el que va como precio de venta
 */
public record PrecioActualizadoDto(
        Long productoId,
        String codigo,
        String nombre,
        String categoria,
        String marca,
        String proveedor,
        String lista,
        BigDecimal precioCompraAnterior,
        BigDecimal precioCompraNuevo,
        BigDecimal precioVentaAnterior,
        BigDecimal precioVentaNuevo) {
}
