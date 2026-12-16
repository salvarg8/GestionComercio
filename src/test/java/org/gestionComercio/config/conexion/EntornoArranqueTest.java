package org.gestionComercio.config.conexion;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EntornoArranqueTest {

    private final Map<String, String> propiedades = new HashMap<>(Map.of("user.home", "/home/caja"));
    private final Map<String, String> variables = new HashMap<>();

    private EntornoArranque entorno() {
        return new EntornoArranque(propiedades::get, variables);
    }

    @Test
    void sinPerfilIndicadoArrancaEnProduccion() {
        assertThat(entorno().perfilesIndicados()).isEmpty();
        assertThat(entorno().esProduccion()).isTrue();
    }

    @Test
    void elPerfilIndicadoPorPropiedadTienePrioridadSobreLaVariable() {
        propiedades.put("spring.profiles.active", "dev");
        variables.put("SPRING_PROFILES_ACTIVE", "prod");

        assertThat(entorno().perfilesIndicados()).containsExactly("dev");
        assertThat(entorno().esProduccion()).isFalse();
    }

    @Test
    void tomaElPerfilDeLaVariableDeEntorno() {
        variables.put("SPRING_PROFILES_ACTIVE", " dev , prod ");

        assertThat(entorno().perfilesIndicados()).containsExactly("dev", "prod");
        assertThat(entorno().esProduccion()).isTrue();
    }

    @Test
    void enWindowsLaCarpetaDeDatosEstaEnProgramData() {
        variables.put("PROGRAMDATA", "C:/ProgramData");

        assertThat(entorno().directorio()).isEqualTo(Path.of("C:/ProgramData", "GestionComercio"));
        assertThat(entorno().archivoConexion())
                .isEqualTo(Path.of("C:/ProgramData", "GestionComercio", "conexion.properties"));
    }

    @Test
    void laCarpetaDeDatosSePuedeIndicarPorVariable() {
        variables.put("PROGRAMDATA", "C:/ProgramData");
        variables.put("GESTION_COMERCIO_DATOS", "D:/Comercio");

        assertThat(entorno().directorio()).isEqualTo(Path.of("D:/Comercio"));
    }

    @Test
    void sinProgramDataUsaLaCarpetaDelUsuario() {
        assertThat(entorno().directorio()).isEqualTo(Path.of("/home/caja", ".gestion-comercio"));
    }
}
