package org.gestionComercio.controller.venta;

import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.HPos;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import org.gestionComercio.controller.facturacion.FacturaElectronicaFormato;
import org.gestionComercio.controller.mercadopago.CobroQrFormato;
import org.gestionComercio.dto.arca.ComprobanteArcaDto;
import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.dto.presupuesto.PresupuestoDto;
import org.gestionComercio.dto.venta.DetalleVentaDto;
import org.gestionComercio.dto.venta.DevolucionDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.enums.EstadoReembolso;
import org.gestionComercio.enums.EstadoVenta;
import org.gestionComercio.util.CantidadUtils;
import org.gestionComercio.util.DateUtils;
import org.gestionComercio.util.dialog.Dialogs;
import org.gestionComercio.view.component.TareaEnSegundoPlano;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Detalle de una venta: datos generales (y de la anulación, si está
 * anulada), factura electrónica, cobro con QR (y cómo va su reembolso, si
 * la venta se anuló), renglones y totales.
 *
 * <p>Desde acá se puede registrar una devolución y volver a pedir un reembolso
 * que Mercado Pago no confirmó: el de una venta anulada cobrada con QR o el de
 * una de sus devoluciones.
 */
class VentaDetalleDialog {

    private final VentaDto venta;

    /** Pide (o repite) el reembolso del cobro; null si el usuario no puede hacerlo. */
    private final Function<Long, CobroQrDto> reembolsar;

    /** Después de pedir el reembolso, para actualizar la pantalla de origen. */
    private final Runnable alCambiar;

    /** Abre la devolución de productos de esta venta; null si no se puede. */
    private final Runnable devolver;

    /** Pide (o consulta) el reembolso de una devolución; null si el usuario no puede hacerlo. */
    private final Function<Long, DevolucionDto> reembolsarDevolucion;

    private final Label lblReembolso = new Label();
    private final Label lblMensajeCobro = new Label();
    private final Button btnReembolsar = new Button();

    /** Sólo lectura. */
    VentaDetalleDialog(VentaDto venta) {
        this(venta, null, null, null, null);
    }

    VentaDetalleDialog(VentaDto venta, Function<Long, CobroQrDto> reembolsar, Runnable alCambiar,
                       Runnable devolver, Function<Long, DevolucionDto> reembolsarDevolucion) {
        this.devolver = devolver;
        this.reembolsarDevolucion = reembolsarDevolucion;
        this.venta = venta;
        this.reembolsar = reembolsar;
        this.alCambiar = alCambiar == null ? () -> { } : alCambiar;
    }

    void mostrar() {

        VBox cuerpo = new VBox(12, datos());

        if (venta.getFactura() != null) {
            cuerpo.getChildren().add(facturaElectronica());
        }

        if (venta.getCobroQr() != null) {
            cuerpo.getChildren().add(cobroQr());
        }

        cuerpo.getChildren().addAll(tabla(), totales());

        if (!venta.getDevoluciones().isEmpty()) {
            cuerpo.getChildren().add(devoluciones());
        }

        ButtonType devolverProductos = new ButtonType("Devolver productos", ButtonData.LEFT);
        ButtonType[] botones = devolver == null
                ? new ButtonType[]{Dialogs.ACEPTAR}
                : new ButtonType[]{devolverProductos, Dialogs.ACEPTAR};

        // La devolución se carga en su propia ventana, con ésta ya cerrada.
        Dialogs.crear(Dialogs.Tipo.INFORMACION, "Venta " + venta.getComprobante(), cuerpo, botones).showAndWait()
                .filter(b -> b == devolverProductos)
                .ifPresent(b -> devolver.run());
    }

    /** Cada devolución: qué se devolvió, cuánto, cómo y su nota de crédito. */
    private ScrollPane devoluciones() {

        VBox lista = new VBox(10);
        venta.getDevoluciones().forEach(d -> lista.getChildren().add(devolucion(d)));

        ScrollPane desplazable = new ScrollPane(lista);
        desplazable.setFitToWidth(true);
        desplazable.setPrefViewportHeight(130);
        return desplazable;
    }

    private VBox devolucion(DevolucionDto d) {

        Label titulo = new Label("Devolución N° " + d.id() + " — " + DateUtils.format(d.fecha()) + " — "
                + VentaFormato.importe(d.importe())
                + (d.reintegros().isEmpty() ? "" : " (" + d.reintegrosDescripcion() + ")"));
        titulo.setStyle("-fx-font-weight: bold;");

        VBox bloque = new VBox(2, titulo,
                texto(d.renglones().stream()
                        .map(r -> CantidadUtils.formatear(r.cantidad()) + " × " + r.producto()
                                + (r.reingresaStock() ? "" : " (no volvió al stock)"))
                        .collect(Collectors.joining(", "))),
                texto("Motivo: " + d.motivo() + " — Registró: " + d.usuario()));

        if (d.notaCredito() != null) {
            bloque.getChildren().add(texto(d.notaCredito().getComprobante() + (d.notaCredito().isAutorizado()
                    ? " — " + FacturaElectronicaFormato.cae(d.notaCredito()) : "")));
        }

        if (d.estadoReembolso() != null) {
            bloque.getChildren().add(reembolsoDe(d));
        }

        return bloque;
    }

