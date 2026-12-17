package org.gestionComercio.manual;

import javafx.application.Application;
import org.gestionComercio.support.PostgresTestcontainersConfig;
import org.testcontainers.containers.PostgreSQLContainer;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Saca las capturas de pantalla del manual de usuario ({@code docs/manual/img}).
 *
 * <p>Levanta la aplicación real contra un PostgreSQL vacío en Docker
 * (Testcontainers), carga datos de ejemplo de un almacén, ingresa como
 * administrador y recorre las pantallas y los diálogos, guardando cada uno en
 * PNG. No toca la base de desarrollo ni imprime nada.
 *
 * <p>Se ejecuta con {@code scripts/manual/generar-capturas.ps1}, o:
 * <pre>
 * mvn test-compile exec:java -Dexec.classpathScope=test -Dexec.mainClass=org.gestionComercio.manual.CapturasManual
 * </pre>
 * Requiere Docker en marcha y una sesión de Windows con pantalla: la
 * aplicación se abre y se maneja sola mientras tanto (no use el mouse).
 *
 * <p>Argumento opcional: la carpeta de destino (por defecto, {@code docs/manual/img}).
 */
public final class CapturasManual {

    private CapturasManual() {
    }

    public static void main(String[] args) throws Exception {

        Path destino = Path.of(args.length > 0 ? args[0] : "docs/manual/img").toAbsolutePath();
        Files.createDirectories(destino);

        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(PostgresTestcontainersConfig.IMAGEN)
                .withDatabaseName("gestion_comercio")) {

            postgres.start();

            // La aplicación arranca como en desarrollo, pero contra la base del contenedor.
            System.setProperty("spring.profiles.active", "dev");
            System.setProperty("db.servidor", postgres.getHost());
            System.setProperty("db.puerto", String.valueOf(postgres.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT)));
            System.setProperty("db.base", postgres.getDatabaseName());
            System.setProperty("db.usuario", postgres.getUsername());
            System.setProperty("db.contrasena", postgres.getPassword());
            System.setProperty("spring.jpa.show-sql", "false");
            System.setProperty("backup.automatico", "false");
            System.setProperty("backup.carpeta-automatica",
                    Files.createTempDirectory("capturas-backups").toString());

            AplicacionCapturas.destino = destino;
            Application.launch(AplicacionCapturas.class, args);

            if (AplicacionCapturas.error != null) {
                throw new IllegalStateException("No se pudieron sacar todas las capturas.", AplicacionCapturas.error);
            }
        }

        System.out.println("Capturas guardadas en " + destino);
        System.exit(0);
    }
}
