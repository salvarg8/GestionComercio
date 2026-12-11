package org.gestionComercio.controller.mercadopago;

import javafx.application.HostServices;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;
import org.gestionComercio.controller.base.AbstractController;
import org.gestionComercio.dto.mercadopago.ConfiguracionMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.NuevaCajaMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.NuevaSucursalMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.PruebaConexionMercadoPago;
import org.gestionComercio.dto.mercadopago.SucursalMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.SucursalMercadoPagoDto.CajaMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.SucursalesMercadoPagoDto;
import org.gestionComercio.enums.AmbienteMercadoPago;
import org.gestionComercio.enums.OrigenClaveMercadoPago;
import org.gestionComercio.service.ConfiguracionMercadoPagoService;
import org.gestionComercio.service.SucursalesMercadoPagoService;
import org.gestionComercio.util.dialog.Dialogs;
import org.gestionComercio.view.component.PasoGuia;
import org.gestionComercio.view.component.TareaEnSegundoPlano;
import org.kordamp.ikonli.fontawesome6.FontAwesomeSolid;
import org.kordamp.ikonli.javafx.FontIcon;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Controller;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Configuración de los cobros con QR de Mercado Pago, con una guía paso a
 * paso: clave del Access Token en esta PC, ambiente y Access Token, sucursal
 * y caja en Mercado Pago, caja de esta PC, prueba de conexión y habilitación.
 * Requiere MERCADO_PAGO_CONFIGURAR (lo valida también el servicio).
 *
 * <p>El Access Token nunca se muestra: sólo si está cargado.
 */
@Controller
@RequiredArgsConstructor
@Scope("prototype")
public class MercadoPagoConfigController extends AbstractController {

    @FXML
    private Button btnActualizar;

    @FXML
    private Label lblIntroduccion;

    @FXML
    private VBox panelAvisos;

    @FXML
    private HBox boxEstado;

    @FXML
    private Label lblAmbiente;

    @FXML
    private Label lblToken;

    @FXML
    private Label lblCaja;

    @FXML
    private VBox contenedorPasos;

    /** Provincias para el alta de sucursales (se puede escribir otra). */
    private static final List<String> PROVINCIAS = List.of("Buenos Aires", "Ciudad Autónoma de Buenos Aires",
            "Catamarca", "Chaco", "Chubut", "Córdoba", "Corrientes", "Entre Ríos", "Formosa", "Jujuy", "La Pampa",
            "La Rioja", "Mendoza", "Misiones", "Neuquén", "Río Negro", "Salta", "San Juan", "San Luis",
            "Santa Cruz", "Santa Fe", "Santiago del Estero", "Tierra del Fuego", "Tucumán");

    private final ConfiguracionMercadoPagoService configuracionMercadoPago;
    private final SucursalesMercadoPagoService sucursalesMercadoPago;
    private final HostServices hostServices;

    private PasoGuia pasoClave;
    private PasoGuia pasoCredenciales;
    private PasoGuia pasoSucursal;
    private PasoGuia pasoCaja;
    private PasoGuia pasoProbar;
    private PasoGuia pasoHabilitar;

    // Paso 1: clave
    private final Label lblClave = texto("");
    private final PasswordField txtClave = new PasswordField();
    private final PasswordField txtClaveRepetida = new PasswordField();
    private final HBox camposClave = new HBox(8);
    private final Button btnGuardarClave = boton("Guardar la clave en esta PC", "btn-primary");
    private final Button btnDescartarToken = boton("Perdí la clave…", "btn-secondary");

    // Paso 2: ambiente y Access Token
    private final ComboBox<AmbienteMercadoPago> cmbAmbiente = new ComboBox<>();
    private final Label lblInstruccionesAmbiente = texto("");
    private final PasswordField txtToken = new PasswordField();
    private final Button btnGuardarToken = boton("Guardar", "btn-primary");

    // Paso 3: sucursales y cajas
    private final Button btnVerSucursales = boton("Ver sucursales y cajas", "btn-primary");
    private final Button btnNuevaSucursal = boton("Nueva sucursal…", "btn-secondary");
    private final VBox listaSucursales = new VBox(10);

    /** Lo último consultado a Mercado Pago; null si no se consultó en esta pantalla. */
    private SucursalesMercadoPagoDto sucursales;

    // Paso 4: caja de esta PC
    private final TextField txtCaja = new TextField();
    private final Button btnGuardarCaja = boton("Guardar caja de esta PC", "btn-primary");

