package org.gestionComercio.backup;

import org.gestionComercio.repository.CajaRepository;
import org.gestionComercio.service.BackupService;
import org.gestionComercio.service.CopiaExternaService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BackupAutomaticoTest {

    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 11, 21, 18, 0);

    @Test
    @DisplayName("si falla la copia externa la local ya está hecha, y si falla la local igual se revisa la externa")
    void pasosIndependientes() {
        BackupService local = mock(BackupService.class);
        CopiaExternaService externa = mock(CopiaExternaService.class);
        BackupAutomatico automatico = new BackupAutomatico(local, externa, mock(CajaRepository.class));
        doThrow(new IllegalStateException("externa")).when(externa).sincronizar();

        automatico.revisar();

        InOrder orden = inOrder(local, externa);
        orden.verify(local).crearBackupAutomatico();
        orden.verify(externa).sincronizar();

        when(local.crearBackupAutomatico()).thenThrow(new IllegalStateException("local"));
        automatico.revisar();
        verify(externa, times(2)).sincronizar();
    }

    @Test
    @DisplayName("sin copias previas hace la primera")
    void primeraCopia() {
        assertThat(BackupAutomatico.motivo(Optional.empty(), AHORA, f -> false)).isEqualTo("primera copia");
    }

    @Test
    @DisplayName("si la última copia es de otro día, hace la diaria")
    void copiaDiaria() {
        assertThat(BackupAutomatico.motivo(Optional.of(AHORA.minusDays(1).withHour(23)), AHORA, f -> false))
                .isEqualTo("copia diaria");
    }

    @Test
    @DisplayName("si se cerró una caja después de la última copia, hace otra")
    void cierreDeCaja() {
        LocalDateTime ultima = AHORA.minusHours(2);

        assertThat(BackupAutomatico.motivo(Optional.of(ultima), AHORA, ultima::equals)).isEqualTo("cierre de caja");
    }

    @Test
    @DisplayName("con copia de hoy y sin cierres posteriores no hace nada")
    void nadaQueHacer() {
        assertThat(BackupAutomatico.motivo(Optional.of(AHORA.minusHours(2)), AHORA, f -> false)).isNull();
    }
}
