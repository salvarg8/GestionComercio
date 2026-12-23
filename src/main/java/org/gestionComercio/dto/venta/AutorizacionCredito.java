package org.gestionComercio.dto.venta;

/**
 * Autorización para que una venta en cuenta corriente supere el límite de
 * crédito del cliente. La da un usuario con CUENTA_CORRIENTE_AUTORIZAR_LIMITE:
 * el de la sesión ({@link #deLaSesion()}) o un encargado con su usuario y
 * contraseña ({@link #deEncargado(String, String)}), sin cambiar la sesión.
 *
 * @param usuario  usuario del encargado; null si autoriza el de la sesión
 * @param password su contraseña
 */
public record AutorizacionCredito(String usuario, String password) {

    public static AutorizacionCredito deLaSesion() {
        return new AutorizacionCredito(null, null);
    }

    public static AutorizacionCredito deEncargado(String usuario, String password) {
        return new AutorizacionCredito(usuario, password);
    }

    public boolean esDeLaSesion() {
        return usuario == null;
    }

    /** No se muestra la contraseña. */
    @Override
    public String toString() {
        return esDeLaSesion() ? "AutorizacionCredito[sesión]" : "AutorizacionCredito[" + usuario + "]";
    }
}
