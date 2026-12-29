package org.gestionComercio.controller.presupuesto;

import javafx.event.ActionEvent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;
import org.gestionComercio.dto.presupuesto.PresupuestoDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ErroresInesperados;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.service.PresupuestoService;
import org.gestionComercio.util.dialog.Dialogs;
import org.gestionComercio.view.component.SelectorFecha;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Pide hasta cuándo vale y las observaciones, y guarda el presupuesto. Si el
 * servicio lo rechaza, el motivo se muestra en la misma ventana.
 */
public class GuardarPresupuestoDialog {

    static final int DIAS_DE_VALIDEZ = 15;

    private final PresupuestoService presupuestoService;
    private final VentaDto carrito;
    private final String resumen;

    private final DatePicker dpValidez = new DatePicker(LocalDate.now().plusDays(DIAS_DE_VALIDEZ));
    private final TextArea txtObservaciones = new TextArea();
    private final Label lblError = new Label();

    private PresupuestoDto guardado;

    /** @param resumen el cliente y el total, para revisarlos antes de guardar */
    public GuardarPresupuestoDialog(PresupuestoService presupuestoService, VentaDto carrito, String resumen) {
        this.presupuestoService = presupuestoService;
        this.carrito = carrito;
        this.resumen = resumen;
    }

    /** @return el presupuesto guardado, o vacío si se canceló */
    public Optional<PresupuestoDto> mostrar() {

        ButtonType guardar = new ButtonType("Guardar presupuesto", ButtonData.OK_DONE);
        Alert alert = Dialogs.crear(Dialogs.Tipo.CONFIRMACION, "Guardar presupuesto", cuerpo(),
                Dialogs.CANCELAR, guardar);

        Button boton = (Button) alert.getDialogPane().lookupButton(guardar);
        boton.addEventFilter(ActionEvent.ACTION, e -> {
            if (!guardar()) {
                e.consume();
            }
        });

        alert.showAndWait();

        return Optional.ofNullable(guardado);
    }

    VBox cuerpo() {

        SelectorFecha.configurar(dpValidez);

        txtObservaciones.setPromptText("Opcional. Salen en el PDF. Ej.: entrega en 48 horas, seña del 30 %");
        txtObservaciones.setWrapText(true);
        txtObservaciones.setPrefRowCount(3);
        txtObservaciones.setPrefColumnCount(32);

        Label aviso = new Label("No descuenta stock ni mueve la caja. Hasta esa fecha se respetan estos precios.");
        aviso.getStyleClass().add("form-hint");
        aviso.setWrapText(true);
        aviso.setMaxWidth(400);

        lblError.getStyleClass().add("field-error-label");
        lblError.setWrapText(true);
        lblError.setMaxWidth(400);

        return new VBox(10, new Label(resumen), new Label("Válido hasta:"), dpValidez, aviso,
                new Label("Observaciones:"), txtObservaciones, lblError);
    }

    private boolean guardar() {

        try {
            guardado = presupuestoService.guardar(carrito, dpValidez.getValue(), txtObservaciones.getText());
            return true;
        } catch (ValidationException e) {
            lblError.setText(e.getValidationResult().getMessage());
        } catch (BusinessException e) {
            lblError.setText(e.getMessage());
        } catch (RuntimeException e) {
            ErroresInesperados.registrar("guardar el presupuesto", e);
            lblError.setText("No se pudo guardar el presupuesto. Si el problema persiste, comuníquese con soporte.");
        }

        return false;
    }

}