    // Paso 5: prueba
    private final Button btnProbar = boton("Probar conexión", "btn-primary");
    private final Button btnImprimirQr = boton("Abrir el QR de la caja para imprimir", "btn-secondary");
    private final VBox resultadoPrueba = new VBox(6);

    // Paso 6: habilitación
    private final Button btnHabilitar = boton("", "btn-primary");

    /** Configuración tal como está guardada; null si no se pudo cargar. */
    private ConfiguracionMercadoPagoDto configuracion;

    /** Resultado de la última prueba hecha en esta pantalla; null si no se probó. */
    private PruebaConexionMercadoPago ultimaPrueba;

    @Override
    protected void initializeComponents() {

        lblIntroduccion.setText(GuiaMercadoPago.introduccion());

        cmbAmbiente.getItems().setAll(AmbienteMercadoPago.values());
        cmbAmbiente.setPrefWidth(160);

        txtToken.setPromptText("APP_USR-…");
        txtToken.setPrefColumnCount(36);

        txtCaja.setPromptText("Ej.: SUC001CAJA1");
        txtCaja.setPrefColumnCount(22);
        txtCaja.setTextFormatter(new TextFormatter<String>(cambio ->
                cambio.getControlNewText().matches("[A-Za-z0-9]{0,40}") ? cambio : null));

        armarPasos();

        cargar();
    }

    @Override
    protected void initializeEvents() {

        btnActualizar.setOnAction(e -> cargar());

        btnGuardarClave.setOnAction(e -> guardarClave());
        txtClave.setOnAction(e -> guardarClave());
        txtClaveRepetida.setOnAction(e -> guardarClave());
        btnDescartarToken.setOnAction(e -> descartarToken());

        cmbAmbiente.valueProperty().addListener((obs, o, n) -> actualizarInstrucciones());
        btnGuardarToken.setOnAction(e -> guardarCredenciales());
        txtToken.setOnAction(e -> guardarCredenciales());

        btnVerSucursales.setOnAction(e -> consultarSucursales());
        btnNuevaSucursal.setOnAction(e -> nuevaSucursal());

        btnGuardarCaja.setOnAction(e -> guardarCaja());
        txtCaja.setOnAction(e -> guardarCaja());

        btnProbar.setOnAction(e -> probarConexion());
        btnImprimirQr.setOnAction(e -> {
            if (ultimaPrueba != null && ultimaPrueba.qrImprimir() != null) {
                hostServices.showDocument(ultimaPrueba.qrImprimir());
            }
        });

        btnHabilitar.setOnAction(e -> cambiarHabilitacion());
    }

    // ------------------------------------------------------------------
    // Armado de la guía
    // ------------------------------------------------------------------

    private void armarPasos() {

        txtClave.setPromptText("Clave");
        txtClave.setPrefColumnCount(18);
        txtClaveRepetida.setPromptText("Repita la clave");
        txtClaveRepetida.setPrefColumnCount(18);
        camposClave.getChildren().setAll(txtClave, txtClaveRepetida, btnGuardarClave);
        camposClave.setAlignment(Pos.CENTER_LEFT);

        pasoClave = new PasoGuia(1, "Clave del Access Token en esta PC",
                texto(GuiaMercadoPago.clave()),
                lblClave, camposClave, acciones(btnDescartarToken));

        pasoCredenciales = new PasoGuia(2, "Ambiente y Access Token",
                texto(GuiaMercadoPago.credenciales()),
                acciones(enlace("Abrir Tus integraciones", GuiaMercadoPago.URL_TUS_INTEGRACIONES)),
                acciones(new Label("Ambiente:"), cmbAmbiente),
                lblInstruccionesAmbiente,
                acciones(new Label("Access Token:"), txtToken, btnGuardarToken));

        mostrar(listaSucursales, false);

        pasoSucursal = new PasoGuia(3, "Sucursal y caja en Mercado Pago",
                texto(GuiaMercadoPago.sucursalYCaja()),
                acciones(btnVerSucursales, btnNuevaSucursal),
                listaSucursales);

        pasoCaja = new PasoGuia(4, "Caja de esta PC",
                texto(GuiaMercadoPago.cajaEstaPc()),
                acciones(new Label("external_id de la caja:"), txtCaja, btnGuardarCaja));

        pasoProbar = new PasoGuia(5, "Probar la conexión",
                texto(GuiaMercadoPago.probarConexion()),
                acciones(btnProbar, btnImprimirQr),
                resultadoPrueba);

        pasoHabilitar = new PasoGuia(6, "Habilitar los cobros con QR",
                texto(GuiaMercadoPago.habilitar()),
                acciones(btnHabilitar));

        pasoSucursal.estado("Sin consultar", false);

        contenedorPasos.getChildren().setAll(Stream.of(pasoClave, pasoCredenciales, pasoSucursal, pasoCaja,
                        pasoProbar, pasoHabilitar)
                .map(PasoGuia::caja)
                .toList());
    }

