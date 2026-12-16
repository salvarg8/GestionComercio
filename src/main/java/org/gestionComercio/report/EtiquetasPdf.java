package org.gestionComercio.report;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.gestionComercio.dto.etiqueta.FormatoEtiquetaDto;
import org.gestionComercio.etiqueta.CodigoBarras;
import org.gestionComercio.etiqueta.DisenoEtiqueta;
import org.gestionComercio.util.CurrencyUtils;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

import static org.gestionComercio.report.ComprobanteVentaPdf.ancho;
import static org.gestionComercio.report.ComprobanteVentaPdf.limpiar;
import static org.gestionComercio.report.ComprobanteVentaPdf.recortar;

/**
 * PDF de etiquetas de productos: nombre, precio de venta, código de barras y
 * el número legible, con las medidas del formato elegido.
 *
 * <ul>
 *     <li>Rollo térmico: una página por etiqueta, del tamaño de la etiqueta.</li>
 *     <li>Hoja A4: las etiquetas se ubican por filas, de izquierda a derecha,
 *         desde la posición inicial indicada (para aprovechar una hoja ya
 *         empezada) y siguen en hojas nuevas.</li>
 * </ul>
 *
 * <p>Las barras se dibujan como rectángulos vectoriales, nítidos en cualquier
 * impresora. La distribución y la legibilidad salen de {@link DisenoEtiqueta}.
 */
public final class EtiquetasPdf {

    private static final float PUNTOS_POR_MM = (float) DisenoEtiqueta.PUNTOS_POR_MM;

    /** Un texto se achica hasta este porcentaje de su tamaño antes de recortarse con "…". */
    private static final float ACHICAMIENTO_MAXIMO = 0.75f;

    /** Baseline de un renglón, desde su borde superior, en proporción al tamaño de letra. */
    private static final float BASELINE = 0.95f;

    /** Una etiqueta a imprimir. */
    public record Etiqueta(String nombre, BigDecimal precio, CodigoBarras codigo) {

        public Etiqueta {
            Objects.requireNonNull(codigo, "codigo");
        }
    }

    private final FormatoEtiquetaDto formato;
    private final DisenoEtiqueta diseno;

    private final PDFont normal = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private final PDFont negrita = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

    private EtiquetasPdf(FormatoEtiquetaDto formato) {
        this.formato = formato;
        this.diseno = DisenoEtiqueta.de(formato.getAncho().doubleValue(), formato.getAlto().doubleValue(),
                formato.esTermico());
    }

    /**
     * @param formato         formato válido (ver {@code FormatoEtiquetaValidator})
     * @param etiquetas       una por cada etiqueta a imprimir, en orden (repetidas si van varias copias)
     * @param posicionInicial en hoja A4, la primera posición libre de la primera hoja, desde 1
     *                        (por filas); en rollo térmico se ignora
     * @throws IllegalArgumentException si no hay etiquetas, la posición no existe en la hoja o
     *                                  algún código no entra legible en la etiqueta
     */
    public static byte[] generar(FormatoEtiquetaDto formato, List<Etiqueta> etiquetas, int posicionInicial)
            throws IOException {

        Objects.requireNonNull(formato, "formato");

        if (etiquetas == null || etiquetas.isEmpty()) {
            throw new IllegalArgumentException("No hay etiquetas para imprimir.");
        }

        int porPagina = formato.etiquetasPorPagina();
        int inicio = formato.esTermico() ? 1 : posicionInicial;

        if (inicio < 1 || inicio > porPagina) {
            throw new IllegalArgumentException("La posición inicial " + posicionInicial
                    + " no existe en una hoja de " + porPagina + " etiquetas.");
        }

        return new EtiquetasPdf(formato).generar(etiquetas, inicio - 1);
    }

    private byte[] generar(List<Etiqueta> etiquetas, int primeraPosicion) throws IOException {

        for (Etiqueta etiqueta : etiquetas) {
            if (!diseno.legible(etiqueta.codigo())) {
                throw new IllegalArgumentException("El código " + etiqueta.codigo()
                        + " no entra legible en una etiqueta de " + formato.getAncho() + " mm de ancho.");
            }
        }

        try (PDDocument documento = new PDDocument()) {

            documento.getDocumentInformation().setTitle("Etiquetas");

            if (formato.esTermico()) {
                generarRollo(documento, etiquetas);
            } else {
                generarHojas(documento, etiquetas, primeraPosicion);
            }

            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            documento.save(salida);
            return salida.toByteArray();
        }
    }

    private void generarRollo(PDDocument documento, List<Etiqueta> etiquetas) throws IOException {

        float ancho = mm(formato.getAncho());
        float alto = mm(formato.getAlto());

        for (Etiqueta etiqueta : etiquetas) {

            PDPage pagina = new PDPage(new PDRectangle(ancho, alto));
            documento.addPage(pagina);

            try (PDPageContentStream cs = new PDPageContentStream(documento, pagina)) {
                dibujar(cs, etiqueta, 0, alto);
            }
        }
    }

