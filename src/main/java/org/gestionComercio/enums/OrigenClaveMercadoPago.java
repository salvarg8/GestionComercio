package org.gestionComercio.enums;

/** De dónde toma esta PC la clave con que se cifra el Access Token de Mercado Pago. */
public enum OrigenClaveMercadoPago implements Descriptible {

    /** Variable de entorno MERCADOPAGO_CLAVE_TOKEN (o propiedad mercadopago.clave-token): tiene prioridad. */
    VARIABLE_ENTORNO("Variable de entorno MERCADOPAGO_CLAVE_TOKEN"),

    /** Cargada desde la pantalla y guardada en el perfil de Windows del usuario de esta PC. */
    ESTA_PC("Guardada en esta PC"),

    SIN_CONFIGURAR("Sin configurar en esta PC");

    private final String descripcion;

    OrigenClaveMercadoPago(String descripcion) {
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
