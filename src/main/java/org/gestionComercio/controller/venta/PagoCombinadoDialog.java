package org.gestionComercio.controller.venta;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.HPos;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.gestionComercio.dto.venta.CreditoDevolucion;
import org.gestionComercio.dto.venta.PagoVentaDto;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.util.dialog.Dialogs;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * Reparte el total de una venta entre varias formas de pago: se agregan y se
 * quitan pagos hasta cubrirlo. El importe propone siempre lo que falta, así
 * que el último pago se agrega con Enter.
 */
class PagoCombinadoDialog {

    private static final double ANCHO = 420;

    private final BigDecimal total;
    private final PagosCombinados pagos;

    private final ComboBox<FormaPago> cmbFormaPago = new ComboBox<>();
    private final TextField txtImporte = new TextField();
    private final Button btnAgregar = new Button("Agregar");
    private final VBox lista = new VBox(6);
    private final Label lblFalta = new Label();
    private final GridPane panelEfectivo = grilla();
    private final TextField txtPagaCon = new TextField();
    private final Label lblVuelto = new Label();
    private final Label lblError = new Label();

    /** Busca el crédito de una devolución por su número. */
    private final Function<Long, CreditoDevolucion> buscarCredito;
    private final TextField txtDevolucion = new TextField();
    private final Button btnDevolucion = new Button("Usar devolución");

    private Button botonRegistrar;

    /** @param credito el de un cambio recién hecho, que ya queda cargado; null si no hay */
    PagoCombinadoDialog(BigDecimal total, List<FormaPago> formas, CreditoDevolucion credito,
                        Function<Long, CreditoDevolucion> buscarCredito) {
        this.buscarCredito = buscarCredito;
        this.total = total;
        this.pagos = new PagosCombinados(total);
        cmbFormaPago.getItems().setAll(formas);
        cmbFormaPago.setValue(formas.get(0));

        if (credito != null) {
            pagos.usarCredito(credito);
        }
    }

    /**
     * Muestra la ventana y espera a que se cierre.
     *
     * @return los pagos que cubren el total, o vacío si se canceló
     */
    Optional<PagosCombinados> mostrar() {

        ButtonType registrar = new ButtonType("Registrar venta", ButtonData.OK_DONE);

        Alert alert = Dialogs.crear(Dialogs.Tipo.CONFIRMACION, "Combinar formas de pago",
                formulario(), Dialogs.CANCELAR, registrar);

        botonRegistrar = (Button) alert.getDialogPane().lookupButton(registrar);

        btnAgregar.setOnAction(e -> agregar());
        txtImporte.setOnAction(e -> agregar());
        btnDevolucion.setOnAction(e -> usarDevolucion());
        txtDevolucion.setOnAction(e -> usarDevolucion());
        txtPagaCon.textProperty().addListener((obs, o, n) -> actualizar());

        // Enter en "paga con" registra la venta, sólo si ya está todo cubierto.
        txtPagaCon.setOnAction(e -> botonRegistrar.fire());

        // Enter en otro control no cierra la ventana con pagos incompletos.
        botonRegistrar.addEventFilter(ActionEvent.ACTION, e -> {
            if (!actualizar()) {
                e.consume();
            }
        });

        refrescar();
        Platform.runLater(this::enfocarImporte);

        Optional<ButtonType> resultado = alert.showAndWait();

        return resultado.isPresent() && resultado.get() == registrar ? Optional.of(pagos) : Optional.empty();
    }

    private VBox formulario() {

        Label lblTotal = new Label(VentaFormato.importe(total));
        lblTotal.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");
        lblFalta.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");

        GridPane totales = grilla();
        totales.addRow(0, new Label("Total de la venta:"), lblTotal);
        totales.addRow(1, new Label("Falta cubrir:"), lblFalta);

        txtImporte.setPrefColumnCount(9);
        txtImporte.setAlignment(Pos.CENTER_RIGHT);
        btnAgregar.getStyleClass().add("btn-secondary");
        cmbFormaPago.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(cmbFormaPago, Priority.ALWAYS);

        HBox nuevo = new HBox(8, cmbFormaPago, txtImporte, btnAgregar);
        nuevo.setAlignment(Pos.CENTER_LEFT);

        txtPagaCon.setPromptText("Importe recibido");
        txtPagaCon.setAlignment(Pos.CENTER_RIGHT);
        lblVuelto.setStyle("-fx-font-weight: bold;");
        panelEfectivo.addRow(0, new Label("Paga el efectivo con:"), txtPagaCon);
        panelEfectivo.addRow(1, new Label("Vuelto:"), lblVuelto);

        lblError.getStyleClass().add("field-error-label");
        lblError.setWrapText(true);
        lblError.setMaxWidth(ANCHO);

        txtDevolucion.setPromptText("N° de devolución");
        txtDevolucion.setPrefColumnCount(10);
        btnDevolucion.getStyleClass().add("btn-secondary");
        HBox devolucion = new HBox(8, txtDevolucion, btnDevolucion);

        VBox contenido = new VBox(12, totales, nuevo, devolucion, lista, panelEfectivo, lblError);
        contenido.setPrefWidth(ANCHO);
        return contenido;
    }

