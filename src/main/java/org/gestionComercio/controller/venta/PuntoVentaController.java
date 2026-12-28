package org.gestionComercio.controller.venta;

import javafx.application.Platform;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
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
import org.gestionComercio.dto.arca.ComprobanteArcaDto;
import org.gestionComercio.dto.caja.EstadoEfectivoCaja;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.configuracion.ConfiguracionDto;
import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.dto.producto.ProductoDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.enums.ComprobantePorDefecto;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.TipoComprobante;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ErroresInesperados;
import org.gestionComercio.exception.LimiteCreditoExcedidoException;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.navigation.Navigator;
import org.gestionComercio.service.CobroQrService;
import org.gestionComercio.service.ConfiguracionService;
import org.gestionComercio.service.FacturacionElectronicaService;
import org.gestionComercio.service.VentaService;
import org.gestionComercio.service.impl.mercadopago.RecuperacionCobrosQr;
import org.gestionComercio.service.impl.mercadopago.SeguimientoCobroQr;
import org.gestionComercio.util.CantidadConUnidad;
import org.gestionComercio.util.CantidadUtils;
import org.gestionComercio.util.dialog.Dialogs;
import org.gestionComercio.view.component.ComboBoxBusqueda;
import org.gestionComercio.view.component.SeleccionProductoDialog;
import org.gestionComercio.view.component.TareaEnSegundoPlano;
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
 */
@Controller
@RequiredArgsConstructor
@Scope("prototype")
public class PuntoVentaController extends AbstractController {

    private static final PseudoClass SIN_STOCK = PseudoClass.getPseudoClass("sin-stock");

    /** Opción fija del combo de clientes: la venta queda sin cliente. */
    private static final ClienteDto CONSUMIDOR_FINAL = ClienteDto.builder().nombre(VentaDto.CONSUMIDOR_FINAL).build();

    private static final String SIN_FORMA_PAGO = "Elija la forma de pago (F5) para confirmar la venta.";

    private static final String CUENTA_CORRIENTE_SIN_CLIENTE =
            "Para vender en cuenta corriente elija el cliente (F4).";

    @FXML
    private BorderPane root;

    @FXML
    private Label lblCaja;

    @FXML
    private Button btnHistorial;

    @FXML
    private VBox panelSinCaja;

    @FXML
    private Button btnIrACaja;

    @FXML
    private Label lblSinAccesoCaja;

    @FXML
    private Button btnReintentar;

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

    @FXML
    private ComboBox<OpcionPago> cmbFormaPago;

    @FXML
    private Label lblSubtotal;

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

    @FXML
    private Button btnConfirmar;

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

    private final CarritoVenta carrito = new CarritoVenta();

    /** Si esta PC puede cobrar con QR de Mercado Pago (se consulta al abrir la pantalla). */
    private boolean qrDisponible;

    /**
     * Último cobro con QR de esta venta que no se resolvió: quedó pendiente
     * (no se pudo confirmar el pago ni la cancelación) o se acreditó y no se
     * pudo registrar su venta. Antes de volver a cobrar se avisa y se ofrece retomarlo.
     */
    private CobroQrDto cobroSinResolver;

    /** Si se ofrecen facturas electrónicas (se consulta al abrir la pantalla). */
    private boolean facturacionHabilitada;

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

    /** Productos que se van sugiriendo mientras se escribe en el buscador. */
    private SugerenciasProducto sugerencias;

    @Override
    protected void initializeComponents() {

        execute(() -> configuracion = configuracionService.vigente());

        configurarTabla();
        configurarCliente();

        execute(() -> qrDisponible = cobroQrService.disponible());

        cmbFormaPago.getItems().setAll(OpcionPago.delPuntoDeVenta(qrDisponible));
        cmbFormaPago.setValue(formaPagoPorDefecto());

        configurarComprobantes();

        mostrar(btnHistorial, navigator.puedeAcceder(AppView.VENTA_LIST));

        verificarCaja();
        refrescarCarrito();
    }

