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

/** Renglón de un presupuesto, con el precio y la promoción que se ofrecieron. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "detalle_presupuestos")
public class DetallePresupuesto extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "presupuesto_id", nullable = false)
    private Presupuesto presupuesto;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "producto_id", nullable = false)
    private Producto producto;

    @Column(nullable = false, precision = CantidadUtils.PRECISION, scale = CantidadUtils.ESCALA)
    private BigDecimal cantidad;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal precioUnitario;

    /** Con la promoción ya descontada. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotal;

    /** Nombre de la promoción aplicada; null si no hubo. */
    @Column(length = 80)
    private String promocion;

    @Builder.Default
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal descuentoPromocion = BigDecimal.ZERO;

}
