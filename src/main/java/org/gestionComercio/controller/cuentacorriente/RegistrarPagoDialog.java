package org.gestionComercio.controller.cuentacorriente;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.HPos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.cuentacorriente.MovimientoCuentaCorrienteDto;
import org.gestionComercio.dto.cuentacorriente.PagoCuentaCorrienteDto;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ErroresInesperados;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.service.CuentaCorrienteService;
import org.gestionComercio.util.NumberUtils;
import org.gestionComercio.util.dialog.Dialogs;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Ventana para registrar un pago del cliente a su cuenta corriente: importe
 * (se propone la deuda), forma de pago y una observación opcional. Muestra
 * cómo queda el saldo y qué pasa con la caja. El botón de registrar se
 * habilita sólo con un importe válido.
 *
 * <p>Si el servicio rechaza el pago (por ejemplo, efectivo sin caja abierta),
 * el mensaje se muestra en la misma ventana, sin cerrarla.
 */
class RegistrarPagoDialog {

    private final CuentaCorrienteService cuentaCorrienteService;
    private final ClienteDto cliente;
    private final BigDecimal saldo;

    private final TextField txtImporte = new TextField();
    private final ComboBox<FormaPago> cmbFormaPago = new ComboBox<>();
    private final TextField txtObservacion = new TextField();
    private final Label lblSaldoDespues = new Label();
    private final Label lblEfectos = new Label();
    private final Label lblError = new Label();

    private MovimientoCuentaCorrienteDto registrado;

    RegistrarPagoDialog(CuentaCorrienteService cuentaCorrienteService, ClienteDto cliente, BigDecimal saldo) {
        this.cuentaCorrienteService = cuentaCorrienteService;
        this.cliente = cliente;
        this.saldo = saldo == null ? BigDecimal.ZERO : saldo;
    }

    /** @return el pago registrado, o vacío si se canceló */
    Optional<MovimientoCuentaCorrienteDto> mostrar() {

        ButtonType registrar = new ButtonType("Registrar pago", ButtonData.OK_DONE);

        Alert alert = Dialogs.crear(Dialogs.Tipo.CONFIRMACION, "Registrar pago", cuerpo(),
                Dialogs.CANCELAR, registrar);

        Button botonRegistrar = (Button) alert.getDialogPane().lookupButton(registrar);

        Runnable actualizar = () -> {
            lblError.setText("");
            botonRegistrar.setDisable(!actualizarEstado());
        };

        txtImporte.textProperty().addListener(obs -> actualizar.run());
        cmbFormaPago.valueProperty().addListener(obs -> actualizar.run());
        actualizar.run();

        botonRegistrar.addEventFilter(ActionEvent.ACTION, event -> {
            if (!confirmar()) {
                event.consume();
            }
        });

        Platform.runLater(() -> {
            txtImporte.requestFocus();
            txtImporte.selectAll();
        });

        Optional<ButtonType> respuesta = alert.showAndWait();

        return respuesta.isPresent() && respuesta.get() == registrar
                ? Optional.ofNullable(registrado)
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

        Label saldoActual = new Label(CuentaCorrienteFormato.saldo(saldo));
        saldoActual.setStyle("-fx-font-weight: bold;");

        txtImporte.setText(CuentaCorrienteFormato.importeSugerido(saldo));
        txtImporte.setPromptText("Ej.: 1500 o 1500,50");
        txtImporte.setMaxWidth(Double.MAX_VALUE);

        cmbFormaPago.getItems().setAll(CuentaCorrienteFormato.formasDePago());
        cmbFormaPago.setValue(FormaPago.EFECTIVO);
        cmbFormaPago.setMaxWidth(Double.MAX_VALUE);

        txtObservacion.setPromptText("Opcional. Ej.: número de operación");
        txtObservacion.setPrefColumnCount(28);
        txtObservacion.setMaxWidth(Double.MAX_VALUE);
        txtObservacion.setTextFormatter(new TextFormatter<String>(cambio ->
                cambio.getControlNewText().length() <= CuentaCorrienteFormato.OBSERVACION_MAX ? cambio : null));

        lblSaldoDespues.setStyle("-fx-font-weight: bold;");

        int fila = 0;
        grid.addRow(fila++, new Label("Cliente:"), new Label(cliente.getNombreCompleto()));
        grid.addRow(fila++, new Label("Saldo actual:"), saldoActual);
        grid.addRow(fila++, new Label("Importe:"), txtImporte);
        grid.addRow(fila++, new Label("Forma de pago:"), cmbFormaPago);
        grid.addRow(fila++, new Label("Observación:"), txtObservacion);
        grid.addRow(fila, new Label("Saldo después del pago:"), lblSaldoDespues);

        lblEfectos.getStyleClass().add("form-hint");
        lblEfectos.setWrapText(true);
        lblEfectos.setMaxWidth(420);

        lblError.getStyleClass().add("field-error-label");
        lblError.setWrapText(true);
        lblError.setMaxWidth(420);

        return new VBox(10, grid, lblEfectos, lblError);
    }

    /** @return true si se puede registrar */
    private boolean actualizarEstado() {

        lblEfectos.setText(CuentaCorrienteFormato.efectosPago(cmbFormaPago.getValue()));

        BigDecimal importe = leerImporte();

        lblSaldoDespues.setText(importe == null ? "—"
                : CuentaCorrienteFormato.saldo(CuentaCorrienteFormato.saldoDespuesDelPago(saldo, importe)));

        return importe != null && cmbFormaPago.getValue() != null;
    }

    /** @return el importe escrito, o null si falta o no es válido (y muestra el error) */
    private BigDecimal leerImporte() {

        if (txtImporte.getText() == null || txtImporte.getText().isBlank()) {
            return null;
        }

        BigDecimal importe;

        try {
            importe = NumberUtils.parseDecimal(txtImporte.getText());
        } catch (NumberFormatException ex) {
            lblError.setText("Ingrese un importe válido.");
            return null;
        }

        String error = CuentaCorrienteFormato.errorImporte(importe);

        if (error != null) {
            lblError.setText(error);
            return null;
        }

        return importe;
    }

    /** @return true si se registró y la ventana se puede cerrar. */
    private boolean confirmar() {

        try {

            registrado = cuentaCorrienteService.registrarPago(PagoCuentaCorrienteDto.builder()
                    .clienteId(cliente.getId())
                    .importe(NumberUtils.parseDecimal(txtImporte.getText()))
                    .formaPago(cmbFormaPago.getValue())
                    .observacion(txtObservacion.getText())
                    .build());
            return true;

        } catch (ValidationException ex) {

            lblError.setText(ex.getValidationResult().getMessage());
            return false;

        } catch (BusinessException ex) {

            lblError.setText(ex.getMessage());
            return false;

        } catch (Exception ex) {

            ErroresInesperados.registrar("registrar el pago", ex);
            lblError.setText("No se pudo registrar el pago. Si el problema persiste, comuníquese con soporte.");
            return false;
        }
    }
}
