package org.gestionComercio.controller.producto;

import javafx.application.HostServices;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.stage.FileChooser;
import lombok.RequiredArgsConstructor;
import org.gestionComercio.controller.base.AbstractController;
import org.gestionComercio.dto.importacion.ResultadoImportacion;
import org.gestionComercio.dto.importacion.VistaPreviaImportacion;
import org.gestionComercio.enums.AccionImportacion;
import org.gestionComercio.importacion.PlanillaProductos;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.navigation.Navigator;
import org.gestionComercio.service.ImportacionProductosService;
import org.gestionComercio.util.dialog.Dialogs;
import org.gestionComercio.view.component.TareaEnSegundoPlano;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Controller;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Importa productos desde Excel: se elige la planilla, se revisa qué se va a
 * crear, qué se va a actualizar y qué filas tienen errores, y recién ahí se
 * guarda. Crear lo que falta (categorías, marcas y proveedores) lo decide el
 * usuario y recalcula la vista previa.
 */
@Controller
@RequiredArgsConstructor
@Scope("prototype")
public class ImportacionProductosController extends AbstractController {

    static final String TODAS = "Todas las filas";

    @FXML
    private Button btnModelo;

    @FXML
    private Button btnElegir;

    @FXML
    private Label lblArchivo;

    @FXML
    private VBox boxFaltantes;

    @FXML
    private Label lblFaltantes;

    @FXML
    private CheckBox chkCrearFaltantes;

    @FXML
    private Label lblResumen;

    @FXML
    private ComboBox<Object> cmbFiltro;

    @FXML
    private TableView<VistaPreviaImportacion.Fila> tblFilas;

    @FXML
    private TableColumn<VistaPreviaImportacion.Fila, Number> colFila;

    @FXML
    private TableColumn<VistaPreviaImportacion.Fila, AccionImportacion> colAccion;

    @FXML
    private TableColumn<VistaPreviaImportacion.Fila, String> colCodigo;

    @FXML
    private TableColumn<VistaPreviaImportacion.Fila, String> colNombre;

    @FXML
    private TableColumn<VistaPreviaImportacion.Fila, String> colDetalle;

    @FXML
    private Button btnVolver;

    @FXML
    private Button btnImportar;

    private final ImportacionProductosService importacionService;
    private final Navigator navigator;
    private final HostServices hostServices;

    private PlanillaProductos planilla;
    private VistaPreviaImportacion vista;

