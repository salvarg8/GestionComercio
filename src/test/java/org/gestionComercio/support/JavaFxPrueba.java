package org.gestionComercio.support;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.util.Callback;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Carga vistas FXML reales en tests, en el hilo de JavaFX, con controladores armados a mano. */
public final class JavaFxPrueba {

    private JavaFxPrueba() {
    }

    /** Una vista cargada: la raíz, el controlador y los nodos por fx:id. */
    public record Vista<C>(Parent raiz, C controlador, Map<String, Object> namespace) {

        @SuppressWarnings("unchecked")
        public <T> T nodo(String fxId) {
            Object nodo = namespace.get(fxId);
            if (nodo == null) {
                throw new IllegalArgumentException("No hay un nodo con fx:id " + fxId);
            }
            return (T) nodo;
        }
    }

    public static void iniciar() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException ex) {
            // Ya iniciado por otro test.
        }
    }

    public static <C> Vista<C> cargar(String fxml, Callback<Class<?>, Object> controlador) throws Exception {
        return enFx(() -> {
            FXMLLoader loader = new FXMLLoader(JavaFxPrueba.class.getResource(fxml));
            loader.setControllerFactory(controlador);
            Parent raiz = loader.load();
            return new Vista<>(raiz, loader.getController(), loader.getNamespace());
        });
    }

    /** Ejecuta en el hilo de JavaFX y espera el resultado. */
    public static <T> T enFx(Callable<T> accion) throws Exception {

        CompletableFuture<T> resultado = new CompletableFuture<>();

        Platform.runLater(() -> {
            try {
                resultado.complete(accion.call());
            } catch (Exception | AssertionError ex) {
                resultado.completeExceptionally(ex);
            }
        });

        return resultado.get(30, TimeUnit.SECONDS);
    }

    /** Ejecuta en el hilo de JavaFX y espera a que termine. */
    public static void enFx(Runnable accion) throws Exception {
        enFx(() -> {
            accion.run();
            return null;
        });
    }

    /** Botones visibles con ese texto. */
    public static List<Button> botones(Parent raiz, String texto) {
        List<Button> encontrados = new ArrayList<>();
        recorrer(raiz, nodo -> {
            if (nodo instanceof Button b && texto.equals(b.getText()) && b.isVisible()) {
                encontrados.add(b);
            }
        });
        return encontrados;
    }

    public static void recorrer(Node nodo, Consumer<Node> accion) {
        accion.accept(nodo);
        if (nodo instanceof ScrollPane scroll && scroll.getContent() != null) {
            recorrer(scroll.getContent(), accion);
        }
        if (nodo instanceof Parent padre) {
            for (Node hijo : padre.getChildrenUnmodifiable()) {
                recorrer(hijo, accion);
            }
        }
    }
}
