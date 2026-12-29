package org.gestionComercio.controller.cuentacorriente;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.HPos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import org.gestionComercio.dto.cuentacorriente.MovimientoCuentaCorrienteDto;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ErroresInesperados;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.service.CuentaCorrienteService;
import org.gestionComercio.util.DateUtils;
import org.gestionComercio.util.dialog.Dialogs;

import java.util.Objects;
import java.util.Optional;

/**
 * Confirmación de la anulación de un pago: muestra sus datos, avisa que la
 * deuda vuelve a sumar y qué pasa con el efectivo, y exige el motivo. El
 * botón de anular se habilita sólo con un motivo escrito.
 *
 * <p>Si el servicio rechaza la anulación (por ejemplo, no hay caja abierta
 * para devolver el efectivo o no alcanza), el mensaje se muestra en la misma
 * ventana, sin cerrarla, para no perder el motivo escrito.
 */
class AnularPagoDialog {

    private final CuentaCorrienteService cuentaCorrienteService;
    private final MovimientoCuentaCorrienteDto pago;

    private final TextArea txtMotivo = new TextArea();
    private final Label lblError = new Label();

    private MovimientoCuentaCorrienteDto anulacion;

    AnularPagoDialog(CuentaCorrienteService cuentaCorrienteService, MovimientoCuentaCorrienteDto pago) {
        this.cuentaCorrienteService = cuentaCorrienteService;
        this.pago = pago;
    }

    /** @return el movimiento de anulación, o vacío si se canceló */
    Optional<MovimientoCuentaCorrienteDto> mostrar() {

        ButtonType anular = new ButtonType("Anular pago", ButtonData.OK_DONE);

        Alert alert = Dialogs.crear(Dialogs.Tipo.PELIGRO, "Anular pago", cuerpo(), Dialogs.CANCELAR, anular);

        Button botonAnular = (Button) alert.getDialogPane().lookupButton(anular);
        Button botonCancelar = (Button) alert.getDialogPane().lookupButton(Dialogs.CANCELAR);

        // Acción destructiva: botón rojo y Enter no confirma por accidente.
        botonAnular.getStyleClass().removeAll("btn-primary", "btn-secondary");
        botonAnular.getStyleClass().add("btn-danger");
        botonAnular.setDefaultButton(false);
        botonCancelar.setDefaultButton(true);

        botonAnular.setDisable(true);
        txtMotivo.textProperty().addListener((obs, anterior, texto) -> {
            lblError.setText("");
            botonAnular.setDisable(texto == null || texto.isBlank());
        });

        botonAnular.addEventFilter(ActionEvent.ACTION, event -> {
            if (!confirmar()) {
                event.consume();
            }
        });

        Platform.runLater(txtMotivo::requestFocus);

        Optional<ButtonType> respuesta = alert.showAndWait();

        return respuesta.isPresent() && respuesta.get() == anular
                ? Optional.ofNullable(anulacion)
                : Optional.empty();
    }

    private VBox cuerpo() {

        GridPane datos = new GridPane();
        datos.setHgap(12);
        datos.setVgap(4);

        ColumnConstraints etiquetas = new ColumnConstraints();
        etiquetas.setHalignment(HPos.RIGHT);
        datos.getColumnConstraints().setAll(etiquetas, new ColumnConstraints());

        Label importe = new Label(CuentaCorrienteFormato.haber(pago));
        importe.setStyle("-fx-font-weight: bold;");

        datos.addRow(0, new Label("Fecha:"), new Label(DateUtils.format(pago.getFecha())));
        datos.addRow(1, new Label("Detalle:"), new Label(Objects.toString(pago.getDescripcion(), "")));
        datos.addRow(2, new Label("Forma de pago:"), new Label(Objects.toString(pago.getFormaPago(), "")));
        datos.addRow(3, new Label("Importe:"), importe);

        Label efectos = new Label(CuentaCorrienteFormato.efectosAnulacion(pago)
                + " El pago seguirá en la cuenta, marcado como anulado. Esta acción no se puede deshacer.");
        efectos.setWrapText(true);
        efectos.setMaxWidth(400);

        txtMotivo.setPromptText("Ej.: se cargó dos veces, importe equivocado");
        txtMotivo.setWrapText(true);
        txtMotivo.setPrefRowCount(3);
        txtMotivo.setPrefColumnCount(28);
        txtMotivo.setTextFormatter(new TextFormatter<String>(cambio ->
                cambio.getControlNewText().length() <= CuentaCorrienteFormato.MOTIVO_MAX ? cambio : null));

        lblError.getStyleClass().add("field-error-label");
        lblError.setWrapText(true);
        lblError.setMaxWidth(400);

        return new VBox(10, datos, efectos, new Label("Motivo de la anulación:"), txtMotivo, lblError);
    }

    /** @return true si se anuló y la ventana se puede cerrar. */
    private boolean confirmar() {

        try {

            anulacion = cuentaCorrienteService.anularPago(pago.getId(), txtMotivo.getText());
            return true;

        } catch (ValidationException ex) {

            lblError.setText(ex.getValidationResult().getMessage());
            return false;

        } catch (BusinessException ex) {

            lblError.setText(ex.getMessage());
            return false;

        } catch (Exception ex) {

            ErroresInesperados.registrar("anular el pago", ex);
            lblError.setText("No se pudo anular el pago. Si el problema persiste, comuníquese con soporte.");
            return false;
        }
    }
}
