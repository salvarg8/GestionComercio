package org.gestionComercio.controller;

import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.WeakChangeListener;
import javafx.fxml.FXML;
import javafx.scene.Cursor;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;
import org.gestionComercio.entity.Usuario;
import lombok.RequiredArgsConstructor;
import org.gestionComercio.config.VersionAplicacion;
import org.gestionComercio.controller.base.AbstractController;
import org.gestionComercio.controller.licencia.CambiosLicencia;
import org.gestionComercio.exception.ErroresInesperados;
import org.gestionComercio.licencia.EstadoLicencia;
import org.gestionComercio.manual.ManualUsuario;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.navigation.Navigator;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.LicenciaService;
import org.gestionComercio.service.LogoutService;
import org.gestionComercio.service.impl.mercadopago.RecuperacionCobrosQr;
import org.gestionComercio.version.ControlVersion;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Scope("prototype")
public class DashboardController extends AbstractController {

    private final Navigator navigator;
    private final SesionUsuario sesionUsuario;
    private final LogoutService logoutService;
    private final LicenciaService licenciaService;
    private final CambiosLicencia cambiosLicencia;
    private final RecuperacionCobrosQr recuperacionCobrosQr;
    private final ManualUsuario manualUsuario;
    private final ControlVersion controlVersion;

    /** Referencia fuerte: se registra como WeakChangeListener para no retener el dashboard de sesiones anteriores. */
    private final ChangeListener<EstadoLicencia> alCambiarLicencia = (obs, anterior, estado) -> {
        if (estado != null) {
            mostrarEstadoLicencia(estado);
        }
    };

    private static final String CLASE_ACTIVO = "menu-button-active";

    /** Botón del menú lateral de cada sección (ver {@link #seccionDe}). */
    private final Map<AppView, Button> botonesPorSeccion = new EnumMap<>(AppView.class);

    /** Referencia fuerte: se registra como WeakChangeListener (el Navigator vive más que el dashboard). */
    private final ChangeListener<AppView> alCambiarVista = (obs, anterior, vista) -> resaltarSeccion(vista);

    @FXML
    private StackPane contentPane;

    @FXML
    private MenuButton btnPerfil;

    @FXML
    private MenuItem miMiPerfil;

    @FXML
    private MenuItem miCambiarPassword;

    @FXML
    private MenuItem miCerrarSesion;

    @FXML
    private Button btnInicio;

    @FXML
    private Button btnProductos;

    @FXML
    private Button btnPrecios;

    @FXML
    private Button btnPromociones;

    @FXML
    private Button btnListasPrecios;

    @FXML
    private Button btnEtiquetas;

    @FXML
    private Button btnStock;

    @FXML
    private Button btnMovimientos;

    @FXML
    private Button btnCategorias;

    @FXML
    private Button btnMarcas;

    @FXML
    private Button btnProveedores;

    @FXML
    private Button btnClientes;

    @FXML
    private Button btnCuentaCorriente;

    @FXML
    private Button btnCaja;

    @FXML
    private Button btnVentas;

    @FXML
    private Button btnCompras;

    @FXML
    private Button btnCuentaProveedor;

    @FXML
    private Button btnReportes;

    @FXML
    private Button btnConfiguracion;

    @FXML
    private Label lblLicencia;

    @FXML
    private Label lblCobrosQr;

    @FXML
    private Label lblVersion;

    /** Franja debajo del encabezado: otra PC ya usa una versión más nueva. */
    @FXML
    private Label lblActualizar;

    @FXML
    private Button btnAyuda;

