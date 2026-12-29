package org.gestionComercio.dto.listaprecio;

import java.math.BigDecimal;

/**
 * El precio fijo de un producto en una lista.
 *
 * @param precioVenta el del producto, para comparar (sólo lectura)
 * @param precio      el fijo; null en los productos para elegir
 */
public record PrecioFijoDto(Long productoId, String codigo, String nombre, BigDecimal precioVenta, BigDecimal precio) {

    public PrecioFijoDto conPrecio(BigDecimal nuevo) {
        return new PrecioFijoDto(productoId, codigo, nombre, precioVenta, nuevo);
    }

    /** "Gaseosa cola (PRB-010)". */
    public String descripcion() {
        return nombre + " (" + codigo + ")";
    }

}
