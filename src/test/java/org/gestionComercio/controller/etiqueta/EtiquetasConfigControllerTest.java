package org.gestionComercio.controller.etiqueta;

import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import org.gestionComercio.dto.etiqueta.FormatoEtiquetaDto;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.FiltroEstado;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.TipoEtiqueta;
import org.gestionComercio.impresion.ImpresoraLocal;
import org.gestionComercio.impresion.ImpresoraPdf;
import org.gestionComercio.impresion.SalidaPdf;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.EtiquetaService;
import org.gestionComercio.service.FormatoEtiquetaService;
import org.gestionComercio.support.JavaFxPrueba;
import org.gestionComercio.support.JavaFxPrueba.Vista;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.gestionComercio.support.JavaFxPrueba.enFx;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Carga la configuración de etiquetas con servicios simulados. */
class EtiquetasConfigControllerTest {

    private FormatoEtiquetaService formatoService;
    private SesionUsuario sesion;

    private final FormatoEtiquetaDto rollo = FormatoEtiquetaDto.builder().id(1L).nombre("Rollo 50 x 25 mm")
            .tipo(TipoEtiqueta.ROLLO_TERMICO).ancho(new BigDecimal("50")).alto(new BigDecimal("25"))
            .filas(1).columnas(1).margenSuperior(BigDecimal.ZERO).margenIzquierdo(BigDecimal.ZERO)
            .separacionHorizontal(BigDecimal.ZERO).separacionVertical(BigDecimal.ZERO)
            .predeterminado(true).estadoRegistro(EstadoRegistro.ACTIVO).build();

    private final FormatoEtiquetaDto hoja = FormatoEtiquetaDto.builder().id(2L).nombre("Hoja A4 - 24")
            .tipo(TipoEtiqueta.HOJA_A4).ancho(new BigDecimal("70")).alto(new BigDecimal("37"))
            .filas(8).columnas(3).margenSuperior(new BigDecimal("0.50")).margenIzquierdo(BigDecimal.ZERO)
            .separacionHorizontal(BigDecimal.ZERO).separacionVertical(BigDecimal.ZERO)
            .estadoRegistro(EstadoRegistro.ACTIVO).build();

    @BeforeAll
    static void iniciarJavaFx() {
        JavaFxPrueba.iniciar();
    }

    @BeforeEach
    void setUp() {
        formatoService = mock(FormatoEtiquetaService.class);
        when(formatoService.buscar(any())).thenReturn(List.of(hoja, rollo));
        sesion = new SesionUsuario();
    }

    private Vista<EtiquetasConfigController> cargar(PermisoCodigo... permisos) throws Exception {

        sesion.iniciarSesion(new Usuario(), EnumSet.copyOf(List.of(permisos)));

        ImpresoraLocal impresoraLocal = mock(ImpresoraLocal.class);
        when(impresoraLocal.leerEtiquetas()).thenReturn(Optional.of("Zebra GK420"));
        ImpresoraPdf impresoraPdf = mock(ImpresoraPdf.class);
        when(impresoraPdf.impresoras()).thenReturn(List.of("Zebra GK420", "HP LaserJet"));

        return JavaFxPrueba.cargar(AppView.ETIQUETAS_CONFIG.getFxml(), tipo -> new EtiquetasConfigController(
                formatoService, mock(EtiquetaService.class), impresoraLocal, impresoraPdf, mock(SalidaPdf.class),
                sesion));
    }

    @Test
    @DisplayName("muestra los formatos, la impresora de esta PC y un formulario nuevo")
    void carga() throws Exception {
        Vista<EtiquetasConfigController> vista = cargar(PermisoCodigo.CONFIGURACION_VER,
                PermisoCodigo.CONFIGURACION_EDITAR);

        assertThat(enFx(() -> ((TableView<?>) vista.nodo("tblFormatos")).getItems().size())).isEqualTo(2);
        assertThat(enFx(() -> ((ComboBox<String>) vista.nodo("cmbImpresora")).getValue())).isEqualTo("Zebra GK420");
        assertThat(enFx(() -> ((ComboBox<String>) vista.nodo("cmbImpresora")).getItems()))
                .contains(EtiquetasConfigController.VISOR_PDF, "HP LaserJet");
        assertThat(enFx(() -> ((Label) vista.nodo("lblTituloFormulario")).getText())).isEqualTo("Nuevo formato");
        assertThat(enFx(() -> ((VBox) vista.nodo("boxHoja")).isVisible())).isFalse();
        verify(formatoService).buscar(FiltroEstado.ACTIVOS);
    }