    private void generarHojas(PDDocument documento, List<Etiqueta> etiquetas, int primeraPosicion)
            throws IOException {

        int columnas = formato.getColumnas();
        int porPagina = formato.etiquetasPorPagina();

        float ancho = mm(formato.getAncho());
        float alto = mm(formato.getAlto());
        float pasoHorizontal = ancho + mm(formato.getSeparacionHorizontal());
        float pasoVertical = alto + mm(formato.getSeparacionVertical());
        float izquierda = mm(formato.getMargenIzquierdo());
        float arriba = PDRectangle.A4.getHeight() - mm(formato.getMargenSuperior());

        PDPageContentStream cs = null;

        try {
            int posicion = primeraPosicion;

            for (Etiqueta etiqueta : etiquetas) {

                if (cs == null || posicion == porPagina) {
                    if (cs != null) {
                        cs.close();
                        posicion = 0;
                    }
                    PDPage pagina = new PDPage(PDRectangle.A4);
                    documento.addPage(pagina);
                    cs = new PDPageContentStream(documento, pagina);
                }

                int fila = posicion / columnas;
                int columna = posicion % columnas;

                dibujar(cs, etiqueta, izquierda + columna * pasoHorizontal, arriba - fila * pasoVertical);

                posicion++;
            }
        } finally {
            if (cs != null) {
                cs.close();
            }
        }
    }

    /**
     * @param x      borde izquierdo de la etiqueta
     * @param arriba borde superior de la etiqueta
     */
    private void dibujar(PDPageContentStream cs, Etiqueta etiqueta, float x, float arriba) throws IOException {

        float ancho = mm(formato.getAncho());
        float util = (float) (diseno.anchoUtilMm() * PUNTOS_POR_MM);
        float sobrante = (float) ((diseno.altoUtilMm() - diseno.altoContenidoMm()) * PUNTOS_POR_MM);

        float y = arriba - (float) (DisenoEtiqueta.MARGEN_MM * PUNTOS_POR_MM) - Math.max(0, sobrante) / 2;

        cs.setNonStrokingColor(Color.BLACK);

        y = texto(cs, normal, (float) diseno.tamanioNombre(), etiqueta.nombre(), x, ancho, util, y);
        y = texto(cs, negrita, (float) diseno.tamanioPrecio(), CurrencyUtils.format(etiqueta.precio()),
                x, ancho, util, y);

        y -= (float) (diseno.separacionMm() * PUNTOS_POR_MM);

        float altoBarras = (float) (diseno.altoBarrasMm() * PUNTOS_POR_MM);
        barras(cs, etiqueta.codigo(), x, ancho, y - altoBarras, altoBarras);

        y -= altoBarras + (float) (diseno.separacionMm() * PUNTOS_POR_MM);

        texto(cs, normal, (float) diseno.tamanioNumero(), etiqueta.codigo().getTexto(), x, ancho, util, y);
    }

    /**
     * Escribe un renglón centrado. Si no entra, se achica hasta
     * {@link #ACHICAMIENTO_MAXIMO} y, si aun así no entra, se recorta con "…".
     *
     * @param y borde superior del renglón
     * @return el borde superior del renglón siguiente
     */
    private static float texto(PDPageContentStream cs, PDFont fuente, float tamanio, String texto,
                               float x, float ancho, float util, float y) throws IOException {

        String limpio = limpiar(fuente, texto).strip();
        float tamanioFinal = tamanio;

        while (ancho(fuente, tamanioFinal, limpio) > util && tamanioFinal > tamanio * ACHICAMIENTO_MAXIMO) {
            tamanioFinal = Math.max(tamanio * ACHICAMIENTO_MAXIMO, tamanioFinal - 0.25f);
        }

        String visible = recortar(fuente, tamanioFinal, limpio, util);

        if (!visible.isEmpty()) {
            cs.beginText();
            cs.setFont(fuente, tamanioFinal);
            cs.newLineAtOffset(x + (ancho - ancho(fuente, tamanioFinal, visible)) / 2, y - tamanio * BASELINE);
            cs.showText(visible);
            cs.endText();
        }

        return y - (float) (DisenoEtiqueta.renglonMm(tamanio) * PUNTOS_POR_MM);
    }

    /** Dibuja las barras centradas a lo ancho, juntando los módulos negros contiguos en un solo rectángulo. */
    private void barras(PDPageContentStream cs, CodigoBarras codigo, float x, float ancho, float abajo, float alto)
            throws IOException {

        int modulos = codigo.getAnchoEnModulos();
        float modulo = (float) (diseno.moduloMm(modulos) * PUNTOS_POR_MM);
        float inicio = x + (ancho - modulos * modulo) / 2;

        int i = 0;

        while (i < modulos) {

            if (!codigo.esBarra(i)) {
                i++;
                continue;
            }

            int desde = i;

            while (i < modulos && codigo.esBarra(i)) {
                i++;
            }

            cs.addRect(inicio + desde * modulo, abajo, (i - desde) * modulo, alto);
        }

        cs.fill();
    }

    private static float mm(BigDecimal milimetros) {
        return milimetros.floatValue() * PUNTOS_POR_MM;
    }

}
