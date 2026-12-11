package org.gestionComercio.mercadopago;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Mercado Pago simulado para la prueba de conexión: una cuenta por token y
 * sus cajas. Un token desconocido se rechaza como lo hace Mercado Pago.
 */
public class VerificadorMercadoPagoSimulado implements VerificadorMercadoPago {

    private final Map<String, Cuenta> cuentas = new ConcurrentHashMap<>();
    private final Map<String, Map<String, Caja>> cajas = new ConcurrentHashMap<>();
    private final List<String> tokensUsados = new ArrayList<>();
    private volatile boolean sinConexion;

    public void reiniciar() {
        cuentas.clear();
        cajas.clear();
        synchronized (tokensUsados) {
            tokensUsados.clear();
        }
        sinConexion = false;
    }

    public void cuenta(String token, Cuenta cuenta) {
        cuentas.put(token, cuenta);
    }

    public void caja(String token, Caja caja) {
        cajas.computeIfAbsent(token, t -> new ConcurrentHashMap<>()).put(caja.externalId(), caja);
    }

    public void sinConexion(boolean valor) {
        this.sinConexion = valor;
    }

    public List<String> tokensUsados() {
        synchronized (tokensUsados) {
            return List.copyOf(tokensUsados);
        }
    }

    @Override
    public Cuenta cuenta(CredencialMercadoPago credencial) {

        synchronized (tokensUsados) {
            tokensUsados.add(credencial.accessToken());
        }

        if (sinConexion) {
            throw new MercadoPagoComunicacionException("No se pudo conectar con Mercado Pago (simulado).");
        }

        Cuenta cuenta = cuentas.get(credencial.accessToken());

        if (cuenta == null) {
            throw new MercadoPagoException("Mercado Pago rechazó las credenciales (HTTP 401) (simulado).", 401,
                    "unauthorized");
        }

        return cuenta;
    }

    @Override
    public Optional<Caja> caja(CredencialMercadoPago credencial, String externalPosId) {
        return Optional.ofNullable(cajas.getOrDefault(credencial.accessToken(), Map.of()).get(externalPosId));
    }

}
