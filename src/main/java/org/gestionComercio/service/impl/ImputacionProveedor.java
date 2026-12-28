package org.gestionComercio.service.impl;

import org.gestionComercio.entity.MovimientoProveedor;
import org.gestionComercio.enums.TipoMovimientoProveedor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Qué deudas de un proveedor cubren los pagos. Se calcula cada vez a partir
 * del libro: no se guarda, así no puede quedar distinto de los movimientos.
 */
final class ImputacionProveedor {

    private ImputacionProveedor() {
    }

    /** Ids de los movimientos anulados. */
    static Set<Long> anulados(List<MovimientoProveedor> movimientos) {
        return movimientos.stream()
                .filter(m -> m.getMovimientoAnulado() != null)
                .map(m -> m.getMovimientoAnulado().getId())
                .collect(Collectors.toSet());
    }

    /**
     * Lo que falta pagar de cada deuda vigente (cero si está pagada), en el
     * orden en que se pagan: la que vence antes primero; las que no tienen
     * vencimiento, por su fecha.
     *
     * @param movimientos los de un solo proveedor
     */
    static Map<MovimientoProveedor, BigDecimal> pendientes(List<MovimientoProveedor> movimientos) {

        Set<Long> anulados = anulados(movimientos);

        BigDecimal disponible = movimientos.stream()
                .filter(m -> m.getTipo() == TipoMovimientoProveedor.PAGO && !anulados.contains(m.getId()))
                .map(m -> m.getImporte().negate())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<MovimientoProveedor> deudas = movimientos.stream()
                .filter(m -> m.getTipo().esDeuda() && !anulados.contains(m.getId()))
                .sorted(Comparator.comparing(ImputacionProveedor::orden).thenComparing(MovimientoProveedor::getId))
                .toList();

        Map<MovimientoProveedor, BigDecimal> pendientes = new LinkedHashMap<>();

        for (MovimientoProveedor deuda : deudas) {
            BigDecimal cubierto = deuda.getImporte().min(disponible);
            pendientes.put(deuda, deuda.getImporte().subtract(cubierto));
            disponible = disponible.subtract(cubierto);
        }

        return pendientes;
    }

    private static LocalDate orden(MovimientoProveedor deuda) {
        return deuda.getVencimiento() != null ? deuda.getVencimiento() : fecha(deuda);
    }

    /** La fecha de la compra (la de la factura) o, si no es de una compra, la del movimiento. */
    static LocalDate fecha(MovimientoProveedor deuda) {
        return (deuda.getCompra() != null ? deuda.getCompra().getFecha() : deuda.getFecha()).toLocalDate();
    }

}
