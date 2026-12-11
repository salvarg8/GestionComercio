package org.gestionComercio.service.impl.mercadopago;

import lombok.RequiredArgsConstructor;
import org.gestionComercio.entity.ConfiguracionMercadoPago;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.licencia.ModuloLicencia;
import org.gestionComercio.licencia.ModulosHabilitados;
import org.gestionComercio.mercadopago.AlmacenCajaMercadoPago;
import org.gestionComercio.mercadopago.CifradoToken;
import org.gestionComercio.mercadopago.ClaveTokenMercadoPago;
import org.gestionComercio.mercadopago.CredencialMercadoPago;
import org.gestionComercio.repository.ConfiguracionMercadoPagoRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;

/**
 * La configuración de Mercado Pago lista para cobrar, sin requerir permisos
 * de configuración (la usa el punto de venta).
 *
 * <p>Descifrar el token es deliberadamente lento (PBKDF2): se guarda el
 * último descifrado en memoria y se reutiliza mientras no cambien el token
 * guardado ni la clave de esta PC.
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ConfiguracionMercadoPagoVigente {

    private final ConfiguracionMercadoPagoRepository configuracionRepository;
    private final ClaveTokenMercadoPago claveToken;
    private final AlmacenCajaMercadoPago cajaEstaPc;
    private final ModulosHabilitados modulos;

    private volatile Descifrado ultimo;

    /**
     * @return true si la licencia incluye el módulo, los cobros con QR están habilitados y
     *         esta PC tiene una caja de Mercado Pago
     */
    public boolean habilitada() {
        return modulos.habilitado(ModuloLicencia.COBRO_QR)
                && cajaEstaPc.leer().isPresent()
                && configuracionRepository.findFirstByOrderByIdAsc()
                .map(c -> Boolean.TRUE.equals(c.getHabilitada()))
                .orElse(false);
    }

    /**
     * Access Token descifrado y caja de Mercado Pago de esta PC, para llamar a la API.
     *
     * @throws BusinessException si la licencia no incluye el módulo, los cobros con QR no
     *         están habilitados, o esta PC no tiene caja de Mercado Pago o la clave que abre el token
     */
    public CredencialMercadoPago credencial() {

        if (!modulos.habilitado(ModuloLicencia.COBRO_QR)) {
            throw new BusinessException("La licencia no incluye el módulo de cobros con QR de Mercado Pago.");
        }

        ConfiguracionMercadoPago config = configuracionRepository.findFirstByOrderByIdAsc()
                .orElseThrow(() -> new BusinessException("Los cobros con QR de Mercado Pago no están configurados."));

        if (!Boolean.TRUE.equals(config.getHabilitada())) {
            throw new BusinessException("Los cobros con QR de Mercado Pago no están habilitados.");
        }

        String externalPosId = cajaEstaPc.leer().orElseThrow(() -> new BusinessException(
                "Esta PC no tiene asignada una caja de Mercado Pago. Indíquela en la configuración "
                        + "de Mercado Pago."));

        char[] clave = claveToken.obtener().orElseThrow(() -> new BusinessException(
                "Esta PC no tiene la clave del Access Token de Mercado Pago. Cárguela en la configuración "
                        + "de Mercado Pago o defina la variable de entorno MERCADOPAGO_CLAVE_TOKEN."));

        return new CredencialMercadoPago(descifrar(config.getAccessToken(), clave), externalPosId);
    }

    /** @return true si la licencia incluye el módulo de cobros con QR. */
    public boolean moduloHabilitado() {
        return modulos.habilitado(ModuloLicencia.COBRO_QR);
    }

    /**
     * Access Token descifrado para resolver cobros ya iniciados (consultarlos,
     * cancelarlos o reembolsarlos), desde cualquier PC: no exige que los cobros
     * con QR sigan habilitados ni que esta PC tenga caja de Mercado Pago (cada
     * cobro conoce la suya). La caja de la credencial es la de esta PC, o null.
     *
     * @throws BusinessException si la licencia no incluye el módulo, no hay token guardado o
     *         esta PC no tiene la clave que lo abre
     */
    public CredencialMercadoPago credencialParaResolver() {

        if (!modulos.habilitado(ModuloLicencia.COBRO_QR)) {
            throw new BusinessException("La licencia no incluye el módulo de cobros con QR de Mercado Pago.");
        }

        ConfiguracionMercadoPago config = configuracionRepository.findFirstByOrderByIdAsc()
                .filter(c -> c.getAccessToken() != null)
                .orElseThrow(() -> new BusinessException(
                        "Falta el Access Token de Mercado Pago: no se pueden consultar los cobros con QR."));

        char[] clave = claveToken.obtener().orElseThrow(() -> new BusinessException(
                "Esta PC no tiene la clave del Access Token de Mercado Pago. Cárguela en la configuración "
                        + "de Mercado Pago o defina la variable de entorno MERCADOPAGO_CLAVE_TOKEN."));

        return new CredencialMercadoPago(descifrar(config.getAccessToken(), clave), cajaEstaPc.leer().orElse(null));
    }

    /**
     * Access Token guardado, descifrado, para configurar la cuenta (sucursales y
     * cajas): no exige que los cobros estén habilitados ni que esta PC tenga caja.
     *
     * @throws BusinessException si no hay token guardado o esta PC no tiene la clave que lo abre
     */
    public CredencialMercadoPago credencialGuardada() {

        ConfiguracionMercadoPago config = configuracionRepository.findFirstByOrderByIdAsc()
                .filter(c -> c.getAccessToken() != null)
                .orElseThrow(() -> new BusinessException("Falta cargar el Access Token de Mercado Pago (paso 2)."));

        char[] clave = claveToken.obtener().orElseThrow(() -> new BusinessException(
                "Esta PC no tiene la clave del Access Token de Mercado Pago (paso 1)."));

        return new CredencialMercadoPago(descifrar(config.getAccessToken(), clave),
                cajaEstaPc.leer().orElse(null));
    }

    private String descifrar(byte[] cifrado, char[] clave) {

        Descifrado anterior = ultimo;

        if (anterior != null && anterior.corresponde(cifrado, clave)) {
            return anterior.token();
        }

        String token = CifradoToken.descifrar(cifrado, clave);
        ultimo = new Descifrado(cifrado.clone(), clave.clone(), token);
        return token;
    }

    /** Último token descifrado, con los datos de que salió. */
    private record Descifrado(byte[] cifrado, char[] clave, String token) {

        boolean corresponde(byte[] otroCifrado, char[] otraClave) {
            return Arrays.equals(cifrado, otroCifrado) && Arrays.equals(clave, otraClave);
        }

        @Override
        public String toString() {
            return "Descifrado[***]";
        }
    }

}
