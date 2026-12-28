package org.gestionComercio.controller;

import javafx.fxml.FXML;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import org.gestionComercio.config.VersionAplicacion;
import org.gestionComercio.controller.base.AbstractController;
import org.gestionComercio.entity.Permiso;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.exception.AuthenticationException;
import org.gestionComercio.licencia.EstadoLicencia;
import org.gestionComercio.licencia.PermisosLicencia;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.navigation.Navigator;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.AuthenticationService;
import org.gestionComercio.service.LicenciaService;
import org.gestionComercio.service.RecuperacionPasswordService;
import org.gestionComercio.util.dialog.Dialogs;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@Scope("prototype")
public class LoginController extends AbstractController {

    @FXML
    private TextField txtUsuario;

    @FXML
    private PasswordField txtPassword;

    @FXML
    private TextField txtPasswordVisible;

    @FXML
    private CheckBox chkMostrarNoMostrarContraseña;

    @FXML
    private Label lblVersion;

    private final AuthenticationService authenticationService;
    private final SesionUsuario sesionUsuario;
    private final Navigator navigator;
    private final LicenciaService licenciaService;
    private final RecuperacionPasswordService recuperacionPassword;

    public LoginController(
            AuthenticationService authenticationService,
            SesionUsuario sesionUsuario,
            Navigator navigator,
            LicenciaService licenciaService,
            RecuperacionPasswordService recuperacionPassword) {

        this.authenticationService = authenticationService;
        this.sesionUsuario = sesionUsuario;
        this.navigator = navigator;
        this.licenciaService = licenciaService;
        this.recuperacionPassword = recuperacionPassword;
    }

    @FXML
    protected void initializeBindings() {
        txtPasswordVisible.textProperty().bindBidirectional(txtPassword.textProperty());

        lblVersion.setText(VersionAplicacion.texto());
    }

    @Override
    public void onShow() {
        txtUsuario.requestFocus();
    }

    /**
     * Método invocado desde el botón Ingresar.
     */
    @FXML
    private void ingresar() {

        try {
            Optional<EstadoLicencia> licencia = performLogin(txtUsuario.getText(), txtPassword.getText());

            if (licencia.isEmpty()) {
                // Canceló el cambio de contraseña: sigue en el login, sin sesión.
                txtPassword.clear();
                txtPassword.requestFocus();
                return;
            }
            avisarLicencia(licencia.get());

        } catch (AuthenticationException e) {

            txtPassword.clear();
            txtPassword.requestFocus();

            Dialogs.error("No se pudo iniciar sesión", e.getMessage());
        }
    }

    @FXML
    private void recuperarPassword() {
        new RecuperarPasswordDialog(recuperacionPassword, txtUsuario.getText()).mostrar().ifPresent(usuario -> {
            txtUsuario.setText(usuario);
            txtPassword.clear();
            txtPassword.requestFocus();
        });
    }

    /**
     * Lógica de autenticación. Con el cambio de contraseña pendiente no se
     * inicia la sesión hasta completarlo.
     *
     * @return el estado de la licencia, o vacío si no se ingresó porque se canceló el cambio
     */
    Optional<EstadoLicencia> performLogin(String username, String password) {

        Usuario usuario = authenticationService.authenticate(username, password);

        if (authenticationService.debeCambiarPassword(usuario, password)) {
            Optional<Usuario> actualizado = pedirPasswordNueva(username, password);
            if (actualizado.isEmpty()) {
                return Optional.empty();
            }
            usuario = actualizado.get();
        }

        // Sin una licencia que permita operar, la sesión queda con los permisos de consulta.
        EstadoLicencia licencia = licenciaService.verificarAlIniciarSesion();

        sesionUsuario.iniciarSesion(usuario, PermisosLicencia.habilitados(obtenerPermisos(usuario), licencia));

        navigator.navigate(AppView.DASHBOARD);

        return Optional.of(licencia);
    }

    /** Muestra la ventana del cambio obligatorio. Vacío si se canceló. */
    Optional<Usuario> pedirPasswordNueva(String username, String password) {
        return new CambioPasswordObligatorioDialog(authenticationService, username, password).mostrar();
    }

    /** Al quedar en modo sólo consulta se avisa una vez, al entrar; los demás avisos están en Inicio. */
    private static void avisarLicencia(EstadoLicencia licencia) {
        if (!licencia.permiteOperar()) {
            Dialogs.advertencia(licencia.situacion().getDescripcion(), licencia.mensaje());
        }
    }

    private Set<PermisoCodigo> obtenerPermisos(Usuario usuario) {
        if (usuario.getRol() == null || usuario.getRol().getPermisos() == null) {
            return Collections.emptySet();
        }

        return usuario.getRol().getPermisos().stream()
                .map(Permiso::getCodigo)
                .collect(Collectors.toSet());
    }

    /**
     * Muestra u oculta la contraseña.
     */
    @FXML
    private void mostrarNoMostrarContraseña() {

        boolean mostrar = chkMostrarNoMostrarContraseña.isSelected();

        txtPassword.setVisible(!mostrar);
        txtPassword.setManaged(!mostrar);

        txtPasswordVisible.setVisible(mostrar);
        txtPasswordVisible.setManaged(mostrar);

        if (mostrar) {
            txtPasswordVisible.requestFocus();
            txtPasswordVisible.positionCaret(txtPasswordVisible.getText().length());
        } else {
            txtPassword.requestFocus();
            txtPassword.positionCaret(txtPassword.getText().length());
        }
    }
}