package org.gestionComercio.controller.venta;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.util.Duration;
import lombok.extern.slf4j.Slf4j;
import org.gestionComercio.dto.producto.ProductoDto;
import org.gestionComercio.view.component.SeleccionProductoDialog;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Lista de productos que aparece debajo del buscador del punto de venta
 * mientras se escribe. Se maneja sin soltar el buscador: flechas para
 * moverse, Enter para agregar el marcado y Escape para cerrarla; también con
 * un clic.
 *
 * <p>Consulta la base después de una pausa al escribir, así el lector de
 * código de barras (que escribe el código entero y Enter de una vez) no
 * dispara consultas, y lo hace fuera del hilo de la interfaz para no trabar
 * la escritura. Una respuesta que llega cuando el texto ya cambió se descarta.
 */
@Slf4j
class SugerenciasProducto {

    /** Letras a partir de las que se sugiere. */
    static final int MINIMO_LETRAS = 2;

    /** Cuántos productos se sugieren como máximo. */
    static final int MAXIMO = 12;

    private static final Duration PAUSA = Duration.millis(250);

    private static final double ALTO_FILA = 32;

    private final TextField campo;
    private final ListView<ProductoDto> lista;
    private final Function<String, List<ProductoDto>> buscar;
    private final Function<ProductoDto, BigDecimal> precioDe;
    private final Consumer<ProductoDto> alElegir;

    private final PauseTransition pausa = new PauseTransition(PAUSA);

    private final ExecutorService hilo = Executors.newSingleThreadExecutor(tarea -> {
        Thread thread = new Thread(tarea, "sugerencias-producto");
        thread.setDaemon(true);
        return thread;
    });

    /** Se incrementa con cada consulta y al ocultar: invalida las respuestas viejas. */
    private long consulta;

    /**
     * @param buscar   consulta los productos para un texto (corre fuera del hilo de la interfaz)
     * @param precioDe el precio que se muestra de cada producto
     * @param alElegir recibe el producto elegido, en el hilo de la interfaz
     */
    SugerenciasProducto(TextField campo, ListView<ProductoDto> lista,
                        Function<String, List<ProductoDto>> buscar,
                        Function<ProductoDto, BigDecimal> precioDe, Consumer<ProductoDto> alElegir) {
        this.campo = campo;
        this.lista = lista;
        this.buscar = buscar;
        this.precioDe = precioDe;
        this.alElegir = alElegir;
        instalar();
    }

    /** @return true si con este texto conviene sugerir (al menos {@value #MINIMO_LETRAS} caracteres). */
    static boolean debeSugerir(String texto) {
        return texto != null && texto.trim().length() >= MINIMO_LETRAS;
    }

    boolean visible() {
        return lista.isVisible();
    }

    /**
     * Agrega el producto marcado en la lista, si hay uno (Enter en el buscador).
     *
     * @return true si había uno marcado y se eligió
     */
    boolean elegirMarcado() {

        ProductoDto marcado = visible() ? lista.getSelectionModel().getSelectedItem() : null;

        ocultar();

        if (marcado == null) {
            return false;
        }

        alElegir.accept(marcado);
        return true;
    }

    /** Cierra la lista y descarta la consulta en curso. */
    void ocultar() {
        pausa.stop();
        consulta++;
        lista.setVisible(false);
        lista.getItems().clear();
    }

    // ------------------------------------------------------------------
    // Instalación
    // ------------------------------------------------------------------

    private void instalar() {

        lista.setVisible(false);
        lista.setFocusTraversable(false);
        lista.setPlaceholder(new Label(""));
        lista.prefWidthProperty().bind(campo.widthProperty());
        lista.setMaxWidth(Region.USE_PREF_SIZE);
        lista.setMaxHeight(Region.USE_PREF_SIZE);
        lista.setFixedCellSize(ALTO_FILA);
        lista.setCellFactory(l -> new Celda());

        // La lista ocupa lugar sólo mientras se ve: si no, taparía los clics a la tabla.
        lista.managedProperty().bind(lista.visibleProperty());
        lista.mouseTransparentProperty().bind(lista.visibleProperty().not());

        pausa.setOnFinished(e -> consultar(campo.getText()));

        campo.textProperty().addListener((obs, anterior, texto) -> {
            if (debeSugerir(texto)) {
                pausa.playFromStart();
            } else {
                ocultar();
            }
        });

        campo.addEventFilter(KeyEvent.KEY_PRESSED, this::tecla);

        // Al salir del buscador se cierra (un clic en la lista no le quita el foco).
        campo.focusedProperty().addListener((obs, antes, enfocado) -> {
            if (!enfocado) {
                Platform.runLater(this::ocultar);
            }
        });
    }

