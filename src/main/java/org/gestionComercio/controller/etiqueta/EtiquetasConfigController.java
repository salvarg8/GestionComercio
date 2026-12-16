package org.gestionComercio.controller.etiqueta;

import javafx.beans.property.SimpleStringProperty;
import javafx.beans.value.ObservableValue;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;
import org.gestionComercio.controller.base.AbstractController;
import org.gestionComercio.controller.base.ErroresPorCampo;
import org.gestionComercio.dto.etiqueta.FormatoEtiquetaDto;
import org.gestionComercio.enums.FiltroEstado;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.TipoEtiqueta;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.impresion.ImpresoraLocal;
import org.gestionComercio.impresion.ImpresoraPdf;
import org.gestionComercio.impresion.SalidaPdf;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.EtiquetaService;
import org.gestionComercio.service.FormatoEtiquetaService;
import org.gestionComercio.util.NumberUtils;
import org.gestionComercio.util.dialog.Dialogs;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Controller;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * Configuración de las etiquetas: la impresora de etiquetas de esta PC y los
 * formatos (compartidos por todas las PC). Con CONFIGURACION_VER se consulta y
 * se pueden ver muestras; sin CONFIGURACION_EDITAR no se puede cambiar nada.
 */
@Controller
@RequiredArgsConstructor
@Scope("prototype")
public class EtiquetasConfigController extends AbstractController {

    /** Opción de la lista de impresoras para abrir las etiquetas en el visor de PDF. */
    static final String VISOR_PDF = "Ninguna: abrir en el visor de PDF";

    private final FormatoEtiquetaService formatoService;
    private final EtiquetaService etiquetaService;
    private final ImpresoraLocal impresoraLocal;
    private final ImpresoraPdf impresoraPdf;
    private final SalidaPdf salidaPdf;
    private final SesionUsuario sesionUsuario;

    @FXML
    private Label lblSoloLectura;

    @FXML
    private ComboBox<String> cmbImpresora;

    @FXML
    private Button btnActualizarImpresoras;

    @FXML
    private Button btnGuardarImpresora;

    @FXML
    private Button btnProbarImpresora;

    @FXML
    private TableView<FormatoEtiquetaDto> tblFormatos;

    @FXML
    private TableColumn<FormatoEtiquetaDto, String> colNombre;

    @FXML
    private TableColumn<FormatoEtiquetaDto, String> colTipo;

    @FXML
    private TableColumn<FormatoEtiquetaDto, String> colMedidas;

    @FXML
    private TableColumn<FormatoEtiquetaDto, String> colPredeterminado;

    @FXML
    private CheckBox chkDadosDeBaja;

    @FXML
    private Button btnNuevo;

    @FXML
    private Button btnPredeterminado;

    @FXML
    private Button btnBaja;

    @FXML
    private Label lblTituloFormulario;

    @FXML
    private TextField txtNombre;

    @FXML
    private Label lblErrorNombre;

    @FXML
    private ComboBox<TipoEtiqueta> cmbTipo;

    @FXML
    private Label lblErrorTipo;

    @FXML
    private TextField txtAncho;

    @FXML
    private Label lblErrorAncho;

    @FXML
    private TextField txtAlto;

    @FXML
    private Label lblErrorAlto;

    @FXML
    private VBox boxHoja;

    @FXML
    private TextField txtFilas;

    @FXML
    private Label lblErrorFilas;

    @FXML
    private TextField txtColumnas;

    @FXML
    private Label lblErrorColumnas;

    @FXML
    private TextField txtMargenSuperior;

    @FXML
    private Label lblErrorMargenSuperior;

    @FXML
    private TextField txtMargenIzquierdo;

    @FXML
    private Label lblErrorMargenIzquierdo;

    @FXML
    private TextField txtSeparacionHorizontal;

    @FXML
    private Label lblErrorSeparacionHorizontal;

    @FXML
    private TextField txtSeparacionVertical;

    @FXML
    private Label lblErrorSeparacionVertical;

    @FXML
    private Label lblResumen;

    @FXML
    private Button btnMuestra;

    @FXML
    private Button btnCancelar;

    @FXML
    private Button btnGuardar;

    private final ErroresPorCampo errores = new ErroresPorCampo();

    /** Formato que muestra el formulario; null si es uno nuevo. */
    private FormatoEtiquetaDto editando;

    private boolean puedeEditar;

