package org.gestionComercio.controller.cuentacorriente;

import javafx.application.HostServices;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import lombok.RequiredArgsConstructor;
import org.gestionComercio.controller.base.AbstractController;
import org.gestionComercio.controller.venta.ImpresionComprobante;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.cuentacorriente.MovimientoCuentaCorrienteDto;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.impresion.ImpresoraLocal;
import org.gestionComercio.navigation.DataReceiver;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.CuentaCorrienteService;
import org.gestionComercio.util.DateUtils;
import org.gestionComercio.util.dialog.Dialogs;
import org.gestionComercio.view.component.ComboBoxBusqueda;
import org.gestionComercio.view.component.table.RowActionsTableCell;
import org.gestionComercio.view.component.table.RowActionsTableCell.Accion;
import org.kordamp.ikonli.fontawesome6.FontAwesomeSolid;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Controller;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Cuenta corriente de un cliente: saldo, movimientos (del más reciente al
 * más antiguo, cada uno con el saldo que dejó), registrar pagos
 * ({@link RegistrarPagoDialog}), anularlos ({@link AnularPagoDialog}) e
 * imprimir el comprobante de un pago.
 *
 * <p>Se ve con CUENTA_CORRIENTE_VER; registrar y anular se ofrecen sólo con
 * CUENTA_CORRIENTE_REGISTRAR_PAGO y CUENTA_CORRIENTE_ANULAR_PAGO (el servicio
 * también los controla). Acepta como dato el cliente (o su ID) a mostrar,
 * por ejemplo desde el listado de clientes.
 */
@Controller
@RequiredArgsConstructor
@Scope("prototype")
public class CuentaCorrienteController extends AbstractController implements DataReceiver<Object> {

    @FXML
    private ComboBox<ClienteDto> cmbCliente;

    @FXML
    private Label lblClienteBaja;

    @FXML
    private Button btnRegistrarPago;

    @FXML
    private Button btnResumen;

    @FXML
    private Button btnRecargo;

    @FXML
    private HBox panelResumen;

    @FXML
    private VBox tarjetaSaldo;

    @FXML
    private Label lblTituloSaldo;

    @FXML
    private Label lblSaldo;

    @FXML
    private Label lblVentasPendientes;

    @FXML
    private Label lblUltimoPago;

    @FXML
    private Label lblLimite;

    @FXML
    private Label lblDisponible;

    @FXML
    private TableView<MovimientoCuentaCorrienteDto> tblMovimientos;

    @FXML
    private TableColumn<MovimientoCuentaCorrienteDto, String> colFecha;

    @FXML
    private TableColumn<MovimientoCuentaCorrienteDto, String> colTipo;

    @FXML
    private TableColumn<MovimientoCuentaCorrienteDto, String> colDescripcion;

    @FXML
    private TableColumn<MovimientoCuentaCorrienteDto, String> colDebe;

    @FXML
    private TableColumn<MovimientoCuentaCorrienteDto, String> colHaber;

    @FXML
    private TableColumn<MovimientoCuentaCorrienteDto, String> colSaldo;

    @FXML
    private TableColumn<MovimientoCuentaCorrienteDto, MovimientoCuentaCorrienteDto> colEstado;

    @FXML
    private TableColumn<MovimientoCuentaCorrienteDto, String> colUsuario;

    @FXML
    private TableColumn<MovimientoCuentaCorrienteDto, Void> colAcciones;

    @FXML
    private Label lblSinResultados;

    @FXML
    private Label lblTotal;

    private final CuentaCorrienteService cuentaCorrienteService;
    private final SesionUsuario sesionUsuario;
    private final ImpresionComprobante impresionComprobante;
    private final ImpresoraLocal impresoraLocal;
    private final HostServices hostServices;

    /** Última carpeta donde se guardó un resumen, para proponerla la próxima vez. */
    private File carpetaResumenes;

    private final List<ClienteDto> clientes = new ArrayList<>();

    /** Saldo del cliente elegido, según el último historial leído. */
    private BigDecimal saldo = BigDecimal.ZERO;

    @Override
    protected void initializeComponents() {

        configurarCliente();
        configurarColumnas();
        configurarAcciones();

        boolean puedeCobrar = sesionUsuario.tienePermiso(PermisoCodigo.CUENTA_CORRIENTE_REGISTRAR_PAGO);
        btnRegistrarPago.setVisible(puedeCobrar);
        btnRegistrarPago.setManaged(puedeCobrar);

        boolean puedeRecargar = sesionUsuario.tienePermiso(PermisoCodigo.CUENTA_CORRIENTE_RECARGO);
        btnRecargo.setVisible(puedeRecargar);
        btnRecargo.setManaged(puedeRecargar);

        mostrar(null);
    }

    @Override
    protected void initializeEvents() {

        cmbCliente.valueProperty().addListener((obs, anterior, cliente) -> mostrar(cliente));
        btnRegistrarPago.setOnAction(e -> registrarPago());
        btnResumen.setOnAction(e -> generarResumen());
        btnRecargo.setOnAction(e -> aplicarRecargo());
    }

