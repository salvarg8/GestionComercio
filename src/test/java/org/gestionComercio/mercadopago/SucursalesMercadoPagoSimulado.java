package org.gestionComercio.mercadopago;

import org.gestionComercio.mercadopago.VerificadorMercadoPago.Caja;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Sucursales y cajas de Mercado Pago simuladas: respeta la clave de
 * idempotencia de las cajas, rechaza un external_id de caja repetido (409
 * pos_already_exists) y permite simular un corte después de crear. Las cajas
 * creadas también las encuentra el verificador simulado.
 */
public class SucursalesMercadoPagoSimulado implements SucursalesMercadoPago {

    private final VerificadorMercadoPagoSimulado verificador;

    private final Map<String, List<Sucursal>> sucursalesPorUsuario = new ConcurrentHashMap<>();
    private final Map<String, Caja> cajasPorExternalId = new ConcurrentHashMap<>();
    private final Map<String, String> externalIdPorClave = new ConcurrentHashMap<>();
    private final AtomicLong secuencia = new AtomicLong(100);
    private final AtomicInteger altasDeSucursales = new AtomicInteger();
    private final AtomicInteger altasDeCajas = new AtomicInteger();
    private volatile boolean cortarProxima;
    private volatile String token;

    public SucursalesMercadoPagoSimulado(VerificadorMercadoPagoSimulado verificador) {
        this.verificador = verificador;
    }

    public void reiniciar(String token) {
        this.token = token;
        sucursalesPorUsuario.clear();
        cajasPorExternalId.clear();
        externalIdPorClave.clear();
        altasDeSucursales.set(0);
        altasDeCajas.set(0);
        cortarProxima = false;
    }

    /** La próxima alta se hace pero la respuesta no llega. */
    public void cortarProxima() {
        cortarProxima = true;
    }

    public int altasDeSucursales() {
        return altasDeSucursales.get();
    }

    public int altasDeCajas() {
        return altasDeCajas.get();
    }

    /** Agrega una caja sin pasar por la API (por ejemplo, creada por otro sistema). */
    public void agregarCaja(Caja caja) {
        cajasPorExternalId.put(caja.externalId().toUpperCase(), caja);
        verificador.caja(token, caja);
    }

    @Override
    public List<Sucursal> sucursales(CredencialMercadoPago credencial, String userId) {
        return List.copyOf(sucursalesPorUsuario.getOrDefault(userId, List.of()));
    }

    @Override
    public List<Caja> cajas(CredencialMercadoPago credencial, String sucursalId) {
        return cajasPorExternalId.values().stream().filter(c -> sucursalId.equals(c.storeId())).toList();
    }

    @Override
    public Sucursal crearSucursal(CredencialMercadoPago credencial, String userId, NuevaSucursal sucursal) {

        Sucursal creada = new Sucursal(String.valueOf(secuencia.incrementAndGet()), sucursal.nombre(),
                sucursal.externalId(), sucursal.calle() + " " + sucursal.numero() + ", " + sucursal.ciudad());
        sucursalesPorUsuario.computeIfAbsent(userId, u -> new ArrayList<>()).add(creada);
        altasDeSucursales.incrementAndGet();

        return cortarSiCorresponde(creada);
    }

    @Override
    public Caja crearCaja(CredencialMercadoPago credencial, NuevaCaja caja, String claveIdempotencia) {

        String anterior = externalIdPorClave.get(claveIdempotencia);

        if (anterior != null) {
            Caja existente = cajasPorExternalId.get(anterior.toUpperCase());
            if (anterior.equals(caja.externalId()) && existente.nombre().equals(caja.nombre())
                    && existente.storeId().equals(caja.sucursalId())) {
                return existente;
            }
            throw new MercadoPagoException("Mercado Pago ya recibió un pedido distinto (simulado).", 400,
                    "idempotency_key_already_used");
        }

        if (cajasPorExternalId.containsKey(caja.externalId().toUpperCase())) {
            throw new MercadoPagoException("Mercado Pago rechazó el pedido (HTTP 409): POS already exists (simulado).",
                    409, "pos_already_exists");
        }

        Caja creada = new Caja(String.valueOf(secuencia.incrementAndGet()), caja.nombre(), caja.externalId(),
                caja.sucursalId(), true, "https://mp/qr/" + caja.externalId() + ".pdf");
        cajasPorExternalId.put(caja.externalId().toUpperCase(), creada);
        externalIdPorClave.put(claveIdempotencia, caja.externalId());
        verificador.caja(credencial.accessToken(), creada);
        altasDeCajas.incrementAndGet();

        return cortarSiCorresponde(creada);
    }

    private <T> T cortarSiCorresponde(T resultado) {
        if (cortarProxima) {
            cortarProxima = false;
            throw new MercadoPagoComunicacionException("Mercado Pago no respondió a tiempo (simulado).");
        }
        return resultado;
    }

}
