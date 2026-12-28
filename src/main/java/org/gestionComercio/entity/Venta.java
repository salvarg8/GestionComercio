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
import org.hibernate.annotations.BatchSize;
import org.gestionComercio.enums.EstadoVenta;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.TipoComprobante;
import org.hibernate.annotations.Formula;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "ventas")
public class Venta extends BaseEntity {

    @Column(nullable = false)
    private LocalDateTime fecha;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoComprobante tipoComprobante;

    /**
     * Correlativo dentro del tipo de comprobante (lo asigna
     * {@code NumeradorComprobanteRepository}). Null en las facturas: su número
     * lo da ARCA y está en {@link #getFacturaArca()}.
     */
    private Long numeroComprobante;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotal;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal descuento;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal total;

    /** La forma de pago de toda la venta; null si se combinaron varias (ver {@link #pagos}). */
    @Enumerated(EnumType.STRING)
    private FormaPago formaPago;

    /** Con qué se pagó: suman el total. Toda venta tiene al menos uno. */
    @Builder.Default
    @OneToMany(
            mappedBy = "venta",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    @OrderBy("id")
    @BatchSize(size = 50)
    private List<PagoVenta> pagos = new ArrayList<>();

    /** Null si la venta es a consumidor final (sin cliente identificado). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cliente_id")
    private Cliente cliente;

    /** Nombre de la lista de precios con que se calculó; null si se usó el precio de venta. */
    @Column(length = 80)
    private String listaPrecios;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "caja_id")
    private Caja caja;

    @Builder.Default
    @OneToMany(
            mappedBy = "venta",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    private List<DetalleVenta> detalles = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private EstadoVenta estadoVenta = EstadoVenta.PAGADA;

    // Anulación: los tres datos se completan juntos, sólo en ventas ANULADAS.

    private LocalDateTime fechaAnulacion;

    @Column(length = 255)
    private String motivoAnulacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_anulacion_id")
    private Usuario usuarioAnulacion;

    /**
     * Quién autorizó que la venta en cuenta corriente supere el límite de
     * crédito del cliente; null si no hizo falta.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_autorizacion_credito_id")
    private Usuario usuarioAutorizacionCredito;

    /** Factura electrónica y sus notas de crédito: la de la anulación o las de las devoluciones. */
    @Builder.Default
    @OneToMany(mappedBy = "venta")
    @OrderBy("id")
    @BatchSize(size = 50)
    private List<ComprobanteArca> comprobantesArca = new ArrayList<>();

    /** Suma de las devoluciones de la venta, al leerla; null en una venta recién creada. */
    @Formula("(select coalesce(sum(d.importe), 0) from devoluciones d where d.venta_id = id)")
    private BigDecimal importeDevuelto;

    public void agregarPago(FormaPago forma, BigDecimal importe) {
        agregarPago(forma, importe, null);
    }

    /** @param devolucion la devolución cuyo crédito se usa; null con las demás formas de pago */
    public void agregarPago(FormaPago forma, BigDecimal importe, Devolucion devolucion) {
        pagos.add(PagoVenta.builder().venta(this).formaPago(forma).importe(importe).devolucion(devolucion).build());
    }

    /** Lo que se cobró con esa forma de pago; cero si no se usó. */
    public BigDecimal pagadoCon(FormaPago forma) {
        return pagos.stream()
                .filter(p -> p.getFormaPago() == forma)
                .map(PagoVenta::getImporte)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** La factura electrónica de la venta; null si no es una factura. */
    public ComprobanteArca getFacturaArca() {
        return comprobantesArca.stream()
                .filter(c -> c.getTipoComprobante().esFactura())
                .findFirst()
                .orElse(null);
    }

    /** La nota de crédito que anula la factura; null si no tiene. No cuenta las de sus devoluciones. */
    public ComprobanteArca getNotaCreditoArca() {
        return comprobantesArca.stream()
                .filter(c -> c.getTipoComprobante().esNotaCredito() && c.getDevolucion() == null)
                .findFirst()
                .orElse(null);
    }

}