    private void actualizarInstrucciones() {
        AmbienteMercadoPago ambiente = cmbAmbiente.getValue() == null ? AmbienteMercadoPago.PRUEBA : cmbAmbiente.getValue();
        lblInstruccionesAmbiente.setText(GuiaMercadoPago.ambiente(ambiente));
    }

    // ------------------------------------------------------------------
    // Carga y estado
    // ------------------------------------------------------------------

    private void cargar() {
        execute(() -> mostrarConfiguracion(configuracionMercadoPago.obtener()));
    }

    private void mostrarConfiguracion(ConfiguracionMercadoPagoDto config) {

        configuracion = config;

        cmbAmbiente.setValue(config.getAmbiente());
        actualizarInstrucciones();
        txtToken.clear();
        txtCaja.setText(config.getExternalPosId() == null ? "" : config.getExternalPosId());

        // Estado actual
        Label estado = new Label(config.isHabilitada() ? "Habilitados" : "Deshabilitados");
        estado.getStyleClass().setAll("label", "estado-badge", config.isHabilitada() ? "estado-activo" : "estado-inactivo");
        boxEstado.getChildren().setAll(estado);

        lblAmbiente.setText(config.getAmbiente() == null ? "" : config.getAmbiente().getDescripcion());
        lblToken.setText(config.isTokenCargado() ? "Cargado (no se muestra)" : "Sin cargar");
        lblCaja.setText(config.getExternalPosId() == null
                ? "Sin indicar: esta PC no ofrece el cobro con QR" : config.getExternalPosId());

        mostrarAvisos(config);
        mostrarClave(config);

        // Pasos
        pasoCredenciales.estado(config.isTokenCargado()
                ? "Access Token de " + config.getAmbiente().getDescripcion().toLowerCase() + " cargado"
                : "Pendiente", config.isTokenCargado());

        pasoCaja.estado(config.getExternalPosId() == null ? "Pendiente" : config.getExternalPosId(),
                config.getExternalPosId() != null);

        mostrarPrueba();

        pasoHabilitar.estado(config.isHabilitada() ? "Habilitados" : "Deshabilitados", config.isHabilitada());
        btnHabilitar.setText(config.isHabilitada() ? "Deshabilitar los cobros con QR" : "Habilitar los cobros con QR");
        btnHabilitar.getStyleClass().removeAll("btn-primary", "btn-danger");
        btnHabilitar.getStyleClass().add(config.isHabilitada() ? "btn-danger" : "btn-primary");

        // Sin la clave no se puede cargar ni usar el token. Cada paso dice qué falta.
        boolean clave = config.getOrigenClave() != OrigenClaveMercadoPago.SIN_CONFIGURAR;
        String sinClave = "Disponible cuando esta PC tenga la clave del Access Token (paso 1).";

        txtToken.setDisable(!clave);
        btnGuardarToken.setDisable(!clave);
        pasoCredenciales.motivo(clave ? null : sinClave);

        btnProbar.setDisable(!clave && !config.isTokenCargado());

        // Las sucursales y cajas se consultan y crean con el Access Token guardado.
        boolean cuenta = clave && config.isTokenCargado();
        btnVerSucursales.setDisable(!cuenta);
        btnNuevaSucursal.setDisable(!cuenta);
        pasoSucursal.motivo(cuenta ? null : "Disponible cuando haya un Access Token guardado y esta PC tenga su "
                + "clave (pasos 1 y 2).");

        if (sucursales != null) {
            mostrarSucursales(sucursales);
        }

        btnHabilitar.setDisable(!config.isHabilitada() && !config.isTokenCargado());
        pasoHabilitar.motivo(!config.isHabilitada() && !config.isTokenCargado()
                ? "Disponible cuando haya un Access Token cargado (paso 2)." : null);
    }

