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

/** Renglón de un cobro con QR, con el precio que se cobró. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "cobros_qr_detalle")
public class DetalleCobroQr extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cobro_qr_id", nullable = false)
    private CobroQr cobro;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "producto_id", nullable = false)
    private Producto producto;

    @Column(nullable = false, precision = CantidadUtils.PRECISION, scale = CantidadUtils.ESCALA)
    private BigDecimal cantidad;

    /** Precio de venta del producto al iniciar el cobro: es el que se cobra. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal precioUnitario;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotal;

    /** Nombre de la promoción aplicada, como era al iniciar el cobro; null si no hubo. */
    @Column(length = 80)
    private String promocion;

    /** Lo que descontó la promoción. El subtotal ya lo tiene restado. */
    @Builder.Default
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal descuentoPromocion = BigDecimal.ZERO;

}
