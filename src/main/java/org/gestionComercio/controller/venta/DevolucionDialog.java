package org.gestionComercio.controller.venta;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.HPos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import org.gestionComercio.dto.venta.DetalleVentaDto;
import org.gestionComercio.dto.venta.DevolucionDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ErroresInesperados;
import org.gestionComercio.service.DevolucionService;
import org.gestionComercio.util.CantidadUtils;
import org.gestionComercio.util.dialog.Dialogs;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Carga de una devolución: cuánto se devuelve de cada producto, si vuelve al
 * stock, el motivo y si se devuelve el dinero o queda para un cambio. Muestra
 * lo que le corresponde al cliente a medida que se carga.
 *
 * <p>Si el servicio la rechaza, el mensaje se muestra en la misma ventana, sin
 * cerrarla.
 */
class DevolucionDialog {

    private static final double ANCHO = 640;
    private static final int RENGLONES_VISIBLES = 8;

    /** Los controles de un renglón de la venta. */
    private record Fila(DetalleVentaDto renglon, TextField cantidad, CheckBox stock) {
    }

    private final DevolucionService devolucionService;
    private final VentaDto venta;
    private final boolean admiteCambio;
    private final FormularioDevolucion formulario;

    private final List<Fila> filas = new ArrayList<>();
    private final RadioButton rbDinero = new RadioButton("Devolver el importe");
    private final RadioButton rbCambio = new RadioButton("Cambio: usarlo en una venta nueva");
    private final TextField txtMotivo = new TextField();
    private final Label lblImporte = new Label();
    private final Label lblEfectos = new Label();
    private final Label lblError = new Label();

    private Button botonRegistrar;
    private DevolucionDto registrada;

    /**
     * @param venta       de {@code VentaService.obtener}
     * @param puedeVender si el usuario puede usar el punto de venta ({@link PermisoCodigo#VENTA_CREAR}):
     *                    sin él no se ofrece el cambio
     */
    DevolucionDialog(DevolucionService devolucionService, VentaDto venta, boolean puedeVender) {
        this.devolucionService = devolucionService;
        this.venta = venta;
        this.admiteCambio = puedeVender && venta.getFormaPago() != FormaPago.CUENTA_CORRIENTE;
        this.formulario = new FormularioDevolucion(venta);
    }

    /** @return la devolución registrada, o vacío si se canceló */
    Optional<DevolucionDto> mostrar() {

        ButtonType registrar = new ButtonType("Registrar devolución", ButtonData.OK_DONE);
        Alert alert = Dialogs.crear(Dialogs.Tipo.CONFIRMACION, "Devolver productos de " + venta.getComprobante(),
                cuerpo(), Dialogs.CANCELAR, registrar);

        botonRegistrar = (Button) alert.getDialogPane().lookupButton(registrar);
        // Mueve stock y dinero: Enter en un campo no la registra.
        botonRegistrar.setDefaultButton(false);
        botonRegistrar.addEventFilter(ActionEvent.ACTION, e -> {
            if (!registrar()) {
                e.consume();
            }
        });

        actualizar();
        filas.stream().findFirst().ifPresent(f -> Platform.runLater(f.cantidad()::requestFocus));

        Optional<ButtonType> respuesta = alert.showAndWait();
        return respuesta.isPresent() && respuesta.get() == registrar
                ? Optional.ofNullable(registrada) : Optional.empty();
    }

