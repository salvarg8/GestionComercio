package org.gestionComercio.controller.perfil;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import lombok.RequiredArgsConstructor;
import org.gestionComercio.controller.base.AbstractController;
import org.gestionComercio.dto.usuario.UsuarioDto;
import org.gestionComercio.service.UsuarioService;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Controller;

/**
 * Mi perfil: cada usuario ve sus datos y cambia su teléfono y su email. El
 * resto (nombre, usuario, documento, rol) lo maneja un administrador.
 */
@Controller
@RequiredArgsConstructor
@Scope("prototype")
public class MiPerfilController extends AbstractController {

    private final UsuarioService usuarioService;

    @FXML
    private TextField txtNombre;

    @FXML
    private TextField txtUsuario;

    @FXML
    private TextField txtDocumento;

    @FXML
    private TextField txtRol;

    @FXML
    private TextField txtTelefono;

    @FXML
    private TextField txtEmail;

    @FXML
    private Button btnGuardar;

    @Override
    protected void initializeComponents() {
        execute(() -> mostrar(usuarioService.miPerfil()));
        txtTelefono.requestFocus();
    }

    @Override
    protected void initializeEvents() {
        btnGuardar.setOnAction(e -> guardar());
    }

    private void mostrar(UsuarioDto perfil) {

        txtNombre.setText(perfil.getNombre() + " " + perfil.getApellido());
        txtUsuario.setText(perfil.getUsuario());
        txtDocumento.setText(perfil.getTipoDocumento() == null
                ? perfil.getDocumento()
                : perfil.getTipoDocumento() + " " + perfil.getDocumento());
        txtRol.setText(perfil.getRolNombre());
        txtTelefono.setText(perfil.getTelefono());
        txtEmail.setText(perfil.getEmail());
    }

    private void guardar() {

        execute(() -> {
            mostrar(usuarioService.actualizarMiPerfil(txtTelefono.getText(), txtEmail.getText()));
            success("Sus datos se guardaron correctamente.");
        });
    }
}
