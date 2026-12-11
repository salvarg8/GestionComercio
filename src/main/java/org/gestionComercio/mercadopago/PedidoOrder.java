package org.gestionComercio.mercadopago;

import java.math.BigDecimal;
import java.time.Duration;

/**
 * Lo que se pide a Mercado Pago al crear la order de un cobro con QR.
 *
 * @param referencia  referencia propia del cobro: se envía como external_reference y
 *                    como clave de idempotencia, así repetir el pedido no duplica la order
 * @param importe     total a cobrar, con dos decimales
 * @param descripcion texto que ve el cliente al pagar
 * @param vigencia    tiempo que tiene el cliente para pagar, contado desde que se inició el
 *                    cobro: es el mismo en cada reintento, así el pedido no cambia
 */
public record PedidoOrder(String referencia, BigDecimal importe, String descripcion, Duration vigencia) {
}
