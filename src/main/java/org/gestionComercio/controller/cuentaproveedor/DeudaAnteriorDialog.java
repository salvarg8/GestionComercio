package org.gestionComercio.controller.cuentaproveedor;

import javafx.scene.Node;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import org.gestionComercio.dto.proveedor.ProveedorDto;
import org.gestionComercio.service.CuentaProveedorService;
import org.gestionComercio.view.component.SelectorFecha;

import java.math.BigDecimal;

/** Carga lo que se le debía al proveedor antes de llevar su cuenta en el sistema. */
class DeudaAnteriorDialog extends MovimientoDialog {

    private final CuentaProveedorService service;
    private final ProveedorDto proveedor;

    private final TextField txtImporte = new TextField();
    private final TextField txtDetalle = new TextField();
    private final DatePicker dpVencimiento = new DatePicker();

    DeudaAnteriorDialog(CuentaProveedorService service, ProveedorDto proveedor) {
        super("Cargar deuda anterior", "Cargar deuda", false);
        this.service = service;
        this.proveedor = proveedor;
    }

    @Override
    void armar(GridPane grid) {

        txtImporte.setPromptText("Ej.: 1500 o 1500,50");
        txtDetalle.setPromptText("Ej.: factura A-0001-00001234");
        txtDetalle.setPrefColumnCount(28);
        limitar(txtDetalle, CuentaProveedorFormato.DETALLE_MAX);
        SelectorFecha.configurar(dpVencimiento);
        dpVencimiento.setMaxWidth(Double.MAX_VALUE);

        txtImporte.textProperty().addListener(obs -> actualizar());
        txtDetalle.textProperty().addListener(obs -> actualizar());

        grid.addRow(0, new Label("Proveedor:"), new Label(proveedor.getRazonSocial()));
        grid.addRow(1, new Label("Importe:"), txtImporte);
        grid.addRow(2, new Label("Detalle:"), txtDetalle);
        grid.addRow(3, new Label("Vencimiento (opcional):"), dpVencimiento);
    }

    @Override
    Node primero() {
        return txtImporte;
    }

    @Override
    String efectos() {
        BigDecimal importe = CuentaProveedorFormato.leerImporte(txtImporte.getText());
        return importe == null || txtDetalle.getText() == null || txtDetalle.getText().isBlank() ? null
                : "Se suma a lo que se le debe al proveedor. No cambia el stock ni la caja.";
    }

    @Override
    void registrar() {
        service.registrarDeudaAnterior(proveedor.getId(), CuentaProveedorFormato.leerImporte(txtImporte.getText()),
                dpVencimiento.getValue(), txtDetalle.getText());
    }

}
