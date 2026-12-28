package org.gestionComercio.mercadopago;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.enums.EstadoReembolso;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Cliente de la API de Orders de Mercado Pago para cobros con QR, en modo
 * híbrido: la order se asocia a la caja por su external_id, así que el
 * cliente puede escanear el QR impreso de esa caja (como en el modo estático
 * decidido en COM45), y además Mercado Pago devuelve el QR propio del cobro
 * (type_response.qr_data) para mostrarlo en el punto de venta (COM49).
 *
 * <p>Documentación:
 * <a href="https://www.mercadopago.com.ar/developers/es/reference/in-person-payments/qr-code/orders/create-order/post">crear order</a>,
 * <a href="https://www.mercadopago.com.ar/developers/es/docs/qr-code/resources/status-order-transaction">estados</a>.
 */
@Slf4j
@Component
public class ClienteMercadoPagoOrders implements ClienteMercadoPago {

    static final String RUTA = "/v1/orders";
    static final String MODO_QR = "hybrid";

    /** Límites de la API. */
    static final int DESCRIPCION_MAX = 150;
    static final int REFERENCIA_MAX = 64;
    static final Duration VIGENCIA_MINIMA = Duration.ofSeconds(30);
    static final Duration VIGENCIA_MAXIMA = Duration.ofHours(3600);

    /** external_reference: letras, números, guion y guion bajo. */
    private static final Pattern REFERENCIA_VALIDA = Pattern.compile("[A-Za-z0-9_-]{1," + REFERENCIA_MAX + "}");

    private final MercadoPagoHttp http;

    public ClienteMercadoPagoOrders(MercadoPagoHttp http) {
        this.http = http;
    }

    @Override
    public OrderMercadoPago crear(CredencialMercadoPago credencial, PedidoOrder pedido) {

        validar(credencial, pedido);

        // La referencia es también la clave de idempotencia: repetir el pedido devuelve la misma order.
        JsonNode respuesta = http.enviar(credencial, "POST", RUTA, cuerpoCreacion(credencial, pedido),
                pedido.referencia());

        return leer(respuesta);
    }

    @Override
    public OrderMercadoPago consultar(CredencialMercadoPago credencial, String orderId) {
        return leer(http.enviar(credencial, "GET", ruta(orderId), null, null));
    }

    @Override
    public OrderMercadoPago cancelar(CredencialMercadoPago credencial, String orderId) {

        try {
            // Una clave fija por order: repetir la cancelación no hace nada nuevo.
            return leer(http.enviar(credencial, "POST", ruta(orderId) + "/cancel", null, orderId + "-cancelar"));
        } catch (MercadoPagoComunicacionException e) {
            throw e;
        } catch (MercadoPagoException e) {
            if (e.esCodigo("order_already_canceled", "cannot_cancel_order")) {
                // Ya cancelada, pagada o vencida: se informa el estado real.
                log.info("La order {} no se canceló ({}): se consulta su estado.", orderId, e.getCodigo());
                return consultar(credencial, orderId);
            }
            throw e;
        }
    }

    @Override
    public OrderMercadoPago reembolsar(CredencialMercadoPago credencial, String orderId, String claveIdempotencia) {

        if (claveIdempotencia == null || claveIdempotencia.isBlank()) {
            throw new IllegalArgumentException("Falta la clave de idempotencia del reembolso.");
        }

        try {
            // Reembolso total: sin cuerpo.
            return leer(http.enviar(credencial, "POST", ruta(orderId) + "/refund", null, claveIdempotencia));
        } catch (MercadoPagoComunicacionException e) {
            throw e;
        } catch (MercadoPagoException e) {
            if (e.esCodigo("order_already_refunded", "order_refund_already_in_process", "refund_in_progress")) {
                log.info("La order {} ya tenía un reembolso ({}): se consulta su estado.", orderId, e.getCodigo());
                return consultar(credencial, orderId);
            }
            throw e;
        }
    }

    @Override
    public ReembolsosOrder reembolsos(CredencialMercadoPago credencial, String orderId) {

        JsonNode nodo = http.enviar(credencial, "GET", ruta(orderId), null, null);
        String pago = texto(nodo.path("transactions").path("payments").path(0), "id");

        if (pago == null) {
            throw new MercadoPagoComunicacionException("Mercado Pago respondió sin el pago del cobro.");
        }

        return new ReembolsosOrder(pago, importe(nodo), leerReembolsos(nodo));
    }

    @Override
    public ReembolsosOrder.Reembolso reembolsarParte(CredencialMercadoPago credencial, String orderId,
                                                     ReembolsosOrder order, BigDecimal importe,
                                                     String claveIdempotencia) {

        if (claveIdempotencia == null || claveIdempotencia.isBlank()) {
            throw new IllegalArgumentException("Falta la clave de idempotencia del reembolso.");
        }

        ObjectNode cuerpo = null;

        // Por todo lo cobrado, el reembolso es total: sin cuerpo.
        if (order.importe() == null || importe.compareTo(order.importe()) != 0) {
            cuerpo = http.json().createObjectNode();
            cuerpo.putArray("transactions").addObject().put("id", order.pagoId()).put("amount", importe(importe));
        }

        JsonNode respuesta = http.enviar(credencial, "POST", ruta(orderId) + "/refund", cuerpo, claveIdempotencia);
        List<String> anteriores = order.reembolsos().stream().map(ReembolsosOrder.Reembolso::id).toList();

        return leerReembolsos(respuesta).stream()
                .filter(r -> !anteriores.contains(r.id()) && r.importe().compareTo(importe) == 0)
                .findFirst()
                .orElseThrow(() -> new MercadoPagoComunicacionException(
                        "Mercado Pago respondió sin los datos del reembolso."));
    }

