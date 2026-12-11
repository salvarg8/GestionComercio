package org.gestionComercio.mercadopago;

/**
 * No se obtuvo una respuesta válida de Mercado Pago (sin conexión, tiempo
 * agotado, error del servidor). No se sabe si el pedido se procesó: hay que
 * consultarlo, o repetirlo con la misma clave de idempotencia, antes de darlo
 * por fallido.
 */
public class MercadoPagoComunicacionException extends MercadoPagoException {

    public MercadoPagoComunicacionException(String message) {
        super(message);
    }

    public MercadoPagoComunicacionException(String message, Throwable cause) {
        super(message, cause);
    }

    public MercadoPagoComunicacionException(String message, int status, String codigo) {
        super(message, status, codigo);
    }

}
