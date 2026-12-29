package org.gestionComercio.controller.cuentaproveedor;

import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;
import org.gestionComercio.controller.base.AbstractController;
import org.gestionComercio.dto.cuentaproveedor.CuentaProveedorDto;
import org.gestionComercio.dto.cuentaproveedor.MovimientoProveedorDto;
import org.gestionComercio.dto.proveedor.ProveedorDto;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.navigation.DataReceiver;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.CuentaProveedorService;
import org.gestionComercio.util.DateUtils;
import org.gestionComercio.view.component.ComboBoxBusqueda;
import org.gestionComercio.view.component.table.RowActionsTableCell;
import org.gestionComercio.view.component.table.RowActionsTableCell.Accion;
import org.kordamp.ikonli.fontawesome6.FontAwesomeSolid;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Cuenta corriente de un proveedor: lo que se le debe, lo vencido, los
 * movimientos (del más reciente al más antiguo) y sus pagos. Acepta como dato
 * el proveedor (o su ID), por ejemplo desde el listado de proveedores.
 */
@Controller
@RequiredArgsConstructor
@Scope("prototype")
public class CuentaProveedorController extends AbstractController implements DataReceiver<Object> {

    @FXML
    private ComboBox<ProveedorDto> cmbProveedor;

    @FXML
    private Label lblProveedorBaja;

    @FXML
    private Button btnDeudaAnterior;

    @FXML
    private Button btnRegistrarPago;

    @FXML
    private HBox panelResumen;

    @FXML
    private VBox tarjetaSaldo;

    @FXML
    private Label lblTituloSaldo;

    @FXML
    private Label lblSaldo;

    @FXML
    private VBox tarjetaVencido;

    @FXML
    private Label lblVencido;

    @FXML
    private Label lblProximoVencimiento;

    @FXML
    private TableView<MovimientoProveedorDto> tblMovimientos;

    @FXML
    private TableColumn<MovimientoProveedorDto, String> colFecha;

    @FXML
    private TableColumn<MovimientoProveedorDto, String> colTipo;

    @FXML
    private TableColumn<MovimientoProveedorDto, String> colDescripcion;

    @FXML
    private TableColumn<MovimientoProveedorDto, String> colVencimiento;

    @FXML
    private TableColumn<MovimientoProveedorDto, String> colDeuda;

    @FXML
    private TableColumn<MovimientoProveedorDto, String> colPago;

    @FXML
    private TableColumn<MovimientoProveedorDto, String> colSaldo;

    @FXML
    private TableColumn<MovimientoProveedorDto, MovimientoProveedorDto> colEstado;

    @FXML
    private TableColumn<MovimientoProveedorDto, String> colUsuario;

    @FXML
    private TableColumn<MovimientoProveedorDto, Void> colAcciones;

    @FXML
    private Label lblSinResultados;

    @FXML
    private Label lblTotal;

    private final CuentaProveedorService cuentaProveedorService;
    private final SesionUsuario sesionUsuario;

    private final List<ProveedorDto> proveedores = new ArrayList<>();

    private BigDecimal saldo = BigDecimal.ZERO;

    @Override
    protected void initializeComponents() {

        execute(() -> proveedores.addAll(cuentaProveedorService.listarProveedores()));

        ComboBoxBusqueda.configurar(cmbProveedor,
                        p -> p.getRazonSocial() + (p.isActivo() ? "" : " (dado de baja)"),
                        p -> p.getRazonSocial() + " " + Objects.toString(p.getCuit(), ""))
                .setAll(proveedores);
        cmbProveedor.setVisibleRowCount(12);
        cmbProveedor.setPromptText("Buscar proveedor por razón social o CUIT...");

        configurarColumnas();

        boolean puedePagar = sesionUsuario.tienePermiso(PermisoCodigo.CUENTA_PROVEEDOR_REGISTRAR_PAGO);
        ver(btnRegistrarPago, puedePagar);
        ver(btnDeudaAnterior, puedePagar);

        mostrar(null);
    }

    @Override
    protected void initializeEvents() {
        cmbProveedor.valueProperty().addListener((obs, anterior, proveedor) -> mostrar(proveedor));
        btnRegistrarPago.setOnAction(e -> abrir(
                new PagoProveedorDialog(cuentaProveedorService, cmbProveedor.getValue(), saldo),
                "Pago registrado correctamente."));
        btnDeudaAnterior.setOnAction(e -> abrir(
                new DeudaAnteriorDialog(cuentaProveedorService, cmbProveedor.getValue()),
                "Deuda cargada correctamente."));
    }

    /** Abre la cuenta del proveedor indicado: un {@link ProveedorDto} o su ID. */
    @Override
    public void setData(Object data) {
        Object id = data instanceof ProveedorDto proveedor ? proveedor.getId() : data;
        proveedores.stream()
                .filter(p -> Objects.equals(p.getId(), id))
                .findFirst()
                .ifPresent(cmbProveedor::setValue);
    }

