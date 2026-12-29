package org.gestionComercio.util;

import org.gestionComercio.enums.FormaPago;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Cuánto le corresponde al cliente por lo que devuelve de una venta. Lo usan
 * la pantalla, para mostrarlo antes de confirmar, y el servicio.
 *
 * <p>Siempre se calcula sobre lo devuelto acumulado y se resta lo de las
 * devoluciones anteriores: así, devolver la venta en varias veces da
 * exactamente su total, sin centavos de diferencia.
 */
public final class CalculoDevolucion {

    private CalculoDevolucion() {
    }

    /** Una parte del total, con su forma de pago. */
    public record Parte(FormaPago formaPago, BigDecimal importe) {
    }

    /**
     * Lo que vale la cantidad que se devuelve de un renglón, antes del
     * descuento de la venta.
     *
     * @param vendida         cantidad vendida en el renglón
     * @param subtotalRenglon su importe en la venta
     * @param yaDevuelta      cantidad devuelta antes
     * @param devuelta        cantidad que se devuelve ahora
     */
    public static BigDecimal subtotal(BigDecimal vendida, BigDecimal subtotalRenglon,
                                      BigDecimal yaDevuelta, BigDecimal devuelta) {
        return proporcion(subtotalRenglon, yaDevuelta.add(devuelta), vendida)
                .subtract(proporcion(subtotalRenglon, yaDevuelta, vendida));
    }

    /**
     * El importe de la devolución, con su parte del descuento de la venta.
     *
     * @param subtotalVenta    suma de los renglones de la venta
     * @param descuentoVenta   descuento de la venta
     * @param subtotalAnterior suma de los subtotales de las devoluciones anteriores
     * @param importeAnterior  suma de los importes de las devoluciones anteriores
     * @param subtotal         subtotal de lo que se devuelve ahora
     */
    public static BigDecimal importe(BigDecimal subtotalVenta, BigDecimal descuentoVenta,
                                     BigDecimal subtotalAnterior, BigDecimal importeAnterior, BigDecimal subtotal) {

        BigDecimal acumulado = subtotalAnterior.add(subtotal);

        return acumulado.subtract(proporcion(descuentoVenta, acumulado, subtotalVenta))
                .subtract(importeAnterior)
                .max(BigDecimal.ZERO)
                .min(subtotal)
                .setScale(2, RoundingMode.HALF_UP);
    }

    /** Reparte el importe entre los renglones en proporción a sus subtotales; las partes suman el importe. */
    public static List<BigDecimal> repartir(BigDecimal importe, List<BigDecimal> subtotales) {

        BigDecimal total = subtotales.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        List<BigDecimal> partes = new ArrayList<>();
        BigDecimal acumulado = BigDecimal.ZERO;
        BigDecimal repartido = BigDecimal.ZERO.setScale(2);

        for (BigDecimal subtotal : subtotales) {
            acumulado = acumulado.add(subtotal);
            BigDecimal hastaAca = proporcion(importe, acumulado, total);
            partes.add(hastaAca.subtract(repartido));
            repartido = hastaAca;
        }

        return partes;
    }

    /**
     * Con qué se le devuelve el dinero al cliente: con lo mismo que pagó,
     * primero el efectivo y sin pasar de lo que pagó con cada forma de pago.
     *
     * @param pagos      con qué se pagó la venta
     * @param anteriores lo ya reintegrado en devoluciones anteriores
     * @param importe    lo que se devuelve ahora
     */
    public static List<Parte> reintegros(List<Parte> pagos, List<Parte> anteriores, BigDecimal importe) {

        Map<FormaPago, BigDecimal> disponible = new EnumMap<>(FormaPago.class);
        pagos.forEach(p -> disponible.merge(p.formaPago(), p.importe(), BigDecimal::add));
        anteriores.forEach(r -> disponible.computeIfPresent(r.formaPago(), (f, d) -> d.subtract(r.importe())));

        List<Parte> partes = new ArrayList<>();
        BigDecimal falta = importe;

        // EnumMap recorre en el orden del enum, que empieza por el efectivo.
        for (Map.Entry<FormaPago, BigDecimal> forma : disponible.entrySet()) {

            BigDecimal parte = forma.getValue().min(falta);

            if (parte.signum() > 0) {
                partes.add(new Parte(forma.getKey(), parte));
                falta = falta.subtract(parte);
            }
        }

        if (falta.signum() > 0) {
            throw new IllegalArgumentException("Lo que se devuelve supera lo que se pagó.");
        }

        return partes;
    }

    /** total × parte / entero con dos decimales; el total completo si la parte es el entero. */
    private static BigDecimal proporcion(BigDecimal total, BigDecimal parte, BigDecimal entero) {
        return entero.signum() == 0
                ? BigDecimal.ZERO.setScale(2)
                : total.multiply(parte).divide(entero, 2, RoundingMode.HALF_UP);
    }

}
