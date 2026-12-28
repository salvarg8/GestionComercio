package org.gestionComercio.controller;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ErroresInesperados;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.service.RecuperacionPasswordService;
import org.gestionComercio.util.dialog.Dialogs;
import org.gestionComercio.validation.PasswordPolicy;

import java.util.Objects;
import java.util.Optional;

/**
 * "¿Olvidó su contraseña?": pide el usuario, le envía un código por email (o le
 * da un número de solicitud para soporte) y, con el código, deja elegir una
 * contraseña nueva. No inicia la sesión.
 */
class RecuperarPasswordDialog {

    private static final double ANCHO = 400;

    private final RecuperacionPasswordService servicio;

    private final TextField txtUsuario = new TextField();
    private final Label lblErrorPedido = etiquetaError();

    private final TextField txtSolicitud = new TextField();
    private final TextField txtCodigoEmail = new TextField();
    private final TextArea txtCodigoSoporte = new TextArea();
    private final PasswordField txtNueva = new PasswordField();
    private final PasswordField txtConfirmacion = new PasswordField();
    private final Label lblErrorCambio = etiquetaError();

    private boolean conSoporte;
    private boolean pedido;
    private boolean cambiada;

    RecuperarPasswordDialog(RecuperacionPasswordService servicio, String usuario) {
        this.servicio = servicio;
        txtUsuario.setText(usuario);
    }

    /** @return el usuario al que se le cambió la contraseña, o vacío si no se completó */
    Optional<String> mostrar() {

        pedir();

        if (pedido) {
            cambiar();
        }

        if (!cambiada) {
            return Optional.empty();
        }

        Dialogs.exito("Contraseña cambiada", "Ya puede ingresar con la contraseña nueva.");
        return Optional.of(usuario());
    }

    // ------------------------------------------------------------------
    // Pedir el código
    // ------------------------------------------------------------------

    private void pedir() {

        ButtonType soporte = new ButtonType("Pedir ayuda a soporte", ButtonData.LEFT);
        ButtonType enviar = new ButtonType("Enviar código", ButtonData.OK_DONE);

        Alert alert = Dialogs.crear(Dialogs.Tipo.INFORMACION, "Recuperar la contraseña", cuerpoPedido(),
                soporte, Dialogs.CANCELAR, enviar);
        // Su texto es más largo que el ancho común de los botones.
        ButtonBar.setButtonUniformSize(boton(alert, soporte), false);

        boton(alert, enviar).addEventFilter(ActionEvent.ACTION, evento -> {
            evento.consume();
            enviarPorEmail(alert);
        });

        boton(alert, soporte).addEventFilter(ActionEvent.ACTION, evento -> {
            try {
                txtSolicitud.setText(servicio.pedirASoporte(usuario()));
                conSoporte = true;
                pedido = true;
            } catch (RuntimeException ex) {
                evento.consume();
                lblErrorPedido.setText(mensaje(ex));
                ajustar(alert);
            }
        });

        Platform.runLater(txtUsuario::requestFocus);
        alert.showAndWait();
    }

    /** En segundo plano: sin internet, la conexión tarda unos segundos en fallar. */
    private void enviarPorEmail(Alert alert) {

        Node panel = alert.getDialogPane();
        panel.setDisable(true);
        lblErrorPedido.setText("Conectando con el servidor de correo…");
        String usuario = usuario();

        Thread hilo = new Thread(() -> {
            RuntimeException error = null;
            try {
                servicio.enviarCodigo(usuario);
            } catch (RuntimeException ex) {
                error = ex;
            }
            RuntimeException resultado = error;
            Platform.runLater(() -> {
                panel.setDisable(false);
                if (resultado != null) {
                    lblErrorPedido.setText(mensaje(resultado));
                    ajustar(alert);
                    return;
                }
                pedido = true;
                alert.close();
            });
        }, "pedir-codigo");
        hilo.setDaemon(true);
        hilo.start();
    }

    VBox cuerpoPedido() {
        return new VBox(12,
                texto("Le enviamos un código al email que tiene cargado en Mi perfil. Con ese código puede elegir "
                        + "una contraseña nueva."),
                new VBox(5, new Label("Usuario *"), txtUsuario),
                ayuda("¿No tiene un email cargado? Pídale a un administrador que le asigne una contraseña nueva. Si "
                        + "usted es el único administrador, use \"Pedir ayuda a soporte\"."),
                lblErrorPedido);
    }

    // ------------------------------------------------------------------
    // Elegir la contraseña nueva
    // ------------------------------------------------------------------

