package org.gestionComercio.backup;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CarpetaExternaTest {

    @TempDir
    Path temporal;

    private Path local;
    private Path externa;
    private final List<LocalDateTime> avisadas = new ArrayList<>();

    @BeforeEach
    void setUp() throws IOException {
        local = Files.createDirectory(temporal.resolve("local"));
        externa = Files.createDirectory(temporal.resolve("externa"));
    }

    @Test
    @DisplayName("copia las automáticas que faltan, completas, y no las de antes de restaurar")
    void copiaLasQueFaltan() throws IOException {
        crear(local, "gestion_comercio_20261201_100000.backup", "uno");
        crear(local, "gestion_comercio_20261202_100000.backup", "dos");
        crear(local, "gestion_comercio_20261203_100000_antes_de_restaurar.backup", "previa");

        sincronizar(10);

        assertThat(nombres()).containsExactly("gestion_comercio_20261201_100000_automatica.backup",
                "gestion_comercio_20261202_100000_automatica.backup");
        assertThat(externa.resolve("gestion_comercio_20261202_100000_automatica.backup")).hasContent("dos");
        assertThat(avisadas).containsExactly(LocalDateTime.of(2026, 12, 2, 10, 0));
    }

    @Test
    @DisplayName("la retención externa es propia y sólo borra las automáticas que dejó el sistema")
    void retencion() throws IOException {
        // Una copia manual y otros archivos, más viejos que todas las automáticas.
        crear(externa, "gestion_comercio_20200101_100000.backup", "manual");
        crear(externa, "gestion_comercio_20200101_100000_antes_de_restaurar.backup", "previa");
        crear(externa, "facturas.xlsx", "otro");
        crear(externa, "gestion_comercio_20261130_100000_automatica.backup", "vieja");
        crear(local, "gestion_comercio_20261201_100000.backup", "uno");
        crear(local, "gestion_comercio_20261202_100000.backup", "dos");
        crear(local, "gestion_comercio_20261203_100000.backup", "tres");

        List<Path> borradas = sincronizar(2);

        assertThat(borradas).containsExactly(externa.resolve("gestion_comercio_20261130_100000_automatica.backup"));
        assertThat(nombres()).containsExactly("facturas.xlsx",
                "gestion_comercio_20200101_100000.backup",
                "gestion_comercio_20200101_100000_antes_de_restaurar.backup",
                "gestion_comercio_20261202_100000_automatica.backup",
                "gestion_comercio_20261203_100000_automatica.backup");
        assertThat(local.resolve("gestion_comercio_20261201_100000.backup")).exists();
    }

    @Test
    @DisplayName("conserva afuera más copias que las que quedan en la PC")
    void conservaMasQueLaLocal() throws IOException {
        crear(externa, "gestion_comercio_20261101_100000_automatica.backup", "vieja");
        crear(local, "gestion_comercio_20261201_100000.backup", "uno");

        assertThat(sincronizar(5)).isEmpty();
        assertThat(nombres()).hasSize(2);
    }

    @Test
    @DisplayName("si la carpeta no está, avisa y no la crea")
    void carpetaNoDisponible() throws IOException {
        crear(local, "gestion_comercio_20261201_100000.backup", "uno");
        Files.delete(externa);

        assertThatThrownBy(() -> sincronizar(5)).isInstanceOf(IOException.class)
                .hasMessageContaining("no está disponible");
        assertThat(externa).doesNotExist();
        assertThat(avisadas).isEmpty();
    }

    @Test
    @DisplayName("una copia externa cortada se vuelve a hacer")
    void copiaCortada() throws IOException {
        crear(local, "gestion_comercio_20261201_100000.backup", "contenido completo");
        crear(externa, "gestion_comercio_20261201_100000_automatica.backup", "conten");
        crear(externa, "gestion_comercio_20261201_100000_automatica.backup.parcial", "basura más larga que la copia");

        sincronizar(5);

        assertThat(nombres()).containsExactly("gestion_comercio_20261201_100000_automatica.backup");
        assertThat(externa.resolve("gestion_comercio_20261201_100000_automatica.backup"))
                .hasContent("contenido completo");
    }

    @Test
    @DisplayName("si no se puede copiar, no se da por buena ni se borran las viejas")
    void fallaAlCopiar() throws IOException {
        crear(local, "gestion_comercio_20261202_100000.backup", "uno");
        crear(externa, "gestion_comercio_20261201_100000_automatica.backup", "vieja");
        // Una carpeta con el nombre del parcial impide escribirlo.
        crear(Files.createDirectory(externa.resolve("gestion_comercio_20261202_100000_automatica.backup.parcial")),
                "x", "x");

        assertThatThrownBy(() -> sincronizar(1)).isInstanceOf(IOException.class);

        assertThat(avisadas).isEmpty();
        assertThat(externa.resolve("gestion_comercio_20261201_100000_automatica.backup")).exists();
        assertThat(externa.resolve("gestion_comercio_20261202_100000_automatica.backup")).doesNotExist();
    }

    @Test
    @DisplayName("un archivo del mismo tamaño pero con otro contenido no pasa la verificación")
    void verificaElContenido() throws Exception {
        Path archivo = crear(externa, "x", "abcd");
        byte[] huella = java.security.MessageDigest.getInstance("SHA-256").digest("abcx".getBytes());

        assertThatThrownBy(() -> CarpetaExterna.verificar(archivo, 4, huella))
                .isInstanceOf(IOException.class).hasMessageContaining("no quedó igual");
    }

    @Test
    @DisplayName("si la carpeta ya tiene copias más nuevas de otra instalación, avisa en vez de borrar la recién hecha")
    void copiasMasNuevasDeOtro() throws IOException {
        crear(externa, "gestion_comercio_20270101_100000_automatica.backup", "otra");
        crear(local, "gestion_comercio_20261201_100000.backup", "uno");

        assertThatThrownBy(() -> sincronizar(1)).isInstanceOf(IOException.class)
                .hasMessageContaining("más nuevas");
        assertThat(nombres()).containsExactly("gestion_comercio_20270101_100000_automatica.backup");
    }

    private List<Path> sincronizar(int conservar) throws IOException {
        return CarpetaExterna.sincronizar(local, externa, conservar, avisadas::add);
    }

    private List<String> nombres() throws IOException {
        try (Stream<Path> archivos = Files.list(externa)) {
            return archivos.map(a -> a.getFileName().toString()).sorted().toList();
        }
    }

    private static Path crear(Path carpeta, String nombre, String contenido) throws IOException {
        return Files.writeString(carpeta.resolve(nombre), contenido);
    }
}
