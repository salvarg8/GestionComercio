package org.gestionComercio.controller.cuentaproveedor;

import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import org.gestionComercio.dto.proveedor.ProveedorDto;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.service.CuentaProveedorService;

import java.math.BigDecimal;

/** Pago total o parcial a un proveedor: propone toda la deuda y muestra cómo queda el saldo. */
class PagoProveedorDialog extends MovimientoDialog {

    private final CuentaProveedorService service;
    private final ProveedorDto proveedor;
    private final BigDecimal saldo;

    private final TextField txtImporte = new TextField();
    private final ComboBox<FormaPago> cmbFormaPago = new ComboBox<>();
    private final TextField txtObservacion = new TextField();

    PagoProveedorDialog(CuentaProveedorService service, ProveedorDto proveedor, BigDecimal saldo) {
        super("Registrar pago a proveedor", "Registrar pago", false);
        this.service = service;
        this.proveedor = proveedor;
        this.saldo = saldo;
    }

    @Override
    void armar(GridPane grid) {

        txtImporte.setText(CuentaProveedorFormato.importeSugerido(saldo));
        txtImporte.setPromptText("Ej.: 1500 o 1500,50");
        cmbFormaPago.getItems().setAll(FormaPago.delPuntoDeVenta());
        cmbFormaPago.setValue(FormaPago.TRANSFERENCIA);
        cmbFormaPago.setMaxWidth(Double.MAX_VALUE);
        txtObservacion.setPromptText("Opcional. Ej.: número de recibo o de transferencia");
        txtObservacion.setPrefColumnCount(28);
        limitar(txtObservacion, CuentaProveedorFormato.DETALLE_MAX);

        txtImporte.textProperty().addListener(obs -> actualizar());
        cmbFormaPago.valueProperty().addListener(obs -> actualizar());

        grid.addRow(0, new Label("Proveedor:"), new Label(proveedor.getRazonSocial()));
        grid.addRow(1, new Label("Saldo actual:"), destacado(CuentaProveedorFormato.saldo(saldo)));
        grid.addRow(2, new Label("Importe:"), txtImporte);
        grid.addRow(3, new Label("Forma de pago:"), cmbFormaPago);
        grid.addRow(4, new Label("Observación:"), txtObservacion);
    }

    @Override
    Node primero() {
        return txtImporte;
    }

    @Override
    String efectos() {
        BigDecimal importe = CuentaProveedorFormato.leerImporte(txtImporte.getText());
        return importe == null ? null : "Saldo después del pago: "
                + CuentaProveedorFormato.saldo(saldo.subtract(importe)) + ". "
                + CuentaProveedorFormato.efectosPago(cmbFormaPago.getValue());
    }

    @Override
    void registrar() {
        service.registrarPago(proveedor.getId(), CuentaProveedorFormato.leerImporte(txtImporte.getText()),
                cmbFormaPago.getValue(), txtObservacion.getText());
    }

}
