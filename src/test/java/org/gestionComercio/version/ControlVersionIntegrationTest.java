package org.gestionComercio.version;

import org.flywaydb.core.Flyway;
import org.gestionComercio.support.PostgresTestcontainersConfig;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

/** Varias PC con distintas versiones sobre la misma base. */
class ControlVersionIntegrationTest {

    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>(PostgresTestcontainersConfig.IMAGEN);

    private static Flyway flyway;
    private static JdbcTemplate jdbc;

    @BeforeAll
    static void iniciar() {
        POSTGRES.start();
        var dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        flyway = Flyway.configure().dataSource(dataSource).load();
        flyway.migrate();
        jdbc = new JdbcTemplate(dataSource);
    }

    @AfterAll
    static void detener() {
        POSTGRES.stop();
    }

    @BeforeEach
    void limpiar() {
        jdbc.update("update version_sistema set version = '0'");
        jdbc.update("delete from flyway_schema_history where version = '9999'");
    }

    @Test
    @DisplayName("con una PC en la 2 y el resto en la 1, avisan sólo las de la 1")
    void avisaEnLasAnteriores() {
        ControlVersion pc1 = pc("1.0.0");
        ControlVersion pc2 = pc("2.0.0");

        pc1.registrar();
        assertThat(pc1.consultarAviso()).isEmpty();

        // La 1 sigue abierta mientras se actualiza la otra.
        pc2.registrar();

        assertThat(pc1.consultarAviso()).hasValueSatisfying(texto ->
                assertThat(texto).contains("Hay que actualizar", "1.0.0", "2.0.0"));
        assertThat(pc2.consultarAviso()).isEmpty();
    }

    @Test
    @DisplayName("abrir una PC atrasada no baja la versión registrada, y al actualizarla deja de avisar")
    void noBajaLaVersion() {
        pc("2.0.0").registrar();
        pc("1.0.0").registrar();

        assertThat(jdbc.queryForObject("select version from version_sistema", String.class)).isEqualTo("2.0.0");
        assertThat(pc("1.0.0").consultarAviso()).isPresent();
        assertThat(pc("2.0.0").consultarAviso()).isEmpty();
    }

    @Test
    @DisplayName("una base con migraciones que esta PC no conoce también avisa, y explica por qué no arranca")
    void migracionesMasNuevas() {
        ControlVersion.revisarAlArrancar(flyway);
        assertThat(ControlVersion.mensajeSiNoArranca()).isEmpty();

        jdbc.update("""
                insert into flyway_schema_history
                    (installed_rank, version, description, type, script, installed_by, execution_time, success)
                values (9999, '9999', 'futura', 'SQL', 'V9999__futura.sql', 'test', 0, true)""");

        // Flyway deja pasar las migraciones futuras: el aviso es la única señal.
        flyway.migrate();
        ControlVersion.revisarAlArrancar(flyway);

        assertThat(ControlVersion.mensajeSiNoArranca()).hasValueSatisfying(texto ->
                assertThat(texto).contains("Hay que actualizar"));
        assertThat(pc("1.0.0").consultarAviso()).isPresent();
    }

    @Test
    @DisplayName("compilada sin versión no registra ni compara números")
    void sinVersion() {
        pc("2.0.0").registrar();
        ControlVersion desarrollo = pc("(sin versión)");

        desarrollo.registrar();

        assertThat(desarrollo.consultarAviso()).isEmpty();
        assertThat(jdbc.queryForObject("select version from version_sistema", String.class)).isEqualTo("2.0.0");
    }

    @Test
    @DisplayName("compara números, no texto")
    void comparar() {
        assertThat(ControlVersion.comparar("1.10.0", "1.9.0")).isPositive();
        assertThat(ControlVersion.comparar("1.0", "1.0.0")).isZero();
        assertThat(ControlVersion.comparar("1.0.1", "1.0")).isPositive();
        assertThat(ControlVersion.comparar("1.2.0-SNAPSHOT", "1.2.0")).isZero();
    }

    private static ControlVersion pc(String version) {
        return new ControlVersion(jdbc, flyway, version);
    }
}
