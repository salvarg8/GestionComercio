package org.gestionComercio.controller.inicio;

import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;
import org.gestionComercio.controller.base.AbstractController;
import org.gestionComercio.controller.mercadopago.CobroQrFormato;
import org.gestionComercio.controller.mercadopago.CobroQrFormato.Situacion;
import org.gestionComercio.dto.arca.ConfiguracionArcaDto;
import org.gestionComercio.dto.caja.CajaDto;
import org.gestionComercio.dto.inventario.ResumenStock;
import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.dto.venta.ResumenVentas;
import org.gestionComercio.dto.venta.VentasPorCaja;
import org.gestionComercio.enums.EstadoCaja;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.exception.ErroresInesperados;
import org.gestionComercio.licencia.EstadoLicencia;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.navigation.Navigator;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.CajaService;
import org.gestionComercio.service.CobroQrService;
import org.gestionComercio.service.ConfiguracionArcaService;
import org.gestionComercio.service.ConfiguracionCorreoService;
import org.gestionComercio.service.ConsultaStockService;
import org.gestionComercio.service.CopiaExternaService;
import org.gestionComercio.service.FacturacionElectronicaService;
import org.gestionComercio.service.LicenciaService;
import org.gestionComercio.service.VentaService;
import org.gestionComercio.util.CurrencyUtils;
import org.gestionComercio.util.DateUtils;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Controller;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;

/**
 * Pantalla que se muestra al iniciar sesión, con un resumen del día y
 * accesos rápidos. Cada indicador aparece sólo si el usuario tiene el
 * permiso para ver ese dato:
 * <ul>
 *     <li>ventas del día: con VENTA_VER (quien ve las ventas de todos, como
 *         el administrador) el total del día y lo vendido en cada caja; si
 *         no, con VENTA_CREAR (un vendedor) lo vendido hoy en sus cajas;</li>
 *     <li>estado de la caja del usuario: CAJA_VER;</li>
 *     <li>productos con stock bajo y sin stock: INVENTARIO_VER.</li>
 * </ul>
 * Los datos se consultan cada vez que se abre la pantalla (y con "Actualizar").
 */
@Controller
@RequiredArgsConstructor
@Scope("prototype")
public class InicioController extends AbstractController {

    private static final DateTimeFormatter FORMATO_FECHA =
            DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", Locale.of("es", "AR"));

    /** Alto de cada fila de la tabla de cajas, para que muestre todas sin barra de desplazamiento. */
    private static final double ALTO_FILA = 32;

    /** Ancho mínimo de una tarjeta del resumen: el importe ("Abierta · $ 45.690,00") entra sin cortarse. */
    static final double ANCHO_MINIMO_TARJETA = 260;

    /** Separación entre tarjetas: la del FlowPane en Inicio.fxml. */
    private static final double SEPARACION_TARJETAS = 12;

    @FXML
    private Label lblSaludo;

    @FXML
    private Label lblFecha;

    @FXML
    private Button btnActualizar;

    @FXML
    private VBox seccionAvisos;

    @FXML
    private VBox seccionResumen;

    @FXML
    private FlowPane panelTarjetas;

    @FXML
    private VBox tarjetaVentasCantidad;

    @FXML
    private Label lblVentasCantidadTitulo;

    @FXML
    private Label lblVentasCantidad;

    @FXML
    private Label lblVentasAlcance;

    @FXML
    private VBox tarjetaVentasImporte;

    @FXML
    private Label lblVentasImporteTitulo;

    @FXML
    private Label lblVentasImporte;

    @FXML
    private VBox tarjetaCaja;

    @FXML
    private Label lblCajaEstado;

    @FXML
    private Label lblCajaDetalle;

    @FXML
    private VBox tarjetaStockBajo;

    @FXML
    private Label lblStockBajo;

    @FXML
    private VBox tarjetaSinStock;

    @FXML
    private Label lblSinStock;

    @FXML
    private VBox seccionVentasPorCaja;

    @FXML
    private TableView<VentasPorCaja> tblVentasPorCaja;

    @FXML
    private TableColumn<VentasPorCaja, String> colCajaUsuario;

    @FXML
    private TableColumn<VentasPorCaja, String> colCajaApertura;

