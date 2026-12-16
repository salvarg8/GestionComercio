package org.gestionComercio.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class VersionAplicacionTest {

    @Test
    void laVersionEsLaDelPom() {
        assertThat(VersionAplicacion.actual()).matches("\\d+\\.\\d+\\.\\d+.*");
        assertThat(VersionAplicacion.texto()).isEqualTo("Versión " + VersionAplicacion.actual());
    }

    @Test
    void sinFiltrarNoMuestraElMarcadorDeMaven() {
        assertThat(VersionAplicacion.normalizar("@project.version@")).isEqualTo("(sin versión)");
        assertThat(VersionAplicacion.normalizar(null)).isEqualTo("(sin versión)");
        assertThat(VersionAplicacion.normalizar(" 1.2.0 ")).isEqualTo("1.2.0");
    }
}
