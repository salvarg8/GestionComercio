package org.gestionComercio.mercadopago;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.enums.EstadoReembolso;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * El cliente de la API de Orders contra un servidor local que imita a Mercado
 * Pago: guarda las orders, respeta la clave de idempotencia y responde con
 * los estados y errores documentados.
 */
class ClienteMercadoPagoOrdersTest {

    private static final String TOKEN = "APP_USR-1234-tokendeprueba";
    private static final CredencialMercadoPago CREDENCIAL = new CredencialMercadoPago(TOKEN, "CAJA001");
    private static final String REFERENCIA = "GC-6f1c1a3e-6a59-4c55-9d3b-2b0f8b0c1d2e";
    private static final String QR_DATA = "00020101021243650016COM.MERCADOLIBRE0201306364";

    private final ObjectMapper json = new ObjectMapper();

    private HttpServer servidor;
    private ClienteMercadoPagoOrders cliente;

    /** Orders guardadas por id. */
    private final Map<String, ObjectNode> orders = new ConcurrentHashMap<>();
    /** Por clave de idempotencia: el cuerpo recibido y el id de la order que creó. */
    private final Map<String, String[]> idempotencia = new ConcurrentHashMap<>();
    private final List<Map<String, String>> pedidos = new ArrayList<>();
    private final AtomicInteger secuencia = new AtomicInteger();

    /** Si no es null, la próxima respuesta es ésta (status, cuerpo), sin procesar el pedido. */
    private volatile Object[] proximaRespuesta;
    /** Procesa el próximo pedido pero tarda más que el tiempo máximo del cliente. */
    private volatile boolean demorarProxima;

    @BeforeEach
    void setUp() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", this::responder);
        servidor.setExecutor(Executors.newCachedThreadPool());
        servidor.start();

