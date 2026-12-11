package org.gestionComercio.mercadopago;

import java.util.Optional;

/**
 * Consultas para probar la configuración de Mercado Pago: de quién es el
 * Access Token y si existe la caja. Separada de su implementación para
 * poder simularla en los tests.
 *
 * <p>Lanzan {@link MercadoPagoComunicacionException} si no hubo respuesta y
 * {@link MercadoPagoException} si Mercado Pago rechazó el pedido (por ejemplo,
 * un token inválido).
 */
public interface VerificadorMercadoPago {

    /** Cuenta dueña del Access Token. */
    Cuenta cuenta(CredencialMercadoPago credencial);

    /** La caja con ese external_id en la cuenta del token; vacío si no existe. */
    Optional<Caja> caja(CredencialMercadoPago credencial, String externalPosId);

    /**
     * @param id       user_id de Mercado Pago
     * @param nombre   nickname de la cuenta
     * @param dePrueba true si Mercado Pago la marca como usuario de prueba; null si no lo informa
     */
    record Cuenta(String id, String nombre, Boolean dePrueba) {
    }

    /**
     * @param id         id de la caja en Mercado Pago
     * @param nombre     nombre de la caja
     * @param externalId external_id de la caja
     * @param storeId    id de la sucursal; null si Mercado Pago no lo informa
     * @param activa     false si Mercado Pago la informa inactiva
     * @param qrImprimir dirección del PDF con el QR para imprimir; null si no la informa
     */
    record Caja(String id, String nombre, String externalId, String storeId, boolean activa, String qrImprimir) {
    }

}
