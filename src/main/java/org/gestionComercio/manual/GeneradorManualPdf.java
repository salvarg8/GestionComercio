package org.gestionComercio.manual;

import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder.FontStyle;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import com.openhtmltopdf.util.XRLog;
import org.commonmark.Extension;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.Code;
import org.commonmark.node.Emphasis;
import org.commonmark.node.Heading;
import org.commonmark.node.Image;
import org.commonmark.node.Link;
import org.commonmark.node.Node;
import org.commonmark.node.Text;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Level;

/**
 * Arma el manual de usuario en PDF a partir de sus capítulos en Markdown
 * ({@code docs/manual}, que Maven copia a {@value #CARPETA} del classpath):
 * portada, índice con números de página, un capítulo por sección y marcadores
 * para navegar desde el visor de PDF.
 *
 * <p>El orden de los capítulos lo da {@value #INDICE}. Las capturas se
 * escriben como imágenes de Markdown con ruta relativa ({@code img/...png});
 * si una todavía no existe, en su lugar sale un aviso de captura pendiente y
 * el manual se genera igual.
 */
public final class GeneradorManualPdf {

    /** Carpeta del classpath con los capítulos y las capturas. */
    static final String CARPETA = "/org/gestionComercio/manual/";

    /** Lista de capítulos, uno por renglón (los que empiezan con # se ignoran). */
    static final String INDICE = "capitulos.txt";

    // openhtmltopdf informa cada paso (hojas de estilo, fuentes): sólo interesan sus advertencias.
    static {
        for (String logger : XRLog.listRegisteredLoggers()) {
            XRLog.setLevel(logger, Level.WARNING);
        }
    }

    private static final Path FUENTES_WINDOWS = Path.of(System.getenv().getOrDefault("WINDIR", "C:\\Windows"), "Fonts");

    private static final List<Extension> EXTENSIONES = List.of(TablesExtension.create());

    /** Ancho en píxeles de una captura que ocupa todo el ancho de la página (la ventana principal de las capturas). */
    static final double PIXELES_ANCHO_PAGINA = 1260;

    private final String version;

    private final LocalDate fecha;

    public GeneradorManualPdf(String version, LocalDate fecha) {
        this.version = version;
        this.fecha = fecha;
    }

    /**
     * Genera el manual en un archivo, por ejemplo para entregarlo junto con el
     * instalador. Argumentos: el archivo de salida y, opcional, la versión.
     */
    public static void main(String[] args) throws IOException {

        if (args.length == 0) {
            System.err.println("Uso: GeneradorManualPdf <archivo.pdf> [versión]");
            System.exit(1);
        }

        Path salida = Path.of(args[0]);
        String version = args.length > 1 ? args[1] : "";

        if (salida.toAbsolutePath().getParent() != null) {
            Files.createDirectories(salida.toAbsolutePath().getParent());
        }
        Files.write(salida, new GeneradorManualPdf(version, LocalDate.now()).generar());

        System.out.println("Manual generado en " + salida.toAbsolutePath());
    }

