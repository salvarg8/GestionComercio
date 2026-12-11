package org.gestionComercio.enums;

import java.util.EnumSet;
import java.util.Set;

/**
 * Estado interno de un cobro con QR de Mercado Pago. Los estados de la order
 * de Mercado Pago se traducen a éstos en el cliente de Mercado Pago.
 *
 * <p>Ciclo normal: CREANDO → ESPERANDO_PAGO → ACREDITADO. Si no se sabe si
 * Mercado Pago creó la order, el cobro queda en RESULTADO_DESCONOCIDO hasta
 * que se vuelve a consultar o a enviar (con la misma clave de idempotencia).
 */
public enum EstadoCobroQr implements Descriptible {

    /** Intento guardado; todavía no se envió a Mercado Pago o no volvió la respuesta. */
    CREANDO("Creando"),

    /** Se envió a Mercado Pago y no hubo respuesta: no se sabe si la order se creó. */
    RESULTADO_DESCONOCIDO("Resultado desconocido"),

    /** Mercado Pago rechazó el pedido: la order no se creó. */
    ERROR("Error"),

    /** Order creada; el cliente todavía no pagó. */
    ESPERANDO_PAGO("Esperando pago"),

    /** Pago acreditado: se puede registrar la venta. */
    ACREDITADO("Acreditado"),

    /** El pago fue rechazado. */
    RECHAZADO("Rechazado"),

    /** La order se canceló antes de que el cliente pagara. */
    CANCELADO("Cancelado"),

    /** Venció el plazo para pagar. */
    VENCIDO("Vencido"),

    /** Se pidió el reembolso y Mercado Pago todavía no lo confirmó. */
    REEMBOLSO_EN_PROCESO("Reembolso en proceso"),

    /** Mercado Pago confirmó la devolución del dinero. */
    REEMBOLSADO("Reembolsado");

    private static final Set<EstadoCobroQr> SIN_ORDER_CONFIRMADA = EnumSet.of(CREANDO, RESULTADO_DESCONOCIDO);

    private static final Set<EstadoCobroQr> FINALES = EnumSet.of(ERROR, RECHAZADO, CANCELADO, VENCIDO, REEMBOLSADO);

    private static final Set<EstadoCobroQr> CON_PAGO = EnumSet.of(ACREDITADO, REEMBOLSO_EN_PROCESO, REEMBOLSADO);

    private final String descripcion;

    EstadoCobroQr(String descripcion) {
        this.descripcion = descripcion;
    }

    @Override
    public String getDescripcion() {
        return descripcion;
    }

    /** @return true si todavía no se sabe si Mercado Pago creó la order. */
    public boolean sinOrderConfirmada() {
        return SIN_ORDER_CONFIRMADA.contains(this);
    }

    /** @return true si el cobro ya no cambia de estado. */
    public boolean esFinal() {
        return FINALES.contains(this);
    }

    /** @return true si hay (o hubo) dinero cobrado: el cobro puede tener venta. */
    public boolean conPago() {
        return CON_PAGO.contains(this);
    }

    /** @return true si hay que seguir consultándolo a Mercado Pago. */
    public boolean pendiente() {
        return this == CREANDO || this == RESULTADO_DESCONOCIDO || this == ESPERANDO_PAGO
                || this == REEMBOLSO_EN_PROCESO;
    }

    /**
     * Si un cobro en este estado puede pasar al indicado según lo que informa
     * Mercado Pago. Los estados finales no cambian, un cobro con order no
     * vuelve a "sin order" y un pago acreditado sólo puede pasar a reembolso.
     */
    public boolean puedePasarA(EstadoCobroQr nuevo) {

        if (nuevo == null || nuevo == this) {
            return false;
        }

        return switch (this) {
            case CREANDO, RESULTADO_DESCONOCIDO -> nuevo != CREANDO;
            case ESPERANDO_PAGO -> !nuevo.sinOrderConfirmada()
                    && nuevo != REEMBOLSO_EN_PROCESO && nuevo != REEMBOLSADO;
            case ACREDITADO -> nuevo == REEMBOLSO_EN_PROCESO || nuevo == REEMBOLSADO;
            // Reembolso rechazado: el dinero sigue cobrado.
            case REEMBOLSO_EN_PROCESO -> nuevo == REEMBOLSADO || nuevo == ACREDITADO;
            case ERROR, RECHAZADO, CANCELADO, VENCIDO, REEMBOLSADO -> false;
        };
    }

    @Override
    public String toString() {
        return descripcion;
    }

}
