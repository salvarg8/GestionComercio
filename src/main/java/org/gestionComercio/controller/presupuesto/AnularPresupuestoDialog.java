package org.gestionComercio.controller.presupuesto;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;
import org.gestionComercio.dto.presupuesto.PresupuestoDto;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ErroresInesperados;
import org.gestionComercio.service.PresupuestoService;
import org.gestionComercio.util.dialog.Dialogs;

/** Pide el motivo y anula el presupuesto. Si no se puede, el motivo queda escrito y se muestra el error. */
class AnularPresupuestoDialog {

    private final PresupuestoService presupuestoService;
    private final PresupuestoDto presupuesto;

    private final TextArea txtMotivo = new TextArea();
    private final Label lblError = new Label();

    private boolean anulado;

    AnularPresupuestoDialog(PresupuestoService presupuestoService, PresupuestoDto presupuesto) {
        this.presupuestoService = presupuestoService;
        this.presupuesto = presupuesto;
    }

    /** @return true si se anuló */
    boolean mostrar() {

        Label aviso = new Label("No se va a poder convertir en venta. Sigue en el listado, marcado como anulado.");
        aviso.setWrapText(true);
        aviso.setMaxWidth(380);

        txtMotivo.setPromptText("Ej.: el cliente no lo aceptó");
        txtMotivo.setWrapText(true);
        txtMotivo.setPrefRowCount(3);
        txtMotivo.setPrefColumnCount(28);

        lblError.getStyleClass().add("field-error-label");
        lblError.setWrapText(true);
        lblError.setMaxWidth(380);

        ButtonType anular = new ButtonType("Anular presupuesto", ButtonData.OK_DONE);
        Alert alert = Dialogs.crear(Dialogs.Tipo.PELIGRO, "Anular " + presupuesto.titulo().toLowerCase(),
                new VBox(10, aviso, new Label("Motivo de la anulación:"), txtMotivo, lblError),
                Dialogs.CANCELAR, anular);

        // Acción destructiva: botón rojo y Enter no confirma por accidente.
        Button boton = (Button) alert.getDialogPane().lookupButton(anular);
        boton.getStyleClass().removeAll("btn-primary", "btn-secondary");
        boton.getStyleClass().add("btn-danger");
        boton.setDefaultButton(false);
        ((Button) alert.getDialogPane().lookupButton(Dialogs.CANCELAR)).setDefaultButton(true);

        boton.setDisable(true);
        txtMotivo.textProperty().addListener((obs, o, texto) -> boton.setDisable(texto == null || texto.isBlank()));
        boton.addEventFilter(ActionEvent.ACTION, e -> {
            if (!anular()) {
                e.consume();
            }
        });

        Platform.runLater(txtMotivo::requestFocus);
        alert.showAndWait();

        return anulado;
    }

    private boolean anular() {

        try {
            presupuestoService.anular(presupuesto.id(), txtMotivo.getText());
            anulado = true;
        } catch (BusinessException e) {
            lblError.setText(e.getMessage());
        } catch (RuntimeException e) {
            ErroresInesperados.registrar("anular el presupuesto", e);
            lblError.setText("No se pudo anular el presupuesto. Si el problema persiste, comuníquese con soporte.");
        }

        return anulado;
    }

}
