package org.gestionComercio.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.gestionComercio.enums.TipoPromocion;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Un descuento que el punto de venta aplica solo mientras está vigente. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "promociones")
public class Promocion extends BaseEntity {

    @Column(nullable = false, length = 80)
    private String nombre;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoPromocion tipo;

    /** Null en LLEVA_PAGA. */
    @Column(precision = 5, scale = 2)
    private BigDecimal porcentaje;

    /** Sólo en LLEVA_PAGA: unidades que se llevan. */
    private Integer lleva;

    /** Sólo en LLEVA_PAGA: unidades que se pagan. */
    private Integer paga;

    /** Vale para un producto, una categoría o una marca: uno solo de los tres no es null. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "producto_id")
    private Producto producto;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "categoria_id")
    private Categoria categoria;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "marca_id")
    private Marca marca;

    @Column(nullable = false)
    private LocalDate desde;

    /** Último día de vigencia; null = sin vencimiento. */
    private LocalDate hasta;

}
