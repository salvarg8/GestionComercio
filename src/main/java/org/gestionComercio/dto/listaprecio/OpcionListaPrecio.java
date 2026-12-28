package org.gestionComercio.dto.listaprecio;

/** Una lista de precios para elegir; id null = el precio de venta. */
public record OpcionListaPrecio(Long id, String nombre) {

    @Override
    public String toString() {
        return nombre;
    }

}