    @FXML
    private TableColumn<VentasPorCaja, String> colCajaEstado;

    @FXML
    private TableColumn<VentasPorCaja, String> colCajaCantidad;

    @FXML
    private TableColumn<VentasPorCaja, String> colCajaTotal;

    @FXML
    private VBox seccionAccesos;

    @FXML
    private Button btnNuevaVenta;

    @FXML
    private Button btnProductos;

    @FXML
    private Button btnInventario;

    @FXML
    private Label lblSinContenido;

    private final VentaService ventaService;
    private final CajaService cajaService;
    private final ConsultaStockService consultaStockService;
    private final SesionUsuario sesionUsuario;
    private final Navigator navigator;
    private final ConfiguracionArcaService configuracionArca;
    private final FacturacionElectronicaService facturacion;
    private final LicenciaService licenciaService;
    private final CobroQrService cobroQrService;
    private final CopiaExternaService copiaExternaService;
    private final ConfiguracionCorreoService configuracionCorreo;

    /** Ve las ventas de todas las cajas (VENTA_VER). */
    private boolean veVentasDeTodos;

    /** Sin VENTA_VER, ve sólo lo que vendió en sus cajas (VENTA_CREAR). */
    private boolean veVentasPropias;

    private boolean veCaja;
    private boolean veStock;
    private boolean veCertificadoArca;
    private boolean vePendientesCae;
    private boolean veCobrosQr;
    private boolean veBackup;

    @Override
    protected void initializeComponents() {

        lblSaludo.setText("Hola, " + sesionUsuario.getUsuario().getNombre());

        veVentasDeTodos = sesionUsuario.tienePermiso(PermisoCodigo.VENTA_VER);
        veVentasPropias = !veVentasDeTodos && sesionUsuario.tienePermiso(PermisoCodigo.VENTA_CREAR);
        veCaja = sesionUsuario.tienePermiso(PermisoCodigo.CAJA_VER);
        veStock = sesionUsuario.tienePermiso(PermisoCodigo.INVENTARIO_VER);
        veCertificadoArca = navigator.puedeAcceder(AppView.FACTURACION_CONFIG);
        vePendientesCae = navigator.puedeAcceder(AppView.FACTURACION_PENDIENTES);
        veCobrosQr = navigator.puedeAcceder(AppView.COBROS_QR);
        veBackup = navigator.puedeAcceder(AppView.BACKUP);

        configurarTarjetasDeVentas();
        configurarTablaVentasPorCaja();

        boolean veVentas = veVentasDeTodos || veVentasPropias;
        mostrar(tarjetaVentasCantidad, veVentas);
        mostrar(tarjetaVentasImporte, veVentas);
        mostrar(seccionVentasPorCaja, veVentasDeTodos);
        mostrar(tarjetaCaja, veCaja);
        mostrar(tarjetaStockBajo, veStock);
        mostrar(tarjetaSinStock, veStock);
        boolean hayIndicadores = veVentas || veCaja || veStock;
        mostrar(seccionResumen, hayIndicadores);

        // Las tarjetas ocupan todo el ancho, en columnas parejas, y se reacomodan al cambiar el tamaño.
        panelTarjetas.widthProperty().addListener((obs, anterior, ancho) -> repartirAncho());
        repartirAncho();

        boolean nuevaVenta = navigator.puedeAcceder(AppView.PUNTO_VENTA);
        boolean productos = navigator.puedeAcceder(AppView.PRODUCTO_LIST);
        boolean inventario = navigator.puedeAcceder(AppView.STOCK_CONSULTA);
        mostrar(btnNuevaVenta, nuevaVenta);
        mostrar(btnProductos, productos);
        mostrar(btnInventario, inventario);
        boolean hayAccesos = nuevaVenta || productos || inventario;
        mostrar(seccionAccesos, hayAccesos);

        mostrar(lblSinContenido, !hayIndicadores && !hayAccesos);

        cargar();
    }

    @Override
    protected void initializeEvents() {

        btnActualizar.setOnAction(e -> cargar());
        btnNuevaVenta.setOnAction(e -> navigator.navigate(AppView.PUNTO_VENTA));
        btnProductos.setOnAction(e -> navigator.navigate(AppView.PRODUCTO_LIST));
        btnInventario.setOnAction(e -> navigator.navigate(AppView.STOCK_CONSULTA));
    }

