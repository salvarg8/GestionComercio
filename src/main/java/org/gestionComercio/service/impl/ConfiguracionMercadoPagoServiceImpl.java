package org.gestionComercio.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.gestionComercio.dto.mercadopago.ConfiguracionMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.PruebaConexionMercadoPago;
import org.gestionComercio.dto.mercadopago.PruebaConexionMercadoPago.Paso;
import org.gestionComercio.dto.mercadopago.PruebaConexionMercadoPago.Resultado;
import org.gestionComercio.entity.ConfiguracionMercadoPago;
import org.gestionComercio.enums.AmbienteMercadoPago;
import org.gestionComercio.enums.OrigenClaveMercadoPago;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.mercadopago.AlmacenCajaMercadoPago;
import org.gestionComercio.mercadopago.CifradoToken;
import org.gestionComercio.mercadopago.ClaveTokenMercadoPago;
import org.gestionComercio.mercadopago.CredencialMercadoPago;
import org.gestionComercio.mercadopago.MercadoPagoException;
import org.gestionComercio.mercadopago.VerificadorMercadoPago;
import org.gestionComercio.mercadopago.VerificadorMercadoPago.Caja;
import org.gestionComercio.mercadopago.VerificadorMercadoPago.Cuenta;
import org.gestionComercio.repository.ConfiguracionMercadoPagoRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.ConfiguracionMercadoPagoService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(rollbackFor = Exception.class)
public class ConfiguracionMercadoPagoServiceImpl implements ConfiguracionMercadoPagoService {

    static final int EXTERNAL_POS_ID_MAXIMO = 40;

    static final String PASO_TOKEN = "Access Token";
    static final String PASO_AMBIENTE = "Ambiente";
    static final String PASO_CAJA = "Caja de esta PC";

    /** external_id de una caja de Mercado Pago: sólo letras y números. */
    private static final Pattern EXTERNAL_POS_ID = Pattern.compile("[A-Za-z0-9]{1," + EXTERNAL_POS_ID_MAXIMO + "}");

    private static final String ERROR_CAJA = "La caja de Mercado Pago (external_id) sólo puede tener letras y "
            + "números, hasta " + EXTERNAL_POS_ID_MAXIMO + " caracteres.";

    private final ConfiguracionMercadoPagoRepository configuracionRepository;
    private final ClaveTokenMercadoPago claveToken;
    private final AlmacenCajaMercadoPago cajaEstaPc;
    private final VerificadorMercadoPago verificador;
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
        String externalPosId = caja(dto.getExternalPosId());
        String token = token(accessTokenNuevo);
        AmbienteMercadoPago ambiente = dto.getAmbiente() == null ? config.getAmbiente() : dto.getAmbiente();

        List<String> errores = new ArrayList<>();

        if (externalPosId != null && !EXTERNAL_POS_ID.matcher(externalPosId).matches()) {
            errores.add(ERROR_CAJA);
        }

        if (!token.isEmpty() && token.chars().anyMatch(Character::isWhitespace)) {
            errores.add("El Access Token no puede tener espacios.");
        }

        if (!token.isEmpty() && !claveToken.configurada()) {
            errores.add("Antes de cargar el Access Token hay que cargar en esta PC la clave con que se cifra.");
        }

