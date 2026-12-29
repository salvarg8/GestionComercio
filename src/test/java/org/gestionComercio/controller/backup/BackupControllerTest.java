package org.gestionComercio.controller.backup;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.Label;
import org.gestionComercio.dto.backup.EstadoCopiaExterna;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.BackupService;
import org.gestionComercio.service.CopiaExternaService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Carga la vista de copias de seguridad con su controlador y verifica que
 * cada sección se muestre según los permisos.
 */
class BackupControllerTest {

    @BeforeAll
    static void iniciarJavaFx() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException ex) {
            // Ya iniciado por otro test.
        }
    }

    @Test
    @DisplayName("con ambos permisos se ven crear y restaurar")
    void ambosPermisos() throws Exception {
        Map<String, Object> vista = cargar(EnumSet.of(PermisoCodigo.BACKUP_CREAR, PermisoCodigo.BACKUP_RESTAURAR));

        assertThat(visible(vista, "panelCrear")).isTrue();
        assertThat(visible(vista, "panelRestaurar")).isTrue();
    }

    @Test
    @DisplayName("sólo con BACKUP_CREAR no se ve la restauración")
    void soloCrear() throws Exception {
        Map<String, Object> vista = cargar(EnumSet.of(PermisoCodigo.BACKUP_CREAR));

        assertThat(visible(vista, "panelCrear")).isTrue();
        assertThat(visible(vista, "panelRestaurar")).isFalse();
        assertThat(visible(vista, "btnUsarSeleccionada")).isFalse();
    }

    @Test
    @DisplayName("sólo con BACKUP_RESTAURAR no se ve la creación")
    void soloRestaurar() throws Exception {
        Map<String, Object> vista = cargar(EnumSet.of(PermisoCodigo.BACKUP_RESTAURAR));

        assertThat(visible(vista, "panelCrear")).isFalse();
        assertThat(visible(vista, "panelRestaurar")).isTrue();
    }

    @Test
    @DisplayName("la copia externa se configura sólo en la PC servidor; el estado se ve en todas")
    void copiaExterna() throws Exception {
        EnumSet<PermisoCodigo> permisos = EnumSet.of(PermisoCodigo.BACKUP_CREAR);

        Map<String, Object> servidor = cargar(permisos, true);
        Map<String, Object> otraPc = cargar(permisos, false);

        assertThat(visible(servidor, "panelConfigurarExterna")).isTrue();
        assertThat(visible(otraPc, "panelConfigurarExterna")).isFalse();
        assertThat(visible(otraPc, "lblErrorExterna")).isTrue();
        assertThat(((Label) otraPc.get("lblExterna")).getText()).contains("27/12/2026 20:15");
        assertThat(visible(cargar(EnumSet.of(PermisoCodigo.BACKUP_RESTAURAR), true), "panelConfigurarExterna"))
                .isFalse();
    }

    private static Map<String, Object> cargar(EnumSet<PermisoCodigo> permisos) throws Exception {
        return cargar(permisos, false);
    }

    private static Map<String, Object> cargar(EnumSet<PermisoCodigo> permisos, boolean servidor) throws Exception {

        SesionUsuario sesion = new SesionUsuario();
        sesion.iniciarSesion(Usuario.builder().usuario("u").build(), permisos);

        BackupService servicio = mock(BackupService.class);
        when(servicio.getCarpetaAutomatica()).thenReturn(Path.of("data", "backups").toAbsolutePath());
        when(servicio.getRetencion()).thenReturn(14);
        when(servicio.isAutomaticoHabilitado()).thenReturn(servidor);
        CopiaExternaService externa = mock(CopiaExternaService.class);
        LocalDateTime ultima = LocalDateTime.of(2026, 12, 27, 20, 15);
        when(externa.obtener()).thenReturn(new EstadoCopiaExterna("E:\\copias", 30, ultima, ultima,
                "la carpeta no está disponible", ultima));
        when(servicio.listarBackupsAutomaticos()).thenReturn(List.of());

        CompletableFuture<Map<String, Object>> vista = new CompletableFuture<>();

        Platform.runLater(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(BackupControllerTest.class.getResource(AppView.BACKUP.getFxml()));
                loader.setControllerFactory(tipo -> new BackupController(servicio, externa, sesion));
                loader.load();
                vista.complete(loader.getNamespace());
            } catch (Exception ex) {
                vista.completeExceptionally(ex);
            }
        });

        return vista.get(30, TimeUnit.SECONDS);
    }

    private static boolean visible(Map<String, Object> vista, String id) {
        Node nodo = (Node) vista.get(id);
        assertThat(nodo).as(id).isNotNull();
        return nodo.isVisible() && nodo.isManaged();
    }
}
