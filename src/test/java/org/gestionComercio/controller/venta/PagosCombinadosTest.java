package org.gestionComercio.controller.venta;

import org.gestionComercio.dto.venta.CreditoDevolucion;
import org.gestionComercio.dto.venta.PagoVentaDto;
import org.gestionComercio.enums.FormaPago;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PagosCombinadosTest {

    private final PagosCombinados pagos = new PagosCombinados(new BigDecimal("1000.50"));

    @Test
    @DisplayName("Sin importe, el pago cubre todo lo que falta")
    void completaConLoQueFalta() {
        pagos.agregar(FormaPago.EFECTIVO, "400");
        assertThat(pagos.falta()).isEqualByComparingTo("600.50");
        assertThat(pagos.completo()).isFalse();

        pagos.agregar(FormaPago.TARJETA_DEBITO, "");
        assertThat(pagos.completo()).isTrue();
        assertThat(pagos.pagos()).extracting(PagoVentaDto::formaPago)
                .containsExactly(FormaPago.EFECTIVO, FormaPago.TARJETA_DEBITO);
    }

    @Test
    @DisplayName("Rechaza un importe que supera lo que falta, cero, inválido o con el total ya cubierto")
    void rechazos() {
        assertThatThrownBy(() -> pagos.agregar(FormaPago.TRANSFERENCIA, "1000.51")).hasMessageContaining("supera");
        assertThatThrownBy(() -> pagos.agregar(FormaPago.EFECTIVO, "2000")).hasMessageContaining("Paga con");
        assertThatThrownBy(() -> pagos.agregar(FormaPago.EFECTIVO, "0")).hasMessageContaining("mayor que cero");
        assertThatThrownBy(() -> pagos.agregar(FormaPago.EFECTIVO, "abc")).hasMessageContaining("válido");
        assertThatThrownBy(() -> pagos.agregar(null, "1")).hasMessageContaining("forma de pago");
        assertThat(pagos.pagos()).isEmpty();

        pagos.agregar(FormaPago.EFECTIVO, "");
        assertThatThrownBy(() -> pagos.agregar(FormaPago.EFECTIVO, "1")).hasMessageContaining("ya está cubierto");
    }

    @Test
    @DisplayName("El efectivo se junta en un pago; dos tarjetas quedan aparte; quitar devuelve lo que falta")
    void juntarYQuitar() {
        pagos.agregar(FormaPago.EFECTIVO, "100");
        pagos.agregar(FormaPago.TARJETA_CREDITO, "200");
        pagos.agregar(FormaPago.TARJETA_CREDITO, "300");
        pagos.agregar(FormaPago.EFECTIVO, "50");

        assertThat(pagos.pagos()).hasSize(3);
        assertThat(pagos.efectivo()).isEqualByComparingTo("150");

        pagos.quitar(1);
        assertThat(pagos.falta()).isEqualByComparingTo("550.50");
    }

    @Test
    @DisplayName("El crédito de una devolución cubre hasta lo que falta y se usa una sola vez")
    void credito() {
        CreditoDevolucion chico = new CreditoDevolucion(7L, new BigDecimal("300.00"), "Consumidor final");
        CreditoDevolucion grande = new CreditoDevolucion(8L, new BigDecimal("5000.00"), "Consumidor final");

        pagos.usarCredito(chico);
        assertThat(pagos.falta()).isEqualByComparingTo("700.50");
        assertThatThrownBy(() -> pagos.usarCredito(chico)).hasMessageContaining("N° 7 ya está");

        pagos.usarCredito(grande);
        assertThat(pagos.completo()).isTrue();
        assertThat(pagos.pagos().get(1)).isEqualTo(
                new PagoVentaDto(FormaPago.CREDITO_DEVOLUCION, new BigDecimal("700.50"), 8L));

        CreditoDevolucion otro = new CreditoDevolucion(9L, BigDecimal.TEN, "Consumidor final");
        assertThatThrownBy(() -> pagos.usarCredito(otro)).hasMessageContaining("ya está cubierto");
    }

    @Test
    @DisplayName("El vuelto sale de la parte en efectivo")
    void vuelto() {
        pagos.agregar(FormaPago.EFECTIVO, "400");
        pagos.agregar(FormaPago.TRANSFERENCIA, "");

        assertThat(pagos.vuelto()).isNull();
        pagos.recibir("500");
        assertThat(pagos.vuelto()).isEqualByComparingTo("100");
        assertThatThrownBy(() -> pagos.recibir("399")).hasMessageContaining("faltan");
        assertThat(pagos.vuelto()).isNull();
    }

    @Test
    @DisplayName("Sin efectivo no hay vuelto")
    void sinEfectivo() {
        pagos.agregar(FormaPago.TRANSFERENCIA, "");
        pagos.recibir("5000");
        assertThat(pagos.vuelto()).isNull();
    }

    @Test
    @DisplayName("El importe propuesto se puede volver a leer")
    void importeEditable() {
        for (String valor : new String[]{"1500", "1500.5", "0.05", "1000000"}) {
            BigDecimal importe = new BigDecimal(valor);
            assertThat(VentaFormato.leerImporte(PagoCombinadoDialog.importeEditable(importe), "x"))
                    .isEqualByComparingTo(importe);
        }
    }
}
