package org.gestionComercio.controller.venta;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.TextFieldTableCell;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;
import org.gestionComercio.controller.base.AbstractController;
import org.gestionComercio.controller.venta.CarritoVenta.Cobro;
import org.gestionComercio.controller.venta.CarritoVenta.Renglon;
import org.gestionComercio.controller.facturacion.AutorizacionComprobantes;
import org.gestionComercio.controller.facturacion.FacturaElectronicaFormato;
import org.gestionComercio.controller.presupuesto.GuardarPresupuestoDialog;
import org.gestionComercio.controller.presupuesto.SalidaPresupuesto;
import org.gestionComercio.dto.arca.ComprobanteArcaDto;
import org.gestionComercio.dto.caja.EstadoEfectivoCaja;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.configuracion.ConfiguracionDto;
import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.dto.presupuesto.PresupuestoDto;
import org.gestionComercio.dto.presupuesto.PresupuestoParaVender;
import org.gestionComercio.dto.producto.ProductoDto;
import org.gestionComercio.dto.venta.CreditoDevolucion;
import org.gestionComercio.dto.venta.EtiquetaBalanzaDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.TipoComprobante;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.LimiteCreditoExcedidoException;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.navigation.DataReceiver;
import org.gestionComercio.navigation.Navigator;
import org.gestionComercio.precio.PreciosLista;
import org.gestionComercio.promocion.ImporteRenglon;
import org.gestionComercio.service.CobroQrService;
import org.gestionComercio.service.ConfiguracionService;
import org.gestionComercio.service.DevolucionService;
import org.gestionComercio.service.FacturacionElectronicaService;
import org.gestionComercio.service.PresupuestoService;
import org.gestionComercio.service.VentaService;
import org.gestionComercio.service.impl.mercadopago.RecuperacionCobrosQr;
import org.gestionComercio.service.impl.mercadopago.SeguimientoCobroQr;
import org.gestionComercio.util.CantidadConUnidad;
import org.gestionComercio.util.CantidadUtils;
import org.gestionComercio.util.DateUtils;
import org.gestionComercio.util.dialog.Dialogs;
import org.gestionComercio.view.component.SeleccionProductoDialog;
import org.gestionComercio.view.component.table.RowActionsTableCell;
import org.gestionComercio.view.component.table.RowActionsTableCell.Accion;
import org.kordamp.ikonli.fontawesome6.FontAwesomeSolid;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Controller;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Punto de venta: se cargan productos con el lector de código de barras o
 * buscándolos, se elige cliente (opcional) y forma de pago, y se confirma con
 * {@link VentaService#registrar}. Pensado para operar sólo con el teclado
 * (ver los atajos en {@link #atajo(KeyEvent)}).
 *
 * <p>Requiere una caja abierta del vendedor, salvo que la configuración del
 * sistema no la exija; si la necesita y no la tiene, lo indica y ofrece ir a
 * la caja. La forma de pago, el comprobante y el redondeo del total salen de
 * la configuración. Antes de confirmar vuelve a controlar el stock y, si
 * falta para algún producto, los informa todos juntos sin registrar nada.
 *
 * <p>Si esta PC puede cobrar con QR de Mercado Pago, Mercado Pago se ofrece
 * con verificación automática (se crea el cobro, se espera el pago en
 * {@link EsperaCobroQrDialog} y la venta se registra recién cuando se
 * acredita, con {@link VentaService#registrarCobroQr}) o manual, sin
 * verificación, que se registra como hasta ahora.
 *
 * <p>Esta clase se ocupa del carrito, la caja y la confirmación. El cliente y
 * el comprobante están en {@link ClienteYComprobante}; la forma de pago y los
 * importes, en {@link PanelCobro}; el cobro con QR, en {@link CobroConQr}.
 */
@Controller
@RequiredArgsConstructor
@Scope("prototype")
public class PuntoVentaController extends AbstractController implements DataReceiver<AperturaPuntoVenta> {

    private static final PseudoClass SIN_STOCK = PseudoClass.getPseudoClass("sin-stock");

    @FXML
    private BorderPane root;

    @FXML
    private Label lblCaja;

    @FXML
    private Button btnHistorial;

    @FXML
    private Button btnPresupuestos;

    @FXML
    private VBox panelSinCaja;

    @FXML
    private Button btnIrACaja;

    @FXML
    private Label lblSinAccesoCaja;

    @FXML
    private Button btnReintentar;

    /** Sin caja abierta no se vende, pero se puede presupuestar. */
    @FXML
    private Button btnArmarPresupuesto;

    @FXML
    private BorderPane panelVenta;

    @FXML
    private Label lblAvisoEfectivo;

    @FXML
    private TextField txtBuscar;

    @FXML
    private ListView<ProductoDto> lstSugerencias;

    @FXML
    private TextField txtCantidad;

    @FXML
    private Button btnAgregar;

    @FXML
    private TableView<Renglon> tblCarrito;

    @FXML
    private TableColumn<Renglon, String> colCodigo;

    @FXML
    private TableColumn<Renglon, String> colProducto;

    @FXML
    private TableColumn<Renglon, String> colCantidad;

    @FXML
    private TableColumn<Renglon, String> colPrecio;

    @FXML
    private TableColumn<Renglon, String> colSubtotal;

    @FXML
    private TableColumn<Renglon, Renglon> colDisponible;

    @FXML
    private TableColumn<Renglon, Void> colAcciones;

    @FXML
    private Label lblAvisoStock;

    @FXML
    private ComboBox<TipoComprobante> cmbTipoComprobante;

    @FXML
    private Label lblFactura;

    @FXML
    private ComboBox<ClienteDto> cmbCliente;

    /** La lista de precios del cliente; oculta si paga el precio de venta. */
    @FXML
    private Label lblListaPrecios;

    @FXML
    private ComboBox<OpcionPago> cmbFormaPago;

    @FXML
    private Label lblSubtotal;

    /** Lo que se ahorra por promociones; oculto si no hay ninguna aplicada. */
    @FXML
    private Label lblAhorro;

    @FXML
    private TextField txtDescuento;

    @FXML
    private Label lblTotal;

    @FXML
    private GridPane panelEfectivo;

    @FXML
    private TextField txtPagaCon;

    @FXML
    private Label lblVuelto;

    @FXML
    private Label lblError;

    /** Aviso de un cambio en curso: cuánto tiene el cliente a favor. */
    @FXML
    private Label lblCredito;

    /** Aviso del presupuesto que se está convirtiendo en venta. */
    @FXML
    private Label lblPresupuesto;

    @FXML
    private Button btnGuardarPresupuesto;

    @FXML
    private Button btnConfirmar;

    @FXML
    private Button btnCombinar;

    @FXML
    private Button btnVaciar;

    private final VentaService ventaService;
    private final Navigator navigator;
    private final ImpresionComprobante impresionComprobante;
    private final FacturacionElectronicaService facturacion;
    private final AutorizacionComprobantes autorizacion;

    private final ConfiguracionService configuracionService;
    private final CobroQrService cobroQrService;
    private final SeguimientoCobroQr seguimientoCobroQr;
    private final RecuperacionCobrosQr recuperacionCobrosQr;
    private final SesionUsuario sesionUsuario;
    private final DevolucionService devolucionService;
    private final PresupuestoService presupuestoService;
    private final SalidaPresupuesto salidaPresupuesto;

    private final CarritoVenta carrito = new CarritoVenta();

    private ClienteYComprobante clienteYComprobante;
    private PanelCobro cobro;
    private CobroConQr cobroConQr;

    /** Parámetros del sistema, leídos al abrir la pantalla (así rige un cambio sin reiniciar). */
    private ConfiguracionDto configuracion = ConfiguracionDto.porDefecto();

    /** Efectivo de la caja frente al monto máximo de la empresa; null si no hay caja o control. */
    private EstadoEfectivoCaja estadoEfectivo;

    /**
     * Si el usuario escribió en el campo Cantidad desde el último agregado.
     * Si no lo hizo y el producto se vende por kilo, litro o metro, se pide
     * la cantidad en una ventana en vez de agregar 1.
     */
    private boolean cantidadEscrita;

    /** Lo que el cliente tiene a favor por un cambio, para usarlo en la venta que se está cargando; o null. */
    private CreditoDevolucion credito;

    /** El presupuesto que se está convirtiendo en venta; o null. */
    private PresupuestoDto presupuesto;

    /** Si se abrió para armar un presupuesto, aunque no haya caja abierta. */
    private boolean presupuestar;

    /** Si se necesita una caja abierta y no la hay: sólo se pueden guardar presupuestos. */
    private boolean sinCaja;

    /** Productos que se van sugiriendo mientras se escribe en el buscador. */
    private SugerenciasProducto sugerencias;

    @Override
    public void setData(AperturaPuntoVenta data) {

        credito = data.credito();
        mostrarCredito();

        if (data.presupuestar()) {
            armarPresupuesto();
        }

        if (data.presupuestoId() != null) {
            cargarPresupuesto(data.presupuestoId());
        }
    }

    // ------------------------------------------------------------------
    // Presupuestos
    // ------------------------------------------------------------------

    private void armarPresupuesto() {
        presupuestar = true;
        verificarCaja();
    }

    private boolean puedePresupuestar() {
        return sesionUsuario.tienePermiso(PermisoCodigo.PRESUPUESTO_CREAR);
    }

    /**
     * Carga el presupuesto para convertirlo en venta: se convierte al
     * registrarla. Si venció, avisa y quedan los precios actuales.
     */
    private void cargarPresupuesto(Long id) {
        execute(() -> {

            PresupuestoParaVender datos = presupuestoService.paraVender(id);

            nuevaVenta();
            presupuesto = datos.presupuesto();

            List<String> avisos = new ArrayList<>();

            if (!clienteYComprobante.elegir(presupuesto.clienteId())) {
                avisos.add("No se encontró el cliente del presupuesto: elíjalo antes de confirmar.");
            }

            for (PresupuestoParaVender.Renglon renglon : datos.renglones()) {
                try {
                    carrito.agregar(renglon.producto(), renglon.cantidad());
                } catch (IllegalArgumentException e) {
                    avisos.add(e.getMessage() + " No se cargó.");
                }
            }

            datos.noDisponibles().forEach(nombre ->
                    avisos.add("\"" + nombre + "\" se dio de baja y no se cargó. Revise el descuento."));

            ponerPreciosAlDia();

            if (carrito.getPrecios().esPresupuesto()) {
                cobro.ponerDescuento(presupuesto.descuento());
            } else {
                avisos.add(0, "Venció el " + DateUtils.format(presupuesto.validoHasta())
                        + ": se usan los precios actuales, sin el descuento que tenía. Se había presupuestado "
                        + VentaFormato.importe(presupuesto.total()) + ".");
            }

            refrescarCarrito();

            if (!avisos.isEmpty()) {
                Dialogs.lista(Dialogs.Tipo.ADVERTENCIA, presupuesto.titulo(),
                        "Revise la venta antes de confirmarla:", avisos);
            }

            enfocarBusqueda();
        });
    }

    private void mostrarPresupuesto() {

        mostrar(lblPresupuesto, presupuesto != null);

        if (presupuesto != null) {
            lblPresupuesto.setText(presupuesto.titulo() + (carrito.getPrecios().esPresupuesto()
                    ? ": se respetan sus precios hasta el " + DateUtils.format(presupuesto.validoHasta()) + "."
                    : ": está vencido, se usan los precios actuales."));
        }
    }

    /** Guarda lo cargado como presupuesto y ofrece ver el PDF. */
    private void guardarPresupuesto() {

        if (!puedePresupuestar()) {
            return;
        }

        if (carrito.estaVacio()) {
            enfocarBusqueda();
            return;
        }

        if (credito != null) {
            warning("Está cargando un cambio: confirme la venta o vacíela antes de hacer un presupuesto.");
            return;
        }

        if (carrito.getPrecios().esPresupuesto()) {
            warning("Está vendiendo el " + presupuesto.titulo().toLowerCase()
                    + ", que sigue vigente. Para hacer otro, vacíe la venta y cargue los productos.");
            return;
        }

        if (!cobroConQr.resolverAnterior()) {
            return;
        }

        Cobro importes = cobro.calcularCombinado(carrito.subtotal());

        if (!importes.valido()) {
            warning(importes.error());
            return;
        }

        VentaDto pedido = pedido(importes);
        String resumen = "Cliente: " + clienteYComprobante.nombreCliente()
                + "\nTotal: " + VentaFormato.importe(importes.total());

        Optional<PresupuestoDto> guardado =
                new GuardarPresupuestoDialog(presupuestoService, pedido, resumen).mostrar();

        // Si no se guardó porque cambió un precio, los importes quedan al día.
        if (guardado.isEmpty()) {
            execute(this::ponerPreciosAlDia);
            refrescarCarrito();
            return;
        }

        nuevaVenta();

        if (Dialogs.confirmar("Presupuesto guardado", "Se guardó el " + guardado.get().titulo().toLowerCase()
                + ".\n\n¿Desea ver el PDF para imprimirlo o enviarlo?", "Ver PDF", false)) {
            execute(() -> salidaPresupuesto.abrir(guardado.get()));
        }

        enfocarBusqueda();
    }

    private void mostrarCredito() {
        mostrar(lblCredito, credito != null);
        lblCredito.setText(credito == null ? "" : "Cambio: " + VentaFormato.importe(credito.saldo())
                + " a favor por la devolución N° " + credito.devolucionId() + " (" + credito.cliente()
                + "). Cargue lo que se lleva y confirme: se descuentan del total.");
    }

    @Override
    protected void initializeComponents() {

        execute(() -> configuracion = configuracionService.vigente());

        configurarTabla();
        configurarClienteYComprobante();
        configurarCobro();

        mostrar(btnHistorial, navigator.puedeAcceder(AppView.VENTA_LIST));
        mostrar(btnPresupuestos, navigator.puedeAcceder(AppView.PRESUPUESTO_LIST));
        mostrar(btnGuardarPresupuesto, puedePresupuestar());
        mostrar(btnArmarPresupuesto, puedePresupuestar());

        verificarCaja();
        refrescarCarrito();
    }

    @Override
    protected void initializeEvents() {

        root.addEventFilter(KeyEvent.KEY_PRESSED, this::atajo);

        sugerencias = new SugerenciasProducto(txtBuscar, lstSugerencias,
                texto -> ventaService.sugerirProductos(texto, SugerenciasProducto.MAXIMO),
                carrito::precioDe, this::agregarSugerido);

        // Enter agrega la sugerencia marcada con las flechas; si no hay
        // ninguna marcada, busca lo escrito (código de barras, código o nombre).
        txtBuscar.setOnAction(e -> {
            if (!sugerencias.elegirMarcado()) {
                agregarDesdeBusqueda();
            }
        });
        btnAgregar.setOnAction(e -> {
            sugerencias.ocultar();
            agregarDesdeBusqueda();
        });

        txtBuscar.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DOWN && !tblCarrito.getItems().isEmpty()) {
                e.consume();
                enfocarTabla();
            }
        });

        txtCantidad.textProperty().addListener((obs, o, n) -> cantidadEscrita = true);

        // Enter en la cantidad agrega lo buscado, o vuelve a la búsqueda si está vacía.
        txtCantidad.setOnAction(e -> {
            if (txtBuscar.getText().isBlank()) {
                enfocarBusqueda();
            } else {
                agregarDesdeBusqueda();
            }
        });

        tblCarrito.setOnKeyPressed(this::teclaEnTabla);

        // Del cliente dependen los precios y el botón de confirmar (cuenta corriente exige cliente).
        clienteYComprobante.escuchar(this::cambiarCliente);

        // Enter en "paga con" confirma la venta (pide confirmación antes de registrar).
        cobro.escuchar(this::actualizarTotales, this::confirmar);

        btnConfirmar.setOnAction(e -> confirmar());
        btnCombinar.setOnAction(e -> combinarPagos());
        btnVaciar.setOnAction(e -> vaciar());

        btnHistorial.setOnAction(e -> navigator.navigate(AppView.VENTA_LIST));
        btnIrACaja.setOnAction(e -> navigator.navigate(AppView.CAJA));
        btnReintentar.setOnAction(e -> verificarCaja());
        btnPresupuestos.setOnAction(e -> navigator.navigate(AppView.PRESUPUESTO_LIST));
        btnArmarPresupuesto.setOnAction(e -> armarPresupuesto());
        btnGuardarPresupuesto.setOnAction(e -> guardarPresupuesto());
    }

    // ------------------------------------------------------------------
    // Configuración
    // ------------------------------------------------------------------

    private void configurarTabla() {

        colCodigo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getProducto().getCodigo()));
        colProducto.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getProducto().getNombre()));
        colProducto.setCellFactory(column -> new CeldaProducto());
        colPrecio.setCellValueFactory(c -> new SimpleStringProperty(VentaFormato.precioUnitario(
                c.getValue().getPrecioUnitario(), c.getValue().getProducto().getUnidadMedida())));
        colSubtotal.setCellValueFactory(c -> new SimpleStringProperty(VentaFormato.importe(c.getValue().getSubtotal())));

        // La cantidad se muestra con su unidad ("0,25 kg") y al editarla se
        // acepta también en otra unidad de la misma magnitud ("300 g").
        colCantidad.setCellValueFactory(c -> new SimpleStringProperty(VentaFormato.cantidad(
                c.getValue().getCantidad(), c.getValue().getProducto().getUnidadMedida())));
        colCantidad.setCellFactory(TextFieldTableCell.forTableColumn());
        colCantidad.setOnEditCommit(e -> cambiarCantidad(e.getRowValue(), e.getNewValue()));

        colDisponible.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue()));
        colDisponible.setCellFactory(column -> new TableCell<>() {

            private final Label badge = new Label();

            @Override
            protected void updateItem(Renglon renglon, boolean empty) {

                super.updateItem(renglon, empty);

                if (empty || renglon == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }

                String disponible = SeleccionProductoDialog.disponible(renglon.getProducto());

                if (renglon.superaStock()) {
                    badge.setText(disponible);
                    badge.getStyleClass().setAll("label", "estado-badge", "stock-bajo");
                    setText(null);
                    setGraphic(badge);
                } else {
                    setText(disponible);
                    setGraphic(null);
                }
            }
        });

        colAcciones.setCellFactory(column -> new RowActionsTableCell<>(List.of(
                new Accion<Renglon>(FontAwesomeSolid.PEN, "Cambiar cantidad (F3)", "btn-icon-edit",
                        r -> true, this::editarCantidad),
                new Accion<Renglon>(FontAwesomeSolid.TRASH, "Quitar (Supr)", "btn-icon-delete",
                        r -> true, this::quitar))));

        tblCarrito.setRowFactory(tabla -> new TableRow<>() {

            @Override
            protected void updateItem(Renglon renglon, boolean empty) {
                super.updateItem(renglon, empty);
                pseudoClassStateChanged(SIN_STOCK, !empty && renglon != null && renglon.superaStock());
            }
        });
    }

    /** El nombre del producto y, debajo, la promoción que se le aplica. */
    private static final class CeldaProducto extends TableCell<Renglon, String> {

        private final Label nombre = new Label();
        private final Label promocion = new Label();
        private final VBox contenido = new VBox(nombre, promocion);

        private CeldaProducto() {
            promocion.getStyleClass().add("promocion-aplicada");
        }

        @Override
        protected void updateItem(String texto, boolean empty) {

            super.updateItem(texto, empty);

            Renglon renglon = empty || getTableRow() == null ? null : getTableRow().getItem();

            if (renglon == null) {
                setText(empty ? null : texto);
                setGraphic(null);
                return;
            }

            ImporteRenglon importe = renglon.importe();
            boolean conPromocion = importe.promocion() != null;

            nombre.setText(texto);
            promocion.setText(conPromocion
                    ? importe.promocion() + ": −" + VentaFormato.importe(importe.descuento()) : "");
            mostrar(promocion, conPromocion);
            setText(null);
            setGraphic(contenido);
        }
    }

    private void configurarClienteYComprobante() {

        clienteYComprobante = new ClienteYComprobante(cmbCliente, cmbTipoComprobante, lblFactura, facturacion);

        List<ClienteDto> clientes = new ArrayList<>();
        execute(() -> clientes.addAll(ventaService.listarClientes()));
        clienteYComprobante.configurarClientes(clientes);

        boolean[] habilitada = {false};
        execute(() -> habilitada[0] = facturacion.estaHabilitada());
        clienteYComprobante.configurarComprobantes(habilitada[0], configuracion.getComprobantePorDefecto());
    }

    private void configurarCobro() {

        cobro = new PanelCobro(new PanelCobro.Controles(cmbFormaPago, panelEfectivo, txtDescuento, txtPagaCon,
                lblSubtotal, lblTotal, lblVuelto, lblError, btnConfirmar, btnCombinar));

        boolean[] qrDisponible = {false};
        execute(() -> qrDisponible[0] = cobroQrService.disponible());
        cobro.configurar(configuracion, qrDisponible[0]);

        cobroConQr = new CobroConQr(ventaService, cobroQrService, seguimientoCobroQr, recuperacionCobrosQr,
                new PantallaDelCobroQr());
    }

    /** Lo que hace la pantalla según cómo termina un cobro con QR. */
    private final class PantallaDelCobroQr implements CobroConQr.Pantalla {

        @Override
        public void cobroNoCreado() {
            execute(PuntoVentaController.this::ponerPreciosAlDia);
            refrescarCarrito();
            verificarCaja();
        }

        @Override
        public void quitarFormaPago() {
            cobro.quitarFormaPago();
        }

        @Override
        public void elegirFormaPago() {
            cobro.elegirFormaPago();
        }

        @Override
        public void enfocarBusqueda() {
            PuntoVentaController.this.enfocarBusqueda();
        }

        @Override
        public void ventaRegistrada(VentaDto guardada) {

            nuevaVenta();

            mostrarRegistrada(guardada, "Mercado Pago acreditó el pago.\n",
                    "Total cobrado: " + VentaFormato.importe(guardada.getTotal()));

            // Mantiene el comportamiento de una venta normal (el aviso del efectivo de la caja).
            execute(() -> actualizarEfectivo(true));
        }
    }

    // ------------------------------------------------------------------
    // Factura electrónica
    // ------------------------------------------------------------------

    /**
     * Pide el CAE de la factura recién registrada y, si ARCA la autorizó,
     * ofrece imprimirla. Si no, la venta queda registrada con la factura
     * pendiente y se informa el motivo.
     */
    private void autorizarFactura(VentaDto guardada, String encabezado, String totales) {

        autorizacion.autorizar(guardada.getId(), (comprobantes, resultado) -> {

            ComprobanteArcaDto factura = comprobantes.stream()
                    .filter(c -> c.getTipoComprobante() == guardada.getTipoComprobante())
                    .findFirst()
                    .orElse(null);

            String registro = encabezado + "Se registró la venta.\n" + totales + "\n\n" + resultado.mensaje();

            if (factura != null && factura.isAutorizado()) {

                guardada.setFactura(factura);

                if (Dialogs.confirmar(resultado.titulo(), registro + "\n\n¿Desea imprimir la factura?",
                        "Imprimir", false)) {
                    execute(() -> impresionComprobante.imprimir(guardada));
                }

            } else {
                AutorizacionComprobantes.mostrar(new FacturaElectronicaFormato.Resultado(
                        resultado.tipo(), resultado.titulo(), registro, false));
            }

            enfocarBusqueda();
        });
    }

    private static String totales(VentaDto guardada, BigDecimal vuelto) {

        String cuentaCorriente = VentaFormato.cargaCuentaCorriente(guardada);

        return "Total: " + VentaFormato.importe(guardada.getTotal())
                + (vuelto == null ? "" : "\nVuelto: " + VentaFormato.importe(vuelto))
                + (cuentaCorriente == null ? "" : "\n" + cuentaCorriente);
    }

    // ------------------------------------------------------------------
    // Caja
    // ------------------------------------------------------------------

    private void verificarCaja() {

        execute(() -> {

            boolean abierta = ventaService.tieneCajaAbierta();

            // Si la configuración no exige caja, se vende igual: la venta queda sin caja.
            boolean puedeVender = abierta || !configuracion.exigeCaja();

            sinCaja = !puedeVender;

            boolean mostrarVenta = puedeVender || presupuestar;

            mostrar(panelVenta, mostrarVenta);
            mostrar(panelSinCaja, !mostrarVenta);

            lblCaja.setText(abierta ? "Caja abierta" : puedeVender ? "Sin caja: las ventas no se suman a una caja"
                    : presupuestar ? "Sin caja abierta: sólo presupuestos" : "Sin caja abierta");
            lblCaja.getStyleClass().setAll("label", "estado-badge", abierta ? "estado-activo" : "estado-inactivo");

            boolean accesoCaja = navigator.puedeAcceder(AppView.CAJA);
            mostrar(btnIrACaja, accesoCaja);
            mostrar(lblSinAccesoCaja, !accesoCaja);

            actualizarEfectivo(false);

            if (mostrarVenta) {
                enfocarBusqueda();
            }
        });
    }

    /**
     * Consulta el efectivo de la caja: muestra la franja de aviso y, con la
     * caja bloqueada, deshabilita la confirmación de la venta.
     *
     * @param avisarCambios true para mostrar un cartel si recién se alcanzó el monto o se bloqueó la caja
     */
    private void actualizarEfectivo(boolean avisarCambios) {

        EstadoEfectivoCaja anterior = estadoEfectivo;
        estadoEfectivo = ventaService.estadoEfectivoCaja().orElse(null);

        String mensaje = estadoEfectivo == null ? null : estadoEfectivo.mensaje();

        mostrar(lblAvisoEfectivo, mensaje != null);
        lblAvisoEfectivo.setText(Objects.toString(mensaje, ""));
        lblAvisoEfectivo.getStyleClass().setAll("label", cajaBloqueada() ? "form-error" : "form-warning");

        actualizarTotales();

        if (!avisarCambios || mensaje == null) {
            return;
        }

        boolean recienAlcanzado = anterior == null || !anterior.montoAlcanzado();
        boolean recienBloqueada = cajaBloqueada() && (anterior == null || !anterior.bloqueada());

        if (recienAlcanzado || recienBloqueada) {
            Dialogs.advertencia(cajaBloqueada() ? "Caja bloqueada" : "Retire dinero de la caja", mensaje);
        }
    }

    private boolean cajaBloqueada() {
        return estadoEfectivo != null && estadoEfectivo.bloqueada();
    }

    // ------------------------------------------------------------------
    // Carrito
    // ------------------------------------------------------------------

    /**
     * Busca lo escrito: primero un código exacto (lector de código de barras o
     * código interno); si no, una etiqueta de balanza, que ya trae la cantidad;
     * si no, por nombre o código. Con una sola coincidencia la
     * agrega directamente; con varias deja elegir.
     */
    private void agregarDesdeBusqueda() {

        String texto = txtBuscar.getText() == null ? "" : txtBuscar.getText().trim();

        if (texto.isEmpty()) {
            enfocarBusqueda();
            return;
        }

        if (!cantidadEntendible()) {
            return;
        }

        execute(() -> {

            Optional<ProductoDto> producto = ventaService.buscarProductoPorCodigo(texto);

            if (producto.isEmpty() && agregarEtiquetaDeBalanza(texto)) {
                return;
            }

            if (producto.isEmpty()) {

                List<ProductoDto> coincidencias = ventaService.buscarProductos(texto);

                if (coincidencias.isEmpty()) {
                    warning("No se encontró ningún producto con \"" + texto + "\".");
                    enfocarBusqueda();
                    return;
                }

                producto = coincidencias.size() == 1
                        ? Optional.of(coincidencias.get(0))
                        : new SeleccionProductoDialog(coincidencias, texto, "Precio", carrito::precioDe).mostrar();
            }

            if (producto.isEmpty()) {
                enfocarBusqueda();
                return;
            }

            agregarElegido(producto.get());
        });
    }

    /**
     * Si el código es de una etiqueta de balanza, agrega el producto con su
     * peso o importe (lo escrito en Cantidad no se usa) o avisa por qué no se pudo.
     *
     * @return false si no es una etiqueta de balanza
     */
    private boolean agregarEtiquetaDeBalanza(String texto) {

        try {

            Optional<EtiquetaBalanzaDto> etiqueta = ventaService.leerEtiquetaBalanza(texto);

            if (etiqueta.isEmpty()) {
                return false;
            }

            mostrarAgregado(carrito.agregar(etiqueta.get()));

        } catch (BusinessException | IllegalArgumentException e) {
            warning(e.getMessage());
            enfocarBusqueda();
        }

        return true;
    }

    /** Agrega el producto elegido en las sugerencias del buscador. */
    private void agregarSugerido(ProductoDto producto) {
        if (cantidadEntendible()) {
            execute(() -> agregarElegido(producto));
        }
    }

    /**
     * Controla que se entienda lo escrito en Cantidad (todavía sin el
     * producto, que define la unidad); si no, avisa y deja el foco ahí.
     */
    private boolean cantidadEntendible() {

        try {
            CantidadConUnidad.leer(txtCantidad.getText());
            return true;
        } catch (IllegalArgumentException e) {
            warning(e.getMessage());
            txtCantidad.requestFocus();
            txtCantidad.selectAll();
            return false;
        }
    }

    /**
     * Agrega el producto con la cantidad escrita, pasada a su unidad. Si se
     * vende por kilo, litro o metro y no se escribió cantidad, pregunta cuánto.
     */
    private void agregarElegido(ProductoDto elegido) {

        if (!cantidadEscrita && CarritoVenta.pideCantidad(elegido)) {
            new CantidadFraccionadaDialog(elegido, carrito.precioDe(elegido)).mostrar().ifPresentOrElse(
                    cantidad -> agregar(elegido, cantidad),
                    this::enfocarBusqueda);
            return;
        }

        BigDecimal cantidad;

        try {
            cantidad = Objects.requireNonNullElse(
                    CantidadConUnidad.leer(txtCantidad.getText(), elegido.getUnidadMedida()), BigDecimal.ONE);
        } catch (IllegalArgumentException e) {
            warning(e.getMessage());
            txtCantidad.requestFocus();
            txtCantidad.selectAll();
            return;
        }

        agregar(elegido, cantidad);
    }

    /** Vuelve la cantidad a 1, como si no se hubiera escrito nada. */
    private void reiniciarCantidad() {
        txtCantidad.setText("1");
        cantidadEscrita = false;
    }

    private void agregar(ProductoDto producto, BigDecimal cantidad) {

        Renglon renglon;

        try {
            renglon = carrito.agregar(producto, cantidad);
        } catch (IllegalArgumentException e) {
            warning(e.getMessage());
            txtCantidad.requestFocus();
            txtCantidad.selectAll();
            return;
        }

        mostrarAgregado(renglon);
    }

    /** Marca el renglón agregado y deja la pantalla lista para el producto siguiente. */
    private void mostrarAgregado(Renglon renglon) {

        // Al empezar cada venta: la pantalla puede quedar abierta de un día para el otro.
        if (carrito.getRenglones().size() == 1) {
            ponerPreciosAlDia();
        }

        refrescarCarrito();

        tblCarrito.getSelectionModel().select(renglon);
        tblCarrito.scrollTo(renglon);

        txtBuscar.clear();
        reiniciarCantidad();
        enfocarBusqueda();
    }

    /** Las promociones vigentes y los precios del cliente elegido. */
    private void ponerPreciosAlDia() {
        carrito.setPromociones(ventaService.promocionesVigentes());
        cargarPrecios();
    }

    private void cargarPrecios() {

        Long clienteId = clienteYComprobante.clienteId();

        carrito.setPrecios(presupuesto != null ? ventaService.preciosDelPresupuesto(clienteId, presupuesto.id())
                : clienteId == null ? PreciosLista.SIN_LISTA : ventaService.preciosDelCliente(clienteId));
        mostrarLista();
        mostrarPresupuesto();
    }

    /** Recalcula lo ya cargado con los precios del cliente elegido. */
    private void cambiarCliente() {

        // Si no se pueden leer, no quedan los del cliente anterior.
        carrito.setPrecios(PreciosLista.SIN_LISTA);
        mostrarLista();

        execute(this::cargarPrecios);
        refrescarCarrito();
    }

    private void mostrarLista() {
        PreciosLista precios = carrito.getPrecios();
        mostrar(lblListaPrecios, precios.esLista());
        lblListaPrecios.setText(precios.esLista() ? "Lista de precios: " + precios.nombre() : "");
    }

    private void cambiarCantidad(Renglon renglon, String texto) {

        try {
            carrito.cambiarCantidad(renglon, texto);
        } catch (IllegalArgumentException e) {
            warning(e.getMessage());
        }

        refrescarCarrito();
        tblCarrito.getSelectionModel().select(renglon);
        Platform.runLater(tblCarrito::requestFocus);
    }

    private void editarCantidad(Renglon renglon) {

        int fila = tblCarrito.getItems().indexOf(renglon);

        if (fila < 0) {
            return;
        }

        tblCarrito.requestFocus();
        tblCarrito.getSelectionModel().select(fila);
        tblCarrito.edit(fila, colCantidad);
    }

    private void quitar(Renglon renglon) {

        int fila = tblCarrito.getItems().indexOf(renglon);

        carrito.quitar(renglon);
        refrescarCarrito();

        if (tblCarrito.getItems().isEmpty()) {
            enfocarBusqueda();
            return;
        }

        tblCarrito.getSelectionModel().select(Math.min(fila, tblCarrito.getItems().size() - 1));
        tblCarrito.requestFocus();
    }

    private void refrescarCarrito() {

        tblCarrito.getItems().setAll(carrito.getRenglones());
        tblCarrito.refresh();

        List<Renglon> sinStock = carrito.sinStockSuficiente();

        mostrar(lblAvisoStock, !sinStock.isEmpty());
        lblAvisoStock.setText(sinStock.isEmpty() ? "" : "Sin stock suficiente: " + sinStock.stream()
                .map(r -> r.getProducto().getNombre()
                        + " (disponible " + CantidadUtils.formatear(r.getProducto().getStock())
                        + ", en la venta " + CantidadUtils.formatear(r.cantidadEnVenta()) + ")")
                .collect(Collectors.joining("; "))
                + ". Corrija las cantidades antes de confirmar.");

        actualizarTotales();
    }

    // ------------------------------------------------------------------
    // Cobro
    // ------------------------------------------------------------------

    private void actualizarTotales() {

        BigDecimal ahorro = carrito.ahorro();
        mostrar(lblAhorro, ahorro.signum() > 0);
        lblAhorro.setText("Ahorra " + VentaFormato.importe(ahorro) + " por promociones");

        cobro.actualizar(new PanelCobro.Venta(carrito.subtotal(), carrito.estaVacio(),
                clienteYComprobante.clienteId() != null, cajaBloqueada() || sinCaja));
    }

    /**
     * Lo que se controla antes de cobrar, sea con una forma de pago o con varias.
     *
     * @return false si no se puede cobrar ahora (ya se avisó por qué)
     */
    private boolean puedeCobrar() {

        if (carrito.estaVacio()) {
            enfocarBusqueda();
            return false;
        }

        if (sinCaja) {
            warning("Abra la caja para vender. Sin caja abierta sólo se pueden guardar presupuestos.");
            return false;
        }

        // Antes de volver a cobrar, el cobro con QR anterior se retoma o se deja de lado a sabiendas.
        if (!cobroConQr.resolverAnterior()) {
            return false;
        }

        // Con la caja bloqueada se vuelve a consultar: pudo haberse retirado dinero desde otra pantalla.
        if (cajaBloqueada()) {

            execute(() -> actualizarEfectivo(false));

            if (cajaBloqueada()) {
                warning(estadoEfectivo.mensaje());
                return false;
            }
        }

        return true;
    }

    private void confirmar() {

        if (!puedeCobrar()) {
            return;
        }

        // Con un crédito a favor, lo que falte se cobra junto con él.
        if (credito != null) {
            combinarPagos();
            return;
        }

        // Después de un cobro con QR sin pago no queda ninguna elegida: se elige a sabiendas.
        if (cobro.opcion() == null) {
            warning(PanelCobro.SIN_FORMA_PAGO);
            cobro.elegirFormaPago();
            return;
        }

        if (cobro.faltaCliente(clienteYComprobante.clienteId() != null)) {
            warning(PanelCobro.CUENTA_CORRIENTE_SIN_CLIENTE);
            clienteYComprobante.elegirCliente();
            return;
        }

        Cobro importes = cobro.calcular(carrito.subtotal());

        if (!importes.valido()) {
            warning(importes.error());
            return;
        }

        boolean conQr = cobro.conQr();
        String accion = cobro.accion();
        boolean[] registrada = {false};
        boolean[] cobrando = {false};

        execute(() -> {

            if (faltaStock()) {
                return;
            }

            if (conQr) {
                if (!Dialogs.confirmar("Cobrar con QR", resumen(importes) + "\n\nSe crea el cobro en Mercado Pago "
                        + "y se espera el pago: la venta se registra cuando se acredita.", accion, false)) {
                    return;
                }
            } else if (!Dialogs.confirmar("Confirmar venta", resumen(importes)
                    + "\n\nLa venta se registra al confirmar.", accion, false)) {
                return;
            }

            VentaDto pedido = pedido(importes);
            pedido.setFormaPago(cobro.formaPago());

            if (conQr) {
                cobrando[0] = true;
                cobroConQr.iniciar(pedido);
                return;
            }

            VentaDto guardada;

            try {
                guardada = ventaService.registrar(pedido);
            } catch (LimiteCreditoExcedidoException e) {

                // Se pasa del límite de crédito del cliente: sólo se registra si alguien lo autoriza.
                Optional<VentaDto> autorizada = new AutorizarLimiteCreditoDialog(ventaService, pedido, e,
                        sesionUsuario.tienePermiso(PermisoCodigo.CUENTA_CORRIENTE_AUTORIZAR_LIMITE)).mostrar();

                if (autorizada.isEmpty()) {
                    return;
                }

                guardada = autorizada.get();
            }

            registrada[0] = true;

            nuevaVenta();

            mostrarRegistrada(guardada, "", totales(guardada, importes.vuelto()));
        });

        // El cobro con QR sigue en segundo plano: él se ocupa de lo que viene después.
        if (!cobrando[0]) {
            despuesDeCobrar(registrada[0]);
        }
    }

    /** Cobra la venta entre varias formas de pago: se cargan en una ventana y al completar el total se registra. */
    private void combinarPagos() {

        if (!puedeCobrar()) {
            return;
        }

        Cobro importes = cobro.calcularCombinado(carrito.subtotal());

        if (!importes.valido()) {
            warning(importes.error());
            return;
        }

        if (importes.total().signum() == 0) {
            warning("El total es cero: no hay nada para repartir entre formas de pago.");
            return;
        }

        boolean[] registrada = {false};

        execute(() -> {

            if (faltaStock()) {
                return;
            }

            Optional<PagosCombinados> pagos =
                    new PagoCombinadoDialog(importes.total(), cobro.combinables(), credito,
                            devolucionService::credito).mostrar();

            if (pagos.isEmpty()) {
                return;
            }

            VentaDto pedido = pedido(importes);
            pedido.setPagos(pagos.get().pagos());

            VentaDto guardada = ventaService.registrar(pedido);

            registrada[0] = true;

            nuevaVenta();

            mostrarRegistrada(guardada, "", totales(guardada, pagos.get().vuelto()));
        });

        despuesDeCobrar(registrada[0]);
    }

    /** Vuelve a controlar contra el stock actual: pudo cambiar desde que se agregó el producto. */
    private boolean faltaStock() {

        List<String> faltantes = ventaService.verificarStock(carrito.toDetalles());

        if (faltantes.isEmpty()) {
            return false;
        }

        Dialogs.lista(Dialogs.Tipo.ADVERTENCIA, "Stock insuficiente",
                "No se puede confirmar la venta. Corrija las cantidades o quite estos productos:", faltantes);
        return true;
    }

    /** La venta cargada en la pantalla, todavía sin su forma de pago. */
    private VentaDto pedido(Cobro importes) {
        return VentaDto.builder()
                .tipoComprobante(clienteYComprobante.comprobante())
                .clienteId(clienteYComprobante.clienteId())
                .listaPrecios(carrito.getPrecios().nombre())
                .presupuestoId(presupuesto == null ? null : presupuesto.id())
                .descuento(importes.descuento())
                .detalles(new ArrayList<>(carrito.toDetalles()))
                .build();
    }

    private void despuesDeCobrar(boolean registrada) {

        // Si se cerró la caja (o se bloqueó por exceso de efectivo) mientras tanto, la pantalla lo muestra.
        // Y si no se registró porque cambió una promoción o la lista de precios, los importes quedan al día.
        if (!registrada) {
            execute(this::ponerPreciosAlDia);
            refrescarCarrito();
            verificarCaja();
            return;
        }

        // Después de la venta (y de sus carteles), avisa si recién se alcanzó el monto o se bloqueó la caja.
        execute(() -> actualizarEfectivo(true));
    }

    /**
     * Factura electrónica: pide el CAE. Si no, ofrece imprimir el comprobante.
     *
     * @param encabezado texto antes de "Se registró la venta" (vacío o terminado en salto de línea)
     */
    private void mostrarRegistrada(VentaDto guardada, String encabezado, String totales) {

        if (guardada.getTipoComprobante() != null && guardada.getTipoComprobante().esElectronico()) {
            autorizarFactura(guardada, encabezado, totales);
            return;
        }

        String registro = encabezado + "Se registró la venta " + guardada.getComprobante() + ".\n\n"
                + totales
                + "\n\n¿Desea imprimir el comprobante?";

        // La venta ya quedó registrada: si falla la impresión se avisa aparte
        // y se puede reimprimir desde el listado de ventas.
        if (Dialogs.confirmar("Venta registrada", registro, "Imprimir", false)) {
            execute(() -> impresionComprobante.imprimir(guardada));
        }

        enfocarBusqueda();
    }

    private String resumen(Cobro importes) {

        StringBuilder texto = new StringBuilder()
                .append("Comprobante: ").append(clienteYComprobante.comprobante()).append('\n')
                .append("Cliente: ").append(clienteYComprobante.nombreCliente()).append('\n')
                .append(carrito.getPrecios().esLista()
                        ? "Lista de precios: " + carrito.getPrecios().nombre() + '\n' : "")
                .append(presupuesto != null ? presupuesto.titulo() + '\n' : "")
                .append("Forma de pago: ").append(cobro.opcion()).append('\n')
                .append("Productos: ").append(carrito.getRenglones().size()).append('\n');

        if (carrito.ahorro().signum() > 0) {
            texto.append("Ahorro por promociones: ").append(VentaFormato.importe(carrito.ahorro())).append('\n');
        }

        if (importes.descuento() != null && importes.descuento().signum() > 0) {
            texto.append("Descuento: ").append(VentaFormato.importe(importes.descuento())).append('\n');
        }

        if (importes.redondeo() != null && importes.redondeo().signum() > 0) {
            texto.append("Redondeo: −").append(VentaFormato.importe(importes.redondeo())).append('\n');
        }

        texto.append("Total: ").append(VentaFormato.importe(importes.total()));

        if (importes.vuelto() != null) {
            texto.append("\nPaga con: ").append(VentaFormato.importe(importes.pagaCon()))
                    .append("\nVuelto: ").append(VentaFormato.importe(importes.vuelto()));
        }

        return texto.toString();
    }

    private void vaciar() {

        String pregunta = "¿Quitar todos los productos de la venta actual?";

        Optional<CobroQrDto> sinResolver = cobroConQr.sinResolver();

        if (sinResolver.isPresent()) {
            pregunta += "\n\nEl cobro con QR de " + VentaFormato.importe(sinResolver.get().getImporte())
                    + " (referencia " + sinResolver.get().getReferencia() + ") sigue sin resolver y esta "
                    + "pantalla deja de seguirlo. Si el cliente lo paga, revíselo en Mercado Pago.";
        }

        if ((!carrito.estaVacio() || sinResolver.isPresent()) && !confirm("Vaciar venta", pregunta)) {
            return;
        }

        cobroConQr.olvidar();

        nuevaVenta();
        enfocarBusqueda();
    }

    private void nuevaVenta() {
        credito = null;
        mostrarCredito();

        presupuesto = null;
        mostrarPresupuesto();

        carrito.vaciar();
        txtBuscar.clear();
        reiniciarCantidad();
        cobro.reiniciar();
        clienteYComprobante.reiniciar();

        // La venta siguiente empieza sin cliente: no quedan los precios del presupuesto.
        carrito.setPrecios(PreciosLista.SIN_LISTA);
        mostrarLista();

        refrescarCarrito();
    }

    // ------------------------------------------------------------------
    // Teclado
    // ------------------------------------------------------------------

    /**
     * Atajos de la pantalla: F2 buscar, F3 cambiar cantidad, F4 cliente,
     * F5 forma de pago, F6 descuento, F7 paga con, F8 vaciar, F9 comprobante,
     * F10 combinar formas de pago, F11 guardar presupuesto, F12 confirmar.
     */
    private void atajo(KeyEvent e) {

        if (!panelVenta.isVisible()) {
            return;
        }

        switch (e.getCode()) {
            case F2 -> enfocarBusqueda();
            case F3 -> {
                Renglon seleccionado = tblCarrito.getSelectionModel().getSelectedItem();
                if (seleccionado != null) {
                    editarCantidad(seleccionado);
                } else if (!tblCarrito.getItems().isEmpty()) {
                    editarCantidad(tblCarrito.getItems().get(tblCarrito.getItems().size() - 1));
                }
            }
            case F4 -> clienteYComprobante.elegirCliente();
            case F5 -> cobro.elegirFormaPago();
            case F6 -> cobro.enfocarDescuento();
            case F7 -> cobro.enfocarPagaCon();
            case F8 -> vaciar();
            case F9 -> clienteYComprobante.elegirComprobante();
            case F10 -> combinarPagos();
            case F11 -> guardarPresupuesto();
            case F12 -> confirmar();
            default -> {
                return;
            }
        }

        e.consume();
    }

    /** Supr quita el renglón; + y − suman o restan uno a la cantidad. */
    private void teclaEnTabla(KeyEvent e) {

        Renglon renglon = tblCarrito.getSelectionModel().getSelectedItem();

        if (renglon == null || tblCarrito.getEditingCell() != null) {
            return;
        }

        if (e.getCode() == KeyCode.DELETE) {
            e.consume();
            quitar(renglon);
            return;
        }

        boolean mas = e.getCode() == KeyCode.ADD || e.getCode() == KeyCode.PLUS || "+".equals(e.getText());
        boolean menos = e.getCode() == KeyCode.SUBTRACT || e.getCode() == KeyCode.MINUS || "-".equals(e.getText());

        if (mas || menos) {
            e.consume();
            if (carrito.sumar(renglon, mas ? BigDecimal.ONE : BigDecimal.ONE.negate())) {
                refrescarCarrito();
                tblCarrito.getSelectionModel().select(renglon);
            }
        }
    }

    private void enfocarBusqueda() {
        Platform.runLater(() -> enfocar(txtBuscar));
    }

    private void enfocarTabla() {
        tblCarrito.requestFocus();
        if (tblCarrito.getSelectionModel().isEmpty()) {
            tblCarrito.getSelectionModel().selectLast();
        }
    }

    private static void enfocar(TextField campo) {
        campo.requestFocus();
        campo.selectAll();
    }

    private static void mostrar(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }
}
