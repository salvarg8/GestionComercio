package org.gestionComercio.controller.cuentaproveedor;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.HPos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ErroresInesperados;
import org.gestionComercio.util.dialog.Dialogs;

/**
 * Lo común de las ventanas que registran algo en la cuenta de un proveedor:
 * el botón se habilita con los datos completos y, si el servicio rechaza la
 * operación, el mensaje se muestra en la misma ventana, sin cerrarla.
 */
abstract class MovimientoDialog {

    private static final double ANCHO = 420;

    private final String titulo;
    private final String accion;
    private final boolean peligro;

    private final Label lblEfectos = new Label();
    private final Label lblError = new Label();

    private Button botonAceptar;

    /**
     * @param accion  texto del botón
     * @param peligro true si deshace algo: botón rojo y Enter no confirma
     */
    MovimientoDialog(String titulo, String accion, boolean peligro) {
        this.titulo = titulo;
        this.accion = accion;
        this.peligro = peligro;
    }

    /** Agrega los campos a la grilla de dos columnas (etiqueta y campo). */
    abstract void armar(GridPane grid);

    /** El campo que recibe el foco al abrir. */
    abstract Node primero();

    /**
     * Lo que va a pasar al confirmar, según lo cargado.
     *
     * @return null si falta algún dato
     * @throws IllegalArgumentException con el mensaje para el usuario si un dato no es válido
     */
    abstract String efectos();

    abstract void registrar();

    /** @return true si se registró */
    final boolean mostrar() {

        ButtonType aceptar = new ButtonType(accion, ButtonData.OK_DONE);
        Alert alert = Dialogs.crear(peligro ? Dialogs.Tipo.PELIGRO : Dialogs.Tipo.CONFIRMACION, titulo, cuerpo(),
                Dialogs.CANCELAR, aceptar);

        botonAceptar = (Button) alert.getDialogPane().lookupButton(aceptar);

        if (peligro) {
            botonAceptar.getStyleClass().removeAll("btn-primary", "btn-secondary");
            botonAceptar.getStyleClass().add("btn-danger");
            botonAceptar.setDefaultButton(false);
            ((Button) alert.getDialogPane().lookupButton(Dialogs.CANCELAR)).setDefaultButton(true);
        }

        botonAceptar.addEventFilter(ActionEvent.ACTION, e -> {
            if (!confirmar()) {
                e.consume();
            }
        });

        actualizar();
        Platform.runLater(() -> {
            primero().requestFocus();
            if (primero() instanceof TextInputControl campo) {
                campo.selectAll();
            }
        });

        return alert.showAndWait().filter(b -> b == aceptar).isPresent();
    }

    final VBox cuerpo() {

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        ColumnConstraints etiquetas = new ColumnConstraints();
        etiquetas.setHalignment(HPos.RIGHT);
        etiquetas.setMinWidth(Region.USE_PREF_SIZE);
        ColumnConstraints campos = new ColumnConstraints();
        campos.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().setAll(etiquetas, campos);
        armar(grid);

        lblEfectos.getStyleClass().add("form-hint");
        lblEfectos.setWrapText(true);
        lblEfectos.setMaxWidth(ANCHO);
        lblError.getStyleClass().add("field-error-label");
        lblError.setWrapText(true);
        lblError.setMaxWidth(ANCHO);

        return new VBox(10, grid, lblEfectos, lblError);
    }

    /** Las ventanas lo llaman cada vez que cambia un dato. */
    final void actualizar() {

        String efectos = null;
        String error = "";

        try {
            efectos = efectos();
        } catch (IllegalArgumentException e) {
            error = e.getMessage();
        }

        lblEfectos.setText(efectos == null ? "" : efectos);
        lblError.setText(error);

        if (botonAceptar != null) {
            botonAceptar.setDisable(efectos == null);
        }
    }

    private boolean confirmar() {
        try {
            registrar();
            return true;
        } catch (BusinessException ex) {
            lblError.setText(ex.getMessage());
        } catch (Exception ex) {
            ErroresInesperados.registrar(accion.toLowerCase(), ex);
            lblError.setText("No se pudo completar la operación. Si el problema persiste, comuníquese con soporte.");
        }
        return false;
    }

    static void limitar(TextInputControl campo, int maximo) {
        campo.setTextFormatter(new TextFormatter<String>(cambio ->
                cambio.getControlNewText().length() <= maximo ? cambio : null));
    }

    static Label destacado(String texto) {
        Label label = new Label(texto);
        label.setStyle("-fx-font-weight: bold;");
        return label;
    }

}
