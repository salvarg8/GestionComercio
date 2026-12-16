package org.gestionComercio.config.conexion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DatosConexionTest {

    @TempDir
    Path carpeta;

    @Test
    void sinArchivoDevuelveLosValoresPorDefecto() throws Exception {

        DatosConexion datos = DatosConexion.leer(carpeta.resolve("no-existe.properties"), Map.of());

        assertThat(datos).isEqualTo(DatosConexion.porDefecto());
        assertThat(datos.url()).isEqualTo("jdbc:postgresql://localhost:5432/gestion_comercio");
    }

    @Test
    void guardaYLeeLosMismosDatos() throws Exception {

        Path archivo = carpeta.resolve("sub/conexion.properties");
        DatosConexion datos = new DatosConexion("192.168.0.10", 5433, "comercio", "caja", "clave#con:raros=ñ");

        datos.guardar(archivo);

        assertThat(DatosConexion.leer(archivo, Map.of())).isEqualTo(datos);
        assertThat(Files.readString(archivo)).contains("db.servidor=192.168.0.10", "db.puerto=5433");
    }

    @Test
    void alGuardarConservaLasDemasClavesDelArchivo() throws Exception {

        Path archivo = carpeta.resolve("conexion.properties");
        Files.writeString(archivo, "db.servidor=viejo\nbackup.automatico=true\n");

        new DatosConexion("nuevo", 5432, "base", "usuario", "clave").guardar(archivo);

        assertThat(DatosConexion.leer(archivo, Map.of()).servidor()).isEqualTo("nuevo");
        assertThat(Files.readString(archivo)).contains("backup.automatico=true");
    }

    @Test
    void lasVariablesDeEntornoTienenPrioridadSobreElArchivo() throws Exception {

        Path archivo = carpeta.resolve("conexion.properties");
        new DatosConexion("servidor", 5432, "base", "usuario", "clave").guardar(archivo);

        DatosConexion datos = DatosConexion.leer(archivo, Map.of("DB_SERVIDOR", "otro", "DB_CONTRASENA", "x"));

        assertThat(datos.servidor()).isEqualTo("otro");
        assertThat(datos.contrasena()).isEqualTo("x");
        assertThat(datos.usuario()).isEqualTo("usuario");
    }

    @Test
    void unPuertoInvalidoUsaElPorDefecto() throws Exception {

        Path archivo = carpeta.resolve("conexion.properties");
        Files.writeString(archivo, "db.puerto=abc\n");

        assertThat(DatosConexion.leer(archivo, Map.of()).puerto()).isEqualTo(DatosConexion.PUERTO_POR_DEFECTO);
    }
}
