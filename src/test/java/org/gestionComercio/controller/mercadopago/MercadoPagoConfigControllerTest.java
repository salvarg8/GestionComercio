package org.gestionComercio.controller.mercadopago;

import javafx.application.HostServices;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import org.gestionComercio.dto.mercadopago.ConfiguracionMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.SucursalMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.SucursalMercadoPagoDto.CajaMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.SucursalesMercadoPagoDto;
import org.gestionComercio.enums.AmbienteMercadoPago;
import org.gestionComercio.enums.OrigenClaveMercadoPago;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.service.ConfiguracionMercadoPagoService;
import org.gestionComercio.service.SucursalesMercadoPagoService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Carga la pantalla de configuración de Mercado Pago con servicios simulados
 * y verifica qué muestra y qué habilita según la configuración.
 */
class MercadoPagoConfigControllerTest {

    @BeforeAll
    static void iniciarJavaFx() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException ex) {
            // Ya iniciado por otro test.
        }
    }

    private static ConfiguracionMercadoPagoDto configuracion(boolean token, OrigenClaveMercadoPago clave) {
        return ConfiguracionMercadoPagoDto.builder()
                .ambiente(AmbienteMercadoPago.PRUEBA)
                .externalPosId("CAJA001")
                .tokenCargado(token)
                .origenClave(clave)
                .build();
    }

    @Test
    @DisplayName("muestra el estado y los seis pasos; el token no se muestra")
    void estado() throws Exception {
        Vista vista = cargar(configuracion(true, OrigenClaveMercadoPago.ESTA_PC));

        assertThat(enFx(() -> ((VBox) vista.namespace.get("contenedorPasos")).getChildren().size())).isEqualTo(6);
        assertThat(enFx(() -> ((Label) vista.namespace.get("lblToken")).getText())).isEqualTo("Cargado (no se muestra)");
        assertThat(enFx(() -> ((Label) vista.namespace.get("lblCaja")).getText())).isEqualTo("CAJA001");
        assertThat(enFx(() -> boton(vista.raiz, "Ver sucursales y cajas").isDisabled())).isFalse();
        assertThat(enFx(() -> boton(vista.raiz, "Nueva sucursal…").isDisabled())).isFalse();
    }

    @Test
    @DisplayName("sin token guardado o sin la clave en esta PC no se pueden ver ni crear sucursales")
    void sinTokenOSinClave() throws Exception {
        Vista sinToken = cargar(configuracion(false, OrigenClaveMercadoPago.ESTA_PC));
        assertThat(enFx(() -> boton(sinToken.raiz, "Ver sucursales y cajas").isDisabled())).isTrue();
        assertThat(enFx(() -> boton(sinToken.raiz, "Nueva sucursal…").isDisabled())).isTrue();

        Vista sinClave = cargar(configuracion(true, OrigenClaveMercadoPago.SIN_CONFIGURAR));
        assertThat(enFx(() -> boton(sinClave.raiz, "Ver sucursales y cajas").isDisabled())).isTrue();
    }

    @Test
    @DisplayName("lista sucursales y cajas: marca la de esta PC y ofrece usar las demás y abrir su QR")
    void sucursalesYCajas() throws Exception {
        Vista vista = cargar(configuracion(true, OrigenClaveMercadoPago.ESTA_PC));

        SucursalesMercadoPagoDto dto = new SucursalesMercadoPagoDto("COMERCIO", List.of(
                new SucursalMercadoPagoDto("11", "Centro", "SUC001", "Córdoba 1234, Rosario", List.of(
                        new CajaMercadoPagoDto("1", "Caja 1", "CAJA001", true, "https://qr/1.pdf"),
                        new CajaMercadoPagoDto("2", "Caja 2", "CAJA002", false, null)),
                        "SUC001CAJA3")),
                "SUC002");

        enFx(() -> {
            Method mostrar = MercadoPagoConfigController.class.getDeclaredMethod("mostrarSucursales",
                    SucursalesMercadoPagoDto.class);
            mostrar.setAccessible(true);
            mostrar.invoke(vista.controlador, dto);
            return null;
        });

        List<String> textos = enFx(() -> textos(vista.raiz));
        assertThat(textos).anyMatch(t -> t.contains("Sucursal Centro (SUC001)"));
        assertThat(textos).anyMatch(t -> t.contains("external_id CAJA001") && t.contains("caja de esta PC"));
        assertThat(textos).anyMatch(t -> t.contains("external_id CAJA002") && t.contains("(inactiva)"));
        assertThat(textos).anyMatch(t -> t.contains("1 sucursal, 2 cajas"));

        List<Button> usar = enFx(() -> botones(vista.raiz, "Usar en esta PC"));
        assertThat(usar).hasSize(2);
        assertThat(enFx(() -> usar.get(0).isDisabled())).isTrue();
        assertThat(enFx(() -> usar.get(1).isDisabled())).isFalse();
        assertThat(enFx(() -> botones(vista.raiz, "QR para imprimir"))).hasSize(1);
        assertThat(enFx(() -> botones(vista.raiz, "Nueva caja…"))).hasSize(1);
    }

    // ------------------------------------------------------------------
    // Auxiliares
    // ------------------------------------------------------------------

    private record Vista(Parent raiz, MercadoPagoConfigController controlador, Map<String, Object> namespace) {
    }

    private static Vista cargar(ConfiguracionMercadoPagoDto config) throws Exception {

        ConfiguracionMercadoPagoService configuracion = mock(ConfiguracionMercadoPagoService.class);
        when(configuracion.obtener()).thenReturn(config);
        SucursalesMercadoPagoService sucursales = mock(SucursalesMercadoPagoService.class);
        HostServices hostServices = mock(HostServices.class);

        return enFx(() -> {
            FXMLLoader loader = new FXMLLoader(
                    MercadoPagoConfigControllerTest.class.getResource(AppView.MERCADO_PAGO_CONFIG.getFxml()));
            loader.setControllerFactory(tipo -> new MercadoPagoConfigController(configuracion, sucursales,
                    hostServices));
            Parent raiz = loader.load();
            return new Vista(raiz, loader.getController(), loader.getNamespace());
        });
    }

    private static <T> T enFx(Callable<T> accion) throws Exception {

        CompletableFuture<T> resultado = new CompletableFuture<>();

        Platform.runLater(() -> {
            try {
                resultado.complete(accion.call());
            } catch (Exception ex) {
                resultado.completeExceptionally(ex);
            }
        });

        return resultado.get(30, TimeUnit.SECONDS);
    }

    private static Button boton(Parent raiz, String texto) {
        List<Button> botones = botones(raiz, texto);
        assertThat(botones).as(texto).isNotEmpty();
        return botones.get(0);
    }

    private static List<Button> botones(Parent raiz, String texto) {
        List<Button> encontrados = new ArrayList<>();
        recorrer(raiz, nodo -> {
            if (nodo instanceof Button b && texto.equals(b.getText()) && b.isVisible()) {
                encontrados.add(b);
            }
        });
        return encontrados;
    }

    private static List<String> textos(Parent raiz) {
        List<String> textos = new ArrayList<>();
        recorrer(raiz, nodo -> {
            if (nodo instanceof Label l && l.getText() != null) {
                textos.add(l.getText());
            }
        });
        return textos;
    }

    private static void recorrer(Node nodo, java.util.function.Consumer<Node> accion) {
        accion.accept(nodo);
        if (nodo instanceof javafx.scene.control.ScrollPane scroll && scroll.getContent() != null) {
            recorrer(scroll.getContent(), accion);
        }
        if (nodo instanceof Parent padre) {
            for (Node hijo : padre.getChildrenUnmodifiable()) {
                recorrer(hijo, accion);
            }
        }
    }

}
