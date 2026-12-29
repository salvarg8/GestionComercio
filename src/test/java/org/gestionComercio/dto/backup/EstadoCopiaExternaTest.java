package org.gestionComercio.dto.backup;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class EstadoCopiaExternaTest {

    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 12, 28, 9, 0);

    @Test
    @DisplayName("sin carpeta externa, o con una copia reciente, no avisa")
    void sinAviso() {
        assertThat(EstadoCopiaExterna.sinConfigurar().aviso(AHORA)).isEmpty();
        assertThat(estado(AHORA.minusDays(90), AHORA.minusDays(3), null).aviso(AHORA)).isEmpty();
        assertThat(estado(AHORA.minusHours(1), null, null).aviso(AHORA)).isEmpty();
    }

    @Test
    @DisplayName("avisa si falla, con la fecha de la última correcta")
    void falla() {
        assertThat(estado(AHORA.minusDays(90), AHORA.minusDays(1), "la carpeta no está disponible").aviso(AHORA))
                .hasValueSatisfying(texto -> assertThat(texto)
                        .contains("No se puede hacer").contains("27/12/2026 09:00"));
    }

    @Test
    @DisplayName("avisa si la última quedó vieja, o si nunca hubo una")
    void vieja() {
        assertThat(estado(AHORA.minusDays(90), AHORA.minusDays(4), null).aviso(AHORA))
                .hasValueSatisfying(texto -> assertThat(texto)
                        .contains("desactualizada").contains("24/12/2026 09:00"));
        assertThat(estado(AHORA.minusDays(4), null, null).aviso(AHORA))
                .hasValueSatisfying(texto -> assertThat(texto).contains("todavía no hay ninguna"));
    }

    private static EstadoCopiaExterna estado(LocalDateTime desde, LocalDateTime ultima, String error) {
        return new EstadoCopiaExterna("E:\\copias", 30, desde, ultima, error, error == null ? null : AHORA);
    }
}
