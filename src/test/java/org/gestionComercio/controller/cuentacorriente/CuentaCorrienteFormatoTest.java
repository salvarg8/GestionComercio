package org.gestionComercio.controller.cuentacorriente;

import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.cuentacorriente.MovimientoCuentaCorrienteDto;
import org.gestionComercio.enums.EstadoVenta;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.TipoMovimientoCuentaCorriente;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CuentaCorrienteFormatoTest {

    private static String pesos(String importe) {
        return CuentaCorrienteFormato.importe(new BigDecimal(importe));
    }

    private static MovimientoCuentaCorrienteDto movimiento(TipoMovimientoCuentaCorriente tipo, String importe) {
        return MovimientoCuentaCorrienteDto.builder()
                .id(1L)
                .tipo(tipo)
                .fecha(LocalDateTime.of(2026, 12, 18, 10, 30))
                .importe(new BigDecimal(importe))
                .build();
    }

    private static MovimientoCuentaCorrienteDto venta(EstadoVenta estado) {
        MovimientoCuentaCorrienteDto venta = movimiento(TipoMovimientoCuentaCorriente.VENTA, "1000");
        venta.setVentaEstado(estado);
        return venta;
    }

    private static MovimientoCuentaCorrienteDto pago(FormaPago formaPago, Long cajaId) {
        MovimientoCuentaCorrienteDto pago = movimiento(TipoMovimientoCuentaCorriente.PAGO, "-500");
        pago.setFormaPago(formaPago);
        pago.setCajaId(cajaId);
        return pago;
    }

    @Test
    @DisplayName("El saldo se lee como deuda, saldo a favor o al día")
    void saldo() {
        assertThat(CuentaCorrienteFormato.saldo(new BigDecimal("1500"))).isEqualTo(pesos("1500"));
        assertThat(CuentaCorrienteFormato.saldo(new BigDecimal("-200"))).isEqualTo(pesos("200") + " a favor");
        assertThat(CuentaCorrienteFormato.saldo(null)).isEqualTo(pesos("0"));

        assertThat(CuentaCorrienteFormato.tituloSaldo(new BigDecimal("1500"))).isEqualTo("Debe");
        assertThat(CuentaCorrienteFormato.tituloSaldo(new BigDecimal("-200"))).isEqualTo("Saldo a favor");
        assertThat(CuentaCorrienteFormato.tituloSaldo(BigDecimal.ZERO)).isEqualTo("Saldo");

        assertThat(CuentaCorrienteFormato.valorSaldo(new BigDecimal("-200"))).isEqualTo(pesos("200"));
        assertThat(CuentaCorrienteFormato.valorSaldo(BigDecimal.ZERO)).isEqualTo("Al día");

        assertThat(CuentaCorrienteFormato.estiloSaldo(new BigDecimal("1"))).isEqualTo("tarjeta-peligro");
        assertThat(CuentaCorrienteFormato.estiloSaldo(new BigDecimal("-1"))).isEqualTo("tarjeta-destacada");
        assertThat(CuentaCorrienteFormato.estiloSaldo(BigDecimal.ZERO)).isNull();
    }

    @Test
    @DisplayName("Lo que suma deuda va al Debe y lo que la descuenta al Haber, sin signo")
    void debeYHaber() {
        MovimientoCuentaCorrienteDto venta = venta(EstadoVenta.PENDIENTE);
        MovimientoCuentaCorrienteDto pago = pago(FormaPago.EFECTIVO, 1L);

        assertThat(CuentaCorrienteFormato.debe(venta)).isEqualTo(pesos("1000"));
        assertThat(CuentaCorrienteFormato.haber(venta)).isEmpty();
        assertThat(CuentaCorrienteFormato.debe(pago)).isEmpty();
        assertThat(CuentaCorrienteFormato.haber(pago)).isEqualTo(pesos("500"));
    }

    @Test
    @DisplayName("La fila de una venta muestra su estado; la de un pago, si fue anulado")
    void estado() {
        assertThat(CuentaCorrienteFormato.estado(venta(EstadoVenta.PENDIENTE))).isEqualTo("Pendiente");
        assertThat(CuentaCorrienteFormato.estiloEstado(venta(EstadoVenta.PENDIENTE))).isEqualTo("movimiento-ajuste");
        assertThat(CuentaCorrienteFormato.estiloEstado(venta(EstadoVenta.PAGADA))).isEqualTo("estado-activo");

        MovimientoCuentaCorrienteDto pago = pago(FormaPago.TRANSFERENCIA, null);
        assertThat(CuentaCorrienteFormato.estado(pago)).isNull();
        assertThat(CuentaCorrienteFormato.anulable(pago)).isTrue();
        assertThat(CuentaCorrienteFormato.tieneComprobante(pago)).isTrue();

        pago.setAnulado(true);
        assertThat(CuentaCorrienteFormato.estado(pago)).isEqualTo("Anulado");
        assertThat(CuentaCorrienteFormato.anulable(pago)).isFalse();
        assertThat(CuentaCorrienteFormato.tieneComprobante(pago)).isTrue();

        assertThat(CuentaCorrienteFormato.anulable(venta(EstadoVenta.PENDIENTE))).isFalse();
        assertThat(CuentaCorrienteFormato.tieneComprobante(venta(EstadoVenta.PENDIENTE))).isFalse();
    }

    @Test
    @DisplayName("El resumen cuenta las ventas pendientes y muestra el último pago vigente")
    void resumen() {
        MovimientoCuentaCorrienteDto anulado = pago(FormaPago.EFECTIVO, 1L);
        anulado.setImporte(new BigDecimal("-900"));
        anulado.setAnulado(true);

        List<MovimientoCuentaCorrienteDto> historial = List.of(venta(EstadoVenta.PENDIENTE),
                venta(EstadoVenta.PAGADA), venta(EstadoVenta.PENDIENTE), pago(FormaPago.EFECTIVO, 1L), anulado);

        assertThat(CuentaCorrienteFormato.ventasPendientes(historial)).isEqualTo("2 ventas pendientes");
        assertThat(CuentaCorrienteFormato.ventasPendientes(List.of(venta(EstadoVenta.PENDIENTE))))
                .isEqualTo("1 venta pendiente");
        assertThat(CuentaCorrienteFormato.ventasPendientes(List.of())).isEqualTo("Sin ventas pendientes");

        assertThat(CuentaCorrienteFormato.ultimoPago(historial)).startsWith(pesos("500") + " el ");
        assertThat(CuentaCorrienteFormato.ultimoPago(List.of(anulado))).isEqualTo("Sin pagos");
    }

    @Test
    @DisplayName("El pago propone la deuda, valida el importe y calcula el saldo que queda")
    void pago() {
        assertThat(CuentaCorrienteFormato.importeSugerido(new BigDecimal("1500.50"))).isEqualTo("1500,50");
        assertThat(CuentaCorrienteFormato.importeSugerido(new BigDecimal("-10"))).isEmpty();
        assertThat(CuentaCorrienteFormato.importeSugerido(BigDecimal.ZERO)).isEmpty();

        assertThat(CuentaCorrienteFormato.errorImporte(null)).isNotNull();
        assertThat(CuentaCorrienteFormato.errorImporte(BigDecimal.ZERO)).contains("mayor que cero");
        assertThat(CuentaCorrienteFormato.errorImporte(new BigDecimal("1.234"))).contains("dos decimales");
        assertThat(CuentaCorrienteFormato.errorImporte(new BigDecimal("99999999999"))).contains("máximo");
        assertThat(CuentaCorrienteFormato.errorImporte(new BigDecimal("1500.50"))).isNull();

        assertThat(CuentaCorrienteFormato.saldoDespuesDelPago(new BigDecimal("1000"), new BigDecimal("1200")))
                .isEqualByComparingTo("-200");

        assertThat(CuentaCorrienteFormato.formasDePago()).doesNotContain(FormaPago.CUENTA_CORRIENTE);
    }

    @Test
    @DisplayName("Avisa qué pasa con la caja al pagar y al anular un pago")
    void efectos() {
        assertThat(CuentaCorrienteFormato.efectosPago(FormaPago.EFECTIVO)).contains("caja");
        assertThat(CuentaCorrienteFormato.efectosPago(FormaPago.MERCADO_PAGO)).contains("QR");
        assertThat(CuentaCorrienteFormato.efectosPago(FormaPago.TRANSFERENCIA)).isEqualTo("No mueve la caja.");

        assertThat(CuentaCorrienteFormato.efectosAnulacion(pago(FormaPago.EFECTIVO, 7L)))
                .contains("vuelve a deber " + pesos("500"))
                .contains("Se devuelven " + pesos("500") + " en efectivo");
        assertThat(CuentaCorrienteFormato.efectosAnulacion(pago(FormaPago.EFECTIVO, null)))
                .contains("por fuera del sistema");
        assertThat(CuentaCorrienteFormato.efectosAnulacion(pago(FormaPago.TRANSFERENCIA, null)))
                .contains("por fuera del sistema");

        assertThat(CuentaCorrienteFormato.pagoAnulado(pago(FormaPago.EFECTIVO, 7L))).contains("en caja");
        assertThat(CuentaCorrienteFormato.pagoAnulado(pago(FormaPago.TRANSFERENCIA, null)))
                .contains("volvió a sumar");
    }

    @Test
    @DisplayName("El límite de crédito: sin límite, sin crédito o el importe, con lo disponible o lo excedido")
    void limiteYDisponible() {
        assertThat(CuentaCorrienteFormato.limite(null)).isEqualTo("Sin límite");
        assertThat(CuentaCorrienteFormato.limite(BigDecimal.ZERO)).isEqualTo("Sin crédito");
        assertThat(CuentaCorrienteFormato.limite(new BigDecimal("10000"))).isEqualTo(pesos("10000"));

        assertThat(CuentaCorrienteFormato.disponible(null, new BigDecimal("500"))).isEmpty();
        assertThat(CuentaCorrienteFormato.disponible(new BigDecimal("10000"), new BigDecimal("8000")))
                .isEqualTo("Disponible: " + pesos("2000"));
        assertThat(CuentaCorrienteFormato.disponible(new BigDecimal("1000"), new BigDecimal("-500")))
                .isEqualTo("Disponible: " + pesos("1500"));
        assertThat(CuentaCorrienteFormato.disponible(new BigDecimal("1000"), new BigDecimal("1500")))
                .isEqualTo("Excedido en " + pesos("500"));
    }

    @Test
    @DisplayName("El archivo del resumen lleva el cliente sin acentos ni espacios y la fecha hasta")
    void nombreArchivoResumen() {
        ClienteDto cliente = ClienteDto.builder().nombre("María José").apellido("Núñez").build();
        assertThat(CuentaCorrienteFormato.nombreArchivoResumen(cliente, java.time.LocalDate.of(2026, 12, 23)))
                .isEqualTo("Resumen-cuenta_Nunez-Maria-Jose_2026-12-23.pdf");
    }

    @Test
    @DisplayName("El período del resumen necesita fecha hasta y no puede estar al revés; desde es opcional")
    void periodoDelResumen() {
        java.time.LocalDate hoy = java.time.LocalDate.of(2026, 12, 23);
        assertThat(ResumenCuentaDialog.error(null, hoy)).isNull();
        assertThat(ResumenCuentaDialog.error(hoy.withDayOfMonth(1), hoy)).isNull();
        assertThat(ResumenCuentaDialog.error(hoy, null)).contains("hasta");
        assertThat(ResumenCuentaDialog.error(hoy.plusDays(1), hoy)).contains("posterior");
    }

    @Test
    @DisplayName("El porcentaje de recargo: mayor que cero, hasta 100 y con hasta dos decimales")
    void errorPorcentaje() {
        assertThat(CuentaCorrienteFormato.errorPorcentaje(new BigDecimal("5"))).isNull();
        assertThat(CuentaCorrienteFormato.errorPorcentaje(new BigDecimal("100"))).isNull();
        assertThat(CuentaCorrienteFormato.errorPorcentaje(new BigDecimal("2.55"))).isNull();
        assertThat(CuentaCorrienteFormato.errorPorcentaje(null)).isNotNull();
        assertThat(CuentaCorrienteFormato.errorPorcentaje(BigDecimal.ZERO)).contains("mayor que cero");
        assertThat(CuentaCorrienteFormato.errorPorcentaje(new BigDecimal("100.5"))).contains("100");
        assertThat(CuentaCorrienteFormato.errorPorcentaje(new BigDecimal("1.234"))).contains("decimales");
    }

    @Test
    @DisplayName("La vista previa del recargo redondea a centavos y suma al saldo")
    void calculoDelRecargo() {
        org.gestionComercio.dto.cuentacorriente.RecargoCuentaCorrienteDto recargo =
                org.gestionComercio.dto.cuentacorriente.RecargoCuentaCorrienteDto.calcular(
                        new BigDecimal("13680.00"), new BigDecimal("5"));
        assertThat(recargo.importe()).isEqualByComparingTo("684.00");
        assertThat(recargo.saldoDespues()).isEqualByComparingTo("14364.00");

        MovimientoCuentaCorrienteDto aplicado = MovimientoCuentaCorrienteDto.builder()
                .importe(recargo.importe()).saldo(recargo.saldoDespues()).build();
        assertThat(CuentaCorrienteFormato.recargoAplicado(aplicado))
                .isEqualTo("Se aplicó un recargo de " + pesos("684") + ". Ahora debe " + pesos("14364") + ".");
    }

    @Test
    @DisplayName("El archivo del recibo lleva su número")
    void nombreArchivo() {
        assertThat(CuentaCorrienteFormato.nombreArchivo(12L)).isEqualTo("Recibo-00000012");
    }
}
