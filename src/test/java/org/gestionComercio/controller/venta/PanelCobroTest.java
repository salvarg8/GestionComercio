package org.gestionComercio.controller.venta;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import org.gestionComercio.controller.venta.PanelCobro.Controles;
import org.gestionComercio.controller.venta.PanelCobro.Venta;
import org.gestionComercio.dto.configuracion.ConfiguracionDto;
import org.gestionComercio.enums.FormaPago;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class PanelCobroTest {

    private static final BigDecimal CIEN = new BigDecimal("100");

    private Controles controles;
    private PanelCobro panel;

    @BeforeAll
    static void iniciarJavaFx() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException ex) {
            // Ya iniciado por otro test.
        }
    }

    @BeforeEach
    void crear() {
        controles = new Controles(new ComboBox<>(), new GridPane(), new TextField(), new TextField(),
                new Label(), new Label(), new Label(), new Label(), new Button(), new Button());
        panel = new PanelCobro(controles);
        panel.configurar(ConfiguracionDto.porDefecto(), false);
    }

    private void elegir(FormaPago forma) {
        controles.formaPago().setValue(OpcionPago.de(forma));
    }

    private static Venta venta(boolean conCliente, boolean cajaBloqueada) {
        return new Venta(CIEN, false, conCliente, cajaBloqueada);
    }

    @Test
    @DisplayName("Una venta con productos en efectivo se puede confirmar; vacía o con la caja bloqueada, no")
    void confirmar() {
        panel.actualizar(venta(false, false));
        assertThat(controles.confirmar().isDisable()).isFalse();
        assertThat(controles.error().getText()).isEmpty();

        panel.actualizar(venta(false, true));
        assertThat(controles.confirmar().isDisable()).isTrue();

        panel.actualizar(new Venta(BigDecimal.ZERO, true, false, false));
        assertThat(controles.confirmar().isDisable()).isTrue();
        assertThat(controles.error().getText()).isEmpty();
    }

    @Test
    @DisplayName("Sin forma de pago no se confirma y se pide elegirla")
    void sinFormaPago() {
        panel.quitarFormaPago();
        panel.actualizar(venta(false, false));

        assertThat(panel.formaPago()).isNull();
        assertThat(panel.conQr()).isFalse();
        assertThat(controles.error().getText()).isEqualTo(PanelCobro.SIN_FORMA_PAGO);
        assertThat(controles.confirmar().getText()).isEqualTo("Elija la forma de pago  (F5)");
        assertThat(controles.confirmar().isDisable()).isTrue();
    }

    @Test
    @DisplayName("Cuenta corriente necesita cliente")
    void cuentaCorriente() {
        elegir(FormaPago.CUENTA_CORRIENTE);

        assertThat(panel.faltaCliente(false)).isTrue();
        assertThat(panel.faltaCliente(true)).isFalse();

        panel.actualizar(venta(false, false));
        assertThat(controles.error().getText()).isEqualTo(PanelCobro.CUENTA_CORRIENTE_SIN_CLIENTE);
        panel.actualizar(venta(true, false));
        assertThat(controles.confirmar().isDisable()).isFalse();
    }

    @Test
    @DisplayName("El vuelto sale sólo en efectivo, con el descuento restado")
    void vuelto() {
        controles.descuento().setText("10");
        controles.pagaCon().setText("100");

        panel.actualizar(venta(false, false));
        assertThat(controles.vuelto().getText()).isEqualTo(VentaFormato.importe(BigDecimal.TEN));

        elegir(FormaPago.TRANSFERENCIA);
        panel.actualizar(venta(false, false));
        assertThat(controles.vuelto().getText()).isEqualTo("—");
    }

    @Test
    @DisplayName("Se combinan formas de pago con un total a cobrar, sin importar lo escrito en paga con")
    void combinar() {
        panel.configurar(ConfiguracionDto.porDefecto(), true);
        assertThat(panel.combinables()).doesNotContain(FormaPago.CUENTA_CORRIENTE)
                .contains(FormaPago.EFECTIVO).containsOnlyOnce(FormaPago.MERCADO_PAGO);

        controles.pagaCon().setText("1");
        panel.actualizar(venta(false, false));
        assertThat(controles.combinar().isDisable()).isFalse();
        assertThat(panel.calcularCombinado(CIEN).valido()).isTrue();

        controles.descuento().setText("100");
        panel.actualizar(venta(false, false));
        assertThat(controles.combinar().isDisable()).isTrue();

        controles.descuento().clear();
        panel.actualizar(venta(false, true));
        assertThat(controles.combinar().isDisable()).isTrue();
    }

    @Test
    @DisplayName("Avisa cada cambio, oculta el efectivo con otro medio y al reiniciar vuelve a la forma por defecto")
    void cambiosYReinicio() {
        int[] cambios = {0};
        panel.escuchar(() -> cambios[0]++, () -> { });

        elegir(FormaPago.TRANSFERENCIA);
        controles.descuento().setText("5");
        controles.pagaCon().setText("50");

        assertThat(cambios[0]).isEqualTo(3);
        assertThat(controles.efectivo().isVisible()).isFalse();

        panel.reiniciar();

        assertThat(panel.formaPago()).isEqualTo(FormaPago.EFECTIVO);
        assertThat(controles.efectivo().isVisible()).isTrue();
        assertThat(controles.descuento().getText()).isEmpty();
        assertThat(controles.pagaCon().getText()).isEmpty();
    }
}
