package org.gestionComercio.report;

import com.google.zxing.NotFoundException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.gestionComercio.dto.etiqueta.FormatoEtiquetaDto;
import org.gestionComercio.enums.TipoEtiqueta;
import org.gestionComercio.etiqueta.CodigoBarras;
import org.gestionComercio.support.LectorCodigoBarras;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.gestionComercio.support.LectorCodigoBarras.leer;

class EtiquetasPdfTest {

    private static final float PUNTOS_POR_MM = 72f / 25.4f;

    private static FormatoEtiquetaDto rollo(String ancho, String alto) {
        return FormatoEtiquetaDto.builder()
                .nombre("Rollo").tipo(TipoEtiqueta.ROLLO_TERMICO)
                .ancho(new BigDecimal(ancho)).alto(new BigDecimal(alto))
                .filas(1).columnas(1)
                .margenSuperior(BigDecimal.ZERO).margenIzquierdo(BigDecimal.ZERO)
                .separacionHorizontal(BigDecimal.ZERO).separacionVertical(BigDecimal.ZERO)
                .build();
    }

    /** Hoja A4 de 24 etiquetas de 70 x 37 mm (3 columnas, 8 filas). */
    private static FormatoEtiquetaDto hoja24() {
        return FormatoEtiquetaDto.builder()
                .nombre("A4 24").tipo(TipoEtiqueta.HOJA_A4)
                .ancho(new BigDecimal("70")).alto(new BigDecimal("37"))
                .filas(8).columnas(3)
                .margenSuperior(new BigDecimal("0.5")).margenIzquierdo(BigDecimal.ZERO)
                .separacionHorizontal(BigDecimal.ZERO).separacionVertical(BigDecimal.ZERO)
                .build();
    }

    /** Hoja A4 de 65 etiquetas de 38,1 x 21,2 mm, la más chica de las predefinidas. */
    private static FormatoEtiquetaDto hoja65() {
        return FormatoEtiquetaDto.builder()
                .nombre("A4 65").tipo(TipoEtiqueta.HOJA_A4)
                .ancho(new BigDecimal("38.1")).alto(new BigDecimal("21.2"))
                .filas(13).columnas(5)
                .margenSuperior(new BigDecimal("10.7")).margenIzquierdo(new BigDecimal("4.7"))
                .separacionHorizontal(new BigDecimal("2.5")).separacionVertical(BigDecimal.ZERO)
                .build();
    }

    private static EtiquetasPdf.Etiqueta etiqueta(String nombre, String precio, String codigo) {
        return new EtiquetasPdf.Etiqueta(nombre, new BigDecimal(precio), CodigoBarras.de(codigo).orElseThrow());
    }

    // ------------------------------------------------------------------
    // Rollo térmico
    // ------------------------------------------------------------------

    @Test
    @DisplayName("rollo: una página por etiqueta, del tamaño de la etiqueta, con nombre, precio y número")
    void rollo() throws IOException {
        byte[] pdf = EtiquetasPdf.generar(rollo("50", "25"), List.of(
                etiqueta("Yerba Mate Suave 1 kg", "3450.5", "7790895000782"),
                etiqueta("Galletitas de agua", "899", "2000000000015")), 1);

        try (PDDocument documento = Loader.loadPDF(pdf)) {
            assertThat(documento.getNumberOfPages()).isEqualTo(2);

            PDRectangle tamanio = documento.getPage(0).getMediaBox();
            assertThat(tamanio.getWidth()).isCloseTo(50 * PUNTOS_POR_MM, within(0.01f));
            assertThat(tamanio.getHeight()).isCloseTo(25 * PUNTOS_POR_MM, within(0.01f));

            // El formato de moneda separa el signo con un espacio no separable.
            String texto = new PDFTextStripper().getText(documento).replace(' ', ' ');
            assertThat(texto)
                    .contains("Yerba Mate Suave 1 kg").contains("$ 3.450,50").contains("7790895000782")
                    .contains("Galletitas de agua").contains("$ 899,00").contains("2000000000015");
        }
    }

    @Test
    @DisplayName("cambiar las medidas del formato cambia el PDF")
    void medidasDelFormato() throws IOException {
        List<EtiquetasPdf.Etiqueta> etiquetas = List.of(etiqueta("Producto", "100", "7790895000782"));

        try (PDDocument documento = Loader.loadPDF(EtiquetasPdf.generar(rollo("60", "40"), etiquetas, 1))) {
            PDRectangle tamanio = documento.getPage(0).getMediaBox();
            assertThat(tamanio.getWidth()).isCloseTo(60 * PUNTOS_POR_MM, within(0.01f));
            assertThat(tamanio.getHeight()).isCloseTo(40 * PUNTOS_POR_MM, within(0.01f));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"7790895000782", "2000000000015", "96385074", "036000291452", "P-0001", "ART15B"})
    @DisplayName("rollo: el código impreso se lee con un lector a la resolución de una impresora térmica")
    void codigoLegibleEnRollo(String codigo) throws Exception {
        byte[] pdf = EtiquetasPdf.generar(rollo("50", "25"), List.of(etiqueta("Producto", "100", codigo)), 1);

        try (PDDocument documento = Loader.loadPDF(pdf)) {
            BufferedImage imagen = new PDFRenderer(documento)
                    .renderImageWithDPI(0, LectorCodigoBarras.DPI_TERMICA, ImageType.RGB);
            assertThat(leer(imagen)).isEqualTo(codigo);
        }
    }