    private static GridPane grilla() {

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(6);

        ColumnConstraints valores = new ColumnConstraints();
        valores.setHgrow(Priority.ALWAYS);
        valores.setHalignment(HPos.RIGHT);
        grid.getColumnConstraints().setAll(new ColumnConstraints(), valores);

        return grid;
    }

    private void agregar() {

        try {
            pagos.agregar(cmbFormaPago.getValue(), txtImporte.getText());
        } catch (IllegalArgumentException e) {
            lblError.setText(e.getMessage());
            enfocarImporte();
            return;
        }

        proponerOtraForma();
        refrescar();

        if (!pagos.completo()) {
            enfocarImporte();
        } else if (pagos.efectivo().signum() > 0) {
            txtPagaCon.requestFocus();
        } else {
            botonRegistrar.requestFocus();
        }
    }

    /** La siguiente forma de pago que todavía no se usó. */
    /** Suma a los pagos lo que el cliente tiene a favor por una devolución. */
    private void usarDevolucion() {

        String numero = txtDevolucion.getText() == null ? "" : txtDevolucion.getText().trim();

        try {
            if (!numero.matches("\\d{1,18}")) {
                throw new IllegalArgumentException("Escriba el número de la devolución.");
            }
            pagos.usarCredito(buscarCredito.apply(Long.valueOf(numero)));
        } catch (IllegalArgumentException | BusinessException e) {
            lblError.setText(e.getMessage());
            return;
        }

        txtDevolucion.clear();
        refrescar();

        if (pagos.completo()) {
            botonRegistrar.requestFocus();
        } else {
            enfocarImporte();
        }
    }

    private void proponerOtraForma() {
        cmbFormaPago.getItems().stream()
                .filter(f -> pagos.pagos().stream().noneMatch(p -> p.formaPago() == f))
                .findFirst()
                .ifPresent(cmbFormaPago::setValue);
    }

    /** Muestra los pagos cargados y propone lo que falta. */
    private void refrescar() {

        lista.getChildren().clear();

        List<PagoVentaDto> cargados = pagos.pagos();

        for (int i = 0; i < cargados.size(); i++) {
            lista.getChildren().add(renglon(cargados.get(i), i));
        }

        boolean completo = pagos.completo();

        lblFalta.setText(VentaFormato.importe(pagos.falta()));
        txtImporte.setText(completo ? "" : importeEditable(pagos.falta()));
        cmbFormaPago.setDisable(completo);
        txtImporte.setDisable(completo);
        btnAgregar.setDisable(completo);
        txtDevolucion.setDisable(completo);
        btnDevolucion.setDisable(completo);

        boolean efectivo = pagos.efectivo().signum() > 0;
        panelEfectivo.setVisible(efectivo);
        panelEfectivo.setManaged(efectivo);

        if (!efectivo) {
            txtPagaCon.clear();
        }

        actualizar();

        // La ventana crece con cada pago.
        if (lista.getScene() != null && lista.getScene().getWindow() != null) {
            lista.getScene().getWindow().sizeToScene();
        }
    }

    private HBox renglon(PagoVentaDto pago, int posicion) {

        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);

        Button quitar = new Button("Quitar");
        quitar.getStyleClass().add("btn-secondary");
        quitar.setOnAction(e -> {
            pagos.quitar(posicion);
            refrescar();
            enfocarImporte();
        });

        HBox renglon = new HBox(12, new Label(pago.formaPago().getDescripcion()
                        + (pago.devolucionId() == null ? "" : " N° " + pago.devolucionId())), espacio,
                new Label(VentaFormato.importe(pago.importe())), quitar);
        renglon.setAlignment(Pos.CENTER_LEFT);
        return renglon;
    }

    /**
     * Recalcula el vuelto y habilita o no el registro.
     *
     * @return true si los pagos cubren el total y lo recibido en efectivo alcanza
     */
    private boolean actualizar() {

        String error = "";

        try {
            pagos.recibir(txtPagaCon.getText());
        } catch (IllegalArgumentException e) {
            error = e.getMessage();
        }

        BigDecimal vuelto = pagos.vuelto();
        lblVuelto.setText(vuelto == null ? "—" : VentaFormato.importe(vuelto));
        lblError.setText(error);

        boolean listo = pagos.completo() && error.isEmpty();
        botonRegistrar.setDisable(!listo);
        return listo;
    }

    private void enfocarImporte() {
        txtImporte.requestFocus();
        txtImporte.selectAll();
    }

    /** "1500,50": sin signo ni separador de miles, para poder corregirlo. */
    static String importeEditable(BigDecimal importe) {
        return importe.stripTrailingZeros().scale() <= 0
                ? importe.toBigInteger().toString()
                : importe.setScale(2).toPlainString().replace('.', ',');
    }
}