    @Override
    protected void initializeComponents() {

        navigator.setContentPane(contentPane);

        mostrarPerfil();

        lblVersion.setText(VersionAplicacion.texto());

        lblActualizar.textProperty().bind(controlVersion.avisoProperty());
        lblActualizar.visibleProperty().bind(controlVersion.avisoProperty().isNotNull());
        lblActualizar.managedProperty().bind(lblActualizar.visibleProperty());

        mostrarSiTieneAcceso(btnProductos, AppView.PRODUCTO_LIST);
        mostrarSiTieneAcceso(btnPrecios, AppView.ACTUALIZACION_PRECIOS);
        mostrarSiTieneAcceso(btnPromociones, AppView.PROMOCION_LIST);
        mostrarSiTieneAcceso(btnListasPrecios, AppView.LISTA_PRECIO_LIST);
        mostrarSiTieneAcceso(btnEtiquetas, AppView.ETIQUETAS);
        mostrarSiTieneAcceso(btnStock, AppView.STOCK_CONSULTA);
        mostrarSiTieneAcceso(btnMovimientos, AppView.MOVIMIENTO_HISTORIAL);
        mostrarSiTieneAcceso(btnCategorias, AppView.CATEGORIA_LIST);
        mostrarSiTieneAcceso(btnMarcas, AppView.MARCA_LIST);
        mostrarSiTieneAcceso(btnProveedores, AppView.PROVEEDOR_LIST);
        mostrarSiTieneAcceso(btnClientes, AppView.CLIENTE_LIST);
        mostrarSiTieneAcceso(btnCuentaCorriente, AppView.CUENTA_CORRIENTE);
        mostrarSiTieneAcceso(btnCaja, AppView.CAJA);
        mostrarSiTieneAcceso(btnVentas, vistaDeVentas());
        mostrarSiTieneAcceso(btnCompras, vistaDeCompras());
        mostrarSiTieneAcceso(btnCuentaProveedor, AppView.CUENTA_PROVEEDOR);
        mostrarSiTieneAcceso(btnReportes, AppView.REPORTES);
        mostrarSiTieneAcceso(btnConfiguracion, AppView.CONFIGURACION);

        if (navigator.puedeAcceder(AppView.LICENCIA)) {
            lblLicencia.setCursor(Cursor.HAND);
            lblLicencia.setTooltip(new Tooltip("Ver la licencia"));
        }

        try {
            mostrarEstadoLicencia(licenciaService.estado());
        } catch (RuntimeException e) {
            ErroresInesperados.registrar("consultar el estado de la licencia", e);
            // Sin indicador.
        }
        cambiosLicencia.estadoProperty().addListener(new WeakChangeListener<>(alCambiarLicencia));

        if (navigator.puedeAcceder(AppView.COBROS_QR)) {
            lblCobrosQr.setCursor(Cursor.HAND);
            lblCobrosQr.setTooltip(new Tooltip("Ver los cobros con QR sin resolver"));
        } else {
            lblCobrosQr.setTooltip(new Tooltip("Avise a un encargado: puede registrar la venta o reembolsar "
                    + "el cobro desde Ventas > Cobros con QR."));
        }

        botonesPorSeccion.put(AppView.INICIO, btnInicio);
        botonesPorSeccion.put(AppView.PRODUCTO_LIST, btnProductos);
        botonesPorSeccion.put(AppView.ACTUALIZACION_PRECIOS, btnPrecios);
        botonesPorSeccion.put(AppView.PROMOCION_LIST, btnPromociones);
        botonesPorSeccion.put(AppView.LISTA_PRECIO_LIST, btnListasPrecios);
        botonesPorSeccion.put(AppView.ETIQUETAS, btnEtiquetas);
        botonesPorSeccion.put(AppView.STOCK_CONSULTA, btnStock);
        botonesPorSeccion.put(AppView.MOVIMIENTO_HISTORIAL, btnMovimientos);
        botonesPorSeccion.put(AppView.CATEGORIA_LIST, btnCategorias);
        botonesPorSeccion.put(AppView.MARCA_LIST, btnMarcas);
        botonesPorSeccion.put(AppView.PROVEEDOR_LIST, btnProveedores);
        botonesPorSeccion.put(AppView.CLIENTE_LIST, btnClientes);
        botonesPorSeccion.put(AppView.CUENTA_CORRIENTE, btnCuentaCorriente);
        botonesPorSeccion.put(AppView.CAJA, btnCaja);
        botonesPorSeccion.put(AppView.PUNTO_VENTA, btnVentas);
        botonesPorSeccion.put(AppView.COMPRA_LIST, btnCompras);
        botonesPorSeccion.put(AppView.CUENTA_PROVEEDOR, btnCuentaProveedor);
        botonesPorSeccion.put(AppView.REPORTES, btnReportes);
        botonesPorSeccion.put(AppView.CONFIGURACION, btnConfiguracion);
        navigator.vistaActualProperty().addListener(new WeakChangeListener<>(alCambiarVista));

        // Al iniciar sesión y mientras la aplicación está abierta, vuelve a consultar los cobros con QR sin resolver.
        recuperacionCobrosQr.iniciar(resumen -> Platform.runLater(() -> mostrarCobrosQr(resumen)));

        navigator.navigate(AppView.INICIO);
    }

