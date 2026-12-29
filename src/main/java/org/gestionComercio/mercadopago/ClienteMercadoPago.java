package org.gestionComercio.mercadopago;

import java.math.BigDecimal;

/**
 * Operaciones con las orders de cobro con QR de Mercado Pago. Separada de su
 * implementación ({@link ClienteMercadoPagoOrders}) para poder simularla en los tests.
 *
 * <p>Todas las operaciones lanzan:
 * <ul>
 *   <li>{@link MercadoPagoComunicacionException} si no hubo respuesta válida: no se
 *       sabe si Mercado Pago procesó el pedido.</li>
 *   <li>{@link MercadoPagoException} si Mercado Pago respondió con un error: el pedido
 *       no se procesó.</li>
 * </ul>
 */
public interface ClienteMercadoPago {

    /**
     * Crea la order en la caja de la credencial, con modo de QR estático.
     * Repetirlo con la misma referencia devuelve la order ya creada en lugar
     * de crear otra (clave de idempotencia).
     */
    OrderMercadoPago crear(CredencialMercadoPago credencial, PedidoOrder pedido);

    /** Estado actual de la order. */
    OrderMercadoPago consultar(CredencialMercadoPago credencial, String orderId);

    /** Cancela una order que el cliente todavía no pagó. */
    OrderMercadoPago cancelar(CredencialMercadoPago credencial, String orderId);

    /**
     * Pide el reembolso total de una order pagada. Repetirlo con la misma
     * clave de idempotencia no reembolsa dos veces.
     */
    OrderMercadoPago reembolsar(CredencialMercadoPago credencial, String orderId, String claveIdempotencia);

    /** El pago de la order y los reembolsos que ya tiene. */
    ReembolsosOrder reembolsos(CredencialMercadoPago credencial, String orderId);

    /**
     * Pide devolver una parte de lo cobrado con una order. Mercado Pago sólo
     * asegura por un tiempo que repetir la clave de idempotencia no devuelve
     * dos veces: antes de repetir un pedido hay que mirar {@link #reembolsos}.
     *
     * @param order   el pago, de {@link #reembolsos}
     * @param importe menor o igual que lo cobrado
     * @return el reembolso recién pedido
     */
    ReembolsosOrder.Reembolso reembolsarParte(CredencialMercadoPago credencial, String orderId, ReembolsosOrder order,
                                              BigDecimal importe, String claveIdempotencia);

}
