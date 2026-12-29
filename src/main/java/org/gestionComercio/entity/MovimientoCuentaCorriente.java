package org.gestionComercio.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreRemove;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.gestionComercio.enums.EstadoVenta;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.TipoMovimientoCuentaCorriente;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Movimiento del libro de cuenta corriente de un cliente. El saldo del
 * cliente es la suma de los importes de sus movimientos: positivo, el
 * cliente debe; negativo, tiene saldo a favor.
 *
 * <p>El {@code importe} lleva el signo de su tipo
 * ({@link TipoMovimientoCuentaCorriente}): positivo en una venta, un recargo o
 * la anulación de un pago; negativo en un pago o la anulación o devolución de una venta.
 * Las fábricas reciben siempre el importe en positivo y le ponen el signo.
 *
 * <p>Los movimientos son inmutables: se crean con {@link #venta},
 * {@link #pago}, {@link #recargo} o {@link #anular} y nunca se modifican ni se
 * borran. Un error se corrige con otro movimiento. Por eso no hay setters, las
 * columnas no son actualizables, JPA rechaza actualizar o borrar el registro
 * y en la base un trigger rechaza cualquier UPDATE o DELETE (V16).
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "movimientos_cuenta_corriente")
public class MovimientoCuentaCorriente extends BaseEntity {

    public static final int DESCRIPCION_MAX = 255;

    private static final int ESCALA = 2;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false, updatable = false)
    private Cliente cliente;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private TipoMovimientoCuentaCorriente tipo;

    /** Importe con signo: positivo suma deuda, negativo la descuenta. */
    @Column(nullable = false, updatable = false, precision = 12, scale = ESCALA)
    private BigDecimal importe;

    @Column(nullable = false, updatable = false)
    private LocalDateTime fecha;

    @Column(nullable = false, updatable = false, length = DESCRIPCION_MAX)
    private String descripcion;

    /** La venta, en el movimiento de la venta, en su anulación y en sus devoluciones; null en los demás. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "venta_id", updatable = false)
    private Venta venta;

    /** Con qué pagó el cliente; sólo en los pagos. */
    @Enumerated(EnumType.STRING)
    @Column(updatable = false, length = 30)
    private FormaPago formaPago;

    /** El movimiento que éste anula; sólo en las anulaciones. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "movimiento_anulado_id", updatable = false)
    private MovimientoCuentaCorriente movimientoAnulado;

    /** Usuario responsable del movimiento. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false, updatable = false)
    private Usuario usuario;

    /**
     * La caja a la que ingresó el efectivo; sólo en los pagos en efectivo, y
     * null si se registró sin caja abierta (la configuración no la exigía).
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "caja_id", updatable = false)
    private Caja caja;

    /**
     * La deuda que suma una venta en cuenta corriente: el total de la venta,
     * a su cliente.
     *
     * @throws IllegalArgumentException si la venta no es en cuenta corriente,
     *                                  no tiene cliente o no tiene importe
     */
    public static MovimientoCuentaCorriente venta(Venta venta, String descripcion, Usuario usuario) {

        Objects.requireNonNull(venta, "La venta es obligatoria.");
        requerir(venta.getFormaPago() == FormaPago.CUENTA_CORRIENTE,
                "Sólo las ventas en cuenta corriente suman deuda al cliente.");
        requerir(venta.getEstadoVenta() != EstadoVenta.ANULADA, "La venta está anulada.");
        requerir(venta.getCliente() != null, "Una venta en cuenta corriente debe tener cliente.");

        return armar(venta.getCliente(), TipoMovimientoCuentaCorriente.VENTA, venta.getTotal(), descripcion,
                venta, null, null, usuario);
    }

    /**
     * Un pago del cliente, que descuenta deuda (o deja saldo a favor).
     *
     * @param importe   lo que pagó, en positivo
     * @param formaPago con qué pagó; no puede ser cuenta corriente
     * @throws IllegalArgumentException si algún dato no es válido
     */
    public static MovimientoCuentaCorriente pago(
            Cliente cliente, BigDecimal importe, FormaPago formaPago, String descripcion, Usuario usuario) {

        return pago(cliente, importe, formaPago, null, descripcion, usuario);
    }

    /**
     * Un pago del cliente, que descuenta deuda (o deja saldo a favor).
     *
     * @param importe   lo que pagó, en positivo
     * @param formaPago con qué pagó; no puede ser cuenta corriente
     * @param caja      la caja a la que ingresó el efectivo; sólo en efectivo, null si no ingresó a ninguna
     * @throws IllegalArgumentException si algún dato no es válido
     */
    public static MovimientoCuentaCorriente pago(Cliente cliente, BigDecimal importe, FormaPago formaPago,
                                                 Caja caja, String descripcion, Usuario usuario) {

        requerir(formaPago != null, "La forma de pago es obligatoria.");
        requerir(formaPago != FormaPago.CUENTA_CORRIENTE, "Un pago no se puede hacer en cuenta corriente.");

        MovimientoCuentaCorriente movimiento = armar(cliente, TipoMovimientoCuentaCorriente.PAGO,
                positivo(importe).negate(), descripcion, null, formaPago, null, usuario);
        movimiento.caja = caja;
        movimiento.verificarConsistencia();

        return movimiento;
    }

    /**
     * Un recargo que suma deuda (por ejemplo, la actualización de lo adeudado).
     *
     * @param importe el recargo, en positivo
     * @throws IllegalArgumentException si algún dato no es válido
     */
    public static MovimientoCuentaCorriente recargo(
            Cliente cliente, BigDecimal importe, String descripcion, Usuario usuario) {

        return armar(cliente, TipoMovimientoCuentaCorriente.RECARGO, positivo(importe), descripcion,
                null, null, null, usuario);
    }

    /**
     * Lo que se descuenta de la deuda por productos que el cliente devolvió de
     * una venta en cuenta corriente.
     *
     * @param importe lo devuelto, en positivo
     * @throws IllegalArgumentException si algún dato no es válido
     */
    public static MovimientoCuentaCorriente devolucion(
            Venta venta, BigDecimal importe, String descripcion, Usuario usuario) {

        Objects.requireNonNull(venta, "La venta es obligatoria.");
        requerir(venta.getCliente() != null, "Una venta en cuenta corriente debe tener cliente.");

        return armar(venta.getCliente(), TipoMovimientoCuentaCorriente.DEVOLUCION_VENTA, positivo(importe).negate(),
                descripcion, venta, null, null, usuario);
    }

    /**
     * El movimiento que deshace a {@code original}: mismo cliente (y venta, si
     * la tiene), importe opuesto. Sólo se anulan ventas y pagos; que no se
     * anule dos veces el mismo movimiento lo asegura la base.
     *
     * @throws IllegalArgumentException si el movimiento no se puede anular
     */
    public static MovimientoCuentaCorriente anular(
            MovimientoCuentaCorriente original, String descripcion, Usuario usuario) {

        Objects.requireNonNull(original, "El movimiento a anular es obligatorio.");

        // Con getters: el original puede ser un proxy de Hibernate.
        TipoMovimientoCuentaCorriente tipo = original.getTipo().anulacion();
        requerir(tipo != null, "Sólo se pueden anular ventas y pagos; no un movimiento de "
                + original.getTipo().getDescripcion().toLowerCase() + ".");

        return armar(original.getCliente(), tipo, original.getImporte().negate(), descripcion,
                original.getVenta(), null, original, usuario);
    }

    /** El importe que recibe una fábrica: obligatorio y positivo. */
    private static BigDecimal positivo(BigDecimal importe) {
        requerir(importe != null, "El importe es obligatorio.");
        requerir(importe.signum() > 0, "El importe debe ser mayor que cero.");
        return importe;
    }

    private static MovimientoCuentaCorriente armar(
            Cliente cliente,
            TipoMovimientoCuentaCorriente tipo,
            BigDecimal importe,
            String descripcion,
            Venta venta,
            FormaPago formaPago,
            MovimientoCuentaCorriente anulado,
            Usuario usuario) {

        requerir(importe != null, "El importe es obligatorio.");
        requerir(importe.stripTrailingZeros().scale() <= ESCALA,
                "El importe admite como máximo " + ESCALA + " decimales.");

        MovimientoCuentaCorriente movimiento = new MovimientoCuentaCorriente();
        movimiento.cliente = cliente;
        movimiento.tipo = tipo;
        movimiento.importe = importe.setScale(ESCALA, RoundingMode.UNNECESSARY);
        movimiento.fecha = LocalDateTime.now();
        movimiento.descripcion = descripcion == null ? null : descripcion.trim();
        movimiento.venta = venta;
        movimiento.formaPago = formaPago;
        movimiento.movimientoAnulado = anulado;
        movimiento.usuario = usuario;

        movimiento.verificarConsistencia();

        return movimiento;
    }

    /** @return true si este movimiento anula a otro. */
    public boolean esAnulacion() {
        return movimientoAnulado != null;
    }

    /**
     * Última defensa antes de insertar: garantiza que no se guarde un
     * movimiento incompleto o con el importe del signo equivocado.
     */
    @PrePersist
    void verificarConsistencia() {

        requerir(cliente != null, "El cliente es obligatorio.");
        requerir(usuario != null, "El usuario responsable es obligatorio.");
        requerir(tipo != null, "El tipo de movimiento es obligatorio.");
        requerir(fecha != null, "La fecha es obligatoria.");

        requerir(tipo.admiteImporte(importe), tipo.sumaDeuda()
                ? "El importe de un movimiento de " + tipo.getDescripcion().toLowerCase() + " debe ser positivo."
                : "El importe de un movimiento de " + tipo.getDescripcion().toLowerCase() + " debe ser negativo.");

        requerir(descripcion != null && !descripcion.isBlank(), "La descripción es obligatoria.");
        requerir(descripcion.length() <= DESCRIPCION_MAX,
                "La descripción no puede superar los " + DESCRIPCION_MAX + " caracteres.");

        requerir(tipo.esDeVenta() == (venta != null), tipo.esDeVenta()
                ? "Un movimiento de " + tipo.getDescripcion().toLowerCase() + " debe indicar la venta."
                : "Sólo los movimientos de una venta indican la venta.");

        requerir((tipo == TipoMovimientoCuentaCorriente.PAGO) == (formaPago != null),
                tipo == TipoMovimientoCuentaCorriente.PAGO
                        ? "La forma de pago es obligatoria."
                        : "Sólo los pagos indican la forma de pago.");

        requerir(caja == null || formaPago == FormaPago.EFECTIVO,
                "Sólo los pagos en efectivo ingresan a una caja.");
        requerir(formaPago != FormaPago.CUENTA_CORRIENTE, "Un pago no se puede hacer en cuenta corriente.");

        requerir(tipo.esAnulacion() == (movimientoAnulado != null), tipo.esAnulacion()
                ? "Una anulación debe indicar el movimiento que anula."
                : "Sólo las anulaciones indican un movimiento anulado.");

        if (movimientoAnulado != null) {
            requerir(movimientoAnulado.getTipo().anulacion() == tipo
                            && movimientoAnulado.getCliente() == cliente
                            && movimientoAnulado.getVenta() == venta
                            && movimientoAnulado.getImporte().compareTo(importe.negate()) == 0,
                    "La anulación debe ser del mismo cliente y movimiento, con el importe opuesto.");
        }
    }

    @PreUpdate
    void impedirModificacion() {
        throw new IllegalStateException(
                "Los movimientos de cuenta corriente no se pueden modificar. Registre otro movimiento para corregirlo.");
    }

    @PreRemove
    void impedirBorrado() {
        throw new IllegalStateException(
                "Los movimientos de cuenta corriente no se pueden eliminar. Registre otro movimiento para corregirlo.");
    }

    private static void requerir(boolean condicion, String mensaje) {
        if (!condicion) {
            throw new IllegalArgumentException(mensaje);
        }
    }

}
