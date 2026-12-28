package org.gestionComercio.version;

import jakarta.annotation.PreDestroy;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import lombok.extern.slf4j.Slf4j;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationVersion;
import org.gestionComercio.config.VersionAplicacion;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Detecta que otra PC del comercio ya usa una versión más nueva del sistema y
 * que, por lo tanto, hay que actualizar ésta. Todo sale de la base compartida:
 * no se consulta internet.
 *
 * <p>Compara la versión de esta PC con la más nueva registrada en
 * {@code version_sistema} y, por si una versión se entregó con el mismo
 * número, también las migraciones aplicadas con las que esta PC conoce.</p>
 */
@Slf4j
@Component
public class ControlVersion {

    private static final long INTERVALO_SEGUNDOS = 60;

    private static final String PEDIDO = "Hay que actualizar el sistema en esta PC";

    /** Si al arrancar la base ya tenía migraciones de una versión más nueva (vale aunque Spring no levante). */
    private static volatile boolean baseMasNuevaAlArrancar;

    private final JdbcTemplate jdbc;
    private final Flyway flyway;
    private final String versionLocal;

    private final ReadOnlyStringWrapper aviso = new ReadOnlyStringWrapper();

    private ScheduledExecutorService executor;
    private boolean registrada;
    private MigrationVersion ultimaMigracionLocal;

    @Autowired
    public ControlVersion(JdbcTemplate jdbc, Flyway flyway) {
        this(jdbc, flyway, VersionAplicacion.actual());
    }

    ControlVersion(JdbcTemplate jdbc, Flyway flyway, String versionLocal) {
        this.jdbc = jdbc;
        this.flyway = flyway;
        this.versionLocal = versionLocal;
    }

    // ------------------------------------------------------------------
    // Arranque
    // ------------------------------------------------------------------

    /** Se llama después de migrar y antes de que Hibernate valide las tablas. */
    public static void revisarAlArrancar(Flyway flyway) {
        MigrationInfo actual = flyway.info().current();
        baseMasNuevaAlArrancar = actual != null && actual.getVersion() != null
                && actual.getVersion().compareTo(ultimaMigracionConocida(flyway)) > 0;
    }

    /** Mensaje si la aplicación no pudo iniciar y la base es de una versión más nueva. */
    public static Optional<String> mensajeSiNoArranca() {
        return baseMasNuevaAlArrancar
                ? Optional.of(PEDIDO + ": la base de datos ya fue actualizada por una versión más nueva, "
                        + "desde otra PC. Instale esa misma versión en ésta y vuelva a abrirla.")
                : Optional.empty();
    }

    // ------------------------------------------------------------------
    // Mientras está abierta
    // ------------------------------------------------------------------

    /** El aviso para mostrar, o null si esta PC está al día. Cambia en el hilo de la interfaz. */
    public ReadOnlyStringProperty avisoProperty() {
        return aviso.getReadOnlyProperty();
    }

    /** Registra la versión de esta PC y revisa cada minuto si otra usa una más nueva. */
    public synchronized void iniciar() {

        if (executor != null) {
            return;
        }

        executor = Executors.newSingleThreadScheduledExecutor(tarea -> {
            Thread hilo = new Thread(tarea, "control-version");
            hilo.setDaemon(true);
            return hilo;
        });

        executor.scheduleWithFixedDelay(this::revisar, 0, INTERVALO_SEGUNDOS, TimeUnit.SECONDS);
    }

    @PreDestroy
    public synchronized void detener() {
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    private void revisar() {
        try {
            if (!registrada) {
                registrar();
                registrada = true;
            }
            String texto = consultarAviso().orElse(null);
            Platform.runLater(() -> aviso.set(texto));
        } catch (RuntimeException ex) {
            // Sin conexión o restaurando: queda el último aviso y se vuelve a revisar.
            log.debug("No se pudo revisar la versión del sistema", ex);
        }
    }

    /** Sube la versión registrada en la base si la de esta PC es mayor. */
    void registrar() {

        if (numeros(versionLocal).length == 0) {
            return;
        }

        String registradaEnBase = versionEnBase();

        // Condicionado a lo leído: si otra PC la cambió en el medio, se vuelve a comparar.
        while (comparar(versionLocal, registradaEnBase) > 0
                && jdbc.update("update version_sistema set version = ?, fecha = now() where id = 1 and version = ?",
                        versionLocal, registradaEnBase) == 0) {
            registradaEnBase = versionEnBase();
        }
    }

    Optional<String> consultarAviso() {

        String enBase = versionEnBase();

        if (numeros(versionLocal).length > 0 && comparar(enBase, versionLocal) > 0) {
            return Optional.of(PEDIDO + ": tiene la versión " + versionLocal + " y otra PC ya usa la " + enBase + ".");
        }
        if (hayMigracionesMasNuevas()) {
            return Optional.of(PEDIDO + ": otra PC ya usa una versión más nueva.");
        }
        return Optional.empty();
    }

    private String versionEnBase() {
        return jdbc.queryForObject("select version from version_sistema where id = 1", String.class);
    }

    private boolean hayMigracionesMasNuevas() {

        if (ultimaMigracionLocal == null) {
            ultimaMigracionLocal = ultimaMigracionConocida(flyway);
        }

        return jdbc.queryForList(
                        "select version from flyway_schema_history where success and version is not null", String.class)
                .stream()
                .map(MigrationVersion::fromVersion)
                .anyMatch(version -> version.compareTo(ultimaMigracionLocal) > 0);
    }

    /** La última migración incluida en esta versión de la aplicación. */
    private static MigrationVersion ultimaMigracionConocida(Flyway flyway) {
        return Arrays.stream(flyway.info().all())
                .filter(migracion -> migracion.getState().isResolved() && migracion.getVersion() != null)
                .map(MigrationInfo::getVersion)
                .max(Comparator.naturalOrder())
                .orElse(MigrationVersion.EMPTY);
    }

    // ------------------------------------------------------------------
    // Comparación
    // ------------------------------------------------------------------

    /** Compara por número y no como texto: "1.10.0" es mayor que "1.9.0". */
    static int comparar(String una, String otra) {
        int[] a = numeros(una);
        int[] b = numeros(otra);
        int largo = Math.max(a.length, b.length);
        return Arrays.compare(Arrays.copyOf(a, largo), Arrays.copyOf(b, largo));
    }

    /** Los números del principio ("1.2.0-SNAPSHOT" da 1, 2 y 0). Vacío si no empieza con un número. */
    private static int[] numeros(String version) {
        String inicio = version.strip().replaceFirst("^(\\d{1,9}(?:\\.\\d{1,9})*)?.*$", "$1");
        return inicio.isEmpty() ? new int[0]
                : Arrays.stream(inicio.split("\\.")).mapToInt(Integer::parseInt).toArray();
    }
}
