package org.gestionComercio.controller;

import org.gestionComercio.enums.NavigationType;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.navigation.PestanaConfiguracion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class DashboardControllerTest {

    @Test
    @DisplayName("las iniciales del botón de perfil son la primera letra del nombre y del apellido")
    void iniciales() {
        assertEquals("AS", DashboardController.iniciales("Administrador", "Sistema"));
        assertEquals("CC", DashboardController.iniciales(" cajero", "cajero "));
        assertEquals("Á", DashboardController.iniciales("ángela", null));
        assertEquals("", DashboardController.iniciales("", "  "));
    }

    @Test
    @DisplayName("los formularios resaltan la sección de su listado en el menú")
    void seccionDeFormularios() {
        assertEquals(AppView.PRODUCTO_LIST, DashboardController.seccionDe(AppView.PRODUCTO_FORM));
        assertEquals(AppView.CLIENTE_LIST, DashboardController.seccionDe(AppView.CLIENTE_FORM));
        assertEquals(AppView.COMPRA_LIST, DashboardController.seccionDe(AppView.COMPRA_FORM));
        assertEquals(AppView.CAJA, DashboardController.seccionDe(AppView.CAJA_HISTORIAL));
        assertEquals(AppView.PUNTO_VENTA, DashboardController.seccionDe(AppView.VENTA_LIST));
        assertEquals(AppView.PUNTO_VENTA, DashboardController.seccionDe(AppView.COBROS_QR));
        assertEquals(AppView.INICIO, DashboardController.seccionDe(AppView.INICIO));
    }

    @Test
    @DisplayName("Mi perfil y Cambiar contraseña no resaltan ninguna sección")
    void seccionDePerfil() {
        assertNull(DashboardController.seccionDe(AppView.MI_PERFIL));
        assertNull(DashboardController.seccionDe(AppView.CAMBIAR_PASSWORD));
        assertNull(DashboardController.seccionDe(null));
    }

    @Test
    @DisplayName("toda pantalla de contenido tiene su sección en el menú (las de Configuración llegan como CONFIGURACION)")
    void todaPantallaTieneSeccion() {
        Set<AppView> sinSeccion = Set.of(AppView.MI_PERFIL, AppView.CAMBIAR_PASSWORD);

        for (AppView vista : AppView.values()) {
            if (vista.getNavigationType() == NavigationType.CONTENT
                    && !sinSeccion.contains(vista)
                    && PestanaConfiguracion.de(vista).isEmpty()) {
                assertNotNull(DashboardController.seccionDe(vista),
                        vista + " no tiene sección en el menú lateral (DashboardController.seccionDe)");
            }
        }
    }
}