    /** El documento HTML (XHTML) del manual completo, antes de pasarlo a PDF. */
    public String html() {

        List<String> capitulos = capitulos();
        if (capitulos.isEmpty()) {
            throw new IllegalStateException("El manual no tiene capítulos (" + CARPETA + INDICE + ").");
        }

        List<Titulo> titulos = new ArrayList<>();
        StringBuilder cuerpo = new StringBuilder();

        Parser parser = Parser.builder().extensions(EXTENSIONES).build();

        for (int i = 0; i < capitulos.size(); i++) {

            Node documento = parser.parse(leerTexto(capitulos.get(i)));

            Set<Node> pendientes = reemplazarCapturasFaltantes(documento);
            quitarEnlacesInternos(documento);
            int numero = i + 1;

            HtmlRenderer renderer = HtmlRenderer.builder()
                    .extensions(EXTENSIONES)
                    .escapeHtml(true)
                    .attributeProviderFactory(contexto -> (nodo, etiqueta, atributos) -> {

                        if (nodo instanceof Heading titulo && titulo.getLevel() <= 2) {
                            String id = "c" + numero + "-" + titulos.size();
                            atributos.put("id", id);
                            titulos.add(new Titulo(titulo.getLevel(), id, textoDe(titulo)));
                            if (titulo.getLevel() == 1) {
                                atributos.put("class", "capitulo");
                            }
                        }

                        if (nodo instanceof Image imagen) {
                            byte[] datos = leerImagen(imagen.getDestination());
                            atributos.put("src", "data:image/png;base64," + Base64.getEncoder().encodeToString(datos));
                            atributos.put("style", "width: " + anchoEnPagina(datos) + "%");
                        }

                        if (pendientes.contains(nodo)) {
                            atributos.put("class", "captura-pendiente");
                        }
                    })
                    .build();

            cuerpo.append(renderer.render(documento)).append('\n');
        }

        return documento(titulos, cuerpo.toString());
    }

    /** El manual en PDF. */
    public byte[] generar() {

        String html = html();

        try (ByteArrayOutputStream salida = new ByteArrayOutputStream()) {

            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            builder.withHtmlContent(html, null);
            registrarFuentes(builder);
            builder.toStream(salida);
            builder.run();

            return salida.toByteArray();

        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo generar el manual en PDF.", e);
        }
    }

    // ------------------------------------------------------------------
    // Contenido
    // ------------------------------------------------------------------

    static List<String> capitulos() {
        return leerTexto(INDICE).lines()
                .map(String::trim)
                .filter(linea -> !linea.isEmpty() && !linea.startsWith("#"))
                .toList();
    }

    /** Reemplaza cada imagen que no está en el classpath por un aviso de captura pendiente. */
    private static Set<Node> reemplazarCapturasFaltantes(Node documento) {

        List<Image> faltantes = new ArrayList<>();

        documento.accept(new AbstractVisitor() {
            @Override
            public void visit(Image imagen) {
                if (GeneradorManualPdf.class.getResource(CARPETA + imagen.getDestination()) == null) {
                    faltantes.add(imagen);
                }
            }
        });

        Set<Node> avisos = new HashSet<>();

        for (Image imagen : faltantes) {
            Emphasis aviso = new Emphasis();
            aviso.appendChild(new Text("Captura pendiente: " + textoDe(imagen) + " (" + imagen.getDestination() + ")"));
            imagen.insertAfter(aviso);
            imagen.unlink();
            avisos.add(aviso);
        }

        return avisos;
    }

    /** En el PDF, un enlace a otro capítulo (.md) queda como texto: el capítulo se nombra en el texto. */
    private static void quitarEnlacesInternos(Node documento) {

        List<Link> internos = new ArrayList<>();

        documento.accept(new AbstractVisitor() {
            @Override
            public void visit(Link enlace) {
                String destino = enlace.getDestination();
                if (!destino.startsWith("http://") && !destino.startsWith("https://") && !destino.startsWith("mailto:")) {
                    internos.add(enlace);
                }
                visitChildren(enlace);
            }
        });

        for (Link enlace : internos) {
            Node hijo = enlace.getFirstChild();
            while (hijo != null) {
                Node siguiente = hijo.getNext();
                enlace.insertBefore(hijo);
                hijo = siguiente;
            }
            enlace.unlink();
        }
    }

    /** El texto de un título o el texto alternativo de una imagen, sin formato. */
    private static String textoDe(Node nodo) {
        StringBuilder texto = new StringBuilder();
        nodo.accept(new AbstractVisitor() {
            @Override
            public void visit(Text literal) {
                texto.append(literal.getLiteral());
            }

            @Override
            public void visit(Code codigo) {
                texto.append(codigo.getLiteral());
            }
        });
        return texto.toString().trim();
    }

