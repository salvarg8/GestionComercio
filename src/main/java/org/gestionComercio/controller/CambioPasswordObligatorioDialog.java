package org.gestionComercio.controller;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.VBox;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ErroresInesperados;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.service.AuthenticationService;
import org.gestionComercio.util.dialog.Dialogs;
import org.gestionComercio.validation.PasswordPolicy;

import java.util.Objects;
import java.util.Optional;

/**
 * Pide una contraseña nueva a quien ingresa con una que no eligió (la inicial
 * del sistema o la que le asignó un administrador). Se muestra antes de iniciar
 * la sesión: si se cancela, no se ingresa.
 */
class CambioPasswordObligatorioDialog {

    private static final double ANCHO = 380;

    private final AuthenticationService authenticationService;
    private final String username;
    private final String passwordActual;

    private final PasswordField txtNueva = new PasswordField();
    private final PasswordField txtConfirmacion = new PasswordField();
    private final Label lblError = new Label();

    private Usuario actualizado;

    /** @param passwordActual la que se acaba de ingresar en el login: no se vuelve a pedir */
    CambioPasswordObligatorioDialog(AuthenticationService authenticationService,
                                    String username, String passwordActual) {
        this.authenticationService = authenticationService;
        this.username = username;
        this.passwordActual = passwordActual;
    }

    /** @return el usuario con la contraseña cambiada, o vacío si se canceló */
    Optional<Usuario> mostrar() {

        ButtonType cambiar = new ButtonType("Cambiar e ingresar", ButtonData.OK_DONE);

        Alert alert = Dialogs.crear(Dialogs.Tipo.ADVERTENCIA, "Elija una contraseña nueva", cuerpo(),
                Dialogs.CANCELAR, cambiar);

        Button botonCambiar = (Button) alert.getDialogPane().lookupButton(cambiar);
        botonCambiar.addEventFilter(ActionEvent.ACTION, event -> {
            if (!confirmar()) {
                event.consume();
            }
        });

        Platform.runLater(txtNueva::requestFocus);
        alert.showAndWait();

        return Optional.ofNullable(actualizado);
    }

    private VBox cuerpo() {

        Label explicacion = new Label("Para usar el sistema tiene que reemplazar la contraseña inicial "
                + "por una que sólo usted conozca.");
        explicacion.setWrapText(true);
        explicacion.setMaxWidth(ANCHO);

        Label ayuda = new Label("Mínimo " + PasswordPolicy.LONGITUD_MINIMA
                + " caracteres, distinta de la actual.");
        ayuda.setStyle("-fx-font-size: 11px; -fx-opacity: 0.75;");

        lblError.getStyleClass().add("field-error-label");
        lblError.setWrapText(true);
        lblError.setMaxWidth(ANCHO);

        return new VBox(12, explicacion,
                new VBox(5, new Label("Nueva contraseña *"), txtNueva, ayuda),
                new VBox(5, new Label("Confirmar nueva contraseña *"), txtConfirmacion),
                lblError);
    }

    /** @return true si se cambió y la ventana se puede cerrar */
    private boolean confirmar() {

        if (!Objects.equals(txtNueva.getText(), txtConfirmacion.getText())) {
            lblError.setText("La nueva contraseña y su confirmación no coinciden.");
            return false;
        }

        try {

            actualizado = authenticationService.cambiarPasswordPendiente(
                    username, passwordActual, txtNueva.getText());
            return true;

        } catch (ValidationException ex) {

            lblError.setText(ex.getValidationResult().getMessage());
            return false;

        } catch (BusinessException ex) {

            lblError.setText(ex.getMessage());
            return false;

        } catch (Exception ex) {

            ErroresInesperados.registrar("cambiar la contraseña al ingresar", ex);
            lblError.setText("No se pudo cambiar la contraseña. Si el problema persiste, comuníquese con soporte.");
            return false;
        }
    }
}