    private void tecla(KeyEvent e) {

        if (!visible()) {
            return;
        }

        int marcada = lista.getSelectionModel().getSelectedIndex();
        int ultima = lista.getItems().size() - 1;

        switch (e.getCode()) {
            case DOWN -> marcar(Math.min(marcada + 1, ultima));
            case UP -> {
                if (marcada <= 0) {
                    lista.getSelectionModel().clearSelection();
                } else {
                    marcar(marcada - 1);
                }
            }
            case ESCAPE -> ocultar();
            default -> {
                return;
            }
        }

        e.consume();
    }

    private void marcar(int fila) {
        lista.getSelectionModel().select(fila);
        lista.scrollTo(fila);
    }

    // ------------------------------------------------------------------
    // Consulta
    // ------------------------------------------------------------------

    private void consultar(String texto) {

        if (!debeSugerir(texto)) {
            return;
        }

        long numero = ++consulta;
        String buscado = texto.trim();

        hilo.submit(() -> {

            List<ProductoDto> productos;

            try {
                productos = buscar.apply(buscado);
            } catch (RuntimeException ex) {
                // Una sugerencia que falla no debe molestar: Enter sigue buscando como siempre.
                log.warn("No se pudieron buscar sugerencias para \"{}\"", buscado, ex);
                productos = List.of();
            }

            List<ProductoDto> resultado = productos;
            Platform.runLater(() -> mostrar(numero, buscado, resultado));
        });
    }

    private void mostrar(long numero, String buscado, List<ProductoDto> productos) {

        // Llegó tarde: el texto cambió, se ocultó o hay una consulta más nueva.
        if (numero != consulta || !Objects.equals(buscado, campo.getText() == null ? null : campo.getText().trim())) {
            return;
        }

        if (productos.isEmpty()) {
            lista.setVisible(false);
            lista.getItems().clear();
            return;
        }

        lista.getItems().setAll(productos);
        lista.getSelectionModel().clearSelection();
        lista.scrollTo(0);
        lista.setPrefHeight(Math.min(productos.size(), 8) * ALTO_FILA + 6);
        lista.setVisible(true);
    }

    // ------------------------------------------------------------------
    // Celda
    // ------------------------------------------------------------------

    /** Nombre a la izquierda; código, disponible y precio a la derecha. */
    private class Celda extends ListCell<ProductoDto> {

        private final Label nombre = new Label();
        private final Label detalle = new Label();
        private final Label precio = new Label();
        private final HBox fila = new HBox(12, nombre, detalle, precio);

        Celda() {
            HBox.setHgrow(nombre, Priority.ALWAYS);
            nombre.setMaxWidth(Double.MAX_VALUE);
            nombre.setMinWidth(0);
            // La celda no impone su ancho: el nombre se recorta y no aparece barra horizontal.
            setPrefWidth(0);
            detalle.getStyleClass().add("sugerencia-detalle");
            precio.getStyleClass().add("sugerencia-precio");
            precio.setMinWidth(USE_PREF_SIZE);
            detalle.setMinWidth(USE_PREF_SIZE);
            fila.setAlignment(Pos.CENTER_LEFT);

            setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY && !isEmpty()) {
                    ProductoDto elegido = getItem();
                    ocultar();
                    campo.requestFocus();
                    alElegir.accept(elegido);
                }
            });
        }

        @Override
        protected void updateItem(ProductoDto producto, boolean vacia) {

            super.updateItem(producto, vacia);

            if (vacia || producto == null) {
                setGraphic(null);
                return;
            }

            nombre.setText(producto.getNombre());
            detalle.setText(detalle(producto));
            precio.setText(VentaFormato.precioUnitario(precioDe.apply(producto), producto.getUnidadMedida()));
            setGraphic(fila);
        }
    }

    /** "BEB-001 · Disp. 34 (unidad)": código y stock disponible. */
    static String detalle(ProductoDto producto) {

        String disponible = Boolean.TRUE.equals(producto.getManejaStock())
                ? "Disp. " + SeleccionProductoDialog.disponible(producto)
                : "Sin control de stock";

        return producto.getCodigo() == null || producto.getCodigo().isBlank()
                ? disponible
                : producto.getCodigo() + " · " + disponible;
    }
}
