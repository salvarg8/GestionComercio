package org.gestionComercio.service;

import org.gestionComercio.dto.mercadopago.ConfiguracionMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.PruebaConexionMercadoPago;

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
     * Guarda si está habilitada, el ambiente, la caja de Mercado Pago de esta
     * PC y, si se indica, un Access Token nuevo. La habilitación, el ambiente y
     * el token son de todo el comercio; la caja, sólo de esta PC.
     *
     * @param accessTokenNuevo null o vacío para conservar el guardado; se cifra con la clave de esta PC
     * @throws org.gestionComercio.exception.BusinessException si la caja no es válida, se carga un
     *         token sin clave en esta PC, se habilita sin token o se cambia de ambiente sin cargar
     *         el token del ambiente nuevo
     */
    ConfiguracionMercadoPagoDto guardar(ConfiguracionMercadoPagoDto dto, char[] accessTokenNuevo);

    /**
     * Prueba la configuración indicada (todavía sin guardar) contra Mercado
     * Pago: que el Access Token sea válido, que corresponda al ambiente y que
     * exista la caja. No llama a Mercado Pago dentro de una transacción.
     *
     * @param dto              ambiente y caja a probar; null en un campo usa lo guardado
     * @param accessTokenNuevo token a probar; null o vacío prueba el guardado (con la clave de esta PC)
     */
    PruebaConexionMercadoPago probarConexion(ConfiguracionMercadoPagoDto dto, char[] accessTokenNuevo);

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
