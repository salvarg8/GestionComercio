package org.gestionComercio.controller.presupuesto;

import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.HPos;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import org.gestionComercio.dto.presupuesto.PresupuestoDto;
import org.gestionComercio.dto.venta.DetalleVentaDto;
import org.gestionComercio.enums.EstadoPresupuesto;
import org.gestionComercio.util.CantidadUtils;
import org.gestionComercio.util.CurrencyUtils;
import org.gestionComercio.util.DateUtils;
import org.gestionComercio.util.dialog.Dialogs;

import java.util.List;
import java.util.function.Function;

/** Los datos y los renglones de un presupuesto, sólo para leer. */
class PresupuestoDetalleDialog {

    private final PresupuestoDto presupuesto;

    PresupuestoDetalleDialog(PresupuestoDto presupuesto) {
        this.presupuesto = presupuesto;
    }

    void mostrar() {
        Dialogs.crear(Dialogs.Tipo.INFORMACION, presupuesto.titulo(), cuerpo(), Dialogs.ACEPTAR).showAndWait();
    }

    VBox cuerpo() {

        GridPane datos = new GridPane();
        datos.setHgap(12);
        datos.setVgap(6);

        ColumnConstraints etiquetas = new ColumnConstraints();
        etiquetas.setHalignment(HPos.RIGHT);
        datos.getColumnConstraints().setAll(etiquetas, new ColumnConstraints(), etiquetas, new ColumnConstraints());

        datos.addRow(0, new Label("Fecha:"), new Label(DateUtils.format(presupuesto.fecha())),
                new Label("Válido hasta:"), new Label(DateUtils.format(presupuesto.validoHasta())));
        datos.addRow(1, new Label("Cliente:"), new Label(presupuesto.clienteNombre()
                        + (presupuesto.listaPrecios() == null ? "" : " (lista " + presupuesto.listaPrecios() + ")")),
                new Label("Estado:"), badge(presupuesto.estado()));
        datos.addRow(2, new Label("Hecho por:"), new Label(presupuesto.usuario()));

        if (presupuesto.ventaComprobante() != null) {
            datos.addRow(3, new Label("Venta:"), new Label(presupuesto.ventaComprobante()));
        }

        if (presupuesto.estado() == EstadoPresupuesto.ANULADO) {
            fila(datos, 4, "Anulado:", DateUtils.format(presupuesto.fechaAnulacion()) + " por "
                    + presupuesto.usuarioAnulacion() + ". Motivo: " + presupuesto.motivoAnulacion());
        }

        if (presupuesto.observaciones() != null) {
            fila(datos, 5, "Observaciones:", presupuesto.observaciones());
        }

        Label total = new Label("Total: " + CurrencyUtils.format(presupuesto.total()));
        total.setStyle("-fx-font-weight: bold; -fx-font-size: 15px;");

        return new VBox(12, datos, tabla(),
                new Label("Subtotal: " + CurrencyUtils.format(presupuesto.subtotal())
                        + "     Descuento: " + CurrencyUtils.format(presupuesto.descuento())), total);
    }

    private static void fila(GridPane datos, int fila, String etiqueta, String texto) {
        Label valor = new Label(texto);
        valor.setWrapText(true);
        valor.setMaxWidth(560);
        datos.add(new Label(etiqueta), 0, fila);
        datos.add(valor, 1, fila, 3, 1);
    }

    private TableView<DetalleVentaDto> tabla() {

        TableView<DetalleVentaDto> tabla = new TableView<>();
        tabla.getStyleClass().add("tabla-centrada");
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tabla.setPrefSize(780, 240);

        tabla.getColumns().setAll(List.of(
                columna("Código", 100, DetalleVentaDto::getProductoCodigo),
                columna("Producto", 210, DetalleVentaDto::getProductoNombre),
                columna("Cantidad", 80, d -> CantidadUtils.formatear(d.getCantidad())),
                columna("Precio unitario", 120, d -> CurrencyUtils.format(d.getPrecioUnitario())),
                columna("Promoción", 210, d -> d.conPromocion()
                        ? d.getPromocion() + ": −" + CurrencyUtils.format(d.getDescuentoPromocion()) : ""),
                columna("Subtotal", 120, d -> CurrencyUtils.format(d.getSubtotal()))));

        tabla.getItems().setAll(presupuesto.detalles());
        return tabla;
    }

    private static TableColumn<DetalleVentaDto, String> columna(String titulo, double ancho,
                                                               Function<DetalleVentaDto, String> valor) {
        TableColumn<DetalleVentaDto, String> columna = new TableColumn<>(titulo);
        columna.setPrefWidth(ancho);
        columna.setCellValueFactory(c -> new SimpleStringProperty(valor.apply(c.getValue())));
        return columna;
    }

    static Label badge(EstadoPresupuesto estado) {

        String estilo = switch (estado) {
            case PENDIENTE -> "movimiento-ajuste";
            case CONVERTIDO -> "estado-activo";
            case VENCIDO -> "estado-inactivo";
            case ANULADO -> "stock-bajo";
        };

        Label badge = new Label(estado.getDescripcion());
        badge.getStyleClass().setAll("label", "estado-badge", estilo);
        return badge;
    }

}
