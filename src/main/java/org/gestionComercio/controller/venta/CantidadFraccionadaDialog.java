package org.gestionComercio.controller.venta;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.HPos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.gestionComercio.controller.venta.CarritoVenta.CantidadLeida;
import org.gestionComercio.dto.producto.ProductoDto;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.util.dialog.Dialogs;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Pide cuánto se vende de un producto por peso, volumen o largo (kilo, litro,
 * metro) al agregarlo al carrito sin haber indicado la cantidad. Acepta la
 * cantidad en la unidad del producto ("0,250") o con unidad ("250 g") y
 * muestra el subtotal mientras se escribe.
 */
class CantidadFraccionadaDialog {

    private final ProductoDto producto;
    private final BigDecimal precio;

    private final TextField txtCantidad = new TextField();
    private final Label lblSubtotal = new Label("—");
    private final Label lblError = new Label();

    private BigDecimal cantidad;

    /** @param precio el que se le cobra al cliente */
    CantidadFraccionadaDialog(ProductoDto producto, BigDecimal precio) {
        this.producto = producto;
        this.precio = precio;
    }

    /**
     * Muestra la ventana y espera a que se cierre.
     *
     * @return la cantidad en la unidad del producto, o vacío si se canceló
     */
    Optional<BigDecimal> mostrar() {

        ButtonType agregar = new ButtonType("Agregar", ButtonData.OK_DONE);

        Alert alert = Dialogs.crear(Dialogs.Tipo.CONFIRMACION, "¿Cuánto se vende?",
                formulario(), Dialogs.CANCELAR, agregar);

        Button botonAgregar = (Button) alert.getDialogPane().lookupButton(agregar);

        txtCantidad.textProperty().addListener((obs, o, n) -> botonAgregar.setDisable(!actualizar(false)));
        botonAgregar.setDisable(true);

        // Enter con un error a la vista no cierra la ventana: muestra el motivo.
        botonAgregar.addEventFilter(ActionEvent.ACTION, event -> {
            if (!actualizar(true)) {
                event.consume();
            }
        });

        Platform.runLater(txtCantidad::requestFocus);

        Optional<ButtonType> resultado = alert.showAndWait();

        return resultado.isPresent() && resultado.get() == agregar
                ? Optional.ofNullable(cantidad)
                : Optional.empty();
    }

    private VBox formulario() {

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);

        ColumnConstraints etiquetas = new ColumnConstraints();
        etiquetas.setHalignment(HPos.RIGHT);
        ColumnConstraints campos = new ColumnConstraints();
        campos.setHgrow(Priority.ALWAYS);
        campos.setFillWidth(true);
        grid.getColumnConstraints().setAll(etiquetas, campos);

        UnidadMedida unidad = producto.getUnidadMedida();

        Label lblProducto = new Label(producto.getNombre());
        lblProducto.setWrapText(true);
        lblProducto.setStyle("-fx-font-weight: bold;");

        txtCantidad.setPromptText(ejemplo(unidad));
        txtCantidad.setMaxWidth(Double.MAX_VALUE);

        lblSubtotal.setStyle("-fx-font-weight: bold;");

        lblError.getStyleClass().add("field-error-label");
        lblError.setWrapText(true);
        lblError.setMaxWidth(380);

        int fila = 0;
        grid.addRow(fila++, new Label("Producto:"), lblProducto);
        grid.addRow(fila++, new Label("Precio:"), new Label(VentaFormato.precioUnitario(precio, unidad)));
        grid.addRow(fila++, new Label("Cantidad (" + unidad.getAbreviatura() + "):"), txtCantidad);
        grid.addRow(fila, new Label("Subtotal:"), lblSubtotal);

        return new VBox(10, grid, lblError);
    }

    /**
     * Recalcula el subtotal con lo escrito.
     *
     * @param mostrarError true al aceptar: muestra el motivo aunque lo escrito
     *                     parezca incompleto
     * @return true si la cantidad es válida
     */
    private boolean actualizar(boolean mostrarError) {

        CantidadLeida leida = CarritoVenta.leerCantidad(producto, txtCantidad.getText(), precio);

        cantidad = leida.cantidad();
        lblSubtotal.setText(leida.valida() ? VentaFormato.importe(leida.subtotal()) : "—");

        String texto = txtCantidad.getText() == null ? "" : txtCantidad.getText().trim();
        boolean verError = !leida.valida() && !texto.isEmpty() && (mostrarError || !aMedioEscribir(texto));
        lblError.setText(verError ? leida.error() : "");

        return leida.valida();
    }

    /** "0," o "250 k": todavía se está escribiendo, no se marca error hasta aceptar. */
    static boolean aMedioEscribir(String texto) {
        return texto.endsWith(",") || texto.endsWith(".") || texto.matches(".*\\d\\s*\\p{L}{1,2}");
    }

    /** Texto de ayuda del campo según la unidad del producto. */
    static String ejemplo(UnidadMedida unidad) {
        return switch (unidad == null ? UnidadMedida.UNIDAD : unidad) {
            case KILOGRAMO -> "Ej.: 0,250 o 250 g";
            case LITRO -> "Ej.: 1,5 o 750 ml";
            case METRO -> "Ej.: 2,5 o 80 cm";
            default -> "Ej.: 2";
        };
    }
}
