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
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.enums.TipoComprobante;
import org.hibernate.annotations.ColumnDefault;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Un intento de cobro con QR de Mercado Pago. Se guarda antes de llamar a
 * Mercado Pago, con una {@link #referencia} propia única que se envía como
 * external_reference y como clave de idempotencia.
 *
 * <p>Guarda lo necesario para registrar la venta cuando el pago se acredite,
 * con los precios e importe cobrados: tipo de comprobante, cliente,
 * descuento y renglones. La forma de pago de esa venta es siempre
 * {@code MERCADO_PAGO}.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "cobros_qr")
public class CobroQr extends BaseEntity {

    /**
     * Varias PC pueden consultar o cancelar el mismo cobro: Hibernate rechaza
     * guardar uno que otra transacción modificó después de leerlo.
     */
    @Version
    @ColumnDefault("0")
    @Column(nullable = false)
    @Setter(AccessLevel.NONE)
    private Long version;

    @Column(nullable = false, length = 64, unique = true, updatable = false)
    private String referencia;

    /** Identificador de la order en Mercado Pago; null mientras no se sabe si se creó. */
    @Column(length = 64)
    private String orderId;

    /**
     * Caja de Mercado Pago (external_id) donde se crea la order. Es la de la PC
     * que inició el cobro; un reintento desde otra PC usa la misma.
     */
    @Column(nullable = false, length = 40, updatable = false)
    private String externalPosId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EstadoCobroQr estado;

    /**
     * Contenido del QR de este cobro (modo híbrido), para mostrarlo en
     * pantalla. Mercado Pago lo devuelve sólo al crear la order; null si no
     * lo informó.
     */
    @Column(length = 1000)
    private String qrData;

    /** Último estado informado por Mercado Pago (status y status_detail). */
    @Column(length = 100)
    private String estadoMercadoPago;

    /** Último error al comunicarse con Mercado Pago, para mostrarlo. */
    @Column(length = 500)
    private String mensaje;

    /** Total a cobrar = subtotal − descuento. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal importe;

    /** Hasta cuándo puede pagar el cliente. */
    @Column(nullable = false)
    private LocalDateTime vencimiento;

    private LocalDateTime fechaAcreditacion;

    /**
     * Clave de idempotencia del reembolso: se fija al marcar el cobro como
     * reembolso en proceso y se reutiliza en cada reintento, así Mercado Pago
     * no reembolsa dos veces. Se borra si Mercado Pago rechaza el reembolso,
     * para que el próximo intento sea un pedido nuevo.
     */
    @Column(length = 64)
    private String claveReembolso;

    /**
     * Cuándo se pidió el reembolso. Mientras el pedido puede estar en camino,
     * una consulta que todavía no lo muestra no devuelve el cobro a acreditado.
     */
    private LocalDateTime fechaPedidoReembolso;

    /** Quien inició el cobro: será el vendedor de la venta. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    /** Caja abierta del vendedor al iniciar el cobro; null si vende sin caja. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "caja_id")
    private Caja caja;

    /** La venta registrada con este cobro; null hasta que se acredita y se registra. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "venta_id")
    private Venta venta;

    // Datos para registrar la venta.

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoComprobante tipoComprobante;

    /** Null para consumidor final. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cliente_id")
    private Cliente cliente;

    /** Nombre de la lista de precios con que se calculó; null si se usó el precio de venta. */
    @Column(length = 80)
    private String listaPrecios;

    /** El presupuesto que se cobra, para convertirlo al registrar la venta; null si no se cobra uno. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "presupuesto_id")
    private Presupuesto presupuesto;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotal;

    /** Incluye el redondeo del total, como en la venta. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal descuento;

    @Builder.Default
    @OneToMany(mappedBy = "cobro", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<DetalleCobroQr> detalles = new ArrayList<>();

}
