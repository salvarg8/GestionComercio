package org.gestionComercio.mercadopago;

import org.gestionComercio.mercadopago.VerificadorMercadoPago.Caja;

import java.math.BigDecimal;
import java.util.List;

/**
 * Sucursales y cajas de la cuenta de Mercado Pago del comercio: consulta y
 * alta. Separada de su implementación para poder simularla en los tests.
 *
 * <p>Lanzan {@link MercadoPagoComunicacionException} si no hubo respuesta (no
 * se sabe si el alta se hizo) y {@link MercadoPagoException} si Mercado Pago
 * rechazó el pedido.
 */
public interface SucursalesMercadoPago {

    /** Sucursales de la cuenta ({@code userId} es el id de la cuenta, de {@code /users/me}). */
    List<Sucursal> sucursales(CredencialMercadoPago credencial, String userId);

    /** Cajas de una sucursal. */
    List<Caja> cajas(CredencialMercadoPago credencial, String sucursalId);

    /** Crea la sucursal. La API no acepta clave de idempotencia: antes hay que buscarla por external_id. */
    Sucursal crearSucursal(CredencialMercadoPago credencial, String userId, NuevaSucursal sucursal);

    /**
     * Crea la caja. Repetirlo con la misma clave de idempotencia y los mismos
     * datos no crea otra.
     */
    Caja crearCaja(CredencialMercadoPago credencial, NuevaCaja caja, String claveIdempotencia);

    /**
     * @param id         id de la sucursal en Mercado Pago
     * @param nombre     nombre
     * @param externalId external_id de la sucursal; null si no tiene
     * @param direccion  dirección como la informa Mercado Pago
     */
    record Sucursal(String id, String nombre, String externalId, String direccion) {
    }

    /**
     * Datos para crear una sucursal. Mercado Pago pide la ubicación real del local.
     *
     * @param provincia nombre de la provincia (Mercado Pago la valida junto con la ciudad)
     */
    record NuevaSucursal(String nombre, String externalId, String calle, String numero, String ciudad,
                         String provincia, BigDecimal latitud, BigDecimal longitud, String referencia) {
    }

    /**
     * @param sucursalId id de la sucursal en Mercado Pago
     * @param nombre     nombre de la caja
     * @param externalId external_id de la caja (el que se indica en cada PC)
     */
    record NuevaCaja(String sucursalId, String nombre, String externalId) {
    }

}