    private VBox reembolsoDe(DevolucionDto d) {

        Label estado = texto("Reembolso: " + d.estadoReembolso().getDescripcion().toLowerCase()
                + (d.mensajeReembolso() == null ? "" : ". " + d.mensajeReembolso()));
        VBox bloque = new VBox(4, estado);

        if (reembolsarDevolucion == null || !d.faltaReembolsar()) {
            return bloque;
        }

        Button reintentar = new Button(d.estadoReembolso() == EstadoReembolso.EN_PROCESO
                ? "Consultar el reembolso" : "Pedir el reembolso");
        reintentar.getStyleClass().add("btn-secondary");
        reintentar.setOnAction(e -> TareaEnSegundoPlano.ejecutar("Consultando a Mercado Pago…",
                () -> reembolsarDevolucion.apply(d.id()),
                actual -> {
                    bloque.getChildren().setAll(reembolsoDe(actual).getChildren());
                    alCambiar.run();
                },
                TareaEnSegundoPlano::mostrarError));
        bloque.getChildren().add(reintentar);

        return bloque;
    }

    private static Label texto(String texto) {
        Label label = new Label(texto);
        label.setWrapText(true);
        label.setMaxWidth(680);
        return label;
    }

    private GridPane datos() {

        GridPane grid = grilla();

        grid.addRow(0, new Label("Fecha:"), new Label(DateUtils.format(venta.getFecha())),
                new Label("Forma de pago:"), new Label(VentaFormato.formaPago(venta)));
        grid.addRow(1, new Label("Cliente:"), new Label(Objects.toString(venta.getClienteNombre(), "")
                        + (venta.getListaPrecios() == null ? "" : " (lista " + venta.getListaPrecios() + ")")),
                new Label("Estado:"), VentaFormato.badgeEstado(venta));
        grid.addRow(2, new Label("Vendedor:"),
                new Label(VentaFormato.usuario(venta.getUsuarioNombreCompleto(), venta.getUsuarioNombre())));

        if (venta.getPresupuestoId() != null) {
            grid.add(new Label("Presupuesto:"), 0, 5);
            grid.add(new Label(PresupuestoDto.titulo(venta.getPresupuestoId())), 1, 5, 3, 1);
        }

        // Venta en cuenta corriente que superó el límite de crédito del cliente.
        if (venta.getUsuarioAutorizacionCreditoNombreCompleto() != null) {
            grid.add(new Label("Límite superado, autorizó:"), 2, 2);
            grid.add(new Label(venta.getUsuarioAutorizacionCreditoNombreCompleto()), 3, 2);
        }

        if (venta.getEstadoVenta() == EstadoVenta.ANULADA) {

            grid.addRow(3, new Label("Anulada el:"), new Label(DateUtils.format(venta.getFechaAnulacion())),
                    new Label("Anulada por:"), new Label(Objects.toString(venta.getUsuarioAnulacionNombreCompleto(), "")));

            Label motivo = new Label(Objects.toString(venta.getMotivoAnulacion(), ""));
            motivo.setWrapText(true);
            motivo.setMaxWidth(600);
            grid.add(new Label("Motivo:"), 0, 4);
            grid.add(motivo, 1, 4, 3, 1);
        }

        return grid;
    }

    /** Estado en ARCA de la factura y, si se anuló, de la nota de crédito: CAE u observaciones. */
    private GridPane facturaElectronica() {

        GridPane grid = grilla();
        int fila = 0;

        for (ComprobanteArcaDto c : new ComprobanteArcaDto[]{venta.getFactura(), venta.getNotaCredito()}) {

            if (c == null) {
                continue;
            }

            grid.addRow(fila++, new Label(c.getTipoComprobante().esNotaCredito() ? "Nota de crédito:" : "Factura:"),
                    new Label(c.getComprobante()), new Label("ARCA:"), FacturaElectronicaFormato.badge(c));

            String detalle = c.isAutorizado() ? FacturaElectronicaFormato.cae(c) : c.getObservaciones();

            if (detalle != null) {
                Label lblDetalle = new Label(detalle);
                lblDetalle.setWrapText(true);
                lblDetalle.setMaxWidth(600);
                grid.add(lblDetalle, 1, fila++, 3, 1);
            }
        }

        return grid;
    }

    /** Referencia del cobro con QR y, en una venta anulada, el estado del reembolso. */
    private GridPane cobroQr() {

        CobroQrDto cobro = venta.getCobroQr();
        GridPane grid = grilla();

        grid.addRow(0, new Label("Cobro con QR:"), new Label(Objects.toString(cobro.getReferencia(), "")));

        if (!cobro.isVentaAnulada()) {
            return grid;
        }

        lblReembolso.setWrapText(true);
        lblReembolso.setMaxWidth(600);
        lblMensajeCobro.setWrapText(true);
        lblMensajeCobro.setMaxWidth(600);
        lblMensajeCobro.getStyleClass().add("field-error-label");

        btnReembolsar.getStyleClass().add("btn-secondary");
        btnReembolsar.setOnAction(e -> pedirReembolso());

        grid.add(new Label("Reembolso:"), 0, 1);
        grid.add(lblReembolso, 1, 1, 3, 1);
        grid.add(lblMensajeCobro, 1, 2, 3, 1);
        grid.add(btnReembolsar, 1, 3, 3, 1);

        mostrarCobro(cobro);

        return grid;
    }