    @Override
    protected void initializeEvents() {

        btnInicio.setOnAction(e -> navigator.navigate(AppView.INICIO));

        btnProductos.setOnAction(e -> navigator.navigate(AppView.PRODUCTO_LIST));

        btnPrecios.setOnAction(e -> navigator.navigate(AppView.ACTUALIZACION_PRECIOS));

        btnPromociones.setOnAction(e -> navigator.navigate(AppView.PROMOCION_LIST));
        btnListasPrecios.setOnAction(e -> navigator.navigate(AppView.LISTA_PRECIO_LIST));

        btnEtiquetas.setOnAction(e -> navigator.navigate(AppView.ETIQUETAS));

        btnStock.setOnAction(e -> navigator.navigate(AppView.STOCK_CONSULTA));

        btnMovimientos.setOnAction(e -> navigator.navigate(AppView.MOVIMIENTO_HISTORIAL));

        btnCategorias.setOnAction(e -> navigator.navigate(AppView.CATEGORIA_LIST));

        btnMarcas.setOnAction(e -> navigator.navigate(AppView.MARCA_LIST));

        btnProveedores.setOnAction(e -> navigator.navigate(AppView.PROVEEDOR_LIST));

        btnClientes.setOnAction(e -> navigator.navigate(AppView.CLIENTE_LIST));

        btnCuentaCorriente.setOnAction(e -> navigator.navigate(AppView.CUENTA_CORRIENTE));

        btnCaja.setOnAction(e -> navigator.navigate(AppView.CAJA));

        btnVentas.setOnAction(e -> navigator.navigate(vistaDeVentas()));

        btnCompras.setOnAction(e -> navigator.navigate(vistaDeCompras()));

        btnCuentaProveedor.setOnAction(e -> navigator.navigate(AppView.CUENTA_PROVEEDOR));

        btnReportes.setOnAction(e -> navigator.navigate(AppView.REPORTES));

        btnConfiguracion.setOnAction(e -> navigator.navigate(AppView.CONFIGURACION));

        btnAyuda.setOnAction(e -> manualUsuario.abrir());

        // F1 abre el manual desde cualquier pantalla de la ventana principal.
        contentPane.sceneProperty().addListener((obs, anterior, escena) -> {
            if (escena != null) {
                escena.addEventFilter(KeyEvent.KEY_PRESSED, evento -> {
                    if (evento.getCode() == KeyCode.F1) {
                        evento.consume();
                        manualUsuario.abrir();
                    }
                });
            }
        });

        miMiPerfil.setOnAction(e -> navigator.navigate(AppView.MI_PERFIL));

        miCambiarPassword.setOnAction(e -> navigator.navigate(AppView.CAMBIAR_PASSWORD));

        miCerrarSesion.setOnAction(e -> cerrarSesion());

        // El aviso de licencia lleva a Configuración > Licencia (si puede administrarla).
        lblLicencia.setOnMouseClicked(e -> {
            if (navigator.puedeAcceder(AppView.LICENCIA)) {
                navigator.navigate(AppView.LICENCIA);
            }
        });

        lblCobrosQr.setOnMouseClicked(e -> {
            if (navigator.puedeAcceder(AppView.COBROS_QR)) {
                navigator.navigate(AppView.COBROS_QR);
            }
        });
    }

