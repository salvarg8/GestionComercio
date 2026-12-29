package org.gestionComercio.correo;

import org.gestionComercio.enums.SeguridadCorreo;

/** Datos para conectarse al servidor de correo, con la contraseña descifrada. */
public record CuentaCorreo(String servidor, int puerto, SeguridadCorreo seguridad, String usuario, String clave,
                           String remitente) {

    /** Nunca mostrar la contraseña. */
    @Override
    public String toString() {
        return usuario + " en " + servidor + ":" + puerto + " (" + seguridad.name() + ")";
    }
}
