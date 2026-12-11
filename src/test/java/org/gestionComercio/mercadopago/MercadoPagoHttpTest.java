package org.gestionComercio.mercadopago;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** El cliente HTTP contra un servidor local que imita respuestas de Mercado Pago. */
class MercadoPagoHttpTest {

    private static final String TOKEN = "APP_USR-9999888877776666-112525-tokensecreto-123456";
    private static final CredencialMercadoPago CREDENCIAL = new CredencialMercadoPago(TOKEN, "CAJA001");

    private HttpServer servidor;
    private final Map<String, String> recibido = new ConcurrentHashMap<>();
    private volatile int status = 200;
    private volatile String respuesta = "{}";
    private volatile long demoraMs;

    private Logger logger;
    private ListAppender<ILoggingEvent> logs;
    private Level nivelAnterior;

    @BeforeEach
    void setUp() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", this::responder);
        servidor.start();

        logger = (Logger) LoggerFactory.getLogger(MercadoPagoHttp.class);
        nivelAnterior = logger.getLevel();
        logger.setLevel(Level.DEBUG);
        logs = new ListAppender<>();
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void tearDown() {
        servidor.stop(0);
        logger.detachAppender(logs);
        logger.setLevel(nivelAnterior);
    }

    private void responder(HttpExchange exchange) throws IOException {
        recibido.put("metodo", exchange.getRequestMethod());
        recibido.put("ruta", exchange.getRequestURI().getPath());
        recibido.put("authorization", String.valueOf(exchange.getRequestHeaders().getFirst("Authorization")));
        recibido.put("idempotencia", String.valueOf(exchange.getRequestHeaders().getFirst("X-Idempotency-Key")));
        recibido.put("contentType", String.valueOf(exchange.getRequestHeaders().getFirst("Content-Type")));
        recibido.put("cuerpo", new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));

