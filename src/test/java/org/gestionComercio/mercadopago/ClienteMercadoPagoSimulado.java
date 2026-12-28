package org.gestionComercio.mercadopago;

import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.enums.EstadoReembolso;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Mercado Pago simulado para los tests: guarda las orders en memoria, respeta
 * la idempotencia por referencia (repetir la creación devuelve la misma
 * order) y permite simular el pago, el vencimiento y fallas de comunicación.
 */
public class ClienteMercadoPagoSimulado implements ClienteMercadoPago {

    /** Falla que se aplica a la próxima llamada (una sola vez). */
    public enum Falla {
        NINGUNA,
        /** No llega a Mercado Pago: no se procesa nada. */
        SIN_CONEXION,
        /** Mercado Pago procesa el pedido pero la respuesta no llega. */
        CORTE_DESPUES_DE_PROCESAR,
        /** Mercado Pago rechaza el pedido. */
        RECHAZO
    }

    private final Map<String, OrderMercadoPago> porId = new ConcurrentHashMap<>();
    private final Map<String, String> idPorReferencia = new ConcurrentHashMap<>();
    private final List<PedidoOrder> pedidos = new ArrayList<>();
    private final List<CredencialMercadoPago> credenciales = new ArrayList<>();
    /** Claves de idempotencia de los reembolsos recibidos, en orden. */
    private final List<String> reembolsos = new ArrayList<>();
    /** Reembolsos que Mercado Pago aceptó, por clave: repetir una clave no reembolsa de nuevo. */
    private final Map<String, String> reembolsosPorClave = new ConcurrentHashMap<>();
    private final AtomicLong consultas = new AtomicLong();
    private final AtomicLong secuencia = new AtomicLong();
    private final AtomicReference<Falla> proxima = new AtomicReference<>(Falla.NINGUNA);
    private volatile Consumer<PedidoOrder> alCrear = pedido -> { };
    private volatile boolean reembolsoEnProceso;
    private final Map<String, List<ReembolsosOrder.Reembolso>> parciales = new ConcurrentHashMap<>();
    private volatile boolean cortarParcial;
    private volatile boolean rechazarParcial;

    public void reiniciar() {
        reembolsoEnProceso = false;
        parciales.clear();
        cortarParcial = false;
        rechazarParcial = false;
        porId.clear();
        idPorReferencia.clear();
        synchronized (this) {
            pedidos.clear();
            credenciales.clear();
            reembolsos.clear();
        }
        reembolsosPorClave.clear();
        consultas.set(0);
        proxima.set(Falla.NINGUNA);
        alCrear = pedido -> { };
    }

    public void fallarProxima(Falla falla) {
        proxima.set(falla);
    }

    /** Se ejecuta al recibir cada pedido de creación, antes de procesarlo. */
    public void alCrear(Consumer<PedidoOrder> accion) {
        this.alCrear = accion;
    }

    public synchronized List<PedidoOrder> pedidos() {
        return List.copyOf(pedidos);
    }

    public synchronized List<CredencialMercadoPago> credenciales() {
        return List.copyOf(credenciales);
    }

    public int cantidadDeOrders() {
        return porId.size();
    }

    /** Claves de idempotencia de los pedidos de reembolso recibidos (también los que fallaron). */
    public synchronized List<String> reembolsos() {
        return List.copyOf(reembolsos);
    }

    /** Reembolsos distintos que Mercado Pago hizo (uno por clave). */
    public int reembolsosHechos() {
        return reembolsosPorClave.size();
    }

    public long consultas() {
        return consultas.get();
    }

    /** El cliente paga la order por su importe. */
    public void pagar(String orderId) {
        OrderMercadoPago order = order(orderId);
        porId.put(orderId, conEstado(order, EstadoCobroQr.ACREDITADO, "processed/accredited", order.importe()));
    }

    /** Mercado Pago informa un pago por otro importe (no debería pasar). */
    public void pagarConImporte(String orderId, BigDecimal importe) {
        porId.put(orderId, conEstado(order(orderId), EstadoCobroQr.ACREDITADO, "processed/accredited", importe));
    }

