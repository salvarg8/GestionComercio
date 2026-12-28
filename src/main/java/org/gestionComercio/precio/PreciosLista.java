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
 * @param presupuestados lo ofrecido en el presupuesto que se está vendiendo, por id de producto: vale en
 *                   lugar de todo lo demás. Vacío si no se vende un presupuesto o si ya venció.
 */
public record PreciosLista(String nombre, BigDecimal porcentaje, Redondeo redondeo, Map<Long, BigDecimal> fijos,
                           Map<Long, Presupuestado> presupuestados) {

    /**
     * Un renglón de un presupuesto vigente.
     *
     * @param bruto     sin la promoción
     * @param descuento lo que descontaba la promoción; cero si no tenía
     */
    public record Presupuestado(BigDecimal cantidad, BigDecimal precio, BigDecimal bruto, BigDecimal descuento,
                                String promocion) {
    }

    private static final BigDecimal CIEN = new BigDecimal("100");

    /** El precio de venta de cada producto, sin cambios. */
    public static final PreciosLista SIN_LISTA =
            new PreciosLista(null, BigDecimal.ZERO, Redondeo.SIN_REDONDEO, Map.of());

    public PreciosLista {
        redondeo = redondeo == null ? Redondeo.SIN_REDONDEO : redondeo;
        fijos = Map.copyOf(fijos);
        presupuestados = Map.copyOf(presupuestados);
    }

    public PreciosLista(String nombre, BigDecimal porcentaje, Redondeo redondeo, Map<Long, BigDecimal> fijos) {
        this(nombre, porcentaje, redondeo, fijos, Map.of());
    }

    /** Los mismos precios, pero respetando los del presupuesto para sus productos. */
    public PreciosLista conPresupuesto(Map<Long, Presupuestado> renglones) {
        return new PreciosLista(nombre, porcentaje, redondeo, fijos, renglones);
    }

    /** @return true si se respetan los precios de un presupuesto */
    public boolean esPresupuesto() {
        return !presupuestados.isEmpty();
    }

    /** @return null si el producto no está en el presupuesto */
    public Presupuestado presupuestado(Long productoId) {
        return productoId == null ? null : presupuestados.get(productoId);
    }

    /** @return true si se usa una lista, y no el precio de venta */
    public boolean esLista() {
        return nombre != null;
    }

    /** El del presupuesto si el producto está en él; si no, el de la lista. */
    public BigDecimal precio(Long productoId, BigDecimal precioVenta) {
        Presupuestado renglon = presupuestado(productoId);
        return renglon != null ? renglon.precio() : precioDeLista(productoId, precioVenta);
    }

    /** El fijo del producto o, si no tiene, el calculado con el porcentaje. */
    public BigDecimal precioDeLista(Long productoId, BigDecimal precioVenta) {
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