    @Override
    protected void initializeComponents() {

        puedeEditar = sesionUsuario.tienePermiso(PermisoCodigo.CONFIGURACION_EDITAR);

        cmbTipo.getItems().setAll(TipoEtiqueta.values());

        errores
                .registrar("nombre", txtNombre, lblErrorNombre, txtNombre.textProperty())
                .registrar("tipo", cmbTipo, lblErrorTipo, cmbTipo.valueProperty())
                .registrar("ancho", txtAncho, lblErrorAncho, txtAncho.textProperty())
                .registrar("alto", txtAlto, lblErrorAlto, txtAlto.textProperty())
                .registrar("filas", txtFilas, lblErrorFilas, txtFilas.textProperty())
                .registrar("columnas", txtColumnas, lblErrorColumnas, txtColumnas.textProperty())
                .registrar("margenSuperior", txtMargenSuperior, lblErrorMargenSuperior,
                        txtMargenSuperior.textProperty())
                .registrar("margenIzquierdo", txtMargenIzquierdo, lblErrorMargenIzquierdo,
                        txtMargenIzquierdo.textProperty())
                .registrar("separacionHorizontal", txtSeparacionHorizontal, lblErrorSeparacionHorizontal,
                        txtSeparacionHorizontal.textProperty())
                .registrar("separacionVertical", txtSeparacionVertical, lblErrorSeparacionVertical,
                        txtSeparacionVertical.textProperty());

        columna(colNombre, FormatoEtiquetaDto::getNombre);
        columna(colTipo, f -> f.getTipo().getDescripcion());
        columna(colMedidas, FormatoEtiquetaDto::getMedidas);
        columna(colPredeterminado, f -> f.isPredeterminado() ? "Sí" : "");

        aplicarPermisos();
        cargarImpresoras();
        cargarFormatos(null);
        nuevo();
    }

    @Override
    protected void initializeEvents() {

        btnActualizarImpresoras.setOnAction(e -> cargarImpresoras());
        btnGuardarImpresora.setOnAction(e -> guardarImpresora());
        btnProbarImpresora.setOnAction(e -> imprimirPrueba());

        tblFormatos.getSelectionModel().selectedItemProperty().addListener((obs, anterior, formato) -> {
            if (formato != null) {
                mostrar(formato);
            }
            actualizarBotones();
        });

        chkDadosDeBaja.selectedProperty().addListener((obs, o, n) -> cargarFormatos(null));

        btnNuevo.setOnAction(e -> {
            tblFormatos.getSelectionModel().clearSelection();
            nuevo();
        });
        btnPredeterminado.setOnAction(e -> marcarPredeterminado());
        btnBaja.setOnAction(e -> cambiarEstado());

        cmbTipo.valueProperty().addListener((obs, o, n) -> mostrarCamposDeHoja());

        for (ObservableValue<?> valor : List.<ObservableValue<?>>of(cmbTipo.valueProperty(),
                txtAncho.textProperty(), txtAlto.textProperty(), txtFilas.textProperty(),
                txtColumnas.textProperty(), txtMargenSuperior.textProperty(), txtMargenIzquierdo.textProperty(),
                txtSeparacionHorizontal.textProperty(), txtSeparacionVertical.textProperty())) {
            valor.addListener((obs, o, n) -> actualizarResumen());
        }

        btnMuestra.setOnAction(e -> verMuestra());
        btnCancelar.setOnAction(e -> {
            if (editando == null) {
                nuevo();
            } else {
                mostrar(editando);
            }
        });
        btnGuardar.setOnAction(e -> guardar());
    }

    private void aplicarPermisos() {

        for (Node control : List.<Node>of(cmbImpresora, btnActualizarImpresoras, txtNombre, cmbTipo, txtAncho,
                txtAlto, txtFilas, txtColumnas, txtMargenSuperior, txtMargenIzquierdo, txtSeparacionHorizontal,
                txtSeparacionVertical)) {
            control.setDisable(!puedeEditar);
        }

        mostrar(lblSoloLectura, !puedeEditar);

        for (Node boton : List.<Node>of(btnGuardarImpresora, btnNuevo, btnPredeterminado, btnBaja, btnCancelar,
                btnGuardar)) {
            mostrar(boton, puedeEditar);
        }
    }

    // ------------------------------------------------------------------
    // Impresora
    // ------------------------------------------------------------------

