package org.gestionComercio.promocion;

import org.gestionComercio.entity.DetalleVenta;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.precio.PreciosLista;
import org.gestionComercio.precio.PreciosLista.Presupuestado;
import org.gestionComercio.util.CantidadUtils;

import java.math.BigDecimal;
import java.util.List;

/**
 * Lo que vale un renglón de una venta con la lista de precios del cliente y la
 * promoción que le corresponde (que se calcula sobre el precio de la lista).
 *
 * <p>Se aplica una sola: la que más descuenta (a igual descuento, la más
 * antigua). Las de unidades (2x1, segunda unidad) cuentan las del mismo
 * producto y no valen para lo que se vende por peso, volumen o largo.
 *
 * <p>Con un presupuesto vigente, sus productos valen lo que se ofreció, también
 * la promoción. Si se cambia la cantidad se mantiene el precio unitario y se
 * aplican las promociones de hoy.
 *
 * @param precio    el unitario que se cobra: el de la lista o el de venta
 * @param bruto     sin la promoción
 * @param descuento lo que descuenta la promoción; cero si no se aplica ninguna
 * @param promocion su nombre; null si no se aplica ninguna
 */
public record ImporteRenglon(BigDecimal precio, BigDecimal bruto, BigDecimal descuento, String promocion) {

    /** Lo que se necesita saber del producto. */
    public record ProductoVendido(Long id, Long categoriaId, Long marcaId, UnidadMedida unidad) {

        public static ProductoVendido de(Producto p) {
            return new ProductoVendido(p.getId(),
                    p.getCategoria() == null ? null : p.getCategoria().getId(),
                    p.getMarca() == null ? null : p.getMarca().getId(),
                    p.getUnidadMedida());
        }

        private boolean seCuenta() {
            return unidad == null || unidad.getMagnitud() == null;
        }
    }

    /** Lo que se cobra. */
    public BigDecimal subtotal() {
        return bruto.subtract(descuento);
    }

    /**
     * @param precioVenta    el del producto
     * @param importeEtiqueta el de la etiqueta de balanza; null si vale cantidad × precio. La balanza
     *                        imprime con el precio de venta: si la lista tiene otro, no se usa.
     */
    public static ImporteRenglon calcular(List<ReglaPromocion> promociones, PreciosLista lista,
                                          ProductoVendido producto, BigDecimal cantidad, BigDecimal precioVenta,
                                          BigDecimal importeEtiqueta) {

        // Lo de una etiqueta de balanza con importe se pesó ahora: no es lo presupuestado.
        Presupuestado ofrecido = importeEtiqueta == null ? lista.presupuestado(producto.id()) : null;

        if (ofrecido != null && ofrecido.cantidad().compareTo(cantidad) == 0) {
            return new ImporteRenglon(ofrecido.precio(), ofrecido.bruto(), ofrecido.descuento(),
                    ofrecido.promocion());
        }

        BigDecimal precio = ofrecido != null ? ofrecido.precio() : lista.precioDeLista(producto.id(), precioVenta);
        BigDecimal importeFijo = importeEtiqueta != null && precio.compareTo(precioVenta) == 0
                ? importeEtiqueta : null;
        BigDecimal bruto = DetalleVenta.calcularSubtotal(cantidad, precio, importeFijo);
        BigDecimal unidades = producto.seCuenta() && importeFijo == null && CantidadUtils.esEntera(cantidad)
                ? cantidad : null;

        ReglaPromocion mejor = null;
        BigDecimal mayor = BigDecimal.ZERO.setScale(2);

        for (ReglaPromocion promocion : promociones) {

            if (!promocion.alcanza(producto)) {
                continue;
            }

            BigDecimal descuento = promocion.descuento(bruto, unidades, precio);
            int comparacion = descuento.compareTo(mayor);

            if (comparacion > 0 || (comparacion == 0 && mejor != null && promocion.id() < mejor.id())) {
                mejor = promocion;
                mayor = descuento;
            }
        }

        return new ImporteRenglon(precio, bruto, mayor, mejor == null ? null : mejor.nombre());
    }

}
