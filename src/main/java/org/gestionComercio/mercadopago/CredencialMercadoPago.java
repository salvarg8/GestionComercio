package org.gestionComercio.mercadopago;

/**
 * Datos del comercio para llamar a Mercado Pago, con el Access Token ya
 * descifrado. Sólo vive en memoria mientras dura la operación.
 *
 * @param accessToken   credencial de la cuenta de Mercado Pago del comercio
 * @param externalPosId external_id de la caja de Mercado Pago que recibe las orders
 */
public record CredencialMercadoPago(String accessToken, String externalPosId) {

    public CredencialMercadoPago {
        if (accessToken == null || accessToken.isBlank()) {
            throw new IllegalArgumentException("Falta el Access Token de Mercado Pago.");
        }
    }

    @Override
    public String toString() {
        // Nunca mostrar el Access Token.
        return "CredencialMercadoPago[externalPosId=" + externalPosId + ", accessToken=***]";
    }

}
