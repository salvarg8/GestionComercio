package org.gestionComercio.enums;

/**
 * Papel en que se imprimen las etiquetas: el rollo de una impresora térmica
 * de etiquetas (una etiqueta por página) o una hoja A4 de etiquetas
 * autoadhesivas (varias por hoja, en filas y columnas).
 */
public enum TipoEtiqueta implements Descriptible {

    ROLLO_TERMICO("Rollo de impresora térmica"),
    HOJA_A4("Hoja A4");

    private final String descripcion;

    TipoEtiqueta(String descripcion) {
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
