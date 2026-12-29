package org.gestionComercio.controller.etiqueta;

import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.VBox;
import org.gestionComercio.dto.categoria.CategoriaDto;
import org.gestionComercio.dto.etiqueta.FormatoEtiquetaDto;
import org.gestionComercio.dto.etiqueta.PropuestaEtiquetas;
import org.gestionComercio.dto.marca.MarcaDto;
import org.gestionComercio.dto.producto.ProductoDto;
import org.gestionComercio.dto.proveedor.ProveedorDto;
import org.gestionComercio.enums.CodigoFaltante;
import org.gestionComercio.enums.TipoEtiqueta;
import org.gestionComercio.impresion.ImpresoraLocal;
import org.gestionComercio.impresion.ImpresoraPdf;
import org.gestionComercio.impresion.SalidaPdf;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.navigation.Navigator;
import org.gestionComercio.service.CategoriaService;
import org.gestionComercio.service.EtiquetaService;
import org.gestionComercio.service.FormatoEtiquetaService;
import org.gestionComercio.service.ListaPrecioService;
import org.gestionComercio.service.MarcaService;
import org.gestionComercio.service.ProveedorService;
import org.gestionComercio.support.JavaFxPrueba;
import org.gestionComercio.support.JavaFxPrueba.Vista;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.gestionComercio.support.JavaFxPrueba.enFx;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Carga la pantalla de etiquetas con servicios simulados. */
class EtiquetasControllerTest {

    private EtiquetaService etiquetaService;
    private FormatoEtiquetaService formatoService;
    private ImpresoraLocal impresoraLocal;
    private Navigator navigator;

    private final FormatoEtiquetaDto rollo = FormatoEtiquetaDto.builder().id(1L).nombre("Rollo 40 x 30")
            .tipo(TipoEtiqueta.ROLLO_TERMICO).ancho(new BigDecimal("40")).alto(new BigDecimal("30"))
            .filas(1).columnas(1).build();

    private final FormatoEtiquetaDto predeterminado = FormatoEtiquetaDto.builder().id(2L).nombre("Rollo 50 x 25")
            .tipo(TipoEtiqueta.ROLLO_TERMICO).ancho(new BigDecimal("50")).alto(new BigDecimal("25"))
            .filas(1).columnas(1).predeterminado(true).build();

    private final FormatoEtiquetaDto hoja = FormatoEtiquetaDto.builder().id(3L).nombre("A4 24")
            .tipo(TipoEtiqueta.HOJA_A4).ancho(new BigDecimal("70")).alto(new BigDecimal("37"))
            .filas(8).columnas(3).build();

    private final ProductoDto conCodigo = ProductoDto.builder().id(10L).codigo("P10").nombre("Yerba")
            .codigoBarras("7790895000782").precioVenta(new BigDecimal("3450.50")).build();

    private final ProductoDto sinCodigo = ProductoDto.builder().id(11L).codigo("P11").nombre("Galletitas")
            .precioVenta(new BigDecimal("899")).build();

    @BeforeAll
    static void iniciarJavaFx() {
        JavaFxPrueba.iniciar();
    }

    @BeforeEach
    void setUp() {
        etiquetaService = mock(EtiquetaService.class);
        formatoService = mock(FormatoEtiquetaService.class);
        impresoraLocal = mock(ImpresoraLocal.class);
        navigator = mock(Navigator.class);

        when(formatoService.findAll()).thenReturn(List.of(rollo, predeterminado, hoja));
        when(etiquetaService.buscarProductos(any(), any(), any(), any())).thenReturn(List.of(conCodigo, sinCodigo));
        when(impresoraLocal.leerEtiquetas()).thenReturn(Optional.empty());
        when(navigator.puedeAcceder(AppView.ETIQUETAS_CONFIG)).thenReturn(true);
    }

    private Vista<EtiquetasController> cargar() throws Exception {

        CategoriaService categorias = mock(CategoriaService.class);
        when(categorias.findParaSeleccion()).thenReturn(List.of(CategoriaDto.builder().id(1L).nombre("Almacén").build()));
        MarcaService marcas = mock(MarcaService.class);
        when(marcas.findParaSeleccion()).thenReturn(List.of(MarcaDto.builder().id(1L).nombre("Marca").build()));
        ProveedorService proveedores = mock(ProveedorService.class);
        when(proveedores.findParaSeleccion())
                .thenReturn(List.of(ProveedorDto.builder().id(1L).razonSocial("Proveedor SA").build()));

        return JavaFxPrueba.cargar(AppView.ETIQUETAS.getFxml(), tipo -> new EtiquetasController(etiquetaService,
                formatoService, mock(ListaPrecioService.class), categorias, marcas, proveedores, impresoraLocal, mock(ImpresoraPdf.class),
                mock(SalidaPdf.class), navigator));
    }

    private static String texto(Vista<?> vista, String fxId) throws Exception {
        Label label = vista.nodo(fxId);
        return enFx(label::getText);
    }

    private static boolean enlaceVisible(Vista<?> vista) throws Exception {
        Hyperlink enlace = vista.nodo("lnkConfigurar");
        return enFx(enlace::isVisible);
    }

    @Test
    @DisplayName("viene elegido el formato predeterminado; la posición inicial sólo se ofrece en hoja A4")
    void formatoPredeterminadoYPosicion() throws Exception {
        Vista<EtiquetasController> vista = cargar();
        ComboBox<FormatoEtiquetaDto> formato = vista.nodo("cmbFormato");
        VBox posicion = vista.nodo("boxPosicion");
        Spinner<Integer> spinner = vista.nodo("spnPosicion");

        assertThat(enFx(formato::getValue)).isSameAs(predeterminado);
        assertThat(enFx(posicion::isVisible)).isFalse();
        assertThat(enFx(() -> ((Label) vista.nodo("lblFormato")).getText())).contains("50 x 25 mm");

        enFx(() -> formato.setValue(hoja));

        assertThat(enFx(posicion::isVisible)).isTrue();
        enFx(() -> spinner.getValueFactory().setValue(99));
        assertThat(enFx(spinner::getValue)).isEqualTo(24);
    }