    /** Lista las impresoras instaladas y deja elegida la de esta PC (o la que estaba elegida en pantalla). */
    private void cargarImpresoras() {

        Optional<String> elegida = cmbImpresora.getValue() == null
                ? impresoraLocal.leerEtiquetas()
                : impresoraElegida();

        List<String> opciones = new ArrayList<>();
        opciones.add(VISOR_PDF);

        execute(() -> opciones.addAll(impresoraPdf.impresoras()));

        cmbImpresora.getItems().setAll(opciones);
        seleccionarImpresora(elegida);
    }

    /** Si la impresora guardada ya no está instalada, se muestra igual para que se vea cuál era. */
    private void seleccionarImpresora(Optional<String> impresora) {

        if (impresora.isEmpty()) {
            cmbImpresora.setValue(VISOR_PDF);
            return;
        }

        if (!cmbImpresora.getItems().contains(impresora.get())) {
            cmbImpresora.getItems().add(impresora.get());
        }

        cmbImpresora.setValue(impresora.get());
    }

    private Optional<String> impresoraElegida() {
        String valor = cmbImpresora.getValue();
        return valor == null || VISOR_PDF.equals(valor) ? Optional.empty() : Optional.of(valor);
    }

    private void guardarImpresora() {

        execute(() -> {
            impresoraLocal.guardarEtiquetas(impresoraElegida().orElse(null));
            success(impresoraElegida()
                    .map(i -> "Las etiquetas se imprimirán en \"" + i + "\" en esta PC.")
                    .orElse("En esta PC las etiquetas se abrirán en el visor de PDF para imprimirlas o guardarlas."));
        });
    }

    /** Imprime etiquetas de ejemplo con el formato del formulario en la impresora que muestra la pantalla. */
    private void imprimirPrueba() {

        Optional<FormatoEtiquetaDto> formato = formulario();

        if (formato.isEmpty()) {
            return;
        }

        execute(() -> {
            try {
                byte[] pdf = etiquetaService.generarMuestra(formato.get());
                Optional<String> impresora = impresoraElegida();

                salidaPdf.enviar(pdf, EtiquetasController.CARPETA, "Prueba-de-etiquetas", impresora);

                impresora.ifPresent(i -> info("Se envió la prueba a \"" + i + "\"."));

            } catch (ValidationException ex) {
                errores.mostrar(ex.getValidationResult());
            }
        });
    }

    // ------------------------------------------------------------------
    // Lista de formatos
    // ------------------------------------------------------------------

    /** @param seleccionar id del formato a dejar seleccionado; null para no seleccionar ninguno */
    private void cargarFormatos(Long seleccionar) {

        execute(() -> {
            List<FormatoEtiquetaDto> formatos = formatoService.buscar(chkDadosDeBaja.isSelected()
                    ? FiltroEstado.TODOS : FiltroEstado.ACTIVOS);

            tblFormatos.getItems().setAll(formatos);

            formatos.stream()
                    .filter(f -> Objects.equals(f.getId(), seleccionar))
                    .findFirst()
                    .ifPresent(tblFormatos.getSelectionModel()::select);
        });

        actualizarBotones();
    }

    private void actualizarBotones() {

        FormatoEtiquetaDto elegido = tblFormatos.getSelectionModel().getSelectedItem();

        btnPredeterminado.setDisable(elegido == null || !elegido.isActivo() || elegido.isPredeterminado());
        btnBaja.setDisable(elegido == null);
        btnBaja.setText(elegido != null && !elegido.isActivo() ? "Habilitar" : "Dar de baja");
    }

    private void marcarPredeterminado() {

        FormatoEtiquetaDto elegido = tblFormatos.getSelectionModel().getSelectedItem();

        if (elegido == null) {
            return;
        }

        execute(() -> {
            formatoService.marcarPredeterminado(elegido.getId());
            cargarFormatos(elegido.getId());
        });
    }

