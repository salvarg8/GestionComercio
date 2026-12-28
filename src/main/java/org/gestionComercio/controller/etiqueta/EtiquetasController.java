package org.gestionComercio.controller.etiqueta;

import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;
import org.gestionComercio.controller.base.AbstractController;
import org.gestionComercio.dto.etiqueta.EtiquetasGeneradas;
import org.gestionComercio.dto.etiqueta.FormatoEtiquetaDto;
import org.gestionComercio.dto.etiqueta.PropuestaEtiquetas;
import org.gestionComercio.dto.etiqueta.SolicitudEtiquetas;
import org.gestionComercio.dto.listaprecio.OpcionListaPrecio;
import org.gestionComercio.dto.producto.ProductoDto;
import org.gestionComercio.enums.CodigoFaltante;
import org.gestionComercio.etiqueta.CodigoBarras;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.impresion.ImpresoraLocal;
import org.gestionComercio.impresion.ImpresoraPdf;
import org.gestionComercio.impresion.SalidaPdf;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.navigation.DataReceiver;
import org.gestionComercio.navigation.Navigator;
import org.gestionComercio.precio.PreciosLista;
import org.gestionComercio.service.CategoriaService;
import org.gestionComercio.service.EtiquetaService;
import org.gestionComercio.service.FormatoEtiquetaService;
import org.gestionComercio.service.ListaPrecioService;
import org.gestionComercio.service.MarcaService;
import org.gestionComercio.service.ProveedorService;
import org.gestionComercio.util.CurrencyUtils;
import org.gestionComercio.util.dialog.Dialogs;
import org.gestionComercio.view.component.TareaEnSegundoPlano;
import org.gestionComercio.view.component.table.ActionTableCell;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Controller;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * Etiquetas de productos: se buscan los productos (por texto, categoría,
 * marca o proveedor), se agregan a la lista con la cantidad de etiquetas de
 * cada uno, y se imprimen con el formato elegido (viene elegido el
 * predeterminado). Se imprimen en la impresora de etiquetas de esta PC; si no
 * hay una elegida, se abre el PDF para imprimirlo o guardarlo.
 *
 * <p>Abierta con un {@link OrigenEtiquetas}, la lista viene cargada con lo
 * que entró en una compra o con los productos que cambiaron de precio, para
 * revisarla y corregirla; antes de mandarla a la impresora se pide
 * confirmación.
 */
@Controller
@RequiredArgsConstructor
@Scope("prototype")
public class EtiquetasController extends AbstractController implements DataReceiver<OrigenEtiquetas> {

    /** Subcarpeta de la carpeta temporal donde quedan los PDF que se abren en el visor. */
    static final String CARPETA = "etiquetas";

    /** Una opción de los combos de filtro; id null = sin filtro. */
    private record Opcion(Long id, String texto) {

        @Override
        public String toString() {
            return texto;
        }
    }

    /** Lo que se generó y, si se mandó a la impresora y falló, el error. */
    private record Resultado(EtiquetasGeneradas etiquetas, Optional<String> impresora,
                             BusinessException errorImpresion) {
    }

    private final EtiquetaService etiquetaService;
    private final FormatoEtiquetaService formatoService;
    private final ListaPrecioService listaPrecioService;
    private final CategoriaService categoriaService;
    private final MarcaService marcaService;
    private final ProveedorService proveedorService;
    private final ImpresoraLocal impresoraLocal;
    private final ImpresoraPdf impresoraPdf;
    private final SalidaPdf salidaPdf;
    private final Navigator navigator;

    @FXML
    private TextField txtBuscar;

    @FXML
    private ComboBox<Opcion> cmbCategoria;

    @FXML
    private ComboBox<Opcion> cmbMarca;

    @FXML
    private ComboBox<Opcion> cmbProveedor;

    @FXML
    private Button btnBuscar;

    @FXML
    private TableView<ProductoDto> tblProductos;

    @FXML
    private Label lblSinProductos;

    @FXML
    private TableColumn<ProductoDto, String> colCodigo;

    @FXML
    private TableColumn<ProductoDto, String> colProducto;

    @FXML
    private TableColumn<ProductoDto, String> colCategoria;

