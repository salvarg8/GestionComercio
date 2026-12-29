package org.gestionComercio.enums;

import java.util.Arrays;

public enum FormaPago implements Descriptible {

    EFECTIVO("Efectivo"),
    TARJETA_DEBITO("Tarjeta de débito"),
    TARJETA_CREDITO("Tarjeta de crédito"),
    TRANSFERENCIA("Transferencia"),
    MERCADO_PAGO("Mercado Pago"),
    CUENTA_CORRIENTE("Cuenta corriente"),

    /** Lo devuelto de otra venta, usado como pago (un cambio). No se elige: sale de una devolución. */
    CREDITO_DEVOLUCION("Crédito por devolución");

    private final String descripcion;

    FormaPago(String descripcion) {
        this.descripcion = descripcion;
    }

    @Override
    public String getDescripcion() {
        return descripcion;
    }

    /**
     * Formas de pago que se pueden configurar como la forma de pago por defecto
     * del punto de venta. Cuenta corriente no está: exige elegir un cliente en
     * cada venta, así que el punto de venta la ofrece aparte y nunca preelegida.
     */
    public static FormaPago[] delPuntoDeVenta() {
        return new FormaPago[]{EFECTIVO, TARJETA_DEBITO, TARJETA_CREDITO, TRANSFERENCIA, MERCADO_PAGO};
    }

    /** Con las que se puede pagar una compra: todas menos el crédito por devolución. */
    public static FormaPago[] deCompras() {
        return Arrays.stream(values()).filter(f -> f != CREDITO_DEVOLUCION).toArray(FormaPago[]::new);
    }

    @Override
    public String toString() {
        return descripcion;
    }

}
