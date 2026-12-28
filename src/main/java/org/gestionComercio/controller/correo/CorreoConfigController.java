package org.gestionComercio.controller.correo;

import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;
import org.gestionComercio.controller.base.AbstractController;
import org.gestionComercio.dto.correo.ConfiguracionCorreoDto;
import org.gestionComercio.enums.SeguridadCorreo;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.ConfiguracionCorreoService;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Controller;

/** Cuenta de correo del comercio, con la que se envían los códigos para recuperar la contraseña. */
@Controller
@RequiredArgsConstructor
@Scope("prototype")
public class CorreoConfigController extends AbstractController {

    @FXML
    private VBox panel;

    @FXML
    private CheckBox chkHabilitada;

    @FXML
    private TextField txtServidor;

    @FXML
    private ComboBox<SeguridadCorreo> cmbSeguridad;

    @FXML
    private TextField txtPuerto;

    @FXML
    private TextField txtUsuario;

    @FXML
    private PasswordField txtClave;

    @FXML
    private TextField txtRemitente;

    @FXML
    private TextField txtDestinatario;

    @FXML
    private Label lblEnviando;

    @FXML
    private Button btnProbar;

    @FXML
    private Button btnGuardar;

    private final ConfiguracionCorreoService servicio;
    private final SesionUsuario sesionUsuario;

    @Override
    protected void initializeComponents() {
        cmbSeguridad.getItems().setAll(SeguridadCorreo.values());
        txtDestinatario.setText(sesionUsuario.getUsuario().getEmail());
        execute(() -> mostrar(servicio.obtener()));
    }

    @Override
    protected void initializeEvents() {

        // Al cambiar la seguridad se propone su puerto, salvo que se haya escrito uno propio.
        cmbSeguridad.valueProperty().addListener((obs, anterior, nueva) -> {
            if (nueva != null && (txtPuerto.getText() == null || txtPuerto.getText().isBlank()
                    || anterior != null && txtPuerto.getText().equals(String.valueOf(anterior.getPuertoHabitual())))) {
                txtPuerto.setText(String.valueOf(nueva.getPuertoHabitual()));
            }
        });

        btnGuardar.setOnAction(e -> execute(() -> {
            mostrar(servicio.guardar(leer(), txtClave.getText()));
            success("La configuración del correo se guardó correctamente.");
        }));
        btnProbar.setOnAction(e -> probar());
    }

    private void mostrar(ConfiguracionCorreoDto config) {
        chkHabilitada.setSelected(config.habilitada());
        txtServidor.setText(config.servidor());
        cmbSeguridad.setValue(config.seguridad());
        txtPuerto.setText(String.valueOf(config.puerto() == null
                ? config.seguridad().getPuertoHabitual() : config.puerto()));
        txtUsuario.setText(config.usuario());
        txtRemitente.setText(config.remitente());
        txtClave.clear();
        txtClave.setPromptText(config.tieneClave() ? "Guardada. Complete sólo para cambiarla" : "");
    }

    private ConfiguracionCorreoDto leer() {

        String puerto = txtPuerto.getText() == null ? "" : txtPuerto.getText().strip();

        return new ConfiguracionCorreoDto(chkHabilitada.isSelected(), txtServidor.getText(),
                puerto.matches("\\d{1,5}") ? Integer.valueOf(puerto) : null, cmbSeguridad.getValue(),
                txtUsuario.getText(), txtRemitente.getText(), false);
    }

    /** En segundo plano: la conexión puede tardar varios segundos. */
    private void probar() {

        ConfiguracionCorreoDto datos = leer();
        String clave = txtClave.getText();
        String destinatario = txtDestinatario.getText();

        Task<Void> tarea = new Task<>() {
            @Override
            protected Void call() {
                servicio.probar(datos, clave, destinatario);
                return null;
            }
        };

        enviando(true);

        tarea.setOnSucceeded(e -> {
            enviando(false);
            success("Se envió un mensaje de prueba a " + destinatario + ". Verifique que haya llegado.");
        });
        tarea.setOnFailed(e -> {
            enviando(false);
            execute(() -> {
                throw tarea.getException() instanceof RuntimeException error ? error
                        : new BusinessException("No se pudo enviar la prueba.", tarea.getException());
            });
        });

        Thread hilo = new Thread(tarea, "probar-correo");
        hilo.setDaemon(true);
        hilo.start();
    }

    private void enviando(boolean enviando) {
        panel.setDisable(enviando);
        lblEnviando.setVisible(enviando);
    }
}
