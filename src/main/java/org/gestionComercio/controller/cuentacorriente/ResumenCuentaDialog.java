package org.gestionComercio.controller.cuentacorriente;

import javafx.event.ActionEvent;
import javafx.geometry.HPos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.util.dialog.Dialogs;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Ventana para elegir el período del resumen de cuenta: desde (vacío = desde
 * el primer movimiento) y hasta (por defecto, hoy). Propone el mes en curso.
 */
class ResumenCuentaDialog {

    /** Período elegido; desde null es desde el primer movimiento. */
    record Periodo(LocalDate desde, LocalDate hasta) {
    }

    private final ClienteDto cliente;
    private final LocalDate hoy;

    private final DatePicker dpDesde = new DatePicker();
    private final DatePicker dpHasta = new DatePicker();
    private final Label lblError = new Label();

    ResumenCuentaDialog(ClienteDto cliente, LocalDate hoy) {
        this.cliente = cliente;
        this.hoy = hoy;
    }

    /** @return el período elegido, o vacío si se canceló */
    Optional<Periodo> mostrar() {

        ButtonType generar = new ButtonType("Generar PDF", ButtonData.OK_DONE);

        Alert alert = Dialogs.crear(Dialogs.Tipo.CONFIRMACION, "Resumen de cuenta", cuerpo(),
                Dialogs.CANCELAR, generar);

        Button botonGenerar = (Button) alert.getDialogPane().lookupButton(generar);
        botonGenerar.addEventFilter(ActionEvent.ACTION, event -> {
            String error = error(dpDesde.getValue(), dpHasta.getValue());
            if (error != null) {
                lblError.setText(error);
                event.consume();
            }
        });

        Optional<ButtonType> respuesta = alert.showAndWait();

        return respuesta.isPresent() && respuesta.get() == generar
                ? Optional.of(new Periodo(dpDesde.getValue(), dpHasta.getValue()))
                : Optional.empty();
    }

    /** El mensaje de error del período, o null si es válido. */
    static String error(LocalDate desde, LocalDate hasta) {

        if (hasta == null) {
            return "Elija la fecha hasta.";
        }

        if (desde != null && desde.isAfter(hasta)) {
            return "La fecha desde no puede ser posterior a la fecha hasta.";
        }

        return null;
    }

    private VBox cuerpo() {

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);

        ColumnConstraints etiquetas = new ColumnConstraints();
        etiquetas.setHalignment(HPos.RIGHT);
        grid.getColumnConstraints().setAll(etiquetas, new ColumnConstraints());

        dpDesde.setValue(hoy.withDayOfMonth(1));
        dpDesde.setPromptText("Desde el principio");
        dpHasta.setValue(hoy);

        grid.addRow(0, new Label("Cliente:"), new Label(cliente.getNombreCompleto()));
        grid.addRow(1, new Label("Desde:"), dpDesde);
        grid.addRow(2, new Label("Hasta:"), dpHasta);

        Label ayuda = new Label("Muestra el saldo al empezar el período, los movimientos y el saldo al terminar. "
                + "Deje vacío \"Desde\" para incluir todos los movimientos.");
        ayuda.getStyleClass().add("form-hint");
        ayuda.setWrapText(true);
        ayuda.setMaxWidth(380);

        lblError.getStyleClass().add("field-error-label");
        lblError.setWrapText(true);
        lblError.setMaxWidth(380);

        return new VBox(10, grid, ayuda, lblError);
    }
}
