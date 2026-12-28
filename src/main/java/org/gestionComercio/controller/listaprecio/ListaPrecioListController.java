package org.gestionComercio.controller.listaprecio;

import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.util.StringConverter;
import lombok.RequiredArgsConstructor;
import org.gestionComercio.controller.base.AbstractController;
import org.gestionComercio.dto.listaprecio.ListaPrecioDto;
import org.gestionComercio.enums.FiltroEstado;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.navigation.Navigator;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.ListaPrecioService;
import org.gestionComercio.util.NumberUtils;
import org.gestionComercio.util.dialog.Dialogs;
import org.gestionComercio.view.component.table.RowActionsTableCell;
import org.gestionComercio.view.component.table.RowActionsTableCell.Accion;
import org.kordamp.ikonli.fontawesome6.FontAwesomeSolid;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Controller;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Controller
@RequiredArgsConstructor
@Scope("prototype")
public class ListaPrecioListController extends AbstractController {

    private static final PseudoClass DADO_DE_BAJA = PseudoClass.getPseudoClass("dado-de-baja");

    @FXML
    private ComboBox<FiltroEstado> cmbEstado;

    @FXML
    private TextField txtBuscar;

    @FXML
    private Button btnNuevo;

    @FXML
    private TableView<ListaPrecioDto> tblListas;

    @FXML
    private TableColumn<ListaPrecioDto, String> colNombre;

    @FXML
    private TableColumn<ListaPrecioDto, String> colPorcentaje;

    @FXML
    private TableColumn<ListaPrecioDto, String> colFijos;

    @FXML
    private TableColumn<ListaPrecioDto, String> colClientes;

    @FXML
    private TableColumn<ListaPrecioDto, ListaPrecioDto> colEstado;

    @FXML
    private TableColumn<ListaPrecioDto, Void> colAcciones;

    @FXML
    private Label lblSinResultados;

    @FXML
    private Label lblTotal;

    private final ListaPrecioService listaPrecioService;
    private final Navigator navigator;
    private final SesionUsuario sesionUsuario;

    @Override
    protected void initializeComponents() {

        boolean puedeCrear = sesionUsuario.tienePermiso(PermisoCodigo.LISTA_PRECIO_GESTIONAR);
        btnNuevo.setVisible(puedeCrear);
        btnNuevo.setManaged(puedeCrear);

        configurarFiltroEstado();
        configurarColumnas();
        cargarListas();
        txtBuscar.requestFocus();
    }

    @Override
    protected void initializeEvents() {

        btnNuevo.setOnAction(e -> nueva());

        txtBuscar.textProperty().addListener((obs, oldValue, newValue) -> cargarListas());

        cmbEstado.valueProperty().addListener((obs, oldValue, newValue) -> cargarListas());
    }

    private void configurarFiltroEstado() {

        cmbEstado.getItems().setAll(FiltroEstado.values());
        cmbEstado.setValue(FiltroEstado.ACTIVOS);

        cmbEstado.setConverter(new StringConverter<>() {

            @Override
            public String toString(FiltroEstado filtro) {
                if (filtro == null) {
                    return "";
                }
                return switch (filtro) {
                    case ACTIVOS -> "Activas";
                    case DADOS_DE_BAJA -> "Dadas de baja";
                    case TODOS -> "Todas";
                };
            }

            @Override
            public FiltroEstado fromString(String texto) {
                return null;
            }
        });
    }

    private void configurarColumnas() {

        colNombre.setCellValueFactory(c ->
                new SimpleStringProperty(c.getValue().getNombre()));

        colPorcentaje.setCellValueFactory(c ->
                new SimpleStringProperty(porcentaje(c.getValue().getPorcentaje())));

        colFijos.setCellValueFactory(c ->
                new SimpleStringProperty(String.valueOf(c.getValue().getCantidadFijos())));

        colClientes.setCellValueFactory(c ->
                new SimpleStringProperty(String.valueOf(c.getValue().getCantidadClientes())));

        colEstado.setCellValueFactory(c ->
                new SimpleObjectProperty<>(c.getValue()));

        colEstado.setCellFactory(column -> new TableCell<>() {

            private final Label badge = new Label();

            @Override
            protected void updateItem(ListaPrecioDto lista, boolean empty) {

                super.updateItem(lista, empty);

                if (empty || lista == null) {
                    setGraphic(null);
                    return;
                }

                badge.setText(lista.isActiva() ? "Activa" : "Dada de baja");
                badge.getStyleClass().setAll("label", "estado-badge",
                        lista.isActiva() ? "estado-activo" : "estado-inactivo");

                setGraphic(badge);
            }
        });

        // Las filas dadas de baja se ven atenuadas.
        tblListas.setRowFactory(tabla -> new TableRow<>() {

            @Override
            protected void updateItem(ListaPrecioDto lista, boolean empty) {
                super.updateItem(lista, empty);
                pseudoClassStateChanged(DADO_DE_BAJA, !empty && lista != null && !lista.isActiva());
            }
        });

        configurarAcciones();
    }