    /** Da de baja el formato elegido, o lo vuelve a habilitar si está dado de baja. Nunca se borra. */
    private void cambiarEstado() {

        FormatoEtiquetaDto elegido = tblFormatos.getSelectionModel().getSelectedItem();

        if (elegido == null) {
            return;
        }

        if (!elegido.isActivo()) {
            execute(() -> {
                formatoService.habilitar(elegido.getId());
                cargarFormatos(elegido.getId());
            });
            return;
        }

        String aviso = elegido.isPredeterminado()
                ? " Es el predeterminado: al imprimir no vendrá ningún formato elegido hasta que marque otro." : "";

        if (!Dialogs.confirmar("Dar de baja el formato", "¿Dar de baja \"" + elegido.getNombre()
                + "\"? Ya no se podrá elegir al imprimir; se puede volver a habilitar." + aviso,
                "Dar de baja", true)) {
            return;
        }

        execute(() -> {
            formatoService.darDeBaja(elegido.getId());
            cargarFormatos(null);
            nuevo();
        });
    }

    // ------------------------------------------------------------------
    // Formulario
    // ------------------------------------------------------------------

    /** Formulario vacío para un formato nuevo, con las medidas del rollo más común. */
    private void nuevo() {

        editando = null;
        lblTituloFormulario.setText("Nuevo formato");

        cargarFormulario(FormatoEtiquetaDto.builder()
                .nombre("")
                .tipo(TipoEtiqueta.ROLLO_TERMICO)
                .ancho(new BigDecimal("50")).alto(new BigDecimal("25"))
                .filas(1).columnas(1)
                .margenSuperior(BigDecimal.ZERO).margenIzquierdo(BigDecimal.ZERO)
                .separacionHorizontal(BigDecimal.ZERO).separacionVertical(BigDecimal.ZERO)
                .build());

        habilitarFormulario(true);
    }

    private void mostrar(FormatoEtiquetaDto formato) {

        editando = formato;
        lblTituloFormulario.setText(formato.isActivo()
                ? "Editar \"" + formato.getNombre() + "\""
                : "\"" + formato.getNombre() + "\" (dado de baja: habilítelo para modificarlo)");

        cargarFormulario(formato);
        habilitarFormulario(formato.isActivo());
    }

    private void cargarFormulario(FormatoEtiquetaDto formato) {

        txtNombre.setText(formato.getNombre());
        cmbTipo.setValue(formato.getTipo());
        txtAncho.setText(texto(formato.getAncho()));
        txtAlto.setText(texto(formato.getAlto()));
        txtFilas.setText(String.valueOf(formato.getFilas()));
        txtColumnas.setText(String.valueOf(formato.getColumnas()));
        txtMargenSuperior.setText(texto(formato.getMargenSuperior()));
        txtMargenIzquierdo.setText(texto(formato.getMargenIzquierdo()));
        txtSeparacionHorizontal.setText(texto(formato.getSeparacionHorizontal()));
        txtSeparacionVertical.setText(texto(formato.getSeparacionVertical()));

        errores.limpiar();
        mostrarCamposDeHoja();
        actualizarResumen();
    }

    /** Un formato dado de baja se ve pero no se modifica. */
    private void habilitarFormulario(boolean editable) {

        boolean habilitado = puedeEditar && editable;

        for (Node control : List.<Node>of(txtNombre, cmbTipo, txtAncho, txtAlto, txtFilas, txtColumnas,
                txtMargenSuperior, txtMargenIzquierdo, txtSeparacionHorizontal, txtSeparacionVertical)) {
            control.setDisable(!habilitado);
        }

        btnGuardar.setDisable(!habilitado);
        btnCancelar.setDisable(!habilitado);
    }

    private void mostrarCamposDeHoja() {
        mostrar(boxHoja, cmbTipo.getValue() == TipoEtiqueta.HOJA_A4);
    }

    /** Etiquetas por hoja y espacio que ocupan, mientras se escriben las medidas. */
    private void actualizarResumen() {

        FormatoEtiquetaDto formato = leerSinErrores();

        lblResumen.setText(formato == null ? "" : ResumenFormato.de(formato));
    }