    @Override
    protected void initializeComponents() {

        cmbFiltro.getItems().add(TODAS);
        cmbFiltro.getItems().addAll(List.of(AccionImportacion.values()));
        cmbFiltro.setValue(TODAS);

        colFila.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().numero()));
        colAccion.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().accion()));
        colAccion.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(AccionImportacion accion, boolean empty) {
                super.updateItem(accion, empty);
                if (empty || accion == null) {
                    setGraphic(null);
                    return;
                }
                Label badge = new Label(accion.getDescripcion());
                badge.getStyleClass().setAll("label", "estado-badge", switch (accion) {
                    case CREAR -> "estado-activo";
                    case ACTUALIZAR -> "movimiento-ajuste";
                    case SIN_CAMBIOS -> "estado-inactivo";
                    case ERROR -> "stock-bajo";
                });
                setGraphic(badge);
            }
        });
        colCodigo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().codigo()));
        colNombre.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().nombre()));
        colDetalle.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().detalle()));
        colDetalle.setCellFactory(column -> new TableCell<>() {

            private final Text texto = new Text();

            {
                texto.wrappingWidthProperty().bind(column.widthProperty().subtract(16));
            }

            @Override
            protected void updateItem(String detalle, boolean empty) {
                super.updateItem(detalle, empty);
                texto.setText(empty ? "" : detalle);
                setGraphic(empty ? null : texto);
            }
        });

        mostrar(null);
    }

    @Override
    protected void initializeEvents() {
        btnModelo.setOnAction(e -> guardarModelo());
        btnElegir.setOnAction(e -> elegir());
        chkCrearFaltantes.setOnAction(e -> previsualizar());
        cmbFiltro.valueProperty().addListener((obs, anterior, filtro) -> filtrar());
        btnVolver.setOnAction(e -> navigator.navigate(AppView.PRODUCTO_LIST));
        btnImportar.setOnAction(e -> importar());
    }

    private void guardarModelo() {

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Guardar la planilla modelo");
        chooser.setInitialFileName("Productos.xlsx");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel (*.xlsx)", "*.xlsx"));

        File elegido = chooser.showSaveDialog(btnModelo.getScene().getWindow());

        if (elegido == null) {
            return;
        }

        execute(() -> {

            byte[] modelo = importacionService.planillaModelo();

            try {
                Files.write(elegido.toPath(), modelo);
            } catch (IOException e) {
                warning("No se pudo guardar el archivo " + elegido.getName()
                        + ". Si está abierto en otro programa, ciérrelo e intente de nuevo.");
                return;
            }

            hostServices.showDocument(elegido.toURI().toString());
        });
    }

    private void elegir() {

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Planilla de productos");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel (*.xlsx, *.xls)", "*.xlsx", "*.xls"));

        File elegido = chooser.showOpenDialog(btnElegir.getScene().getWindow());

        if (elegido != null) {
            abrir(elegido.toPath());
        }
    }

    void abrir(Path archivo) {

        byte[] contenido;

        try {
            contenido = Files.readAllBytes(archivo);
        } catch (IOException e) {
            warning("No se pudo leer el archivo " + archivo.getFileName()
                    + ". Si está abierto en Excel, ciérrelo e intente de nuevo.");
            return;
        }

        chkCrearFaltantes.setSelected(false);

        TareaEnSegundoPlano.ejecutar("Leyendo la planilla...", () -> {
            PlanillaProductos leida = importacionService.leer(contenido);
            return new Lectura(leida, importacionService.previsualizar(leida, false));
        }, lectura -> {
            planilla = lectura.planilla();
            lblArchivo.setText(archivo.getFileName() + ignoradas(planilla));
            mostrar(lectura.vista());
        });
    }

    private record Lectura(PlanillaProductos planilla, VistaPreviaImportacion vista) {
    }

    private static String ignoradas(PlanillaProductos planilla) {
        return planilla.columnasIgnoradas().isEmpty() ? ""
                : " (no se usan las columnas: " + String.join(", ", planilla.columnasIgnoradas()) + ")";
    }

    private void previsualizar() {
        boolean crear = chkCrearFaltantes.isSelected();
        TareaEnSegundoPlano.ejecutar("Revisando la planilla...",
                () -> importacionService.previsualizar(planilla, crear), this::mostrar);
    }

    /** @param nueva null si no hay ninguna planilla elegida */
    private void mostrar(VistaPreviaImportacion nueva) {

        vista = nueva;

        boolean faltan = vista != null && vista.faltanDatos();
        boxFaltantes.setVisible(faltan);
        boxFaltantes.setManaged(faltan);
        lblFaltantes.setText(faltan ? faltantes(vista) : "");

        ver(lblResumen, vista != null);
        ver(cmbFiltro, vista != null);

        long aImportar = vista == null ? 0 : aImportar(vista);
        lblResumen.setText(vista == null ? "" : resumen(vista));
        btnImportar.setText(aImportar == 0 ? "Importar" : "Importar " + productos(aImportar));
        btnImportar.setDisable(aImportar == 0);

        if (vista == null) {
            lblArchivo.setText("Ninguna planilla elegida.");
        }

        filtrar();
    }

    private void filtrar() {
        Object filtro = cmbFiltro.getValue();
        tblFilas.getItems().setAll(vista == null ? List.of() : vista.filas().stream()
                .filter(f -> TODAS.equals(filtro) || f.accion() == filtro)
                .toList());
    }

    private static long aImportar(VistaPreviaImportacion vista) {
        return vista.cantidad(AccionImportacion.CREAR) + vista.cantidad(AccionImportacion.ACTUALIZAR);
    }

    static String productos(long cantidad) {
        return cantidad + (cantidad == 1 ? " producto" : " productos");
    }

    static String resumen(VistaPreviaImportacion vista) {
        long errores = vista.cantidad(AccionImportacion.ERROR);
        return "Nuevos: " + vista.cantidad(AccionImportacion.CREAR)
                + "   ·   Se actualizan: " + vista.cantidad(AccionImportacion.ACTUALIZAR)
                + "   ·   Sin cambios: " + vista.cantidad(AccionImportacion.SIN_CAMBIOS)
                + "   ·   Con errores: " + errores
                + (errores == 0 ? "" : " (no se importan)");
    }

    static String faltantes(VistaPreviaImportacion vista) {

        List<String> partes = new ArrayList<>();
        agregar(partes, "Categorías", vista.categoriasFaltantes());
        agregar(partes, "Marcas", vista.marcasFaltantes());
        agregar(partes, "Proveedores", vista.proveedoresFaltantes());

        return "No están cargados en el sistema:\n" + String.join("\n", partes);
    }

    private static void agregar(List<String> partes, String titulo, List<String> nombres) {
        if (!nombres.isEmpty()) {
            partes.add(titulo + " (" + nombres.size() + "): " + String.join(", ", nombres.stream().limit(10).toList())
                    + (nombres.size() > 10 ? " y " + (nombres.size() - 10) + " más" : ""));
        }
    }

    private void importar() {

        long errores = vista.cantidad(AccionImportacion.ERROR);

        if (!Dialogs.confirmar("Importar productos", resumen(vista)
                + (errores == 0 ? "" : "\n\nLas filas con errores no se importan: puede corregirlas y volver a "
                        + "importar la misma planilla.")
                + "\n\n¿Desea importar?", "Importar", false)) {
            return;
        }

        boolean crear = chkCrearFaltantes.isSelected();

        TareaEnSegundoPlano.ejecutar("Importando los productos. No cierre el sistema...",
                () -> importacionService.importar(planilla, crear, vista), resultado -> {
                    planilla = null;
                    mostrar(null);
                    Dialogs.exito("Importación terminada", mensaje(resultado));
                });
    }

    static String mensaje(ResultadoImportacion r) {

        List<String> lineas = new ArrayList<>();
        lineas.add("Productos creados: " + r.creados() + (r.conStock() == 0 ? "" : " (" + r.conStock()
                + " con stock inicial)"));
        lineas.add("Productos actualizados: " + r.actualizados());

        if (r.categorias() + r.marcas() + r.proveedores() > 0) {
            lineas.add("También se crearon categorías (" + r.categorias() + "), marcas (" + r.marcas()
                    + ") y proveedores (" + r.proveedores() + ").");
        }

        return String.join("\n", lineas);
    }

    private static void ver(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }

}
