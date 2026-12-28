package org.gestionComercio.manual;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.StackPane;
import javafx.stage.PopupWindow;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.enums.EstadoVenta;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.navigation.LoadedView;
import org.gestionComercio.navigation.Navigator;
import org.gestionComercio.navigation.ViewLoader;
import org.gestionComercio.validation.PasswordPolicy;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

/**
 * Recorre la aplicación y guarda las capturas del manual. Corre en su propio
 * hilo: cada acción sobre la interfaz se hace en el hilo de JavaFX y se espera
 * a que termine. Los diálogos (que bloquean con showAndWait) se abren sin
 * esperar y se buscan entre las ventanas abiertas.
 *
 * <p>Los nombres de los archivos son los que usan los capítulos de
 * {@code docs/manual}. Si una captura falla, sigue con las demás y al final
 * informa cuáles faltaron.
 */
final class GuionCapturas {

    /** Tamaño de la ventana principal en las capturas: entra completa en el ancho de una página A4. */
    private static final double ANCHO = 1280;
    private static final double ALTO = 760;

    private static final long ESPERA_PANTALLA = 1500;
    private static final long ESPERA_DIALOGO = 900;

    private final ApplicationContext ctx;
    private final Stage ventana;
    private final Path destino;
    private final Navigator navigator;
    private final DatosDeEjemplo datos;

    private final List<String> fallidas = new ArrayList<>();
    private int guardadas;

    GuionCapturas(ApplicationContext ctx, Stage ventana, Path destino) {
        this.ctx = ctx;
        this.ventana = ventana;
        this.destino = destino;
        this.navigator = ctx.getBean(Navigator.class);
        this.datos = new DatosDeEjemplo(ctx);
    }

    void ejecutar() {

        ingresar();

        datos.cargarBase();

        cajaYPrimerosMovimientos();
        datos.cargarMovimientos();
        datos.cargarPrecios();

        ventanaPrincipal();
        configuracion();
        caja();
        ventas();
        cuentaCorriente();
        productos();
        precios();
        inventario();
        compras();
        facturacion();
        reportesYBackup();

        System.out.println("Capturas guardadas: " + guardadas);
        if (!fallidas.isEmpty()) {
            throw new IllegalStateException("Faltaron " + fallidas.size() + " capturas: " + fallidas);
        }
    }

    // ------------------------------------------------------------------
    // Guion
    // ------------------------------------------------------------------

    private void ingresar() {

        esperarHasta(() -> fx(() -> ventana.isShowing() && ventana.getScene() != null
                && ventana.getScene().lookup("#btnIngresar") != null), 60_000, "el login");
        esperar(ESPERA_PANTALLA);

        fx(() -> {
            this.<TextField>nodo("txtUsuario").setText("admin");
            this.<PasswordField>nodo("txtPassword").setText(PasswordPolicy.INICIAL);
        });
        esperar(300);
        capturar("login", () -> fx(() -> guardar(ventana.getScene().getRoot(), "login")));

        Window recuperar = abrirDialogo(() -> this.<Hyperlink>nodo("lnkRecuperar").fire());
        guardarDialogo(recuperar, "recuperar-password");
        cancelar(recuperar);

        // Con la contraseña inicial, el login pide elegir otra.
        Window obligatoria = abrirDialogo(() -> this.<Button>nodo("btnIngresar").fire());
        fx(() -> {
            escribir(obligatoria, 0, "capturas");
            escribir(obligatoria, 1, "capturas");
        });
        esperar(300);
        guardarDialogo(obligatoria, "password-obligatoria");
        aceptar(obligatoria);

        esperarHasta(() -> fx(() -> ventana.getScene().lookup("#contentPane") != null), 60_000, "la ventana principal");
        esperar(ESPERA_PANTALLA);

        fx(() -> {
            ventana.setMaximized(false);
            ventana.setWidth(ANCHO);
            ventana.setHeight(ALTO);
            ventana.centerOnScreen();
        });
        esperar(ESPERA_PANTALLA);
    }

    private void cajaYPrimerosMovimientos() {

        navegar(AppView.CAJA);
        pantalla("caja-sin-abrir");

        // Abre la caja de verdad: las ventas de ejemplo se registran en ella.
        Window abrir = abrirDialogo(() -> this.<Button>nodo("btnAbrir").fire());
        fx(() -> escribir(abrir, 0, "20000"));
        esperar(400);
        guardarDialogo(abrir, "abrir-caja");
        aceptar(abrir);
        cerrarDialogos();
    }

