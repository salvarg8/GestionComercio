package org.gestionComercio.controller.venta;

import org.gestionComercio.enums.FormaPago;

import java.util.ArrayList;
import java.util.List;

/**
 * Una opción del combo de forma de pago del punto de venta. Mercado Pago se
 * ofrece de dos maneras cuando esta PC puede cobrar con QR: con verificación
 * automática del pago, o manual (el vendedor controla el pago por fuera),
 * como se decidió en COM45. Las dos se registran con forma de pago Mercado
 * Pago; la venta con QR queda asociada a su cobro.
 *
 * @param conQr true si se cobra con QR y se espera la confirmación de Mercado Pago
 */
record OpcionPago(FormaPago formaPago, boolean conQr, String descripcion) {

    static final String MERCADO_PAGO_QR = "Mercado Pago QR (verificación automática)";
    static final String MERCADO_PAGO_MANUAL = "Mercado Pago (manual, sin verificación)";

    static OpcionPago de(FormaPago formaPago) {
        return new OpcionPago(formaPago, false, formaPago.getDescripcion());
    }

    /**
     * Las formas de pago del punto de venta. Con el cobro con QR disponible,
     * Mercado Pago aparece primero con QR y después manual.
     */
    static List<OpcionPago> delPuntoDeVenta(boolean qrDisponible) {

        List<OpcionPago> opciones = new ArrayList<>();

        for (FormaPago forma : FormaPago.delPuntoDeVenta()) {
            if (forma == FormaPago.MERCADO_PAGO && qrDisponible) {
                opciones.add(new OpcionPago(forma, true, MERCADO_PAGO_QR));
                opciones.add(new OpcionPago(forma, false, MERCADO_PAGO_MANUAL));
            } else {
                opciones.add(de(forma));
            }
        }

        return opciones;
    }

    /**
     * La opción que corresponde a la forma de pago por defecto de la
     * configuración: Mercado Pago es con QR si está disponible.
     *
     * @return la primera opción con esa forma de pago, o efectivo si no está entre las opciones
     */
    static OpcionPago porDefecto(List<OpcionPago> opciones, FormaPago preferida) {

        return opciones.stream()
                .filter(o -> o.formaPago() == preferida)
                .findFirst()
                .or(() -> opciones.stream().filter(o -> o.formaPago() == FormaPago.EFECTIVO).findFirst())
                .orElse(opciones.isEmpty() ? null : opciones.get(0));
    }

    boolean efectivo() {
        return formaPago == FormaPago.EFECTIVO;
    }

    @Override
    public String toString() {
        return descripcion;
    }

}
