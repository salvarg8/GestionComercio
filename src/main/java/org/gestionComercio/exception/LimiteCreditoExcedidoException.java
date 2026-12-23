package org.gestionComercio.exception;

import lombok.Getter;
import org.gestionComercio.util.CurrencyUtils;

import java.math.BigDecimal;

/**
 * Una venta en cuenta corriente dejaría al cliente debiendo más que su límite
 * de crédito. La venta no se registró; se puede volver a registrar con la
 * autorización de un usuario con CUENTA_CORRIENTE_AUTORIZAR_LIMITE.
 *
 * <p>Lleva los importes para mostrarle a quien vende por qué se rechazó.
 */
@Getter
public class LimiteCreditoExcedidoException extends BusinessException {

    private final String cliente;

    /** Límite de crédito del cliente. */
    private final BigDecimal limite;

    /** Saldo antes de la venta: positivo si debe, negativo si tiene saldo a favor. */
    private final BigDecimal saldo;

    /** Total de la venta. */
    private final BigDecimal importe;

    public LimiteCreditoExcedidoException(String cliente, BigDecimal limite, BigDecimal saldo, BigDecimal importe) {

        super(mensaje(cliente, limite, saldo, importe));

        this.cliente = cliente;
        this.limite = limite;
        this.saldo = saldo;
        this.importe = importe;
    }

    /** Cuánto le queda para comprar en cuenta corriente antes de la venta (cero si ya está pasado). */
    public BigDecimal getDisponible() {
        return disponible(limite, saldo);
    }

    /** Cuánto se pasaría del límite con la venta. */
    public BigDecimal getExceso() {
        return saldo.add(importe).subtract(limite);
    }

    /** Lo que puede comprar un cliente con ese límite y ese saldo, nunca negativo. */
    public static BigDecimal disponible(BigDecimal limite, BigDecimal saldo) {
        return limite.subtract(saldo).max(BigDecimal.ZERO);
    }

    private static String mensaje(String cliente, BigDecimal limite, BigDecimal saldo, BigDecimal importe) {

        String situacion = limite.signum() == 0
                ? cliente + " no tiene crédito en cuenta corriente (límite " + CurrencyUtils.format(limite) + ")."
                : "La venta supera el límite de crédito de " + cliente + ": límite "
                + CurrencyUtils.format(limite) + ", disponible " + CurrencyUtils.format(disponible(limite, saldo))
                + ", venta " + CurrencyUtils.format(importe) + ".";

        return situacion + " La tiene que autorizar un usuario con permiso para superar el límite.";
    }
}