    private void mostrarClave(ConfiguracionMercadoPagoDto config) {

        OrigenClaveMercadoPago origen = config.getOrigenClave();
        boolean variable = origen == OrigenClaveMercadoPago.VARIABLE_ENTORNO;
        boolean configurada = origen != OrigenClaveMercadoPago.SIN_CONFIGURAR;
        boolean primeraVez = !config.isTokenCargado();

        if (variable) {
            lblClave.setText("Esta PC toma la clave de la variable de entorno MERCADOPAGO_CLAVE_TOKEN.");
        } else if (!configurada) {
            lblClave.setText(primeraVez ? GuiaMercadoPago.clavePrimeraVez() : GuiaMercadoPago.claveOtraPc());
        } else {
            lblClave.setText("La clave está guardada en esta PC.");
        }

        pasoClave.estado(configurada ? origen.getDescripcion() : "Pendiente", configurada);

        mostrar(camposClave, !configurada);
        mostrar(txtClaveRepetida, primeraVez);
        mostrar(btnDescartarToken, !configurada && config.isTokenCargado());
        txtClave.clear();
        txtClaveRepetida.clear();
    }

    private void mostrarAvisos(ConfiguracionMercadoPagoDto config) {

        List<Label> avisos = new ArrayList<>();

        if (config.getOrigenClave() == OrigenClaveMercadoPago.SIN_CONFIGURAR) {
            avisos.add(aviso("Falta cargar en esta PC la clave del Access Token (paso 1). Sin ella esta PC no puede "
                    + "cobrar con QR.", "form-error"));
        }

        if (config.isHabilitada() && config.getExternalPosId() == null) {
            avisos.add(aviso("Los cobros con QR están habilitados, pero esta PC no tiene una caja de Mercado Pago "
                    + "(paso 4): no ofrece el cobro con QR.", "form-warning"));
        }

        if (config.isHabilitada() && config.getAmbiente() == AmbienteMercadoPago.PRUEBA) {
            avisos.add(aviso("Está cobrando con credenciales de prueba: los cobros no mueven dinero real. Cuando "
                    + "termine de probar, pase a producción (paso 2).", "form-warning"));
        }

        panelAvisos.getChildren().setAll(avisos);
        mostrar(panelAvisos, !avisos.isEmpty());
    }

    private void mostrarPrueba() {

        resultadoPrueba.getChildren().clear();

        if (ultimaPrueba == null) {
            pasoProbar.estado(configuracion != null && configuracion.isHabilitada()
                    ? "No se probó en esta sesión" : "Pendiente", false);
            mostrar(resultadoPrueba, false);
            mostrar(btnImprimirQr, false);
            return;
        }

        for (PruebaConexionMercadoPago.Paso paso : ultimaPrueba.pasos()) {
            resultadoPrueba.getChildren().add(renglonPrueba(paso));
        }

        mostrar(resultadoPrueba, true);
        mostrar(btnImprimirQr, ultimaPrueba.qrImprimir() != null);
        pasoProbar.estado(ultimaPrueba.exitosa() ? "Conexión correcta" : "Con errores", ultimaPrueba.exitosa());
    }

    private static Node renglonPrueba(PruebaConexionMercadoPago.Paso paso) {

        FontIcon icono = switch (paso.resultado()) {
            case CORRECTO -> icono(FontAwesomeSolid.CHECK_CIRCLE, "#2E7D32");
            case ADVERTENCIA -> icono(FontAwesomeSolid.EXCLAMATION_TRIANGLE, "#B45309");
            case ERROR -> icono(FontAwesomeSolid.TIMES_CIRCLE, "#C62828");
            case SIN_VERIFICAR -> icono(FontAwesomeSolid.MINUS_CIRCLE, "#9CA3AF");
        };

        Label nombre = new Label(paso.nombre() + ":");
        nombre.setStyle("-fx-font-weight: bold;");
        nombre.setMinWidth(Region.USE_PREF_SIZE);

        Label detalle = texto(paso.detalle());
        HBox.setHgrow(detalle, Priority.ALWAYS);

        HBox renglon = new HBox(8, icono, nombre, detalle);
        renglon.setAlignment(Pos.TOP_LEFT);
        return renglon;
    }

    private static FontIcon icono(FontAwesomeSolid tipo, String color) {
        FontIcon icono = new FontIcon(tipo);
        icono.setIconSize(16);
        icono.setStyle("-fx-icon-color: " + color + ";");
        return icono;
    }

    // ------------------------------------------------------------------
    // Sucursales y cajas
    // ------------------------------------------------------------------

    private void consultarSucursales() {
        TareaEnSegundoPlano.ejecutar("Consultando las sucursales y cajas en Mercado Pago…",
                sucursalesMercadoPago::consultar, this::mostrarSucursales);
    }

