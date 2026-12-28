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
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.BatchSize;
import org.gestionComercio.enums.EstadoReembolso;
import org.gestionComercio.enums.FormaPago;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Productos que un cliente devolvió de una venta. La venta no se modifica: lo
 * que queda de ella es lo vendido menos sus devoluciones.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "devoluciones")
public class Devolucion extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "venta_id", nullable = false, updatable = false)
    private Venta venta;

    @Column(nullable = false, updatable = false)
    private LocalDateTime fecha;

    @Column(nullable = false, updatable = false)
    private String motivo;

    /** Lo devuelto a los precios de la venta, antes de su descuento. */
    @Column(nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal subtotal;

    /** Lo que le corresponde al cliente: el subtotal menos su parte del descuento de la venta. */
    @Column(nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal importe;

    /** Quién la registró. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false, updatable = false)
    private Usuario usuario;

    /** La caja de donde salió el efectivo o, si no hubo efectivo, la abierta de quien la registró. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "caja_id", updatable = false)
    private Caja caja;

    @Builder.Default
    @OneToMany(mappedBy = "devolucion", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    @BatchSize(size = 50)
    private List<DetalleDevolucion> detalles = new ArrayList<>();

    /** Cómo se devolvió el dinero; suman el importe. */
    @Builder.Default
    @OneToMany(mappedBy = "devolucion", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    @BatchSize(size = 50)
    private List<ReintegroDevolucion> reintegros = new ArrayList<>();

    /** La nota de crédito parcial; null si la venta no se facturó. */
    @OneToOne(mappedBy = "devolucion", fetch = FetchType.LAZY)
    private ComprobanteArca notaCredito;

    /** Null si no hay que reembolsar un cobro con QR. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private EstadoReembolso estadoReembolso;

    /** Clave de idempotencia del pedido de reembolso: repetirla no devuelve dos veces. */
    @Column(length = 64)
    private String claveReembolso;

    /** El reembolso en Mercado Pago, cuando se sabe que lo recibió. */
    @Column(length = 64)
    private String reembolsoId;

    @Column(length = 500)
    private String mensajeReembolso;

    /** Lo que se devolvió con esa forma de pago; cero si no se usó. */
    public BigDecimal reintegradoCon(FormaPago forma) {
        return reintegros.stream()
                .filter(r -> r.getFormaPago() == forma)
                .map(ReintegroDevolucion::getImporte)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

}
