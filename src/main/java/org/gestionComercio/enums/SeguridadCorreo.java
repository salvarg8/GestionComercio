package org.gestionComercio.enums;

/** Cómo se cifra la conexión con el servidor de correo. Sin cifrar no se admite. */
public enum SeguridadCorreo implements Descriptible {

    STARTTLS("STARTTLS (puerto 587)", 587),

    SSL("SSL/TLS (puerto 465)", 465);

    private final String descripcion;
    private final int puertoHabitual;

    SeguridadCorreo(String descripcion, int puertoHabitual) {
        this.descripcion = descripcion;
        this.puertoHabitual = puertoHabitual;
    }

    @Override
    public String getDescripcion() {
        return descripcion;
    }

    public int getPuertoHabitual() {
        return puertoHabitual;
    }

    @Override
    public String toString() {
        return descripcion;
    }
}
