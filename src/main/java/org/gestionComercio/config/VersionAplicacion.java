package org.gestionComercio.config;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Versión de la aplicación: la del pom.xml, que Maven escribe en
 * application.properties ({@code gestion.version}) al compilar. Es la misma que
 * la del instalador.
 */
public final class VersionAplicacion {

    static final String CLAVE = "gestion.version";

    private static final String SIN_VERSION = "(sin versión)";

    private static final String VERSION = leer();

    private VersionAplicacion() {
    }

    /** La versión, por ejemplo "1.0.0". */
    public static String actual() {
        return VERSION;
    }

    /** Texto para la interfaz, por ejemplo "Versión 1.0.0". */
    public static String texto() {
        return "Versión " + VERSION;
    }

    private static String leer() {

        try (InputStream in = VersionAplicacion.class.getResourceAsStream("/application.properties")) {

            if (in == null) {
                return SIN_VERSION;
            }
            Properties props = new Properties();
            props.load(in);
            return normalizar(props.getProperty(CLAVE));

        } catch (IOException ex) {
            return SIN_VERSION;
        }
    }

    /** Sin filtrar por Maven (por ejemplo, compilado sólo por el IDE) queda "@project.version@". */
    static String normalizar(String valor) {
        if (valor == null || valor.isBlank() || valor.contains("@")) {
            return SIN_VERSION;
        }
        return valor.trim();
    }
}
