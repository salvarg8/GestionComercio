package org.gestionComercio.config.conexion;

import org.junit.jupiter.api.Test;

import java.net.ConnectException;
import java.net.ServerSocket;
import java.net.UnknownHostException;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class DiagnosticoConexionTest {

    private final DatosConexion datos = new DatosConexion("servidor-caja", 5432, "gestion_comercio", "caja", "x");

    /** Como llega desde Spring: el error del driver envuelto varias veces. */
    private static RuntimeException envuelto(Throwable causa) {
        return new IllegalStateException("Error creating bean 'flyway'",
                new RuntimeException("Unable to obtain connection", causa));
    }

    @Test
    void servidorApagado() {

        SQLException driver = new SQLException("Connection to servidor-caja:5432 refused", "08001",
                new ConnectException("Connection refused"));

        assertThat(DiagnosticoConexion.mensaje(envuelto(driver), datos))
                .hasValueSatisfying(m -> assertThat(m).contains("no responde", "servidor-caja", "5432"));
    }

    @Test
    void servidorInexistente() {

        SQLException driver = new SQLException("The connection attempt failed.", "08001",
                new UnknownHostException("servidor-caja"));

        assertThat(DiagnosticoConexion.mensaje(envuelto(driver), datos))
                .hasValueSatisfying(m -> assertThat(m).contains("No se encontró el servidor", "servidor-caja"));
    }

    @Test
    void contrasenaIncorrecta() {

        SQLException driver = new SQLException("password authentication failed for user \"caja\"", "28P01");

        assertThat(DiagnosticoConexion.mensaje(envuelto(driver), datos))
                .hasValueSatisfying(m -> assertThat(m).contains("usuario o la contraseña"));
    }

    @Test
    void faltaLaContrasena() {

        SQLException driver = new SQLException(
                "The server requested SCRAM-based authentication, but no password was provided.", "08004");

        assertThat(DiagnosticoConexion.mensaje(envuelto(driver), datos))
                .hasValueSatisfying(m -> assertThat(m).contains("usuario o la contraseña"));
    }

    @Test
    void baseInexistente() {

        SQLException driver = new SQLException("database \"gestion_comercio\" does not exist", "3D000");

        assertThat(DiagnosticoConexion.mensaje(envuelto(driver), datos))
                .hasValueSatisfying(m -> assertThat(m).contains("\"gestion_comercio\" no existe"));
    }

    @Test
    void reconoceElErrorRealDelDriverConElServidorApagado() throws Exception {

        int puertoLibre;
        try (ServerSocket socket = new ServerSocket(0)) {
            puertoLibre = socket.getLocalPort();
        }
        DatosConexion apagado = new DatosConexion("localhost", puertoLibre, "gestion_comercio", "caja", "x");

        SQLException error = catchThrowableOfType(SQLException.class, apagado::probar);

        assertThat(DiagnosticoConexion.mensaje(envuelto(error), apagado))
                .hasValueSatisfying(m -> assertThat(m).contains("no responde", String.valueOf(puertoLibre)));
    }

    @Test
    void otrosErroresNoSonDeConexion() {

        assertThat(DiagnosticoConexion.mensaje(envuelto(new IllegalArgumentException("bean")), datos)).isEmpty();
        assertThat(DiagnosticoConexion.mensaje(envuelto(new SQLException("syntax error", "42601")), datos)).isEmpty();
    }
}