    private void configurarColumnas() {

        texto(colFecha, m -> DateUtils.format(m.fecha().toLocalDate()));
        texto(colTipo, m -> m.tipo().getDescripcion());
        texto(colDescripcion, MovimientoProveedorDto::descripcion);
        texto(colVencimiento, CuentaProveedorFormato::vencimiento);
        texto(colDeuda, CuentaProveedorFormato::suma);
        texto(colPago, CuentaProveedorFormato::resta);
        texto(colSaldo, m -> CuentaProveedorFormato.saldo(m.saldo()));
        texto(colUsuario, MovimientoProveedorDto::usuario);

        // La descripción lleva el motivo de las anulaciones: completa al pasar el mouse.
        colDescripcion.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(String descripcion, boolean empty) {
                super.updateItem(descripcion, empty);
                setText(empty ? null : descripcion);
                setTooltip(empty || descripcion == null ? null : new Tooltip(descripcion));
            }
        });

        colEstado.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue()));
        colEstado.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(MovimientoProveedorDto movimiento, boolean empty) {
                super.updateItem(movimiento, empty);
                LocalDate hoy = LocalDate.now();
                String estado = empty || movimiento == null ? null : CuentaProveedorFormato.estado(movimiento, hoy);
                if (estado == null) {
                    setGraphic(null);
                    return;
                }
                Label badge = new Label(estado);
                badge.getStyleClass().setAll("label", "estado-badge",
                        CuentaProveedorFormato.estiloEstado(movimiento, hoy));
                setGraphic(badge);
            }
        });

        boolean puedeAnular = sesionUsuario.tienePermiso(PermisoCodigo.CUENTA_PROVEEDOR_ANULAR);
        colAcciones.setVisible(puedeAnular);
        colAcciones.setCellFactory(column -> new RowActionsTableCell<>(List.of(
                new Accion<>(FontAwesomeSolid.BAN, "Anular", "btn-icon-delete", CuentaProveedorFormato::anulable,
                        m -> abrir(new AnularMovimientoDialog(cuentaProveedorService, m),
                                "Anulación registrada correctamente.")))));
    }

    private static void texto(TableColumn<MovimientoProveedorDto, String> columna,
                              Function<MovimientoProveedorDto, String> valor) {
        columna.setCellValueFactory(c -> new SimpleStringProperty(valor.apply(c.getValue())));
    }

    private void abrir(MovimientoDialog ventana, String exito) {
        if (ventana.mostrar()) {
            mostrar(cmbProveedor.getValue());
            success(exito);
        }
    }

    /** Muestra la cuenta del proveedor, o el estado vacío si no hay ninguno elegido. */
    private void mostrar(ProveedorDto proveedor) {

        boolean elegido = proveedor != null && proveedor.getId() != null;

        btnRegistrarPago.setDisable(!elegido);
        btnDeudaAnterior.setDisable(!elegido);
        ver(panelResumen, elegido);
        ver(lblProveedorBaja, elegido && !proveedor.isActivo());

        if (!elegido) {
            saldo = BigDecimal.ZERO;
            tblMovimientos.getItems().clear();
            lblSinResultados.setText("Elija un proveedor para ver su cuenta corriente.");
            lblTotal.setText("");
            return;
        }

        execute(() -> {

            CuentaProveedorDto cuenta = cuentaProveedorService.cuenta(proveedor.getId());
            saldo = cuenta.saldo();

            lblTituloSaldo.setText(CuentaProveedorFormato.tituloSaldo(saldo));
            lblSaldo.setText(CuentaProveedorFormato.valorSaldo(saldo));
            lblVencido.setText(CuentaProveedorFormato.vencido(cuenta));
            lblProximoVencimiento.setText(CuentaProveedorFormato.proximoVencimiento(cuenta));

            tarjetaSaldo.getStyleClass().remove("tarjeta-destacada");
            tarjetaVencido.getStyleClass().remove("tarjeta-peligro");

            if (saldo.signum() < 0) {
                tarjetaSaldo.getStyleClass().add("tarjeta-destacada");
            }

            if (cuenta.vencido().signum() > 0) {
                tarjetaVencido.getStyleClass().add("tarjeta-peligro");
            }

            List<MovimientoProveedorDto> recientes = new ArrayList<>(cuenta.movimientos());
            Collections.reverse(recientes);
            tblMovimientos.getItems().setAll(recientes);

            lblSinResultados.setText("El proveedor no tiene movimientos. Las compras en cuenta corriente aparecen "
                    + "acá al registrarlas.");
            lblTotal.setText("Total: " + recientes.size()
                    + (recientes.size() == 1 ? " movimiento" : " movimientos"));
        });
    }

    private static void ver(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }

}