    /**
     * Indicador en el encabezado: cobros con QR pagados sin venta o ventas
     * anuladas sin reembolsar (en rojo) o, para quien puede resolverlos,
     * vencidos sin confirmar. Sin ninguno no se muestra.
     */
    private void mostrarCobrosQr(RecuperacionCobrosQr.Resumen resumen) {

        int pagados = resumen.pagadosSinVenta();
        int reembolsos = resumen.reembolsosPendientes();
        int sinConfirmar = navigator.puedeAcceder(AppView.COBROS_QR) ? resumen.sinConfirmar() : 0;

        boolean visible = pagados > 0 || reembolsos > 0 || sinConfirmar > 0;
        lblCobrosQr.setVisible(visible);
        lblCobrosQr.setManaged(visible);

        if (pagados > 0) {
            lblCobrosQr.setText(pagados == 1 ? "1 cobro con QR pagado sin venta"
                    : pagados + " cobros con QR pagados sin venta");
            lblCobrosQr.getStyleClass().setAll("label", "form-error");
        } else if (reembolsos > 0) {
            lblCobrosQr.setText(reembolsos == 1 ? "1 venta anulada sin reembolsar"
                    : reembolsos + " ventas anuladas sin reembolsar");
            lblCobrosQr.getStyleClass().setAll("label", "form-error");
        } else if (sinConfirmar > 0) {
            lblCobrosQr.setText(sinConfirmar == 1 ? "1 cobro con QR sin confirmar"
                    : sinConfirmar + " cobros con QR sin confirmar");
            lblCobrosQr.getStyleClass().setAll("label", "form-warning");
        }
    }

    /**
     * "Ventas" abre el punto de venta; quien sólo puede ver ventas va al
     * listado, y quien sólo puede reintentar la autorización de facturas, a
     * los comprobantes pendientes de CAE.
     */
    private AppView vistaDeVentas() {
        if (navigator.puedeAcceder(AppView.PUNTO_VENTA)) {
            return AppView.PUNTO_VENTA;
        }
        if (navigator.puedeAcceder(AppView.VENTA_LIST)) {
            return AppView.VENTA_LIST;
        }
        return navigator.puedeAcceder(AppView.PRESUPUESTO_LIST)
                ? AppView.PRESUPUESTO_LIST : AppView.FACTURACION_PENDIENTES;
    }

    /** "Compras" abre el listado; quien sólo puede registrar compras va al formulario. */
    private AppView vistaDeCompras() {
        return navigator.puedeAcceder(AppView.COMPRA_LIST) ? AppView.COMPRA_LIST : AppView.COMPRA_FORM;
    }

    /**
     * Indicador en el encabezado: período de prueba, licencia por vencer o
     * modo sólo consulta. Con una licencia activa sin novedades no se muestra.
     * Se actualiza al activar una licencia.
     */
    private void mostrarEstadoLicencia(EstadoLicencia estado) {

        boolean visible = estado.requiereAviso();
        lblLicencia.setVisible(visible);
        lblLicencia.setManaged(visible);

        if (!visible) {
            return;
        }

        String texto = switch (estado.situacion()) {
            case PRUEBA -> "Período de prueba: " + dias(estado.diasRestantes());
            case POR_VENCER -> estado.diasRestantes() == 0
                    ? "La licencia vence hoy"
                    : "La licencia vence en " + dias(estado.diasRestantes());
            default -> "Modo sólo consulta: " + estado.situacion().getDescripcion().toLowerCase();
        };

        lblLicencia.setText(texto);
        lblLicencia.getStyleClass().setAll(estado.permiteOperar() ? "form-warning" : "form-error");
    }

    /**
     * Botón de perfil del encabezado: las iniciales en un círculo y el nombre
     * y apellido del usuario.
     */
    private void mostrarPerfil() {

        Usuario usuario = sesionUsuario.getUsuario();

        btnPerfil.setText(usuario.getNombre() + " " + usuario.getApellido());

        Label iniciales = new Label(iniciales(usuario.getNombre(), usuario.getApellido()));
        iniciales.getStyleClass().add("perfil-iniciales");

        Circle circulo = new Circle(15);
        circulo.getStyleClass().add("perfil-avatar");

        btnPerfil.setGraphic(new StackPane(circulo, iniciales));
        btnPerfil.setTooltip(new Tooltip("Mi perfil, cambiar contraseña y cerrar sesión"));
    }

