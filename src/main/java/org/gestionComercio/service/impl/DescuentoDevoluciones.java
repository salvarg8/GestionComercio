package org.gestionComercio.service.impl;

import org.gestionComercio.dto.reporte.Ganancia;
import org.gestionComercio.dto.reporte.ProductoVendido;
import org.gestionComercio.dto.venta.VentasPorCaja;
import org.gestionComercio.entity.Caja;
import org.gestionComercio.entity.DetalleDevolucion;
import org.gestionComercio.entity.Devolucion;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.entity.Usuario;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Descuenta las devoluciones de los totales de ventas. Una devolución cuenta
 * en la fecha en que se hizo, no en la de la venta: los reportes de períodos
 * anteriores no cambian.
 */
final class DescuentoDevoluciones {

    private DescuentoDevoluciones() {
    }

    /** Suma lo devuelto por la clave indicada (el día, el vendedor…). */
    static <K> Map<K, BigDecimal> agrupar(List<Devolucion> devoluciones, Function<Devolucion, K> clave) {

        Map<K, BigDecimal> grupos = new LinkedHashMap<>();
        devoluciones.forEach(d -> grupos.merge(clave.apply(d), d.getImporte(), BigDecimal::add));
        return grupos;
    }

    /**
     * Resta a cada caja lo devuelto en ella. Una devolución hecha sin caja se
     * resta a lo vendido sin caja por el vendedor de la venta.
     *
     * @param usuarioId responsable de las cajas (o vendedor); null para todos
     */
    static List<VentasPorCaja> porCaja(List<VentasPorCaja> ventas, List<Devolucion> devoluciones, Long usuarioId) {

        List<VentasPorCaja> resultado = new ArrayList<>(ventas);

        for (Devolucion devolucion : devoluciones) {

            Caja caja = devolucion.getCaja();
            Usuario responsable = caja == null ? devolucion.getVenta().getUsuario() : caja.getUsuario();

            if (usuarioId != null && !usuarioId.equals(responsable.getId())) {
                continue;
            }

            String nombre = responsable.getNombre() + " " + responsable.getApellido();
            VentasPorCaja resta = caja == null
                    ? new VentasPorCaja(nombre, 0L, devolucion.getImporte().negate())
                    : new VentasPorCaja(caja.getId(), nombre, caja.getEstadoCaja(), caja.getFechaApertura(), 0L,
                            devolucion.getImporte().negate());

            sumar(resultado, resta);
        }

        return resultado;
    }

    private static void sumar(List<VentasPorCaja> ventas, VentasPorCaja resta) {

        for (int i = 0; i < ventas.size(); i++) {

            VentasPorCaja v = ventas.get(i);
            boolean misma = v.sinCaja()
                    ? resta.sinCaja() && v.usuarioNombreCompleto().equals(resta.usuarioNombreCompleto())
                    : v.cajaId().equals(resta.cajaId());

            if (misma) {
                ventas.set(i, new VentasPorCaja(v.cajaId(), v.usuarioNombreCompleto(), v.estadoCaja(),
                        v.fechaApertura(), v.cantidad(), v.total().add(resta.total())));
                return;
            }
        }

        ventas.add(resta);
    }

    /** Resta las cantidades y los importes (antes del descuento) y vuelve a ordenar por cantidad. */
    static List<ProductoVendido> porProducto(List<ProductoVendido> vendidos, List<Devolucion> devoluciones) {

        Map<Long, ProductoVendido> productos = new LinkedHashMap<>();
        vendidos.forEach(p -> productos.put(p.productoId(), p));

        for (Devolucion devolucion : devoluciones) {
            for (DetalleDevolucion d : devolucion.getDetalles()) {
                Producto p = d.getDetalleVenta().getProducto();
                productos.merge(p.getId(),
                        new ProductoVendido(p.getId(), p.getCodigo(), p.getNombre(), p.getUnidadMedida(),
                                d.getCantidad().negate(), d.getSubtotal().negate()),
                        (a, b) -> new ProductoVendido(a.productoId(), a.codigo(), a.nombre(), a.unidadMedida(),
                                a.cantidad().add(b.cantidad()), a.importe().add(b.importe())));
            }
        }

        return productos.values().stream()
                // Todo lo vendido en el período se devolvió: no queda nada que mostrar.
                .filter(p -> p.cantidad().signum() != 0 || p.importe().signum() != 0)
                .sorted(Comparator.comparing(ProductoVendido::cantidad).reversed()
                        .thenComparing(Comparator.comparing(ProductoVendido::importe).reversed())
                        .thenComparing(p -> Objects.toString(p.nombre(), "")))
                .toList();
    }

    /**
     * Resta la ganancia de lo devuelto. El costo se resta sólo si el producto
     * volvió al stock: si volvió roto, la venta se deshizo pero el costo se
     * perdió.
     */
    static <K> void ganancia(Map<K, Ganancia> grupos, List<Devolucion> devoluciones, Function<Producto, K> clave) {

        for (Devolucion devolucion : devoluciones) {
            for (DetalleDevolucion d : devolucion.getDetalles()) {

                BigDecimal costoUnitario = d.getDetalleVenta().getCostoUnitario();
                Ganancia resta;

                if (costoUnitario == null) {
                    resta = new Ganancia(BigDecimal.ZERO, BigDecimal.ZERO, d.getImporte().negate());
                } else {
                    BigDecimal costo = d.isReingresaStock()
                            ? d.getCantidad().multiply(costoUnitario).setScale(2, RoundingMode.HALF_UP)
                            : BigDecimal.ZERO;
                    resta = new Ganancia(d.getImporte().negate(), costo.negate(), BigDecimal.ZERO);
                }

                grupos.merge(clave.apply(d.getDetalleVenta().getProducto()), resta, Ganancia::mas);
            }
        }
    }

}
