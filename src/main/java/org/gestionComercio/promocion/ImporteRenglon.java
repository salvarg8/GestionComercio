package org.gestionComercio.promocion;

import org.gestionComercio.entity.DetalleVenta;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.util.CantidadUtils;

import java.math.BigDecimal;
import java.util.List;

/**
 * Lo que vale un renglón de una venta con la promoción que le corresponde.
 *
 * <p>Se aplica una sola: la que más descuenta (a igual descuento, la más
 * antigua). Las de unidades (2x1, segunda unidad) cuentan las del mismo
 * producto y no valen para lo que se vende por peso, volumen o largo.
 *
 * @param bruto     sin la promoción
 * @param descuento lo que descuenta la promoción; cero si no se aplica ninguna
 * @param promocion su nombre; null si no se aplica ninguna
 */
public record ImporteRenglon(BigDecimal bruto, BigDecimal descuento, String promocion) {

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

    /** @param importeEtiqueta el de la etiqueta de balanza; null si vale cantidad × precio */
    public static ImporteRenglon calcular(List<ReglaPromocion> promociones, ProductoVendido producto,
                                          BigDecimal cantidad, BigDecimal precio, BigDecimal importeEtiqueta) {

        BigDecimal bruto = DetalleVenta.calcularSubtotal(cantidad, precio, importeEtiqueta);
        BigDecimal unidades = producto.seCuenta() && importeEtiqueta == null && CantidadUtils.esEntera(cantidad)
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

        return new ImporteRenglon(bruto, mayor, mejor == null ? null : mejor.nombre());
    }

}