    @FXML
    private TableColumn<ProductoDto, String> colCodigoBarras;

    @FXML
    private TableColumn<ProductoDto, String> colPrecio;

    @FXML
    private Label lblResultados;

    @FXML
    private Spinner<Integer> spnCantidadAgregar;

    @FXML
    private Button btnAgregar;

    /** Oculto si no hay listas de precios. */
    @FXML
    private HBox boxListaPrecio;

    @FXML
    private ComboBox<OpcionListaPrecio> cmbListaPrecio;

    @FXML
    private VBox boxOrigen;

    @FXML
    private Label lblOrigen;

    @FXML
    private TableView<PedidoEtiquetas.Renglon> tblPedido;

    @FXML
    private TableColumn<PedidoEtiquetas.Renglon, String> colPedProducto;

    @FXML
    private TableColumn<PedidoEtiquetas.Renglon, String> colPedCodigo;

    @FXML
    private TableColumn<PedidoEtiquetas.Renglon, String> colPedPrecio;

    @FXML
    private TableColumn<PedidoEtiquetas.Renglon, Void> colPedCantidad;

    @FXML
    private TableColumn<PedidoEtiquetas.Renglon, Void> colPedQuitar;

    @FXML
    private Label lblTotal;

    @FXML
    private Button btnVaciar;

    @FXML
    private ComboBox<FormatoEtiquetaDto> cmbFormato;

    @FXML
    private Label lblFormato;

    @FXML
    private ComboBox<CodigoFaltante> cmbCodigoFaltante;

    @FXML
    private Label lblCodigoFaltante;

    @FXML
    private VBox boxPosicion;

    @FXML
    private Spinner<Integer> spnPosicion;

    @FXML
    private Label lblImpresora;

    @FXML
    private Hyperlink lnkConfigurar;

    @FXML
    private Button btnVistaPrevia;

    @FXML
    private Button btnImprimir;

    private final PedidoEtiquetas pedido = new PedidoEtiquetas();

    /** De dónde salió la lista (compra o actualización de precios); null si se armó a mano. */
    private String origen;

    /** Los precios que se imprimen: los de la lista elegida o el de venta. */
    private PreciosLista precios = PreciosLista.SIN_LISTA;

    @Override
    protected void initializeComponents() {

        tblProductos.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        tblPedido.setItems(pedido.renglones());

        SpinnerEntero.configurar(spnCantidadAgregar, 1, SolicitudEtiquetas.COPIAS_MAX, 1);
        SpinnerEntero.configurar(spnPosicion, 1, 1, 1);

        cmbCodigoFaltante.getItems().setAll(CodigoFaltante.values());
        cmbCodigoFaltante.setValue(CodigoFaltante.GENERAR_EAN13);

        configurarTablas();
        configurarFormatos();
        configurarListas();
        cargarFiltros();
        mostrarImpresora();

        boolean puedeConfigurar = navigator.puedeAcceder(AppView.ETIQUETAS_CONFIG);
        lnkConfigurar.setVisible(puedeConfigurar);
        lnkConfigurar.setManaged(puedeConfigurar);

        actualizarPedido();
        mostrarCodigoFaltante();
        mostrarOrigen();
        buscar();
    }

    /**
     * Carga la lista con lo propuesto para la compra o la actualización de
     * precios. No imprime nada: la lista queda para revisarla.
     */
    @Override
    public void setData(OrigenEtiquetas data) {

        execute(() -> {

            PropuestaEtiquetas propuesta = switch (data) {
                case OrigenEtiquetas.Compra c -> etiquetaService.proponerDeCompra(c.compraId());
                case OrigenEtiquetas.ActualizacionPrecios a ->
                        etiquetaService.proponerDeActualizacion(a.actualizacionId());
            };

            pedido.vaciar();
            propuesta.items().forEach(item -> pedido.agregar(item.producto(), item.cantidad()));
            origen = propuesta.origen();
            mostrarOrigen();

            if (!propuesta.omitidos().isEmpty()) {
                // Después de mostrar la pantalla, para que el aviso quede sobre ella.
                Platform.runLater(() -> Dialogs.lista(Dialogs.Tipo.ADVERTENCIA, "Productos no incluidos",
                        "Estos productos no se agregaron a la lista:", propuesta.omitidos()));
            }
        });
    }

