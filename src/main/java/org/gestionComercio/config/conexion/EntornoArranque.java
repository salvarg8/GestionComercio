package org.gestionComercio.config.conexion;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;

/**
 * Perfil y carpeta de datos con que arranca la aplicación, resueltos antes de
 * levantar Spring (para poder mostrar y corregir la conexión aunque Spring no arranque).
 *
 * <ul>
 *   <li>Perfil: el de {@code spring.profiles.active} (propiedad del sistema o
 *       variable de entorno {@code SPRING_PROFILES_ACTIVE}); si no se indica, {@value #PERFIL_PRODUCCION}.</li>
 *   <li>Carpeta de datos: la de la variable de entorno {@code GESTION_COMERCIO_DATOS};
 *       si no, {@code %PROGRAMDATA%\GestionComercio} en Windows o
 *       {@code ~/.gestion-comercio} en otros sistemas. Ahí van conexion.properties
 *       (sólo en producción), los logs y las copias automáticas.</li>
 * </ul>
 */
public final class EntornoArranque {

    public static final String PERFIL_PRODUCCION = "prod";
    public static final String PERFIL_DESARROLLO = "dev";

    /** Propiedad del sistema con la carpeta de datos, que usa application-prod.properties. */
    public static final String PROPIEDAD_DIRECTORIO = "gestion.directorio";

    static final String ARCHIVO_CONEXION = "conexion.properties";

    private final Function<String, String> propiedades;
    private final Map<String, String> variables;

    EntornoArranque(Function<String, String> propiedades, Map<String, String> variables) {
        this.propiedades = propiedades;
        this.variables = variables;
    }

    public static EntornoArranque delSistema() {
        return new EntornoArranque(System::getProperty, System.getenv());
    }

    /** Perfiles indicados al arrancar, o vacío si no se indicó ninguno. */
    public String[] perfilesIndicados() {

        String valor = propiedades.apply("spring.profiles.active");
        if (valor == null || valor.isBlank()) {
            valor = variables.get("SPRING_PROFILES_ACTIVE");
        }
        if (valor == null || valor.isBlank()) {
            return new String[0];
        }
        return Arrays.stream(valor.split(","))
                .map(String::trim)
                .filter(perfil -> !perfil.isEmpty())
                .toArray(String[]::new);
    }

    /** True si arranca con el perfil de producción (también cuando no se indicó perfil). */
    public boolean esProduccion() {
        String[] perfiles = perfilesIndicados();
        return perfiles.length == 0 || Arrays.asList(perfiles).contains(PERFIL_PRODUCCION);
    }

    public Path directorio() {

        String propio = propiedades.apply(PROPIEDAD_DIRECTORIO);
        if (propio == null || propio.isBlank()) {
            propio = variables.get("GESTION_COMERCIO_DATOS");
        }
        if (propio != null && !propio.isBlank()) {
            return Path.of(propio);
        }

        String programData = variables.get("PROGRAMDATA");
        if (programData != null && !programData.isBlank()) {
            return Path.of(programData, "GestionComercio");
        }
        return Path.of(propiedades.apply("user.home"), ".gestion-comercio");
    }

    /** Archivo con los datos de conexión de producción. */
    public Path archivoConexion() {
        return directorio().resolve(ARCHIVO_CONEXION);
    }

    /**
     * Deja la carpeta de datos en la propiedad del sistema {@value #PROPIEDAD_DIRECTORIO},
     * para que la usen application-prod.properties y el log.
     */
    public void publicarDirectorio() {
        System.setProperty(PROPIEDAD_DIRECTORIO, directorio().toAbsolutePath().toString());
    }
}
