package org.gestionComercio.etiqueta;

import org.gestionComercio.enums.Descriptible;

/**
 * Tipos de código de barras que se imprimen en las etiquetas. Los EAN/UPC son
 * los de fábrica (y el EAN-13 interno); cualquier otro código se imprime en
 * Code 128, que admite letras, números y símbolos ASCII.
 */
public enum Simbologia implements Descriptible {

    EAN_13("EAN-13", 11, 7),
    EAN_8("EAN-8", 7, 7),
    UPC_A("UPC-A", 9, 9),
    CODE_128("Code 128", 10, 10);

    private final String descripcion;

    /** Zonas blancas mínimas a cada lado, en módulos, para que el lector encuentre el código. */
    private final int silencioIzquierdo;
    private final int silencioDerecho;

    Simbologia(String descripcion, int silencioIzquierdo, int silencioDerecho) {
        this.descripcion = descripcion;
        this.silencioIzquierdo = silencioIzquierdo;
        this.silencioDerecho = silencioDerecho;
    }

    public int getSilencioIzquierdo() {
        return silencioIzquierdo;
    }

    public int getSilencioDerecho() {
        return silencioDerecho;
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
