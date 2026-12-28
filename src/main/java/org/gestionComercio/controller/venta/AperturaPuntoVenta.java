package org.gestionComercio.controller.venta;

import org.gestionComercio.dto.venta.CreditoDevolucion;

/**
 * Con qué se abre el punto de venta desde otra pantalla.
 *
 * @param credito       lo que el cliente tiene a favor por un cambio; o null
 * @param presupuestoId el presupuesto que se quiere convertir en venta; o null
 * @param presupuestar  true si se va a armar un presupuesto: no hace falta caja abierta
 */
public record AperturaPuntoVenta(CreditoDevolucion credito, Long presupuestoId, boolean presupuestar) {

    public static AperturaPuntoVenta conCredito(CreditoDevolucion credito) {
        return new AperturaPuntoVenta(credito, null, false);
    }

    public static AperturaPuntoVenta convertir(Long presupuestoId) {
        return new AperturaPuntoVenta(null, presupuestoId, false);
    }

    public static AperturaPuntoVenta nuevoPresupuesto() {
        return new AperturaPuntoVenta(null, null, true);
    }

}
