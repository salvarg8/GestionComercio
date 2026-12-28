package org.gestionComercio.service;

import org.gestionComercio.correo.CuentaCorreo;
import org.gestionComercio.dto.correo.ConfiguracionCorreoDto;

import java.util.Optional;

/** Cuenta de correo desde la que el comercio envía los emails del sistema. */
public interface ConfiguracionCorreoService {

    /** Requiere CORREO_CONFIGURAR. */
    ConfiguracionCorreoDto obtener();

    /**
     * Requiere CORREO_CONFIGURAR.
     *
     * @param claveNueva contraseña de la cuenta; vacía para dejar la guardada
     */
    ConfiguracionCorreoDto guardar(ConfiguracionCorreoDto dto, String claveNueva);

    /** Envía un mensaje de prueba con los datos de la pantalla, sin guardarlos. Requiere CORREO_CONFIGURAR. */
    void probar(ConfiguracionCorreoDto dto, String claveNueva, String destinatario);

    /** Si el comercio envía emails. No requiere permiso. */
    boolean habilitado();

    /** La cuenta para enviar, o vacío si no está habilitada. Uso interno: incluye la contraseña. */
    Optional<CuentaCorreo> cuenta();
}
