package org.gestionComercio.precio;

import org.gestionComercio.enums.Redondeo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

/**
 * Los precios de una lista, listos para calcular. Lo usan por igual el
 * carrito, el registro de la venta, el cobro con QR y las etiquetas.
 *
 * @param nombre     null si se usa el precio de venta de cada producto
 * @param porcentaje sobre el precio de venta; cero = el mismo precio
 * @param redondeo   el de la configuración, para los precios calculados
 * @param fijos      precio de los productos que tienen uno fijo, por id
 */
public record PreciosLista(String nombre, BigDecimal porcentaje, Redondeo redondeo, Map<Long, BigDecimal> fijos) {

    private static final BigDecimal CIEN = new BigDecimal("100");

    /** El precio de venta de cada producto, sin cambios. */
    public static final PreciosLista SIN_LISTA =
            new PreciosLista(null, BigDecimal.ZERO, Redondeo.SIN_REDONDEO, Map.of());

    public PreciosLista {
        redondeo = redondeo == null ? Redondeo.SIN_REDONDEO : redondeo;
        fijos = Map.copyOf(fijos);
    }

    /** @return true si se usa una lista, y no el precio de venta */
    public boolean esLista() {
        return nombre != null;
    }

    /** El fijo del producto o, si no tiene, el calculado con el porcentaje. */
    public BigDecimal precio(Long productoId, BigDecimal precioVenta) {
        BigDecimal fijo = productoId == null ? null : fijos.get(productoId);
        return fijo != null ? fijo : calculado(precioVenta);
    }

    /** El precio de venta con el porcentaje de la lista, redondeado como dice la configuración. */
    public BigDecimal calculado(BigDecimal precioVenta) {

        if (precioVenta == null || porcentaje.signum() == 0) {
            return precioVenta;
        }

        return redondeo.precioDeLista(precioVenta.multiply(CIEN.add(porcentaje)).divide(CIEN, 4, RoundingMode.HALF_UP));
    }

}