    private void mostrarSucursales(SucursalesMercadoPagoDto dto) {

        sucursales = dto;
        listaSucursales.getChildren().clear();
        mostrar(listaSucursales, true);

        String cuenta = dto.cuenta() == null ? "La cuenta" : "La cuenta " + dto.cuenta();

        if (dto.sucursales().isEmpty()) {
            listaSucursales.getChildren().add(texto(cuenta + " todavía no tiene sucursales. Cree una con "
                    + "\"Nueva sucursal…\" y después sus cajas."));
            pasoSucursal.estado("Sin sucursales", false);
            return;
        }

        listaSucursales.getChildren().add(texto(cuenta + ":"));

        int cajas = 0;

        for (SucursalMercadoPagoDto sucursal : dto.sucursales()) {
            listaSucursales.getChildren().add(sucursal(sucursal));
            cajas += sucursal.cajas().size();
        }

        pasoSucursal.estado(dto.sucursales().size() + (dto.sucursales().size() == 1 ? " sucursal, " : " sucursales, ")
                + cajas + (cajas == 1 ? " caja" : " cajas"), cajas > 0);
    }

    private Node sucursal(SucursalMercadoPagoDto sucursal) {

        Label titulo = new Label("Sucursal " + sucursal.nombre()
                + (sucursal.externalId() == null ? "" : " (" + sucursal.externalId() + ")"));
        titulo.setStyle("-fx-font-weight: bold;");

        Button nuevaCaja = boton("Nueva caja…", "btn-secondary");
        nuevaCaja.setOnAction(e -> nuevaCaja(sucursal));

        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox encabezado = new HBox(8, titulo, espacio, nuevaCaja);
        encabezado.setAlignment(Pos.CENTER_LEFT);

        VBox caja = new VBox(6, encabezado);

        if (sucursal.direccion() != null) {
            Label direccion = texto(sucursal.direccion());
            direccion.getStyleClass().add("form-hint");
            caja.getChildren().add(direccion);
        }

        if (sucursal.cajas().isEmpty()) {
            caja.getChildren().add(texto("Sin cajas."));
        }

        for (CajaMercadoPagoDto cajaMp : sucursal.cajas()) {
            caja.getChildren().add(renglonCaja(cajaMp));
        }

        caja.setStyle("-fx-padding: 8 0 8 12; -fx-border-color: transparent transparent transparent #D1D5DB; "
                + "-fx-border-width: 0 0 0 3;");
        return caja;
    }

    private Node renglonCaja(CajaMercadoPagoDto caja) {

        boolean deEstaPc = configuracion != null && caja.externalId() != null
                && caja.externalId().equalsIgnoreCase(configuracion.getExternalPosId());

        Label nombre = texto("Caja " + (caja.nombre() == null ? "" : caja.nombre() + " ") + "— external_id "
                + caja.externalId() + (caja.activa() ? "" : " (inactiva)") + (deEstaPc ? "  ✓ caja de esta PC" : ""));
        HBox.setHgrow(nombre, Priority.ALWAYS);

        Button usar = boton("Usar en esta PC", "btn-secondary");
        usar.setDisable(deEstaPc || caja.externalId() == null);
        usar.setOnAction(e -> usarEnEstaPc(caja));

        HBox renglon = new HBox(8, nombre, usar);

        if (caja.qrImprimir() != null) {
            Button qr = boton("QR para imprimir", "btn-secondary");
            qr.setOnAction(e -> hostServices.showDocument(caja.qrImprimir()));
            renglon.getChildren().add(qr);
        }

        renglon.setAlignment(Pos.CENTER_LEFT);
        return renglon;
    }

    private void usarEnEstaPc(CajaMercadoPagoDto caja) {
        txtCaja.setText(caja.externalId());
        guardarCaja();
    }

