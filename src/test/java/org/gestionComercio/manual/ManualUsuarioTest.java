package org.gestionComercio.manual;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;

import static org.assertj.core.api.Assertions.assertThat;

class ManualUsuarioTest {

    @Test
    @DisplayName("Ayuda genera el PDF una vez y después reabre el mismo archivo mientras el manual no cambie")
    void reusaElPdfGenerado() throws IOException {

        ManualUsuario manual = new ManualUsuario(null);

        Path primero = manual.archivo();
        assertThat(primero).isRegularFile();
        assertThat(Files.readAllBytes(primero)).startsWith("%PDF".getBytes());

        FileTime generado = Files.getLastModifiedTime(primero);

        Path segundo = manual.archivo();
        assertThat(segundo).isEqualTo(primero);
        assertThat(Files.getLastModifiedTime(segundo)).isEqualTo(generado);
        assertThat(primero.getFileName().toString()).startsWith("Manual de usuario").endsWith(".pdf");
    }
}
