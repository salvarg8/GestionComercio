package org.gestionComercio.promocion;

import org.gestionComercio.entity.Promocion;
import org.gestionComercio.enums.TipoPromocion;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Una promoción vigente, con lo necesario para calcularla. La usan igual el
 * servicio de ventas y el punto de venta.
 *
 * @param porcentaje  null en LLEVA_PAGA
 * @param lleva       sólo en LLEVA_PAGA, igual que {@code paga}
 * @param productoId  uno solo de productoId, categoriaId y marcaId no es null
 */
public record ReglaPromocion(Long id, String nombre, TipoPromocion tipo, BigDecimal porcentaje,
                             Integer lleva, Integer paga, Long productoId, Long categoriaId, Long marcaId) {

    private static final BigDecimal CIEN = new BigDecimal("100");
    private static final BigDecimal DOS = new BigDecimal("2");

    public static ReglaPromocion de(Promocion p) {
        return new ReglaPromocion(p.getId(), p.getNombre(), p.getTipo(), p.getPorcentaje(), p.getLleva(), p.getPaga(),
                p.getProducto() == null ? null : p.getProducto().getId(),
                p.getCategoria() == null ? null : p.getCategoria().getId(),
                p.getMarca() == null ? null : p.getMarca().getId());
    }

    boolean alcanza(ImporteRenglon.ProductoVendido producto) {
        return productoId != null ? productoId.equals(producto.id())
                : categoriaId != null ? categoriaId.equals(producto.categoriaId())
                : Objects.requireNonNull(marcaId).equals(producto.marcaId());
    }

    /**
     * Lo que descuenta, sin pasar del importe del renglón.
     *
     * @param importe  lo que vale el renglón sin promoción
     * @param unidades cuántas unidades enteras tiene; null si no se vende de a unidades (por peso, por ejemplo)
     */
    BigDecimal descuento(BigDecimal importe, BigDecimal unidades, BigDecimal precio) {

        if (tipo == TipoPromocion.PORCENTAJE) {
            return importe.multiply(porcentaje).divide(CIEN, 2, RoundingMode.HALF_UP);
        }

        if (unidades == null) {
            return BigDecimal.ZERO.setScale(2);
        }

        BigDecimal descuento = tipo == TipoPromocion.LLEVA_PAGA
                ? unidades.divideToIntegralValue(BigDecimal.valueOf(lleva))
                        .multiply(BigDecimal.valueOf(lleva - paga)).multiply(precio)
                : unidades.divideToIntegralValue(DOS).multiply(precio).multiply(porcentaje).divide(CIEN);

        return descuento.setScale(2, RoundingMode.HALF_UP).min(importe);
    }

}
