package org.gestionComercio.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.gestionComercio.enums.EstadoPresupuesto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Lo que se le ofreció a un cliente, con los precios de ese momento. No mueve
 * stock, caja ni cuenta corriente: eso lo hace la venta en que se convierte.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "presupuestos")
public class Presupuesto extends BaseEntity {

    @Column(nullable = false)
    private LocalDateTime fecha;

    /** Último día en que se respetan sus precios. */
    @Column(nullable = false)
    private LocalDate validoHasta;

    /** Null si no se identificó al cliente. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cliente_id")
    private Cliente cliente;

    /** Nombre de la lista de precios con que se calculó; null si se usó el precio de venta. */
    @Column(length = 80)
    private String listaPrecios;

    /** Quien lo hizo. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotal;

    /** Incluye el redondeo del total, como en la venta. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal descuento;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal total;

    @Column(length = 500)
    private String observaciones;

    /** Nunca VENCIDO: ver {@link #estadoAl}. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private EstadoPresupuesto estado = EstadoPresupuesto.PENDIENTE;

    /** La venta en que se convirtió; null si no se convirtió. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "venta_id")
    private Venta venta;

    private LocalDateTime fechaAnulacion;

    @Column(length = 255)
    private String motivoAnulacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_anulacion_id")
    private Usuario usuarioAnulacion;

    @Builder.Default
    @OneToMany(mappedBy = "presupuesto", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<DetallePresupuesto> detalles = new ArrayList<>();

    /** El estado que corresponde ese día: uno pendiente con la validez pasada está vencido. */
    public EstadoPresupuesto estadoAl(LocalDate dia) {
        return estado == EstadoPresupuesto.PENDIENTE && validoHasta.isBefore(dia) ? EstadoPresupuesto.VENCIDO : estado;
    }

}
