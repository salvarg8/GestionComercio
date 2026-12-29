package org.gestionComercio.controller.mercadopago;

import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import lombok.RequiredArgsConstructor;
import org.gestionComercio.controller.base.AbstractController;
import org.gestionComercio.controller.facturacion.AutorizacionComprobantes;
import org.gestionComercio.controller.mercadopago.CobroQrFormato.Situacion;
import org.gestionComercio.controller.venta.ImpresionComprobante;
import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.navigation.Navigator;
import org.gestionComercio.service.CobroQrService;
import org.gestionComercio.service.VentaService;
import org.gestionComercio.service.impl.mercadopago.RecuperacionCobrosQr;
import org.gestionComercio.service.impl.mercadopago.SeguimientoCobroQr;
import org.gestionComercio.util.CantidadUtils;
import org.gestionComercio.util.CurrencyUtils;
import org.gestionComercio.util.DateUtils;
import org.gestionComercio.util.dialog.Dialogs;
import org.gestionComercio.view.component.TareaEnSegundoPlano;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Controller;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Cobros con QR sin resolver: los que esperan el pago o el reembolso, los
 * que no se sabe si Mercado Pago creó y los pagados sin venta. Desde acá se
 * consultan de nuevo, se cancelan, se registra su venta, se reembolsan o se
 * descartan. Requiere COBRO_QR_RESOLVER.
 *
 * <p>Dos PC no resuelven el mismo cobro dos veces: el servicio sólo registra
 * la venta de un cobro acreditado sin venta y sólo pide el reembolso de uno
 * que logra marcar como reembolso en proceso; la otra PC recibe el aviso.
 */
@Controller
@RequiredArgsConstructor
@Scope("prototype")
public class CobrosQrController extends AbstractController {

    @FXML
    private Button btnConfiguracion;

    @FXML
    private Button btnActualizar;

    @FXML
    private Label lblAviso;

    @FXML
    private TableView<CobroQrDto> tblCobros;

    @FXML
    private TableColumn<CobroQrDto, String> colFecha;

    @FXML
    private TableColumn<CobroQrDto, String> colImporte;

    @FXML
    private TableColumn<CobroQrDto, CobroQrDto> colEstado;

    @FXML
    private TableColumn<CobroQrDto, String> colCajero;

    @FXML
    private TableColumn<CobroQrDto, String> colCaja;

    @FXML
    private TableColumn<CobroQrDto, String> colVencimiento;

    @FXML
    private TableColumn<CobroQrDto, String> colReferencia;

    @FXML
    private TableColumn<CobroQrDto, String> colMensaje;

    @FXML
    private Label lblCantidad;

    @FXML
    private Button btnProductos;

    @FXML
    private Button btnConsultar;

    @FXML
    private Button btnCancelar;

    @FXML
    private Button btnDescartar;

    @FXML
    private Button btnReembolsar;

    @FXML
    private Button btnRegistrar;

    private final CobroQrService cobros;
    private final VentaService ventaService;
    private final AutorizacionComprobantes autorizacion;
    private final ImpresionComprobante impresionComprobante;
    private final RecuperacionCobrosQr recuperacion;
    private final SeguimientoCobroQr seguimiento;
    private final Navigator navigator;

