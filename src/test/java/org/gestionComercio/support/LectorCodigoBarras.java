package org.gestionComercio.support;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.NotFoundException;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Lee códigos de barras de imágenes y PDF como lo haría un lector, para verificar las etiquetas. */
public final class LectorCodigoBarras {

    /** Resolución de las impresoras térmicas de etiquetas más comunes. */
    public static final float DPI_TERMICA = 203;

    private LectorCodigoBarras() {
    }

    /**
     * @return el texto del código de barras de la imagen
     * @throws NotFoundException si no hay un código legible
     */
    public static String leer(BufferedImage imagen) throws NotFoundException {

        int ancho = imagen.getWidth();
        int alto = imagen.getHeight();
        int[] pixeles = imagen.getRGB(0, 0, ancho, alto, null, 0, ancho);

        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(ancho, alto, pixeles)));

        return new MultiFormatReader().decode(bitmap, Map.of(
                DecodeHintType.TRY_HARDER, Boolean.TRUE,
                DecodeHintType.POSSIBLE_FORMATS, List.of(BarcodeFormat.EAN_13, BarcodeFormat.EAN_8,
                        BarcodeFormat.UPC_A, BarcodeFormat.CODE_128))).getText();
    }

    /** Lee el código de una página del PDF impresa a la resolución indicada. */
    public static String leer(byte[] pdf, int pagina, float dpi) throws IOException, NotFoundException {
        try (PDDocument documento = Loader.loadPDF(pdf)) {
            return leer(new PDFRenderer(documento).renderImageWithDPI(pagina, dpi, ImageType.RGB));
        }
    }
}
