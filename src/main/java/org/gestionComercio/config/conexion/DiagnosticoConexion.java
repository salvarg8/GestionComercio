package org.gestionComercio.config.conexion;

import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.sql.SQLException;
import java.util.Optional;

/**
 * Traduce los errores de conexión a la base de datos (servidor apagado, datos
 * incorrectos) a un mensaje que el usuario entienda. Revisa toda la cadena de
 * causas: Spring, Flyway y Hikari envuelven el error del driver.
 */
public final class DiagnosticoConexion {

    /** Usuario o contraseña incorrectos (invalid_password, invalid_authorization_specification). */
    private static final String CLAVE_INCORRECTA = "28P01";
    private static final String AUTORIZACION_INVALIDA = "28000";
    /** El servidor rechazó la conexión; el driver lo usa cuando falta la contraseña. */
    private static final String CONEXION_RECHAZADA = "08004";
    /** La base no existe (invalid_catalog_name). */
    private static final String BASE_INEXISTENTE = "3D000";
    /** Clase 08: errores de conexión. */
    private static final String CLASE_CONEXION = "08";

    private DiagnosticoConexion() {
    }

    /** Mensaje para el usuario, o vacío si el error no es de conexión a la base. */
    public static Optional<String> mensaje(Throwable error, DatosConexion datos) {

        for (Throwable causa = error; causa != null; causa = causa.getCause()) {

            if (causa instanceof UnknownHostException) {
                return Optional.of("No se encontró el servidor de base de datos \"" + datos.servidor()
                        + "\". Revisá el nombre o la dirección IP del servidor.");
            }
            if (causa instanceof ConnectException
                    || causa instanceof NoRouteToHostException
                    || causa instanceof SocketTimeoutException) {
                return Optional.of(servidorSinRespuesta(datos));
            }
        }

        for (Throwable causa = error; causa != null; causa = causa.getCause()) {

            if (!(causa instanceof SQLException sql) || sql.getSQLState() == null) {
                continue;
            }

            String estado = sql.getSQLState();

            if (CLAVE_INCORRECTA.equals(estado) || AUTORIZACION_INVALIDA.equals(estado)
                    || CONEXION_RECHAZADA.equals(estado)) {
                return Optional.of("El servidor de base de datos rechazó el usuario o la contraseña. "
                        + "Revisá los datos de conexión.");
            }
            if (BASE_INEXISTENTE.equals(estado)) {
                return Optional.of("La base de datos \"" + datos.base() + "\" no existe en el servidor "
                        + datos.servidor() + ". Revisá el nombre de la base.");
            }
            if (estado.startsWith(CLASE_CONEXION)) {
                return Optional.of(servidorSinRespuesta(datos));
            }
        }

        return Optional.empty();
    }

    private static String servidorSinRespuesta(DatosConexion datos) {
        return "El servidor de base de datos (" + datos.servidor() + ", puerto " + datos.puerto()
                + ") no responde. Verificá que la PC servidor esté encendida, que PostgreSQL esté en "
                + "marcha y que esta PC esté conectada a la red.";
    }
}
