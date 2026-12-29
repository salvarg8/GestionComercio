package org.gestionComercio.enums;

import java.math.BigDecimal;

/**
 * Tipo de un movimiento de cuenta corriente. Cada tipo define el signo de su
 * importe: los que suman deuda son positivos y los que la descuentan,
 * negativos.
 */
public enum TipoMovimientoCuentaCorriente implements Descriptible {

    VENTA("Venta", 1),
    PAGO("Pago", -1),
    ANULACION_VENTA("Anulación de venta", -1),
    ANULACION_PAGO("Anulación de pago", 1),
    RECARGO("Recargo", 1),
    /** Parte de una venta que el cliente devolvió. */
    DEVOLUCION_VENTA("Devolución de venta", -1);

    private final String descripcion;

    /** 1 si el movimiento suma deuda; -1 si la descuenta. */
    private final int signo;

    TipoMovimientoCuentaCorriente(String descripcion, int signo) {
        this.descripcion = descripcion;
        this.signo = signo;
    }

    @Override
    public String getDescripcion() {
        return descripcion;
    }

    /** @return true si el movimiento suma deuda al cliente. */
    public boolean sumaDeuda() {
        return signo > 0;
    }

    /** @return true si el importe tiene el signo de este tipo (nunca cero). */
    public boolean admiteImporte(BigDecimal importe) {
        return importe != null && importe.signum() == signo;
    }

    /** @return true si es la anulación de otro movimiento. */
    public boolean esAnulacion() {
        return this == ANULACION_VENTA || this == ANULACION_PAGO;
    }

    /** @return true si el movimiento corresponde a una venta (el de la venta, su anulación o una devolución). */
    public boolean esDeVenta() {
        return this == VENTA || this == ANULACION_VENTA || this == DEVOLUCION_VENTA;
    }

    /**
     * El tipo del movimiento que anula a uno de este tipo; null si no se
     * puede anular (las anulaciones, los recargos y las devoluciones).
     */
    public TipoMovimientoCuentaCorriente anulacion() {
        return switch (this) {
            case VENTA -> ANULACION_VENTA;
            case PAGO -> ANULACION_PAGO;
            case ANULACION_VENTA, ANULACION_PAGO, RECARGO, DEVOLUCION_VENTA -> null;
        };
    }

    @Override
    public String toString() {
        return descripcion;
    }

}