    private void ventanaPrincipal() {
        navegar(AppView.INICIO);
        pantalla("ventana-principal");
    }

    private void configuracion() {

        navegar(AppView.EMPRESA_CONFIG);
        pantalla("empresa");

        navegar(AppView.CONFIGURACION_SISTEMA);
        pantalla("configuracion-sistema");

        navegar(AppView.LICENCIA);
        // El manual es público: no se muestra el código real de la PC donde se sacan las capturas.
        fx(() -> escribir("txtCodigoEquipo", "A1B2-C3D4-E5F6-7890"));
        pantalla("licencia");

        navegar(AppView.USUARIO_LIST);
        pantalla("usuarios");

        navegar(AppView.USUARIO_FORM);
        fx(() -> {
            escribir("txtNombre", "Ana");
            escribir("txtApellido", "Torres");
            escribir("txtDocumento", "36111222");
            escribir("txtTelefono", "11 4444-5678");
            escribir("txtUsuario", "atorres");
        });
        pantalla("usuario-form");

        navegar(AppView.ROL_FORM);
        fx(() -> {
            escribir("txtNombre", "ENCARGADO");
            escribir("txtDescripcion", "Caja, ventas, anulaciones y compras");
        });
        pantalla("rol-form");

        perfil();

        navegar(AppView.CAMBIAR_PASSWORD);
        pantalla("cambiar-password");

        navegar(AppView.ETIQUETAS_CONFIG);
        pantalla("etiquetas-config");

        navegar(AppView.MERCADO_PAGO_CONFIG);
        pantalla("mercadopago-config");

        navegar(AppView.CORREO_CONFIG);
        fx(() -> {
            this.<CheckBox>nodo("chkHabilitada").setSelected(true);
            escribir("txtServidor", "smtp.gmail.com");
            escribir("txtUsuario", "almacendonpedro@gmail.com");
            escribir("txtClave", "de-ejemplo");
            escribir("txtRemitente", "almacendonpedro@gmail.com");
            escribir("txtDestinatario", "admin@mialmacen.com.ar");
        });
        pantalla("correo-config");

        navegar(AppView.BACKUP);
        // Tampoco sus carpetas, que llevan el nombre del usuario de Windows.
        fx(() -> {
            escribir("txtCarpeta", "E:\\Copias");
            this.<Label>nodo("lblAutomaticas").setText("Esta PC hace una copia por día y otra después de cada cierre de "
                    + "caja, y conserva las últimas 14. Carpeta: C:\\ProgramData\\GestionComercio\\backups");
        });
        pantalla("backup");
    }

    /** El menú de perfil abierto (recortado sobre la esquina del encabezado) y Mi perfil. */
    private void perfil() {

        navegar(AppView.INICIO);
        cerrarDialogos();
        fx(() -> this.<MenuButton>nodo("btnPerfil").show());
        esperar(ESPERA_DIALOGO);
        capturar("menu-perfil", () -> fx(() -> guardarConMenu("menu-perfil", 520, 230)));
        fx(() -> this.<MenuButton>nodo("btnPerfil").hide());
        esperar(400);

        navegar(AppView.MI_PERFIL);
        fx(() -> {
            escribir("txtTelefono", "11 5555-1234");
            escribir("txtEmail", "admin@mialmacen.com.ar");
        });
        pantalla("mi-perfil");
    }

    private void caja() {

        navegar(AppView.CAJA);
        pantalla("caja-abierta");

        Window movimiento = abrirDialogo(() -> this.<Button>nodo("btnRegistrarMovimiento").fire());
        fx(() -> escribir(movimiento, 0, "8000"));
        fx(() -> escribir(movimiento, 1, "Pago de limpieza"));
        esperar(400);
        guardarDialogo(movimiento, "movimiento-caja");
        cancelar(movimiento);

        Window cierre = abrirDialogo(() -> this.<Button>nodo("btnCerrar").fire());
        fx(() -> escribir(cierre, 0, "45000"));
        esperar(400);
        guardarDialogo(cierre, "cerrar-caja");
        cancelar(cierre);

        navegar(AppView.CAJA_HISTORIAL);
        pantalla("caja-historial");
    }

