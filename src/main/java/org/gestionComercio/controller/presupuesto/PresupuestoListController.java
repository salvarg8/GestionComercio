package org.gestionComercio.controller.presupuesto;

import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import lombok.RequiredArgsConstructor;
import org.gestionComercio.controller.base.AbstractController;
import org.gestionComercio.controller.venta.AperturaPuntoVenta;
import org.gestionComercio.dto.presupuesto.PresupuestoDto;
import org.gestionComercio.enums.EstadoPresupuesto;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.navigation.Navigator;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.PresupuestoService;
import org.gestionComercio.util.CurrencyUtils;
import org.gestionComercio.util.DateUtils;
import org.gestionComercio.view.component.ComboBoxBusqueda;
import org.gestionComercio.view.component.SelectorFecha;
import org.gestionComercio.view.component.table.RowActionsTableCell;
import org.gestionComercio.view.component.table.RowActionsTableCell.Accion;
import org.kordamp.ikonli.fontawesome6.FontAwesomeSolid;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Controller;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Listado de presupuestos. Se filtra por período y estado en el servicio, y por
 * cliente o número sobre lo ya consultado. Se hacen y se convierten en venta en
 * el punto de venta.
 */
@Controller
@RequiredArgsConstructor
@Scope("prototype")
public class PresupuestoListController extends AbstractController {

    /** Al abrir muestra los del último mes: los anteriores casi siempre están vencidos. */
    private static final int DIAS_INICIALES = 30;

    @FXML
    private DatePicker dpDesde;

    @FXML
    private DatePicker dpHasta;

    @FXML
    private TextField txtBuscar;

    @FXML
    private ComboBox<EstadoPresupuesto> cmbEstado;

    @FXML
    private Button btnNuevo;

    @FXML
    private TableView<PresupuestoDto> tblPresupuestos;

    @FXML
    private TableColumn<PresupuestoDto, String> colNumero;

    @FXML
    private TableColumn<PresupuestoDto, String> colFecha;

    @FXML
    private TableColumn<PresupuestoDto, String> colCliente;

    @FXML
    private TableColumn<PresupuestoDto, String> colValidez;

    @FXML
    private TableColumn<PresupuestoDto, String> colTotal;

    @FXML
    private TableColumn<PresupuestoDto, PresupuestoDto> colEstado;

    @FXML
    private TableColumn<PresupuestoDto, String> colVenta;

    @FXML
    private TableColumn<PresupuestoDto, Void> colAcciones;

    @FXML
    private Label lblTotal;

    private final PresupuestoService presupuestoService;
    private final SalidaPresupuesto salidaPresupuesto;
    private final Navigator navigator;
    private final SesionUsuario sesionUsuario;

    /** Los del período y estado elegidos, antes de filtrar por texto. */
    private List<PresupuestoDto> consultados = List.of();

    @Override
    protected void initializeComponents() {

        boolean puedeCrear = sesionUsuario.tienePermiso(PermisoCodigo.PRESUPUESTO_CREAR)
                && navigator.puedeAcceder(AppView.PUNTO_VENTA);
        btnNuevo.setVisible(puedeCrear);
        btnNuevo.setManaged(puedeCrear);

        SelectorFecha.configurar(dpDesde);
        SelectorFecha.configurar(dpHasta);
        dpDesde.setValue(LocalDate.now().minusDays(DIAS_INICIALES));
        dpHasta.setValue(LocalDate.now());

        configurarEstado();
        configurarColumnas();
        configurarAcciones();
        cargar();
    }

    @Override
    protected void initializeEvents() {
        dpDesde.valueProperty().addListener((obs, o, n) -> cargar());
        dpHasta.valueProperty().addListener((obs, o, n) -> cargar());
        cmbEstado.valueProperty().addListener((obs, o, n) -> cargar());
        txtBuscar.textProperty().addListener((obs, o, n) -> filtrar());
        btnNuevo.setOnAction(e ->
                navigator.navigate(AppView.PUNTO_VENTA, AperturaPuntoVenta.nuevoPresupuesto()));
    }

    /** "Todos los estados" es el valor null del combo. */
    private void configurarEstado() {

        List<EstadoPresupuesto> estados = new ArrayList<>();
        estados.add(null);
        estados.addAll(List.of(EstadoPresupuesto.values()));

        cmbEstado.getItems().setAll(estados);
        cmbEstado.setCellFactory(lista -> new CeldaEstado());
        cmbEstado.setButtonCell(new CeldaEstado());
        cmbEstado.setValue(null);
    }

    private static final class CeldaEstado extends ListCell<EstadoPresupuesto> {

