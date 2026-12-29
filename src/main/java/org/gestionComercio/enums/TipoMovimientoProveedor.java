package org.gestionComercio.enums;

import java.math.BigDecimal;

/**
 * Tipo de un movimiento de la cuenta de un proveedor. Los que suman deuda del
 * comercio tienen importe positivo y los que la descuentan, negativo.
 */
public enum TipoMovimientoProveedor implements Descriptible {

    COMPRA("Compra", 1),
    PAGO("Pago", -1),
    ANULACION_COMPRA("Anulación de compra", -1),
    ANULACION_PAGO("Anulación de pago", 1),
    /** Lo que se le debía al proveedor antes de llevar su cuenta en el sistema. */
    DEUDA_ANTERIOR("Deuda anterior", 1),
    ANULACION_DEUDA("Anulación de deuda", -1);

    private final String descripcion;
    private final int signo;

    TipoMovimientoProveedor(String descripcion, int signo) {
        this.descripcion = descripcion;
        this.signo = signo;
    }

    @Override
    public String getDescripcion() {
        return descripcion;
    }

    public boolean admiteImporte(BigDecimal importe) {
        return importe != null && importe.signum() == signo;
    }

    /** @return true si es una deuda que hay que pagar (no la anulación de un pago). */
    public boolean esDeuda() {
        return this == COMPRA || this == DEUDA_ANTERIOR;
    }

    /** @return el tipo del movimiento que lo anula; null si no se puede anular */
    public TipoMovimientoProveedor anulacion() {
        return switch (this) {
            case COMPRA -> ANULACION_COMPRA;
            case PAGO -> ANULACION_PAGO;
            case DEUDA_ANTERIOR -> ANULACION_DEUDA;
            case ANULACION_COMPRA, ANULACION_PAGO, ANULACION_DEUDA -> null;
        };
    }

    @Override
    public String toString() {
        return descripcion;
    }

}