        String url = "http://127.0.0.1:" + servidor.getAddress().getPort();
        cliente = new ClienteMercadoPagoOrders(new MercadoPagoHttp(
                new MercadoPagoProperties(null, Duration.ofMillis(800), null, null, null, url)));
    }

    @AfterEach
    void tearDown() {
        servidor.stop(0);
    }

    // ------------------------------------------------------------------
    // Mercado Pago simulado
    // ------------------------------------------------------------------

    private void responder(HttpExchange exchange) throws IOException {

        String metodo = exchange.getRequestMethod();
        String ruta = exchange.getRequestURI().getPath();
        String clave = exchange.getRequestHeaders().getFirst("X-Idempotency-Key");
        String cuerpo = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);

        synchronized (pedidos) {
            pedidos.add(Map.of("metodo", metodo, "ruta", ruta, "clave", String.valueOf(clave), "cuerpo", cuerpo,
                    "authorization", String.valueOf(exchange.getRequestHeaders().getFirst("Authorization"))));
        }

        Object[] respuesta;

        if (proximaRespuesta != null) {
            respuesta = proximaRespuesta;
            proximaRespuesta = null;
        } else {
            respuesta = procesar(metodo, ruta, clave, cuerpo);
        }

        if (demorarProxima) {
            demorarProxima = false;
            try {
                Thread.sleep(1500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        byte[] bytes = ((String) respuesta[1]).getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders((int) respuesta[0], bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            exchange.getResponseBody().write(bytes);
        }
        exchange.close();
    }

    private Object[] procesar(String metodo, String ruta, String clave, String cuerpo) throws IOException {

        if (metodo.equals("POST") && ruta.equals("/v1/orders")) {
            if (clave == null) {
                return error(400, "empty_required_header", "X-Idempotency-Key is required");
            }
            String[] previo = idempotencia.get(clave);
            if (previo != null) {
                return previo[0].equals(cuerpo)
                        ? new Object[]{201, conQr(orders.get(previo[1]), json.readTree(cuerpo)).toString()}
                        : error(409, "idempotency_key_already_used", "idempotency key already used");
            }
            JsonNode pedido = json.readTree(cuerpo);
            if (pedido.path("config").path("qr").path("external_pos_id").asText().equals("NO_EXISTE")) {
                return error(404, "pos_not_found", "The POS was not found");
            }
            String id = String.format("ORD%026d", secuencia.incrementAndGet());
            ObjectNode order = json.createObjectNode();
            order.put("id", id);
            order.put("type", "qr");
            order.put("external_reference", pedido.path("external_reference").asText());
            order.put("total_amount", pedido.path("total_amount").asText());
            order.put("status", "created");
            order.put("status_detail", "created");
            order.putObject("transactions").putArray("payments").addObject()
                    .put("id", "PAY" + id.substring(3)).put("amount", pedido.path("total_amount").asText())
                    .put("status", "created").put("status_detail", "ready_to_process");
            orders.put(id, order);
            idempotencia.put(clave, new String[]{cuerpo, id});
            return new Object[]{201, conQr(order, pedido).toString()};
        }

        String[] partes = ruta.split("/");
        ObjectNode order = partes.length > 3 ? orders.get(partes[3]) : null;

        if (order == null) {
            return error(404, "order_not_found", "Order not found");
        }

        if (metodo.equals("GET")) {
            return new Object[]{200, order.toString()};
        }

        if (clave == null) {
            return error(400, "empty_required_header", "X-Idempotency-Key is required");
        }

        String status = order.path("status").asText();

        if (ruta.endsWith("/cancel")) {
            if (status.equals("canceled")) {
                return error(409, "order_already_canceled", "Order already canceled");
            }
            if (!status.equals("created")) {
                return error(409, "cannot_cancel_order", "Only orders with status created can be canceled");
            }
            estado(order, "canceled", "canceled");
            return new Object[]{200, order.toString()};
        }

        if (ruta.endsWith("/refund")) {
            if (status.equals("refunded")) {
                return error(409, "order_already_refunded", "Order already refunded");
            }
            if (!status.equals("processed")) {
                return error(409, "cannot_refund_order", "Only processed orders can be refunded");
            }
            if (!cuerpo.isEmpty()) {
                JsonNode parte = json.readTree(cuerpo).path("transactions").path(0);
                if (!parte.path("id").asText().equals(
                        order.path("transactions").path("payments").path(0).path("id").asText())) {
                    return error(400, "invalid_transaction", "transaction not found");
                }
                ((ObjectNode) order.path("transactions")).withArray("refunds").addObject()
                        .put("id", "REF" + secuencia.incrementAndGet()).put("amount", parte.path("amount").asText())
                        .put("status", "processing");
                return new Object[]{201, order.toString()};
            }
            estado(order, "refunded", "refunded");
            ((ObjectNode) order.path("transactions")).putArray("refunds").addObject()
                    .put("id", "REF1").put("amount", order.path("total_amount").asText()).put("status", "processing");
            return new Object[]{201, order.toString()};
        }

        return error(404, "not_found", "not found");
    }

    /**
     * La respuesta de la creación: en modo híbrido o dinámico incluye el QR
     * del cobro (type_response.qr_data). La consulta de la order no lo trae.
     */
    private static ObjectNode conQr(ObjectNode order, JsonNode pedido) {
        String modo = pedido.path("config").path("qr").path("mode").asText();
        if (!modo.equals("hybrid") && !modo.equals("dynamic")) {
            return order;
        }
        ObjectNode respuesta = order.deepCopy();
        respuesta.putObject("type_response").put("qr_data", QR_DATA + order.path("id").asText());
        return respuesta;
    }

    private Object[] error(int status, String codigo, String mensaje) {
        return new Object[]{status, "{\"errors\":[{\"code\":\"" + codigo + "\",\"message\":\"" + mensaje + "\"}]}"};
    }

    private static void estado(ObjectNode order, String status, String detalle) {
        order.put("status", status);
        order.put("status_detail", detalle);
    }

    private void pagar(String id) {
        ObjectNode order = orders.get(id);
        estado(order, "processed", "accredited");
        ((ObjectNode) order.path("transactions").path("payments").path(0))
                .put("status", "processed").put("status_detail", "accredited");
    }

    private void reembolsoProcesado(String id, String status) {
        ((ObjectNode) orders.get(id).path("transactions").path("refunds").path(0)).put("status", status);
    }

    private PedidoOrder pedido() {
        return new PedidoOrder(REFERENCIA, new BigDecimal("1500.5"), "Compra $ 1.500,50", Duration.ofMinutes(10));
    }

    private static int puertoLibre() throws IOException {
        try (java.net.ServerSocket socket = new java.net.ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private Map<String, String> ultimoPedido() {
        synchronized (pedidos) {
            return pedidos.get(pedidos.size() - 1);
        }
    }

    // ------------------------------------------------------------------
    // Creación
    // ------------------------------------------------------------------

    @Test
    @DisplayName("crea la order QR en modo híbrido en la caja, con la referencia como clave de idempotencia")
    void crear() throws IOException {

        OrderMercadoPago order = cliente.crear(CREDENCIAL, pedido());

        assertThat(order.id()).startsWith("ORD");
        assertThat(order.referencia()).isEqualTo(REFERENCIA);
        assertThat(order.estado()).isEqualTo(EstadoCobroQr.ESPERANDO_PAGO);
        assertThat(order.estadoMercadoPago()).isEqualTo("created/created");
        assertThat(order.importe()).isEqualByComparingTo("1500.50");

        Map<String, String> enviado = ultimoPedido();
        assertThat(enviado).containsEntry("metodo", "POST")
                .containsEntry("ruta", "/v1/orders")
                .containsEntry("clave", REFERENCIA)
                .containsEntry("authorization", "Bearer " + TOKEN);

        JsonNode cuerpo = json.readTree(enviado.get("cuerpo"));
        assertThat(cuerpo.path("type").asText()).isEqualTo("qr");
        assertThat(cuerpo.path("total_amount").asText()).isEqualTo("1500.50");
        assertThat(cuerpo.path("external_reference").asText()).isEqualTo(REFERENCIA);
        assertThat(cuerpo.path("expiration_time").asText()).isEqualTo("PT600S");
        assertThat(cuerpo.path("description").asText()).isEqualTo("Compra $ 1.500,50");
        assertThat(cuerpo.path("config").path("qr").path("external_pos_id").asText()).isEqualTo("CAJA001");
        assertThat(cuerpo.path("config").path("qr").path("mode").asText()).isEqualTo("hybrid");
        assertThat(order.qrData()).isEqualTo(QR_DATA + order.id());
        assertThat(cuerpo.path("transactions").path("payments")).hasSize(1);
        assertThat(cuerpo.path("transactions").path("payments").path(0).path("amount").asText()).isEqualTo("1500.50");
        assertThat(cuerpo.path("items")).hasSize(1);
        assertThat(cuerpo.path("items").path(0).path("unit_price").asText()).isEqualTo("1500.50");
        assertThat(cuerpo.path("items").path(0).path("quantity").asInt()).isEqualTo(1);
    }

    @Test
    @DisplayName("reintentar la creación con la misma referencia devuelve la misma order")
    void reintentoNoDuplica() {

        OrderMercadoPago primera = cliente.crear(CREDENCIAL, pedido());
        OrderMercadoPago segunda = cliente.crear(CREDENCIAL, pedido());

        assertThat(segunda.id()).isEqualTo(primera.id());
        assertThat(segunda.qrData()).isEqualTo(primera.qrData()).isNotNull();
        assertThat(orders).hasSize(1);

        // La consulta de la order no trae el QR del cobro.
        assertThat(cliente.consultar(CREDENCIAL, primera.id()).qrData()).isNull();
    }

    @Test
    @DisplayName("si Mercado Pago crea la order pero la respuesta no llega, el reintento la recupera sin duplicarla")
    void corteDespuesDeCrear() {

        demorarProxima = true;

        assertThatThrownBy(() -> cliente.crear(CREDENCIAL, pedido()))
                .isInstanceOf(MercadoPagoComunicacionException.class)
                .hasMessageContaining("no respondió a tiempo");
        assertThat(orders).hasSize(1);

        OrderMercadoPago order = cliente.crear(CREDENCIAL, pedido());

        assertThat(orders).hasSize(1).containsKey(order.id());
        assertThat(order.estado()).isEqualTo(EstadoCobroQr.ESPERANDO_PAGO);
    }

    @Test
    @DisplayName("el mismo pedido arma siempre el mismo cuerpo (si cambiara, Mercado Pago rechaza la clave)")
    void cuerpoEstable() {
        assertThat(cliente.cuerpoCreacion(CREDENCIAL, pedido()))
                .isEqualTo(cliente.cuerpoCreacion(CREDENCIAL, pedido()));
    }

    @Test
    @DisplayName("una misma clave con otro pedido: error claro, no una order nueva")
    void claveUsadaConOtroPedido() {

        cliente.crear(CREDENCIAL, pedido());
        PedidoOrder otroImporte = new PedidoOrder(REFERENCIA, new BigDecimal("99"), "Compra", Duration.ofMinutes(10));

        assertThatThrownBy(() -> cliente.crear(CREDENCIAL, otroImporte))
                .isInstanceOf(MercadoPagoException.class)
                .isNotInstanceOf(MercadoPagoComunicacionException.class)
                .hasMessageContaining("misma referencia")
                .satisfies(e -> assertThat(((MercadoPagoException) e).getCodigo())
                        .isEqualTo("idempotency_key_already_used"));
        assertThat(orders).hasSize(1);
    }

    @Test
    @DisplayName("caja inexistente: mensaje que indica revisar la caja de esta PC")
    void cajaInexistente() {
        assertThatThrownBy(() -> cliente.crear(new CredencialMercadoPago(TOKEN, "NO_EXISTE"), pedido()))
                .isInstanceOf(MercadoPagoException.class)
                .isNotInstanceOf(MercadoPagoComunicacionException.class)
                .hasMessageContaining("no encontró la caja")
                .hasMessageContaining("external_id");
    }

    @Test
    @DisplayName("sin caja o con importe cero no se llama a Mercado Pago")
    void validaciones() {
        assertThatThrownBy(() -> cliente.crear(new CredencialMercadoPago(TOKEN, " "), pedido()))
                .isInstanceOf(MercadoPagoException.class)
                .hasMessageContaining("caja");
        assertThatThrownBy(() -> cliente.crear(CREDENCIAL,
                new PedidoOrder(REFERENCIA, BigDecimal.ZERO, "x", Duration.ofMinutes(1))))
                .isInstanceOf(MercadoPagoException.class)
                .hasMessageContaining("mayor que cero");
        assertThatThrownBy(() -> cliente.crear(CREDENCIAL,
                new PedidoOrder("ref con espacios", BigDecimal.TEN, "x", Duration.ofMinutes(1))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(pedidos).isEmpty();
    }

    @Test
    @DisplayName("credenciales rechazadas, error del servidor y sin conexión se informan con mensajes claros")
    void errores() throws IOException {

        proximaRespuesta = new Object[]{401, "{\"errors\":[{\"code\":\"invalid_credentials\",\"message\":\"bad\"}]}"};
        assertThatThrownBy(() -> cliente.crear(CREDENCIAL, pedido()))
                .isInstanceOf(MercadoPagoException.class)
                .isNotInstanceOf(MercadoPagoComunicacionException.class)
                .hasMessageContaining("rechazó las credenciales")
                .hasMessageContaining("prueba");

        proximaRespuesta = new Object[]{500, "{\"errors\":[{\"code\":\"internal_server_error\",\"message\":\"x\"}]}"};
        assertThatThrownBy(() -> cliente.consultar(CREDENCIAL, "ORD1"))
                .isInstanceOf(MercadoPagoComunicacionException.class)
                .hasMessageContaining("HTTP 500");

        proximaRespuesta = new Object[]{423, "{\"errors\":[{\"code\":\"resource_locked\",\"message\":\"locked\"}]}"};
        assertThatThrownBy(() -> cliente.crear(CREDENCIAL, pedido()))
                .isInstanceOf(MercadoPagoComunicacionException.class);

        ClienteMercadoPagoOrders sinServidor = new ClienteMercadoPagoOrders(new MercadoPagoHttp(
                new MercadoPagoProperties(null, Duration.ofSeconds(2), null, null, null, "http://127.0.0.1:" + puertoLibre())));
        assertThatThrownBy(() -> sinServidor.consultar(CREDENCIAL, "ORD1"))
                .isInstanceOf(MercadoPagoComunicacionException.class)
                .hasMessageContaining("conexión");
    }

    @Test
    @DisplayName("un estado desconocido o una respuesta sin id no se dan por pagados ni por fallidos")
    void respuestasInesperadas() {

        proximaRespuesta = new Object[]{200, "{\"id\":\"ORD1\",\"status\":\"nuevo_estado\"}"};
        assertThatThrownBy(() -> cliente.consultar(CREDENCIAL, "ORD1"))
                .isInstanceOf(MercadoPagoComunicacionException.class)
                .hasMessageContaining("estado desconocido");

        proximaRespuesta = new Object[]{201, "{\"status\":\"created\"}"};
        assertThatThrownBy(() -> cliente.crear(CREDENCIAL, pedido()))
                .isInstanceOf(MercadoPagoComunicacionException.class)
                .hasMessageContaining("sin el identificador");
    }

    // ------------------------------------------------------------------
    // Consulta, cancelación y reembolso
    // ------------------------------------------------------------------

    @Test
    @DisplayName("order pagada: acreditada, con su importe")
    void pagada() {

        String id = cliente.crear(CREDENCIAL, pedido()).id();
        pagar(id);

        OrderMercadoPago order = cliente.consultar(CREDENCIAL, id);

        assertThat(order.estado()).isEqualTo(EstadoCobroQr.ACREDITADO);
        assertThat(order.estadoMercadoPago()).isEqualTo("processed/accredited");
        assertThat(order.importe()).isEqualByComparingTo("1500.50");
        assertThat(ultimoPedido()).containsEntry("metodo", "GET").containsEntry("ruta", "/v1/orders/" + id)
                .containsEntry("clave", "null");
    }

    @Test
    @DisplayName("order vencida")
    void vencida() {

        String id = cliente.crear(CREDENCIAL, pedido()).id();
        estado(orders.get(id), "expired", "expired");

        assertThat(cliente.consultar(CREDENCIAL, id).estado()).isEqualTo(EstadoCobroQr.VENCIDO);
    }

    @Test
    @DisplayName("order cancelada, con clave de idempotencia; repetir la cancelación informa el estado real")
    void cancelada() {

        String id = cliente.crear(CREDENCIAL, pedido()).id();

        OrderMercadoPago order = cliente.cancelar(CREDENCIAL, id);

        assertThat(order.estado()).isEqualTo(EstadoCobroQr.CANCELADO);
        assertThat(ultimoPedido()).containsEntry("ruta", "/v1/orders/" + id + "/cancel")
                .containsEntry("clave", id + "-cancelar");

        assertThat(cliente.cancelar(CREDENCIAL, id).estado()).isEqualTo(EstadoCobroQr.CANCELADO);
    }

    @Test
    @DisplayName("cancelar una order que el cliente ya pagó devuelve la order acreditada")
    void cancelarPagada() {

        String id = cliente.crear(CREDENCIAL, pedido()).id();
        pagar(id);

        assertThat(cliente.cancelar(CREDENCIAL, id).estado()).isEqualTo(EstadoCobroQr.ACREDITADO);
    }

    @Test
    @DisplayName("cancelar mientras el cliente paga: mensaje claro")
    void cancelarBloqueada() {

        String id = cliente.crear(CREDENCIAL, pedido()).id();
        proximaRespuesta = new Object[]{409,
                "{\"errors\":[{\"code\":\"instore_order_locked_error\",\"message\":\"locked\"}]}"};

        assertThatThrownBy(() -> cliente.cancelar(CREDENCIAL, id))
                .isInstanceOf(MercadoPagoException.class)
                .hasMessageContaining("está pagando");
    }

    @Test
    @DisplayName("order reembolsada: en proceso hasta que Mercado Pago confirma el reembolso")
    void reembolsada() {

        String id = cliente.crear(CREDENCIAL, pedido()).id();
        pagar(id);

        OrderMercadoPago order = cliente.reembolsar(CREDENCIAL, id, "REEMBOLSO-1");

        assertThat(order.estado()).isEqualTo(EstadoCobroQr.REEMBOLSO_EN_PROCESO);
        assertThat(ultimoPedido()).containsEntry("ruta", "/v1/orders/" + id + "/refund")
                .containsEntry("clave", "REEMBOLSO-1")
                .containsEntry("cuerpo", "");

        reembolsoProcesado(id, "processed");
        assertThat(cliente.consultar(CREDENCIAL, id).estado()).isEqualTo(EstadoCobroQr.REEMBOLSADO);

        // Repetirlo no reembolsa dos veces: informa el estado.
        assertThat(cliente.reembolsar(CREDENCIAL, id, "REEMBOLSO-1").estado()).isEqualTo(EstadoCobroQr.REEMBOLSADO);
    }

    @Test
    @DisplayName("reembolso fallido: el dinero sigue cobrado")
    void reembolsoFallido() {

        String id = cliente.crear(CREDENCIAL, pedido()).id();
        pagar(id);
        cliente.reembolsar(CREDENCIAL, id, "REEMBOLSO-1");
        reembolsoProcesado(id, "failed");

        assertThat(cliente.consultar(CREDENCIAL, id).estado()).isEqualTo(EstadoCobroQr.ACREDITADO);
    }

    @Test
    @DisplayName("reembolso parcial: pide esa parte del pago e informa el reembolso nuevo, no los anteriores")
    void reembolsoParcial() {

        String id = cliente.crear(CREDENCIAL, pedido()).id();
        pagar(id);

        ReembolsosOrder sinReembolsos = cliente.reembolsos(CREDENCIAL, id);
        assertThat(sinReembolsos.reembolsos()).isEmpty();
        assertThat(sinReembolsos.importe()).isEqualByComparingTo("1500.50");

        ReembolsosOrder.Reembolso primero = cliente.reembolsarParte(
                CREDENCIAL, id, sinReembolsos, new BigDecimal("24.5"), "DEV-1");

        assertThat(ultimoPedido()).containsEntry("ruta", "/v1/orders/" + id + "/refund")
                .containsEntry("clave", "DEV-1")
                .containsEntry("cuerpo", "{\"transactions\":[{\"id\":\"" + sinReembolsos.pagoId()
                        + "\",\"amount\":\"24.50\"}]}");
        assertThat(primero.estado()).isEqualTo(EstadoReembolso.EN_PROCESO);
        assertThat(primero.importe()).isEqualByComparingTo("24.50");

        reembolsoProcesado(id, "processed");
        ReembolsosOrder conUno = cliente.reembolsos(CREDENCIAL, id);
        assertThat(conUno.reembolsos()).containsExactly(new ReembolsosOrder.Reembolso(
                primero.id(), new BigDecimal("24.50"), EstadoReembolso.DEVUELTO));

        // Otro por el mismo importe es otro reembolso.
        assertThat(cliente.reembolsarParte(CREDENCIAL, id, conUno, new BigDecimal("24.50"), "DEV-2").id())
                .isNotEqualTo(primero.id());
    }

    @Test
    @DisplayName("devolver de una vez todo lo cobrado es un reembolso total: va sin cuerpo")
    void reembolsoParcialPorElTotal() {

        String id = cliente.crear(CREDENCIAL, pedido()).id();
        pagar(id);

        assertThat(cliente.reembolsarParte(CREDENCIAL, id, cliente.reembolsos(CREDENCIAL, id),
                new BigDecimal("1500.50"), "DEV-1").importe()).isEqualByComparingTo("1500.50");
        assertThat(ultimoPedido()).containsEntry("cuerpo", "");
    }

    @Test
    @DisplayName("no se reembolsa una order sin pagar")
    void reembolsarSinPagar() {

        String id = cliente.crear(CREDENCIAL, pedido()).id();

        assertThatThrownBy(() -> cliente.reembolsar(CREDENCIAL, id, "REEMBOLSO-1"))
                .isInstanceOf(MercadoPagoException.class)
                .hasMessageContaining("Sólo se puede reembolsar un cobro pagado");
    }

    @Test
    @DisplayName("order inexistente")
    void inexistente() {
        assertThatThrownBy(() -> cliente.consultar(CREDENCIAL, "ORD00000000000000000000000099"))
                .isInstanceOf(MercadoPagoException.class)
                .isNotInstanceOf(MercadoPagoComunicacionException.class)
                .hasMessageContaining("no encontró el cobro");
    }

    // ------------------------------------------------------------------
    // Traducción y formatos
    // ------------------------------------------------------------------

    @ParameterizedTest(name = "{0}/{1} (reembolso {2}) → {3}")
    @CsvSource({
            "created,         created,            ,           ESPERANDO_PAGO",
            "at_terminal,     at_terminal,        ,           ESPERANDO_PAGO",
            "action_required, action_required,    ,           ESPERANDO_PAGO",
            "processed,       accredited,         ,           ACREDITADO",
            "processed,       processed,          ,           ACREDITADO",
            "processed,       partially_refunded, processed,  ACREDITADO",
            "processed,       processed,          processing, REEMBOLSO_EN_PROCESO",
            "refunded,        refunded,           ,           REEMBOLSADO",
            "refunded,        refunded,           processing, REEMBOLSO_EN_PROCESO",
            "refunded,        refunded,           processed,  REEMBOLSADO",
            "refunded,        refunded,           failed,     ACREDITADO",
            "canceled,        canceled,           ,           CANCELADO",
            "expired,         expired,            ,           VENCIDO",
            "failed,          failed,             ,           RECHAZADO",
            "CREATED,         CREATED,            ,           ESPERANDO_PAGO"
    })
    void traducir(String status, String detalle, String reembolso, EstadoCobroQr esperado) {

        ObjectNode order = json.createObjectNode().put("status", status).put("status_detail", detalle);
        if (reembolso != null) {
            order.putObject("transactions").putArray("refunds").addObject().put("status", reembolso);
        }

        assertThat(ClienteMercadoPagoOrders.traducir(order)).isEqualTo(esperado);
    }

    @Test
    @DisplayName("un estado desconocido no se traduce")
    void traducirDesconocido() {
        assertThat(ClienteMercadoPagoOrders.traducir(json.createObjectNode().put("status", "otro"))).isNull();
        assertThat(ClienteMercadoPagoOrders.traducir(json.createObjectNode())).isNull();
    }

    @Test
    @DisplayName("la vigencia va en segundos y dentro de los límites de la API")
    void vigencia() {
        assertThat(ClienteMercadoPagoOrders.vigencia(Duration.ofMinutes(10))).isEqualTo("PT600S");
        assertThat(ClienteMercadoPagoOrders.vigencia(Duration.ofMillis(9_999_999))).isEqualTo("PT9999S");
        assertThat(ClienteMercadoPagoOrders.vigencia(Duration.ofSeconds(5))).isEqualTo("PT30S");
        assertThat(ClienteMercadoPagoOrders.vigencia(Duration.ofDays(400))).isEqualTo("PT12960000S");
        assertThat(ClienteMercadoPagoOrders.vigencia(null)).isEqualTo("PT900S");
    }

    @Test
    @DisplayName("el importe va como texto con dos decimales")
    void importe() {
        assertThat(ClienteMercadoPagoOrders.importe(new BigDecimal("1500"))).isEqualTo("1500.00");
        assertThat(ClienteMercadoPagoOrders.importe(new BigDecimal("0.5"))).isEqualTo("0.50");
        assertThat(ClienteMercadoPagoOrders.importe(new BigDecimal("1E+3"))).isEqualTo("1000.00");
    }

}
