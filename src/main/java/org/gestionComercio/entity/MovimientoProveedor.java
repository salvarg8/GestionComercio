package org.gestionComercio.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PreRemove;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.TipoMovimientoProveedor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Movimiento del libro de un proveedor. El saldo es la suma de los importes:
 * positivo, el comercio le debe; negativo, tiene saldo a favor.
 *
 * <p>Los movimientos son inmutables, como los de los clientes
 * ({@link MovimientoCuentaCorriente}): un error se corrige con otro. Las
 * fábricas reciben el importe en positivo y le ponen el signo.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "movimientos_proveedor")
public class MovimientoProveedor extends BaseEntity {

    public static final int DESCRIPCION_MAX = 255;

    private static final int ESCALA = 2;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "proveedor_id", nullable = false, updatable = false)
    private Proveedor proveedor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private TipoMovimientoProveedor tipo;

    /** Con signo: positivo suma deuda, negativo la descuenta. */
    @Column(nullable = false, updatable = false, precision = 12, scale = ESCALA)
    private BigDecimal importe;

    @Column(nullable = false, updatable = false)
    private LocalDateTime fecha;

    @Column(nullable = false, updatable = false, length = DESCRIPCION_MAX)
    private String descripcion;

    /** La compra, en su movimiento y en el de su anulación. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "compra_id", updatable = false)
    private Compra compra;

    /** Hasta cuándo hay que pagar la deuda; null si no tiene vencimiento. */
    @Column(updatable = false)
    private LocalDate vencimiento;

    /** Con qué se pagó; sólo en los pagos. */
    @Enumerated(EnumType.STRING)
    @Column(updatable = false, length = 30)
    private FormaPago formaPago;

    /** De dónde salió el efectivo; sólo en los pagos en efectivo. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "caja_id", updatable = false)
    private Caja caja;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "movimiento_anulado_id", updatable = false)
    private MovimientoProveedor movimientoAnulado;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false, updatable = false)
    private Usuario usuario;

    /** La deuda de una compra en cuenta corriente, por su total. */
    public static MovimientoProveedor compra(Compra compra, String descripcion, Usuario usuario) {

        requerir(compra.getFormaPago() == FormaPago.CUENTA_CORRIENTE,
                "Sólo las compras en cuenta corriente suman deuda.");

        MovimientoProveedor movimiento = armar(compra.getProveedor(), TipoMovimientoProveedor.COMPRA,
                compra.getTotal(), descripcion, usuario);
        movimiento.compra = compra;
        movimiento.vencimiento = compra.getFechaVencimiento();
        return movimiento;
    }

    /** @param vencimiento opcional */
    public static MovimientoProveedor deudaAnterior(Proveedor proveedor, BigDecimal importe, LocalDate vencimiento,
                                                    String descripcion, Usuario usuario) {

        MovimientoProveedor movimiento = armar(
                proveedor, TipoMovimientoProveedor.DEUDA_ANTERIOR, importe, descripcion, usuario);
        movimiento.vencimiento = vencimiento;
        return movimiento;
    }

    /**
     * @param importe lo que se paga, en positivo
     * @param caja    de dónde sale el efectivo; obligatoria en efectivo, null con otra forma de pago
     */
    public static MovimientoProveedor pago(Proveedor proveedor, BigDecimal importe, FormaPago formaPago, Caja caja,
                                           String descripcion, Usuario usuario) {

        requerir(formaPago != null && formaPago != FormaPago.CUENTA_CORRIENTE
                && formaPago != FormaPago.CREDITO_DEVOLUCION, "La forma de pago no es válida para un pago.");
        requerir((formaPago == FormaPago.EFECTIVO) == (caja != null),
                "La caja se indica sólo en los pagos en efectivo.");

        MovimientoProveedor movimiento = armar(proveedor, TipoMovimientoProveedor.PAGO,
                importe == null ? null : importe.negate(), descripcion, usuario);
        movimiento.formaPago = formaPago;
        movimiento.caja = caja;
        return movimiento;
    }

    /** El movimiento que deshace a {@code original}, con el importe opuesto. */
    public static MovimientoProveedor anular(MovimientoProveedor original, String descripcion, Usuario usuario) {

        // Con getters: el original puede ser un proxy de Hibernate.
        TipoMovimientoProveedor tipo = original.getTipo().anulacion();
        requerir(tipo != null, "Una anulación no se puede anular.");

        MovimientoProveedor movimiento = armar(
                original.getProveedor(), tipo, original.getImporte().negate(), descripcion, usuario);
        movimiento.compra = original.getCompra();
        movimiento.movimientoAnulado = original;
        return movimiento;
    }

    private static MovimientoProveedor armar(Proveedor proveedor, TipoMovimientoProveedor tipo, BigDecimal importe,
                                             String descripcion, Usuario usuario) {

        requerir(proveedor != null, "El proveedor es obligatorio.");
        requerir(usuario != null, "El usuario responsable es obligatorio.");
        requerir(tipo.admiteImporte(importe), "El importe debe ser mayor que cero.");
        requerir(importe.stripTrailingZeros().scale() <= ESCALA, "El importe admite como máximo 2 decimales.");
        requerir(descripcion != null && !descripcion.isBlank() && descripcion.length() <= DESCRIPCION_MAX,
                "La descripción es obligatoria y no puede superar los " + DESCRIPCION_MAX + " caracteres.");

        MovimientoProveedor movimiento = new MovimientoProveedor();
        movimiento.proveedor = proveedor;
        movimiento.tipo = tipo;
        movimiento.importe = importe.setScale(ESCALA, RoundingMode.UNNECESSARY);
        movimiento.fecha = LocalDateTime.now();
        movimiento.descripcion = descripcion.trim();
        movimiento.usuario = usuario;
        return movimiento;
    }

    @PreUpdate
    @PreRemove
    void impedirCambios() {
        throw new IllegalStateException("Los movimientos de la cuenta de un proveedor no se modifican ni se borran: "
                + "se corrigen con otro movimiento.");
    }

    private static void requerir(boolean condicion, String mensaje) {
        if (!condicion) {
            throw new IllegalArgumentException(mensaje);
        }
    }

}