    @Override
    protected void initializeComponents() {

        columna(colFecha, c -> DateUtils.format(c.getFechaCreacion()));
        columna(colImporte, c -> c.getImporte() == null ? "" : CurrencyUtils.format(c.getImporte()));
        columna(colCajero, CobroQrDto::getUsuarioNombre);
        columna(colCaja, CobroQrFormato::caja);
        columna(colVencimiento, c -> DateUtils.format(c.getVencimiento()));
        columna(colReferencia, CobroQrDto::getReferencia);

        colEstado.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue()));
        colEstado.setCellFactory(columna -> new TableCell<>() {
            @Override
            protected void updateItem(CobroQrDto cobro, boolean empty) {
                super.updateItem(cobro, empty);
                setGraphic(empty || cobro == null ? null : badge(cobro));
            }
        });

        colMensaje.setCellValueFactory(c -> new SimpleStringProperty(detalle(c.getValue())));
        colMensaje.setCellFactory(columna -> new TableCell<>() {

            private final Label texto = new Label();

            {
                texto.setWrapText(true);
                texto.maxWidthProperty().bind(columna.widthProperty().subtract(12));
            }

            @Override
            protected void updateItem(String detalle, boolean empty) {
                super.updateItem(detalle, empty);
                texto.setText(detalle);
                setGraphic(empty ? null : texto);
            }
        });

        boolean configura = navigator.puedeAcceder(AppView.MERCADO_PAGO_CONFIG);
        btnConfiguracion.setVisible(configura);
        btnConfiguracion.setManaged(configura);

        actualizarBotones(null);
        cargar();
    }

    @Override
    protected void initializeBindings() {
        tblCobros.getSelectionModel().selectedItemProperty().addListener((obs, anterior, cobro) ->
                actualizarBotones(cobro));
    }

    @Override
    protected void initializeEvents() {

        btnConfiguracion.setOnAction(e -> navigator.navigate(AppView.MERCADO_PAGO_CONFIG));
        btnActualizar.setOnAction(e -> consultarTodos());
        btnProductos.setOnAction(e -> conSeleccionado(this::verProductos));
        btnConsultar.setOnAction(e -> conSeleccionado(this::consultar));
        btnCancelar.setOnAction(e -> conSeleccionado(this::cancelar));
        btnDescartar.setOnAction(e -> conSeleccionado(this::descartar));
        btnReembolsar.setOnAction(e -> conSeleccionado(this::reembolsar));
        btnRegistrar.setOnAction(e -> conSeleccionado(this::registrarVenta));
    }

    // ------------------------------------------------------------------
    // Lista
    // ------------------------------------------------------------------

    private void cargar() {
        execute(() -> mostrar(cobros.listarSinResolver()));
    }

    /** Muestra la lista conservando el cobro elegido, si sigue sin resolver. */
    private void mostrar(List<CobroQrDto> lista) {

        CobroQrDto elegido = tblCobros.getSelectionModel().getSelectedItem();

        tblCobros.getItems().setAll(lista);

        if (elegido != null) {
            lista.stream()
                    .filter(c -> Objects.equals(c.getId(), elegido.getId()))
                    .findFirst()
                    .ifPresent(c -> tblCobros.getSelectionModel().select(c));
        }

        actualizarBotones(tblCobros.getSelectionModel().getSelectedItem());

        LocalDateTime ahora = LocalDateTime.now();
        List<CobroQrDto> pagados = lista.stream()
                .filter(c -> CobroQrFormato.situacion(c, ahora) == Situacion.PAGADO_SIN_VENTA)
                .toList();

        List<CobroQrDto> sinReembolsar = lista.stream()
                .filter(c -> CobroQrFormato.situacion(c, ahora) == Situacion.REEMBOLSO_PENDIENTE)
                .toList();

        lblCantidad.setText(lista.size() + (lista.size() == 1 ? " cobro sin resolver" : " cobros sin resolver")
                + (pagados.isEmpty() ? "" : " (" + pagados.size() + " pagados sin venta)"));

        String aviso = (pagados.isEmpty() ? "" : avisoPagados(pagados))
                + (pagados.isEmpty() || sinReembolsar.isEmpty() ? "" : "\n")
                + (sinReembolsar.isEmpty() ? "" : avisoSinReembolsar(sinReembolsar));

        boolean hayAviso = !aviso.isEmpty();
        lblAviso.setText(aviso);
        lblAviso.getStyleClass().setAll("label", "form-error");
        lblAviso.setVisible(hayAviso);
        lblAviso.setManaged(hayAviso);
    }

    private static String avisoSinReembolsar(List<CobroQrDto> cobros) {

        BigDecimal total = cobros.stream().map(CobroQrDto::getImporte).reduce(BigDecimal.ZERO, BigDecimal::add);

        return (cobros.size() == 1 ? "Hay 1 venta anulada cobrada" : "Hay " + cobros.size()
                + " ventas anuladas cobradas") + " con QR sin reembolsar, por " + CurrencyUtils.format(total)
                + ". Mercado Pago no hizo el reembolso: vuelva a pedirlo.";
    }

    private static String avisoPagados(List<CobroQrDto> pagados) {

        BigDecimal total = pagados.stream().map(CobroQrDto::getImporte).reduce(BigDecimal.ZERO, BigDecimal::add);

        return (pagados.size() == 1 ? "Hay 1 cobro pagado sin venta" : "Hay " + pagados.size()
                + " cobros pagados sin venta") + " por " + CurrencyUtils.format(total)
                + ". El dinero ya ingresó: registre la venta (si el cliente se llevó los productos) o "
                + "reembolse el cobro (si no se los llevó). No le cobre de nuevo.";
    }

    private void actualizarBotones(CobroQrDto cobro) {

        LocalDateTime ahora = LocalDateTime.now();
        boolean elegido = cobro != null;

        btnProductos.setDisable(!elegido);
        btnConsultar.setDisable(!elegido || !CobroQrFormato.puedeConsultar(cobro));
        btnCancelar.setDisable(!elegido || !CobroQrFormato.puedeCancelar(cobro));
        btnDescartar.setDisable(!elegido || !CobroQrFormato.puedeDescartar(cobro, ahora));
        btnReembolsar.setDisable(!elegido || !CobroQrFormato.puedeReembolsar(cobro));
        btnRegistrar.setDisable(!elegido || !CobroQrFormato.puedeRegistrarVenta(cobro));

        btnReembolsar.setText(elegido && cobro.getEstado() == EstadoCobroQr.REEMBOLSO_EN_PROCESO
                ? "Reintentar el reembolso" : "Reembolsar");
    }

    private void conSeleccionado(Consumer<CobroQrDto> accion) {

        CobroQrDto cobro = tblCobros.getSelectionModel().getSelectedItem();

        if (cobro != null) {
            accion.accept(cobro);
        }
    }

    /** Después de resolver algo: la lista y el aviso del encabezado. */
    private void despuesDeResolver() {
        cargar();
        recuperacion.refrescar();
    }

    // ------------------------------------------------------------------
    // Acciones
    // ------------------------------------------------------------------

    private void consultarTodos() {

        TareaEnSegundoPlano.ejecutar("Consultando los cobros en Mercado Pago…",
                () -> cobros.actualizarPendientes(seguimiento.cobrosEnSeguimiento()),
                lista -> {
                    mostrar(lista);
                    recuperacion.refrescar();
                },
                error -> {
                    cargar();
                    TareaEnSegundoPlano.mostrarError(error);
                });
    }

    private void verProductos(CobroQrDto elegido) {

        execute(() -> {

            CobroQrDto cobro = cobros.obtener(elegido.getId());

            List<String> renglones = cobro.getDetalles().stream()
                    .map(d -> CantidadUtils.formatear(d.getCantidad()) + " × " + d.getProductoNombre() + " a "
                            + CurrencyUtils.format(d.getPrecioUnitario())
                            + (d.conPromocion() ? " − " + CurrencyUtils.format(d.getDescuentoPromocion())
                                    + " (" + d.getPromocion() + ")" : "")
                            + " = " + CurrencyUtils.format(d.getSubtotal()))
                    .toList();

            String introduccion = "Cobro de " + CurrencyUtils.format(cobro.getImporte()) + " del "
                    + DateUtils.format(cobro.getFechaCreacion()) + " (" + cobro.getUsuarioNombre() + ")"
                    + (cobro.getDescuento() != null && cobro.getDescuento().signum() > 0
                    ? ", con " + CurrencyUtils.format(cobro.getDescuento()) + " de descuento" : "")
                    + ". " + cobro.getTipoComprobante().getDescripcion() + ".";

            Dialogs.lista(Dialogs.Tipo.INFORMACION, "Productos del cobro", introduccion, renglones);
        });
    }

    private void consultar(CobroQrDto cobro) {

        TareaEnSegundoPlano.ejecutar("Consultando el cobro en Mercado Pago…",
                () -> cobros.actualizar(cobro.getId()),
                actualizado -> {
                    despuesDeResolver();
                    informarConsulta(actualizado);
                },
                error -> {
                    cargar();
                    TareaEnSegundoPlano.mostrarError(error);
                });
    }

    private static void informarConsulta(CobroQrDto cobro) {

        Situacion situacion = CobroQrFormato.situacion(cobro, LocalDateTime.now());
        String detalle = cobro.getMensaje() == null ? "" : "\n\n" + cobro.getMensaje();

        switch (situacion) {
            case PAGADO_SIN_VENTA -> Dialogs.advertencia("Cobro pagado",
                    "Mercado Pago acreditó el pago de " + CurrencyUtils.format(cobro.getImporte())
                            + ". Registre la venta o reembolse el cobro." + detalle);
            case REEMBOLSO_PENDIENTE -> Dialogs.advertencia("Venta anulada sin reembolsar",
                    "La venta de este cobro está anulada y el dinero (" + CurrencyUtils.format(cobro.getImporte())
                            + ") sigue sin devolver. Pida el reembolso." + detalle);
            case RESUELTO -> Dialogs.informacion("Cobro resuelto", "El cobro quedó "
                    + cobro.getEstado().getDescripcion().toLowerCase() + "." + detalle);
            default -> Dialogs.informacion("Cobro sin resolver", "Estado: " + situacion.texto() + "." + detalle);
        }
    }

    private void cancelar(CobroQrDto cobro) {

        if (!Dialogs.confirmar("Cancelar cobro", "Se cancela en Mercado Pago el cobro de "
                + CurrencyUtils.format(cobro.getImporte()) + " (" + cobro.getUsuarioNombre() + ").\n\n"
                + "Si el cliente ya pagó, el cobro queda pagado sin venta: no se pierde.", "Cancelar cobro", true)) {
            return;
        }

        TareaEnSegundoPlano.ejecutar("Cancelando el cobro en Mercado Pago…",
                () -> {
                    CobroQrDto resultado = cobros.cancelar(cobro.getId());
                    // Como en el punto de venta: si el cliente pagó justo antes, se ve ahora.
                    return resultado.getEstado() == EstadoCobroQr.ESPERANDO_PAGO
                            ? resultado : cobros.actualizar(cobro.getId());
                },
                resultado -> {
                    despuesDeResolver();
                    if (resultado.getEstado() == EstadoCobroQr.CANCELADO) {
                        Dialogs.exito("Cobro cancelado", "Se canceló el cobro en Mercado Pago.");
                    } else {
                        informarConsulta(resultado);
                    }
                },
                error -> {
                    cargar();
                    TareaEnSegundoPlano.mostrarError(error);
                });
    }

    private void registrarVenta(CobroQrDto cobro) {

        String caja = Boolean.FALSE.equals(cobro.getCajaAbierta())
                ? "\n\nLa caja en que se cobró ya está cerrada: la venta se registra en su caja abierta (no cambia "
                + "el efectivo: el pago es por Mercado Pago)."
                : "";

        if (!Dialogs.confirmar("Registrar la venta", "Se registra la venta del cobro de "
                + CurrencyUtils.format(cobro.getImporte()) + " (" + cobro.getUsuarioNombre() + ", "
                + DateUtils.format(cobro.getFechaCreacion()) + ") con los productos y precios cobrados, "
                + "y se descuenta el stock." + caja, "Registrar la venta", false)) {
            return;
        }

        TareaEnSegundoPlano.ejecutar("Registrando la venta…",
                () -> ventaService.registrarCobroQr(cobro.getId()),
                venta -> {
                    despuesDeResolver();
                    mostrarRegistrada(venta);
                },
                error -> {
                    despuesDeResolver();
                    noSeRegistro(error);
                });
    }

    private void mostrarRegistrada(VentaDto venta) {

        if (venta.getTipoComprobante() != null && venta.getTipoComprobante().esElectronico()) {
            autorizacion.autorizarYMostrar(venta.getId(), () -> { });
            return;
        }

        if (Dialogs.confirmar("Venta registrada", "Se registró la venta " + venta.getComprobante() + " por "
                + CurrencyUtils.format(venta.getTotal()) + ".\n\n¿Desea imprimir el comprobante?", "Imprimir", false)) {
            execute(() -> impresionComprobante.imprimir(venta));
        }
    }

    private static void noSeRegistro(Throwable error) {

        if (!(error instanceof BusinessException)) {
            TareaEnSegundoPlano.mostrarError(error);
            return;
        }

        String mensaje = error.getMessage();

        if (mensaje != null && mensaje.contains("Stock insuficiente")) {
            mensaje += "\n\nSi el cliente se llevó los productos, el stock del sistema no coincide con el real: "
                    + "corríjalo con un ajuste de stock y vuelva a registrar la venta. Si no se los llevó, "
                    + "reembolse el cobro.";
        }

        Dialogs.advertencia("No se registró la venta", mensaje + "\n\nEl pago sigue acreditado sin venta.");
    }

    private void reembolsar(CobroQrDto cobro) {

        boolean reintento = cobro.getEstado() == EstadoCobroQr.REEMBOLSO_EN_PROCESO;

        String pregunta;

        if (reintento) {
            pregunta = "Se vuelve a pedir a Mercado Pago el reembolso del cobro de "
                    + CurrencyUtils.format(cobro.getImporte())
                    + ". Es el mismo pedido: si Mercado Pago ya lo recibió, no se reembolsa dos veces.";
        } else if (cobro.isVentaAnulada()) {
            pregunta = "La venta de este cobro está anulada. Se devuelven " + CurrencyUtils.format(cobro.getImporte())
                    + " al cliente desde la cuenta de Mercado Pago.";
        } else {
            pregunta = "Se devuelven " + CurrencyUtils.format(cobro.getImporte()) + " al cliente desde la cuenta de "
                    + "Mercado Pago y la venta no se registra.\n\nHágalo sólo si el cliente no se llevó los productos.";
        }

        if (!Dialogs.confirmar(reintento ? "Reintentar el reembolso" : "Reembolsar el cobro", pregunta,
                "Reembolsar", true)) {
            return;
        }

        TareaEnSegundoPlano.ejecutar("Pidiendo el reembolso a Mercado Pago…",
                () -> cobros.reembolsar(cobro.getId()),
                resultado -> {
                    despuesDeResolver();
                    informarReembolso(resultado);
                },
                error -> {
                    cargar();
                    TareaEnSegundoPlano.mostrarError(error);
                });
    }

    private static void informarReembolso(CobroQrDto cobro) {

        String detalle = cobro.getMensaje() == null ? "" : "\n\n" + cobro.getMensaje();

        switch (cobro.getEstado()) {
            case REEMBOLSADO -> Dialogs.exito("Cobro reembolsado", "Mercado Pago devolvió "
                    + CurrencyUtils.format(cobro.getImporte()) + " al cliente.");
            case REEMBOLSO_EN_PROCESO -> Dialogs.informacion("Reembolso en proceso", "Mercado Pago está procesando "
                    + "el reembolso. El cobro se sigue consultando hasta que lo confirme." + detalle);
            default -> Dialogs.advertencia("No se hizo el reembolso", "El cobro sigue "
                    + cobro.getEstado().getDescripcion().toLowerCase() + "." + detalle);
        }
    }

    private void descartar(CobroQrDto cobro) {

        if (!Dialogs.confirmar("Descartar cobro", "No se sabe si Mercado Pago llegó a crear este cobro de "
                + CurrencyUtils.format(cobro.getImporte()) + ".\n\nAntes de descartarlo, busque en la actividad de "
                + "Mercado Pago un pago con la referencia " + cobro.getReferencia() + ". Si no lo hay, descártelo. "
                + "Si lo hay, devuélvalo desde Mercado Pago o registre la venta a mano: el sistema no lo recibió.",
                "Descartar", true)) {
            return;
        }

        execute(() -> {
            cobros.descartar(cobro.getId());
            despuesDeResolver();
        });
    }

    // ------------------------------------------------------------------
    // Formato
    // ------------------------------------------------------------------

    private static Label badge(CobroQrDto cobro) {
        Situacion situacion = CobroQrFormato.situacion(cobro, LocalDateTime.now());
        Label badge = new Label(situacion.texto());
        badge.getStyleClass().setAll("label", "estado-badge", situacion.estilo());
        return badge;
    }

    /** El último mensaje (error de Mercado Pago, motivo) o el estado que informó Mercado Pago. */
    private static String detalle(CobroQrDto cobro) {
        if (cobro.getMensaje() != null && !cobro.getMensaje().isBlank()) {
            return cobro.getMensaje();
        }
        return cobro.getEstadoMercadoPago() == null ? "" : "Mercado Pago: " + cobro.getEstadoMercadoPago();
    }

    private static void columna(TableColumn<CobroQrDto, String> columna, Function<CobroQrDto, String> valor) {
        columna.setCellValueFactory(c -> new SimpleStringProperty(Objects.toString(valor.apply(c.getValue()), "")));
    }

}
