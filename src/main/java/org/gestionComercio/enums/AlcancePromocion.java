package org.gestionComercio.enums;

/** Sobre qué productos vale una promoción. */
public enum AlcancePromocion implements Descriptible {

    PRODUCTO("Producto"),
    CATEGORIA("Categoría"),
    MARCA("Marca");

    private final String descripcion;

    AlcancePromocion(String descripcion) {
        this.descripcion = descripcion;
    }

    @Override
    public String getDescripcion() {
        return descripcion;
    }

    @Override
    public String toString() {
        return descripcion;
    }

}