        @Override
        protected void updateItem(EstadoPresupuesto estado, boolean empty) {
            super.updateItem(estado, empty);
            setText(estado == null ? "Todos los estados" : estado.getDescripcion());
        }
    }

    private void configurarColumnas() {

        colNumero.setCellValueFactory(c -> new SimpleStringProperty(String.format("%08d", c.getValue().id())));
        colFecha.setCellValueFactory(c -> new SimpleStringProperty(DateUtils.format(c.getValue().fecha())));
        colCliente.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().clienteNombre()));
        colValidez.setCellValueFactory(c -> new SimpleStringProperty(DateUtils.format(c.getValue().validoHasta())));
        colTotal.setCellValueFactory(c -> new SimpleStringProperty(CurrencyUtils.format(c.getValue().total())));
        colVenta.setCellValueFactory(c -> new SimpleStringProperty(
                Objects.toString(c.getValue().ventaComprobante(), "")));

        colEstado.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue()));
        colEstado.setCellFactory(column -> new TableCell<>() {

            @Override
            protected void updateItem(PresupuestoDto presupuesto, boolean empty) {
                super.updateItem(presupuesto, empty);
                setGraphic(empty || presupuesto == null
                        ? null : PresupuestoDetalleDialog.badge(presupuesto.estado()));
            }
        });
    }

    private void configurarAcciones() {

        List<Accion<PresupuestoDto>> acciones = new ArrayList<>();

        acciones.add(new Accion<>(FontAwesomeSolid.LIST, "Ver detalle", "btn-icon-edit",
                p -> true, this::verDetalle));
        acciones.add(new Accion<>(FontAwesomeSolid.PRINT, "Ver el PDF para imprimirlo", "btn-icon-edit",
                p -> true, p -> execute(() -> salidaPresupuesto.abrir(p))));
        acciones.add(new Accion<>(FontAwesomeSolid.DOWNLOAD, "Guardar el PDF para enviarlo", "btn-icon-edit",
                p -> true, this::guardarPdf));

        if (navigator.puedeAcceder(AppView.PUNTO_VENTA)) {
            acciones.add(new Accion<>(FontAwesomeSolid.SHOPPING_CART, "Convertir en venta", "btn-icon-enable",
                    p -> p.estado().abierto(), this::convertir));
        }

        if (sesionUsuario.tienePermiso(PermisoCodigo.PRESUPUESTO_ANULAR)) {
            acciones.add(new Accion<>(FontAwesomeSolid.BAN, "Anular", "btn-icon-delete",
                    p -> p.estado().abierto(), this::anular));
        }

        colAcciones.setCellFactory(column -> new RowActionsTableCell<>(acciones));

        tblPresupuestos.setRowFactory(tabla -> {
            TableRow<PresupuestoDto> fila = new TableRow<>();
            fila.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !fila.isEmpty()) {
                    verDetalle(fila.getItem());
                }
            });
            return fila;
        });
    }

    private void cargar() {
        execute(() -> {
            consultados = presupuestoService.listar(dpDesde.getValue(), dpHasta.getValue(), cmbEstado.getValue());
            filtrar();
        });
    }

    /** Por cliente o por número, sin distinguir mayúsculas ni acentos. */
    private void filtrar() {

        String texto = Objects.toString(txtBuscar.getText(), "");

        List<PresupuestoDto> visibles = consultados.stream()
                .filter(p -> ComboBoxBusqueda.coincide(p.titulo() + " " + p.clienteNombre(), texto))
                .toList();

        tblPresupuestos.getItems().setAll(visibles);
        lblTotal.setText("Total: " + visibles.size() + (visibles.size() == 1 ? " registro" : " registros"));
    }

    private void verDetalle(PresupuestoDto presupuesto) {
        execute(() -> new PresupuestoDetalleDialog(presupuestoService.obtener(presupuesto.id())).mostrar());
    }

    private void guardarPdf(PresupuestoDto presupuesto) {
        execute(() -> {
            Path archivo = salidaPresupuesto.guardar(presupuesto, tblPresupuestos.getScene().getWindow());
            if (archivo != null) {
                success("Se guardó " + archivo.getFileName() + ".");
            }
        });
    }

    private void convertir(PresupuestoDto presupuesto) {
        navigator.navigate(AppView.PUNTO_VENTA, AperturaPuntoVenta.convertir(presupuesto.id()));
    }

    private void anular(PresupuestoDto presupuesto) {
        if (new AnularPresupuestoDialog(presupuestoService, presupuesto).mostrar()) {
            cargar();
            success("Presupuesto anulado correctamente.");
        }
    }

}
