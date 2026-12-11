package org.gestionComercio.mercadopago;

import org.gestionComercio.enums.EstadoCobroQr;

import java.math.BigDecimal;

/**
 * Una order de Mercado Pago, como la devuelve el cliente.
 *
 * @param id                identificador de la order en Mercado Pago
 * @param referencia        external_reference: la referencia propia del cobro
 * @param estado            estado de Mercado Pago traducido al interno
 * @param estadoMercadoPago estado original (status y status_detail), para el registro
 * @param importe           total de la order
 * @param qrData            contenido del QR del cobro (type_response.qr_data, modo híbrido o
 *                          dinámico); Mercado Pago lo devuelve sólo al crear la order, null si no
 */
public record OrderMercadoPago(
        String id,
        String referencia,
        EstadoCobroQr estado,
        String estadoMercadoPago,
        BigDecimal importe,
        String qrData
) {

    /** Sin QR del cobro (consultas, cancelaciones y reembolsos). */
    public OrderMercadoPago(String id, String referencia, EstadoCobroQr estado, String estadoMercadoPago,
                            BigDecimal importe) {
        this(id, referencia, estado, estadoMercadoPago, importe, null);
    }

}
