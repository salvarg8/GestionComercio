package org.gestionComercio.controller.promocion;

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
import org.gestionComercio.dto.promocion.PromocionDto;
import org.gestionComercio.enums.FiltroEstado;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.navigation.Navigator;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.PromocionService;
import org.gestionComercio.util.dialog.Dialogs;
import org.gestionComercio.view.component.table.RowActionsTableCell;
import org.gestionComercio.view.component.table.RowActionsTableCell.Accion;
import org.kordamp.ikonli.fontawesome6.FontAwesomeSolid;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Controller;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Controller
@RequiredArgsConstructor
@Scope("prototype")
public class PromocionListController extends AbstractController {

    private static final PseudoClass DADO_DE_BAJA = PseudoClass.getPseudoClass("dado-de-baja");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @FXML
    private ComboBox<FiltroEstado> cmbEstado;

    @FXML
    private TextField txtBuscar;

    @FXML
    private Button btnNuevo;

    @FXML
    private TableView<PromocionDto> tblPromociones;

    @FXML
    private TableColumn<PromocionDto, String> colNombre;

    @FXML
    private TableColumn<PromocionDto, String> colBeneficio;

    @FXML
    private TableColumn<PromocionDto, String> colAlcance;

    @FXML
    private TableColumn<PromocionDto, String> colVigencia;

    @FXML
    private TableColumn<PromocionDto, PromocionDto> colEstado;

    @FXML
    private TableColumn<PromocionDto, Void> colAcciones;

    @FXML
    private Label lblSinResultados;

    @FXML
    private Label lblTotal;

    private final PromocionService promocionService;
    private final Navigator navigator;
    private final SesionUsuario sesionUsuario;

    @Override
    protected void initializeComponents() {

        boolean puedeCrear = sesionUsuario.tienePermiso(PermisoCodigo.PROMOCION_GESTIONAR);
        btnNuevo.setVisible(puedeCrear);
        btnNuevo.setManaged(puedeCrear);

        configurarFiltroEstado();
        configurarColumnas();
        cargarPromociones();
        txtBuscar.requestFocus();
    }

    @Override
    protected void initializeEvents() {

        btnNuevo.setOnAction(e -> nueva());

        txtBuscar.textProperty().addListener((obs, oldValue, newValue) -> cargarPromociones());

        cmbEstado.valueProperty().addListener((obs, oldValue, newValue) -> cargarPromociones());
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

        colBeneficio.setCellValueFactory(c ->
                new SimpleStringProperty(c.getValue().getBeneficio()));

        colAlcance.setCellValueFactory(c ->
                new SimpleStringProperty(c.getValue().getAlcance() + ": " + c.getValue().getAlcanceNombre()));

        colVigencia.setCellValueFactory(c ->
                new SimpleStringProperty(vigencia(c.getValue())));

        colEstado.setCellValueFactory(c ->
                new SimpleObjectProperty<>(c.getValue()));

        colEstado.setCellFactory(column -> new TableCell<>() {

            private final Label badge = new Label();

            @Override
            protected void updateItem(PromocionDto promocion, boolean empty) {

                super.updateItem(promocion, empty);

                if (empty || promocion == null) {
                    setGraphic(null);
                    return;
                }

                Situacion situacion = situacion(promocion, LocalDate.now());
                badge.setText(situacion.texto);
                badge.getStyleClass().setAll("label", "estado-badge", situacion.estilo);

                setGraphic(badge);
            }
        });

        // Las filas dadas de baja se ven atenuadas.
        tblPromociones.setRowFactory(tabla -> new TableRow<>() {

            @Override
            protected void updateItem(PromocionDto promocion, boolean empty) {
                super.updateItem(promocion, empty);
                pseudoClassStateChanged(DADO_DE_BAJA, !empty && promocion != null && !promocion.isActiva());
            }
        });

        configurarAcciones();
    }

    /** Si se está aplicando hoy, y si no, por qué. */
    enum Situacion {

        VIGENTE("Vigente", "estado-activo"),
        PROGRAMADA("Programada", "movimiento-ajuste"),
        VENCIDA("Vencida", "estado-inactivo"),
        DADA_DE_BAJA("Dada de baja", "estado-inactivo");

