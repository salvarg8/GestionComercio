package org.gestionComercio.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import org.gestionComercio.util.CantidadUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "detalle_ventas")
public class DetalleVenta extends BaseEntity {

    @Column(nullable = false, precision = CantidadUtils.PRECISION, scale = CantidadUtils.ESCALA)
    private BigDecimal cantidad;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal precioUnitario;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotal;

    /** Nombre de la promoción aplicada, como era al vender; null si no hubo. */
    @Column(length = 80)
    private String promocion;

    /** Lo que descontó la promoción. El subtotal ya lo tiene restado. */
    @Builder.Default
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal descuentoPromocion = BigDecimal.ZERO;

    /**
     * Precio de compra del producto al registrar la venta, o null si no se
     * conoce (sin precio de compra cargado, o una venta anterior a COM73). Es
     * un dato interno: no está en el DTO, para que no llegue al punto de venta
     * ni a los comprobantes.
     */
    @Column(precision = 12, scale = 2)
    private BigDecimal costoUnitario;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "venta_id", nullable = false)
    private Venta venta;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "producto_id", nullable = false)
    private Producto producto;

    /** Cantidad × precio unitario, redondeado a dos decimales (mitad hacia arriba). */
    public static BigDecimal calcularSubtotal(BigDecimal cantidad, BigDecimal precioUnitario) {
        return cantidad.multiply(precioUnitario).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * El importe de la etiqueta de balanza si el renglón viene de una que lo
     * trae; si no, cantidad × precio unitario.
     */
    public static BigDecimal calcularSubtotal(BigDecimal cantidad, BigDecimal precioUnitario,
                                              BigDecimal importeEtiqueta) {
        return importeEtiqueta == null
                ? calcularSubtotal(cantidad, precioUnitario)
                : importeEtiqueta.setScale(2, RoundingMode.UNNECESSARY);
    }

    /** El costo actual del producto, o null si no tiene precio de compra (se guarda como 0). */
    public static BigDecimal costoDe(Producto producto) {
        BigDecimal costo = producto.getPrecioCompra();
        return costo == null || costo.signum() == 0 ? null : costo;
    }

}