    private void configurarTarjetasDeVentas() {

        if (veVentasDeTodos) {
            lblVentasCantidadTitulo.setText("Ventas de hoy");
            lblVentasImporteTitulo.setText("Importe vendido hoy");
            lblVentasAlcance.setText("Todas las cajas");
        } else {
            lblVentasCantidadTitulo.setText("Mis ventas de hoy");
            lblVentasImporteTitulo.setText("Vendido hoy en mi caja");
            lblVentasAlcance.setText("Sólo mis cajas");
        }
    }

    private void configurarTablaVentasPorCaja() {

        columna(colCajaUsuario, VentasPorCaja::usuarioNombreCompleto);
        columna(colCajaApertura, v -> v.sinCaja() ? "—" : DateUtils.format(v.fechaApertura()));
        columna(colCajaEstado, v -> v.sinCaja() ? "Sin caja"
                : v.estadoCaja() == EstadoCaja.ABIERTA ? "Abierta" : "Cerrada");
        columna(colCajaCantidad, v -> String.valueOf(v.cantidad()));
        columna(colCajaTotal, v -> CurrencyUtils.format(v.total()));

        tblVentasPorCaja.setFixedCellSize(ALTO_FILA);
    }

    /** Consulta los indicadores visibles. Cada uno por separado, para que una falla no oculte al resto. */
    private void cargar() {

        lblFecha.setText(capitalizar(FORMATO_FECHA.format(LocalDate.now())));

        if (veVentasDeTodos) {
            execute(() -> mostrarVentasPorCaja(ventaService.ventasDelDiaPorCaja()));
        } else if (veVentasPropias) {
            execute(() -> mostrarVentas(ventaService.ventasDelDiaPropias()));
        }

        if (veCaja) {
            execute(() -> mostrarCaja(cajaService.obtenerCajaAbierta().orElse(null)));
        }

        if (veStock) {
            execute(() -> mostrarStock(consultaStockService.resumen()));
        }

        mostrarAvisos();
    }

    /**
     * Avisa el estado de la licencia si hay algo que avisar, si el certificado
     * de ARCA está vencido o por vencer
     * (FACTURACION_CONFIGURAR) y si hay comprobantes sin CAE
     * (FACTURACION_REINTENTAR), cobros con QR sin resolver, o si la copia de
     * seguridad fuera de la PC falla o quedó vieja. Un error al consultar no se muestra: son avisos.
     */
    private void mostrarAvisos() {

        List<Node> avisos = new ArrayList<>();

        try {
            EstadoLicencia licencia = licenciaService.estado();

            if (licencia.requiereAviso()) {
                // Quien no administra la licencia ve el aviso sin el botón.
                avisos.add(aviso(licencia.mensaje(), licencia.permiteOperar() ? "form-warning" : "form-error",
                        "Ver licencia", navigator.puedeAcceder(AppView.LICENCIA) ? AppView.LICENCIA : null));
            }
        } catch (RuntimeException e) {
            ErroresInesperados.registrar("consultar la licencia para los avisos", e);
            // Sin aviso.
        }

        if (veCertificadoArca) {
            try {
                ConfiguracionArcaDto config = configuracionArca.obtener();
                Long dias = config.getDiasParaVencer();

                if (dias != null && (config.isHabilitada() || dias >= 0) && config.isCertificadoPorVencer()) {
                    String texto = dias < 0
                            ? "El certificado de ARCA está vencido: no se pueden emitir facturas electrónicas."
                            : "El certificado de ARCA vence " + (dias == 0 ? "hoy" : "en " + dias
                            + (dias == 1 ? " día" : " días")) + ". Renuévelo para seguir facturando.";
                    avisos.add(aviso(texto, dias < 0 ? "form-error" : "form-warning",
                            "Renovar certificado", AppView.FACTURACION_CONFIG));
                }
            } catch (RuntimeException e) {
                ErroresInesperados.registrar("consultar el certificado de ARCA para los avisos", e);
                // Sin aviso.
            }
        }

        if (vePendientesCae) {
            try {
                int pendientes = facturacion.listarSinAutorizar().size();

                if (pendientes > 0) {
                    avisos.add(aviso(pendientes == 1 ? "Hay 1 comprobante electrónico sin CAE."
                                    : "Hay " + pendientes + " comprobantes electrónicos sin CAE.",
                            "form-warning", "Ver pendientes", AppView.FACTURACION_PENDIENTES));
                }
            } catch (RuntimeException e) {
                ErroresInesperados.registrar("consultar los comprobantes sin CAE para los avisos", e);
                // Sin aviso.
            }
        }

        if (veCobrosQr) {
            try {
                avisoCobrosQr(cobroQrService.listarSinResolver()).ifPresent(avisos::add);
            } catch (RuntimeException e) {
                ErroresInesperados.registrar("consultar los cobros con QR para los avisos", e);
                // Sin aviso.
            }
        }

        if (veBackup) {
            try {
                copiaExternaService.obtener().aviso(LocalDateTime.now()).ifPresent(texto ->
                        avisos.add(aviso(texto, "form-warning", "Ver copias", AppView.BACKUP)));
            } catch (RuntimeException e) {
                ErroresInesperados.registrar("consultar la copia externa para los avisos", e);
                // Sin aviso.
            }
        }

        String email = sesionUsuario.getUsuario().getEmail();

        if (email == null || email.isBlank()) {
            try {
                if (configuracionCorreo.habilitado()) {
                    avisos.add(aviso("Cargue su email en Mi perfil: sin él no puede recuperar la contraseña si la "
                            + "olvida.", "form-warning", "Ir a Mi perfil", AppView.MI_PERFIL));
                }
            } catch (RuntimeException e) {
                ErroresInesperados.registrar("consultar el correo para los avisos", e);
                // Sin aviso.
            }
        }

        seccionAvisos.getChildren().setAll(avisos);
        mostrar(seccionAvisos, !avisos.isEmpty());
    }

