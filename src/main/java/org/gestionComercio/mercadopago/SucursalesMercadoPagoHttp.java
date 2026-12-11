package org.gestionComercio.mercadopago;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.gestionComercio.mercadopago.VerificadorMercadoPago.Caja;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.gestionComercio.mercadopago.VerificadorMercadoPagoHttp.texto;

/**
 * Implementación con la API de Mercado Pago:
 * {@code GET /users/{user_id}/stores/search}, {@code POST /users/{user_id}/stores},
 * {@code GET /v2/pos?store_id=} y {@code POST /v2/pos}.
 */
@Component
public class SucursalesMercadoPagoHttp implements SucursalesMercadoPago {

    /** Tamaño de página de las búsquedas (máximo de la API de cajas). */
    static final int PAGINA = 30;

    /** Páginas como máximo, para no consultar sin fin si la respuesta no trae el total. */
    static final int PAGINAS_MAXIMO = 20;

    /**
     * Modo de la caja: atendida, el cajero crea la order desde el sistema y el
     * cliente escanea el QR estático de la caja.
     */
    static final String MODO_CAJA = "pdv";

    private final MercadoPagoHttp http;

    public SucursalesMercadoPagoHttp(MercadoPagoHttp http) {
        this.http = http;
    }

    @Override
    public List<Sucursal> sucursales(CredencialMercadoPago credencial, String userId) {

        List<Sucursal> sucursales = new ArrayList<>();

        for (int pagina = 0; pagina < PAGINAS_MAXIMO; pagina++) {

            JsonNode nodo = http.enviar(credencial, "GET", "/users/" + codificar(userId) + "/stores/search?limit="
                    + PAGINA + "&offset=" + pagina * PAGINA, null, null);

            // La documentación muestra la respuesta dentro de un arreglo.
            if (nodo.isArray()) {
                nodo = nodo.path(0);
            }

            JsonNode resultados = nodo.path("results");

            for (JsonNode sucursal : resultados) {
                sucursales.add(leerSucursal(sucursal));
            }

            if (!hayMas(nodo, resultados, pagina)) {
                break;
            }
        }

        return sucursales;
    }

    @Override
    public List<Caja> cajas(CredencialMercadoPago credencial, String sucursalId) {

        List<Caja> cajas = new ArrayList<>();

        for (int pagina = 0; pagina < PAGINAS_MAXIMO; pagina++) {

            JsonNode nodo = http.enviar(credencial, "GET", "/v2/pos?store_id=" + codificar(sucursalId)
                    + "&limit=" + PAGINA + "&offset=" + pagina * PAGINA, null, null);
            JsonNode resultados = VerificadorMercadoPagoHttp.lista(nodo);

            for (JsonNode caja : resultados) {
                cajas.add(VerificadorMercadoPagoHttp.leerCaja(caja));
            }

            if (!hayMas(nodo, resultados, pagina)) {
                break;
            }
        }

        return cajas;
    }

    @Override
    public Sucursal crearSucursal(CredencialMercadoPago credencial, String userId, NuevaSucursal sucursal) {

        ObjectNode cuerpo = http.json().createObjectNode();
        cuerpo.put("name", sucursal.nombre());
        cuerpo.put("external_id", sucursal.externalId());

        ObjectNode ubicacion = cuerpo.putObject("location");
        ubicacion.put("street_number", sucursal.numero());
        ubicacion.put("street_name", sucursal.calle());
        ubicacion.put("city_name", sucursal.ciudad());
        ubicacion.put("state_name", sucursal.provincia());
        ubicacion.put("latitude", sucursal.latitud());
        ubicacion.put("longitude", sucursal.longitud());
        if (sucursal.referencia() != null && !sucursal.referencia().isBlank()) {
            ubicacion.put("reference", sucursal.referencia());
        }

        JsonNode nodo = http.enviar(credencial, "POST", "/users/" + codificar(userId) + "/stores", cuerpo, null);

        if (texto(nodo.path("id")) == null) {
            throw new MercadoPagoComunicacionException("Mercado Pago respondió sin el identificador de la sucursal.");
        }

        return leerSucursal(nodo);
    }

    @Override
    public Caja crearCaja(CredencialMercadoPago credencial, NuevaCaja caja, String claveIdempotencia) {

        ObjectNode cuerpo = http.json().createObjectNode();
        cuerpo.put("name", caja.nombre());
        cuerpo.put("store_id", caja.sucursalId());
        cuerpo.put("external_id", caja.externalId());
        cuerpo.putObject("config").putObject("qr").put("operating_mode", MODO_CAJA);

        JsonNode nodo = http.enviar(credencial, "POST", "/v2/pos", cuerpo, claveIdempotencia);

        if (texto(nodo.path("id")) == null) {
            throw new MercadoPagoComunicacionException("Mercado Pago respondió sin el identificador de la caja.");
        }

        return VerificadorMercadoPagoHttp.leerCaja(nodo);
    }

    private static Sucursal leerSucursal(JsonNode nodo) {

        JsonNode ubicacion = nodo.path("location");
        String direccion = texto(ubicacion.path("address_line"));

        if (direccion == null) {
            String calle = texto(ubicacion.path("street_name"));
            String numero = texto(ubicacion.path("street_number"));
            String ciudad = texto(ubicacion.path("city_name"));
            direccion = calle == null ? ciudad
                    : calle + (numero == null ? "" : " " + numero) + (ciudad == null ? "" : ", " + ciudad);
        }

        return new Sucursal(texto(nodo.path("id")), texto(nodo.path("name")), texto(nodo.path("external_id")),
                direccion);
    }

    /** Si hay otra página: según el total informado o, si no viene, si la página vino completa. */
    private static boolean hayMas(JsonNode nodo, JsonNode resultados, int pagina) {

        JsonNode total = nodo.path("paging").path("total");

        if (total.isNumber()) {
            return (long) (pagina + 1) * PAGINA < total.asLong();
        }

        return resultados.size() >= PAGINA;
    }

    private static String codificar(String valor) {
        return URLEncoder.encode(valor, StandardCharsets.UTF_8);
    }

}
