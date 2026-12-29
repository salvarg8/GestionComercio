package org.gestionComercio.controller.venta;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import org.gestionComercio.controller.venta.CarritoVenta.Cobro;
import org.gestionComercio.dto.configuracion.ConfiguracionDto;
import org.gestionComercio.enums.FormaPago;

import java.math.BigDecimal;
import java.util.List;

/**
 * El cobro en el punto de venta: forma de pago, descuento, "paga con" y los
 * totales que resultan. Decide si se puede confirmar la venta y, si no, por qué.
 */
class PanelCobro {

    static final String SIN_FORMA_PAGO = "Elija la forma de pago (F5) para confirmar la venta.";

    static final String CUENTA_CORRIENTE_SIN_CLIENTE =
            "Para vender en cuenta corriente elija el cliente (F4).";

    /** Los controles de la vista que maneja el panel. */
    record Controles(
            ComboBox<OpcionPago> formaPago,
            Node efectivo,
            TextField descuento,
            TextField pagaCon,
            Label subtotal,
            Label total,
            Label vuelto,
            Label error,
            Button confirmar,
            Button combinar) {
    }

    /**
     * Lo que el cobro necesita saber del resto de la venta.
     *
     * @param cajaBloqueada si la caja no admite ventas por exceso de efectivo o hace falta abrirla
     */
    record Venta(BigDecimal subtotal, boolean vacia, boolean conCliente, boolean cajaBloqueada) {
    }

    private final Controles controles;

    private ConfiguracionDto configuracion = ConfiguracionDto.porDefecto();

    PanelCobro(Controles controles) {
        this.controles = controles;
    }

    /** @param qrDisponible si esta PC puede cobrar con QR de Mercado Pago */
    void configurar(ConfiguracionDto configuracion, boolean qrDisponible) {
        this.configuracion = configuracion;
        controles.formaPago().getItems().setAll(OpcionPago.delPuntoDeVenta(qrDisponible));
        controles.formaPago().setValue(formaPagoPorDefecto());
    }

    /**
     * @param alCambiar   se llama al cambiar la forma de pago o los importes escritos
     * @param alConfirmar se llama con Enter en "paga con"
     */
    void escuchar(Runnable alCambiar, Runnable alConfirmar) {

        controles.formaPago().valueProperty().addListener((obs, o, n) -> {
            boolean efectivo = n != null && n.efectivo();
            controles.efectivo().setVisible(efectivo);
            controles.efectivo().setManaged(efectivo);
            alCambiar.run();
        });

        controles.descuento().textProperty().addListener((obs, o, n) -> alCambiar.run());
        controles.pagaCon().textProperty().addListener((obs, o, n) -> alCambiar.run());
        controles.pagaCon().setOnAction(e -> alConfirmar.run());
    }

    /** @return null si todavía no se eligió */
    OpcionPago opcion() {
        return controles.formaPago().getValue();
    }

    FormaPago formaPago() {
        return opcion() == null ? null : opcion().formaPago();
    }

    boolean conQr() {
        return opcion() != null && opcion().conQr();
    }

    /** Lo que hace confirmar la venta con la forma de pago elegida. */
    String accion() {
        return OpcionPago.accion(opcion());
    }

    /** @return true si se eligió cuenta corriente y la venta no tiene cliente */
    boolean faltaCliente(boolean conCliente) {
        return opcion() != null && opcion().cuentaCorriente() && !conCliente;
    }

    Cobro calcular(BigDecimal subtotal) {
        return CarritoVenta.cobrar(subtotal, controles.descuento().getText(),
                formaPago() == FormaPago.EFECTIVO, controles.pagaCon().getText(), configuracion.getRedondeo());
    }

    /** El total a cubrir entre varias formas de pago: no cuenta lo escrito en "paga con". */
    Cobro calcularCombinado(BigDecimal subtotal) {
        return CarritoVenta.cobrar(subtotal, controles.descuento().getText(), false, null,
                configuracion.getRedondeo());
    }

    /** Muestra los totales y habilita o no la confirmación. */
    void actualizar(Venta venta) {

        Cobro cobro = calcular(venta.subtotal());

        boolean sinFormaPago = opcion() == null;
        boolean sinCliente = faltaCliente(venta.conCliente());

        controles.subtotal().setText(VentaFormato.importe(venta.subtotal()));
        controles.total().setText(VentaFormato.importe(cobro.total()));
        controles.error().setText(cobro.error() != null ? cobro.error()
                : venta.vacia() ? ""
                : sinFormaPago ? SIN_FORMA_PAGO
                : sinCliente ? CUENTA_CORRIENTE_SIN_CLIENTE : "");

        BigDecimal vuelto = cobro.vuelto();
        controles.vuelto().setText(vuelto == null ? "—" : VentaFormato.importe(vuelto.max(BigDecimal.ZERO)));

        // El botón dice con qué medio se cobra: un cajero no registra en efectivo creyendo cobrar con QR.
        controles.confirmar().setText(accion() + (sinFormaPago ? "  (F5)" : "  (F12)"));
        controles.confirmar().setDisable(venta.vacia() || !cobro.valido() || sinFormaPago || sinCliente
                || venta.cajaBloqueada());

        Cobro combinado = calcularCombinado(venta.subtotal());
        controles.combinar().setDisable(venta.vacia() || !combinado.valido() || combinado.total().signum() == 0
                || venta.cajaBloqueada());
    }

    /** Para la venta siguiente: sin importes escritos y con la forma de pago por defecto. */
    void reiniciar() {
        controles.descuento().clear();
        controles.pagaCon().clear();
        controles.formaPago().setValue(formaPagoPorDefecto());
    }

    /** Las que se pueden combinar: ni el cobro con QR ni la cuenta corriente. */
    List<FormaPago> combinables() {
        return controles.formaPago().getItems().stream()
                .filter(o -> !o.conQr() && !o.cuentaCorriente())
                .map(OpcionPago::formaPago)
                .toList();
    }

    /** Sin ninguna elegida, para que se elija a sabiendas. */
    void quitarFormaPago() {
        controles.formaPago().setValue(null);
    }

    /** Foco en la forma de pago con la lista abierta (F5, o después de un cobro con QR sin pago). */
    void elegirFormaPago() {
        Platform.runLater(() -> {
            controles.formaPago().requestFocus();
            controles.formaPago().show();
        });
    }

    /** El del presupuesto que se convierte en venta. */
    void ponerDescuento(BigDecimal descuento) {
        controles.descuento().setText(descuento.signum() == 0
                ? "" : descuento.toPlainString().replace('.', ','));
    }

    void enfocarDescuento() {
        enfocar(controles.descuento());
    }

    /** Sólo si se cobra en efectivo. */
    void enfocarPagaCon() {
        if (controles.efectivo().isVisible()) {
            enfocar(controles.pagaCon());
        }
    }

    /** La de la configuración; Mercado Pago es con QR si esta PC puede cobrar con QR. */
    private OpcionPago formaPagoPorDefecto() {
        return OpcionPago.porDefecto(controles.formaPago().getItems(), configuracion.getFormaPagoPorDefecto());
    }

    private static void enfocar(TextField campo) {
        campo.requestFocus();
        campo.selectAll();
    }
}