    @Override
    protected void initializeEvents() {

        root.addEventFilter(KeyEvent.KEY_PRESSED, this::atajo);

        sugerencias = new SugerenciasProducto(txtBuscar, lstSugerencias,
                texto -> ventaService.sugerirProductos(texto, SugerenciasProducto.MAXIMO),
                this::agregarSugerido);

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

        cmbCliente.valueProperty().addListener((obs, o, n) -> {
            actualizarFactura();
            // Cuenta corriente exige cliente: el botón de confirmar depende del cliente elegido.
            actualizarTotales();
        });
        cmbTipoComprobante.valueProperty().addListener((obs, o, n) -> mostrarAvisoFactura());

        cmbFormaPago.valueProperty().addListener((obs, o, n) -> {
            mostrar(panelEfectivo, n != null && n.efectivo());
            actualizarTotales();
        });

        txtDescuento.textProperty().addListener((obs, o, n) -> actualizarTotales());
        txtPagaCon.textProperty().addListener((obs, o, n) -> actualizarTotales());

        // Enter en "paga con" confirma la venta (pide confirmación antes de registrar).
        txtPagaCon.setOnAction(e -> confirmar());

        btnConfirmar.setOnAction(e -> confirmar());
        btnVaciar.setOnAction(e -> vaciar());

        btnHistorial.setOnAction(e -> navigator.navigate(AppView.VENTA_LIST));
        btnIrACaja.setOnAction(e -> navigator.navigate(AppView.CAJA));
        btnReintentar.setOnAction(e -> verificarCaja());
    }

    // ------------------------------------------------------------------
    // Configuración
    // ------------------------------------------------------------------

