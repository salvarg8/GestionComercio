package org.gestionComercio.dto.mercadopago;

import java.util.List;

/**
 * Una sucursal de la cuenta de Mercado Pago con sus cajas.
 *
 * @param id                      id de la sucursal en Mercado Pago
 * @param nombre                  nombre
 * @param externalId              external_id de la sucursal; null si no tiene
 * @param direccion               dirección como la informa Mercado Pago
 * @param cajas                   cajas de la sucursal
 * @param externalIdCajaPropuesto external_id libre para una caja nueva de esta sucursal
 */
public record SucursalMercadoPagoDto(String id, String nombre, String externalId, String direccion,
                                     List<CajaMercadoPagoDto> cajas, String externalIdCajaPropuesto) {

    public SucursalMercadoPagoDto {
        cajas = List.copyOf(cajas);
    }

    /**
     * @param id         id de la caja en Mercado Pago
     * @param nombre     nombre de la caja
     * @param externalId external_id: el que se indica en cada PC
     * @param activa     false si Mercado Pago la informa inactiva
     * @param qrImprimir dirección del PDF con el QR para imprimir; null si Mercado Pago no la informa
     */
    public record CajaMercadoPagoDto(String id, String nombre, String externalId, boolean activa, String qrImprimir) {
    }

}
