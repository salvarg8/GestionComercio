package org.gestionComercio.controller.cuentacorriente;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.HPos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.cuentacorriente.MovimientoCuentaCorrienteDto;
import org.gestionComercio.dto.cuentacorriente.RecargoCuentaCorrienteDto;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ErroresInesperados;
import org.gestionComercio.service.CuentaCorrienteService;
import org.gestionComercio.util.NumberUtils;
import org.gestionComercio.util.dialog.Dialogs;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Ventana para actualizar la deuda del cliente con un recargo por porcentaje:
 * muestra lo que debe, y a medida que se escribe el porcentaje, el recargo y
 * cómo queda la deuda (vista previa). El botón se habilita sólo con un
 * porcentaje válido. Si el servicio rechaza el recargo, el mensaje se muestra
 * en la misma ventana.
 */
class AplicarRecargoDialog {

    private final CuentaCorrienteService cuentaCorrienteService;
    private final ClienteDto cliente;
    private final BigDecimal saldo;

    private final TextField txtPorcentaje = new TextField();
    private final TextField txtObservacion = new TextField();
    private final Label lblRecargo = new Label();
    private final Label lblSaldoDespues = new Label();
    private final Label lblError = new Label();

    private MovimientoCuentaCorrienteDto aplicado;

    AplicarRecargoDialog(CuentaCorrienteService cuentaCorrienteService, ClienteDto cliente, BigDecimal saldo) {
        this.cuentaCorrienteService = cuentaCorrienteService;
        this.cliente = cliente;
        this.saldo = saldo == null ? BigDecimal.ZERO : saldo;
    }

    /** @return el movimiento del recargo, o vacío si se canceló */
    Optional<MovimientoCuentaCorrienteDto> mostrar() {

        ButtonType aplicar = new ButtonType("Aplicar recargo", ButtonData.OK_DONE);

        Alert alert = Dialogs.crear(Dialogs.Tipo.CONFIRMACION, "Actualizar deuda", cuerpo(),
                Dialogs.CANCELAR, aplicar);

        Button botonAplicar = (Button) alert.getDialogPane().lookupButton(aplicar);

        Runnable actualizar = () -> {
            lblError.setText("");
            botonAplicar.setDisable(!actualizarVistaPrevia());
        };

        txtPorcentaje.textProperty().addListener(obs -> actualizar.run());
        actualizar.run();

        botonAplicar.addEventFilter(ActionEvent.ACTION, event -> {
            if (!confirmar()) {
                event.consume();
            }
        });

        Platform.runLater(txtPorcentaje::requestFocus);

        Optional<ButtonType> respuesta = alert.showAndWait();

        return respuesta.isPresent() && respuesta.get() == aplicar
                ? Optional.ofNullable(aplicado)
                : Optional.empty();
    }

    private VBox cuerpo() {

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);

        ColumnConstraints etiquetas = new ColumnConstraints();
        etiquetas.setHalignment(HPos.RIGHT);
        ColumnConstraints campos = new ColumnConstraints();
        campos.setHgrow(Priority.ALWAYS);
        campos.setFillWidth(true);
        grid.getColumnConstraints().setAll(etiquetas, campos);

        Label debe = new Label(CuentaCorrienteFormato.saldo(saldo));
        debe.setStyle("-fx-font-weight: bold;");

        txtPorcentaje.setPromptText("Ej.: 5 o 2,5");
        txtPorcentaje.setMaxWidth(Double.MAX_VALUE);

        txtObservacion.setPromptText("Opcional. Ej.: actualización de diciembre");
        txtObservacion.setPrefColumnCount(28);
        txtObservacion.setMaxWidth(Double.MAX_VALUE);
        txtObservacion.setTextFormatter(new TextFormatter<String>(cambio ->
                cambio.getControlNewText().length() <= CuentaCorrienteFormato.OBSERVACION_MAX ? cambio : null));

        lblSaldoDespues.setStyle("-fx-font-weight: bold;");

        int fila = 0;
        grid.addRow(fila++, new Label("Cliente:"), new Label(cliente.getNombreCompleto()));
        grid.addRow(fila++, new Label("Debe hoy:"), debe);
        grid.addRow(fila++, new Label("Recargo (%):"), txtPorcentaje);
        grid.addRow(fila++, new Label("Observación:"), txtObservacion);
        grid.addRow(fila++, new Label("Recargo:"), lblRecargo);
        grid.addRow(fila, new Label("Debe después:"), lblSaldoDespues);

        Label efectos = new Label("El recargo suma deuda como un movimiento propio y no mueve la caja. "
                + "No se puede anular: revise el porcentaje antes de aplicarlo.");
        efectos.getStyleClass().add("form-hint");
        efectos.setWrapText(true);
        efectos.setMaxWidth(420);

        lblError.getStyleClass().add("field-error-label");
        lblError.setWrapText(true);
        lblError.setMaxWidth(420);

        return new VBox(10, grid, efectos, lblError);
    }

    /** @return true si el porcentaje es válido (y muestra la vista previa) */
    private boolean actualizarVistaPrevia() {

        BigDecimal porcentaje = leerPorcentaje();

        if (porcentaje == null) {
            lblRecargo.setText("—");
            lblSaldoDespues.setText("—");
            return false;
        }

        RecargoCuentaCorrienteDto recargo = RecargoCuentaCorrienteDto.calcular(saldo, porcentaje);
        lblRecargo.setText(CuentaCorrienteFormato.importe(recargo.importe()));
        lblSaldoDespues.setText(CuentaCorrienteFormato.saldo(recargo.saldoDespues()));

        return recargo.importe().signum() > 0;
    }

    /** @return el porcentaje escrito, o null si falta o no es válido (y muestra el error) */
    private BigDecimal leerPorcentaje() {

        if (txtPorcentaje.getText() == null || txtPorcentaje.getText().isBlank()) {
            return null;
        }

        BigDecimal porcentaje;

        try {
            porcentaje = NumberUtils.parseDecimal(txtPorcentaje.getText().replace("%", ""));
        } catch (NumberFormatException ex) {
            lblError.setText("Ingrese un porcentaje válido.");
            return null;
        }

        String error = CuentaCorrienteFormato.errorPorcentaje(porcentaje);

        if (error != null) {
            lblError.setText(error);
            return null;
        }

        return porcentaje;
    }

    /** @return true si se aplicó y la ventana se puede cerrar */
    private boolean confirmar() {

        try {

            aplicado = cuentaCorrienteService.aplicarRecargo(cliente.getId(),
                    NumberUtils.parseDecimal(txtPorcentaje.getText().replace("%", "")), txtObservacion.getText());
            return true;

        } catch (BusinessException ex) {

            lblError.setText(ex.getMessage());
            return false;

        } catch (Exception ex) {

            ErroresInesperados.registrar("aplicar el recargo", ex);
            lblError.setText("No se pudo aplicar el recargo. Si el problema persiste, comuníquese con soporte.");
            return false;
        }
    }
}
