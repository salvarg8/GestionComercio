package org.gestionComercio.service;

/**
 * Recuperar la contraseña desde el login, sin sesión iniciada. Las respuestas
 * son las mismas exista o no el usuario, esté o no activo y tenga o no email.
 */
public interface RecuperacionPasswordService {

    /**
     * Envía un código al email del usuario. Reemplaza al que se haya pedido antes.
     *
     * @throws org.gestionComercio.exception.BusinessException si el comercio no puede enviar emails en
     *         este momento; el mensaje explica cómo seguir
     */
    void enviarCodigo(String usuario);

    /**
     * Cambia la contraseña con el código recibido por email.
     *
     * @throws org.gestionComercio.exception.ValidationException si la contraseña no cumple las reglas
     * @throws org.gestionComercio.exception.BusinessException si el código no sirve o hubo demasiados intentos
     */
    void cambiarConCodigo(String usuario, String codigo, String passwordNueva);

    /** @return el número de solicitud para pasarle a soporte. Reemplaza al anterior. */
    String pedirASoporte(String usuario);

    /** Cambia la contraseña con el código que dio soporte para la última solicitud. */
    void cambiarConSoporte(String usuario, String codigoSoporte, String passwordNueva);
}
