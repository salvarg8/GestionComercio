package org.gestionComercio.controller.cuentaproveedor;

import org.gestionComercio.dto.cuentaproveedor.MovimientoProveedorDto;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.TipoMovimientoProveedor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CuentaProveedorFormatoTest {

    private static final LocalDate HOY = LocalDate.of(2026, 9, 10);

    private static MovimientoProveedorDto movimiento(TipoMovimientoProveedor tipo, String importe,
                                                     LocalDate vencimiento, String pendiente, boolean conCaja,
                                                     boolean anulado) {
        return new MovimientoProveedorDto(1L, tipo, LocalDateTime.now(), "x", new BigDecimal(importe), vencimiento,
                conCaja ? FormaPago.EFECTIVO : null, conCaja, anulado,
                pendiente == null ? null : new BigDecimal(pendiente), BigDecimal.ZERO, "Ana");
    }

    private static String estado(LocalDate vencimiento, String pendiente) {
        return CuentaProveedorFormato.estado(
                movimiento(TipoMovimientoProveedor.COMPRA, "100", vencimiento, pendiente, false, false), HOY);
    }

    @Test
    @DisplayName("Estado de cada deuda: pagada, pendiente, vencida (desde el día siguiente) y en parte")
    void estados() {
        assertThat(estado(HOY.minusDays(1), "0")).isEqualTo("Pagada");
        assertThat(estado(null, "100")).isEqualTo("Pendiente");
        assertThat(estado(HOY, "100")).isEqualTo("Pendiente");
        assertThat(estado(HOY.minusDays(1), "100")).isEqualTo("Vencida");
        assertThat(estado(HOY.minusDays(1), "40")).startsWith("Vencida: falta ").contains("40,00");
        assertThat(CuentaProveedorFormato.estado(
                movimiento(TipoMovimientoProveedor.PAGO, "-100", null, null, false, true), HOY)).isEqualTo("Anulado");
        assertThat(CuentaProveedorFormato.estado(
                movimiento(TipoMovimientoProveedor.PAGO, "-100", null, null, false, false), HOY)).isNull();
    }

    @Test
    @DisplayName("Sólo se anulan desde la cuenta los pagos y las deudas anteriores que siguen vigentes")
    void anulables() {
        for (TipoMovimientoProveedor tipo : TipoMovimientoProveedor.values()) {
            boolean esperado = tipo == TipoMovimientoProveedor.PAGO || tipo == TipoMovimientoProveedor.DEUDA_ANTERIOR;
            assertThat(CuentaProveedorFormato.anulable(movimiento(tipo, "1", null, null, false, false)))
                    .as(tipo.name()).isEqualTo(esperado);
            assertThat(CuentaProveedorFormato.anulable(movimiento(tipo, "1", null, null, false, true))).isFalse();
        }
    }

    @Test
    @DisplayName("El saldo negativo se muestra a favor")
    void saldos() {
        assertThat(CuentaProveedorFormato.saldo(new BigDecimal("-200"))).contains("200,00").endsWith(" a favor");
        assertThat(CuentaProveedorFormato.valorSaldo(new BigDecimal("0.00"))).isEqualTo("Al día");
        assertThat(CuentaProveedorFormato.importeSugerido(new BigDecimal("-200"))).isEmpty();
        assertThat(CuentaProveedorFormato.leerImporte(
                CuentaProveedorFormato.importeSugerido(new BigDecimal("1500.50")))).isEqualByComparingTo("1500.50");
    }

    @Test
    @DisplayName("El importe vacío no es un error; uno inválido lleva su mensaje")
    void importes() {
        assertThat(CuentaProveedorFormato.leerImporte(" ")).isNull();
        for (String invalido : new String[]{"abc", "0", "-5", "1,005"}) {
            assertThatThrownBy(() -> CuentaProveedorFormato.leerImporte(invalido))
                    .as(invalido).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    @DisplayName("Al anular avisa si vuelve efectivo a la caja")
    void efectosAnulacion() {
        assertThat(CuentaProveedorFormato.efectosAnulacion(
                movimiento(TipoMovimientoProveedor.PAGO, "-100", null, null, true, false))).contains("ingreso en la caja");
        assertThat(CuentaProveedorFormato.efectosAnulacion(
                movimiento(TipoMovimientoProveedor.PAGO, "-100", null, null, false, false)))
                .contains("100,00").contains("No mueve la caja");
    }

}
