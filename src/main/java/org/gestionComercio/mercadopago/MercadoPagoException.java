package org.gestionComercio.mercadopago;

import org.gestionComercio.exception.BusinessException;

/**
 * Mercado Pago respondió con un error (credenciales rechazadas, datos
 * inválidos, order inexistente). El pedido no se procesó y el mensaje se
 * puede mostrar al usuario.
 */
public class MercadoPagoException extends BusinessException {

    public MercadoPagoException(String message) {
        super(message);
    }

    public MercadoPagoException(String message, Throwable cause) {
        super(message, cause);
    }

}