    @Test
    @DisplayName("elegir un formato lo carga en el formulario; en hoja A4 muestra filas, columnas y el resumen")
    void elegirFormato() throws Exception {
        Vista<EtiquetasConfigController> vista = cargar(PermisoCodigo.CONFIGURACION_VER,
                PermisoCodigo.CONFIGURACION_EDITAR);
        TableView<FormatoEtiquetaDto> tabla = vista.nodo("tblFormatos");

        enFx(() -> tabla.getSelectionModel().select(hoja));

        assertThat(enFx(() -> ((TextField) vista.nodo("txtNombre")).getText())).isEqualTo("Hoja A4 - 24");
        assertThat(enFx(() -> ((TextField) vista.nodo("txtFilas")).getText())).isEqualTo("8");
        assertThat(enFx(() -> ((TextField) vista.nodo("txtMargenSuperior")).getText())).isEqualTo("0,5");
        assertThat(enFx(() -> ((VBox) vista.nodo("boxHoja")).isVisible())).isTrue();
        assertThat(enFx(() -> ((Label) vista.nodo("lblResumen")).getText())).startsWith("24 etiquetas por hoja");
        assertThat(enFx(() -> ((Button) vista.nodo("btnPredeterminado")).isDisabled())).isFalse();

        enFx(() -> ((TextField) vista.nodo("txtColumnas")).setText("4"));
        assertThat(enFx(() -> ((Label) vista.nodo("lblResumen")).getText())).endsWith("No entran en la hoja.");

        enFx(() -> tabla.getSelectionModel().select(rollo));
        assertThat(enFx(() -> ((Button) vista.nodo("btnPredeterminado")).isDisabled()))
                .as("ya es el predeterminado").isTrue();
    }

    @Test
    @DisplayName("un número mal escrito se marca en su campo y no se guarda")
    void numeroInvalido() throws Exception {
        Vista<EtiquetasConfigController> vista = cargar(PermisoCodigo.CONFIGURACION_VER,
                PermisoCodigo.CONFIGURACION_EDITAR);

        enFx(() -> {
            ((TextField) vista.nodo("txtNombre")).setText("Nuevo");
            ((TextField) vista.nodo("txtAncho")).setText("cincuenta");
            ((Button) vista.nodo("btnGuardar")).fire();
        });

        Label error = vista.nodo("lblErrorAncho");
        assertThat(enFx(error::isVisible)).isTrue();
        assertThat(enFx(error::getText)).contains("milímetros");
        verify(formatoService, never()).save(any());
    }

    @Test
    @DisplayName("sin CONFIGURACION_EDITAR se consulta y se ven muestras, pero no se modifica nada")
    void soloLectura() throws Exception {
        Vista<EtiquetasConfigController> vista = cargar(PermisoCodigo.CONFIGURACION_VER);

        assertThat(enFx(() -> ((Label) vista.nodo("lblSoloLectura")).isVisible())).isTrue();
        assertThat(enFx(() -> ((TextField) vista.nodo("txtNombre")).isDisabled())).isTrue();
        assertThat(enFx(() -> ((ComboBox<?>) vista.nodo("cmbImpresora")).isDisabled())).isTrue();
        assertThat(enFx(() -> JavaFxPrueba.botones(vista.raiz(), "Guardar"))).isEmpty();
        assertThat(enFx(() -> JavaFxPrueba.botones(vista.raiz(), "Guardar impresora"))).isEmpty();
        assertThat(enFx(() -> JavaFxPrueba.botones(vista.raiz(), "Nuevo"))).isEmpty();
        assertThat(enFx(() -> JavaFxPrueba.botones(vista.raiz(), "Vista previa"))).hasSize(1);
        assertThat(enFx(() -> JavaFxPrueba.botones(vista.raiz(), "Imprimir prueba"))).hasSize(1);
    }
}
