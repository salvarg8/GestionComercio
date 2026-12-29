package org.gestionComercio.service.impl;

import org.gestionComercio.dto.cuentacorriente.MovimientoImputable;
import org.gestionComercio.enums.TipoMovimientoCuentaCorriente;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Imputa los pagos de una cuenta corriente a sus deudas, de la más vieja a la
 * más nueva.
 *
 * <p>Los pagos se hacen contra el saldo total, no contra una venta: lo pagado
 * (los pagos que no se anularon) cubre primero la deuda más antigua (ventas no
 * anuladas y recargos, por fecha) y sigue con la siguiente. Una venta queda
 * pagada cuando está cubierta por completo; lo que sobra después de cubrir
 * todo es saldo a favor y cubre las deudas que vengan.
 *
 * <p>No guarda nada: se recalcula con el libro completo después de cada
 * operación. Así, anular un pago vuelve a dejar pendientes las ventas que ya
 * no alcanza a cubrir, y anular una venta libera lo que tenía imputado para
 * las siguientes (o lo deja como saldo a favor). Lo mismo pasa con la parte de
 * una venta que el cliente devolvió.
 */
final class ImputacionCuentaCorriente {

    private ImputacionCuentaCorriente() {
    }

    /**
     * @param pendientePorVenta lo que falta pagar de cada venta no anulada, por id
     *                          de venta, en el orden en que se imputaron; cero si
     *                          está cubierta
     * @param saldoAFavor       lo pagado que no cubrió ninguna deuda; cero o positivo
     */
    record Resultado(Map<Long, BigDecimal> pendientePorVenta, BigDecimal saldoAFavor) {

        /** @return los ids de las ventas cubiertas por completo */
        Set<Long> pagadas() {
            return conPendiente(false);
        }

        /** @return los ids de las ventas con algo por pagar */
        Set<Long> pendientes() {
            return conPendiente(true);
        }

        private Set<Long> conPendiente(boolean pendiente) {
            return pendientePorVenta.entrySet().stream()
                    .filter(e -> (e.getValue().signum() > 0) == pendiente)
                    .map(Map.Entry::getKey)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
        }
    }

    /**
     * @param movimientos todo el libro de un cliente, guardado (con id), en cualquier orden
     */
    static Resultado imputar(List<MovimientoImputable> movimientos) {

        // Un movimiento anulado y su anulación se cancelan: ninguno de los dos cuenta.
        Set<Long> anulados = movimientos.stream()
                .filter(MovimientoImputable::esAnulacion)
                .map(MovimientoImputable::movimientoAnuladoId)
                .collect(Collectors.toSet());

        List<MovimientoImputable> vigentes = movimientos.stream()
                .filter(m -> !m.esAnulacion() && !anulados.contains(m.id()))
                .sorted(Comparator.comparing(MovimientoImputable::fecha)
                        .thenComparing(MovimientoImputable::id,
                                Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        // Lo pagado: los pagos vigentes (su importe es negativo).
        BigDecimal disponible = vigentes.stream()
                .filter(m -> m.tipo() == TipoMovimientoCuentaCorriente.PAGO)
                .map(m -> m.importe().negate())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // Lo devuelto de cada venta achica esa deuda; no es un pago que pueda cubrir otra.
        Map<Long, BigDecimal> devuelto = new HashMap<>();

        vigentes.stream()
                .filter(m -> m.tipo() == TipoMovimientoCuentaCorriente.DEVOLUCION_VENTA)
                .forEach(m -> devuelto.merge(m.ventaId(), m.importe().negate(), BigDecimal::add));

        Map<Long, BigDecimal> pendientePorVenta = new LinkedHashMap<>();

        // Las deudas (ventas y recargos), de la más vieja a la más nueva.
        for (MovimientoImputable deuda : vigentes) {

            if (!deuda.tipo().sumaDeuda()) {
                continue;
            }

            BigDecimal importe = deuda.tipo() == TipoMovimientoCuentaCorriente.VENTA
                    ? deuda.importe().subtract(devuelto.getOrDefault(deuda.ventaId(), BigDecimal.ZERO))
                    : deuda.importe();
            BigDecimal imputado = importe.min(disponible);
            disponible = disponible.subtract(imputado);

            if (deuda.tipo() == TipoMovimientoCuentaCorriente.VENTA) {
                Long ventaId = Objects.requireNonNull(deuda.ventaId(), "Movimiento de venta sin venta.");
                pendientePorVenta.put(ventaId, importe.subtract(imputado));
            }
        }

        return new Resultado(pendientePorVenta, disponible);
    }

}