    /** Lee el formulario sin marcar errores; null si algún número no se puede leer. */
    private FormatoEtiquetaDto leerSinErrores() {
        try {
            return leer();
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Lee el formulario y marca los números que no se pueden leer.
     *
     * @return vacío si algún número no se pudo leer
     */
    private Optional<FormatoEtiquetaDto> formulario() {

        errores.limpiar();

        boolean valido = true;

        for (CampoNumero campo : camposNumericos()) {
            try {
                campo.leer();
            } catch (NumberFormatException e) {
                errores.mostrar(campo.nombre(), campo.entero()
                        ? "Ingrese un número entero, por ejemplo 8."
                        : "Ingrese un número en milímetros, por ejemplo 50 o 52,5.");
                valido = false;
            }
        }

        return valido ? Optional.of(leer()) : Optional.empty();
    }

    /** Un campo numérico del formulario y cómo leerlo. */
    private record CampoNumero(String nombre, TextField campo, boolean entero) {

        Object leer() {
            String texto = campo.getText() == null ? "" : campo.getText().strip();
            return entero ? NumberUtils.parseEntero(texto) : NumberUtils.parseDecimal(texto);
        }
    }

    private List<CampoNumero> camposNumericos() {

        List<CampoNumero> campos = new ArrayList<>(List.of(
                new CampoNumero("ancho", txtAncho, false),
                new CampoNumero("alto", txtAlto, false)));

        if (cmbTipo.getValue() == TipoEtiqueta.HOJA_A4) {
            campos.addAll(List.of(
                    new CampoNumero("filas", txtFilas, true),
                    new CampoNumero("columnas", txtColumnas, true),
                    new CampoNumero("margenSuperior", txtMargenSuperior, false),
                    new CampoNumero("margenIzquierdo", txtMargenIzquierdo, false),
                    new CampoNumero("separacionHorizontal", txtSeparacionHorizontal, false),
                    new CampoNumero("separacionVertical", txtSeparacionVertical, false)));
        }

        return campos;
    }

    /**
     * @throws NumberFormatException si algún número no se puede leer
     */
    private FormatoEtiquetaDto leer() {

        boolean hoja = cmbTipo.getValue() == TipoEtiqueta.HOJA_A4;

        return FormatoEtiquetaDto.builder()
                .id(editando == null ? null : editando.getId())
                .nombre(txtNombre.getText())
                .tipo(cmbTipo.getValue())
                .ancho(decimal(txtAncho))
                .alto(decimal(txtAlto))
                .filas(hoja ? NumberUtils.parseEntero(txtFilas.getText()) : 1)
                .columnas(hoja ? NumberUtils.parseEntero(txtColumnas.getText()) : 1)
                .margenSuperior(hoja ? decimalOCero(txtMargenSuperior) : BigDecimal.ZERO)
                .margenIzquierdo(hoja ? decimalOCero(txtMargenIzquierdo) : BigDecimal.ZERO)
                .separacionHorizontal(hoja ? decimalOCero(txtSeparacionHorizontal) : BigDecimal.ZERO)
                .separacionVertical(hoja ? decimalOCero(txtSeparacionVertical) : BigDecimal.ZERO)
                .build();
    }

    private static BigDecimal decimal(TextField campo) {
        return NumberUtils.parseDecimal(campo.getText());
    }

    /** Márgenes y separaciones vacíos valen 0. */
    private static BigDecimal decimalOCero(TextField campo) {
        BigDecimal valor = decimal(campo);
        return valor == null ? BigDecimal.ZERO : valor;
    }

    private void guardar() {

        Optional<FormatoEtiquetaDto> formato = formulario();

        if (formato.isEmpty()) {
            return;
        }

        execute(() -> {
            try {
                FormatoEtiquetaDto guardado = editando == null
                        ? formatoService.save(formato.get())
                        : formatoService.update(formato.get());

                cargarFormatos(guardado.getId());
                success("Formato \"" + guardado.getNombre() + "\" guardado.");

            } catch (ValidationException ex) {
                errores.mostrar(ex.getValidationResult());
            }
        });
    }

    /** Abre en el visor etiquetas de ejemplo con las medidas del formulario, aunque no esté guardado. */
    private void verMuestra() {

        Optional<FormatoEtiquetaDto> formato = formulario();

        if (formato.isEmpty()) {
            return;
        }

        execute(() -> {
            try {
                salidaPdf.abrir(etiquetaService.generarMuestra(formato.get()), EtiquetasController.CARPETA,
                        "Muestra-de-etiquetas");
            } catch (ValidationException ex) {
                errores.mostrar(ex.getValidationResult());
            }
        });
    }

    // ------------------------------------------------------------------
    // Auxiliares
    // ------------------------------------------------------------------

    private static <T> void columna(TableColumn<T, String> columna, Function<T, String> valor) {
        columna.setCellValueFactory(c -> new SimpleStringProperty(valor.apply(c.getValue())));
    }

    /** "52,5" para editar (sin ceros de más). */
    private static String texto(BigDecimal valor) {
        return valor == null ? "" : valor.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    private static void mostrar(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }
}
