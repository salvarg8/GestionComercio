package org.gestionComercio.dto.correo;

import org.gestionComercio.enums.SeguridadCorreo;

/**
 * Cuenta de correo del comercio, sin la contraseña.
 *
 * @param tieneClave si ya hay una contraseña guardada
 */
public record ConfiguracionCorreoDto(boolean habilitada, String servidor, Integer puerto, SeguridadCorreo seguridad,
                                     String usuario, String remitente, boolean tieneClave) {
}