        private final String texto;
        private final String estilo;

        Situacion(String texto, String estilo) {
            this.texto = texto;
            this.estilo = estilo;
        }
    }

    static Situacion situacion(PromocionDto promocion, LocalDate hoy) {
        return !promocion.isActiva() ? Situacion.DADA_DE_BAJA
                : promocion.getDesde().isAfter(hoy) ? Situacion.PROGRAMADA
                : promocion.getHasta() != null && promocion.getHasta().isBefore(hoy) ? Situacion.VENCIDA
                : Situacion.VIGENTE;
    }

    static String vigencia(PromocionDto promocion) {
        return promocion.getHasta() == null
                ? "Desde el " + FECHA.format(promocion.getDesde())
                : FECHA.format(promocion.getDesde()) + " al " + FECHA.format(promocion.getHasta());
    }

    private void configurarAcciones() {

        List<Accion<PromocionDto>> acciones = new ArrayList<>();

        if (sesionUsuario.tienePermiso(PermisoCodigo.PROMOCION_GESTIONAR)) {
            acciones.add(new Accion<>(FontAwesomeSolid.EDIT, "Editar",
                    "btn-icon-edit", PromocionDto::isActiva, this::editar));
            acciones.add(new Accion<>(FontAwesomeSolid.BAN, "Dar de baja",
                    "btn-icon-delete", PromocionDto::isActiva, this::darDeBaja));
            acciones.add(new Accion<>(FontAwesomeSolid.CHECK_CIRCLE, "Volver a habilitar",
                    "btn-icon-enable", promocion -> !promocion.isActiva(), this::habilitar));
        }

        colAcciones.setVisible(!acciones.isEmpty());
        colAcciones.setCellFactory(column -> new RowActionsTableCell<>(acciones));
    }

    /**
     * Carga la tabla respetando el texto de búsqueda y el estado elegidos, así
     * después de cada operación no se pierde el filtro aplicado.
     */
    private void cargarPromociones() {

        String filtro = txtBuscar.getText() == null ? "" : txtBuscar.getText().trim();
        FiltroEstado estado = cmbEstado.getValue();

        List<PromocionDto> promociones = promocionService.buscar(filtro, estado);

        tblPromociones.getItems().setAll(promociones);

        lblSinResultados.setText(textoSinResultados(filtro, estado));

        lblTotal.setText("Total: " + promociones.size()
                + (promociones.size() == 1 ? " registro" : " registros"));
    }

    private String textoSinResultados(String filtro, FiltroEstado estado) {

        if (!filtro.isEmpty()) {
            return "No se encontraron promociones que coincidan con \"" + filtro + "\".";
        }

        return estado == FiltroEstado.DADOS_DE_BAJA
                ? "No hay promociones dadas de baja."
                : "No hay promociones cargadas.";
    }

    private void nueva() {
        navigator.navigate(AppView.PROMOCION_FORM);
    }

    private void editar(PromocionDto promocion) {
        navigator.navigate(AppView.PROMOCION_FORM, promocion);
    }

    private void darDeBaja(PromocionDto promocion) {

        boolean confirmado = Dialogs.confirmar(
                "Dar de baja promoción",
                "¿Desea dar de baja la promoción \"" + promocion.getNombre() + "\"?\n\n"
                        + "Deja de aplicarse en las ventas nuevas. Se puede volver a habilitar más adelante.",
                "Dar de baja",
                true);

        if (!confirmado) {
            return;
        }

        execute(() -> {

            promocionService.darDeBaja(promocion.getId());

            cargarPromociones();

            success("Promoción dada de baja correctamente.");
        });
    }

    private void habilitar(PromocionDto promocion) {

        boolean confirmado = Dialogs.confirmar(
                "Habilitar promoción",
                "¿Desea volver a habilitar la promoción \"" + promocion.getNombre() + "\"?",
                "Habilitar",
                false);

        if (!confirmado) {
            return;
        }

        execute(() -> {

            promocionService.habilitar(promocion.getId());

            cargarPromociones();

            success("Promoción habilitada correctamente.");
        });
    }
}
