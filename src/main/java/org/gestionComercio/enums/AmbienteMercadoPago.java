package org.gestionComercio.enums;

/**
 * Credenciales con que se configuró Mercado Pago. La API es la misma: el
 * ambiente lo define el Access Token que se carga (de prueba o de producción,
 * en "Tus integraciones" de Mercado Pago).
 */
public enum AmbienteMercadoPago implements Descriptible {

    /** Credenciales de prueba: los cobros no mueven dinero real. */
    PRUEBA("Prueba"),

    /** Credenciales de producción: los cobros son reales. */
    PRODUCCION("Producción");

    private final String descripcion;

    AmbienteMercadoPago(String descripcion) {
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
