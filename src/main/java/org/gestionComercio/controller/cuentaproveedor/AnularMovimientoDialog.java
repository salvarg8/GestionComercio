package org.gestionComercio.controller.cuentaproveedor;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import org.gestionComercio.dto.cuentaproveedor.MovimientoProveedorDto;
import org.gestionComercio.enums.TipoMovimientoProveedor;
import org.gestionComercio.service.CuentaProveedorService;
import org.gestionComercio.util.DateUtils;

/** Anula un pago o una deuda anterior: avisa qué pasa con la deuda y la caja, y exige el motivo. */
class AnularMovimientoDialog extends MovimientoDialog {

    private final CuentaProveedorService service;
    private final MovimientoProveedorDto movimiento;
    private final TextArea txtMotivo = new TextArea();

    AnularMovimientoDialog(CuentaProveedorService service, MovimientoProveedorDto movimiento) {
        super(titulo(movimiento), titulo(movimiento), true);
        this.service = service;
        this.movimiento = movimiento;
    }

    private static String titulo(MovimientoProveedorDto movimiento) {
        return movimiento.tipo() == TipoMovimientoProveedor.PAGO ? "Anular pago" : "Anular deuda";
    }

    @Override
    void armar(GridPane grid) {

        txtMotivo.setPromptText("Ej.: se cargó dos veces, importe equivocado");
        txtMotivo.setWrapText(true);
        txtMotivo.setPrefRowCount(3);
        txtMotivo.setPrefColumnCount(28);
        limitar(txtMotivo, CuentaProveedorFormato.MOTIVO_MAX);
        txtMotivo.textProperty().addListener(obs -> actualizar());

        Label detalle = new Label(movimiento.descripcion());
        detalle.setWrapText(true);
        detalle.setMaxWidth(320);

        Label efectos = new Label(CuentaProveedorFormato.efectosAnulacion(movimiento)
                + " Seguirá en la cuenta, marcado como anulado. Esta acción no se puede deshacer.");
        efectos.setWrapText(true);
        efectos.setMaxWidth(420);
        efectos.setMinHeight(Region.USE_PREF_SIZE);

        grid.addRow(0, new Label("Fecha:"), new Label(DateUtils.format(movimiento.fecha())));
        grid.addRow(1, new Label("Detalle:"), detalle);
        grid.addRow(2, new Label("Importe:"), destacado(CuentaProveedorFormato.importe(movimiento.importe().abs())));
        grid.add(efectos, 0, 3, 2, 1);
        grid.addRow(4, new Label("Motivo:"), txtMotivo);
    }

    @Override
    Node primero() {
        return txtMotivo;
    }

    @Override
    String efectos() {
        return txtMotivo.getText() == null || txtMotivo.getText().isBlank() ? null : "";
    }

    @Override
    void registrar() {
        service.anular(movimiento.id(), txtMotivo.getText());
    }

}
