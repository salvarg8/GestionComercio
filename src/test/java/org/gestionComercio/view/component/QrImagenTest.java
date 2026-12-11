package org.gestionComercio.view.component;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.LuminanceSource;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class QrImagenTest {

    private static final String QR_DATA = "00020101021243650016COM.MERCADOLIBRE02013063638f1192a-5fd7-4d4e-9a3c"
            + "-4b2a1e3f5c6d5204970053030325802AR5909Comercio6004CABA62070503***6304A1B2";

    @Test
    @DisplayName("la matriz del QR se puede leer y devuelve el mismo contenido, con margen blanco")
    void matrizLegible() throws Exception {
        BitMatrix matriz = QrImagen.matriz(QR_DATA);

        assertThat(matriz.getWidth()).isEqualTo(matriz.getHeight());
        for (int i = 0; i < QrImagen.MARGEN; i++) {
            assertThat(matriz.get(i, i)).isFalse();
        }

        int lado = matriz.getWidth();
        int escala = 4;
        int[] pixeles = new int[lado * escala * lado * escala];
        for (int y = 0; y < lado * escala; y++) {
            for (int x = 0; x < lado * escala; x++) {
                pixeles[y * lado * escala + x] = matriz.get(x / escala, y / escala) ? 0xFF000000 : 0xFFFFFFFF;
            }
        }

        LuminanceSource fuente = new RGBLuminanceSource(lado * escala, lado * escala, pixeles);
        String leido = new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(fuente))).getText();

        assertThat(leido).isEqualTo(QR_DATA);
    }

    @Test
    @DisplayName("sin contenido no se genera el QR")
    void sinContenido() {
        assertThatThrownBy(() -> QrImagen.matriz(" ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> QrImagen.matriz(null)).isInstanceOf(IllegalArgumentException.class);
    }

}
