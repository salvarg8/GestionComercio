package org.gestionComercio.manual;

import javafx.application.HostServices;
import lombok.RequiredArgsConstructor;
import org.gestionComercio.config.VersionAplicacion;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.view.component.TareaEnSegundoPlano;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;

/**
 * Manual de usuario, desde el botón Ayuda (o F1): lo arma en PDF con los
 * capítulos que trae la aplicación y lo abre en el visor del sistema.
 *
 * <p>El PDF queda en la carpeta temporal del usuario con un nombre que depende
 * del contenido: mientras no cambie (hasta la próxima versión), se vuelve a
 * abrir el mismo sin generarlo de nuevo.
 */
@Component
@RequiredArgsConstructor
public class ManualUsuario {

    private static final Path CARPETA = Path.of(System.getProperty("java.io.tmpdir"), "gestion-comercio", "manual");

    private final HostServices hostServices;

    /** Abre el manual. La primera vez lo genera en segundo plano, con un aviso de espera. */
    public void abrir() {
        TareaEnSegundoPlano.ejecutar("Preparando el manual de usuario…", this::archivo,
                archivo -> hostServices.showDocument(archivo.toUri().toString()));
    }

    /**
     * El PDF del manual, generándolo si todavía no está.
     *
     * @throws BusinessException si no se puede guardar
     */
    Path archivo() {

        GeneradorManualPdf generador = new GeneradorManualPdf(VersionAplicacion.actual(), LocalDate.now());
        String html = generador.html();

        Path archivo = CARPETA.resolve("Manual de usuario - Gestion Comercial - " + huella(html) + ".pdf");
        if (Files.isRegularFile(archivo)) {
            return archivo;
        }

        try {
            Files.createDirectories(CARPETA);
            Path temporal = Files.createTempFile(CARPETA, "manual", ".tmp");
            Files.write(temporal, generador.generar());
            return Files.move(temporal, archivo, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new BusinessException("No se pudo guardar el manual en " + CARPETA + ": " + e.getMessage(), e);
        }
    }

    /** Huella corta del contenido (capítulos y capturas), para no reusar un PDF viejo. */
    private static String huella(String html) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(html.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 6);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
