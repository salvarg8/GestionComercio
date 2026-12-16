package org.gestionComercio.backup;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class HerramientasPostgresLocalesTest {

    @Test
    void enLaInstalacionBuscaPgsqlBinJuntoAlEjecutable() {

        Path ejecutable = Path.of("C:", "Program Files", "GestionComercio", "GestionComercio.exe");

        assertThat(HerramientasPostgresLocales.carpetaDeLaInstalacion(ejecutable.toString()))
                .contains(ejecutable.toAbsolutePath().getParent().resolve("pgsql").resolve("bin"));
    }

    @Test
    void fueraDeLaInstalacionNoAgregaCarpeta() {
        assertThat(HerramientasPostgresLocales.carpetaDeLaInstalacion(null)).isEmpty();
        assertThat(HerramientasPostgresLocales.carpetaDeLaInstalacion(" ")).isEmpty();
    }
}