    /**
     * La captura (PNG), que va embebida en el documento: no depende de cómo se
     * resuelvan las rutas ni de que esté dentro de un jar. Las faltantes ya se
     * reemplazaron por un aviso.
     */
    private static byte[] leerImagen(String ruta) {
        try (InputStream in = GeneradorManualPdf.class.getResourceAsStream(CARPETA + ruta)) {
            if (in == null) {
                throw new IllegalStateException("Falta la captura " + ruta);
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer la captura " + ruta, e);
        }
    }

    /**
     * Porcentaje del ancho de la página que ocupa la captura, proporcional a su
     * ancho en píxeles: una ventana completa ocupa todo el ancho y un diálogo,
     * más o menos la mitad, con el texto del mismo tamaño en las dos.
     */
    static int anchoEnPagina(byte[] png) {
        try {
            BufferedImage imagen = ImageIO.read(new ByteArrayInputStream(png));
            if (imagen == null) {
                return 100;
            }
            return (int) Math.max(45, Math.min(100, Math.round(imagen.getWidth() * 100.0 / PIXELES_ANCHO_PAGINA)));
        } catch (IOException e) {
            return 100;
        }
    }

    private static String leerTexto(String archivo) {
        try (InputStream in = GeneradorManualPdf.class.getResourceAsStream(CARPETA + archivo)) {
            if (in == null) {
                throw new IllegalStateException("Falta el archivo del manual " + CARPETA + archivo
                        + ". Compile con Maven: copia docs/manual a los recursos.");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer " + archivo, e);
        }
    }

    // ------------------------------------------------------------------
    // Documento
    // ------------------------------------------------------------------

    private record Titulo(int nivel, String id, String texto) {
    }

    private String documento(List<Titulo> titulos, String cuerpo) {

        StringBuilder html = new StringBuilder();

        html.append("<html><head><meta charset=\"UTF-8\"/><title>Manual de usuario - Gestión Comercial</title>")
                .append("<style>").append(estilos()).append("</style>");

        html.append("<bookmarks>");
        boolean abierto = false;
        for (Titulo titulo : titulos) {
            if (titulo.nivel() == 1) {
                if (abierto) {
                    html.append("</bookmark>");
                }
                html.append("<bookmark name=\"").append(escapar(titulo.texto())).append("\" href=\"#")
                        .append(titulo.id()).append("\">");
                abierto = true;
            } else {
                html.append("<bookmark name=\"").append(escapar(titulo.texto())).append("\" href=\"#")
                        .append(titulo.id()).append("\"/>");
            }
        }
        if (abierto) {
            html.append("</bookmark>");
        }
        html.append("</bookmarks></head><body>");

        html.append("<div class=\"portada\">")
                .append("<p class=\"portada-sistema\">Gestión Comercial</p>")
                .append("<p class=\"portada-titulo\">Manual de usuario</p>");
        if (!version.isBlank()) {
            html.append("<p class=\"portada-version\">Versión ").append(escapar(version)).append("</p>");
        }
        html.append("<p class=\"portada-fecha\">")
                .append(fecha.format(DateTimeFormatter.ofPattern("MMMM 'de' yyyy", Locale.forLanguageTag("es-AR"))))
                .append("</p><p class=\"portada-empresa\">SRG Soft</p></div>");

        html.append("<div class=\"indice\"><h1 class=\"titulo-indice\">Contenido</h1>");
        for (Titulo titulo : titulos) {
            html.append("<p class=\"indice-").append(titulo.nivel()).append("\"><a href=\"#").append(titulo.id())
                    .append("\">").append(escapar(titulo.texto())).append("</a></p>");
        }
        html.append("</div>");

        html.append(cuerpo).append("</body></html>");

        return html.toString();
    }

    private static String estilos() {
        return """
                @page {
                    size: A4;
                    margin: 22mm 18mm 20mm 18mm;
                    @bottom-left { content: "Gestión Comercial - Manual de usuario"; font-family: 'Segoe UI', sans-serif; font-size: 8pt; color: #888888; }
                    @bottom-right { content: "Página " counter(page); font-family: 'Segoe UI', sans-serif; font-size: 8pt; color: #888888; }
                }
                @page :first { @bottom-left { content: none; } @bottom-right { content: none; } }
                body { font-family: 'Segoe UI', sans-serif; font-size: 10.5pt; line-height: 1.45; color: #222222; }
                .portada { page-break-after: always; padding-top: 70mm; text-align: center; }
                .portada-sistema { font-size: 16pt; color: #1f5f99; margin: 0; }
                .portada-titulo { font-size: 32pt; font-weight: bold; margin: 4mm 0 12mm 0; }
                .portada-version, .portada-fecha { font-size: 12pt; color: #555555; margin: 1mm 0; }
                .portada-empresa { font-size: 11pt; color: #888888; margin-top: 60mm; }
                .indice { page-break-after: always; }
                .titulo-indice { border: none; }
                .indice p { margin: 1.2mm 0; }
                .indice a { color: #222222; text-decoration: none; }
                .indice a::after { content: leader('.') target-counter(attr(href), page); }
                .indice-1 { font-weight: bold; margin-top: 3mm !important; }
                .indice-2 { padding-left: 6mm; font-size: 9.5pt; }
                h1 { font-size: 20pt; color: #1f5f99; border-bottom: 1.5pt solid #1f5f99; padding-bottom: 2mm; margin: 0 0 5mm 0; }
                h1.capitulo { page-break-before: always; }
                h2 { font-size: 14pt; color: #1f5f99; margin: 7mm 0 2mm 0; page-break-after: avoid; }
                h3 { font-size: 11.5pt; margin: 5mm 0 1.5mm 0; page-break-after: avoid; }
                p { margin: 1.5mm 0 2.5mm 0; }
                ul, ol { margin: 1mm 0 2.5mm 0; padding-left: 7mm; }
                li { margin: 0.8mm 0; }
                a { color: #1f5f99; }
                code { font-family: Consolas, monospace; font-size: 9.5pt; background-color: #f1f1f1; padding: 0 1mm; }
                blockquote { margin: 3mm 0; padding: 2mm 4mm; border-left: 3pt solid #e0a800; background-color: #fff8e1; }
                blockquote p { margin: 1mm 0; }
                table { border-collapse: collapse; width: 100%; margin: 2mm 0 4mm 0; font-size: 9.5pt; page-break-inside: auto; }
                tr { page-break-inside: avoid; }
                th { background-color: #e8eef5; text-align: left; }
                th, td { border: 0.6pt solid #b8c4d0; padding: 1.2mm 2mm; vertical-align: top; }
                img { display: block; margin: 3mm auto; border: 0.6pt solid #b8c4d0; page-break-inside: avoid; }
                .captura-pendiente { display: block; color: #8a6d00; background-color: #fff8e1; border: 0.6pt dashed #e0a800; padding: 3mm; font-size: 9pt; }
                """;
    }

    /** Segoe UI y Consolas de Windows (con acentos y cualquier símbolo); sin ellas, las fuentes estándar del PDF. */
    private static void registrarFuentes(PdfRendererBuilder builder) {
        registrar(builder, "segoeui.ttf", "Segoe UI", 400, FontStyle.NORMAL);
        registrar(builder, "segoeuib.ttf", "Segoe UI", 700, FontStyle.NORMAL);
        registrar(builder, "segoeuii.ttf", "Segoe UI", 400, FontStyle.ITALIC);
        registrar(builder, "segoeuiz.ttf", "Segoe UI", 700, FontStyle.ITALIC);
        registrar(builder, "consola.ttf", "Consolas", 400, FontStyle.NORMAL);
    }

    private static void registrar(PdfRendererBuilder builder, String archivo, String familia, int peso, FontStyle estilo) {
        File fuente = FUENTES_WINDOWS.resolve(archivo).toFile();
        if (fuente.isFile()) {
            builder.useFont(fuente, familia, peso, estilo, true);
        }
    }

    private static String escapar(String texto) {
        return texto.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