    VBox cuerpo() {

        ScrollPane productos = new ScrollPane(renglones());
        productos.setFitToWidth(true);
        productos.setPrefViewportHeight(40.0 * (Math.min(filas.size(), RENGLONES_VISIBLES) + 1));

        Button todo = new Button("Devolver todo lo que queda");
        todo.getStyleClass().add("btn-secondary");
        todo.setOnAction(e -> filas.forEach(f ->
                f.cantidad().setText(CantidadUtils.formatearEditable(formulario.queda(f.renglon())))));

        ToggleGroup destino = new ToggleGroup();
        rbDinero.setToggleGroup(destino);
        rbCambio.setToggleGroup(destino);
        rbDinero.setSelected(true);
        rbCambio.setVisible(admiteCambio);
        rbCambio.setManaged(admiteCambio);
        destino.selectedToggleProperty().addListener((obs, o, n) -> actualizar());

        txtMotivo.setPromptText("Ej.: talle equivocado, producto fallado");
        txtMotivo.setTextFormatter(new TextFormatter<String>(cambio ->
                cambio.getControlNewText().length() <= VentaFormato.MOTIVO_MAX ? cambio : null));
        txtMotivo.textProperty().addListener((obs, o, n) -> actualizar());

        lblImporte.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");
        lblEfectos.setWrapText(true);
        lblEfectos.setMaxWidth(ANCHO);
        lblError.getStyleClass().add("field-error-label");
        lblError.setWrapText(true);
        lblError.setMaxWidth(ANCHO);

        VBox contenido = new VBox(10, productos, todo, new Label("Motivo:"), txtMotivo, rbDinero, rbCambio,
                lblImporte, lblEfectos, lblError);
        contenido.setPrefWidth(ANCHO);
        return contenido;
    }

    private GridPane renglones() {

        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(8);
        grid.setStyle("-fx-padding: 8;");
        grid.addRow(0, titulo("Producto"), titulo("Vendido"), titulo("Ya devuelto"), titulo("Devuelve"),
                titulo("Vuelve al stock"));

        for (DetalleVentaDto renglon : venta.getDetalles()) {

            if (formulario.queda(renglon).signum() <= 0) {
                continue;
            }

            TextField cantidad = new TextField();
            cantidad.setPromptText("0");
            cantidad.setPrefColumnCount(6);
            CheckBox stock = new CheckBox();
            stock.setSelected(true);
            cantidad.textProperty().addListener((obs, o, n) -> actualizar());
            stock.selectedProperty().addListener((obs, o, n) -> actualizar());

            Label producto = new Label(renglon.getProductoNombre());
            producto.setWrapText(true);
            producto.setMaxWidth(240);

            grid.addRow(filas.size() + 1, producto,
                    new Label(VentaFormato.cantidad(renglon.getCantidad(), renglon.getProductoUnidadMedida())),
                    new Label(VentaFormato.cantidad(
                            formulario.yaDevuelta(renglon), renglon.getProductoUnidadMedida())),
                    cantidad, stock);
            GridPane.setHalignment(stock, HPos.CENTER);
            filas.add(new Fila(renglon, cantidad, stock));
        }

        return grid;
    }

    private static Label titulo(String texto) {
        Label titulo = new Label(texto);
        titulo.setStyle("-fx-font-weight: bold;");
        return titulo;
    }

    /** Vuelve a leer lo cargado y muestra cuánto se devuelve; el botón se habilita con todo completo. */
    private void actualizar() {

        String error = "";

        for (Fila f : filas) {
            try {
                formulario.cargar(f.renglon(), f.cantidad().getText(), f.stock().isSelected());
            } catch (IllegalArgumentException e) {
                error = error.isEmpty() ? e.getMessage() : error;
            }
        }

        formulario.paraCambio(rbCambio.isSelected());

        BigDecimal importe = formulario.importe();
        lblImporte.setText("Le corresponden al cliente: " + VentaFormato.importe(importe));
        lblEfectos.setText(formulario.efectos());
        lblError.setText(error);

        if (botonRegistrar != null) {
            botonRegistrar.setDisable(!error.isEmpty() || formulario.vacio() || txtMotivo.getText() == null
                    || txtMotivo.getText().isBlank());
        }
    }

    /** @return true si se registró y la ventana se puede cerrar */
    private boolean registrar() {
        try {
            registrada = devolucionService.registrar(formulario.pedido(txtMotivo.getText()));
            return true;
        } catch (BusinessException ex) {
            lblError.setText(ex.getMessage());
            return false;
        } catch (Exception ex) {
            ErroresInesperados.registrar("registrar la devolución", ex);
            lblError.setText("No se pudo registrar la devolución. Si el problema persiste, comuníquese con soporte.");
            return false;
        }
    }

}