    @Test
    @DisplayName("un nombre largo se recorta sin salirse de la etiqueta")
    void nombreLargo() throws IOException {
        byte[] pdf = EtiquetasPdf.generar(rollo("50", "25"), List.of(etiqueta(
                "Aceite de girasol alto oleico con vitaminas A y E, botella de 1,5 litros", "4999.99",
                "7790895000782")), 1);

        try (PDDocument documento = Loader.loadPDF(pdf)) {
            assertThat(new PDFTextStripper().getText(documento)).contains("Aceite de girasol").contains("…")
                    .doesNotContain("1,5 litros");
        }
    }

    // ------------------------------------------------------------------
    // Hoja A4
    // ------------------------------------------------------------------

    @Test
    @DisplayName("hoja A4: empieza en la posición indicada y sigue en hojas nuevas")
    void hojaDesdePosicion() throws IOException {
        // Desde la posición 5: 20 en la primera hoja y 5 en la segunda.
        List<EtiquetasPdf.Etiqueta> etiquetas = Collections.nCopies(25, etiqueta("Producto", "100", "7790895000782"));

        try (PDDocument documento = Loader.loadPDF(EtiquetasPdf.generar(hoja24(), etiquetas, 5))) {
            assertThat(documento.getNumberOfPages()).isEqualTo(2);
            assertThat(documento.getPage(0).getMediaBox().getWidth()).isCloseTo(PDRectangle.A4.getWidth(),
                    within(0.01f));

            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setStartPage(1);
            stripper.setEndPage(1);
            assertThat(contar(stripper.getText(documento), "7790895000782")).isEqualTo(20);
            stripper.setStartPage(2);
            stripper.setEndPage(2);
            assertThat(contar(stripper.getText(documento), "7790895000782")).isEqualTo(5);
        }
    }

    @Test
    @DisplayName("hoja A4: cada etiqueta está en su lugar y su código se lee")
    void hojaCodigosLegibles() throws Exception {
        FormatoEtiquetaDto formato = hoja65();
        List<EtiquetasPdf.Etiqueta> etiquetas = List.of(
                etiqueta("Primero", "10", "7790895000782"),
                etiqueta("Segundo", "20", "2000000000015"),
                etiqueta("Tercero", "30", "P-0001"));

        // Desde la posición 4: fila 1, columnas 4 y 5; después fila 2, columna 1.
        try (PDDocument documento = Loader.loadPDF(EtiquetasPdf.generar(formato, etiquetas, 4))) {

            float dpi = 300;
            BufferedImage pagina = new PDFRenderer(documento).renderImageWithDPI(0, dpi, ImageType.RGB);

            assertThat(leer(recortar(pagina, formato, 3, dpi))).isEqualTo("7790895000782");
            assertThat(leer(recortar(pagina, formato, 4, dpi))).isEqualTo("2000000000015");
            assertThat(leer(recortar(pagina, formato, 5, dpi))).isEqualTo("P-0001");
            assertThatThrownBy(() -> leer(recortar(pagina, formato, 0, dpi)))
                    .as("la posición 1 queda libre").isInstanceOf(NotFoundException.class);
        }
    }

    @Test
    @DisplayName("una posición inicial que no existe en la hoja o un pedido vacío se rechazan")
    void pedidosInvalidos() {
        List<EtiquetasPdf.Etiqueta> una = List.of(etiqueta("Producto", "100", "7790895000782"));

        assertThatThrownBy(() -> EtiquetasPdf.generar(hoja24(), una, 25)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EtiquetasPdf.generar(hoja24(), una, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EtiquetasPdf.generar(hoja24(), List.of(), 1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("un código que no entra legible en la etiqueta se rechaza")
    void codigoQueNoEntra() {
        List<EtiquetasPdf.Etiqueta> larga = List.of(etiqueta("Producto", "100", "ARTICULO-LARGO-00000001"));

        assertThatThrownBy(() -> EtiquetasPdf.generar(rollo("40", "30"), larga, 1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no entra legible");
    }

    // ------------------------------------------------------------------
    // Auxiliares
    // ------------------------------------------------------------------

    /** La etiqueta de la posición indicada (desde 0, por filas) de una página renderizada. */
    private static BufferedImage recortar(BufferedImage pagina, FormatoEtiquetaDto formato, int posicion, float dpi) {
        float pixelesPorMm = dpi / 25.4f;
        int fila = posicion / formato.getColumnas();
        int columna = posicion % formato.getColumnas();

        float x = formato.getMargenIzquierdo().floatValue()
                + columna * (formato.getAncho().floatValue() + formato.getSeparacionHorizontal().floatValue());
        float y = formato.getMargenSuperior().floatValue()
                + fila * (formato.getAlto().floatValue() + formato.getSeparacionVertical().floatValue());

        return pagina.getSubimage(Math.round(x * pixelesPorMm), Math.round(y * pixelesPorMm),
                Math.round(formato.getAncho().floatValue() * pixelesPorMm),
                Math.round(formato.getAlto().floatValue() * pixelesPorMm));
    }

    private static int contar(String texto, String buscado) {
        int cantidad = 0;
        for (int i = texto.indexOf(buscado); i >= 0; i = texto.indexOf(buscado, i + 1)) {
            cantidad++;
        }
        return cantidad;
    }
}
