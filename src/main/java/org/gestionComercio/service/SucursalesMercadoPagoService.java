package org.gestionComercio.service;

import org.gestionComercio.dto.mercadopago.NuevaCajaMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.NuevaSucursalMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.SucursalMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.SucursalMercadoPagoDto.CajaMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.SucursalesMercadoPagoDto;

/**
 * Sucursales y cajas de la cuenta de Mercado Pago del comercio, con el
 * Access Token guardado. Mercado Pago no permite crearlas desde su panel:
 * sólo con la API. Todas las operaciones requieren MERCADO_PAGO_CONFIGURAR y
 * ninguna llama a Mercado Pago dentro de una transacción.
 *
 * <p>Todas lanzan {@link org.gestionComercio.exception.BusinessException} si no hay Access
 * Token guardado, esta PC no tiene la clave que lo abre o Mercado Pago rechaza el pedido.
 */
public interface SucursalesMercadoPagoService {

    /** Sucursales de la cuenta con sus cajas, y external_id libres para darlas de alta. */
    SucursalesMercadoPagoDto consultar();

    /**
     * Da de alta una sucursal. Si ya existe una con ese external_id y el mismo
     * nombre (por ejemplo, al reintentar después de un corte), la devuelve sin
     * crear otra.
     *
     * @throws org.gestionComercio.exception.BusinessException si los datos no son válidos o el
     *         external_id ya es de otra sucursal
     */
    SucursalMercadoPagoDto crearSucursal(NuevaSucursalMercadoPagoDto sucursal);

    /**
     * Da de alta una caja en una sucursal. Reintentarla (con el mismo
     * external_id en la misma sucursal) no crea otra: devuelve la existente.
     *
     * @throws org.gestionComercio.exception.BusinessException si los datos no son válidos o el
     *         external_id ya es de otra caja
     */
    CajaMercadoPagoDto crearCaja(NuevaCajaMercadoPagoDto caja);

}
