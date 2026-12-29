package org.gestionComercio.controller.venta;

import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.dto.venta.PagoVentaDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.enums.EstadoVenta;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.UnidadMedida;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VentaFormatoTest {

    @Test
    @DisplayName("La cantidad y el precio muestran la unidad, salvo en los productos por unidad")
    void cantidadYPrecioConUnidad() {
        assertThat(VentaFormato.cantidad(new BigDecimal("0.250"), UnidadMedida.KILOGRAMO)).isEqualTo("0,25 kg");
        assertThat(VentaFormato.cantidad(new BigDecimal("1500"), UnidadMedida.MILILITRO)).isEqualTo("1500 ml");
        assertThat(VentaFormato.cantidad(new BigDecimal("3"), UnidadMedida.UNIDAD)).isEqualTo("3");
        assertThat(VentaFormato.cantidad(new BigDecimal("3"), null)).isEqualTo("3");

        assertThat(VentaFormato.precioUnitario(new BigDecimal("12000"), UnidadMedida.KILOGRAMO))
                .isEqualTo(VentaFormato.importe(new BigDecimal("12000")) + " /kg");
        assertThat(VentaFormato.precioUnitario(new BigDecimal("1500"), UnidadMedida.UNIDAD))
                .isEqualTo(VentaFormato.importe(new BigDecimal("1500")));
    }

    @Test
    @DisplayName("Mientras se escribe \"0,\" o \"250 k\" la ventana de cantidad no marca error")
    void aMedioEscribir() {
        assertThat(CantidadFraccionadaDialog.aMedioEscribir("0,")).isTrue();
        assertThat(CantidadFraccionadaDialog.aMedioEscribir("250 k")).isTrue();
        assertThat(CantidadFraccionadaDialog.aMedioEscribir("250")).isFalse();
        assertThat(CantidadFraccionadaDialog.aMedioEscribir("3 docenas")).isFalse();
        assertThat(CantidadFraccionadaDialog.ejemplo(UnidadMedida.KILOGRAMO)).isEqualTo("Ej.: 0,250 o 250 g");
    }

    @Test
    @DisplayName("usuario() muestra nombre y login, o sólo el login")
    void usuario() {
        assertThat(VentaFormato.usuario("Ana Pérez", "ana")).isEqualTo("Ana Pérez (ana)");
        assertThat(VentaFormato.usuario("  ", "ana")).isEqualTo("ana");
        assertThat(VentaFormato.usuario(null, null)).isEmpty();
    }

    @Test
    @DisplayName("COM53: un cobro con QR sin pago avisa que la venta no se registró y que se elija otro medio")
    void cobroQrSinVenta() {
        CobroQrDto cancelado = CobroQrDto.builder()
                .estado(EstadoCobroQr.CANCELADO).importe(new BigDecimal("2000")).build();
        CobroQrDto vencido = CobroQrDto.builder()
                .estado(EstadoCobroQr.VENCIDO).importe(new BigDecimal("2000")).build();

        assertThat(VentaFormato.cobroQrSinVenta(cancelado))
                .startsWith("Se canceló el cobro con QR de " + VentaFormato.importe(new BigDecimal("2000")))
                .contains("La venta NO se registró")
                .contains("elija otro medio de pago");
        assertThat(VentaFormato.cobroQrSinVenta(vencido))
                .contains("terminó sin pago (vencido)")
                .contains("La venta NO se registró");
    }

    @Test
    @DisplayName("Cada estado tiene su estilo")
    void estiloEstado() {
        assertThat(VentaFormato.estiloEstado(EstadoVenta.PAGADA)).isEqualTo("estado-activo");
        assertThat(VentaFormato.estiloEstado(EstadoVenta.PENDIENTE)).isEqualTo("movimiento-ajuste");
        assertThat(VentaFormato.estiloEstado(EstadoVenta.CANCELADA)).isEqualTo("stock-bajo");
        assertThat(VentaFormato.estiloEstado(EstadoVenta.ANULADA)).isEqualTo("stock-bajo");
    }

    @Test
    @DisplayName("Sólo se anulan ventas pagadas o pendientes, y las anuladas no suman al importe")
    void anulacion() {
        assertThat(VentaFormato.anulable(EstadoVenta.PAGADA)).isTrue();
        assertThat(VentaFormato.anulable(EstadoVenta.PENDIENTE)).isTrue();
        assertThat(VentaFormato.anulable(EstadoVenta.ANULADA)).isFalse();
        assertThat(VentaFormato.anulable(EstadoVenta.CANCELADA)).isFalse();

        assertThat(VentaFormato.sumaAlImporte(EstadoVenta.PAGADA)).isTrue();
        assertThat(VentaFormato.sumaAlImporte(EstadoVenta.ANULADA)).isFalse();
        assertThat(VentaFormato.sumaAlImporte(EstadoVenta.CANCELADA)).isFalse();
    }

    @Test
    @DisplayName("efectosAnulacion() avisa del egreso de caja sólo en ventas en efectivo")
    void efectosAnulacion() {
        assertThat(VentaFormato.efectosAnulacion(FormaPago.EFECTIVO, new BigDecimal("1500")))
                .contains("vuelven al stock").contains("egreso de " + VentaFormato.importe(new BigDecimal("1500")));
        assertThat(VentaFormato.efectosAnulacion(FormaPago.TARJETA_DEBITO, new BigDecimal("1500")))
                .contains("vuelven al stock").contains("ningún movimiento de caja").contains("por fuera del sistema");
    }

    @Test
    @DisplayName("COM59: anular en cuenta corriente avisa que se descuenta la deuda y lo pagado queda como saldo a favor")
    void efectosAnulacionCuentaCorriente() {
        assertThat(VentaFormato.efectosAnulacion(FormaPago.CUENTA_CORRIENTE, new BigDecimal("1500")))
                .contains("vuelven al stock")
                .contains("ningún movimiento de caja")
                .contains("Se descuentan " + VentaFormato.importe(new BigDecimal("1500")) + " de la cuenta corriente")
                .contains("saldo a favor")
                .doesNotContain("por fuera del sistema");
        assertThat(VentaFormato.efectosAnulacion(FormaPago.CUENTA_CORRIENTE, BigDecimal.ZERO))
                .doesNotContain("cuenta corriente");
    }

    @Test
    @DisplayName("COM59: al vender en cuenta corriente se informa a qué cuenta se cargó y si la cubrió el saldo a favor")
    void cargaCuentaCorriente() {
        VentaDto pendiente = VentaDto.builder().formaPago(FormaPago.CUENTA_CORRIENTE)
                .clienteNombre("Gómez, Juan").estadoVenta(EstadoVenta.PENDIENTE).total(new BigDecimal("1500")).build();
        VentaDto cubierta = VentaDto.builder().formaPago(FormaPago.CUENTA_CORRIENTE)
                .clienteNombre("Gómez, Juan").estadoVenta(EstadoVenta.PAGADA).total(new BigDecimal("1500")).build();
        VentaDto efectivo = VentaDto.builder().formaPago(FormaPago.EFECTIVO)
                .estadoVenta(EstadoVenta.PAGADA).total(new BigDecimal("1500")).build();

        assertThat(VentaFormato.cargaCuentaCorriente(pendiente))
                .isEqualTo("Se cargó a la cuenta corriente de Gómez, Juan.");
        assertThat(VentaFormato.cargaCuentaCorriente(cubierta))
                .isEqualTo("Se cargó a la cuenta corriente de Gómez, Juan. "
                        + "El saldo a favor del cliente la cubrió: quedó pagada.");
        assertThat(VentaFormato.cargaCuentaCorriente(efectivo)).isNull();
    }

    @Test
    @DisplayName("efectosAnulacion() informa el reembolso por Mercado Pago de un cobro con QR y la devolución por fuera del manual")
    void efectosAnulacionMercadoPago() {
        BigDecimal total = new BigDecimal("2800");
        CobroQrDto acreditado = CobroQrDto.builder().id(1L).estado(EstadoCobroQr.ACREDITADO).importe(total).build();
        CobroQrDto reembolsado = CobroQrDto.builder().id(1L).estado(EstadoCobroQr.REEMBOLSADO).importe(total).build();

        assertThat(VentaFormato.efectosAnulacion(FormaPago.MERCADO_PAGO, total, acreditado))
                .contains("Se devolverán " + VentaFormato.importe(total))
                .contains("reembolso total")
                .contains("ningún movimiento de caja");
        assertThat(VentaFormato.efectosAnulacion(FormaPago.MERCADO_PAGO, total, reembolsado))
                .contains("no se pide otro");
        assertThat(VentaFormato.efectosAnulacion(FormaPago.MERCADO_PAGO, total, null))
                .contains("sin verificar").contains("por fuera del sistema");
    }

    @Test
    @DisplayName("resultadoReembolso() sólo da por hecho el reembolso que Mercado Pago confirmó")
    void resultadoReembolso() {
        CobroQrDto cobro = CobroQrDto.builder().id(1L).importe(new BigDecimal("2800")).build();

        cobro.setEstado(EstadoCobroQr.REEMBOLSADO);
        assertThat(VentaFormato.resultadoReembolso(cobro).hecho()).isTrue();

        cobro.setEstado(EstadoCobroQr.REEMBOLSO_EN_PROCESO);
        assertThat(VentaFormato.resultadoReembolso(cobro)).satisfies(r -> {
            assertThat(r.hecho()).isFalse();
            assertThat(r.mensaje()).contains("todavía no lo confirmó").contains("no se reembolsa dos veces");
        });

        cobro.setEstado(EstadoCobroQr.ACREDITADO);
        cobro.setMensaje("Mercado Pago no hizo el reembolso: saldo insuficiente.");
        assertThat(VentaFormato.resultadoReembolso(cobro)).satisfies(r -> {
            assertThat(r.hecho()).isFalse();
            assertThat(r.mensaje()).contains("sigue sin devolver").contains("saldo insuficiente")
                    .contains("Vuelva a pedirlo");
        });

        assertThat(VentaFormato.reembolsoNoEnviado(cobro, "Sin conexión").mensaje())
                .contains("Sin conexión").contains("reembolso pendiente");

        VentaDto anulada = VentaDto.builder().cobroQr(CobroQrDto.builder()
                .estado(EstadoCobroQr.REEMBOLSO_EN_PROCESO).build()).build();
        assertThat(VentaFormato.reembolsoPorEnviar(anulada)).isTrue();
        assertThat(VentaFormato.reembolsoPorEnviar(VentaDto.builder().build())).isFalse();
    }

    @Test
    @DisplayName("leerImporte() acepta vacío y formatos comunes, y rechaza lo inválido")
    void leerImporte() {
        assertThat(VentaFormato.leerImporte("", "X")).isNull();
        assertThat(VentaFormato.leerImporte("$ 1.234,50", "X")).isEqualByComparingTo("1234.50");
        assertThatThrownBy(() -> VentaFormato.leerImporte("99999999999", "X")).hasMessageContaining("máximo");
    }

    @Test
    @DisplayName("Al anular un pago combinado, el efectivo vuelve por la caja y el resto por fuera")
    void anulacionCombinada() {
        String efectos = VentaFormato.efectosAnulacionCombinada(List.of(
                new PagoVentaDto(FormaPago.EFECTIVO, new BigDecimal("1000")),
                new PagoVentaDto(FormaPago.TRANSFERENCIA, new BigDecimal("500"))));

        assertThat(efectos)
                .contains("egreso de " + VentaFormato.importe(new BigDecimal("1000")))
                .contains("devolver " + VentaFormato.importe(new BigDecimal("500")) + " (transferencia)");

        assertThat(VentaFormato.efectosAnulacionCombinada(List.of(
                new PagoVentaDto(FormaPago.TARJETA_DEBITO, BigDecimal.ONE),
                new PagoVentaDto(FormaPago.TRANSFERENCIA, BigDecimal.ONE))))
                .contains("No se registra ningún movimiento de caja");
    }
}
