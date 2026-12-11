package org.gestionComercio.view.component;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import javafx.scene.image.Image;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;

import java.util.Map;

/**
 * Dibuja un código QR como imagen para mostrarlo en pantalla (por ejemplo,
 * el QR de un cobro de Mercado Pago). Cada módulo ocupa un número entero de
 * píxeles, así el código queda nítido y se puede escanear desde el monitor.
 */
public final class QrImagen {

    /** Margen blanco alrededor del código, en módulos (el estándar pide 4). */
    static final int MARGEN = 4;

    private QrImagen() {
    }

    /**
     * @param texto contenido del QR
     * @param lado  ancho y alto aproximado de la imagen, en píxeles (incluido el margen)
     * @throws IllegalArgumentException si el texto está vacío o no entra en un QR
     */
    public static Image crear(String texto, int lado) {

        BitMatrix matriz = matriz(texto);

        int modulos = matriz.getWidth();
        int pixeles = Math.max(1, lado / modulos);
        int ancho = modulos * pixeles;

        WritableImage imagen = new WritableImage(ancho, ancho);
        PixelWriter pintor = imagen.getPixelWriter();

        for (int fila = 0; fila < modulos; fila++) {
            for (int columna = 0; columna < modulos; columna++) {

                Color color = matriz.get(columna, fila) ? Color.BLACK : Color.WHITE;

                for (int dy = 0; dy < pixeles; dy++) {
                    for (int dx = 0; dx < pixeles; dx++) {
                        pintor.setColor(columna * pixeles + dx, fila * pixeles + dy, color);
                    }
                }
            }
        }

        return imagen;
    }

    /** La matriz del QR, con su margen blanco. */
    static BitMatrix matriz(String texto) {

        if (texto == null || texto.isBlank()) {
            throw new IllegalArgumentException("Falta el contenido del código QR.");
        }

        try {
            return new QRCodeWriter().encode(texto, BarcodeFormat.QR_CODE, 0, 0,
                    Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M,
                            EncodeHintType.MARGIN, MARGEN,
                            EncodeHintType.CHARACTER_SET, "UTF-8"));
        } catch (WriterException e) {
            throw new IllegalArgumentException("No se pudo generar el código QR.", e);
        }
    }

}
