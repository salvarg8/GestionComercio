package org.gestionComercio.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.ColumnDefault;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Otra forma de calcular el precio de venta (por ejemplo, mayorista): un
 * porcentaje sobre el precio de cada producto y, para algunos, un precio fijo.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "listas_precios")
public class ListaPrecio extends BaseEntity {

    /**
     * Impide que quien edita la lista pise los precios fijos que otra persona
     * (o una actualización de precios) cambió mientras tanto.
     */
    @Version
    @ColumnDefault("0")
    @Column(nullable = false)
    @Setter(AccessLevel.NONE)
    private Long version;

    @Column(nullable = false, length = 80)
    private String nombre;

    /** Aumento (positivo) o rebaja (negativa) sobre el precio de venta; cero = el mismo precio. */
    @Column(nullable = false, precision = 7, scale = 2)
    private BigDecimal porcentaje;

    /** Incluye los quitados, que quedan inactivos. */
    @Builder.Default
    @OneToMany(mappedBy = "lista", cascade = CascadeType.ALL)
    private List<ListaPrecioProducto> productos = new ArrayList<>();

}
