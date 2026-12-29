package org.gestionComercio.controller.listaprecio;

import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.TextFieldTableCell;
import lombok.RequiredArgsConstructor;
import org.gestionComercio.controller.base.AbstractController;
import org.gestionComercio.controller.base.ErroresPorCampo;
import org.gestionComercio.dto.listaprecio.ListaPrecioDto;
import org.gestionComercio.dto.listaprecio.PrecioFijoDto;
import org.gestionComercio.enums.Redondeo;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.navigation.DataReceiver;
import org.gestionComercio.navigation.Navigator;
import org.gestionComercio.precio.PreciosLista;
import org.gestionComercio.service.ConfiguracionService;
import org.gestionComercio.service.ListaPrecioService;
import org.gestionComercio.util.CurrencyUtils;
import org.gestionComercio.util.NumberUtils;
import org.gestionComercio.validation.ListaPrecioValidator;
import org.gestionComercio.view.component.ComboBoxBusqueda;
import org.gestionComercio.view.component.table.ActionTableCell;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Controller;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Map;
import java.util.function.Function;

@Controller
@RequiredArgsConstructor
@Scope("prototype")
public class ListaPrecioFormController extends AbstractController implements DataReceiver<ListaPrecioDto> {

    private final ListaPrecioService listaPrecioService;
    private final ConfiguracionService configuracionService;
    private final Navigator navigator;

    @FXML
    private Label lblTitulo;

    @FXML
    private TextField txtNombre;

    @FXML
    private Label lblErrorNombre;

    @FXML
    private TextField txtPorcentaje;

    @FXML
    private Label lblErrorPorcentaje;

    @FXML
    private Label lblAyudaPorcentaje;

    @FXML
    private ComboBox<PrecioFijoDto> cmbProducto;

    @FXML
    private TextField txtPrecio;

    @FXML
    private Button btnAgregar;

    @FXML
    private TableView<PrecioFijoDto> tblFijos;

    @FXML
    private TableColumn<PrecioFijoDto, String> colCodigo;

    @FXML
    private TableColumn<PrecioFijoDto, String> colProducto;

    @FXML
    private TableColumn<PrecioFijoDto, String> colPrecioVenta;

    @FXML
    private TableColumn<PrecioFijoDto, String> colCalculado;

    @FXML
    private TableColumn<PrecioFijoDto, String> colPrecio;

    @FXML
    private TableColumn<PrecioFijoDto, Void> colQuitar;

    @FXML
    private Label lblErrorFijos;

    @FXML
    private Button btnGuardar;

    @FXML
    private Button btnCancelar;

    /** null = alta; distinto de null = edición. */
    private ListaPrecioDto actual;

    /** El de la configuración, para mostrar los precios como se van a cobrar. */
    private Redondeo redondeo = Redondeo.SIN_REDONDEO;

    private final ErroresPorCampo errores = new ErroresPorCampo();

    @Override
    protected void initializeComponents() {

        errores
                .registrar("nombre", txtNombre, lblErrorNombre, txtNombre.textProperty())
                .registrar("porcentaje", txtPorcentaje, lblErrorPorcentaje, txtPorcentaje.textProperty())
                .registrar("fijos", tblFijos, lblErrorFijos, txtPrecio.textProperty());

        execute(() -> redondeo = configuracionService.vigente().getRedondeo());

        lblAyudaPorcentaje.setText("Negativo rebaja y positivo aumenta; 0 deja el precio de venta. "
                + (redondeo == null || redondeo == Redondeo.SIN_REDONDEO
                ? "Los precios se calculan solos, también cuando cambia el precio de venta."
                : "Los precios se calculan solos, también cuando cambia el precio de venta, y se redondean "
                + redondeo.getDescripcion().toLowerCase() + ", según la configuración."));

        var productos = ComboBoxBusqueda.configurar(cmbProducto, PrecioFijoDto::descripcion,
                PrecioFijoDto::descripcion);
        execute(() -> productos.setAll(listaPrecioService.productos()));

        configurarTabla();
        txtNombre.requestFocus();
    }

    private void configurarTabla() {

        columna(colCodigo, PrecioFijoDto::codigo);
        columna(colProducto, PrecioFijoDto::nombre);
        columna(colPrecioVenta, f -> CurrencyUtils.format(f.precioVenta()));
        columna(colCalculado, this::calculado);
        // Sin símbolo: es lo que se edita.
        columna(colPrecio, f -> NumberUtils.formatDecimalEditable(f.precio()));

        colPrecio.setCellFactory(TextFieldTableCell.forTableColumn());
        colPrecio.setOnEditCommit(e -> {
            ponerPrecio(e.getRowValue(), e.getNewValue());
            tblFijos.refresh();
        });
        colQuitar.setCellFactory(c -> new ActionTableCell<>(null, tblFijos.getItems()::remove));
    }

