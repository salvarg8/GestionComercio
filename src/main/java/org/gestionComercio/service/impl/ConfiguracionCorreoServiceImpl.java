package org.gestionComercio.service.impl;

import lombok.RequiredArgsConstructor;
import org.gestionComercio.backup.ConexionPostgres;
import org.gestionComercio.correo.CuentaCorreo;
import org.gestionComercio.correo.EnvioCorreo;
import org.gestionComercio.dto.correo.ConfiguracionCorreoDto;
import org.gestionComercio.entity.ConfiguracionCorreo;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.SeguridadCorreo;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.mercadopago.CifradoToken;
import org.gestionComercio.repository.ConfiguracionCorreoRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.ConfiguracionCorreoService;
import org.gestionComercio.util.ValidationUtils;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * La contraseña de la cuenta se cifra con la de la base de datos: todas las PC
 * ya la tienen y no está en la base, así que una copia de seguridad no alcanza
 * para leerla. Si se cambia la de la base, hay que volver a cargar la del correo.
 */
@Service
@RequiredArgsConstructor
public class ConfiguracionCorreoServiceImpl implements ConfiguracionCorreoService {

    /** Separa este uso de la contraseña de la base de cualquier otro. */
    private static final String PREFIJO_CLAVE = "GestionComercio|correo|";

    private static final int LARGO_SERVIDOR = 150;
    private static final int LARGO_REMITENTE = 100;

    private final ConfiguracionCorreoRepository repository;
    private final EnvioCorreo envio;
    private final ConexionPostgres conexion;
    private final SesionUsuario sesionUsuario;

    @Override
    public ConfiguracionCorreoDto obtener() {
        sesionUsuario.requerirPermiso(PermisoCodigo.CORREO_CONFIGURAR);
        return toDto(actual());
    }

    @Override
    public ConfiguracionCorreoDto guardar(ConfiguracionCorreoDto dto, String claveNueva) {

        sesionUsuario.requerirPermiso(PermisoCodigo.CORREO_CONFIGURAR);

        ConfiguracionCorreo config = actual();
        boolean cambiaClave = claveNueva != null && !claveNueva.isBlank();

        if (dto.habilitada()) {
            validar(dto, cambiaClave || config.getClave() != null);
        }

        config.setHabilitada(dto.habilitada());
        config.setServidor(texto(dto.servidor()));
        config.setPuerto(dto.puerto());
        config.setSeguridad(dto.seguridad() == null ? SeguridadCorreo.STARTTLS : dto.seguridad());
        config.setUsuario(texto(dto.usuario()));
        config.setRemitente(texto(dto.remitente()));

        if (cambiaClave) {
            config.setClave(CifradoToken.cifrar(claveNueva, claveCifrado()));
        }

        return toDto(repository.save(config));
    }

    @Override
    public void probar(ConfiguracionCorreoDto dto, String claveNueva, String destinatario) {

        sesionUsuario.requerirPermiso(PermisoCodigo.CORREO_CONFIGURAR);

        ConfiguracionCorreo config = actual();
        boolean claveEscrita = claveNueva != null && !claveNueva.isBlank();

        validar(dto, claveEscrita || config.getClave() != null);

        if (destinatario == null || !ValidationUtils.isEmail(destinatario.strip())) {
            throw new BusinessException("Ingrese un email válido para recibir la prueba.");
        }

        CuentaCorreo cuenta = new CuentaCorreo(texto(dto.servidor()), dto.puerto(), dto.seguridad(),
                texto(dto.usuario()), claveEscrita ? claveNueva : descifrar(config.getClave()),
                texto(dto.remitente()));

        envio.enviar(cuenta, destinatario.strip(), "Prueba de correo",
                "Si recibió este mensaje, el sistema puede enviar emails desde esta cuenta.");
    }

    @Override
    public boolean habilitado() {
        return actual().isHabilitada();
    }

    @Override
    public Optional<CuentaCorreo> cuenta() {

        ConfiguracionCorreo config = actual();

        return config.isHabilitada()
                ? Optional.of(new CuentaCorreo(config.getServidor(), config.getPuerto(), config.getSeguridad(),
                        config.getUsuario(), descifrar(config.getClave()), config.getRemitente()))
                : Optional.empty();
    }

    private static void validar(ConfiguracionCorreoDto dto, boolean tieneClave) {

        List<String> errores = new ArrayList<>();

        if (texto(dto.servidor()) == null || dto.servidor().strip().length() > LARGO_SERVIDOR) {
            errores.add("Ingrese el servidor de correo (por ejemplo, smtp.gmail.com).");
        }
        if (dto.puerto() == null || dto.puerto() < 1 || dto.puerto() > 65_535) {
            errores.add("El puerto tiene que ser un número entre 1 y 65535.");
        }
        if (dto.seguridad() == null) {
            errores.add("Elija la seguridad de la conexión.");
        }
        if (texto(dto.usuario()) == null || dto.usuario().strip().length() > LARGO_SERVIDOR) {
            errores.add("Ingrese el usuario de la cuenta.");
        }
        if (!tieneClave) {
            errores.add("Ingrese la contraseña de la cuenta.");
        }
        if (texto(dto.remitente()) == null || !ValidationUtils.isEmail(dto.remitente().strip())
                || dto.remitente().strip().length() > LARGO_REMITENTE) {
            errores.add("El remitente tiene que ser un email válido.");
        }

        if (!errores.isEmpty()) {
            throw new BusinessException(String.join("\n", errores));
        }
    }

    private String descifrar(byte[] clave) {
        try {
            return CifradoToken.descifrar(clave, claveCifrado());
        } catch (BusinessException ex) {
            throw new BusinessException("No se puede leer la contraseña guardada del correo, porque cambió la de la "
                    + "base de datos. Vuelva a cargarla en Configuración > Correo.", ex);
        }
    }

    private char[] claveCifrado() {
        return (PREFIJO_CLAVE + (conexion.password() == null ? "" : conexion.password())).toCharArray();
    }

    private ConfiguracionCorreo actual() {
        return repository.findFirstByOrderByIdAsc().orElseGet(() -> ConfiguracionCorreo.builder().build());
    }

    private static ConfiguracionCorreoDto toDto(ConfiguracionCorreo config) {
        return new ConfiguracionCorreoDto(config.isHabilitada(), config.getServidor(), config.getPuerto(),
                config.getSeguridad(), config.getUsuario(), config.getRemitente(), config.getClave() != null);
    }

    private static String texto(String valor) {
        return valor == null || valor.isBlank() ? null : valor.strip();
    }
}
