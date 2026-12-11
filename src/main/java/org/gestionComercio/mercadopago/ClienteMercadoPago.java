package org.gestionComercio.mercadopago;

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

}