    private void ventas() {

        navegar(AppView.PUNTO_VENTA);
        for (String codigo : List.of("BEB-001", "BEB-001", "ALM-004", "LAC-001", "GOL-001", "GOL-001")) {
            fx(() -> escribir("txtBuscar", datos.producto(codigo).getCodigoBarras()));
            pulsar("btnAgregar");
        }

        // Un producto por kilo sin cantidad escrita: el sistema pregunta cuánto.
        fx(() -> escribir("txtBuscar", "FIA-001"));
        Window pesar = abrirDialogo(() -> this.<Button>nodo("btnAgregar").fire());
        fx(() -> escribir(pesar, 0, "350 g"));
        esperar(300);
        guardarDialogo(pesar, "cantidad-por-peso");
        aceptar(pesar);
        esperar(500);

        // Mientras se escribe, aparecen los productos que coinciden.
        fx(() -> escribir("txtBuscar", "ja"));
        esperar(1500);
        fx(() -> this.<ListView<?>>nodo("lstSugerencias").getSelectionModel().select(0));
        esperar(300);
        pantalla("sugerencias-producto");
        fx(() -> escribir("txtBuscar", ""));
        esperar(300);

        fx(() -> escribir("txtPagaCon", "20000"));
        esperar(500);
        pantalla("punto-venta");

        Window confirmar = abrirDialogo(() -> this.<Button>nodo("btnConfirmar").fire());
        guardarDialogo(confirmar, "confirmar-venta");
        cancelar(confirmar);

        Window combinar = abrirDialogo(() -> this.<Button>nodo("btnCombinar").fire());
        fx(() -> {
            escribir(combinar, 0, "5000");
            botonDeDialogo(combinar, "Agregar").fire();
        });
        esperar(300);
        guardarDialogo(combinar, "pago-combinado");
        cancelar(combinar);

        Window presupuesto = abrirDialogo(() -> this.<Button>nodo("btnGuardarPresupuesto").fire());
        guardarDialogo(presupuesto, "guardar-presupuesto");
        cancelar(presupuesto);

        Window vaciar = abrirDialogo(() -> this.<Button>nodo("btnVaciar").fire());
        aceptar(vaciar);

        navegar(AppView.VENTA_LIST);
        pantalla("ventas-listado");

        Window detalle = abrirDialogo(() -> botonDeFila("tblVentas", "Ver detalle",
                fila -> fila instanceof VentaDto v && v.getFormaPago() == FormaPago.EFECTIVO
                        && v.getEstadoVenta() != EstadoVenta.ANULADA).fire());
        guardarDialogo(detalle, "venta-detalle");
        Window devolver = abrirDialogo(() -> botonDeDialogo(detalle, "Devolver productos").fire());
        fx(() -> {
            escribir(devolver, 0, "1");
            escribir(devolver, camposDeTexto(devolver).size() - 1, "Envase dañado");
        });
        esperar(300);
        guardarDialogo(devolver, "devolucion");
        cancelar(devolver);
        cerrarDialogos();

        navegar(AppView.PRESUPUESTO_LIST);
        pantalla("presupuestos");
        navegar(AppView.VENTA_LIST);

        Window anular = abrirDialogo(() -> botonDeFila("tblVentas", "Anular").fire());
        fx(() -> escribir(anular, 0, "Error en la carga: se cobró dos veces"));
        esperar(300);
        guardarDialogo(anular, "anular-venta");
        cancelar(anular);

        navegar(AppView.CLIENTE_LIST);
        pantalla("clientes");

        navegar(AppView.CLIENTE_FORM);
        fx(() -> {
            escribir("txtNumeroDocumento", "28999111");
            escribir("txtNombre", "Sofía");
            escribir("txtApellido", "Herrera");
            escribir("txtTelefono", "351 655-4433");
            escribir("txtLimiteCredito", "50000");
        });
        pantalla("cliente-form");
    }