    private void cambiar() {

        ButtonType cambiar = new ButtonType("Cambiar contraseña", ButtonData.OK_DONE);

        Alert alert = Dialogs.crear(Dialogs.Tipo.INFORMACION, "Elija una contraseña nueva", cuerpoCambio(conSoporte),
                Dialogs.CANCELAR, cambiar);

        boton(alert, cambiar).addEventFilter(ActionEvent.ACTION, evento -> {
            if (!confirmar()) {
                evento.consume();
                ajustar(alert);
            }
        });

        Platform.runLater(conSoporte ? txtCodigoSoporte::requestFocus : txtCodigoEmail::requestFocus);
        alert.showAndWait();
    }

    VBox cuerpoCambio(boolean soporte) {

        VBox cuerpo = new VBox(12);

        if (soporte) {
            txtSolicitud.setEditable(false);
            txtCodigoSoporte.setPrefRowCount(3);
            txtCodigoSoporte.setWrapText(true);
            cuerpo.getChildren().addAll(
                    texto("Pásele a soporte su usuario (" + usuario() + ") y este número de solicitud. No le pase "
                            + "ninguna contraseña. Puede dejar esta ventana abierta mientras espera el código."),
                    new VBox(5, new Label("Número de solicitud"), txtSolicitud,
                            ayuda("Vale por 48 horas y para un solo cambio. Si cierra esta ventana hay que pedir "
                                    + "otro.")),
                    new VBox(5, new Label("Código que le dio soporte *"), txtCodigoSoporte));
        } else {
            cuerpo.getChildren().addAll(
                    texto("Si el usuario " + usuario() + " está activo y tiene un email cargado, le enviamos un "
                            + "código. Puede tardar unos minutos; revise también el correo no deseado."),
                    new VBox(5, new Label("Código recibido *"), txtCodigoEmail,
                            ayuda("Vence a los 15 minutos y sirve una sola vez.")));
        }

        cuerpo.getChildren().addAll(
                new VBox(5, new Label("Nueva contraseña *"), txtNueva,
                        ayuda("Mínimo " + PasswordPolicy.LONGITUD_MINIMA + " caracteres.")),
                new VBox(5, new Label("Confirmar nueva contraseña *"), txtConfirmacion),
                lblErrorCambio);

        return cuerpo;
    }

    /** @return true si se cambió y la ventana se puede cerrar */
    private boolean confirmar() {

        if (!Objects.equals(txtNueva.getText(), txtConfirmacion.getText())) {
            lblErrorCambio.setText("La nueva contraseña y su confirmación no coinciden.");
            return false;
        }

        try {
            if (conSoporte) {
                servicio.cambiarConSoporte(usuario(), txtCodigoSoporte.getText(), txtNueva.getText());
            } else {
                servicio.cambiarConCodigo(usuario(), txtCodigoEmail.getText(), txtNueva.getText());
            }
            cambiada = true;
            return true;
        } catch (RuntimeException ex) {
            lblErrorCambio.setText(mensaje(ex));
            return false;
        }
    }

    // ------------------------------------------------------------------

    private static String mensaje(RuntimeException ex) {

        if (ex instanceof ValidationException validacion) {
            return validacion.getValidationResult().getMessage();
        }
        if (ex instanceof BusinessException) {
            return ex.getMessage();
        }

        ErroresInesperados.registrar("recuperar la contraseña", ex);
        return "No se pudo completar la operación. Si el problema persiste, comuníquese con soporte.";
    }

    private String usuario() {
        return txtUsuario.getText() == null ? "" : txtUsuario.getText().strip();
    }

    private static Button boton(Alert alert, ButtonType tipo) {
        return (Button) alert.getDialogPane().lookupButton(tipo);
    }

    /** El mensaje de error puede ocupar varios renglones: la ventana crece para mostrarlo. */
    private static void ajustar(Alert alert) {
        alert.getDialogPane().getScene().getWindow().sizeToScene();
    }

    private static Label texto(String texto) {
        Label etiqueta = new Label(texto);
        etiqueta.setWrapText(true);
        etiqueta.setMaxWidth(ANCHO);
        return etiqueta;
    }

    private static Label ayuda(String texto) {
        Label etiqueta = texto(texto);
        etiqueta.setStyle("-fx-font-size: 11px; -fx-opacity: 0.75;");
        return etiqueta;
    }

    private static Label etiquetaError() {
        Label etiqueta = texto("");
        etiqueta.getStyleClass().add("field-error-label");
        return etiqueta;
    }
}
