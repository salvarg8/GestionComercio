package org.gestionComercio.config.conexion;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;
import java.util.Properties;

/**
 * Datos de conexión a PostgreSQL que se guardan en conexion.properties, con
 * las mismas claves que application.properties ({@code db.servidor}, etc.).
 */
public record DatosConexion(String servidor, int puerto, String base, String usuario, String contrasena) {

    static final String SERVIDOR = "db.servidor";
    static final String PUERTO = "db.puerto";
    static final String BASE = "db.base";
    static final String USUARIO = "db.usuario";
    static final String CONTRASENA = "db.contrasena";

    public static final int PUERTO_POR_DEFECTO = 5432;

    /** Segundos de espera al probar la conexión. */
    private static final int ESPERA_PRUEBA = 10;

    public static DatosConexion porDefecto() {
        return new DatosConexion("localhost", PUERTO_POR_DEFECTO, "gestion_comercio", "", "");
    }

    /**
     * Lee el archivo, o los valores por defecto si no existe. Las variables de
     * entorno (DB_SERVIDOR, etc.) tienen prioridad, igual que en Spring.
     */
    public static DatosConexion leer(Path archivo, Map<String, String> variables) throws IOException {

        Properties props = new Properties();
        if (archivo != null && Files.isRegularFile(archivo)) {
            try (InputStream in = Files.newInputStream(archivo)) {
                props.load(in);
            }
        }

        DatosConexion defecto = porDefecto();

        return new DatosConexion(
                valor(props, variables, SERVIDOR, defecto.servidor()),
                puerto(valor(props, variables, PUERTO, String.valueOf(defecto.puerto()))),
                valor(props, variables, BASE, defecto.base()),
                valor(props, variables, USUARIO, defecto.usuario()),
                valor(props, variables, CONTRASENA, defecto.contrasena()));
    }

    /**
     * Guarda los datos de conexión. Si el archivo ya existe, conserva las demás
     * claves (por ejemplo, las que el instalador deja en la PC servidor).
     */
    public void guardar(Path archivo) throws IOException {

        Properties props = new Properties();
        if (Files.isRegularFile(archivo)) {
            try (InputStream in = Files.newInputStream(archivo)) {
                props.load(in);
            }
        }
        props.setProperty(SERVIDOR, servidor);
        props.setProperty(PUERTO, String.valueOf(puerto));
        props.setProperty(BASE, base);
        props.setProperty(USUARIO, usuario);
        props.setProperty(CONTRASENA, contrasena);

        Path carpeta = archivo.toAbsolutePath().getParent();
        if (carpeta != null) {
            Files.createDirectories(carpeta);
        }

        try (OutputStream out = Files.newOutputStream(archivo)) {
            props.store(out, " Conexion a la base de datos de GestionComercio (perfil prod)."
                    + " No versionar: contiene la contrasena.");
        }
    }

    public String url() {
        return "jdbc:postgresql://" + servidor + ":" + puerto + "/" + base;
    }

    /** Abre y cierra una conexión. Lanza la excepción del driver si no puede. */
    public void probar() throws SQLException {

        Properties props = new Properties();
        props.setProperty("user", usuario);
        props.setProperty("password", contrasena);
        props.setProperty("connectTimeout", String.valueOf(ESPERA_PRUEBA));
        props.setProperty("loginTimeout", String.valueOf(ESPERA_PRUEBA));

        try (Connection conexion = DriverManager.getConnection(url(), props)) {
            conexion.isValid(ESPERA_PRUEBA);
        }
    }

    /** Variable de entorno que corresponde a la clave (db.servidor: DB_SERVIDOR). */
    static String variable(String clave) {
        return clave.replace('.', '_').toUpperCase();
    }

    private static String valor(Properties props, Map<String, String> variables, String clave, String defecto) {

        String deEntorno = variables.get(variable(clave));
        if (deEntorno != null) {
            return deEntorno;
        }
        return props.getProperty(clave, defecto).trim();
    }

    private static int puerto(String texto) {
        try {
            return Integer.parseInt(texto.trim());
        } catch (NumberFormatException ex) {
            return PUERTO_POR_DEFECTO;
        }
    }
}