    private void cuentaCorriente() {

        navegar(AppView.CUENTA_CORRIENTE);
        fx(() -> elegir("cmbCliente", "Romero"));
        esperar(800);
        cerrarDialogos();
        pantalla("cuenta-corriente");

        Window pago = abrirDialogo(() -> this.<Button>nodo("btnRegistrarPago").fire());
        esperar(300);
        guardarDialogo(pago, "registrar-pago");
        cancelar(pago);

        Window anular = abrirDialogo(() -> botonDeFila("tblMovimientos", "Anular pago").fire());
        fx(() -> escribir(anular, 0, "Se cargó dos veces"));
        esperar(300);
        guardarDialogo(anular, "anular-pago");
        cancelar(anular);

        Window resumen = abrirDialogo(() -> this.<Button>nodo("btnResumen").fire());
        esperar(300);
        guardarDialogo(resumen, "resumen-cuenta");
        cancelar(resumen);

        Window recargo = abrirDialogo(() -> this.<Button>nodo("btnRecargo").fire());
        fx(() -> escribir(recargo, 0, "5"));
        esperar(300);
        guardarDialogo(recargo, "recargo");
        cancelar(recargo);

        // Una venta fiada que supera el límite de crédito de Romero: hay que autorizarla.
        navegar(AppView.PUNTO_VENTA);
        for (String codigo : List.of("ALM-004", "PAN-001", "BEB-001")) {
            fx(() -> escribir("txtBuscar", datos.producto(codigo).getCodigoBarras()));
            pulsar("btnAgregar");
        }
        fx(() -> {
            elegir("cmbCliente", "Romero");
            elegir("cmbFormaPago", "Cuenta corriente");
        });
        esperar(500);

        Window confirmar = abrirDialogo(() -> this.<Button>nodo("btnConfirmar").fire());
        Window autorizar = abrirDialogo(() -> botonAceptar(confirmar).fire());
        esperar(300);
        guardarDialogo(autorizar, "limite-credito");
        cancelar(autorizar);
        Window vaciar = abrirDialogo(() -> this.<Button>nodo("btnVaciar").fire());
        aceptar(vaciar);
    }

