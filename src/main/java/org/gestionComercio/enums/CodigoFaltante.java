package org.gestionComercio.enums;

/**
 * Qué código de barras se imprime en la etiqueta de un producto que no tiene
 * código de fábrica. En los dos casos el punto de venta encuentra el producto
 * al escanearlo: busca primero por código de barras y después por código interno.
 */
public enum CodigoFaltante implements Descriptible {

    /**
     * Se genera un EAN-13 interno (empieza con 20) y se guarda como código de
     * barras del producto. Es el que leen todos los lectores y el más compacto.
     */
    GENERAR_EAN13("Generar un código EAN-13 interno y guardarlo en el producto"),

    /**
     * Se imprime el código interno del producto en Code 128, sin modificarlo.
     * Ocupa más ancho cuanto más largo es el código y no admite acentos ni ñ.
     */
    USAR_CODIGO_INTERNO("Imprimir el código interno del producto (Code 128)");

    private final String descripcion;

    CodigoFaltante(String descripcion) {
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