    private static void columna(TableColumn<PrecioFijoDto, String> columna, Function<PrecioFijoDto, String> valor) {
        columna.setCellValueFactory(c -> new SimpleStringProperty(valor.apply(c.getValue())));
    }

    /** El precio que tendría sin el fijo, para comparar; "—" si todavía no hay un porcentaje válido. */
    private String calculado(PrecioFijoDto fijo) {
        BigDecimal porcentaje = numero(txtPorcentaje);
        return porcentaje == null ? "—" : CurrencyUtils.format(
                new PreciosLista("", porcentaje, redondeo, Map.of()).calculado(fijo.precioVenta()));
    }

    @Override
    protected void initializeEvents() {
        btnGuardar.setOnAction(e -> guardar());
        btnCancelar.setOnAction(e -> volver());
        btnAgregar.setOnAction(e -> agregar());
        txtPrecio.setOnAction(e -> agregar());
        txtPorcentaje.textProperty().addListener((obs, anterior, texto) -> tblFijos.refresh());
    }

    @Override
    public void setData(ListaPrecioDto lista) {

        lblTitulo.setText("Editar lista de precios");
        actual = lista;

        // Si no se puede leer, guardarla borraría sus precios fijos.
        btnGuardar.setDisable(true);

        execute(() -> {
            actual = listaPrecioService.obtener(lista.getId());
            txtNombre.setText(actual.getNombre());
            txtPorcentaje.setText(NumberUtils.formatDecimalEditable(actual.getPorcentaje()));
            tblFijos.getItems().setAll(actual.getFijos());
            btnGuardar.setDisable(false);
        });
    }

    private void agregar() {

        PrecioFijoDto producto = cmbProducto.getValue();

        if (producto == null) {
            errores.mostrar("fijos", "Elija el producto.");
            cmbProducto.requestFocus();
            return;
        }

        if (ponerPrecio(producto, txtPrecio.getText())) {
            cmbProducto.setValue(null);
            txtPrecio.clear();
            cmbProducto.requestFocus();
        }
    }

    /**
     * Agrega el producto con ese precio o, si ya estaba, se lo cambia.
     *
     * @return false si el precio no es válido (ya se avisó)
     */
    private boolean ponerPrecio(PrecioFijoDto producto, String texto) {

        BigDecimal precio;

        try {
            precio = NumberUtils.parseDecimal(texto == null ? null : texto.replace("$", ""));
        } catch (NumberFormatException e) {
            precio = null;
        }

        String error = ListaPrecioValidator.errorPrecio(precio);

        if (error != null) {
            errores.mostrar("fijos", "\"" + producto.nombre() + "\": " + error);
            return false;
        }

        errores.limpiar("fijos");

        PrecioFijoDto nuevo = producto.conPrecio(precio);
        var fijos = tblFijos.getItems();

        for (int i = 0; i < fijos.size(); i++) {
            if (fijos.get(i).productoId().equals(nuevo.productoId())) {
                fijos.set(i, nuevo);
                return true;
            }
        }

        fijos.add(nuevo);
        return true;
    }

    private void guardar() {

        errores.limpiar();

        // Lo escrito sin agregar se perdería sin aviso.
        if (cmbProducto.getValue() != null || !txtPrecio.getText().isBlank()) {
            errores.mostrar("fijos", "Presione Agregar para sumar el precio fijo que está cargando, o bórrelo.");
            return;
        }

        ListaPrecioDto dto = ListaPrecioDto.builder()
                .id(actual == null ? null : actual.getId())
                .version(actual == null ? null : actual.getVersion())
                .nombre(txtNombre.getText())
                .porcentaje(numero(txtPorcentaje))
                .fijos(new ArrayList<>(tblFijos.getItems()))
                .build();

        execute(() -> {

            try {
                listaPrecioService.guardar(dto);
            } catch (ValidationException e) {
                errores.mostrar(e.getValidationResult());
                return;
            }

            success(actual == null ? "Lista de precios creada correctamente."
                    : "Lista de precios actualizada correctamente.");
            volver();
        });
    }

    /** null si no es un número: lo informa la validación. */
    private static BigDecimal numero(TextField campo) {
        try {
            return NumberUtils.parseDecimal(campo.getText() == null ? null : campo.getText().replace("%", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void volver() {
        navigator.navigate(AppView.LISTA_PRECIO_LIST);
    }

}
