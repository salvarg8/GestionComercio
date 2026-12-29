package org.gestionComercio.enums;

/**
 * Cómo va el reembolso parcial de un cobro con QR que hay que hacer por una
 * devolución. El reembolso total, al anular la venta, lo sigue
 * {@link EstadoCobroQr}.
 */
public enum EstadoReembolso implements Descriptible {

    /** Hay que pedirlo, o se pidió y no se sabe si Mercado Pago lo recibió. */
    PENDIENTE("Pendiente"),

    /** Mercado Pago lo recibió y todavía no lo terminó. */
    EN_PROCESO("En proceso"),

    /** Mercado Pago devolvió el dinero. */
    DEVUELTO("Devuelto"),

    /** Mercado Pago no lo hizo: hay que volver a pedirlo. */
    RECHAZADO("Rechazado");

    private final String descripcion;

    EstadoReembolso(String descripcion) {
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