    /** Primera letra del nombre y del apellido, en mayúsculas ("Administrador Sistema" → "AS"). */
    static String iniciales(String nombre, String apellido) {
        return (primeraLetra(nombre) + primeraLetra(apellido)).toUpperCase();
    }

    private static String primeraLetra(String texto) {
        return texto == null || texto.isBlank() ? "" : texto.strip().substring(0, 1);
    }

    /**
     * Sección del menú lateral a la que pertenece una vista: la que se
     * resalta mientras está abierta. Los formularios van con su listado y las
     * pestañas de administración, con Configuración. null: ninguna (por
     * ejemplo, Mi perfil o Cambiar contraseña).
     */
    static AppView seccionDe(AppView vista) {

        if (vista == null) {
            return null;
        }

        return switch (vista) {
            case INICIO, ACTUALIZACION_PRECIOS, ETIQUETAS, STOCK_CONSULTA, MOVIMIENTO_HISTORIAL,
                 CUENTA_CORRIENTE, CUENTA_PROVEEDOR, REPORTES, CONFIGURACION -> vista;
            case PRODUCTO_LIST, PRODUCTO_FORM, IMPORTACION_PRODUCTOS -> AppView.PRODUCTO_LIST;
            case PROMOCION_LIST, PROMOCION_FORM -> AppView.PROMOCION_LIST;
            case LISTA_PRECIO_LIST, LISTA_PRECIO_FORM -> AppView.LISTA_PRECIO_LIST;
            case CATEGORIA_LIST, CATEGORIA_FORM -> AppView.CATEGORIA_LIST;
            case MARCA_LIST, MARCA_FORM -> AppView.MARCA_LIST;
            case PROVEEDOR_LIST, PROVEEDOR_FORM -> AppView.PROVEEDOR_LIST;
            case CLIENTE_LIST, CLIENTE_FORM -> AppView.CLIENTE_LIST;
            case CAJA, CAJA_HISTORIAL -> AppView.CAJA;
            case PUNTO_VENTA, VENTA_LIST, PRESUPUESTO_LIST, COBROS_QR, FACTURACION_PENDIENTES -> AppView.PUNTO_VENTA;
            case COMPRA_LIST, COMPRA_FORM -> AppView.COMPRA_LIST;
            case ROL_LIST, ROL_FORM, USUARIO_LIST, USUARIO_FORM, EMPRESA_CONFIG, CONFIGURACION_SISTEMA,
                 ETIQUETAS_CONFIG, FACTURACION_CONFIG, MERCADO_PAGO_CONFIG, CORREO_CONFIG, LICENCIA,
                 BACKUP -> AppView.CONFIGURACION;
            default -> null;
        };
    }

    /** Resalta el botón del menú lateral de la sección abierta y apaga los demás. */
    private void resaltarSeccion(AppView vista) {

        Button activo = botonesPorSeccion.get(seccionDe(vista));

        botonesPorSeccion.values().forEach(boton -> {
            boolean esActivo = boton == activo;
            if (esActivo && !boton.getStyleClass().contains(CLASE_ACTIVO)) {
                boton.getStyleClass().add(CLASE_ACTIVO);
            } else if (!esActivo) {
                boton.getStyleClass().remove(CLASE_ACTIVO);
            }
        });
    }

    private static String dias(long dias) {
        return dias + (dias == 1 ? " día" : " días");
    }

    private void mostrarSiTieneAcceso(Button boton, AppView view) {
        boolean visible = navigator.puedeAcceder(view);
        boton.setVisible(visible);
        boton.setManaged(visible);
    }

    private void cerrarSesion() {

        recuperacionCobrosQr.detener();

        logoutService.logout();

        // El contenedor pertenece a este Dashboard; el próximo login crea uno nuevo.
        navigator.setContentPane(null);

        navigator.navigate(AppView.LOGIN);
    }
}