    public void vencer(String orderId) {
        OrderMercadoPago order = order(orderId);
        porId.put(orderId, conEstado(order, EstadoCobroQr.VENCIDO, "expired/expired", order.importe()));
    }

    @Override
    public OrderMercadoPago crear(CredencialMercadoPago credencial, PedidoOrder pedido) {

        synchronized (this) {
            pedidos.add(pedido);
            credenciales.add(credencial);
        }

        alCrear.accept(pedido);
        Falla falla = proxima.getAndSet(Falla.NINGUNA);

        if (falla == Falla.SIN_CONEXION) {
            throw new MercadoPagoComunicacionException("Sin conexión (simulado).");
        }

        if (falla == Falla.RECHAZO) {
            throw new MercadoPagoException("Mercado Pago rechazó el pedido (simulado).");
        }

        String id = idPorReferencia.computeIfAbsent(pedido.referencia(), referencia -> {
            String nuevo = "ORD" + secuencia.incrementAndGet();
            porId.put(nuevo, new OrderMercadoPago(nuevo, referencia, EstadoCobroQr.ESPERANDO_PAGO,
                    "created/waiting_payment", pedido.importe(), qrData(nuevo)));
            return nuevo;
        });

        if (falla == Falla.CORTE_DESPUES_DE_PROCESAR) {
            throw new MercadoPagoComunicacionException("Mercado Pago no respondió a tiempo (simulado).");
        }

        return porId.get(id);
    }

    @Override
    public OrderMercadoPago consultar(CredencialMercadoPago credencial, String orderId) {
        consultas.incrementAndGet();
        fallaDeComunicacion();
        OrderMercadoPago order = order(orderId);
        // Como en Mercado Pago, la consulta no devuelve el QR del cobro.
        return new OrderMercadoPago(order.id(), order.referencia(), order.estado(), order.estadoMercadoPago(),
                order.importe());
    }

    @Override
    public OrderMercadoPago cancelar(CredencialMercadoPago credencial, String orderId) {

        fallaDeComunicacion();
        OrderMercadoPago order = order(orderId);

        if (order.estado() != EstadoCobroQr.ESPERANDO_PAGO) {
            throw new MercadoPagoException("La order no se puede cancelar (simulado).");
        }

        OrderMercadoPago cancelada = conEstado(order, EstadoCobroQr.CANCELADO, "canceled/canceled", order.importe());
        porId.put(orderId, cancelada);

        if (proxima.getAndSet(Falla.NINGUNA) == Falla.CORTE_DESPUES_DE_PROCESAR) {
            throw new MercadoPagoComunicacionException("Mercado Pago no respondió a tiempo (simulado).");
        }

        return cancelada;
    }

    @Override
    public OrderMercadoPago reembolsar(CredencialMercadoPago credencial, String orderId, String claveIdempotencia) {

        synchronized (this) {
            reembolsos.add(claveIdempotencia);
        }

        fallaDeComunicacion();
        OrderMercadoPago order = order(orderId);

        if (!order.estado().conPago()) {
            throw new MercadoPagoException("La order no está pagada (simulado).");
        }

        // Una order ya reembolsada (o reembolsándose) no se reembolsa de nuevo: Mercado Pago informa su estado.
        OrderMercadoPago reembolsada = order;

        if (order.estado() == EstadoCobroQr.ACREDITADO) {
            reembolsosPorClave.putIfAbsent(claveIdempotencia, orderId);
            reembolsada = reembolsoEnProceso
                    ? conEstado(order, EstadoCobroQr.REEMBOLSO_EN_PROCESO, "refunded/in_process", order.importe())
                    : conEstado(order, EstadoCobroQr.REEMBOLSADO, "refunded/refunded", order.importe());
            porId.put(orderId, reembolsada);
        }

        if (proxima.compareAndSet(Falla.CORTE_DESPUES_DE_PROCESAR, Falla.NINGUNA)) {
            throw new MercadoPagoComunicacionException("Mercado Pago no respondió a tiempo (simulado).");
        }

        return reembolsada;
    }

