package org.gestionComercio.mercadopago;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Implementación con la API de Mercado Pago: {@code GET /users/me} y
 * {@code GET /v2/pos?external_id=}.
 */
@Component
public class VerificadorMercadoPagoHttp implements VerificadorMercadoPago {

    private final MercadoPagoHttp http;

    public VerificadorMercadoPagoHttp(MercadoPagoHttp http) {
        this.http = http;
    }

    @Override
    public Cuenta cuenta(CredencialMercadoPago credencial) {

        JsonNode nodo = http.enviar(credencial, "GET", "/users/me", null, null);

        String id = texto(nodo.path("id"));

        if (id == null) {
            throw new MercadoPagoComunicacionException("Mercado Pago respondió sin los datos de la cuenta.");
        }

        JsonNode tags = nodo.path("tags");
        Boolean dePrueba = null;

        if (tags.isArray()) {
            dePrueba = false;
            for (JsonNode tag : tags) {
                if ("test_user".equalsIgnoreCase(tag.asText())) {
                    dePrueba = true;
                }
            }
        }

        String nombre = texto(nodo.path("nickname"));

        return new Cuenta(id, nombre == null ? texto(nodo.path("email")) : nombre, dePrueba);
    }

    @Override
    public Optional<Caja> caja(CredencialMercadoPago credencial, String externalPosId) {

        JsonNode nodo = http.enviar(credencial, "GET",
                "/v2/pos?external_id=" + URLEncoder.encode(externalPosId, StandardCharsets.UTF_8), null, null);

        for (JsonNode caja : lista(nodo)) {
            if (externalPosId.equalsIgnoreCase(texto(caja.path("external_id")))) {
                return Optional.of(leerCaja(caja));
            }
        }

        return Optional.empty();
    }

    /** La lista de cajas de una respuesta: la documentación la nombra "data"; versiones anteriores, "results". */
    static JsonNode lista(JsonNode nodo) {
        return nodo.path("data").isArray() ? nodo.path("data") : nodo.path("results");
    }

    /** Una caja como la devuelve Mercado Pago (búsqueda o alta). */
    static Caja leerCaja(JsonNode caja) {

        JsonNode qr = caja.path("qr_response").isMissingNode() ? caja.path("qr") : caja.path("qr_response");

        return new Caja(
                texto(caja.path("id")),
                texto(caja.path("name")),
                texto(caja.path("external_id")),
                texto(caja.path("store_id")),
                !"inactive".equalsIgnoreCase(texto(caja.path("status"))),
                texto(qr.path("template_document")));
    }

    static String texto(JsonNode nodo) {
        return nodo == null || nodo.isMissingNode() || nodo.isNull() || nodo.asText().isBlank() ? null : nodo.asText();
    }

}