    private void mostrarOrigen() {

        mostrar(boxOrigen, origen != null);

        if (origen != null) {
            lblOrigen.setText("Lista cargada desde: " + origen + ". Revise los productos y las cantidades, "
                    + "y corríjalos si hace falta: no se imprime nada hasta que presione Imprimir. "
                    + "Los productos que se venden por kilo, litro o metro llevan una sola etiqueta.");
        }
    }

    @Override
    protected void initializeEvents() {

        btnBuscar.setOnAction(e -> buscar());
        txtBuscar.setOnAction(e -> buscar());
        for (ComboBox<Opcion> filtro : List.of(cmbCategoria, cmbMarca, cmbProveedor)) {
            filtro.setOnAction(e -> buscar());
        }

        btnAgregar.setOnAction(e -> agregarSeleccionados());

        tblProductos.setRowFactory(tabla -> {
            TableRow<ProductoDto> fila = new TableRow<>();
            fila.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !fila.isEmpty()) {
                    agregarSeleccionados();
                }
            });
            return fila;
        });

        tblProductos.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                agregarSeleccionados();
            }
        });

        tblProductos.getSelectionModel().getSelectedItems().addListener(
                (ListChangeListener<ProductoDto>) c ->
                        btnAgregar.setDisable(tblProductos.getSelectionModel().isEmpty()));
        btnAgregar.setDisable(true);

        pedido.renglones().addListener((ListChangeListener<PedidoEtiquetas.Renglon>) c ->
                actualizarPedido());

        btnVaciar.setOnAction(e -> {
            if (confirm("Vaciar la lista", "¿Quitar todos los productos de la lista?")) {
                pedido.vaciar();
                origen = null;
                mostrarOrigen();
            }
        });

        cmbFormato.valueProperty().addListener((obs, o, n) -> mostrarFormato());
        cmbListaPrecio.valueProperty().addListener((obs, anterior, elegida) -> cambiarLista(elegida));
        cmbCodigoFaltante.valueProperty().addListener((obs, o, n) -> {
            mostrarCodigoFaltante();
            tblPedido.refresh();
        });

        lnkConfigurar.setOnAction(e -> navigator.navigate(AppView.ETIQUETAS_CONFIG));

        btnVistaPrevia.setOnAction(e -> generar(false));
        btnImprimir.setOnAction(e -> generar(true));
    }

    // ------------------------------------------------------------------
    // Búsqueda de productos
    // ------------------------------------------------------------------

    private void cargarFiltros() {

        execute(() -> {
            cmbCategoria.getItems().setAll(opciones("Todas las categorías", categoriaService.findParaSeleccion()
                    .stream().map(c -> new Opcion(c.getId(), c.getNombre())).toList()));
            cmbMarca.getItems().setAll(opciones("Todas las marcas", marcaService.findParaSeleccion()
                    .stream().map(m -> new Opcion(m.getId(), m.getNombre())).toList()));
            cmbProveedor.getItems().setAll(opciones("Todos los proveedores", proveedorService.findParaSeleccion()
                    .stream().map(p -> new Opcion(p.getId(), p.getRazonSocial())).toList()));
        });

        for (ComboBox<Opcion> combo : List.of(cmbCategoria, cmbMarca, cmbProveedor)) {
            if (!combo.getItems().isEmpty()) {
                combo.setValue(combo.getItems().get(0));
            }
        }
    }

    private static List<Opcion> opciones(String todas, List<Opcion> lista) {
        List<Opcion> opciones = new ArrayList<>();
        opciones.add(new Opcion(null, todas));
        opciones.addAll(lista);
        return opciones;
    }

    private void buscar() {

        execute(() -> {
            List<ProductoDto> productos = etiquetaService.buscarProductos(txtBuscar.getText(),
                    id(cmbCategoria), id(cmbMarca), id(cmbProveedor));

            tblProductos.getItems().setAll(productos);
            lblSinProductos.setText("Ningún producto activo coincide con la búsqueda.");
            lblResultados.setText(productos.size() == 1 ? "1 producto" : productos.size() + " productos");
        });
    }

    private static Long id(ComboBox<Opcion> combo) {
        return combo.getValue() == null ? null : combo.getValue().id();
    }

    private void agregarSeleccionados() {

        List<ProductoDto> elegidos = List.copyOf(tblProductos.getSelectionModel().getSelectedItems());

        if (elegidos.isEmpty()) {
            return;
        }

        SpinnerEntero.confirmar(spnCantidadAgregar);
        int cantidad = spnCantidadAgregar.getValue();

        elegidos.forEach(producto -> pedido.agregar(producto, cantidad));
    }

    // ------------------------------------------------------------------
    // Tablas
    // ------------------------------------------------------------------

    private void configurarTablas() {

        columna(colCodigo, ProductoDto::getCodigo);
        columna(colProducto, ProductoDto::getNombre);
        columna(colCategoria, ProductoDto::getCategoriaNombre);
        columna(colCodigoBarras, p -> p.getCodigoBarras() == null ? "—" : p.getCodigoBarras());
        columna(colPrecio, p -> CurrencyUtils.format(precios.precio(p.getId(), p.getPrecioVenta())));

        columna(colPedProducto, r -> r.producto().getNombre());
        columna(colPedCodigo, this::codigoQueSeImprime);
        columna(colPedPrecio, r -> CurrencyUtils.format(
                precios.precio(r.producto().getId(), r.producto().getPrecioVenta())));

        colPedCantidad.setCellFactory(columna -> new CantidadCell());
        colPedQuitar.setCellFactory(columna -> new ActionTableCell<>(null, pedido::quitar));
    }

    private static <T> void columna(TableColumn<T, String> columna, Function<T, String> valor) {
        columna.setCellValueFactory(c -> new SimpleStringProperty(valor.apply(c.getValue())));
    }

    /** El código que va a llevar la etiqueta, según el producto y la opción para los que no tienen. */
    private String codigoQueSeImprime(PedidoEtiquetas.Renglon renglon) {

        ProductoDto producto = renglon.producto();

        if (renglon.tieneCodigoBarras()) {
            return CodigoBarras.de(producto.getCodigoBarras())
                    .map(c -> c.getTexto() + " (" + c.getSimbologia() + ")")
                    .orElse(producto.getCodigoBarras() + " (no se puede imprimir)");
        }

        if (cmbCodigoFaltante.getValue() == CodigoFaltante.USAR_CODIGO_INTERNO) {
            return CodigoBarras.de(producto.getCodigo())
                    .map(c -> c.getTexto() + " (" + c.getSimbologia() + ")")
                    .orElse(producto.getCodigo() + " (no se puede imprimir)");
        }

        return "Sin código: se le asignará un EAN-13";
    }

    /** Cantidad de etiquetas del renglón, editable con un spinner. */
    private final class CantidadCell extends TableCell<PedidoEtiquetas.Renglon, Void> {

        private final Spinner<Integer> spinner = new Spinner<>();

        /** Evita que cargar el valor del renglón en el spinner lo vuelva a escribir en el renglón. */
        private boolean cargando;

        private CantidadCell() {

            SpinnerEntero.configurar(spinner, 1, SolicitudEtiquetas.COPIAS_MAX, 1);
            spinner.setMaxWidth(Double.MAX_VALUE);

            spinner.valueProperty().addListener((obs, anterior, valor) -> {
                PedidoEtiquetas.Renglon renglon = getTableRow() == null ? null : getTableRow().getItem();
                if (!cargando && renglon != null && valor != null) {
                    renglon.cambiarCantidad(valor);
                }
            });
        }

        @Override
        protected void updateItem(Void item, boolean empty) {

            super.updateItem(item, empty);

            PedidoEtiquetas.Renglon renglon = getTableRow() == null ? null : getTableRow().getItem();

            if (empty || renglon == null) {
                setGraphic(null);
                return;
            }

            cargando = true;
            spinner.getValueFactory().setValue(renglon.cantidad());
            cargando = false;

            setGraphic(spinner);
        }
    }

    private void actualizarPedido() {

        int total = pedido.total();

        lblTotal.setText(pedido.estaVacio() ? ""
                : pedido.renglones().size() + (pedido.renglones().size() == 1 ? " producto, " : " productos, ")
                + total + (total == 1 ? " etiqueta" : " etiquetas"));

        boolean sinNada = pedido.estaVacio();
        btnVaciar.setDisable(sinNada);
        btnVistaPrevia.setDisable(sinNada);
        btnImprimir.setDisable(sinNada);
    }

    // ------------------------------------------------------------------
    // Formato, código faltante e impresora
    // ------------------------------------------------------------------

    private void configurarListas() {

        OpcionListaPrecio precioDeVenta = new OpcionListaPrecio(null, "Precio de venta");

        cmbListaPrecio.getItems().setAll(precioDeVenta);
        cmbListaPrecio.setValue(precioDeVenta);
        execute(() -> cmbListaPrecio.getItems().addAll(listaPrecioService.opciones()));

        mostrar(boxListaPrecio, cmbListaPrecio.getItems().size() > 1);
    }

    /** Muestra en las dos tablas el precio que se va a imprimir. */
    private void cambiarLista(OpcionListaPrecio elegida) {

        execute(() -> {
            precios = listaPrecioService.precios(elegida.id());
            colPrecio.setText(elegida.nombre());
            colPedPrecio.setText(elegida.nombre());
            tblProductos.refresh();
            tblPedido.refresh();
        });
    }

    private void configurarFormatos() {

        cmbFormato.setCellFactory(lista -> new FormatoCell());
        cmbFormato.setButtonCell(new FormatoCell());

        execute(() -> {
            List<FormatoEtiquetaDto> formatos = formatoService.findAll();
            cmbFormato.getItems().setAll(formatos);

            formatos.stream()
                    .filter(FormatoEtiquetaDto::isPredeterminado)
                    .findFirst()
                    .or(() -> formatos.stream().findFirst())
                    .ifPresent(cmbFormato::setValue);
        });

        mostrarFormato();
    }

    private static final class FormatoCell extends ListCell<FormatoEtiquetaDto> {

        @Override
        protected void updateItem(FormatoEtiquetaDto formato, boolean empty) {
            super.updateItem(formato, empty);
            setText(empty || formato == null ? null
                    : formato.getNombre() + (formato.isPredeterminado() ? " (predeterminado)" : ""));
        }
    }

    private void mostrarFormato() {

        FormatoEtiquetaDto formato = cmbFormato.getValue();

        if (formato == null) {
            lblFormato.setText(cmbFormato.getItems().isEmpty()
                    ? "No hay formatos de etiqueta activos. Créelos en Configuración > Etiquetas." : "");
            mostrar(boxPosicion, false);
            return;
        }

        lblFormato.setText(formato.getTipo().getDescripcion() + ": " + formato.getMedidas() + ".");

        boolean hoja = !formato.esTermico();
        mostrar(boxPosicion, hoja);

        if (hoja) {
            SpinnerEntero.cambiarRango(spnPosicion, 1, formato.etiquetasPorPagina());
        }
    }

    private void mostrarCodigoFaltante() {

        lblCodigoFaltante.setText(cmbCodigoFaltante.getValue() == CodigoFaltante.USAR_CODIGO_INTERNO
                ? "No modifica el producto. El código ocupa más ancho cuanto más largo es y no admite acentos ni ñ."
                : "El código queda guardado en el producto y el punto de venta lo reconoce al escanearlo. "
                + "Nunca se reemplaza un código existente.");
    }

    private void mostrarImpresora() {

        lblImpresora.setText(impresoraLocal.leerEtiquetas()
                .map(impresora -> "Se imprime en \"" + impresora + "\".")
                .orElse("No hay impresora de etiquetas elegida en esta PC: al imprimir se abre el PDF para "
                        + "imprimirlo o guardarlo."));
    }

    // ------------------------------------------------------------------
    // Generación e impresión
    // ------------------------------------------------------------------

    /**
     * @param imprimir true para mandarlas a la impresora de esta PC (o abrir el
     *                 PDF si no hay); false para abrir la vista previa
     */
    private void generar(boolean imprimir) {

        if (pedido.estaVacio()) {
            warning("Agregue al menos un producto a la lista.");
            return;
        }

        FormatoEtiquetaDto formato = cmbFormato.getValue();

        if (formato == null) {
            warning("Elija el formato de las etiquetas.");
            return;
        }

        CodigoFaltante codigoFaltante = cmbCodigoFaltante.getValue();
        long sinCodigo = pedido.sinCodigoBarras();

        if (codigoFaltante == CodigoFaltante.GENERAR_EAN13 && sinCodigo > 0
                && !confirm("Asignar códigos de barras", (sinCodigo == 1
                ? "Un producto de la lista no tiene código de barras."
                : sinCodigo + " productos de la lista no tienen código de barras.")
                + " Se les asignará un código EAN-13 interno, que queda guardado en el producto aunque después "
                + "no imprima las etiquetas.\n\n¿Desea continuar?")) {
            return;
        }

        SpinnerEntero.confirmar(spnPosicion);

        SolicitudEtiquetas solicitud = new SolicitudEtiquetas(formato.getId(), pedido.items(), codigoFaltante,
                formato.esTermico() ? 1 : spnPosicion.getValue(), cmbListaPrecio.getValue().id());

        Optional<String> impresora = imprimir ? impresoraLocal.leerEtiquetas() : Optional.empty();

        // La lista armada desde una compra o una actualización se carga sola: se confirma antes de imprimirla.
        if (origen != null && impresora.isPresent()
                && !Dialogs.confirmar("Imprimir etiquetas", "Se van a imprimir " + cantidad(pedido.total())
                + (pedido.renglones().size() == 1 ? " de 1 producto" : " de " + pedido.renglones().size()
                + " productos") + " en \"" + impresora.get() + "\".\n\n¿Desea imprimirlas?",
                "Imprimir", false)) {
            return;
        }

        TareaEnSegundoPlano.ejecutar(
                imprimir && impresora.isPresent() ? "Generando e imprimiendo las etiquetas…" : "Generando las etiquetas…",
                () -> {
                    EtiquetasGeneradas generadas = etiquetaService.generar(solicitud);
                    BusinessException error = null;

                    if (impresora.isPresent()) {
                        try {
                            impresoraPdf.imprimir(generadas.pdf(), impresora.get(), "Etiquetas");
                        } catch (BusinessException e) {
                            error = e;
                        }
                    }

                    return new Resultado(generadas, impresora, error);
                },
                this::terminar);
    }

    private void terminar(Resultado resultado) {

        EtiquetasGeneradas generadas = resultado.etiquetas();

        // Los códigos ya quedaron guardados, aunque después falle la impresión.
        generadas.codigosAsignados().forEach(c -> pedido.codigoAsignado(c.productoId(), c.codigo()));
        tblPedido.refresh();
        if (!generadas.codigosAsignados().isEmpty()) {
            buscar();
        }

        if (resultado.errorImpresion() != null) {
            Dialogs.advertencia("No se pudo imprimir", resultado.errorImpresion().getMessage()
                    + "\n\nPuede usar Vista previa para abrir el PDF e imprimirlo desde el visor.");
            return;
        }

        if (resultado.impresora().isEmpty()) {
            execute(() -> salidaPdf.abrir(generadas.pdf(), CARPETA, "Etiquetas"));
        }

        List<String> asignados = generadas.codigosAsignados().stream()
                .map(c -> c.producto() + ": " + c.codigo())
                .toList();

        String mensaje = resultado.impresora()
                .map(i -> "Se enviaron " + cantidad(generadas.cantidad()) + " a \"" + i + "\".")
                .orElse(null);

        if (!asignados.isEmpty()) {
            Dialogs.lista(Dialogs.Tipo.EXITO, "Códigos de barras asignados",
                    (mensaje == null ? "" : mensaje + " ") + "Se asignó un código EAN-13 interno a "
                            + (asignados.size() == 1 ? "este producto:" : "estos productos:"),
                    asignados);
        } else if (mensaje != null) {
            success(mensaje);
        }
    }

    private static String cantidad(int etiquetas) {
        return etiquetas == 1 ? "1 etiqueta" : etiquetas + " etiquetas";
    }

    private static void mostrar(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }
}
