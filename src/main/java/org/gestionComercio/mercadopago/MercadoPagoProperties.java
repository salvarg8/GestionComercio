package org.gestionComercio.mercadopago;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Configuración técnica de los cobros con QR (prefijo {@code mercadopago.} en
 * application.properties). Los datos del comercio (Access Token, caja) están
 * en la base: ver {@code ConfiguracionMercadoPago}.
 *
 * @param claveToken       clave con que se cifra el Access Token guardado en la base;
 *                         la misma en todas las PC del comercio
 * @param timeout          tiempo máximo de espera de cada llamada a Mercado Pago
 * @param vencimientoCobro tiempo que tiene el cliente para pagar un cobro
 * @param url              reemplaza la dirección de la API (vacía: la oficial)
 */
@ConfigurationProperties(prefix = "mercadopago")
public record MercadoPagoProperties(
        String claveToken,
        Duration timeout,
        Duration vencimientoCobro,
        String url
) {

    public static final String URL_OFICIAL = "https://api.mercadopago.com";

    public MercadoPagoProperties {
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            timeout = Duration.ofSeconds(15);
        }
        if (vencimientoCobro == null || vencimientoCobro.isZero() || vencimientoCobro.isNegative()) {
            vencimientoCobro = Duration.ofMinutes(10);
        }
        url = url == null || url.isBlank() ? URL_OFICIAL : url.strip().replaceAll("/+$", "");
    }

    /** @return true si está configurada la clave del Access Token. */
    public boolean tieneClaveToken() {
        return claveToken != null && !claveToken.isBlank();
    }

    @Override
    public String toString() {
        // Nunca mostrar la clave.
        return "MercadoPagoProperties[timeout=" + timeout + ", vencimientoCobro=" + vencimientoCobro
                + ", url=" + url + ", claveToken=" + (tieneClaveToken() ? "***" : "") + "]";
    }

}