    /** transactions.refunds de la order; vacío si no tiene. */
    private static List<ReembolsosOrder.Reembolso> leerReembolsos(JsonNode nodo) {

        List<ReembolsosOrder.Reembolso> reembolsos = new ArrayList<>();

        for (JsonNode refund : nodo.path("transactions").path("refunds")) {

            String id = texto(refund, "id");
            BigDecimal importe = numero(refund.path("amount"));

            if (id != null && importe != null) {
                reembolsos.add(new ReembolsosOrder.Reembolso(id, importe, estadoReembolso(refund)));
            }
        }

        return reembolsos;
    }

    private static EstadoReembolso estadoReembolso(JsonNode refund) {

        String status = minusculas(texto(refund, "status"));

        return switch (status == null ? "" : status) {
            case "processed", "refunded" -> EstadoReembolso.DEVUELTO;
            case "failed", "rejected" -> EstadoReembolso.RECHAZADO;
            default -> EstadoReembolso.EN_PROCESO;
        };
    }

    // ------------------------------------------------------------------
    // Pedidos
    // ------------------------------------------------------------------

    private static void validar(CredencialMercadoPago credencial, PedidoOrder pedido) {

        if (credencial.externalPosId() == null || credencial.externalPosId().isBlank()) {
            throw new MercadoPagoException("Falta la caja de Mercado Pago (external_id) de esta PC.");
        }

        if (pedido == null || pedido.referencia() == null
                || !REFERENCIA_VALIDA.matcher(pedido.referencia()).matches()) {
            throw new IllegalArgumentException("Referencia inválida para Mercado Pago: "
                    + (pedido == null ? null : pedido.referencia()));
        }

        if (pedido.importe() == null || pedido.importe().signum() <= 0) {
            throw new MercadoPagoException("El total a cobrar con QR tiene que ser mayor que cero.");
        }
    }

    /**
     * Arma el cuerpo de la order. Con los mismos datos arma siempre el mismo
     * cuerpo, así un reintento con la misma clave de idempotencia es el mismo
     * pedido para Mercado Pago.
     */
    ObjectNode cuerpoCreacion(CredencialMercadoPago credencial, PedidoOrder pedido) {

        String importe = importe(pedido.importe());
        String descripcion = descripcion(pedido.descripcion());

        ObjectNode cuerpo = http.json().createObjectNode();
        cuerpo.put("type", "qr");
        cuerpo.put("total_amount", importe);
        cuerpo.put("description", descripcion);
        cuerpo.put("external_reference", pedido.referencia());
        cuerpo.put("expiration_time", vigencia(pedido.vigencia()));

        ObjectNode qr = cuerpo.putObject("config").putObject("qr");
        qr.put("external_pos_id", credencial.externalPosId());
        qr.put("mode", MODO_QR);

        cuerpo.putObject("transactions").putArray("payments").addObject().put("amount", importe);

        // Un solo ítem por el total: el detalle queda en el sistema y no hay que
        // repartir descuentos ni redondeos (y la API admite como máximo 10 ítems).
        ArrayNode items = cuerpo.putArray("items");
        ObjectNode item = items.addObject();
        item.put("title", descripcion);
        item.put("unit_price", importe);
        item.put("quantity", 1);
        item.put("unit_measure", "unit");

        return cuerpo;
    }

