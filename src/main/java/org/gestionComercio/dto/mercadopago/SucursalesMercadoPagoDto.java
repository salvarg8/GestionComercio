package org.gestionComercio.dto.mercadopago;

import java.util.List;

/**
 * Sucursales y cajas de la cuenta de Mercado Pago.
 *
 * @param cuenta                      nombre de la cuenta dueña del Access Token
 * @param sucursales                  sucursales con sus cajas
 * @param externalIdSucursalPropuesto external_id libre para una sucursal nueva
 */
public record SucursalesMercadoPagoDto(String cuenta, List<SucursalMercadoPagoDto> sucursales,
                                       String externalIdSucursalPropuesto) {

    public SucursalesMercadoPagoDto {
        sucursales = List.copyOf(sucursales);
    }

}