    private void nuevaSucursal() {

        TextField nombre = campo("Ej.: Local Centro", 24);
        TextField externalId = campo("", 16);
        externalId.setText(sucursales == null ? "SUC001" : sucursales.externalIdSucursalPropuesto());
        externalId.setTextFormatter(new TextFormatter<String>(cambio ->
                cambio.getControlNewText().matches("[A-Za-z0-9]{0,60}") ? cambio : null));
        TextField calle = campo("Ej.: Av. Corrientes", 24);
        TextField numero = campo("Ej.: 1234", 8);
        TextField ciudad = campo("Ej.: Rosario", 24);
        ComboBox<String> provincia = new ComboBox<>();
        provincia.getItems().setAll(PROVINCIAS);
        provincia.setEditable(true);
        provincia.setPrefWidth(260);
        TextField coordenadas = campo("Ej.: -34.6037, -58.3816", 24);
        TextField referencia = campo("Opcional. Ej.: frente a la plaza", 24);

        GridPane form = new GridPane();
        form.setHgap(10);
        form.setVgap(8);
        form.addRow(0, new Label("Nombre:"), nombre);
        form.addRow(1, new Label("external_id:"), externalId);
        form.addRow(2, new Label("Calle:"), calle);
        form.addRow(3, new Label("Número:"), numero);
        form.addRow(4, new Label("Ciudad:"), ciudad);
        form.addRow(5, new Label("Provincia:"), provincia);
        form.addRow(6, new Label("Coordenadas:"), coordenadas);
        form.addRow(7, new Label("Referencia:"), referencia);

        Label ayuda = texto(GuiaMercadoPago.nuevaSucursal());
        ayuda.getStyleClass().add("form-hint");
        ayuda.setMaxWidth(460);

        ButtonType crear = new ButtonType("Crear sucursal", ButtonData.OK_DONE);

        // Si Mercado Pago o la validación la rechazan, se vuelve a mostrar con lo escrito.
        while (true) {

            var alert = Dialogs.crear(Dialogs.Tipo.CONFIRMACION, "Nueva sucursal de Mercado Pago",
                    new VBox(10, ayuda, form), Dialogs.CANCELAR, crear);
            Platform.runLater(nombre::requestFocus);

            if (alert.showAndWait().filter(r -> r == crear).isEmpty()) {
                return;
            }

            NuevaSucursalMercadoPagoDto dto = NuevaSucursalMercadoPagoDto.builder()
                    .nombre(nombre.getText())
                    .externalId(externalId.getText())
                    .calle(calle.getText())
                    .numero(numero.getText())
                    .ciudad(ciudad.getText())
                    .provincia(provincia.getEditor().getText())
                    .coordenadas(coordenadas.getText())
                    .referencia(referencia.getText())
                    .build();

            if (crearEnSegundoPlano("Creando la sucursal en Mercado Pago…",
                    () -> sucursalesMercadoPago.crearSucursal(dto),
                    creada -> "Sucursal \"" + creada.nombre() + "\" creada. Ahora cree sus cajas.")) {
                return;
            }
        }
    }

    private void nuevaCaja(SucursalMercadoPagoDto sucursal) {

        TextField nombre = campo("Ej.: Caja 1", 20);
        nombre.setText("Caja " + (sucursal.cajas().size() + 1));
        TextField externalId = campo("", 16);
        externalId.setText(sucursal.externalIdCajaPropuesto());
        externalId.setTextFormatter(new TextFormatter<String>(cambio ->
                cambio.getControlNewText().matches("[A-Za-z0-9]{0,40}") ? cambio : null));

        GridPane form = new GridPane();
        form.setHgap(10);
        form.setVgap(8);
        form.addRow(0, new Label("Nombre:"), nombre);
        form.addRow(1, new Label("external_id:"), externalId);

        Label ayuda = texto(GuiaMercadoPago.nuevaCaja(sucursal.nombre()));
        ayuda.getStyleClass().add("form-hint");
        ayuda.setMaxWidth(420);

        ButtonType crear = new ButtonType("Crear caja", ButtonData.OK_DONE);

        while (true) {

            var alert = Dialogs.crear(Dialogs.Tipo.CONFIRMACION, "Nueva caja de Mercado Pago",
                    new VBox(10, ayuda, form), Dialogs.CANCELAR, crear);
            Platform.runLater(nombre::requestFocus);

            if (alert.showAndWait().filter(r -> r == crear).isEmpty()) {
                return;
            }

            NuevaCajaMercadoPagoDto dto = NuevaCajaMercadoPagoDto.builder()
                    .sucursalId(sucursal.id())
                    .nombre(nombre.getText())
                    .externalId(externalId.getText())
                    .build();

            if (crearEnSegundoPlano("Creando la caja en Mercado Pago…",
                    () -> sucursalesMercadoPago.crearCaja(dto),
                    creada -> "Caja \"" + creada.nombre() + "\" creada (external_id " + creada.externalId()
                            + "). Imprima su QR y elíjala en la PC donde se va a cobrar (\"Usar en esta PC\").")) {
                return;
            }
        }
    }

