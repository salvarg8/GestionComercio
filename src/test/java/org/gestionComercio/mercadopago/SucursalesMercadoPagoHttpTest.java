package org.gestionComercio.mercadopago;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.gestionComercio.mercadopago.SucursalesMercadoPago.NuevaCaja;
import org.gestionComercio.mercadopago.SucursalesMercadoPago.NuevaSucursal;
import org.gestionComercio.mercadopago.SucursalesMercadoPago.Sucursal;
import org.gestionComercio.mercadopago.VerificadorMercadoPago.Caja;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Sucursales y cajas contra un servidor local que imita a Mercado Pago. */
class SucursalesMercadoPagoHttpTest {

    private static final CredencialMercadoPago CREDENCIAL = new CredencialMercadoPago("APP_USR-token", null);

    private final ObjectMapper json = new ObjectMapper();
    private HttpServer servidor;
    private SucursalesMercadoPagoHttp api;

    /** Respuesta según la ruta y la consulta recibidas ("GET /v2/pos?..."). */
    private volatile Function<String, Object[]> responder = pedido -> new Object[]{200, "{}"};
    private final List<Map<String, String>> pedidos = new ArrayList<>();

    @BeforeEach
    void setUp() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", this::responder);
        servidor.start();
        api = new SucursalesMercadoPagoHttp(new MercadoPagoHttp(new MercadoPagoProperties(null,
                Duration.ofSeconds(5), null, null, null, "http://127.0.0.1:" + servidor.getAddress().getPort())));
    }

    @AfterEach
    void tearDown() {
        servidor.stop(0);
    }

    private void responder(HttpExchange exchange) throws IOException {

        String pedido = exchange.getRequestMethod() + " " + exchange.getRequestURI();
        Map<String, String> datos = new ConcurrentHashMap<>();
        datos.put("pedido", pedido);
        datos.put("cuerpo", new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        datos.put("clave", String.valueOf(exchange.getRequestHeaders().getFirst("X-Idempotency-Key")));
        synchronized (pedidos) {
            pedidos.add(datos);
        }

        Object[] respuesta = responder.apply(pedido);
        byte[] bytes = ((String) respuesta[1]).getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders((int) respuesta[0], bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    @Test
    @DisplayName("lista las sucursales de la cuenta (la respuesta viene dentro de un arreglo)")
    void sucursales() {
        responder = pedido -> new Object[]{200, "[{\"paging\":{\"total\":2,\"offset\":0,\"limit\":30},\"results\":["
                + "{\"id\":11,\"name\":\"Centro\",\"external_id\":\"SUC001\",\"location\":{\"address_line\":"
                + "\"Av. Siempre Viva 742, Rosario\"}},"
                + "{\"id\":\"12\",\"name\":\"Norte\",\"location\":{\"street_name\":\"Mitre\",\"street_number\":\"10\","
                + "\"city_name\":\"Salta\"}}]}]"};

        List<Sucursal> sucursales = api.sucursales(CREDENCIAL, "123");

        assertThat(sucursales).containsExactly(
                new Sucursal("11", "Centro", "SUC001", "Av. Siempre Viva 742, Rosario"),
                new Sucursal("12", "Norte", null, "Mitre 10, Salta"));
        assertThat(pedidos).singleElement().satisfies(p ->
                assertThat(p.get("pedido")).isEqualTo("GET /users/123/stores/search?limit=30&offset=0"));
    }

    @Test
    @DisplayName("las cajas de una sucursal se piden por páginas hasta completar el total")
    void cajasPaginadas() {
        responder = pedido -> {
            int offset = pedido.contains("offset=0") ? 0 : 30;
            int cantidad = offset == 0 ? 30 : 5;
            StringBuilder data = new StringBuilder();
            for (int i = 0; i < cantidad; i++) {
                data.append(i == 0 ? "" : ",").append("{\"id\":").append(offset + i).append(",\"name\":\"Caja\","
                        + "\"external_id\":\"CAJA").append(offset + i).append("\",\"store_id\":\"11\"}");
            }
            return new Object[]{200, "{\"paging\":{\"total\":35,\"offset\":" + offset + ",\"limit\":30},\"data\":["
                    + data + "]}"};
        };

        List<Caja> cajas = api.cajas(CREDENCIAL, "11");

        assertThat(cajas).hasSize(35);
        assertThat(cajas.get(34).externalId()).isEqualTo("CAJA34");
        assertThat(pedidos).extracting(p -> p.get("pedido")).containsExactly(
                "GET /v2/pos?store_id=11&limit=30&offset=0",
                "GET /v2/pos?store_id=11&limit=30&offset=30");
    }

    @Test
    @DisplayName("crea la sucursal con su ubicación")
    void crearSucursal() throws IOException {
        responder = pedido -> new Object[]{200, "{\"id\":99,\"name\":\"Centro\",\"external_id\":\"SUC001\","
                + "\"location\":{\"address_line\":\"Mitre 10, Rosario, Santa Fe\"}}"};

        Sucursal creada = api.crearSucursal(CREDENCIAL, "123", new NuevaSucursal("Centro", "SUC001", "Mitre", "10",
                "Rosario", "Santa Fe", new BigDecimal("-32.9468"), new BigDecimal("-60.6393"), null));

        assertThat(creada).isEqualTo(new Sucursal("99", "Centro", "SUC001", "Mitre 10, Rosario, Santa Fe"));

        Map<String, String> pedido = pedidos.get(0);
        assertThat(pedido.get("pedido")).isEqualTo("POST /users/123/stores");
        JsonNode cuerpo = json.readTree(pedido.get("cuerpo"));
        assertThat(cuerpo.path("name").asText()).isEqualTo("Centro");
        assertThat(cuerpo.path("external_id").asText()).isEqualTo("SUC001");
        assertThat(cuerpo.path("location").path("street_name").asText()).isEqualTo("Mitre");
        assertThat(cuerpo.path("location").path("street_number").asText()).isEqualTo("10");
        assertThat(cuerpo.path("location").path("city_name").asText()).isEqualTo("Rosario");
        assertThat(cuerpo.path("location").path("state_name").asText()).isEqualTo("Santa Fe");
        assertThat(cuerpo.path("location").path("latitude").decimalValue()).isEqualByComparingTo("-32.9468");
        assertThat(cuerpo.path("location").path("longitude").decimalValue()).isEqualByComparingTo("-60.6393");
        assertThat(cuerpo.path("location").has("reference")).isFalse();
    }

    @Test
    @DisplayName("crea la caja atendida (pdv) con su clave de idempotencia y devuelve su QR")
    void crearCaja() throws IOException {
        responder = pedido -> new Object[]{201, "{\"id\":5,\"name\":\"Caja 1\",\"external_id\":\"SUC001CAJA1\","
                + "\"store_id\":\"99\",\"status\":\"active\",\"qr_response\":{\"template_document\":\"https://qr.pdf\"}}"};

        Caja caja = api.crearCaja(CREDENCIAL, new NuevaCaja("99", "Caja 1", "SUC001CAJA1"), "GC-CAJA-SUC001CAJA1");

        assertThat(caja).isEqualTo(new Caja("5", "Caja 1", "SUC001CAJA1", "99", true, "https://qr.pdf"));

        Map<String, String> pedido = pedidos.get(0);
        assertThat(pedido.get("pedido")).isEqualTo("POST /v2/pos");
        assertThat(pedido.get("clave")).isEqualTo("GC-CAJA-SUC001CAJA1");
        JsonNode cuerpo = json.readTree(pedido.get("cuerpo"));
        assertThat(cuerpo.path("store_id").asText()).isEqualTo("99");
        assertThat(cuerpo.path("external_id").asText()).isEqualTo("SUC001CAJA1");
        assertThat(cuerpo.path("name").asText()).isEqualTo("Caja 1");
        assertThat(cuerpo.path("config").path("qr").path("operating_mode").asText()).isEqualTo("pdv");
    }

    @Test
    @DisplayName("una caja repetida se informa con su código de error")
    void cajaRepetida() {
        responder = pedido -> new Object[]{409, "{\"error\":\"pos_already_exists\",\"message\":\"POS already exists\"}"};

        assertThatThrownBy(() -> api.crearCaja(CREDENCIAL, new NuevaCaja("99", "Caja 1", "CAJA1"), "GC-CAJA-CAJA1"))
                .isInstanceOf(MercadoPagoException.class)
                .satisfies(e -> assertThat(((MercadoPagoException) e).esCodigo("pos_already_exists")).isTrue());
    }

}
