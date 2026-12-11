package org.gestionComercio.service.impl;

import lombok.RequiredArgsConstructor;
import org.gestionComercio.dto.mercadopago.ConfiguracionMercadoPagoDto;
import org.gestionComercio.entity.ConfiguracionMercadoPago;
import org.gestionComercio.enums.OrigenClaveMercadoPago;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.mercadopago.AlmacenCajaMercadoPago;
import org.gestionComercio.mercadopago.CifradoToken;
import org.gestionComercio.mercadopago.ClaveTokenMercadoPago;
import org.gestionComercio.repository.ConfiguracionMercadoPagoRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.ConfiguracionMercadoPagoService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Transactional(rollbackFor = Exception.class)
public class ConfiguracionMercadoPagoServiceImpl implements ConfiguracionMercadoPagoService {

    static final int EXTERNAL_POS_ID_MAXIMO = 40;

    /** external_id de una caja de Mercado Pago: sólo letras y números. */
    private static final Pattern EXTERNAL_POS_ID = Pattern.compile("[A-Za-z0-9]{1," + EXTERNAL_POS_ID_MAXIMO + "}");

    private final ConfiguracionMercadoPagoRepository configuracionRepository;
    private final ClaveTokenMercadoPago claveToken;
    private final AlmacenCajaMercadoPago cajaEstaPc;
    private final SesionUsuario sesionUsuario;

    @Transactional(readOnly = true)
    @Override
    public ConfiguracionMercadoPagoDto obtener() {

        sesionUsuario.requerirPermiso(PermisoCodigo.MERCADO_PAGO_CONFIGURAR);

        return toDto(actual());
    }

    @Override
    public ConfiguracionMercadoPagoDto guardar(ConfiguracionMercadoPagoDto dto, char[] accessTokenNuevo) {

        sesionUsuario.requerirPermiso(PermisoCodigo.MERCADO_PAGO_CONFIGURAR);

        if (dto == null) {
            throw new BusinessException("Debe indicar la configuración.");
        }

        ConfiguracionMercadoPago config = actual();
        String externalPosId = dto.getExternalPosId() == null || dto.getExternalPosId().isBlank()
                ? null
                : dto.getExternalPosId().strip();
        String token = accessTokenNuevo == null ? "" : new String(accessTokenNuevo).strip();

        List<String> errores = new ArrayList<>();

        if (externalPosId != null && !EXTERNAL_POS_ID.matcher(externalPosId).matches()) {
            errores.add("La caja de Mercado Pago (external_id) sólo puede tener letras y números, hasta "
                    + EXTERNAL_POS_ID_MAXIMO + " caracteres.");
        }

        if (!token.isEmpty() && token.chars().anyMatch(Character::isWhitespace)) {
            errores.add("El Access Token no puede tener espacios.");
        }

        if (!token.isEmpty() && !claveToken.configurada()) {
            errores.add("Antes de cargar el Access Token hay que cargar en esta PC la clave con que se cifra.");
        }

        // Una PC sin caja de Mercado Pago no ofrece cobros con QR, pero las demás sí.
        if (dto.isHabilitada() && token.isEmpty() && config.getAccessToken() == null) {
            errores.add("Para habilitar los cobros con QR falta cargar el Access Token.");
        }

        if (!errores.isEmpty()) {
            throw new BusinessException(String.join("\n", errores));
        }

        if (!token.isEmpty()) {
            char[] clave = claveToken.obtener().orElseThrow();
            try {
                config.setAccessToken(CifradoToken.cifrar(token, clave));
            } finally {
                Arrays.fill(clave, '\0');
            }
        }

        config.setHabilitada(dto.isHabilitada());
        ConfiguracionMercadoPago guardada = configuracionRepository.save(config);
        cajaEstaPc.guardar(externalPosId);

        return toDto(guardada);
    }

    @Override
    public ConfiguracionMercadoPagoDto guardarClaveEnEstaPc(char[] clave) {

        sesionUsuario.requerirPermiso(PermisoCodigo.MERCADO_PAGO_CONFIGURAR);

        if (claveToken.origen() == OrigenClaveMercadoPago.VARIABLE_ENTORNO) {
            throw new BusinessException("Esta PC toma la clave de la variable de entorno MERCADOPAGO_CLAVE_TOKEN. "
                    + "Para usar otra, cambie la variable.");
        }

        if (clave == null || clave.length < ClaveTokenMercadoPago.LARGO_MINIMO) {
            throw new BusinessException("La clave debe tener al menos " + ClaveTokenMercadoPago.LARGO_MINIMO
                    + " caracteres.");
        }

        ConfiguracionMercadoPago config = actual();

        if (config.getAccessToken() != null) {
            try {
                CifradoToken.descifrar(config.getAccessToken(), clave);
            } catch (BusinessException e) {
                throw new BusinessException("La clave no abre el Access Token guardado: tiene que ser la misma "
                        + "que en las demás PC. Si se perdió, descarte el token y vuelva a cargarlo.", e);
            }
        }

        claveToken.guardarEnEstaPc(clave);

        return toDto(config);
    }

    @Override
    public ConfiguracionMercadoPagoDto descartarToken() {

        sesionUsuario.requerirPermiso(PermisoCodigo.MERCADO_PAGO_CONFIGURAR);

        ConfiguracionMercadoPago config = actual();
        config.setAccessToken(null);
        config.setHabilitada(false);

        return toDto(configuracionRepository.save(config));
    }

    private ConfiguracionMercadoPago actual() {
        return configuracionRepository.findFirstByOrderByIdAsc()
                .orElseGet(() -> ConfiguracionMercadoPago.builder().build());
    }

    private ConfiguracionMercadoPagoDto toDto(ConfiguracionMercadoPago config) {
        return ConfiguracionMercadoPagoDto.builder()
                .externalPosId(cajaEstaPc.leer().orElse(null))
                .habilitada(Boolean.TRUE.equals(config.getHabilitada()))
                .tokenCargado(config.getAccessToken() != null)
                .origenClave(claveToken.origen())
                .build();
    }

}
