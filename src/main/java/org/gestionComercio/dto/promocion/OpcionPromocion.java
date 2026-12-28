package org.gestionComercio.dto.promocion;

/** Un producto, una categoría o una marca para elegir en una promoción. */
public record OpcionPromocion(Long id, String nombre) {

    @Override
    public String toString() {
        return nombre;
    }

}
