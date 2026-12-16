package org.gestionComercio.config.conexion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.DefaultBootstrapContext;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.DefaultResourceLoader;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Carga application*.properties como al arrancar, con cada perfil. */
class PerfilesConfiguracionTest {

    @TempDir
    Path carpeta;

    private StandardEnvironment cargar(String perfil) {

        StandardEnvironment entorno = new StandardEnvironment();
        entorno.getPropertySources().addFirst(new MapPropertySource("prueba",
                Map.of(EntornoArranque.PROPIEDAD_DIRECTORIO, carpeta.toString())));

        ConfigDataEnvironmentPostProcessor.applyTo(entorno, new DefaultResourceLoader(),
                new DefaultBootstrapContext(), List.of(perfil));
        return entorno;
    }

    @Test
    void produccionLeeLaConexionDelArchivoExterno() throws Exception {

        new DatosConexion("192.168.0.10", 5433, "comercio", "caja", "secreta")
                .guardar(carpeta.resolve(EntornoArranque.ARCHIVO_CONEXION));

        StandardEnvironment entorno = cargar(EntornoArranque.PERFIL_PRODUCCION);

        assertThat(entorno.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://192.168.0.10:5433/comercio");
        assertThat(entorno.getProperty("spring.datasource.username")).isEqualTo("caja");
        assertThat(entorno.getProperty("spring.datasource.password")).isEqualTo("secreta");
    }

    @Test
    void produccionSinSqlPorConsolaYConLogAArchivo() {

        StandardEnvironment entorno = cargar(EntornoArranque.PERFIL_PRODUCCION);

        assertThat(entorno.getProperty("spring.jpa.show-sql")).isEqualTo("false");
        assertThat(entorno.getProperty("logging.level.root")).isEqualTo("INFO");
        assertThat(Path.of(entorno.getProperty("logging.file.name")))
                .isEqualTo(carpeta.resolve("logs").resolve("gestion-comercio.log"));
    }

    @Test
    void produccionSinArchivoNoTieneCredenciales() {

        StandardEnvironment entorno = cargar(EntornoArranque.PERFIL_PRODUCCION);

        assertThat(entorno.getProperty("spring.datasource.username")).isEmpty();
        assertThat(entorno.getProperty("spring.datasource.password")).isEmpty();
    }

    @Test
    void desarrolloUsaLaBaseDelDockerComposeYMuestraElSql() {

        StandardEnvironment entorno = cargar(EntornoArranque.PERFIL_DESARROLLO);

        assertThat(entorno.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://localhost:5432/gestion_comercio");
        assertThat(entorno.getProperty("spring.datasource.username")).isEqualTo("gestion");
        assertThat(entorno.getProperty("spring.jpa.show-sql")).isEqualTo("true");
        assertThat(entorno.getProperty("logging.file.name")).isNull();
    }
}
