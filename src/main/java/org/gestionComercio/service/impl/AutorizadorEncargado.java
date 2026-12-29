package org.gestionComercio.service.impl;

import lombok.RequiredArgsConstructor;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.exception.AuthorizationException;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.AuthenticationService;
import org.springframework.stereotype.Component;

/**
 * Quién autoriza una operación que requiere un permiso especial: el usuario de
 * la sesión, si lo tiene, o un encargado que lo tiene y se identifica con su
 * usuario y contraseña. La sesión no cambia.
 */
@Component
@RequiredArgsConstructor
class AutorizadorEncargado {

    private final SesionUsuario sesionUsuario;
    private final AuthenticationService authenticationService;

    /**
     * @param permiso  el permiso que tiene que tener quien autoriza
     * @param usuario  usuario del encargado; null para que autorice el de la sesión
     * @param password su contraseña
     * @param accion   qué se autoriza, para los mensajes (ej.: "superar el límite de crédito")
     * @return quien autorizó
     * @throws AuthorizationException si el de la sesión o el encargado no tienen el permiso
     * @throws BusinessException si faltan el usuario o la contraseña del encargado
     * @throws org.gestionComercio.exception.AuthenticationException si las credenciales no son válidas
     */
    Usuario autorizar(PermisoCodigo permiso, String usuario, String password, String accion) {

        if (usuario == null) {

            if (!sesionUsuario.tienePermiso(permiso)) {
                throw new AuthorizationException("No tiene permiso para " + accion
                        + ": lo tiene que autorizar un encargado con su usuario y contraseña.");
            }

            return sesionUsuario.getUsuario();
        }

        if (usuario.isBlank() || password == null || password.isEmpty()) {
            throw new BusinessException("Para " + accion + " ingrese el usuario y la contraseña del encargado.");
        }

        Usuario encargado = authenticationService.authenticateEncargado(usuario.trim(), password);

        boolean puede = encargado.getEstadoRegistro() == EstadoRegistro.ACTIVO
                && encargado.getRol() != null
                && encargado.getRol().getPermisos().stream().anyMatch(p -> p.getCodigo() == permiso);

        if (!puede) {
            throw new AuthorizationException("El usuario " + encargado.getUsuario()
                    + " no tiene permiso para " + accion + ".");
        }

        return encargado;
    }
}
