package org.gestionComercio.mercadopago;

import org.gestionComercio.exception.BusinessException;

/**
 * Mercado Pago respondió con un error (credenciales rechazadas, datos
 * inválidos, order inexistente). El pedido no se procesó y el mensaje se
 * puede mostrar al usuario.
 */
public class MercadoPagoException extends BusinessException {

    /** Estado HTTP de la respuesta de error; 0 si no hubo respuesta. */
    private final int status;

    /** Código de error de Mercado Pago (por ejemplo pos_not_found); vacío si no lo informó. */
    private final String codigo;

    public MercadoPagoException(String message) {
        this(message, 0, "", null);
    }

    public MercadoPagoException(String message, Throwable cause) {
        this(message, 0, "", cause);
    }

    public MercadoPagoException(String message, int status, String codigo) {
        this(message, status, codigo, null);
    }

    private MercadoPagoException(String message, int status, String codigo, Throwable cause) {
        super(message, cause);
        this.status = status;
        this.codigo = codigo == null ? "" : codigo;
    }

    public int getStatus() {
        return status;
    }

    public String getCodigo() {
        return codigo;
    }

    /** @return true si Mercado Pago respondió con alguno de estos códigos de error. */
    public boolean esCodigo(String... codigos) {
        for (String c : codigos) {
            if (codigo.equalsIgnoreCase(c)) {
                return true;
            }
        }
        return false;
    }

}