    /** Abre la cuenta del cliente indicado: un {@link ClienteDto} o su ID. */
    @Override
    public void setData(Object data) {

        Long id = data instanceof ClienteDto cliente ? cliente.getId()
                : data instanceof Long clienteId ? clienteId
                : null;

        clientes.stream()
                .filter(c -> Objects.equals(c.getId(), id))
                .findFirst()
                .ifPresent(cmbCliente::setValue);
    }

    /** Combo con búsqueda por nombre o documento; los dados de baja se marcan. */
    private void configurarCliente() {

        execute(() -> clientes.addAll(cuentaCorrienteService.listarClientes()));

        ComboBoxBusqueda.configurar(cmbCliente,
                c -> c.getNombreCompleto() + " — " + c.getDocumentoFormateado()
                        + (c.isActivo() ? "" : " (dado de baja)"),
                c -> c.getNombreCompleto() + " " + Objects.toString(c.getNumeroDocumento(), ""))
                .setAll(clientes);

        cmbCliente.setVisibleRowCount(12);
        cmbCliente.setPromptText("Buscar cliente por nombre o documento...");
    }

    private void configurarColumnas() {

        colFecha.setCellValueFactory(c -> new SimpleStringProperty(DateUtils.format(c.getValue().getFecha())));
        colTipo.setCellValueFactory(c -> new SimpleStringProperty(Objects.toString(c.getValue().getTipo(), "")));
        colDescripcion.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getDescripcion()));
        colDebe.setCellValueFactory(c -> new SimpleStringProperty(CuentaCorrienteFormato.debe(c.getValue())));
        colHaber.setCellValueFactory(c -> new SimpleStringProperty(CuentaCorrienteFormato.haber(c.getValue())));
        colSaldo.setCellValueFactory(c -> new SimpleStringProperty(
                CuentaCorrienteFormato.saldo(c.getValue().getSaldo())));
        colUsuario.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getUsuarioNombreCompleto()));

        colEstado.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue()));
        colEstado.setCellFactory(column -> new TableCell<>() {

            @Override
            protected void updateItem(MovimientoCuentaCorrienteDto movimiento, boolean empty) {

                super.updateItem(movimiento, empty);

                String estado = empty || movimiento == null ? null : CuentaCorrienteFormato.estado(movimiento);

                if (estado == null) {
                    setGraphic(null);
                    return;
                }

                Label badge = new Label(estado);
                badge.getStyleClass().setAll("label", "estado-badge", CuentaCorrienteFormato.estiloEstado(movimiento));
                setGraphic(badge);
            }
        });
    }

    /** Imprimir el comprobante de cualquier pago; anular, sólo con permiso y si no está anulado. */
    private void configurarAcciones() {

        List<Accion<MovimientoCuentaCorrienteDto>> acciones = new ArrayList<>();

        acciones.add(new Accion<>(FontAwesomeSolid.PRINT, "Imprimir comprobante del pago", "btn-icon-edit",
                CuentaCorrienteFormato::tieneComprobante, this::imprimir));

        if (sesionUsuario.tienePermiso(PermisoCodigo.CUENTA_CORRIENTE_ANULAR_PAGO)) {
            acciones.add(new Accion<>(FontAwesomeSolid.BAN, "Anular pago", "btn-icon-delete",
                    CuentaCorrienteFormato::anulable, this::anular));
        }

        colAcciones.setCellFactory(column -> new RowActionsTableCell<>(acciones));
    }

    /** Muestra la cuenta del cliente, o el estado vacío si no hay ninguno elegido. */
    private void mostrar(ClienteDto cliente) {

        boolean conCliente = cliente != null && cliente.getId() != null;

        btnRegistrarPago.setDisable(!conCliente);
        btnResumen.setDisable(!conCliente);
        btnRecargo.setDisable(true);
        panelResumen.setVisible(conCliente);
        panelResumen.setManaged(conCliente);

        lblClienteBaja.setVisible(conCliente && !cliente.isActivo());
        lblClienteBaja.setManaged(lblClienteBaja.isVisible());

        if (!conCliente) {
            saldo = BigDecimal.ZERO;
            tblMovimientos.getItems().clear();
            lblSinResultados.setText("Elija un cliente para ver su cuenta corriente.");
            lblTotal.setText("");
            return;
        }

        execute(() -> {

            List<MovimientoCuentaCorrienteDto> historial = cuentaCorrienteService.historial(cliente.getId());

            saldo = historial.isEmpty() ? BigDecimal.ZERO : historial.get(historial.size() - 1).getSaldo();

            mostrarResumen(historial, cliente.getLimiteCredito());

            // Lo más reciente arriba.
            List<MovimientoCuentaCorrienteDto> recientes = new ArrayList<>(historial);
            Collections.reverse(recientes);
            tblMovimientos.getItems().setAll(recientes);

            lblSinResultados.setText("El cliente no tiene movimientos en su cuenta corriente.");
            lblTotal.setText("Total: " + historial.size()
                    + (historial.size() == 1 ? " movimiento" : " movimientos"));
        });
    }

    private void mostrarResumen(List<MovimientoCuentaCorrienteDto> historial, BigDecimal limite) {

        lblLimite.setText(CuentaCorrienteFormato.limite(limite));
        lblDisponible.setText(CuentaCorrienteFormato.disponible(limite, saldo));
        lblDisponible.setVisible(limite != null);
        lblDisponible.setManaged(limite != null);

        // Sólo hay deuda que actualizar si el cliente debe.
        btnRecargo.setDisable(saldo.signum() <= 0);

        lblTituloSaldo.setText(CuentaCorrienteFormato.tituloSaldo(saldo));
        lblSaldo.setText(CuentaCorrienteFormato.valorSaldo(saldo));

        tarjetaSaldo.getStyleClass().removeAll("tarjeta-peligro", "tarjeta-destacada");
        String estilo = CuentaCorrienteFormato.estiloSaldo(saldo);
        if (estilo != null) {
            tarjetaSaldo.getStyleClass().add(estilo);
        }

        lblVentasPendientes.setText(CuentaCorrienteFormato.ventasPendientes(historial));
        lblUltimoPago.setText(CuentaCorrienteFormato.ultimoPago(historial));
    }

    private void recargar() {
        mostrar(cmbCliente.getValue());
    }

    /** Registra el pago y ofrece imprimir el comprobante para el cliente. */
    private void registrarPago() {

        ClienteDto cliente = cmbCliente.getValue();

        if (cliente == null || cliente.getId() == null) {
            warning("Elija el cliente que paga.");
            return;
        }

        new RegistrarPagoDialog(cuentaCorrienteService, cliente, saldo).mostrar().ifPresent(pago -> {

            recargar();

            String mensaje = "Se registró el pago de " + CuentaCorrienteFormato.haber(pago)
                    + " de " + cliente.getNombreCompleto() + ".\nSaldo actual: "
                    + CuentaCorrienteFormato.saldo(saldo) + ".\n\n¿Desea imprimir el comprobante?";

            if (Dialogs.confirmar("Pago registrado", mensaje, "Imprimir", false)) {
                imprimir(pago);
            }
        });
    }

    /**
     * Pide el período, genera el resumen de cuenta en PDF, pregunta dónde
     * guardarlo y lo abre (desde el visor se imprime o se envía).
     */
    private void generarResumen() {

        ClienteDto cliente = cmbCliente.getValue();

        if (cliente == null || cliente.getId() == null) {
            warning("Elija el cliente.");
            return;
        }

        new ResumenCuentaDialog(cliente, LocalDate.now()).mostrar().ifPresent(periodo -> execute(() -> {

            byte[] pdf = cuentaCorrienteService.generarResumenPdf(cliente.getId(), periodo.desde(), periodo.hasta());

            FileChooser chooser = new FileChooser();
            chooser.setTitle("Guardar resumen de cuenta");
            chooser.setInitialFileName(CuentaCorrienteFormato.nombreArchivoResumen(cliente, periodo.hasta()));
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF (*.pdf)", "*.pdf"));

            if (carpetaResumenes != null && carpetaResumenes.isDirectory()) {
                chooser.setInitialDirectory(carpetaResumenes);
            }

            File elegido = chooser.showSaveDialog(btnResumen.getScene().getWindow());

            if (elegido == null) {
                return;
            }

            Path archivo = elegido.getName().toLowerCase().endsWith(".pdf")
                    ? elegido.toPath()
                    : elegido.toPath().resolveSibling(elegido.getName() + ".pdf");
            carpetaResumenes = archivo.toAbsolutePath().getParent().toFile();

            try {
                Files.write(archivo, pdf);
            } catch (IOException ex) {
                throw new BusinessException("No se pudo guardar el archivo " + archivo.getFileName()
                        + ". Si está abierto en otro programa, ciérrelo e intente de nuevo.");
            }

            hostServices.showDocument(archivo.toUri().toString());
        }));
    }

    /** Actualiza la deuda del cliente con un recargo por porcentaje (con vista previa). */
    private void aplicarRecargo() {

        ClienteDto cliente = cmbCliente.getValue();

        if (cliente == null || cliente.getId() == null) {
            warning("Elija el cliente.");
            return;
        }

        new AplicarRecargoDialog(cuentaCorrienteService, cliente, saldo).mostrar().ifPresent(recargo -> {
            recargar();
            success(CuentaCorrienteFormato.recargoAplicado(recargo));
        });
    }

    private void anular(MovimientoCuentaCorrienteDto pago) {

        new AnularPagoDialog(cuentaCorrienteService, pago).mostrar().ifPresent(anulacion -> {
            recargar();
            success(CuentaCorrienteFormato.pagoAnulado(pago));
        });
    }

    /** Imprime o reimprime el comprobante; si el pago está anulado sale marcado como ANULADO. */
    private void imprimir(MovimientoCuentaCorrienteDto pago) {
        execute(() -> impresionComprobante.enviar(cuentaCorrienteService.generarComprobantePago(pago.getId()),
                CuentaCorrienteFormato.nombreArchivo(pago.getId()), impresoraLocal.leer()));
    }
}
