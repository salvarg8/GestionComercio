package org.gestionComercio.controller.venta;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.HPos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.gestionComercio.dto.venta.AutorizacionCredito;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ErroresInesperados;
import org.gestionComercio.exception.LimiteCreditoExcedidoException;
import org.gestionComercio.service.VentaService;
import org.gestionComercio.util.CurrencyUtils;
import org.gestionComercio.util.dialog.Dialogs;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Ventana que aparece cuando una venta en cuenta corriente supera el límite de
 * crédito del cliente: muestra el límite, lo que debe, la venta y en cuánto se
 * pasa, y permite registrarla con autorización.
 *
 * <p>Si el usuario de la sesión puede autorizar, la autoriza él con un botón;
 * si no, la autoriza un encargado con su usuario y contraseña (la sesión no
 * cambia). Si el servicio rechaza la autorización, el mensaje se muestra en la
 * misma ventana, sin cerrarla.
 */
class AutorizarLimiteCreditoDialog {

    private final VentaService ventaService;
    private final VentaDto pedido;
    private final LimiteCreditoExcedidoException rechazo;
    private final boolean autorizaLaSesion;

    private final TextField txtUsuario = new TextField();
    private final PasswordField txtPassword = new PasswordField();
    private final Label lblError = new Label();

    private VentaDto registrada;

    /**
     * @param autorizaLaSesion true si el usuario de la sesión tiene permiso para
     *                         autorizar (no se le piden credenciales)
     */
    AutorizarLimiteCreditoDialog(VentaService ventaService, VentaDto pedido,
                                 LimiteCreditoExcedidoException rechazo, boolean autorizaLaSesion) {
        this.ventaService = ventaService;
        this.pedido = pedido;
        this.rechazo = rechazo;
        this.autorizaLaSesion = autorizaLaSesion;
    }

    /** @return la venta registrada con la autorización, o vacío si se canceló */
    Optional<VentaDto> mostrar() {

        ButtonType autorizar = new ButtonType("Autorizar y registrar", ButtonData.OK_DONE);

        Alert alert = Dialogs.crear(Dialogs.Tipo.ADVERTENCIA, "Límite de crédito superado", cuerpo(),
                Dialogs.CANCELAR, autorizar);

        Button botonAutorizar = (Button) alert.getDialogPane().lookupButton(autorizar);

        if (!autorizaLaSesion) {
            Runnable actualizar = () -> {
                lblError.setText("");
                botonAutorizar.setDisable(txtUsuario.getText().isBlank() || txtPassword.getText().isEmpty());
            };
            txtUsuario.textProperty().addListener(obs -> actualizar.run());
            txtPassword.textProperty().addListener(obs -> actualizar.run());
            actualizar.run();
            Platform.runLater(txtUsuario::requestFocus);
        }

        botonAutorizar.addEventFilter(ActionEvent.ACTION, event -> {
            if (!registrar()) {
                event.consume();
            }
        });

        Optional<ButtonType> respuesta = alert.showAndWait();

        return respuesta.isPresent() && respuesta.get() == autorizar
                ? Optional.ofNullable(registrada)
                : Optional.empty();
    }

    private VBox cuerpo() {

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(8);

        ColumnConstraints etiquetas = new ColumnConstraints();
        etiquetas.setHalignment(HPos.RIGHT);
        ColumnConstraints valores = new ColumnConstraints();
        valores.setHgrow(Priority.ALWAYS);
        valores.setFillWidth(true);
        grid.getColumnConstraints().setAll(etiquetas, valores);

        Label exceso = new Label(CurrencyUtils.format(rechazo.getExceso()));
        exceso.setStyle("-fx-font-weight: bold;");

        int fila = 0;
        grid.addRow(fila++, new Label("Cliente:"), new Label(rechazo.getCliente()));
        grid.addRow(fila++, new Label("Límite de crédito:"), new Label(CurrencyUtils.format(rechazo.getLimite())));
        grid.addRow(fila++, new Label("Saldo actual:"), new Label(textoSaldo(rechazo.getSaldo())));
        grid.addRow(fila++, new Label("Esta venta:"), new Label(CurrencyUtils.format(rechazo.getImporte())));
        grid.addRow(fila++, new Label("Se pasa del límite en:"), exceso);

        Label explicacion = new Label(autorizaLaSesion
                ? "Usted puede autorizar que el cliente supere su límite. Si no corresponde, cancele y cobre "
                + "con otra forma de pago."
                : "Para registrarla, un encargado tiene que autorizarla con su usuario y contraseña. "
                + "Si no corresponde, cancele y cobre con otra forma de pago.");
        explicacion.setWrapText(true);
        explicacion.setMaxWidth(420);

        VBox cuerpo = new VBox(12, grid, explicacion);

        if (!autorizaLaSesion) {

            GridPane credenciales = new GridPane();
            credenciales.setHgap(12);
            credenciales.setVgap(8);
            credenciales.getColumnConstraints().setAll(etiquetas, valores);

            txtUsuario.setPromptText("Usuario del encargado");
            txtUsuario.setMaxWidth(Double.MAX_VALUE);
            txtPassword.setPromptText("Contraseña");
            txtPassword.setMaxWidth(Double.MAX_VALUE);

            credenciales.addRow(0, new Label("Usuario:"), txtUsuario);
            credenciales.addRow(1, new Label("Contraseña:"), txtPassword);

            cuerpo.getChildren().add(credenciales);
        }

        lblError.getStyleClass().add("field-error-label");
        lblError.setWrapText(true);
        lblError.setMaxWidth(420);
        cuerpo.getChildren().add(lblError);

        return cuerpo;
    }

    /** "$ 1.500,00", "$ 200,00 a favor" o "$ 0,00". */
    static String textoSaldo(BigDecimal saldo) {
        return saldo.signum() < 0 ? CurrencyUtils.format(saldo.negate()) + " a favor" : CurrencyUtils.format(saldo);
    }

    /** @return true si se registró y la ventana se puede cerrar */
    private boolean registrar() {

        AutorizacionCredito autorizacion = autorizaLaSesion
                ? AutorizacionCredito.deLaSesion()
                : AutorizacionCredito.deEncargado(txtUsuario.getText(), txtPassword.getText());

        try {

            registrada = ventaService.registrar(pedido, autorizacion);
            return true;

        } catch (BusinessException ex) {

            // Credenciales inválidas, sin permiso, o la venta dejó de ser válida (stock, caja).
            lblError.setText(ex.getMessage());
            txtPassword.clear();
            return false;

        } catch (Exception ex) {

            ErroresInesperados.registrar("registrar la venta con límite de crédito autorizado", ex);
            lblError.setText("No se pudo registrar la venta. Si el problema persiste, comuníquese con soporte.");
            return false;
        }
    }
}