    private void mostrarCobro(CobroQrDto cobro) {

        lblReembolso.setText(VentaFormato.importe(cobro.getImporte()) + " por Mercado Pago. "
                + Objects.toString(CobroQrFormato.reembolso(cobro), ""));

        String mensaje = cobro.getEstado() == EstadoCobroQr.REEMBOLSADO ? null : cobro.getMensaje();
        lblMensajeCobro.setText(Objects.toString(mensaje, ""));
        mostrar(lblMensajeCobro, mensaje != null && !mensaje.isBlank());

        boolean puede = reembolsar != null && CobroQrFormato.puedeReembolsar(cobro);
        btnReembolsar.setText(cobro.getEstado() == EstadoCobroQr.REEMBOLSO_EN_PROCESO
                ? "Reintentar el reembolso" : "Pedir el reembolso de nuevo");
        mostrar(btnReembolsar, puede);
    }

    /** Mismo pedido si sigue en proceso (no se reembolsa dos veces); uno nuevo si Mercado Pago no lo hizo. */
    private void pedirReembolso() {

        Long cobroId = venta.getCobroQr().getId();

        TareaEnSegundoPlano.ejecutar("Pidiendo el reembolso a Mercado Pago…",
                () -> reembolsar.apply(cobroId),
                cobro -> {
                    venta.setCobroQr(cobro);
                    mostrarCobro(cobro);
                    alCambiar.run();
                },
                error -> {
                    alCambiar.run();
                    TareaEnSegundoPlano.mostrarError(error);
                });
    }

    private static void mostrar(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }

    private TableView<DetalleVentaDto> tabla() {

        TableView<DetalleVentaDto> tabla = new TableView<>();
        tabla.getStyleClass().add("tabla-centrada");
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tabla.setPrefSize(720, 280);
        tabla.setPlaceholder(new Label("La venta no tiene renglones."));

        tabla.getColumns().setAll(List.of(
                columna("Código", 110, DetalleVentaDto::getProductoCodigo),
                columna("Producto", 260, DetalleVentaDto::getProductoNombre),
                columna("Cantidad", 90, d -> CantidadUtils.formatear(d.getCantidad())),
                columna("Precio unitario", 120, d -> VentaFormato.importe(d.getPrecioUnitario())),
                columna("Subtotal", 120, d -> VentaFormato.importe(d.getSubtotal()))));

        if (venta.ahorroPorPromociones().signum() > 0) {
            tabla.getColumns().add(4, columna("Promoción", 190, d -> !d.conPromocion() ? ""
                    : d.getPromocion() + ": −" + VentaFormato.importe(d.getDescuentoPromocion())));
            tabla.setPrefWidth(860);
        }

        tabla.getItems().setAll(Objects.requireNonNullElse(venta.getDetalles(), List.of()));

        return tabla;
    }

    private GridPane totales() {

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(4);
        grid.setAlignment(Pos.CENTER_RIGHT);

        ColumnConstraints etiquetas = new ColumnConstraints();
        etiquetas.setHalignment(HPos.RIGHT);
        ColumnConstraints valores = new ColumnConstraints();
        valores.setHalignment(HPos.RIGHT);
        grid.getColumnConstraints().setAll(etiquetas, valores);

        Label total = new Label(VentaFormato.importe(venta.getTotal()));
        total.setStyle("-fx-font-weight: bold; -fx-font-size: 15px;");

        grid.addRow(0, new Label("Subtotal:"), new Label(VentaFormato.importe(venta.getSubtotal())));
        grid.addRow(1, new Label("Descuento:"), new Label("− " + VentaFormato.importe(venta.getDescuento())));
        grid.addRow(2, new Label("Total:"), total);

        if (venta.ahorroPorPromociones().signum() > 0) {
            grid.addRow(3, new Label("Ahorro por promociones:"),
                    new Label(VentaFormato.importe(venta.ahorroPorPromociones())));
        }

        return grid;
    }

    private static GridPane grilla() {

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(6);

        ColumnConstraints etiquetas = new ColumnConstraints();
        etiquetas.setHalignment(HPos.RIGHT);
        grid.getColumnConstraints().setAll(etiquetas, new ColumnConstraints(), etiquetas, new ColumnConstraints());

        return grid;
    }

    private static TableColumn<DetalleVentaDto, String> columna(
            String titulo, double ancho, Function<DetalleVentaDto, String> valor) {

        TableColumn<DetalleVentaDto, String> columna = new TableColumn<>(titulo);
        columna.setPrefWidth(ancho);
        columna.setSortable(false);
        columna.setCellValueFactory(c -> new SimpleStringProperty(Objects.toString(valor.apply(c.getValue()), "")));
        return columna;
    }
}
