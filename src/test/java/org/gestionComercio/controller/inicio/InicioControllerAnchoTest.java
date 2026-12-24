package org.gestionComercio.controller.inicio;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InicioControllerAnchoTest {

    @Test
    @DisplayName("en pantalla completa las cinco tarjetas entran en una fila")
    void pantallaCompleta() {
        // 1920 de ancho, menos el menú lateral y los márgenes.
        assertEquals(5, InicioController.columnas(1650, 5));
    }

    @Test
    @DisplayName("en una ventana más chica bajan a la fila siguiente, con al menos el ancho mínimo")
    void ventanaChica() {
        int columnas = InicioController.columnas(1010, 5);
        assertEquals(3, columnas);
        assertTrue(InicioController.anchoTarjeta(1010, columnas) >= InicioController.ANCHO_MINIMO_TARJETA);
    }

    @Test
    @DisplayName("nunca más columnas que tarjetas visibles, ni menos de una")
    void limites() {
        assertEquals(2, InicioController.columnas(1650, 2));
        assertEquals(1, InicioController.columnas(100, 5));
    }

    @Test
    @DisplayName("las tarjetas de una fila más sus separaciones no se pasan del ancho (no saltan de fila)")
    void noSePasaDelAncho() {
        for (double ancho = 300; ancho <= 2000; ancho += 7.3) {
            int columnas = InicioController.columnas(ancho, 5);
            double total = InicioController.anchoTarjeta(ancho, columnas) * columnas + 12 * (columnas - 1);
            assertTrue(total <= ancho, "se pasa con ancho " + ancho);
        }
    }
}