    /**
     * Cobros con QR pagados sin venta (error: el dinero ingresó y la venta no
     * está) o vencidos sin que Mercado Pago confirme su estado (advertencia).
     */
    private Optional<Node> avisoCobrosQr(List<CobroQrDto> sinResolver) {

        LocalDateTime ahora = LocalDateTime.now();
        long pagados = sinResolver.stream()
                .filter(c -> CobroQrFormato.situacion(c, ahora) == Situacion.PAGADO_SIN_VENTA).count();
        long reembolsos = sinResolver.stream()
                .filter(c -> CobroQrFormato.situacion(c, ahora) == Situacion.REEMBOLSO_PENDIENTE).count();
        long sinConfirmar = sinResolver.stream()
                .map(c -> CobroQrFormato.situacion(c, ahora))
                .filter(s -> s == Situacion.VENCIDO_SIN_CONFIRMAR || s == Situacion.CREACION_SIN_CONFIRMAR)
                .count();

        if (pagados > 0) {
            return Optional.of(aviso((pagados == 1 ? "Hay 1 cobro con QR pagado sin venta."
                            : "Hay " + pagados + " cobros con QR pagados sin venta.")
                            + " Registre la venta o reembolse el cobro.",
                    "form-error", "Ver cobros", AppView.COBROS_QR));
        }

        if (reembolsos > 0) {
            return Optional.of(aviso((reembolsos == 1 ? "Hay 1 venta anulada cobrada con QR sin reembolsar."
                            : "Hay " + reembolsos + " ventas anuladas cobradas con QR sin reembolsar.")
                            + " Vuelva a pedir el reembolso.",
                    "form-error", "Ver cobros", AppView.COBROS_QR));
        }

        if (sinConfirmar > 0) {
            return Optional.of(aviso(sinConfirmar == 1 ? "Hay 1 cobro con QR sin confirmar."
                            : "Hay " + sinConfirmar + " cobros con QR sin confirmar.",
                    "form-warning", "Ver cobros", AppView.COBROS_QR));
        }

        return Optional.empty();
    }

