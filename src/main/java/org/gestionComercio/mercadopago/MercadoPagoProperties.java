package org.gestionComercio.mercadopago;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Configuración técnica de los cobros con QR (prefijo {@code mercadopago.} en
 * application.properties). Los datos del comercio (Access Token, caja) están
 * en la base: ver {@code ConfiguracionMercadoPago}.
 *
 * @param claveToken        clave con que se cifra el Access Token guardado en la base;
 *                          la misma en todas las PC del comercio
 * @param timeout           tiempo máximo de espera de cada llamada a Mercado Pago
 * @param vencimientoCobro  tiempo que tiene el cliente para pagar un cobro
 * @param intervaloConsulta cada cuánto se consulta a Mercado Pago un cobro que espera el pago
 * @param intervaloRecuperacion cada cuánto se vuelven a consultar, mientras la aplicación
 *                          está abierta, los cobros que quedaron sin resolver
 * @param url               reemplaza la dirección de la API (vacía: la oficial)
 */
@ConfigurationProperties(prefix = "mercadopago")
public record MercadoPagoProperties(
        String claveToken,
        Duration timeout,
        Duration vencimientoCobro,
        Duration intervaloConsulta,
        Duration intervaloRecuperacion,
        String url
) {

    public static final String URL_OFICIAL = "https://api.mercadopago.com";

    /** Intervalo mínimo entre consultas, para no superar el límite de pedidos de Mercado Pago. */
    public static final Duration INTERVALO_MINIMO = Duration.ofSeconds(1);

    /** Intervalo mínimo de la recuperación: consulta todos los cobros pendientes de todas las PC. */
    public static final Duration INTERVALO_RECUPERACION_MINIMO = Duration.ofSeconds(15);

    public MercadoPagoProperties {
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            timeout = Duration.ofSeconds(15);
        }
        if (vencimientoCobro == null || vencimientoCobro.isZero() || vencimientoCobro.isNegative()) {
            vencimientoCobro = Duration.ofMinutes(10);
        }
        if (intervaloConsulta == null || intervaloConsulta.isZero() || intervaloConsulta.isNegative()) {
            intervaloConsulta = Duration.ofSeconds(3);
        } else if (intervaloConsulta.compareTo(INTERVALO_MINIMO) < 0) {
            intervaloConsulta = INTERVALO_MINIMO;
        }
        if (intervaloRecuperacion == null || intervaloRecuperacion.isZero() || intervaloRecuperacion.isNegative()) {
            intervaloRecuperacion = Duration.ofMinutes(1);
        } else if (intervaloRecuperacion.compareTo(INTERVALO_RECUPERACION_MINIMO) < 0) {
            intervaloRecuperacion = INTERVALO_RECUPERACION_MINIMO;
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
                + ", intervaloConsulta=" + intervaloConsulta + ", intervaloRecuperacion=" + intervaloRecuperacion
                + ", url=" + url + ", claveToken=" + (tieneClaveToken() ? "***" : "") + "]";
    }

}
