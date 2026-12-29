package org.gestionComercio.controller.conexion;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.gestionComercio.config.conexion.DatosConexion;
import org.gestionComercio.exception.ErroresInesperados;
import org.gestionComercio.util.dialog.Dialogs;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Se muestra al arrancar cuando no se puede conectar con la base de datos:
 * explica el problema y, en producción, permite corregir los datos de conexión
 * y volver a intentar sin cerrar la aplicación.
 */
public final class ConexionDialog {

    private static final double ANCHO = 380;

    /** Intenta conectar con los datos dados; se llama fuera del hilo de JavaFX. */
    @FunctionalInterface
    public interface Conector {

        /** Devuelve vacío si conectó, o el mensaje para el usuario si no. */
        Optional<String> conectar(DatosConexion datos);
    }

    private final Label lblMensaje = new Label();
    private final Label lblEstado = new Label();

    private final TextField txtServidor = new TextField();
    private final TextField txtPuerto = new TextField();
    private final TextField txtBase = new TextField();
    private final TextField txtUsuario = new TextField();
    private final PasswordField txtContrasena = new PasswordField();

    private final boolean editable;
    private boolean conectando;

    private ConexionDialog(boolean editable) {
        this.editable = editable;
    }

    /**
     * Muestra el diálogo hasta que se logra conectar (devuelve true) o el usuario
     * elige salir (false).
     *
     * @param editable true para mostrar los datos de conexión y poder corregirlos;
     *                 false sólo permite reintentar con la misma configuración
     * @param archivo  dónde se guardan los datos (sólo se muestra como referencia)
     */
    public static boolean mostrar(String mensaje, DatosConexion datos, boolean editable,
                                  Path archivo, Conector conector) {
        return new ConexionDialog(editable).abrir(mensaje, datos, archivo, conector);
    }

    private boolean abrir(String mensaje, DatosConexion datos, Path archivo, Conector conector) {

        ButtonType salir = new ButtonType("Salir", ButtonData.CANCEL_CLOSE);
        ButtonType conectar = new ButtonType(editable ? "Guardar y conectar" : "Reintentar", ButtonData.OK_DONE);

        Alert alert = Dialogs.crear(Dialogs.Tipo.ERROR, "No se puede conectar con la base de datos",
                cuerpo(mensaje, datos, archivo), salir, conectar);

        Node botonConectar = alert.getDialogPane().lookupButton(conectar);
        Node botonSalir = alert.getDialogPane().lookupButton(salir);

        botonConectar.addEventFilter(ActionEvent.ACTION, evento -> {
            // El diálogo se cierra sólo cuando conecta.
            evento.consume();
            intentar(alert, conectar, List.of(botonConectar, botonSalir), conector);
        });

        // Mientras se conecta no se puede cerrar (Spring está arrancando en otro hilo).
        alert.setOnCloseRequest(evento -> {
            if (conectando) {
                evento.consume();
            }
        });

        return alert.showAndWait().filter(conectar::equals).isPresent();
    }

    private VBox cuerpo(String mensaje, DatosConexion datos, Path archivo) {

        estiloMensaje(lblMensaje, "dialog-message");
        lblMensaje.setText(mensaje);

        estiloMensaje(lblEstado, "field-error-label");
        lblEstado.setVisible(false);
        lblEstado.setManaged(false);

        VBox cuerpo = new VBox(12, lblMensaje);

        if (editable) {
            cuerpo.getChildren().add(formulario(datos));

            Label lblArchivo = new Label("Los datos se guardan en " + archivo.toAbsolutePath() + ".");
            estiloMensaje(lblArchivo, "form-hint");
            cuerpo.getChildren().add(lblArchivo);
        }

        cuerpo.getChildren().add(lblEstado);
        return cuerpo;
    }

    private GridPane formulario(DatosConexion datos) {

        txtServidor.setText(datos.servidor());
        txtServidor.setPromptText("Nombre o IP de la PC servidor");
        txtPuerto.setText(String.valueOf(datos.puerto()));
        txtBase.setText(datos.base());
        txtUsuario.setText(datos.usuario());
        txtContrasena.setText(datos.contrasena());

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);

