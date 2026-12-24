package org.gestionComercio.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DashboardControllerTest {

    @Test
    @DisplayName("las iniciales del botón de perfil son la primera letra del nombre y del apellido")
    void iniciales() {
        assertEquals("AS", DashboardController.iniciales("Administrador", "Sistema"));
        assertEquals("CC", DashboardController.iniciales(" cajero", "cajero "));
        assertEquals("Á", DashboardController.iniciales("ángela", null));
        assertEquals("", DashboardController.iniciales("", "  "));
    }
}