    @Override
    public ReembolsosOrder reembolsos(CredencialMercadoPago credencial, String orderId) {
        fallaDeComunicacion();
        return new ReembolsosOrder("PAY-" + orderId, order(orderId).importe(),
                List.copyOf(parciales.getOrDefault(orderId, List.of())));
    }

    @Override
    public ReembolsosOrder.Reembolso reembolsarParte(CredencialMercadoPago credencial, String orderId,
                                                     ReembolsosOrder order, BigDecimal importe,
                                                     String claveIdempotencia) {

        synchronized (this) {
            reembolsos.add(claveIdempotencia);
        }

        if (rechazarParcial) {
            rechazarParcial = false;
            throw new MercadoPagoException("Mercado Pago rechazó el reembolso (simulado).");
        }

        ReembolsosOrder.Reembolso hecho = new ReembolsosOrder.Reembolso("REF" + secuencia.incrementAndGet(), importe,
                reembolsoEnProceso ? EstadoReembolso.EN_PROCESO : EstadoReembolso.DEVUELTO);
        parciales.computeIfAbsent(orderId, id -> new ArrayList<>()).add(hecho);

        if (cortarParcial) {
            cortarParcial = false;
            throw new MercadoPagoComunicacionException("Mercado Pago no respondió a tiempo (simulado).");
        }

        return hecho;
    }

    /** El próximo reembolso parcial se hace, pero la respuesta no llega. */
    public void cortarProximoParcial() {
        cortarParcial = true;
    }

    public void rechazarProximoParcial() {
        rechazarParcial = true;
    }

    /** Los reembolsos parciales hechos de la order. */
    public List<ReembolsosOrder.Reembolso> parciales(String orderId) {
        return List.copyOf(parciales.getOrDefault(orderId, List.of()));
    }

    /** Mercado Pago termina de procesar los reembolsos parciales de la order. */
    public void confirmarParciales(String orderId) {
        parciales.computeIfPresent(orderId, (id, lista) -> new ArrayList<>(lista.stream()
                .map(r -> new ReembolsosOrder.Reembolso(r.id(), r.importe(), EstadoReembolso.DEVUELTO)).toList()));
    }

    /** Si los próximos reembolsos quedan en proceso (hasta {@link #confirmarReembolso}) en lugar de hacerse. */
    public void reembolsoEnProceso(boolean enProceso) {
        this.reembolsoEnProceso = enProceso;
    }

    /** Mercado Pago termina de procesar el reembolso de la order. */
    public void confirmarReembolso(String orderId) {
        OrderMercadoPago order = order(orderId);
        porId.put(orderId, conEstado(order, EstadoCobroQr.REEMBOLSADO, "refunded/refunded", order.importe()));
    }

    private void fallaDeComunicacion() {
        Falla falla = proxima.get();
        if (falla == Falla.SIN_CONEXION) {
            proxima.set(Falla.NINGUNA);
            throw new MercadoPagoComunicacionException("Sin conexión (simulado).");
        }
        if (falla == Falla.RECHAZO) {
            proxima.set(Falla.NINGUNA);
            throw new MercadoPagoException("Mercado Pago rechazó el pedido (simulado).");
        }
    }

    private OrderMercadoPago order(String orderId) {
        OrderMercadoPago order = porId.get(orderId);
        if (order == null) {
            throw new MercadoPagoException("Mercado Pago no encontró el cobro (simulado).");
        }
        return order;
    }

    /** Contenido del QR que devuelve la creación de la order (modo híbrido). */
    public static String qrData(String orderId) {
        return "00020101021226QRSIMULADO" + orderId + "6304ABCD";
    }

    /** Como en Mercado Pago, sólo la creación devuelve el QR del cobro. */
    private static OrderMercadoPago conEstado(OrderMercadoPago order, EstadoCobroQr estado, String estadoMp,
                                              BigDecimal importe) {
        return new OrderMercadoPago(order.id(), order.referencia(), estado, estadoMp, importe);
    }

}
