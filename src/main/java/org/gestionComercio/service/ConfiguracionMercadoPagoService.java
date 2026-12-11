package org.gestionComercio.service;

import org.gestionComercio.dto.mercadopago.ConfiguracionMercadoPagoDto;

/**
 * Configuración de los cobros con QR de Mercado Pago: Access Token, caja de
 * Mercado Pago y habilitación. Todas las operaciones requieren
 * MERCADO_PAGO_CONFIGURAR (que la licencia quita sin el módulo COBRO_QR).
 *
 * <p>El Access Token se guarda cifrado con una clave que no está en la base
 * (variable de entorno MERCADOPAGO_CLAVE_TOKEN o la cargada en cada PC).
 * Nunca se devuelve ni se registra en el log.
 */
public interface ConfiguracionMercadoPagoService {

    /** Sin configuración guardada, devuelve la de por defecto (sin token, deshabilitada). */
    ConfiguracionMercadoPagoDto obtener();

    /**
     * Guarda si está habilitada, la caja de Mercado Pago de esta PC y, si se
     * indica, un Access Token nuevo. La habilitación y el token son de todo el
     * comercio; la caja, sólo de esta PC.
     *
     * @param accessTokenNuevo null o vacío para conservar el guardado; se cifra con la clave de esta PC
     * @throws org.gestionComercio.exception.BusinessException si la caja no es válida, se carga un
     *         token sin clave en esta PC, o se habilita sin token
     */
    ConfiguracionMercadoPagoDto guardar(ConfiguracionMercadoPagoDto dto, char[] accessTokenNuevo);

    /**
     * Guarda en esta PC (perfil de Windows) la clave con que se cifra el
     * Access Token. Si ya hay un token guardado, la clave tiene que abrirlo.
     *
     * @throws org.gestionComercio.exception.BusinessException si se usa la variable de entorno,
     *         la clave es demasiado corta o no abre el token guardado
     */
    ConfiguracionMercadoPagoDto guardarClaveEnEstaPc(char[] clave);

    /**
     * Borra el Access Token guardado y deshabilita los cobros con QR. Para
     * cuando se perdió la clave: después se carga una clave nueva y el token
     * otra vez.
     */
    ConfiguracionMercadoPagoDto descartarToken();

}
