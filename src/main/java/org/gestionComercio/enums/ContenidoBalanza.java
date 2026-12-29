package org.gestionComercio.enums;

/** Qué representa el valor que la balanza imprime en el código de barras. */
public enum ContenidoBalanza implements Descriptible {

    PESO("Peso en gramos", 3),
    IMPORTE("Importe en pesos, sin centavos", 0),
    IMPORTE_CON_CENTAVOS("Importe en pesos, con centavos", 2);

    private final String descripcion;

    /** Cuántos de los dígitos son decimales (del kilo o del peso). */
    private final int decimales;

    ContenidoBalanza(String descripcion, int decimales) {
        this.descripcion = descripcion;
        this.decimales = decimales;
    }

    @Override
    public String getDescripcion() {
        return descripcion;
    }

    public int getDecimales() {
        return decimales;
    }

    @Override
    public String toString() {
        return descripcion;
    }

}
