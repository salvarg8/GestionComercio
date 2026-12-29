package org.gestionComercio.service.impl;

import org.gestionComercio.backup.BackupProperties;
import org.gestionComercio.backup.BloqueoRestauracion;
import org.gestionComercio.config.AuditorProvider;
import org.gestionComercio.config.JpaAuditingConfig;
import org.gestionComercio.dto.backup.EstadoCopiaExterna;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.exception.AuthorizationException;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.repository.CopiaExternaRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.support.PostgresTestcontainersConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.EnumSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** La copia externa contra PostgreSQL: configuración, estado, fallas y recuperación. */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({PostgresTestcontainersConfig.class, JpaAuditingConfig.class, AuditorProvider.class, SesionUsuario.class})
class CopiaExternaServiceIntegrationTest {

    private static final LocalDateTime PRIMERA = LocalDateTime.of(2026, 12, 1, 10, 0);

    @Autowired
    private CopiaExternaRepository repository;

    @TempDir
    Path temporal;

    private final BloqueoRestauracion bloqueo = mock(BloqueoRestauracion.class);
    private final SesionUsuario sesion = new SesionUsuario();
    private Path local;
    private Path externa;
    private CopiaExternaServiceImpl servicio;

    @BeforeEach
    void setUp() throws IOException {
        repository.deleteAll();
        local = Files.createDirectory(temporal.resolve("local"));
        externa = Files.createDirectory(temporal.resolve("externa"));
        sesion.iniciarSesion(Usuario.builder().usuario("admin").build(), EnumSet.of(PermisoCodigo.BACKUP_CREAR));
        servicio = servicio(true);
        copiaLocal("20261201_100000");
    }

    @Test
    @DisplayName("al guardar la carpeta copia en el momento y registra la última correcta")
    void guardarCopia() {
        assertThat(servicio.obtener().configurada()).isFalse();

        EstadoCopiaExterna estado = servicio.guardar(externa.toString(), 5);

        assertThat(estado.carpeta()).isEqualTo(externa.toString());
        assertThat(estado.retencion()).isEqualTo(5);
        assertThat(estado.ultimaCopia()).isEqualTo(PRIMERA);
        assertThat(estado.error()).isNull();
        assertThat(externa.resolve("gestion_comercio_20261201_100000_automatica.backup")).exists();
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("si la carpeta desaparece lo registra sin fallar, y al volver se pone al día")
    void fallaYSeRecupera() throws IOException {
        servicio.guardar(externa.toString(), 5);
        Path desconectada = Files.move(externa, temporal.resolve("desconectada"));
        copiaLocal("20261202_100000");

        servicio.sincronizar();

        EstadoCopiaExterna conError = servicio.obtener();
        assertThat(conError.error()).contains("no está disponible");
        assertThat(conError.errorDesde()).isNotNull();
        assertThat(conError.ultimaCopia()).isEqualTo(PRIMERA);

        // Sigue fallando: conserva desde cuándo.
        servicio.sincronizar();
        assertThat(servicio.obtener().errorDesde()).isEqualTo(conError.errorDesde());

        Files.move(desconectada, externa);
        servicio.sincronizar();

        EstadoCopiaExterna recuperada = servicio.obtener();
        assertThat(recuperada.error()).isNull();
        assertThat(recuperada.errorDesde()).isNull();
        assertThat(recuperada.ultimaCopia()).isEqualTo(PRIMERA.plusDays(1));
    }

    @Test
    @DisplayName("al quitar la carpeta deja de copiar y no borra lo que había")
    void quitar() throws IOException {
        servicio.guardar(externa.toString(), 5);
        assertThat(servicio.guardar("", 5).configurada()).isFalse();
        copiaLocal("20261202_100000");

        servicio.sincronizar();

        assertThat(externa.resolve("gestion_comercio_20261201_100000_automatica.backup")).exists();
        assertThat(externa.resolve("gestion_comercio_20261202_100000_automatica.backup")).doesNotExist();
    }

    @Test
    @DisplayName("rechaza una carpeta inexistente, la de las copias locales y una retención inválida")
    void validaciones() {
        assertThatThrownBy(() -> servicio.guardar(temporal.resolve("no-esta").toString(), 5))
                .isInstanceOf(BusinessException.class).hasMessageContaining("no existe");
        assertThatThrownBy(() -> servicio.guardar(local.toString(), 5))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Elija otra");
        assertThatThrownBy(() -> servicio.guardar(externa.toString(), 0))
                .isInstanceOf(BusinessException.class).hasMessageContaining("entre 1 y");
        assertThat(repository.count()).isZero();
    }

    @Test
    @DisplayName("sólo se configura con permiso y en la PC servidor, y sólo ella copia")
    void soloServidor() {
        servicio.guardar(externa.toString(), 5);
        CopiaExternaServiceImpl otraPc = servicio(false);

        // Desde otra PC la carpeta no existe, pero no tiene que registrar un error.
        otraPc.sincronizar();
        assertThat(otraPc.obtener().error()).isNull();
        assertThatThrownBy(() -> otraPc.guardar(externa.toString(), 5))
                .isInstanceOf(BusinessException.class).hasMessageContaining("PC servidor");

        sesion.iniciarSesion(Usuario.builder().usuario("cajero").build(), EnumSet.of(PermisoCodigo.VENTA_CREAR));
        assertThatThrownBy(() -> servicio.guardar(null, 5)).isInstanceOf(AuthorizationException.class);
    }

    @Test
    @DisplayName("mientras se restaura no copia")
    void restaurando() throws IOException {
        servicio.guardar(externa.toString(), 5);
        copiaLocal("20261202_100000");
        when(bloqueo.restauracionEnCurso()).thenReturn(true);

        servicio.sincronizar();

        assertThat(externa.resolve("gestion_comercio_20261202_100000_automatica.backup")).doesNotExist();
    }

    private CopiaExternaServiceImpl servicio(boolean servidor) {
        return new CopiaExternaServiceImpl(repository, new BackupProperties(null, local, 14, servidor), bloqueo, sesion);
    }

    private void copiaLocal(String fecha) throws IOException {
        Files.writeString(local.resolve("gestion_comercio_" + fecha + ".backup"), "copia " + fecha);
    }
}