    private void configurarTabla() {

        colCodigo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getProducto().getCodigo()));
        colProducto.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getProducto().getNombre()));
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

    /** Combo con búsqueda por nombre o documento; "Consumidor final" queda siempre visible. */
    private void configurarCliente() {

        List<ClienteDto> lista = new ArrayList<>();
        lista.add(CONSUMIDOR_FINAL);

        execute(() -> lista.addAll(ventaService.listarClientes()));

        ComboBoxBusqueda.configurar(cmbCliente,
                c -> c == CONSUMIDOR_FINAL
                        ? VentaDto.CONSUMIDOR_FINAL
                        : c.getNombreCompleto() + " — " + c.getDocumentoFormateado(),
                c -> c == CONSUMIDOR_FINAL
                        ? null
                        : c.getNombreCompleto() + " " + Objects.toString(c.getNumeroDocumento(), ""))
                .setAll(lista);

        cmbCliente.setValue(CONSUMIDOR_FINAL);
        cmbCliente.setVisibleRowCount(12);
        cmbCliente.setPromptText("Buscar cliente por nombre o documento...");
    }

    // ------------------------------------------------------------------
    // Comprobante
    // ------------------------------------------------------------------

    /**
     * Con la facturación electrónica habilitada se ofrece primero la factura
     * que corresponde al cliente (A, B o C) y es la opción por defecto; si
     * no, ticket y remito.
     */
    private void configurarComprobantes() {

        execute(() -> facturacionHabilitada = facturacion.estaHabilitada());

        actualizarFactura();
        cmbTipoComprobante.setValue(comprobantePorDefecto());
    }

    /** Recalcula la letra de la factura según el cliente elegido, conservando la elección de factura. */
    private void actualizarFactura() {

        TipoComprobante elegido = cmbTipoComprobante.getValue();

        List<TipoComprobante> tipos = new ArrayList<>();
        String problema = null;

        if (facturacionHabilitada) {
            try {
                tipos.add(facturacion.tipoFactura(clienteElegidoId()));
            } catch (BusinessException e) {
                problema = "No se puede emitir factura: " + e.getMessage();
            } catch (RuntimeException e) {
                ErroresInesperados.registrar("determinar la factura del cliente", e);
                problema = "No se pudo determinar la factura que corresponde al cliente.";
            }
        }

        tipos.addAll(List.of(TipoComprobante.delPuntoDeVenta()));
        cmbTipoComprobante.getItems().setAll(tipos);

        if (elegido != null && elegido.esFactura()) {
            elegido = tipos.get(0).esFactura() ? tipos.get(0) : TipoComprobante.TICKET;
        }

        cmbTipoComprobante.setValue(elegido);

        mostrarAvisoFactura();

        if (problema != null) {
            lblFactura.setText(problema);
            mostrar(lblFactura, true);
        }
    }

    private Long clienteElegidoId() {
        ClienteDto cliente = cmbCliente.getValue();
        return cliente == null || cliente == CONSUMIDOR_FINAL ? null : cliente.getId();
    }

    /**
     * El de la configuración: la factura que corresponde al cliente (o ticket
     * si no se puede facturar), ticket o remito.
     */
    private TipoComprobante comprobantePorDefecto() {

        ComprobantePorDefecto preferido = Objects.requireNonNullElse(
                configuracion.getComprobantePorDefecto(), ComprobantePorDefecto.FACTURA);

        return switch (preferido) {
            case TICKET -> TipoComprobante.TICKET;
            case REMITO -> TipoComprobante.REMITO;
            case FACTURA -> cmbTipoComprobante.getItems().isEmpty() || !cmbTipoComprobante.getItems().get(0).esFactura()
                    ? TipoComprobante.TICKET
                    : cmbTipoComprobante.getItems().get(0);
        };
    }

    /** La de la configuración; Mercado Pago es con QR si esta PC puede cobrar con QR. */
    private OpcionPago formaPagoPorDefecto() {
        return OpcionPago.porDefecto(cmbFormaPago.getItems(), configuracion.getFormaPagoPorDefecto());
    }

    private FormaPago formaPagoElegida() {
        OpcionPago opcion = cmbFormaPago.getValue();
        return opcion == null ? null : opcion.formaPago();
    }

    private boolean cobraConQr() {
        OpcionPago opcion = cmbFormaPago.getValue();
        return opcion != null && opcion.conQr();
    }

    private void mostrarAvisoFactura() {

        TipoComprobante tipo = cmbTipoComprobante.getValue();
        boolean factura = tipo != null && tipo.esFactura();

        lblFactura.setText(factura ? tipo.getDescripcion() + ": al confirmar se pide el CAE a ARCA." : "");
        mostrar(lblFactura, factura);
    }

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

    private static String totales(VentaDto guardada, Cobro cobro) {

        String cuentaCorriente = VentaFormato.cargaCuentaCorriente(guardada);

        return "Total: " + VentaFormato.importe(guardada.getTotal())
                + (cobro.vuelto() == null ? "" : "\nVuelto: " + VentaFormato.importe(cobro.vuelto()))
                + (cuentaCorriente == null ? "" : "\n" + cuentaCorriente);
    }

    /** @return true si se eligió cuenta corriente y el cliente es consumidor final */
    private boolean cuentaCorrienteSinCliente() {
        OpcionPago opcion = cmbFormaPago.getValue();
        return opcion != null && opcion.cuentaCorriente() && clienteElegidoId() == null;
    }

    // ------------------------------------------------------------------
    // Caja
    // ------------------------------------------------------------------

    private void verificarCaja() {

        execute(() -> {

            boolean abierta = ventaService.tieneCajaAbierta();

            // Si la configuración no exige caja, se vende igual: la venta queda sin caja.
            boolean puedeVender = abierta || !configuracion.exigeCaja();

            mostrar(panelVenta, puedeVender);
            mostrar(panelSinCaja, !puedeVender);

            lblCaja.setText(abierta ? "Caja abierta" : puedeVender ? "Sin caja: las ventas no se suman a una caja"
                    : "Sin caja abierta");
            lblCaja.getStyleClass().setAll("label", "estado-badge", abierta ? "estado-activo" : "estado-inactivo");

            boolean accesoCaja = navigator.puedeAcceder(AppView.CAJA);
            mostrar(btnIrACaja, accesoCaja);
            mostrar(lblSinAccesoCaja, !accesoCaja);

            actualizarEfectivo(false);

            if (puedeVender) {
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
     * código interno); si no, por nombre o código. Con una sola coincidencia la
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

            if (producto.isEmpty()) {

                List<ProductoDto> coincidencias = ventaService.buscarProductos(texto);

                if (coincidencias.isEmpty()) {
                    warning("No se encontró ningún producto con \"" + texto + "\".");
                    enfocarBusqueda();
                    return;
                }

                producto = coincidencias.size() == 1
                        ? Optional.of(coincidencias.get(0))
                        : new SeleccionProductoDialog(coincidencias, texto, "Precio", ProductoDto::getPrecioVenta).mostrar();
            }

            if (producto.isEmpty()) {
                enfocarBusqueda();
                return;
            }

            agregarElegido(producto.get());
        });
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
            new CantidadFraccionadaDialog(elegido).mostrar().ifPresentOrElse(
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

        refrescarCarrito();

        tblCarrito.getSelectionModel().select(renglon);
        tblCarrito.scrollTo(renglon);

        txtBuscar.clear();
        reiniciarCantidad();
        enfocarBusqueda();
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
                        + ", en la venta " + CantidadUtils.formatear(r.getCantidad()) + ")")
                .collect(Collectors.joining("; "))
                + ". Corrija las cantidades antes de confirmar.");

        actualizarTotales();
    }

    // ------------------------------------------------------------------
    // Cobro
    // ------------------------------------------------------------------

    private Cobro calcularCobro() {
        return CarritoVenta.cobrar(carrito.subtotal(), txtDescuento.getText(),
                formaPagoElegida() == FormaPago.EFECTIVO, txtPagaCon.getText(), configuracion.getRedondeo());
    }

    private void actualizarTotales() {

        Cobro cobro = calcularCobro();

        boolean sinFormaPago = cmbFormaPago.getValue() == null;
        boolean sinCliente = cuentaCorrienteSinCliente();

        lblSubtotal.setText(VentaFormato.importe(carrito.subtotal()));
        lblTotal.setText(VentaFormato.importe(cobro.total()));
        lblError.setText(cobro.error() != null ? cobro.error()
                : carrito.estaVacio() ? ""
                : sinFormaPago ? SIN_FORMA_PAGO
                : sinCliente ? CUENTA_CORRIENTE_SIN_CLIENTE : "");

        BigDecimal vuelto = cobro.vuelto();
        lblVuelto.setText(vuelto == null ? "—" : VentaFormato.importe(vuelto.max(BigDecimal.ZERO)));

        // El botón dice con qué medio se cobra: un cajero no registra en efectivo creyendo cobrar con QR.
        btnConfirmar.setText(OpcionPago.accion(cmbFormaPago.getValue()) + (sinFormaPago ? "  (F5)" : "  (F12)"));
        btnConfirmar.setDisable(carrito.estaVacio() || !cobro.valido() || sinFormaPago || sinCliente
                || cajaBloqueada());
    }

    private void confirmar() {

        if (carrito.estaVacio()) {
            enfocarBusqueda();
            return;
        }

        // Antes de volver a cobrar, el cobro con QR anterior se retoma o se deja de lado a sabiendas.
        if (cobroSinResolver != null && !resolverCobroAnterior()) {
            return;
        }

        // Con la caja bloqueada se vuelve a consultar: pudo haberse retirado dinero desde otra pantalla.
        if (cajaBloqueada()) {

            execute(() -> actualizarEfectivo(false));

            if (cajaBloqueada()) {
                warning(estadoEfectivo.mensaje());
                return;
            }
        }

        // Después de un cobro con QR sin pago no queda ninguna elegida: se elige a sabiendas.
        if (cmbFormaPago.getValue() == null) {
            warning(SIN_FORMA_PAGO);
            elegirFormaPago();
            return;
        }

        if (cuentaCorrienteSinCliente()) {
            warning(CUENTA_CORRIENTE_SIN_CLIENTE);
            cmbCliente.getEditor().requestFocus();
            return;
        }

        Cobro cobro = calcularCobro();

        if (!cobro.valido()) {
            warning(cobro.error());
            return;
        }

        boolean conQr = cobraConQr();
        String accion = OpcionPago.accion(cmbFormaPago.getValue());
        boolean[] registrada = {false};
        boolean[] cobrando = {false};

        execute(() -> {

            // Se vuelve a controlar contra el stock actual: pudo cambiar desde que se agregó el producto.
            List<String> faltantes = ventaService.verificarStock(carrito.toDetalles());

            if (!faltantes.isEmpty()) {
                Dialogs.lista(Dialogs.Tipo.ADVERTENCIA, "Stock insuficiente",
                        "No se puede confirmar la venta. Corrija las cantidades o quite estos productos:",
                        faltantes);
                return;
            }

            if (conQr) {
                if (!Dialogs.confirmar("Cobrar con QR", resumen(cobro) + "\n\nSe crea el cobro en Mercado Pago "
                        + "y se espera el pago: la venta se registra cuando se acredita.", accion, false)) {
                    return;
                }
            } else if (!Dialogs.confirmar("Confirmar venta", resumen(cobro)
                    + "\n\nLa venta se registra al confirmar.", accion, false)) {
                return;
            }

            ClienteDto cliente = cmbCliente.getValue();

            VentaDto pedido = VentaDto.builder()
                    .tipoComprobante(cmbTipoComprobante.getValue())
                    .clienteId(cliente == null ? null : cliente.getId())
                    .formaPago(formaPagoElegida())
                    .descuento(cobro.descuento())
                    .detalles(new ArrayList<>(carrito.toDetalles()))
                    .build();

            if (conQr) {
                cobrando[0] = true;
                iniciarCobroQr(pedido);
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

            mostrarRegistrada(guardada, "", totales(guardada, cobro));
        });

        // El cobro con QR sigue en segundo plano: él se ocupa de lo que viene después.
        if (cobrando[0]) {
            return;
        }

        // Si se cerró la caja (o se bloqueó por exceso de efectivo) mientras tanto, la pantalla lo muestra.
        if (!registrada[0]) {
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

    // ------------------------------------------------------------------
    // Cobro con QR de Mercado Pago
    // ------------------------------------------------------------------

    /**
     * Crea el cobro en Mercado Pago (fuera del hilo de la interfaz) y espera
     * el pago. El servicio vuelve a validar la venta, el stock y la caja, y
     * fija los precios: un cambio de precio durante la espera no cambia lo cobrado.
     */
    private void iniciarCobroQr(VentaDto pedido) {

        TareaEnSegundoPlano.ejecutar("Creando el cobro en Mercado Pago…",
                () -> cobroQrService.iniciar(pedido),
                cobroQr -> esperarPago(cobroQr, false),
                error -> {
                    TareaEnSegundoPlano.mostrarError(error);
                    // Si se cerró la caja o se bloqueó por exceso de efectivo, la pantalla lo muestra.
                    verificarCaja();
                });
    }

    /**
     * Muestra la ventana "Esperando pago". Con el pago acreditado registra la
     * venta; si el cobro queda pendiente, lo recuerda para avisar antes de
     * volver a cobrar.
     *
     * @param retomar true si es un cobro anterior: se consulta su estado apenas se abre
     */
    private void esperarPago(CobroQrDto cobroQr, boolean retomar) {

        EsperaCobroQrDialog.Salida salida =
                new EsperaCobroQrDialog(cobroQrService, seguimientoCobroQr, cobroQr, retomar).mostrar();

        CobroQrDto resultado = salida.cobro();

        switch (salida.resultado()) {

            case ACREDITADO -> registrarCobroQr(resultado);

            case DESCARTADO -> {
                // Sin pago no se registra nada: la venta sigue cargada (productos, cliente,
                // comprobante y descuento) para cobrarla con otro medio de pago.
                cobroSinResolver = null;
                cmbFormaPago.setValue(null);
                Dialogs.informacion("Venta no registrada", VentaFormato.cobroQrSinVenta(resultado));
                elegirFormaPago();
            }

            case PENDIENTE -> {
                cobroSinResolver = resultado;
                warning("El cobro con QR de " + VentaFormato.importe(resultado.getImporte()) + " (referencia "
                        + resultado.getReferencia() + ") quedó pendiente y la venta no se registró.\n\n"
                        + "Antes de volver a cobrar esta venta se le ofrecerá retomarlo. El sistema lo sigue "
                        + "consultando: si el cliente paga, aparece en Cobros con QR sin resolver.");
                enfocarBusqueda();
            }
        }

        // El aviso de cobros sin resolver del encabezado, sin esperar a la próxima consulta.
        recuperacionCobrosQr.refrescar();
    }

    /**
     * Registra la venta del cobro acreditado con lo cobrado. Si no se puede,
     * el cobro queda acreditado sin venta y se ofrece registrarla de nuevo
     * antes del próximo cobro.
     */
    private void registrarCobroQr(CobroQrDto cobroQr) {

        VentaDto guardada;

        try {
            guardada = ventaService.registrarCobroQr(cobroQr.getId());
        } catch (BusinessException e) {
            noSeRegistroLaVenta(cobroQr, e.getMessage());
            return;
        } catch (RuntimeException e) {
            ErroresInesperados.registrar("registrar la venta del cobro con QR acreditado " + cobroQr.getReferencia(), e);
            noSeRegistroLaVenta(cobroQr, "ocurrió un error inesperado. Si el problema persiste, comuníquese "
                    + "con soporte.");
            return;
        }

        cobroSinResolver = null;
        recuperacionCobrosQr.refrescar();

        nuevaVenta();

        mostrarRegistrada(guardada, "Mercado Pago acreditó el pago.\n",
                "Total cobrado: " + VentaFormato.importe(guardada.getTotal()));

        // Mantiene el comportamiento de una venta normal (el aviso del efectivo de la caja).
        execute(() -> actualizarEfectivo(true));
    }

    private void noSeRegistroLaVenta(CobroQrDto cobroQr, String motivo) {

        cobroSinResolver = cobroQr;

        Dialogs.error("Pago acreditado sin venta", "Mercado Pago acreditó el pago de "
                + VentaFormato.importe(cobroQr.getImporte()) + " (referencia " + cobroQr.getReferencia()
                + "), pero no se pudo registrar la venta: " + motivo
                + "\n\nNo vuelva a cobrarle al cliente. Al confirmar de nuevo se le ofrecerá registrar la "
                + "venta de este cobro. También puede resolverlo un encargado desde Ventas > Cobros con QR "
                + "sin resolver (por ejemplo, si su caja ya se cerró o falta stock).");
    }

    /**
     * Avisa que hay un cobro con QR anterior sin resolver y ofrece retomarlo
     * (o registrar su venta, si ya se acreditó).
     *
     * @return true si se decide cobrar de nuevo igual
     */
    private boolean resolverCobroAnterior() {

        CobroQrDto anterior = estadoActual(cobroSinResolver);

        // Mientras tanto lo resolvió otra PC (Cobros con QR sin resolver) o la recuperación.
        if (anterior.getVentaId() != null
                || (anterior.getEstado() != EstadoCobroQr.ACREDITADO && !anterior.getEstado().pendiente())) {

            cobroSinResolver = null;
            info(anterior.getVentaId() != null
                    ? "La venta del cobro con QR anterior (referencia " + anterior.getReferencia() + ") ya se "
                    + "registró. Si es esta misma venta, no la cobre de nuevo: vacíe la pantalla."
                    : "El cobro con QR anterior (referencia " + anterior.getReferencia() + ") quedó "
                    + anterior.getEstado().getDescripcion().toLowerCase() + ". Confirme de nuevo para cobrar.");
            return false;
        }

        cobroSinResolver = anterior;
        boolean acreditado = anterior.getEstado() == EstadoCobroQr.ACREDITADO;
        String importe = VentaFormato.importe(anterior.getImporte());

        ButtonType retomar = new ButtonType(acreditado ? "Registrar su venta" : "Retomar cobro",
                ButtonBar.ButtonData.OK_DONE);
        ButtonType cobrarIgual = new ButtonType("Cobrar de nuevo igual", ButtonBar.ButtonData.OTHER);

        Label texto = new Label(acreditado
                ? "Mercado Pago acreditó un cobro con QR de " + importe + " (referencia " + anterior.getReferencia()
                        + ") y su venta no se registró.\n\nRegístrela antes de volver a cobrar: se registra con "
                        + "los productos y precios cobrados, y la pantalla queda lista para otra venta."
                : "Hay un cobro con QR de " + importe + " (referencia " + anterior.getReferencia()
                        + ") que no se resolvió. Si el cliente lo paga, el dinero ingresa aunque se le cobre "
                        + "de nuevo.\n\nRetómelo para ver si se pagó o para cancelarlo. Si se pagó, se registra "
                        + "la venta con los productos y precios de ese cobro.");
        texto.setWrapText(true);
        texto.setMaxWidth(380);

        Optional<ButtonType> respuesta = Dialogs.crear(Dialogs.Tipo.ADVERTENCIA, "Cobro con QR sin resolver",
                texto, Dialogs.CANCELAR, cobrarIgual, retomar).showAndWait();

        if (respuesta.isEmpty() || respuesta.get() == Dialogs.CANCELAR) {
            return false;
        }

        if (respuesta.get() == retomar) {
            if (acreditado) {
                registrarCobroQr(anterior);
            } else {
                esperarPago(anterior, true);
            }
            return false;
        }

        // Advertido: el cobro anterior se deja de lado (queda registrado en la base).
        cobroSinResolver = null;
        return true;
    }

    /** El cobro como está guardado ahora (sin consultar a Mercado Pago); si no se puede leer, el que se tenía. */
    private CobroQrDto estadoActual(CobroQrDto cobro) {
        try {
            return cobroQrService.obtener(cobro.getId());
        } catch (RuntimeException e) {
            ErroresInesperados.registrar("consultar el cobro con QR " + cobro.getReferencia(), e);
            return cobro;
        }
    }

    private String resumen(Cobro cobro) {

        ClienteDto cliente = cmbCliente.getValue();

        StringBuilder texto = new StringBuilder()
                .append("Comprobante: ").append(cmbTipoComprobante.getValue()).append('\n')
                .append("Cliente: ").append(cliente == null || cliente == CONSUMIDOR_FINAL
                        ? VentaDto.CONSUMIDOR_FINAL : cliente.getNombreCompleto()).append('\n')
                .append("Forma de pago: ").append(cmbFormaPago.getValue()).append('\n')
                .append("Productos: ").append(carrito.getRenglones().size()).append('\n');

        if (cobro.descuento() != null && cobro.descuento().signum() > 0) {
            texto.append("Descuento: ").append(VentaFormato.importe(cobro.descuento())).append('\n');
        }

        if (cobro.redondeo() != null && cobro.redondeo().signum() > 0) {
            texto.append("Redondeo: −").append(VentaFormato.importe(cobro.redondeo())).append('\n');
        }

        texto.append("Total: ").append(VentaFormato.importe(cobro.total()));

        if (cobro.vuelto() != null) {
            texto.append("\nPaga con: ").append(VentaFormato.importe(cobro.pagaCon()))
                    .append("\nVuelto: ").append(VentaFormato.importe(cobro.vuelto()));
        }

        return texto.toString();
    }

    private void vaciar() {

        String pregunta = "¿Quitar todos los productos de la venta actual?";

        if (cobroSinResolver != null) {
            pregunta += "\n\nEl cobro con QR de " + VentaFormato.importe(cobroSinResolver.getImporte())
                    + " (referencia " + cobroSinResolver.getReferencia() + ") sigue sin resolver y esta "
                    + "pantalla deja de seguirlo. Si el cliente lo paga, revíselo en Mercado Pago.";
        }

        if ((!carrito.estaVacio() || cobroSinResolver != null) && !confirm("Vaciar venta", pregunta)) {
            return;
        }

        cobroSinResolver = null;

        nuevaVenta();
        enfocarBusqueda();
    }

    private void nuevaVenta() {

        carrito.vaciar();
        txtBuscar.clear();
        reiniciarCantidad();
        txtDescuento.clear();
        txtPagaCon.clear();
        cmbCliente.setValue(CONSUMIDOR_FINAL);
        cmbFormaPago.setValue(formaPagoPorDefecto());
        cmbTipoComprobante.setValue(comprobantePorDefecto());

        refrescarCarrito();
    }

    // ------------------------------------------------------------------
    // Teclado
    // ------------------------------------------------------------------

    /**
     * Atajos de la pantalla: F2 buscar, F3 cambiar cantidad, F4 cliente,
     * F5 forma de pago, F6 descuento, F7 paga con, F8 vaciar, F9 comprobante,
     * F12 confirmar.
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
            case F4 -> cmbCliente.getEditor().requestFocus();
            case F5 -> elegirFormaPago();
            case F6 -> enfocar(txtDescuento);
            case F7 -> {
                if (panelEfectivo.isVisible()) {
                    enfocar(txtPagaCon);
                }
            }
            case F8 -> vaciar();
            case F9 -> {
                cmbTipoComprobante.requestFocus();
                cmbTipoComprobante.show();
            }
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

    /** Foco en la forma de pago con la lista abierta (F5, o después de un cobro con QR sin pago). */
    private void elegirFormaPago() {
        Platform.runLater(() -> {
            cmbFormaPago.requestFocus();
            cmbFormaPago.show();
        });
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