    /** Importe con dos decimales, como texto. */
    static String importe(BigDecimal importe) {
        return importe.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String descripcion(String descripcion) {
        String texto = descripcion == null || descripcion.isBlank() ? "Compra" : descripcion.strip();
        return texto.length() <= DESCRIPCION_MAX ? texto : texto.substring(0, DESCRIPCION_MAX);
    }

    /** Duración ISO 8601 en segundos enteros (PT600S), dentro de los límites de la API. */
    static String vigencia(Duration vigencia) {

        Duration valor = vigencia == null ? Duration.ofMinutes(15) : vigencia;

        if (valor.compareTo(VIGENCIA_MINIMA) < 0) {
            valor = VIGENCIA_MINIMA;
        } else if (valor.compareTo(VIGENCIA_MAXIMA) > 0) {
            valor = VIGENCIA_MAXIMA;
        }

        return "PT" + valor.toSeconds() + "S";
    }

    private static String ruta(String orderId) {

        if (orderId == null || orderId.isBlank()) {
            throw new IllegalArgumentException("Falta el identificador de la order de Mercado Pago.");
        }

        return RUTA + "/" + URLEncoder.encode(orderId.strip(), StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------
    // Respuestas
    // ------------------------------------------------------------------

    /** Lee la order de la respuesta y traduce su estado. */
    OrderMercadoPago leer(JsonNode nodo) {

        String id = texto(nodo, "id");

        if (id == null) {
            throw new MercadoPagoComunicacionException("Mercado Pago respondió sin el identificador del cobro.");
        }

        String status = texto(nodo, "status");
        String detalle = texto(nodo, "status_detail");
        EstadoCobroQr estado = traducir(nodo);

        if (estado == null) {
            // Un estado que no se conoce no se da por pagado ni por fallido.
            throw new MercadoPagoComunicacionException("Mercado Pago informó un estado desconocido del cobro ("
                    + status + "/" + detalle + "). Vuelva a consultarlo.");
        }

        // El QR del cobro viene sólo en la respuesta de la creación.
        return new OrderMercadoPago(id, texto(nodo, "external_reference"), estado,
                status + (detalle == null ? "" : "/" + detalle), importe(nodo),
                texto(nodo.path("type_response"), "qr_data"));
    }

    /**
     * Traduce el estado de la order de Mercado Pago al interno.
     *
     * <table>
     *   <caption>status de la order → estado del cobro</caption>
     *   <tr><td>created, at_terminal, action_required</td><td>ESPERANDO_PAGO</td></tr>
     *   <tr><td>processed</td><td>ACREDITADO (REEMBOLSO_EN_PROCESO si hay un reembolso en proceso)</td></tr>
     *   <tr><td>refunded</td><td>REEMBOLSADO cuando todos los reembolsos están procesados;
     *       REEMBOLSO_EN_PROCESO mientras alguno se procesa; ACREDITADO si fallaron</td></tr>
     *   <tr><td>canceled</td><td>CANCELADO</td></tr>
     *   <tr><td>expired</td><td>VENCIDO</td></tr>
     *   <tr><td>failed</td><td>RECHAZADO</td></tr>
     * </table>
     *
     * @return null si el estado no se conoce
     */
    static EstadoCobroQr traducir(JsonNode nodo) {

        String status = minusculas(texto(nodo, "status"));

        if (status == null) {
            return null;
        }

        return switch (status) {
            case "created", "at_terminal", "action_required" -> EstadoCobroQr.ESPERANDO_PAGO;
            case "processed" -> reembolsos(nodo) == Reembolsos.EN_PROCESO
                    ? EstadoCobroQr.REEMBOLSO_EN_PROCESO : EstadoCobroQr.ACREDITADO;
            case "refunded" -> switch (reembolsos(nodo)) {
                case EN_PROCESO -> EstadoCobroQr.REEMBOLSO_EN_PROCESO;
                case FALLIDOS -> EstadoCobroQr.ACREDITADO;
                case NINGUNO, PROCESADOS -> EstadoCobroQr.REEMBOLSADO;
            };
            case "canceled", "cancelled" -> EstadoCobroQr.CANCELADO;
            case "expired" -> EstadoCobroQr.VENCIDO;
            case "failed" -> EstadoCobroQr.RECHAZADO;
            default -> null;
        };
    }

    private enum Reembolsos { NINGUNO, EN_PROCESO, PROCESADOS, FALLIDOS }

    /** Estado conjunto de transactions.refunds: en proceso si alguno lo está; fallidos si todos fallaron. */
    private static Reembolsos reembolsos(JsonNode nodo) {

        JsonNode refunds = nodo.path("transactions").path("refunds");

        if (!refunds.isArray() || refunds.isEmpty()) {
            return Reembolsos.NINGUNO;
        }

        boolean todosFallidos = true;

        for (JsonNode refund : refunds) {
            String status = minusculas(texto(refund, "status"));

            if (status == null || "processing".equals(status) || "in_process".equals(status)
                    || "pending".equals(status) || "created".equals(status)) {
                return Reembolsos.EN_PROCESO;
            }

            if (!"failed".equals(status) && !"rejected".equals(status)) {
                todosFallidos = false;
            }
        }

        return todosFallidos ? Reembolsos.FALLIDOS : Reembolsos.PROCESADOS;
    }

    /** total_amount de la order; si no viene, el del pago. */
    private static BigDecimal importe(JsonNode nodo) {

        BigDecimal total = numero(nodo.path("total_amount"));

        return total != null ? total : numero(nodo.path("transactions").path("payments").path(0).path("amount"));
    }

    private static BigDecimal numero(JsonNode nodo) {

        if (nodo.isMissingNode() || nodo.isNull()) {
            return null;
        }

        try {
            return new BigDecimal(nodo.asText().strip()).setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException e) {
            throw new MercadoPagoComunicacionException("Mercado Pago informó un importe ilegible: " + nodo.asText());
        }
    }

    private static String texto(JsonNode nodo, String campo) {
        JsonNode valor = nodo == null ? null : nodo.get(campo);
        return valor == null || valor.isNull() || valor.asText().isBlank() ? null : valor.asText();
    }

    private static String minusculas(String texto) {
        return texto == null ? null : texto.toLowerCase(Locale.ROOT);
    }

}
