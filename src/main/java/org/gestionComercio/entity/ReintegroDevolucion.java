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
import org.gestionComercio.enums.FormaPago;

import java.math.BigDecimal;

/** Parte de una devolución que se le reintegra al cliente con una forma de pago. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "reintegros_devolucion")
public class ReintegroDevolucion extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "devolucion_id", nullable = false, updatable = false)
    private Devolucion devolucion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private FormaPago formaPago;

    @Column(nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal importe;

}
