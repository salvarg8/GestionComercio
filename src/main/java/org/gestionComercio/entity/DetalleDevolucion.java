package org.gestionComercio.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.gestionComercio.util.CantidadUtils;

import java.math.BigDecimal;

/** Cuánto se devolvió de un renglón de la venta. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "detalle_devoluciones")
public class DetalleDevolucion extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "devolucion_id", nullable = false, updatable = false)
    private Devolucion devolucion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "detalle_venta_id", nullable = false, updatable = false)
    private DetalleVenta detalleVenta;

    @Column(nullable = false, updatable = false, precision = CantidadUtils.PRECISION, scale = CantidadUtils.ESCALA)
    private BigDecimal cantidad;

    /** Al precio de la venta, antes de su descuento. */
    @Column(nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal subtotal;

    /** El subtotal menos su parte del descuento de la venta. */
    @Column(nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal importe;

    /** False si el producto no se puede volver a vender (por ejemplo, volvió roto). */
    @Column(nullable = false, updatable = false)
    private boolean reingresaStock;

}