        ColumnConstraints etiquetas = new ColumnConstraints();
        etiquetas.setMinWidth(Region.USE_PREF_SIZE);
        ColumnConstraints campos = new ColumnConstraints();
        campos.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().addAll(etiquetas, campos);

        agregar(grid, 0, "Servidor", txtServidor);
        agregar(grid, 1, "Puerto", txtPuerto);
        agregar(grid, 2, "Base de datos", txtBase);
        agregar(grid, 3, "Usuario", txtUsuario);
        agregar(grid, 4, "Contraseña", txtContrasena);

        return grid;
    }

    private static void agregar(GridPane grid, int fila, String etiqueta, Control campo) {
        campo.setMaxWidth(Double.MAX_VALUE);
        grid.addRow(fila, new Label(etiqueta), campo);
    }

    private void intentar(Alert alert, ButtonType conectar, List<Node> botones, Conector conector) {

        DatosConexion datos;
        if (editable) {
            Optional<String> error = validar();
            if (error.isPresent()) {
                mostrarEstado(error.get(), true);
                return;
            }
            datos = leerFormulario();
        } else {
            datos = null;
        }

        conectando = true;
        botones.forEach(boton -> boton.setDisable(true));
        List.of(txtServidor, txtPuerto, txtBase, txtUsuario, txtContrasena).forEach(c -> c.setDisable(true));
        mostrarEstado("Conectando…", false);

        Thread hilo = new Thread(() -> {
            Optional<String> resultado;
            try {
                resultado = conector.conectar(datos);
            } catch (RuntimeException ex) {
                ErroresInesperados.registrar("iniciar la aplicación desde la pantalla de conexión", ex);
                resultado = Optional.of("No se pudo iniciar la aplicación: " + ex.getMessage());
            }
            Optional<String> error = resultado;
            Platform.runLater(() -> terminar(alert, conectar, botones, error));
        }, "conexion-base-datos");
        hilo.setDaemon(true);
        hilo.start();
    }

    private void terminar(Alert alert, ButtonType conectar, List<Node> botones, Optional<String> error) {

        conectando = false;

        if (error.isEmpty()) {
            alert.setResult(conectar);
            alert.close();
            return;
        }

        botones.forEach(boton -> boton.setDisable(false));
        List.of(txtServidor, txtPuerto, txtBase, txtUsuario, txtContrasena).forEach(c -> c.setDisable(false));
        lblMensaje.setText(error.get());
        lblEstado.setVisible(false);
        lblEstado.setManaged(false);
    }

    private Optional<String> validar() {

        if (txtServidor.getText().isBlank()) {
            return Optional.of("Completá el servidor.");
        }
        int puerto;
        try {
            puerto = Integer.parseInt(txtPuerto.getText().trim());
        } catch (NumberFormatException ex) {
            puerto = 0;
        }
        if (puerto < 1 || puerto > 65535) {
            return Optional.of("El puerto debe ser un número entre 1 y 65535.");
        }
        if (txtBase.getText().isBlank()) {
            return Optional.of("Completá la base de datos.");
        }
        if (txtUsuario.getText().isBlank()) {
            return Optional.of("Completá el usuario.");
        }
        return Optional.empty();
    }

    private DatosConexion leerFormulario() {
        return new DatosConexion(
                txtServidor.getText().trim(),
                Integer.parseInt(txtPuerto.getText().trim()),
                txtBase.getText().trim(),
                txtUsuario.getText().trim(),
                txtContrasena.getText());
    }

    private void mostrarEstado(String texto, boolean esError) {
        lblEstado.getStyleClass().removeAll("field-error-label", "form-hint");
        lblEstado.getStyleClass().add(esError ? "field-error-label" : "form-hint");
        lblEstado.setText(texto);
        lblEstado.setVisible(true);
        lblEstado.setManaged(true);
    }

    private static void estiloMensaje(Label label, String clase) {
        label.getStyleClass().add(clase);
        label.setWrapText(true);
        label.setMaxWidth(ANCHO);
        label.setPrefWidth(ANCHO);
        label.setMinHeight(Region.USE_PREF_SIZE);
    }
}
