package org.gestionComercio.controller.promocion;

import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;
import org.gestionComercio.controller.base.AbstractController;
import org.gestionComercio.controller.base.ErroresPorCampo;
import org.gestionComercio.dto.promocion.OpcionPromocion;
import org.gestionComercio.dto.promocion.PromocionDto;
import org.gestionComercio.enums.AlcancePromocion;
import org.gestionComercio.enums.TipoPromocion;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.navigation.DataReceiver;
import org.gestionComercio.navigation.Navigator;
import org.gestionComercio.service.PromocionService;
import org.gestionComercio.util.CantidadUtils;
import org.gestionComercio.util.NumberUtils;
import org.gestionComercio.view.component.ComboBoxBusqueda;
import org.gestionComercio.view.component.SelectorFecha;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

@Controller
@RequiredArgsConstructor
@Scope("prototype")
public class PromocionFormController extends AbstractController implements DataReceiver<PromocionDto> {

    private final PromocionService promocionService;
    private final Navigator navigator;

    @FXML
    private Label lblTitulo;

    @FXML
    private TextField txtNombre;

    @FXML
    private Label lblErrorNombre;

    @FXML
    private ComboBox<TipoPromocion> cmbTipo;

    @FXML
    private Label lblAyudaTipo;

    @FXML
    private VBox boxPorcentaje;

    @FXML
    private TextField txtPorcentaje;

    @FXML
    private Label lblErrorPorcentaje;

    @FXML
    private VBox boxUnidades;

    @FXML
    private TextField txtLleva;

    @FXML
    private TextField txtPaga;

    @FXML
    private Label lblErrorUnidades;

    @FXML
    private ComboBox<AlcancePromocion> cmbAlcance;

    @FXML
    private ComboBox<OpcionPromocion> cmbElegido;

    @FXML
    private Label lblErrorElegido;

    @FXML
    private DatePicker dpDesde;

    @FXML
    private Label lblErrorDesde;

    @FXML
    private DatePicker dpHasta;

    @FXML
    private Label lblErrorHasta;

    @FXML
    private Button btnGuardar;

    @FXML
    private Button btnCancelar;

    /** null = alta; distinto de null = edición. */
    private PromocionDto actual;

    private ObservableList<OpcionPromocion> opciones;

    private final ErroresPorCampo errores = new ErroresPorCampo();

    @Override
    protected void initializeComponents() {

        errores
                .registrar("nombre", txtNombre, lblErrorNombre, txtNombre.textProperty())
                .registrar("porcentaje", txtPorcentaje, lblErrorPorcentaje, txtPorcentaje.textProperty())
                .registrar("unidades", txtLleva, lblErrorUnidades, txtLleva.textProperty())
                .registrar("alcanceId", cmbElegido, lblErrorElegido, cmbElegido.valueProperty())
                .registrar("desde", dpDesde, lblErrorDesde, dpDesde.valueProperty())
                .registrar("hasta", dpHasta, lblErrorHasta, dpHasta.valueProperty());

        opciones = ComboBoxBusqueda.configurar(cmbElegido, OpcionPromocion::nombre, OpcionPromocion::nombre);
        cmbTipo.getItems().setAll(TipoPromocion.values());
        cmbAlcance.getItems().setAll(AlcancePromocion.values());
        SelectorFecha.configurar(dpDesde);
        SelectorFecha.configurar(dpHasta);

        cmbTipo.valueProperty().addListener((obs, anterior, tipo) -> mostrarTipo(tipo));
        cmbAlcance.valueProperty().addListener((obs, anterior, alcance) -> cargarOpciones(alcance));

        cmbTipo.setValue(TipoPromocion.PORCENTAJE);
        cmbAlcance.setValue(AlcancePromocion.PRODUCTO);
        dpDesde.setValue(LocalDate.now());

        txtNombre.requestFocus();
    }

    @Override
    protected void initializeEvents() {
        btnGuardar.setOnAction(e -> guardar());
        btnCancelar.setOnAction(e -> volver());
    }

    @Override
    public void setData(PromocionDto promocion) {

        actual = promocion;

        lblTitulo.setText("Editar promoción");
        txtNombre.setText(promocion.getNombre());
        cmbTipo.setValue(promocion.getTipo());
        txtPorcentaje.setText(promocion.getPorcentaje() == null
                ? "" : CantidadUtils.formatear(promocion.getPorcentaje()));
        txtLleva.setText(Objects.toString(promocion.getLleva(), ""));
        txtPaga.setText(Objects.toString(promocion.getPaga(), ""));
        cmbAlcance.setValue(promocion.getAlcance());
        dpDesde.setValue(promocion.getDesde());
        dpHasta.setValue(promocion.getHasta());

        // Lo que tenía elegido sigue estando aunque se haya dado de baja.
        OpcionPromocion elegida = opciones.stream()
                .filter(o -> o.id().equals(promocion.getAlcanceId()))
                .findFirst()
                .orElseGet(() -> {
                    OpcionPromocion deBaja = new OpcionPromocion(promocion.getAlcanceId(),
                            promocion.getAlcanceNombre());
                    opciones.add(0, deBaja);
                    return deBaja;
                });
        cmbElegido.setValue(elegida);
    }

    private void mostrarTipo(TipoPromocion tipo) {

        mostrar(boxPorcentaje, tipo.usaPorcentaje());
        mostrar(boxUnidades, !tipo.usaPorcentaje());

        String ayuda = switch (tipo) {
            case PORCENTAJE -> "Descuenta ese porcentaje de cada producto.";
            case LLEVA_PAGA -> "Se cuentan las unidades del mismo producto. No vale para lo que se vende por peso, "
                    + "volumen o largo.";
            case SEGUNDA_UNIDAD -> "Cada dos unidades del mismo producto, una lleva el descuento. No vale para lo "
                    + "que se vende por peso, volumen o largo.";
        };
        lblAyudaTipo.setText(ayuda);
    }

    private void cargarOpciones(AlcancePromocion alcance) {
        cmbElegido.setValue(null);
        execute(() -> opciones.setAll(promocionService.opciones(alcance)));
    }

    private void guardar() {

        errores.limpiar();

        PromocionDto dto = PromocionDto.builder()
                .id(actual == null ? null : actual.getId())
                .nombre(txtNombre.getText())
                .tipo(cmbTipo.getValue())
                .porcentaje(porcentaje())
                .lleva(entero(txtLleva))
                .paga(entero(txtPaga))
                .alcance(cmbAlcance.getValue())
                .alcanceId(cmbElegido.getValue() == null ? null : cmbElegido.getValue().id())
                .desde(dpDesde.getValue())
                .hasta(dpHasta.getValue())
                .build();

        execute(() -> {

            try {
                promocionService.guardar(dto);
            } catch (ValidationException e) {
                errores.mostrar(e.getValidationResult());
                return;
            }

            success(actual == null ? "Promoción creada correctamente." : "Promoción actualizada correctamente.");
            volver();
        });
    }

    /** null si no es un número: lo informa la validación. */
    private BigDecimal porcentaje() {
        try {
            return NumberUtils.parseDecimal(txtPorcentaje.getText().replace("%", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Integer entero(TextField campo) {
        String texto = campo.getText() == null ? "" : campo.getText().trim();
        return texto.matches("\\d{1,4}") ? Integer.valueOf(texto) : null;
    }

    private static void mostrar(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }

    private void volver() {
        navigator.navigate(AppView.PROMOCION_LIST);
    }

}