    @Test
    @DisplayName("agrega los productos elegidos con la cantidad indicada y muestra el total y el código que se imprime")
    void agregarProductos() throws Exception {
        Vista<EtiquetasController> vista = cargar();
        TableView<ProductoDto> productos = vista.nodo("tblProductos");
        TableView<PedidoEtiquetas.Renglon> pedido = vista.nodo("tblPedido");
        Spinner<Integer> cantidad = vista.nodo("spnCantidadAgregar");
        Button imprimir = vista.nodo("btnImprimir");
        TableColumn<PedidoEtiquetas.Renglon, String> codigo = vista.nodo("colPedCodigo");

        assertThat(enFx(() -> productos.getItems().size())).isEqualTo(2);
        assertThat(enFx(imprimir::isDisabled)).isTrue();

        enFx(() -> {
            productos.getSelectionModel().selectAll();
            cantidad.getEditor().setText("3");
            ((Button) vista.nodo("btnAgregar")).fire();
        });

        assertThat(enFx(() -> pedido.getItems().size())).isEqualTo(2);
        assertThat(enFx(() -> ((Label) vista.nodo("lblTotal")).getText())).isEqualTo("2 productos, 6 etiquetas");
        assertThat(enFx(imprimir::isDisabled)).isFalse();

        assertThat(enFx(() -> codigo.getCellObservableValue(0).getValue())).isEqualTo("7790895000782 (EAN-13)");
        assertThat(enFx(() -> codigo.getCellObservableValue(1).getValue())).contains("se le asignará un EAN-13");

        enFx(() -> ((ComboBox<CodigoFaltante>) vista.nodo("cmbCodigoFaltante"))
                .setValue(CodigoFaltante.USAR_CODIGO_INTERNO));
        assertThat(enFx(() -> codigo.getCellObservableValue(1).getValue())).isEqualTo("P11 (Code 128)");

        // Volver a agregar suma a la cantidad.
        enFx(() -> {
            productos.getSelectionModel().clearAndSelect(0);
            cantidad.getEditor().setText("2");
            ((Button) vista.nodo("btnAgregar")).fire();
        });
        assertThat(enFx(() -> ((Label) vista.nodo("lblTotal")).getText())).isEqualTo("2 productos, 8 etiquetas");
    }

    @Test
    @DisplayName("abierta desde una compra, carga la lista propuesta para revisarla, sin imprimir")
    void listaDesdeUnaCompra() throws Exception {
        when(etiquetaService.proponerDeCompra(7L)).thenReturn(new PropuestaEtiquetas("Compra N° 7 de Proveedor SA",
                List.of(new PropuestaEtiquetas.Item(conCodigo, 12), new PropuestaEtiquetas.Item(sinCodigo, 1)),
                List.of()));

        Vista<EtiquetasController> vista = cargar();
        VBox origen = vista.nodo("boxOrigen");
        TableView<PedidoEtiquetas.Renglon> pedido = vista.nodo("tblPedido");

        assertThat(enFx(origen::isVisible)).isFalse();

        enFx(() -> vista.controlador().setData(new OrigenEtiquetas.Compra(7L)));

        assertThat(enFx(origen::isVisible)).isTrue();
        assertThat(texto(vista, "lblOrigen")).contains("Compra N° 7 de Proveedor SA").contains("Revise");
        assertThat(enFx(() -> pedido.getItems().stream().map(PedidoEtiquetas.Renglon::cantidad).toList()))
                .containsExactly(12, 1);
        assertThat(texto(vista, "lblTotal")).isEqualTo("2 productos, 13 etiquetas");
        verify(etiquetaService, never()).generar(any());
    }

    @Test
    @DisplayName("abierta desde una actualización de precios, carga los productos que cambiaron")
    void listaDesdeUnaActualizacion() throws Exception {
        when(etiquetaService.proponerDeActualizacion(3L)).thenReturn(new PropuestaEtiquetas(
                "Actualización de precios del 16/12/2026", List.of(new PropuestaEtiquetas.Item(conCodigo, 1)),
                List.of()));

        Vista<EtiquetasController> vista = cargar();
        enFx(() -> vista.controlador().setData(new OrigenEtiquetas.ActualizacionPrecios(3L)));

        assertThat(texto(vista, "lblTotal")).isEqualTo("1 producto, 1 etiqueta");
        assertThat(texto(vista, "lblOrigen")).contains("Actualización de precios del 16/12/2026");
    }

    @Test
    @DisplayName("informa la impresora de esta PC o que se abrirá el PDF")
    void impresora() throws Exception {
        assertThat(texto(cargar(), "lblImpresora")).contains("se abre el PDF");

        when(impresoraLocal.leerEtiquetas()).thenReturn(Optional.of("Zebra GK420"));
        assertThat(texto(cargar(), "lblImpresora")).contains("\"Zebra GK420\"");
    }

    @Test
    @DisplayName("el enlace a la configuración se muestra sólo a quien puede abrirla")
    void enlaceAConfiguracion() throws Exception {
        assertThat(enlaceVisible(cargar())).isTrue();

        when(navigator.puedeAcceder(AppView.ETIQUETAS_CONFIG)).thenReturn(false);
        assertThat(enlaceVisible(cargar())).isFalse();
    }
}
