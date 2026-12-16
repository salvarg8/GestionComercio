package org.gestionComercio.controller.venta;

import org.gestionComercio.enums.FormaPago;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OpcionPagoTest {

    @Test
    @DisplayName("sin QR, Mercado Pago se ofrece como hasta ahora")
    void sinQr() {
        List<OpcionPago> opciones = OpcionPago.delPuntoDeVenta(false);

        assertThat(opciones).extracting(OpcionPago::formaPago).containsExactly(FormaPago.delPuntoDeVenta());
        assertThat(opciones).noneMatch(OpcionPago::conQr);
        assertThat(OpcionPago.porDefecto(opciones, FormaPago.MERCADO_PAGO).toString()).isEqualTo("Mercado Pago");
    }

    @Test
    @DisplayName("con QR, Mercado Pago se ofrece con verificación automática y manual")
    void conQr() {
        List<OpcionPago> opciones = OpcionPago.delPuntoDeVenta(true);

        List<OpcionPago> mercadoPago = opciones.stream()
                .filter(o -> o.formaPago() == FormaPago.MERCADO_PAGO)
                .toList();

        assertThat(mercadoPago).extracting(OpcionPago::conQr).containsExactly(true, false);
        assertThat(mercadoPago).extracting(OpcionPago::toString)
                .containsExactly(OpcionPago.MERCADO_PAGO_QR, OpcionPago.MERCADO_PAGO_MANUAL);
        assertThat(opciones).hasSize(FormaPago.delPuntoDeVenta().length + 1);
    }

    @Test
    @DisplayName("COM53: el botón de confirmar dice con qué medio de pago se registra la venta")
    void accion() {
        List<OpcionPago> conQr = OpcionPago.delPuntoDeVenta(true);
        List<OpcionPago> mercadoPago = conQr.stream().filter(o -> o.formaPago() == FormaPago.MERCADO_PAGO).toList();

        assertThat(OpcionPago.accion(null)).isEqualTo("Elija la forma de pago");
        assertThat(OpcionPago.accion(OpcionPago.porDefecto(conQr, FormaPago.EFECTIVO)))
                .isEqualTo("Registrar venta en efectivo");
        assertThat(OpcionPago.accion(mercadoPago.get(0))).isEqualTo("Cobrar con QR");
        assertThat(OpcionPago.accion(mercadoPago.get(1))).isEqualTo("Registrar venta con Mercado Pago (manual)");
        assertThat(OpcionPago.accion(OpcionPago.de(FormaPago.MERCADO_PAGO)))
                .isEqualTo("Registrar venta con Mercado Pago");
        assertThat(OpcionPago.accion(OpcionPago.de(FormaPago.TARJETA_DEBITO)))
                .isEqualTo("Registrar venta con tarjeta de débito");
        assertThat(OpcionPago.accion(OpcionPago.de(FormaPago.TRANSFERENCIA)))
                .isEqualTo("Registrar venta con transferencia");
    }

    @Test
    @DisplayName("la forma de pago por defecto Mercado Pago es con QR si está disponible")
    void porDefecto() {
        List<OpcionPago> conQr = OpcionPago.delPuntoDeVenta(true);

        assertThat(OpcionPago.porDefecto(conQr, FormaPago.MERCADO_PAGO).conQr()).isTrue();
        assertThat(OpcionPago.porDefecto(conQr, FormaPago.TRANSFERENCIA).formaPago())
                .isEqualTo(FormaPago.TRANSFERENCIA);
        // Cuenta corriente no se ofrece en el punto de venta: queda efectivo.
        assertThat(OpcionPago.porDefecto(conQr, FormaPago.CUENTA_CORRIENTE).formaPago())
                .isEqualTo(FormaPago.EFECTIVO);
        assertThat(OpcionPago.porDefecto(conQr, null).efectivo()).isTrue();
    }

}