    /**
     * Ejecuta el alta en segundo plano y espera a que termine (la ventana de
     * espera es modal). Si sale bien, avisa y vuelve a consultar la lista.
     *
     * @return true si se creó; false si falló (el error ya se mostró)
     */
    private <T> boolean crearEnSegundoPlano(String mensaje, Callable<T> alta, Function<T, String> exito) {

        Object espera = new Object();
        List<T> resultado = new ArrayList<>(1);
        List<Throwable> error = new ArrayList<>(1);

        TareaEnSegundoPlano.ejecutar(mensaje, alta,
                creado -> {
                    resultado.add(creado);
                    Platform.exitNestedEventLoop(espera, null);
                },
                falla -> {
                    error.add(falla);
                    Platform.exitNestedEventLoop(espera, null);
                });

        // La interfaz sigue respondiendo (con la ventana de espera) hasta que termine el alta.
        Platform.enterNestedEventLoop(espera);

        if (!error.isEmpty()) {
            TareaEnSegundoPlano.mostrarError(error.get(0));
            return false;
        }

        Dialogs.exito("Listo", exito.apply(resultado.get(0)));
        consultarSucursales();
        return true;
    }

    private static TextField campo(String ayuda, int columnas) {
        TextField campo = new TextField();
        campo.setPromptText(ayuda);
        campo.setPrefColumnCount(columnas);
        return campo;
    }

    // ------------------------------------------------------------------
    // Acciones
    // ------------------------------------------------------------------

    private void guardarClave() {

        if (configuracion == null) {
            return;
        }

        String clave = txtClave.getText();

        if (txtClaveRepetida.isVisible() && !clave.equals(txtClaveRepetida.getText())) {
            warning("Las dos claves no coinciden. Escríbalas de nuevo.");
            txtClaveRepetida.clear();
            txtClaveRepetida.requestFocus();
            return;
        }

        execute(() -> {
            mostrarConfiguracion(configuracionMercadoPago.guardarClaveEnEstaPc(clave.toCharArray()));
            success("Clave guardada en esta PC.");
        });
    }

    /**
     * Si nadie recuerda la clave, la única salida es borrar el Access Token
     * guardado y volver a cargarlo con una clave nueva.
     */
    private void descartarToken() {

        boolean confirmado = Dialogs.confirmar("¿Descartar el Access Token guardado?",
                "Se borra el Access Token guardado y se deshabilitan los cobros con QR en todas las PC. Después "
                        + "elija una clave nueva (paso 1), vuelva a cargar el Access Token (paso 2) y habilite los "
                        + "cobros otra vez.\n\nLas demás PC tendrán que cargar la clave nueva. Hágalo sólo si nadie "
                        + "recuerda la clave anterior.", "Descartar Access Token", true);

        if (!confirmado) {
            return;
        }

        execute(() -> {
            ultimaPrueba = null;
            mostrarConfiguracion(configuracionMercadoPago.descartarToken());
            success("Se descartó el Access Token. Elija una clave nueva y vuelva a cargarlo.");
        });
    }

    /** Guarda el ambiente y, si se escribió, el Access Token. */
    private void guardarCredenciales() {

        if (configuracion == null) {
            return;
        }

        AmbienteMercadoPago ambiente = cmbAmbiente.getValue();
        boolean tokenNuevo = !txtToken.getText().isBlank();

        if (ambiente == configuracion.getAmbiente() && !tokenNuevo) {
            warning("Escriba el Access Token que quiere guardar.");
            txtToken.requestFocus();
            return;
        }

        if (ambiente == AmbienteMercadoPago.PRODUCCION && configuracion.getAmbiente() != AmbienteMercadoPago.PRODUCCION
                && configuracion.isHabilitada()
                && !confirm("Pasar a producción", "Desde ahora los cobros con QR son reales. ¿Continuar?")) {
            cmbAmbiente.setValue(configuracion.getAmbiente());
            return;
        }

        guardar(ambiente, configuracion.getExternalPosId(), configuracion.isHabilitada(),
                txtToken.getText().toCharArray(),
                tokenNuevo ? "Access Token guardado. Pruebe la conexión (paso 5)." : "Ambiente guardado.");
    }

    private void guardarCaja() {

        if (configuracion == null) {
            return;
        }

        String caja = txtCaja.getText().isBlank() ? null : txtCaja.getText().strip();

        guardar(configuracion.getAmbiente(), caja, configuracion.isHabilitada(), null,
                caja == null ? "Se quitó la caja de esta PC: no va a ofrecer el cobro con QR."
                        : "Caja de esta PC guardada.");
    }

    private void guardar(AmbienteMercadoPago ambiente, String caja, boolean habilitada, char[] token, String mensaje) {

        try {
            execute(() -> {
                mostrarConfiguracion(configuracionMercadoPago.guardar(ConfiguracionMercadoPagoDto.builder()
                        .ambiente(ambiente)
                        .externalPosId(caja)
                        .habilitada(habilitada)
                        .build(), token));
                ultimaPrueba = null;
                mostrarPrueba();
                success(mensaje);
            });
        } finally {
            if (token != null) {
                Arrays.fill(token, '\0');
            }
        }
    }