    /** El botón de aceptar de un diálogo, para apretarlo desde el hilo de JavaFX. */
    private static Button botonAceptar(Window dialogo) {
        DialogPane pane = (DialogPane) dialogo.getScene().getRoot();
        return pane.getButtonTypes().stream()
                .filter(tipo -> tipo.getButtonData() == ButtonData.OK_DONE)
                .map(tipo -> (Button) pane.lookupButton(tipo))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("El diálogo no tiene botón de aceptar."));
    }

    private void productos() {

        navegar(AppView.PRODUCTO_LIST);
        pantalla("productos");

        navegar(AppView.PRODUCTO_FORM);
        fx(() -> {
            escribir("txtCodigo", "BEB-004");
            escribir("txtCodigoBarras", DatosDeEjemplo.ean13("779089500102"));
            escribir("txtNombre", "Gaseosa naranja 2,25 L");
            escribir("txtPrecioCompra", "1750");
            escribir("txtPrecioVenta", "2550");
            escribir("txtStockMinimo", "6");
        });
        pantalla("producto-form");

        importar();

        navegar(AppView.PROVEEDOR_FORM);
        fx(() -> {
            escribir("txtRazonSocial", "Mayorista La Esquina S.A.");
            escribir("txtCuit", DatosDeEjemplo.cuit("3070111222"));
            escribir("txtTelefono", "351 488-7766");
            escribir("txtEmail", "ventas@laesquina.com.ar");
        });
        pantalla("proveedor-form");

        navegar(AppView.ACTUALIZACION_PRECIOS);
        fx(() -> {
            escribir("txtPorcentaje", "8");
            elegir("cmbCategoria", "Bebidas");
        });
        esperar(400);
        pulsar("btnPrevisualizar");
        cerrarDialogos();
        pantalla("actualizar-precios");

        navegar(AppView.ETIQUETAS);
        fx(() -> {
            elegir("cmbCategoria", "Lácteos");
        });
        pulsar("btnBuscar");
        fx(() -> this.<TableView<?>>nodo("tblProductos").getSelectionModel().selectAll());
        pulsar("btnAgregar");
        pantalla("etiquetas");
    }

    /** La vista previa de una planilla con productos nuevos, uno que se actualiza y un error. */
    private void importar() {

        navegar(AppView.IMPORTACION_PRODUCTOS);

        try {
            Path carpeta = Files.createTempDirectory("capturas-planilla");
            Path planilla = carpeta.resolve("Productos.xlsx");
            try (XSSFWorkbook libro = new XSSFWorkbook(); OutputStream salida = Files.newOutputStream(planilla)) {
                Sheet hoja = libro.createSheet("Productos");
                fila(hoja, "Código", "Nombre", "Categoría", "Marca", "Proveedor", "Precio de compra",
                        "Precio de venta", "Stock inicial");
                fila(hoja, "ALM-005", "Azúcar 1 kg", "Almacén", "Marolio", "Distribuidora del Centro S.A.",
                        900.0, 1290.0, 20.0);
                fila(hoja, "ALM-006", "Harina 000 1 kg", "Almacén", "Marolio", "Distribuidora del Centro S.A.",
                        650.0, 990.0, 30.0);
                fila(hoja, "ALM-001", "", "", "", "", 1050.0, 1550.0);
                fila(hoja, "ALM-007", "Polenta 500 g", "Almacén", "Marolio", "Distribuidora del Centro S.A.");
                libro.write(salida);
            }

            // El botón abre el explorador de archivos de Windows, que no se puede manejar desde acá.
            LoadedView vista = fx(() -> ctx.getBean(ViewLoader.class).load(AppView.IMPORTACION_PRODUCTOS));
            fx(() -> {
                this.<StackPane>nodo("contentPane").getChildren().setAll(vista.root());
            });
            Platform.runLater(() -> ReflectionTestUtils.invokeMethod(vista.controller(), "abrir", planilla));
            esperar(3000);
            pantalla("importar-productos");
            Files.deleteIfExists(planilla);
            Files.deleteIfExists(carpeta);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void fila(Sheet hoja, Object... valores) {
        Row fila = hoja.createRow(hoja.getPhysicalNumberOfRows());
        for (int i = 0; i < valores.length; i++) {
            if (valores[i] instanceof Double numero) {
                fila.createCell(i).setCellValue(numero);
            } else {
                fila.createCell(i).setCellValue(valores[i].toString());
            }
        }
    }

    private void precios() {

        navegar(AppView.PROMOCION_LIST);
        pantalla("promociones");

        navegar(AppView.PROMOCION_FORM);
        fx(() -> {
            escribir("txtNombre", "3x2 en gaseosas");
            elegir("cmbTipo", "Lleva y paga");
            escribir("txtLleva", "3");
            escribir("txtPaga", "2");
            elegir("cmbAlcance", "Categoría");
        });
        esperar(400);
        fx(() -> elegir("cmbElegido", "Bebidas"));
        pantalla("promocion-form");

        navegar(AppView.LISTA_PRECIO_LIST);
        pantalla("listas-precios");

        navegar(AppView.LISTA_PRECIO_FORM);
        fx(() -> {
            escribir("txtNombre", "Revendedores");
            escribir("txtPorcentaje", "-10");
            elegir("cmbProducto", "Yerba mate");
            escribir("txtPrecio", "3800");
        });
        pulsar("btnAgregar");
        pantalla("lista-precio-form");
    }

    private void inventario() {

        navegar(AppView.STOCK_CONSULTA);
        pantalla("stock");

        Window entrada = abrirDialogo(() -> botonDeFila("tblStock", "Registrar entrada").fire());
        fx(() -> escribir(entrada, 0, "12"));
        fx(() -> escribir(entrada, 1, "Devolución de cliente"));
        esperar(300);
        guardarDialogo(entrada, "entrada-stock");
        cancelar(entrada);

        Window ajuste = abrirDialogo(() -> botonDeFila("tblStock", "Ajustar stock").fire());
        fx(() -> {
            escribir(ajuste, 0, "4");
            ajuste.getScene().getRoot().lookupAll(".combo-box").stream()
                    .map(n -> (ComboBox<?>) n)
                    .findFirst()
                    .ifPresent(combo -> combo.getSelectionModel().select(0));
        });
        esperar(300);
        guardarDialogo(ajuste, "ajuste-stock");
        cancelar(ajuste);

        navegar(AppView.MOVIMIENTO_HISTORIAL);
        pantalla("movimientos");
    }

    private void compras() {

        navegar(AppView.COMPRA_LIST);
        pantalla("compras");

        navegar(AppView.COMPRA_FORM);
        fx(() -> {
            elegir("cmbProveedor", "Lácteos");
            escribir("txtNumeroFactura", "A-0003-00001580");
        });
        for (String[] renglon : List.of(new String[]{"LAC-001", "48", "1100"}, new String[]{"LAC-002", "12", "1650"},
                new String[]{"LAC-003", "12", "1900"})) {
            fx(() -> {
                escribir("txtBuscar", datos.producto(renglon[0]).getCodigoBarras());
                escribir("txtCantidad", renglon[1]);
                escribir("txtCosto", renglon[2]);
            });
            pulsar("btnAgregar");
        }
        fx(() -> this.<CheckBox>nodo("chkActualizarPrecios").setSelected(true));
        pantalla("compra-form");

        navegar(AppView.CUENTA_PROVEEDOR);
        fx(() -> elegir("cmbProveedor", "Bebidas"));
        esperar(800);
        pantalla("cuenta-proveedor");

        Window pago = abrirDialogo(() -> this.<Button>nodo("btnRegistrarPago").fire());
        fx(() -> escribir(pago, 0, "18000"));
        esperar(300);
        guardarDialogo(pago, "pago-proveedor");
        cancelar(pago);
    }

    private void facturacion() {

        navegar(AppView.FACTURACION_CONFIG);
        pantalla("facturacion-config");

        navegar(AppView.FACTURACION_PENDIENTES);
        pantalla("comprobantes-pendientes");
    }

    private void reportesYBackup() {

        navegar(AppView.REPORTES);
        fx(() -> {
            elegir("cmbReporte", "forma de pago");
        });
        esperar(500);
        pulsar("btnActualizar");
        cerrarDialogos();
        pantalla("reportes");

        fx(() -> elegir("cmbReporte", "Deudores"));
        esperar(500);
        pulsar("btnActualizar");
        cerrarDialogos();
        pantalla("reporte-deudores");
    }

    // ------------------------------------------------------------------
    // Capturas
    // ------------------------------------------------------------------


    /**
     * Presiona un botón de la ventana principal sin esperar a que termine su
     * acción (puede abrir un aviso, que bloquea) y cierra los avisos que abra.
     */
    private void pulsar(String id) {
        Platform.runLater(() -> this.<Button>nodo(id).fire());
        esperar(800);
        cerrarDialogos();
    }

    private void navegar(AppView vista) {
        cerrarDialogos();
        Platform.runLater(() -> navigator.navigate(vista));
        esperar(ESPERA_PANTALLA);
        cerrarDialogos();
    }

    /** Captura la ventana principal, cerrando antes cualquier aviso que haya quedado abierto. */
    private void pantalla(String nombre) {
        esperar(400);
        cerrarDialogos();
        capturar(nombre, () -> fx(() -> guardar(ventana.getScene().getRoot(), nombre)));
    }

    private void guardarDialogo(Window dialogo, String nombre) {
        if (dialogo == null) {
            fallidas.add(nombre);
            System.err.println("No se abrió el diálogo de " + nombre);
            return;
        }
        esperar(ESPERA_DIALOGO);
        capturar(nombre, () -> fx(() -> guardar(dialogo.getScene().getRoot(), nombre)));
    }

    private void capturar(String nombre, Runnable captura) {
        try {
            captura.run();
            guardadas++;
            System.out.println("Captura: " + nombre);
        } catch (RuntimeException e) {
            fallidas.add(nombre);
            System.err.println("Falló la captura " + nombre + ": " + e);
            e.printStackTrace();
        }
    }

    /** En el hilo de JavaFX. */
    private void guardar(Parent raiz, String nombre) {
        escribirPng(aImagen(raiz.getScene().snapshot(null), BufferedImage.TYPE_INT_RGB), nombre);
    }

    /**
     * La ventana principal con el menú desplegable abierto encima (el menú es
     * una ventana aparte: no sale en la captura de la escena), recortada a la
     * esquina superior derecha. En el hilo de JavaFX.
     */
    private void guardarConMenu(String nombre, int anchoRecorte, int altoRecorte) {

        BufferedImage fondo = aImagen(ventana.getScene().snapshot(null), BufferedImage.TYPE_INT_RGB);

        PopupWindow menu = Window.getWindows().stream()
                .filter(w -> w instanceof PopupWindow && w.isShowing() && w.getScene() != null)
                .map(PopupWindow.class::cast)
                .reduce((primera, segunda) -> segunda)
                .orElseThrow(() -> new IllegalStateException("No se abrió el menú de " + nombre));

        BufferedImage popup = aImagen(menu.getScene().snapshot(null), BufferedImage.TYPE_INT_ARGB);
        int x = (int) Math.round(menu.getX() - ventana.getX() - ventana.getScene().getX());
        int y = (int) Math.round(menu.getY() - ventana.getY() - ventana.getScene().getY());

        Graphics2D g = fondo.createGraphics();
        g.drawImage(popup, x, y, null);
        g.dispose();

        int ancho = Math.min(anchoRecorte, fondo.getWidth());
        int alto = Math.min(altoRecorte, fondo.getHeight());
        escribirPng(fondo.getSubimage(fondo.getWidth() - ancho, 0, ancho, alto), nombre);
    }

    private static BufferedImage aImagen(WritableImage imagen, int tipo) {

        int ancho = (int) imagen.getWidth();
        int alto = (int) imagen.getHeight();

        BufferedImage salida = new BufferedImage(ancho, alto, tipo);
        PixelReader pixeles = imagen.getPixelReader();
        for (int y = 0; y < alto; y++) {
            for (int x = 0; x < ancho; x++) {
                salida.setRGB(x, y, pixeles.getArgb(x, y));
            }
        }
        return salida;
    }

    private void escribirPng(BufferedImage imagen, String nombre) {
        try {
            ImageIO.write(imagen, "png", destino.resolve(nombre + ".png").toFile());
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo guardar " + nombre, e);
        }
    }

    // ------------------------------------------------------------------
    // Diálogos
    // ------------------------------------------------------------------

    /** Ejecuta la acción que abre un diálogo modal (sin esperarla: bloquea) y devuelve su ventana. */
    private Window abrirDialogo(Runnable accion) {
        Set<Window> antes = fx(() -> new HashSet<>(Window.getWindows()));
        Platform.runLater(() -> {
            try {
                accion.run();
            } catch (RuntimeException e) {
                System.err.println("No se pudo abrir el diálogo: " + e);
            }
        });
        return esperarVentanaNueva(antes, 10_000);
    }


    private Window esperarVentanaNueva(Set<Window> antes, long milisegundos) {
        long limite = System.currentTimeMillis() + milisegundos;
        while (System.currentTimeMillis() < limite) {
            Window nueva = fx(() -> Window.getWindows().stream()
                    .filter(w -> !antes.contains(w) && w.isShowing() && w != ventana && w.getScene() != null)
                    .reduce((primera, segunda) -> segunda)
                    .orElse(null));
            if (nueva != null) {
                esperar(ESPERA_DIALOGO);
                return nueva;
            }
            esperar(150);
        }
        return null;
    }

    private Window dialogoAbierto() {
        return Window.getWindows().stream()
                .filter(w -> w != ventana && w.isShowing() && w.getScene() != null
                        && w.getScene().getRoot() instanceof DialogPane)
                .reduce((primera, segunda) -> segunda)
                .orElse(null);
    }

    /** Cierra los avisos que hayan quedado abiertos (por ejemplo, "Operación realizada"). */
    private void cerrarDialogos() {
        esperar(300);
        for (int i = 0; i < 5; i++) {
            Window dialogo = fx(this::dialogoAbierto);
            if (dialogo == null) {
                return;
            }
            cancelar(dialogo);
        }
    }

    /** Cancela el diálogo; si no tiene un botón de cancelar, lo acepta (avisos con un solo botón). */
    private void cancelar(Window dialogo) {
        presionar(dialogo, tipo -> tipo.getButtonData().isCancelButton()
                || tipo.getButtonData() == ButtonData.NO);
    }

    private void aceptar(Window dialogo) {
        presionar(dialogo, tipo -> tipo.getButtonData().isDefaultButton()
                || tipo.getButtonData() == ButtonData.OK_DONE || tipo.getButtonData() == ButtonData.YES);
    }

    private void presionar(Window dialogo, Predicate<ButtonType> preferido) {

        if (dialogo == null) {
            return;
        }

        Platform.runLater(() -> {
            if (dialogo.getScene() != null && dialogo.getScene().getRoot() instanceof DialogPane pane) {
                List<ButtonType> tipos = pane.getButtonTypes();
                ButtonType elegido = tipos.stream().filter(preferido).findFirst()
                        .orElse(tipos.size() == 1 ? tipos.get(0) : null);
                if (elegido != null && pane.lookupButton(elegido) instanceof Button boton) {
                    boton.fire();
                    return;
                }
            }
            dialogo.hide();
        });

        esperarHasta(() -> fx(() -> !dialogo.isShowing()), 10_000, "que se cierre un diálogo");
        esperar(400);
    }

    // ------------------------------------------------------------------
    // Controles
    // ------------------------------------------------------------------

    /** Un nodo de la ventana principal, por su fx:id. En el hilo de JavaFX. */
    @SuppressWarnings("unchecked")
    private <T extends Node> T nodo(String id) {
        Node nodo = ventana.getScene().lookup("#" + id);
        if (nodo == null) {
            throw new IllegalStateException("No está el control #" + id + " en la pantalla.");
        }
        return (T) nodo;
    }

    /** En el hilo de JavaFX. Si el campo no existe en la pantalla, sigue sin él. */
    private void escribir(String id, String texto) {
        Node nodo = ventana.getScene().lookup("#" + id);
        if (nodo instanceof TextInputControl campo) {
            campo.setText(texto);
        } else {
            System.err.println("No está el campo #" + id);
        }
    }

    /**
     * Elige en una lista desplegable el primer elemento cuyo texto (el que se
     * ve en pantalla) contiene el indicado. En el hilo de JavaFX.
     */
    private void elegir(String id, String texto) {
        ComboBox<Object> combo = nodo(id);
        combo.getItems().stream()
                .filter(item -> {
                    String visible = combo.getConverter() != null
                            ? combo.getConverter().toString(item)
                            : Objects.toString(item);
                    return visible != null && visible.contains(texto);
                })
                .findFirst()
                .ifPresentOrElse(combo::setValue, () -> System.err.println("No está \"" + texto + "\" en #" + id));
    }

    /** Escribe en el n-ésimo campo de texto de un diálogo. En el hilo de JavaFX. */
    private void escribir(Window dialogo, int indice, String texto) {
        if (dialogo == null) {
            return;
        }
        List<TextInputControl> campos = camposDeTexto(dialogo);
        if (indice >= 0 && indice < campos.size()) {
            campos.get(indice).setText(texto);
        }
    }

    /** Los campos que se pueden escribir en un diálogo, en orden. En el hilo de JavaFX. */
    private static List<TextInputControl> camposDeTexto(Window dialogo) {
        return dialogo.getScene().getRoot().lookupAll(".text-input").stream()
                .filter(n -> n instanceof TextInputControl && n.isVisible() && !((TextInputControl) n).isDisabled()
                        && ((TextInputControl) n).isEditable())
                .map(n -> (TextInputControl) n)
                .toList();
    }

    /** Un botón de un diálogo, por su texto. En el hilo de JavaFX. */
    private static Button botonDeDialogo(Window dialogo, String texto) {
        return dialogo.getScene().getRoot().lookupAll(".button").stream()
                .filter(n -> n instanceof Button b && texto.equals(b.getText()))
                .map(n -> (Button) n)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("El diálogo no tiene el botón \"" + texto + "\"."));
    }

    /** El botón de acción (por su tooltip) de la primera fila de la tabla que lo tenga. En el hilo de JavaFX. */
    private Button botonDeFila(String tablaId, String tooltip) {
        return botonDeFila(tablaId, tooltip, Objects::nonNull);
    }

    /** @param cual qué elemento de la tabla tiene que mostrar la fila */
    private Button botonDeFila(String tablaId, String tooltip, Predicate<Object> cual) {
        TableView<?> tabla = nodo(tablaId);
        return tabla.lookupAll(".btn-icon").stream()
                .filter(n -> n instanceof Button b && b.getTooltip() != null && tooltip.equals(b.getTooltip().getText())
                        && b.isVisible() && cual.test(elementoDeFila(b)))
                .map(n -> (Button) n)
                .min((a, b) -> Double.compare(a.localToScene(0, 0).getY(), b.localToScene(0, 0).getY()))
                .orElseThrow(() -> new IllegalStateException("No hay un botón \"" + tooltip + "\" en #" + tablaId));
    }

    private static Object elementoDeFila(Node nodo) {
        for (Node n = nodo; n != null; n = n.getParent()) {
            if (n instanceof TableRow<?> fila) {
                return fila.getItem();
            }
        }
        return null;
    }

    // ------------------------------------------------------------------
    // Hilos
    // ------------------------------------------------------------------

    private <T> T fx(Callable<T> trabajo) {
        CompletableFuture<T> resultado = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                resultado.complete(trabajo.call());
            } catch (Throwable e) {
                resultado.completeExceptionally(e);
            }
        });
        try {
            return resultado.get(60, TimeUnit.SECONDS);
        } catch (Exception e) {
            Throwable causa = e.getCause() != null ? e.getCause() : e;
            throw causa instanceof RuntimeException runtime ? runtime : new IllegalStateException(causa);
        }
    }

    private void fx(Runnable trabajo) {
        fx(() -> {
            trabajo.run();
            return null;
        });
    }

    private void esperarHasta(Callable<Boolean> condicion, long milisegundos, String que) {
        long limite = System.currentTimeMillis() + milisegundos;
        while (System.currentTimeMillis() < limite) {
            try {
                if (Boolean.TRUE.equals(condicion.call())) {
                    return;
                }
            } catch (Exception e) {
                // Todavía no.
            }
            esperar(200);
        }
        throw new IllegalStateException("Se esperó demasiado " + que + ".");
    }

    private static void esperar(long milisegundos) {
        try {
            Thread.sleep(milisegundos);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

}