        if (demoraMs > 0) {
            try {
                Thread.sleep(demoraMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        byte[] bytes = respuesta.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            exchange.getResponseBody().write(bytes);
        }
        exchange.close();
    }

    private MercadoPagoHttp cliente(Duration timeout) {
        String url = "http://127.0.0.1:" + servidor.getAddress().getPort();
        return new MercadoPagoHttp(new MercadoPagoProperties(null, timeout, null, null, null, url));
    }

    private MercadoPagoHttp cliente() {
        return cliente(Duration.ofSeconds(5));
    }

    @Test
    @DisplayName("envía el token, la clave de idempotencia y el cuerpo JSON, y lee la respuesta")
    void pedidoCompleto() {
        respuesta = "{\"id\":\"ORD123\",\"status\":\"created\"}";

        JsonNode nodo = cliente().enviar(CREDENCIAL, "POST", "/v1/orders",
                Map.of("external_reference", "GC-1", "total_amount", "1500.00"), "GC-1");

        assertThat(nodo.path("id").asText()).isEqualTo("ORD123");
        assertThat(recibido).containsEntry("metodo", "POST")
                .containsEntry("ruta", "/v1/orders")
                .containsEntry("authorization", "Bearer " + TOKEN)
                .containsEntry("idempotencia", "GC-1")
                .containsEntry("contentType", "application/json");
        assertThat(recibido.get("cuerpo")).contains("\"external_reference\":\"GC-1\"");
    }

    @Test
    @DisplayName("un pedido sin cuerpo no envía Content-Type ni clave de idempotencia; respuesta vacía = NullNode")
    void sinCuerpo() {
        status = 204;
        respuesta = "";

        JsonNode nodo = cliente().enviar(CREDENCIAL, "GET", "/v1/orders/ORD123", null, null);

        assertThat(nodo.isNull()).isTrue();
        assertThat(recibido).containsEntry("metodo", "GET")
                .containsEntry("idempotencia", "null")
                .containsEntry("contentType", "null");
    }

    @Test
    @DisplayName("credenciales rechazadas: error de Mercado Pago (el pedido no se procesó)")
    void credencialesRechazadas() {
        status = 401;
        respuesta = "{\"message\":\"invalid access token\",\"error\":\"unauthorized\"}";

        assertThatThrownBy(() -> cliente().enviar(CREDENCIAL, "GET", "/v1/orders/1", null, null))
                .isInstanceOf(MercadoPagoException.class)
                .isNotInstanceOf(MercadoPagoComunicacionException.class)
                .hasMessageContaining("rechazó las credenciales")
                .hasMessageContaining("invalid access token");
    }

    @Test
    @DisplayName("datos inválidos: muestra el primer error de la respuesta")
    void datosInvalidos() {
        status = 400;
        respuesta = "{\"errors\":[{\"code\":\"invalid_total_amount\",\"message\":\"total_amount must be positive\"}]}";

        assertThatThrownBy(() -> cliente().enviar(CREDENCIAL, "POST", "/v1/orders", "{}", "GC-1"))
                .isInstanceOf(MercadoPagoException.class)
                .isNotInstanceOf(MercadoPagoComunicacionException.class)
                .hasMessageContaining("total_amount must be positive (invalid_total_amount)");
    }

    @Test
    @DisplayName("error del servidor: resultado desconocido")
    void errorDelServidor() {
        status = 503;
        respuesta = "Service Unavailable";

        assertThatThrownBy(() -> cliente().enviar(CREDENCIAL, "POST", "/v1/orders", "{}", "GC-1"))
                .isInstanceOf(MercadoPagoComunicacionException.class)
                .hasMessageContaining("HTTP 503");
    }

    @Test
    @DisplayName("si no responde dentro del tiempo máximo: resultado desconocido")
    void tiempoAgotado() {
        demoraMs = 2000;

        assertThatThrownBy(() -> cliente(Duration.ofMillis(300)).enviar(CREDENCIAL, "GET", "/v1/orders/1", null, null))
                .isInstanceOf(MercadoPagoComunicacionException.class)
                .hasMessageContaining("no respondió a tiempo");
    }

    @Test
    @DisplayName("sin conexión: resultado desconocido")
    void sinConexion() throws IOException {
        int puertoLibre;
        try (ServerSocket socket = new ServerSocket(0)) {
            puertoLibre = socket.getLocalPort();
        }
        MercadoPagoHttp http = new MercadoPagoHttp(
                new MercadoPagoProperties(null, Duration.ofSeconds(2), null, null, null, "http://127.0.0.1:" + puertoLibre));

        assertThatThrownBy(() -> http.enviar(CREDENCIAL, "GET", "/v1/orders/1", null, null))
                .isInstanceOf(MercadoPagoComunicacionException.class)
                .hasMessageContaining("No se pudo conectar");
    }

    @Test
    @DisplayName("una respuesta correcta que no es JSON: resultado desconocido")
    void respuestaIlegible() {
        respuesta = "<html>proxy</html>";

        assertThatThrownBy(() -> cliente().enviar(CREDENCIAL, "GET", "/v1/orders/1", null, null))
                .isInstanceOf(MercadoPagoComunicacionException.class);
    }

    @Test
    @DisplayName("el log registra pedido y respuesta sin el Access Token ni campos de credenciales")
    void logSinCredenciales() {
        // Una respuesta que repite el token (no debería pasar, pero no tiene que llegar al log).
        respuesta = "{\"id\":\"ORD1\",\"access_token\":\"" + TOKEN + "\",\"echo\":\"Bearer " + TOKEN + "\"}";

        cliente().enviar(CREDENCIAL, "POST", "/v1/orders", Map.of("token", "otro-secreto", "monto", 10), "GC-9");

        assertThat(logs.list).hasSizeGreaterThanOrEqualTo(2);
        assertThat(logs.list).allSatisfy(evento -> assertThat(evento.getFormattedMessage())
                .doesNotContain(TOKEN)
                .doesNotContain("otro-secreto"));
        assertThat(logs.list.get(0).getFormattedMessage()).contains("/v1/orders").contains("GC-9");
    }

    @Test
    @DisplayName("el mensaje de error tampoco muestra el token")
    void errorSinToken() {
        status = 400;
        respuesta = "{\"message\":\"bad token " + TOKEN + "\"}";

        assertThatThrownBy(() -> cliente().enviar(CREDENCIAL, "GET", "/v1/orders/1", null, null))
                .isInstanceOf(MercadoPagoException.class)
                .hasMessageNotContaining(TOKEN);
    }

    @Test
    @DisplayName("la credencial y las propiedades no muestran secretos en toString")
    void toStringSinSecretos() {
        assertThat(CREDENCIAL.toString()).doesNotContain(TOKEN).contains("CAJA001");
        assertThat(new MercadoPagoProperties("clave-secreta", null, null, null, null, null).toString())
                .doesNotContain("clave-secreta")
                .contains(MercadoPagoProperties.URL_OFICIAL);
    }

}