    /** Prueba lo que está en pantalla (ambiente, token escrito o el guardado, caja), sin guardarlo. */
    private void probarConexion() {

        if (configuracion == null) {
            return;
        }

        ConfiguracionMercadoPagoDto aProbar = ConfiguracionMercadoPagoDto.builder()
                .ambiente(cmbAmbiente.getValue())
                .externalPosId(txtCaja.getText())
                .build();
        char[] token = txtToken.getText().toCharArray();

        TareaEnSegundoPlano.ejecutar("Probando la conexión con Mercado Pago…",
                () -> {
                    try {
                        return configuracionMercadoPago.probarConexion(aProbar, token);
                    } finally {
                        Arrays.fill(token, '\0');
                    }
                },
                prueba -> {
                    ultimaPrueba = prueba;
                    mostrarPrueba();

                    PruebaConexionMercadoPago.Paso error = prueba.primerError();

                    if (error != null) {
                        Dialogs.advertencia("La prueba de conexión encontró un problema",
                                error.nombre() + ": " + error.detalle());
                    } else if (hayCambiosSinGuardar()) {
                        Dialogs.exito("Conexión correcta", "Mercado Pago aceptó el Access Token y la caja. "
                                + "Recuerde guardar los cambios (pasos 2 y 4).");
                    } else {
                        Dialogs.exito("Conexión correcta", "Mercado Pago aceptó el Access Token y la caja."
                                + (configuracion.isHabilitada() ? "" : " Ya puede habilitar los cobros con QR (paso 6)."));
                    }
                });
    }

    private boolean hayCambiosSinGuardar() {
        String caja = txtCaja.getText().isBlank() ? null : txtCaja.getText().strip();
        return !txtToken.getText().isBlank() || cmbAmbiente.getValue() != configuracion.getAmbiente()
                || !Objects.equals(caja, configuracion.getExternalPosId());
    }

    private void cambiarHabilitacion() {

        if (configuracion == null) {
            return;
        }

        boolean habilitar = !configuracion.isHabilitada();

        if (habilitar && !confirmarHabilitacion()) {
            return;
        }

        if (!habilitar && !Dialogs.confirmar("Deshabilitar los cobros con QR",
                "El punto de venta deja de ofrecer el cobro con QR en todas las PC. ¿Deshabilitar?",
                "Deshabilitar", true)) {
            return;
        }

        guardar(configuracion.getAmbiente(), configuracion.getExternalPosId(), habilitar, null,
                habilitar ? "Cobros con QR habilitados." : "Cobros con QR deshabilitados.");
    }

    private boolean confirmarHabilitacion() {

        StringBuilder mensaje = new StringBuilder();

        if (ultimaPrueba == null || !ultimaPrueba.exitosa()) {
            mensaje.append("Todavía no hizo una prueba de conexión correcta. Se recomienda probarla antes (paso 5).\n\n");
        }

        if (configuracion.getExternalPosId() == null) {
            mensaje.append("Esta PC no tiene caja de Mercado Pago: no va a ofrecer el cobro con QR hasta que se "
                    + "indique una (paso 4).\n\n");
        }

        mensaje.append(configuracion.getAmbiente() == AmbienteMercadoPago.PRODUCCION
                ? "Los cobros con QR van a ser reales."
                : "Está en el ambiente de prueba: los cobros no mueven dinero real.");

        return confirm("Habilitar los cobros con QR", mensaje + "\n\n¿Habilitar?");
    }

    // ------------------------------------------------------------------
    // Auxiliares
    // ------------------------------------------------------------------

    private Button enlace(String texto, String url) {
        Button boton = boton(texto, "btn-secondary");
        boton.setOnAction(e -> hostServices.showDocument(url));
        return boton;
    }

    private static Label aviso(String texto, String estilo) {
        Label label = texto(texto);
        label.getStyleClass().add(estilo);
        label.setMaxWidth(Double.MAX_VALUE);
        return label;
    }

    private static Label texto(String texto) {
        Label label = new Label(texto);
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE);
        return label;
    }

    private static Button boton(String texto, String estilo) {
        Button boton = new Button(texto);
        boton.getStyleClass().add(estilo);
        return boton;
    }

    private static HBox acciones(Node... nodos) {
        HBox acciones = new HBox(8, nodos);
        acciones.setAlignment(Pos.CENTER_LEFT);
        return acciones;
    }

    private static void mostrar(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }

}
