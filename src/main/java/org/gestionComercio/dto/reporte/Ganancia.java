package org.gestionComercio.dto.reporte;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Lo ganado con un grupo de renglones (un producto, una categoría o todos).
 *
 * @param ventas   lo cobrado por los renglones con costo conocido, con el descuento general ya restado
 * @param costo    lo que costaron esos renglones
 * @param sinCosto lo cobrado por los renglones sin costo registrado: se informa
 *                 aparte, porque no se sabe cuánto se ganó
 */
public record Ganancia(BigDecimal ventas, BigDecimal costo, BigDecimal sinCosto) {

    public static final Ganancia CERO = new Ganancia(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

    /** Negativa si se vendió por debajo del costo. */
    public BigDecimal ganancia() {
        return ventas.subtract(costo);
    }

    /** Ganancia sobre las ventas, como fracción; null si no hay ventas con costo. */
    public BigDecimal margen() {
        return ventas.signum() == 0 ? null : ganancia().divide(ventas, 4, RoundingMode.HALF_UP);
    }

    public Ganancia mas(Ganancia otra) {
        return new Ganancia(ventas.add(otra.ventas), costo.add(otra.costo), sinCosto.add(otra.sinCosto));
    }

    /**
     * Agrupa los renglones por la clave indicada, en el orden en que aparecen.
     *
     * <p>El descuento general de cada venta se reparte entre sus renglones en
     * proporción a su importe. Se redondea el acumulado y no cada parte, así la
     * suma de los renglones da exactamente lo que se cobró.
     *
     * @param renglones los de cada venta, consecutivos y completos
     */
    public static <K> Map<K, Ganancia> agrupar(List<RenglonVendido> renglones, Function<RenglonVendido, K> clave) {

        Map<K, Ganancia> grupos = new LinkedHashMap<>();
        Long venta = null;
        BigDecimal acumulado = BigDecimal.ZERO;
        BigDecimal repartido = BigDecimal.ZERO;

        for (RenglonVendido renglon : renglones) {

            if (!renglon.ventaId().equals(venta)) {
                venta = renglon.ventaId();
                acumulado = BigDecimal.ZERO;
                repartido = BigDecimal.ZERO;
            }

            acumulado = acumulado.add(renglon.importe());
            BigDecimal hastaAca = renglon.subtotalVenta().signum() == 0
                    ? BigDecimal.ZERO
                    : acumulado.multiply(renglon.totalVenta())
                            .divide(renglon.subtotalVenta(), 2, RoundingMode.HALF_UP);
            BigDecimal cobrado = hastaAca.subtract(repartido);
            repartido = hastaAca;

            grupos.merge(clave.apply(renglon), de(renglon, cobrado), Ganancia::mas);
        }

        return grupos;
    }

    private static Ganancia de(RenglonVendido renglon, BigDecimal cobrado) {

        if (renglon.costoUnitario() == null) {
            return new Ganancia(BigDecimal.ZERO, BigDecimal.ZERO, cobrado);
        }

        BigDecimal costo = renglon.cantidad().multiply(renglon.costoUnitario()).setScale(2, RoundingMode.HALF_UP);

        return new Ganancia(cobrado, costo, BigDecimal.ZERO);
    }

    /** Los grupos de mayor a menor ganancia. */
    public static <K> List<Map.Entry<K, Ganancia>> ordenar(Map<K, Ganancia> grupos) {
        List<Map.Entry<K, Ganancia>> ordenados = new ArrayList<>(grupos.entrySet());
        ordenados.sort((a, b) -> b.getValue().ganancia().compareTo(a.getValue().ganancia()));
        return ordenados;
    }
}
