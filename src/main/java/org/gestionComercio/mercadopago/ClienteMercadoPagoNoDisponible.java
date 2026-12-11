package org.gestionComercio.mercadopago;

import org.springframework.stereotype.Component;

/**
 * Implementación provisoria hasta que esté el cliente de la API de Orders
 * (COM47.1), que la reemplaza. Rechaza toda operación sin llamar a Mercado
 * Pago, así un cobro nunca queda con resultado desconocido por su culpa.
 */
@Component
public class ClienteMercadoPagoNoDisponible implements ClienteMercadoPago {

    static final String MENSAJE = "El cobro con QR de Mercado Pago todavía no está disponible en esta versión.";

    @Override
    public OrderMercadoPago crear(CredencialMercadoPago credencial, PedidoOrder pedido) {
        throw new MercadoPagoException(MENSAJE);
    }

    @Override
    public OrderMercadoPago consultar(CredencialMercadoPago credencial, String orderId) {
        throw new MercadoPagoException(MENSAJE);
    }

    @Override
    public OrderMercadoPago cancelar(CredencialMercadoPago credencial, String orderId) {
        throw new MercadoPagoException(MENSAJE);
    }

    @Override
    public OrderMercadoPago reembolsar(CredencialMercadoPago credencial, String orderId, String claveIdempotencia) {
        throw new MercadoPagoException(MENSAJE);
    }

}
