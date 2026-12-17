package org.gestionComercio.manual;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * El manual que abre el botón Ayuda: se arma con los capítulos de
 * docs/manual (que Maven copia a los recursos) y sus capturas.
 */
class GeneradorManualPdfTest {

    /** Capturas del sitio de ARCA: no las puede sacar el generador de capturas (requieren clave fiscal). */
    private static final String PREFIJO_CAPTURAS_A_MANO = "arca-";

    private static final Pattern IMAGEN = Pattern.compile("!\\[[^\\]]*\\]\\(([^)]+)\\)");

    private static byte[] pdf;

    @BeforeAll
    static void generar() {
        pdf = new GeneradorManualPdf("9.9.9", LocalDate.of(2026, 12, 16)).generar();
    }

    @Test
    @DisplayName("Todos los capítulos del índice existen y entran en el PDF, cada uno con su marcador")
    void capitulosEnElPdf() throws IOException {

        List<String> capitulos = GeneradorManualPdf.capitulos();
        assertThat(capitulos).contains("introduccion.md", "primeros-pasos.md", "ventas.md", "caja.md",
                "preguntas-frecuentes.md");

        try (PDDocument documento = Loader.loadPDF(pdf)) {

            String texto = new PDFTextStripper().getText(documento);

            for (String capitulo : capitulos) {
                String titulo = primerTitulo(leer(capitulo));
                assertThat(texto).as("Título del capítulo " + capitulo).contains(titulo);
            }

            List<String> marcadores = new ArrayList<>();
            for (PDOutlineItem item : documento.getDocumentCatalog().getDocumentOutline().children()) {
                marcadores.add(item.getTitle());
            }
            assertThat(marcadores).hasSize(capitulos.size());

            assertThat(texto).contains("Manual de usuario", "Versión 9.9.9", "Contenido");
            assertThat(documento.getNumberOfPages()).isGreaterThan(capitulos.size() + 2);
        }
    }

    @Test
    @DisplayName("Las capturas que nombra el manual existen, salvo las del sitio de ARCA, que se sacan a mano")
    void capturasDelManual() {

        List<String> faltantes = new ArrayList<>();

        for (String capitulo : GeneradorManualPdf.capitulos()) {
            Matcher imagen = IMAGEN.matcher(leer(capitulo));
            while (imagen.find()) {
                String ruta = imagen.group(1);
                assertThat(ruta).as("Ruta de captura en " + capitulo).startsWith("img/").endsWith(".png");
                boolean aMano = ruta.startsWith("img/" + PREFIJO_CAPTURAS_A_MANO);
                if (!aMano && GeneradorManualPdf.class.getResource(GeneradorManualPdf.CARPETA + ruta) == null) {
                    faltantes.add(capitulo + ": " + ruta);
                }
            }
        }

        assertThat(faltantes)
                .as("Capturas que faltan en docs/manual/img: regenérelas con scripts/manual/generar-capturas.ps1")
                .isEmpty();
    }

    @Test
    @DisplayName("Una captura que todavía no existe sale como aviso de captura pendiente, sin cortar el manual")
    void capturaPendiente() {

        String html = new GeneradorManualPdf("", LocalDate.of(2026, 12, 16)).html();

        assertThat(html).contains("captura-pendiente");
        assertThat(html).contains("Captura pendiente: Alta del punto de venta en el sitio de ARCA (img/arca-punto-de-venta.png)");
        assertThat(html).doesNotContain("src=\"img/");
    }

    @Test
    @DisplayName("Las capturas se escalan por su ancho: una ventana ocupa la página y un diálogo, menos")
    void anchoDeLasCapturas() {
        assertThat(GeneradorManualPdf.anchoEnPagina(png(1264, 720))).isEqualTo(100);
        assertThat(GeneradorManualPdf.anchoEnPagina(png(700, 300))).isBetween(50, 60);
        assertThat(GeneradorManualPdf.anchoEnPagina(png(200, 100))).isEqualTo(45);
    }

    private static byte[] png(int ancho, int alto) {
        try (ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            ImageIO.write(new BufferedImage(ancho, alto,
                    BufferedImage.TYPE_INT_RGB), "png", salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String primerTitulo(String markdown) {
        return markdown.lines()
                .filter(linea -> linea.startsWith("# "))
                .findFirst()
                .map(linea -> linea.substring(2).trim())
                .orElseThrow();
    }

    private static String leer(String archivo) {
        try (InputStream in = GeneradorManualPdf.class.getResourceAsStream(GeneradorManualPdf.CARPETA + archivo)) {
            assertThat(in).as("Archivo del manual " + archivo).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