        // Las credenciales de prueba y las de producción son distintas: el token guardado no sirve.
        if (ambiente != config.getAmbiente() && token.isEmpty() && config.getAccessToken() != null) {
            errores.add("Para pasar a " + ambiente.getDescripcion().toLowerCase()
                    + " cargue también el Access Token de " + ambiente.getDescripcion().toLowerCase() + ".");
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

        config.setAmbiente(ambiente);
        config.setHabilitada(dto.isHabilitada());
        ConfiguracionMercadoPago guardada = configuracionRepository.save(config);
        cajaEstaPc.guardar(externalPosId);

        return toDto(guardada);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public PruebaConexionMercadoPago probarConexion(ConfiguracionMercadoPagoDto dto, char[] accessTokenNuevo) {

        sesionUsuario.requerirPermiso(PermisoCodigo.MERCADO_PAGO_CONFIGURAR);

        ConfiguracionMercadoPago config = actual();
        AmbienteMercadoPago ambiente = dto == null || dto.getAmbiente() == null
                ? config.getAmbiente() : dto.getAmbiente();
        String externalPosId = dto == null ? cajaEstaPc.leer().orElse(null) : caja(dto.getExternalPosId());

        List<Paso> pasos = new ArrayList<>();

        // 1. Access Token
        String token;

        try {
            token = tokenAProbar(config, accessTokenNuevo);
        } catch (BusinessException e) {
            pasos.add(new Paso(PASO_TOKEN, Resultado.ERROR, e.getMessage()));
            return sinVerificarDesde(pasos);
        }

        Cuenta cuenta;

        try {
            cuenta = verificador.cuenta(new CredencialMercadoPago(token, externalPosId));
        } catch (MercadoPagoException e) {
            log.info("Prueba de conexión con Mercado Pago: el token no se pudo verificar: {}", e.getMessage());
            pasos.add(new Paso(PASO_TOKEN, Resultado.ERROR, e.getMessage()));
            return sinVerificarDesde(pasos);
        }

        pasos.add(new Paso(PASO_TOKEN, Resultado.CORRECTO, "Válido. Cuenta "
                + (cuenta.nombre() == null ? "" : cuenta.nombre() + " ") + "(usuario " + cuenta.id() + ")."));

        // 2. Ambiente
        pasos.add(ambiente(ambiente, cuenta));

        // 3. Caja de esta PC
        if (externalPosId == null) {
            pasos.add(new Paso(PASO_CAJA, Resultado.ERROR, "Falta indicar la caja de Mercado Pago de esta PC "
                    + "(su external_id)."));
            return new PruebaConexionMercadoPago(pasos, null);
        }

        if (!EXTERNAL_POS_ID.matcher(externalPosId).matches()) {
            pasos.add(new Paso(PASO_CAJA, Resultado.ERROR, ERROR_CAJA));
            return new PruebaConexionMercadoPago(pasos, null);
        }

        Optional<Caja> caja;

        try {
            caja = verificador.caja(new CredencialMercadoPago(token, externalPosId), externalPosId);
        } catch (MercadoPagoException e) {
            pasos.add(new Paso(PASO_CAJA, Resultado.ERROR, e.getMessage()));
            return new PruebaConexionMercadoPago(pasos, null);
        }

        if (caja.isEmpty()) {
            pasos.add(new Paso(PASO_CAJA, Resultado.ERROR, "La cuenta no tiene una caja con external_id "
                    + externalPosId + ". Revise el identificador o dé de alta la caja en Mercado Pago."));
            return new PruebaConexionMercadoPago(pasos, null);
        }

        Caja encontrada = caja.get();
        String nombre = "Caja " + (encontrada.nombre() == null ? "" : "\"" + encontrada.nombre() + "\" ")
                + "(external_id " + encontrada.externalId() + ")";

        pasos.add(encontrada.activa()
                ? new Paso(PASO_CAJA, Resultado.CORRECTO, nombre + ".")
                : new Paso(PASO_CAJA, Resultado.ERROR, nombre + ": Mercado Pago la informa inactiva."));

        return new PruebaConexionMercadoPago(pasos, encontrada.qrImprimir());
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

    // ------------------------------------------------------------------
    // Prueba de conexión
    // ------------------------------------------------------------------

    /** El token escrito en pantalla o, si no hay, el guardado descifrado con la clave de esta PC. */
    private String tokenAProbar(ConfiguracionMercadoPago config, char[] accessTokenNuevo) {

        String nuevo = token(accessTokenNuevo);

        if (!nuevo.isEmpty()) {
            if (nuevo.chars().anyMatch(Character::isWhitespace)) {
                throw new BusinessException("El Access Token no puede tener espacios.");
            }
            return nuevo;
        }

        if (config.getAccessToken() == null) {
            throw new BusinessException("Falta cargar el Access Token.");
        }

        char[] clave = claveToken.obtener().orElseThrow(() -> new BusinessException(
                "Esta PC no tiene la clave con que se cifró el Access Token guardado."));

        try {
            return CifradoToken.descifrar(config.getAccessToken(), clave);
        } catch (BusinessException e) {
            throw new BusinessException("La clave de esta PC no abre el Access Token guardado.", e);
        } finally {
            Arrays.fill(clave, '\0');
        }
    }

    private static Paso ambiente(AmbienteMercadoPago ambiente, Cuenta cuenta) {

        if (cuenta.dePrueba() == null) {
            return new Paso(PASO_AMBIENTE, Resultado.ADVERTENCIA, "Mercado Pago no informa si la cuenta es de "
                    + "prueba. Verifique que el Access Token sea el de " + ambiente.getDescripcion().toLowerCase()
                    + ".");
        }

        if (cuenta.dePrueba() && ambiente == AmbienteMercadoPago.PRODUCCION) {
            return new Paso(PASO_AMBIENTE, Resultado.ERROR, "El Access Token es de una cuenta de prueba: con él "
                    + "los clientes no pueden pagar de verdad. Cargue el Access Token de producción o elija el "
                    + "ambiente Prueba.");
        }

        if (!cuenta.dePrueba() && ambiente == AmbienteMercadoPago.PRUEBA) {
            return new Paso(PASO_AMBIENTE, Resultado.ADVERTENCIA, "Mercado Pago no marca la cuenta como de "
                    + "prueba. Si el Access Token es el de producción, los cobros van a ser reales: elija el "
                    + "ambiente Producción.");
        }

        return new Paso(PASO_AMBIENTE, Resultado.CORRECTO, cuenta.dePrueba()
                ? "Cuenta de prueba: los cobros no mueven dinero real."
                : "Cuenta real: los cobros mueven dinero real.");
    }

    /** Completa con los pasos que no se llegaron a verificar. */
    private static PruebaConexionMercadoPago sinVerificarDesde(List<Paso> pasos) {

        for (String nombre : List.of(PASO_TOKEN, PASO_AMBIENTE, PASO_CAJA)) {
            if (pasos.stream().noneMatch(p -> p.nombre().equals(nombre))) {
                pasos.add(new Paso(nombre, Resultado.SIN_VERIFICAR, "Sin verificar: primero hay que corregir el "
                        + "Access Token."));
            }
        }

        return new PruebaConexionMercadoPago(pasos, null);
    }

    // ------------------------------------------------------------------
    // Auxiliares
    // ------------------------------------------------------------------

    private static String caja(String externalPosId) {
        return externalPosId == null || externalPosId.isBlank() ? null : externalPosId.strip();
    }

    private static String token(char[] accessToken) {
        return accessToken == null ? "" : new String(accessToken).strip();
    }

    private ConfiguracionMercadoPago actual() {
        return configuracionRepository.findFirstByOrderByIdAsc()
                .orElseGet(() -> ConfiguracionMercadoPago.builder().build());
    }

    private ConfiguracionMercadoPagoDto toDto(ConfiguracionMercadoPago config) {
        return ConfiguracionMercadoPagoDto.builder()
                .externalPosId(cajaEstaPc.leer().orElse(null))
                .habilitada(Boolean.TRUE.equals(config.getHabilitada()))
                .ambiente(config.getAmbiente())
                .tokenCargado(config.getAccessToken() != null)
                .origenClave(claveToken.origen())
                .build();
    }

}
