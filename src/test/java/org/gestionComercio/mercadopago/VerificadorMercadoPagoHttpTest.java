package org.gestionComercio.mercadopago;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Consultas de la prueba de conexión contra un servidor local que imita a Mercado Pago. */
class VerificadorMercadoPagoHttpTest {

    private static final CredencialMercadoPago CREDENCIAL = new CredencialMercadoPago("APP_USR-token", "CAJA001");

    private HttpServer servidor;
    private VerificadorMercadoPagoHttp verificador;
    private final Map<String, String> respuestas = new ConcurrentHashMap<>();
    private volatile int status = 200;
    private volatile String rutaRecibida;

    @BeforeEach
    void setUp() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", this::responder);
        servidor.start();
        verificador = new VerificadorMercadoPagoHttp(new MercadoPagoHttp(new MercadoPagoProperties(null,
                Duration.ofSeconds(5), null, null, null, "http://127.0.0.1:" + servidor.getAddress().getPort())));
    }

    @AfterEach
    void tearDown() {
        servidor.stop(0);
    }

    private void responder(HttpExchange exchange) throws IOException {
        rutaRecibida = exchange.getRequestURI().toString();
        String respuesta = respuestas.getOrDefault(exchange.getRequestURI().getPath(), "{}");
        byte[] bytes = respuesta.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    @Test
    @DisplayName("cuenta del token: id, nombre y si es usuario de prueba")
    void cuenta() {
        respuestas.put("/users/me", "{\"id\":123,\"nickname\":\"TESTUSER1\",\"tags\":[\"normal\",\"test_user\"]}");

        VerificadorMercadoPago.Cuenta cuenta = verificador.cuenta(CREDENCIAL);

        assertThat(cuenta).isEqualTo(new VerificadorMercadoPago.Cuenta("123", "TESTUSER1", true));
        assertThat(rutaRecibida).isEqualTo("/users/me");

        respuestas.put("/users/me", "{\"id\":7,\"nickname\":\"COMERCIO\",\"tags\":[\"normal\"]}");
        assertThat(verificador.cuenta(CREDENCIAL).dePrueba()).isFalse();

        respuestas.put("/users/me", "{\"id\":7,\"nickname\":\"COMERCIO\"}");
        assertThat(verificador.cuenta(CREDENCIAL).dePrueba()).isNull();
    }

    @Test
    @DisplayName("token rechazado: error de credenciales")
    void tokenRechazado() {
        status = 401;
        respuestas.put("/users/me", "{\"message\":\"invalid access token\",\"error\":\"unauthorized\"}");

        assertThatThrownBy(() -> verificador.cuenta(CREDENCIAL))
                .isInstanceOf(MercadoPagoException.class)
                .isNotInstanceOf(MercadoPagoComunicacionException.class)
                .hasMessageContaining("rechazó las credenciales");
    }

    @Test
    @DisplayName("busca la caja por external_id y devuelve su QR para imprimir")
    void caja() {
        respuestas.put("/v2/pos", "{\"paging\":{\"total\":1},\"data\":[{\"id\":9,\"name\":\"Caja 1\","
                + "\"status\":\"active\",\"external_id\":\"CAJA001\",\"store_id\":\"77\",\"qr_response\":{\"template_document\":"
                + "\"https://mp/qr.pdf\",\"image\":\"https://mp/qr.png\"}}]}");

        VerificadorMercadoPago.Caja caja = verificador.caja(CREDENCIAL, "CAJA001").orElseThrow();

        assertThat(caja).isEqualTo(new VerificadorMercadoPago.Caja("9", "Caja 1", "CAJA001", "77", true,
                "https://mp/qr.pdf"));
        assertThat(rutaRecibida).isEqualTo("/v2/pos?external_id=CAJA001");
    }

    @Test
    @DisplayName("una caja inexistente o de otro external_id no se encuentra; una inactiva se informa")
    void cajaInexistente() {
        respuestas.put("/v2/pos", "{\"paging\":{\"total\":0},\"data\":[]}");
        assertThat(verificador.caja(CREDENCIAL, "CAJA001")).isEmpty();

        respuestas.put("/v2/pos", "{\"data\":[{\"id\":1,\"external_id\":\"OTRA\"}]}");
        assertThat(verificador.caja(CREDENCIAL, "CAJA001")).isEmpty();

        respuestas.put("/v2/pos", "{\"results\":[{\"id\":1,\"external_id\":\"CAJA001\",\"status\":\"inactive\"}]}");
        assertThat(verificador.caja(CREDENCIAL, "CAJA001").orElseThrow().activa()).isFalse();
    }

}