    private HBox aviso(String texto, String estilo, String accion, AppView destino) {

        Label mensaje = new Label(texto);
        mensaje.setWrapText(true);
        mensaje.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(mensaje, Priority.ALWAYS);

        HBox aviso = new HBox(12, mensaje);

        if (destino != null) {
            Button boton = new Button(accion);
            boton.getStyleClass().add("btn-secondary");
            boton.setOnAction(e -> navigator.navigate(destino));
            aviso.getChildren().add(boton);
        }

        aviso.setAlignment(Pos.CENTER_LEFT);
        aviso.getStyleClass().add(estilo);
        // Todo el ancho, como las tarjetas y la tabla.
        aviso.setMaxWidth(Double.MAX_VALUE);
        return aviso;
    }

    private void mostrarVentasPorCaja(List<VentasPorCaja> cajas) {

        mostrarVentas(ResumenVentas.de(cajas));

        tblVentasPorCaja.getItems().setAll(cajas);

        // Encabezado + filas (al menos dos, para que se lea el mensaje de "sin ventas").
        tblVentasPorCaja.setPrefHeight(ALTO_FILA * (Math.max(cajas.size(), 2) + 1) + 4);
    }

    private void mostrarVentas(ResumenVentas resumen) {

        lblVentasCantidad.setText(String.valueOf(resumen.cantidad()));
        lblVentasImporte.setText(CurrencyUtils.format(resumen.total()));
    }

    private void mostrarCaja(CajaDto caja) {

        if (caja == null) {
            lblCajaEstado.setText("Sin caja abierta");
            lblCajaDetalle.setText("Ábrala desde Caja para registrar ventas.");
            marcar(tarjetaCaja, "tarjeta-alerta", true);
            return;
        }

        lblCajaEstado.setText("Abierta · " + CurrencyUtils.format(caja.getSaldoEsperado()));
        lblCajaDetalle.setText("Desde " + DateUtils.format(caja.getFechaApertura()));
        marcar(tarjetaCaja, "tarjeta-alerta", false);
    }

    private void mostrarStock(ResumenStock resumen) {

        lblStockBajo.setText(String.valueOf(resumen.conStockBajo()));
        lblSinStock.setText(String.valueOf(resumen.sinStock()));

        marcar(tarjetaStockBajo, "tarjeta-alerta", resumen.conStockBajo() > 0);
        marcar(tarjetaSinStock, "tarjeta-peligro", resumen.sinStock() > 0);
    }

    private static void columna(TableColumn<VentasPorCaja, String> columna,
                                Function<VentasPorCaja, String> valor) {

        columna.setCellValueFactory(c -> new SimpleStringProperty(valor.apply(c.getValue())));
    }

    private static void marcar(Node nodo, String clase, boolean activa) {

        nodo.getStyleClass().remove(clase);

        if (activa) {
            nodo.getStyleClass().add(clase);
        }
    }

    /** Da a cada tarjeta visible el ancho de su columna, para que la fila ocupe todo el panel. */
    private void repartirAncho() {

        double ancho = panelTarjetas.getWidth();
        List<Node> visibles = panelTarjetas.getChildren().stream().filter(Node::isManaged).toList();

        if (ancho <= 0 || visibles.isEmpty()) {
            return;
        }

        double anchoTarjeta = anchoTarjeta(ancho, columnas(ancho, visibles.size()));
        visibles.forEach(tarjeta -> ((Region) tarjeta).setPrefWidth(anchoTarjeta));
    }

    /**
     * Cuántas tarjetas entran por fila con al menos {@link #ANCHO_MINIMO_TARJETA}
     * cada una: como mínimo una y nunca más que las que hay.
     */
    static int columnas(double ancho, int tarjetas) {
        int entran = (int) Math.floor((ancho + SEPARACION_TARJETAS) / (ANCHO_MINIMO_TARJETA + SEPARACION_TARJETAS));
        return Math.max(1, Math.min(tarjetas, entran));
    }

    /** Ancho de cada tarjeta para que las columnas llenen el panel (redondeado hacia abajo, para que no salten de fila). */
    static double anchoTarjeta(double ancho, int columnas) {
        return Math.floor((ancho - SEPARACION_TARJETAS * (columnas - 1)) / columnas);
    }

    private static void mostrar(Node nodo, boolean visible) {

        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }

    private static String capitalizar(String texto) {
        return texto.isEmpty() ? texto : Character.toUpperCase(texto.charAt(0)) + texto.substring(1);
    }
}