    /** "−15 %", "+10 %" o "Precio de venta" si no lo cambia. */
    static String porcentaje(BigDecimal valor) {
        return valor.signum() == 0
                ? "Precio de venta"
                : (valor.signum() > 0 ? "+" : "−") + NumberUtils.formatDecimalEditable(valor.abs()) + " %";
    }

    private void configurarAcciones() {

        List<Accion<ListaPrecioDto>> acciones = new ArrayList<>();

        if (sesionUsuario.tienePermiso(PermisoCodigo.LISTA_PRECIO_GESTIONAR)) {
            acciones.add(new Accion<>(FontAwesomeSolid.EDIT, "Editar",
                    "btn-icon-edit", ListaPrecioDto::isActiva, this::editar));
            acciones.add(new Accion<>(FontAwesomeSolid.BAN, "Dar de baja",
                    "btn-icon-delete", ListaPrecioDto::isActiva, this::darDeBaja));
            acciones.add(new Accion<>(FontAwesomeSolid.CHECK_CIRCLE, "Volver a habilitar",
                    "btn-icon-enable", lista -> !lista.isActiva(), this::habilitar));
        }

        colAcciones.setVisible(!acciones.isEmpty());
        colAcciones.setCellFactory(column -> new RowActionsTableCell<>(acciones));
    }

    /**
     * Carga la tabla respetando el texto de búsqueda y el estado elegidos, así
     * después de cada operación no se pierde el filtro aplicado.
     */
    private void cargarListas() {

        String filtro = txtBuscar.getText() == null ? "" : txtBuscar.getText().trim();
        FiltroEstado estado = cmbEstado.getValue();

        List<ListaPrecioDto> listas = listaPrecioService.buscar(filtro, estado);

        tblListas.getItems().setAll(listas);

        lblSinResultados.setText(textoSinResultados(filtro, estado));

        lblTotal.setText("Total: " + listas.size()
                + (listas.size() == 1 ? " registro" : " registros"));
    }

    private String textoSinResultados(String filtro, FiltroEstado estado) {

        if (!filtro.isEmpty()) {
            return "No se encontraron listas de precios que coincidan con \"" + filtro + "\".";
        }

        return estado == FiltroEstado.DADOS_DE_BAJA
                ? "No hay listas de precios dadas de baja."
                : "No hay listas de precios cargadas.";
    }

    private void nueva() {
        navigator.navigate(AppView.LISTA_PRECIO_FORM);
    }

    private void editar(ListaPrecioDto lista) {
        navigator.navigate(AppView.LISTA_PRECIO_FORM, lista);
    }

    private void darDeBaja(ListaPrecioDto lista) {

        boolean confirmado = Dialogs.confirmar(
                "Dar de baja lista de precios",
                "¿Desea dar de baja la lista de precios \"" + lista.getNombre() + "\"?\n\n"
                        + (lista.getCantidadClientes() == 0 ? "" : lista.getCantidadClientes() == 1
                        ? "La tiene 1 cliente, que pasa a pagar el precio de venta. "
                        : "La tienen " + lista.getCantidadClientes()
                                + " clientes, que pasan a pagar el precio de venta. ")
                        + "Se puede volver a habilitar más adelante.",
                "Dar de baja",
                true);

        if (!confirmado) {
            return;
        }

        execute(() -> {

            listaPrecioService.darDeBaja(lista.getId());

            cargarListas();

            success("Lista de precios dada de baja correctamente.");
        });
    }

    private void habilitar(ListaPrecioDto lista) {

        boolean confirmado = Dialogs.confirmar(
                "Habilitar lista de precios",
                "¿Desea volver a habilitar la lista de precios \"" + lista.getNombre() + "\"?",
                "Habilitar",
                false);

        if (!confirmado) {
            return;
        }

        execute(() -> {

            listaPrecioService.habilitar(lista.getId());

            cargarListas();

            success("Lista de precios habilitada correctamente.");
        });
    }
}
