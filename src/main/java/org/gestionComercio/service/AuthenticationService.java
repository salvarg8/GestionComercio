package org.gestionComercio.service;

import org.gestionComercio.entity.Usuario;

public interface AuthenticationService {

    Usuario authenticate(String username, String password);

    /**
     * true si el usuario tiene que elegir una contraseña antes de usar el
     * sistema: se la asignó otro o sigue usando la inicial.
     *
     * @param password la que ingresó, ya verificada con {@link #authenticate}
     */
    boolean debeCambiarPassword(Usuario usuario, String password);

    /**
     * Cambia la contraseña de quien todavía no inició sesión y borra la marca.
     *
     * @return el usuario actualizado, con su rol y sus permisos
     * @throws org.gestionComercio.exception.ValidationException si la nueva no cumple la política
     */
    Usuario cambiarPasswordPendiente(String username, String passwordActual, String passwordNueva);

    /**
     * Identifica a un encargado que autoriza una operación en la sesión de otro.
     * Con el cambio de contraseña pendiente todavía no puede autorizar.
     */
    Usuario authenticateEncargado(String username, String password);

}
