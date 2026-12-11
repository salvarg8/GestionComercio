package org.gestionComercio.mercadopago;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.NullNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * Envía pedidos JSON a la API de Mercado Pago con el Access Token del
 * comercio y un tiempo máximo de espera ({@code mercadopago.timeout}).
 *
 * <p>Registra cada pedido y respuesta en el log {@code org.gestionComercio.mercadopago}
 * (nivel DEBUG) sin datos sensibles: el encabezado Authorization nunca se
 * registra, y los campos de credenciales y el propio Access Token se
 * reemplazan por "***".
 */
@Slf4j
@Component
public class MercadoPagoHttp {

    /** Largo máximo del cuerpo de una respuesta de error que se muestra al usuario. */
    static final int LARGO_MAXIMO_DETALLE = 200;

    /** Campos JSON cuyo valor no se registra en el log. */
    private static final Pattern SENSIBLES = Pattern.compile(
            "(?i)(\"(?:access_token|refresh_token|client_secret|token)\"\\s*:\\s*\")[^\"]*(\")");

    private final HttpClient http;
    private final MercadoPagoProperties properties;
    private final ObjectMapper json = new ObjectMapper();

    public MercadoPagoHttp(MercadoPagoProperties properties) {
        this.properties = properties;
        this.http = HttpClient.newBuilder()
                .connectTimeout(properties.timeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /** Para armar los cuerpos de los pedidos y leer las respuestas. */
    public ObjectMapper json() {
        return json;
    }

    /**
     * @param metodo            GET, POST, PUT...
     * @param ruta              ruta de la API, con la barra inicial (por ejemplo /v1/orders)
     * @param cuerpo            objeto que se envía como JSON; null para un pedido sin cuerpo
     * @param claveIdempotencia encabezado X-Idempotency-Key; null para no enviarlo
     * @return la respuesta (NullNode si vino vacía)
     * @throws MercadoPagoComunicacionException si no hubo respuesta válida (no se sabe si se procesó)
     * @throws MercadoPagoException             si Mercado Pago respondió con un error
     */
    public JsonNode enviar(CredencialMercadoPago credencial, String metodo, String ruta, Object cuerpo,
                           String claveIdempotencia) {

        String token = credencial.accessToken();
        String texto = cuerpo == null ? null : serializar(cuerpo);

        log.debug("Mercado Pago pedido {} {}{}: {}", metodo, ruta,
                claveIdempotencia == null ? "" : " (idempotencia " + claveIdempotencia + ")",
                texto == null ? "" : sinDatosSensibles(texto, token));

        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(properties.url() + ruta))
                .timeout(properties.timeout())
                .header("Authorization", "Bearer " + token)
                .header("Accept", "application/json")
                .method(metodo, texto == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(texto, StandardCharsets.UTF_8));

        if (texto != null) {
            builder.header("Content-Type", "application/json");
        }

        if (claveIdempotencia != null) {
            builder.header("X-Idempotency-Key", claveIdempotencia);
        }

        HttpResponse<String> response;

        try {
            response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException e) {
            throw new MercadoPagoComunicacionException("Mercado Pago no respondió a tiempo ("
                    + properties.timeout().toSeconds() + " s). Verifique la conexión a internet.", e);
        } catch (IOException e) {
            throw new MercadoPagoComunicacionException("No se pudo conectar con Mercado Pago: "
                    + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage())
                    + ". Verifique la conexión a internet.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MercadoPagoComunicacionException("Se interrumpió la comunicación con Mercado Pago.", e);
        }

        int status = response.statusCode();
        String respuesta = response.body() == null ? "" : response.body();

        log.debug("Mercado Pago respuesta {} {} HTTP {}: {}", metodo, ruta, status,
                sinDatosSensibles(respuesta, token));

        if (status >= 200 && status < 300) {
            return leer(respuesta);
        }

        throw error(status, respuesta, token);
    }

    private String serializar(Object cuerpo) {
        try {
            return cuerpo instanceof String s ? s : json.writeValueAsString(cuerpo);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("No se pudo armar el pedido a Mercado Pago: " + e.getMessage(), e);
        }
    }

    private JsonNode leer(String respuesta) {

        if (respuesta.isBlank()) {
            return NullNode.getInstance();
        }

        try {
            return json.readTree(respuesta);
        } catch (JsonProcessingException e) {
            // Respondió bien pero no se entiende qué: no se sabe en qué quedó el pedido.
            throw new MercadoPagoComunicacionException(
                    "Mercado Pago devolvió una respuesta que no se pudo leer.", e);
        }
    }

    /** Traduce una respuesta de error a la excepción que corresponde, con un mensaje para el usuario. */
    MercadoPagoException error(int status, String respuesta, String token) {

        String detalle = sinDatosSensibles(detalle(respuesta), token);

        if (status == 401 || status == 403) {
            return new MercadoPagoException("Mercado Pago rechazó las credenciales (HTTP " + status
                    + "). Verifique el Access Token en la configuración de Mercado Pago."
                    + (detalle.isEmpty() ? "" : " Detalle: " + detalle));
        }

        if (status == 408 || status == 429 || status >= 500) {
            return new MercadoPagoComunicacionException("Mercado Pago no pudo procesar el pedido en este momento"
                    + " (HTTP " + status + "). Vuelva a consultar el cobro antes de reintentarlo."
                    + (detalle.isEmpty() ? "" : " Detalle: " + detalle));
        }

        if (status == 404) {
            return new MercadoPagoException("Mercado Pago no encontró el cobro (HTTP 404)."
                    + (detalle.isEmpty() ? "" : " Detalle: " + detalle));
        }

        return new MercadoPagoException("Mercado Pago rechazó el pedido (HTTP " + status + ")"
                + (detalle.isEmpty() ? "." : ": " + detalle));
    }

    /** Mensaje de error de la respuesta: "message", o el primero de "errors"; si no es JSON, el texto recortado. */
    private String detalle(String respuesta) {

        if (respuesta == null || respuesta.isBlank()) {
            return "";
        }

        try {
            JsonNode nodo = json.readTree(respuesta);
            JsonNode primerError = nodo.path("errors").path(0);

            String mensaje = primerError.path("message").asText("");
            if (mensaje.isBlank()) {
                mensaje = nodo.path("message").asText("");
            }

            if (!mensaje.isBlank()) {
                String codigo = primerError.path("code").asText(nodo.path("error").asText(""));
                return recortar(mensaje + (codigo.isBlank() ? "" : " (" + codigo + ")"));
            }
        } catch (JsonProcessingException e) {
            // No es JSON: se muestra el texto.
        }

        return recortar(respuesta.strip());
    }

    private static String recortar(String texto) {
        return texto.length() <= LARGO_MAXIMO_DETALLE ? texto : texto.substring(0, LARGO_MAXIMO_DETALLE) + "...";
    }

    /** Reemplaza por "***" los campos de credenciales y cualquier aparición del Access Token. */
    static String sinDatosSensibles(String texto, String token) {

        String limpio = SENSIBLES.matcher(texto).replaceAll("$1***$2");

        return token == null || token.isBlank() ? limpio : limpio.replace(token, "***");
    }

}
