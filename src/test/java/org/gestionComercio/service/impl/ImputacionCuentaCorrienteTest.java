package org.gestionComercio.service.impl;

import org.gestionComercio.dto.cuentacorriente.MovimientoImputable;
import org.gestionComercio.entity.Cliente;
import org.gestionComercio.entity.MovimientoCuentaCorriente;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.entity.Venta;
import org.gestionComercio.enums.EstadoVenta;
import org.gestionComercio.enums.FormaPago;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ImputacionCuentaCorrienteTest {

    private Cliente cliente;
    private Usuario usuario;

    /** El libro, en el orden en que se registró; cada movimiento recibe el id siguiente. */
    private List<MovimientoCuentaCorriente> libro;
    private long siguienteId;

    @BeforeEach
    void setUp() {
        cliente = Cliente.builder().id(1L).nombre("Juan").apellido("García").build();
        usuario = Usuario.builder().id(5L).usuario("admin").nombre("Ana").apellido("Pérez").build();
        libro = new ArrayList<>();
        siguienteId = 100;
    }

    private MovimientoCuentaCorriente registrar(MovimientoCuentaCorriente movimiento) {
        movimiento.setId(siguienteId++);
        libro.add(movimiento);
        return movimiento;
    }

    private MovimientoCuentaCorriente venta(long ventaId, String total) {
        Venta venta = Venta.builder()
                .id(ventaId)
                .formaPago(FormaPago.CUENTA_CORRIENTE)
                .estadoVenta(EstadoVenta.PENDIENTE)
                .cliente(cliente)
                .total(new BigDecimal(total))
                .build();
        return registrar(MovimientoCuentaCorriente.venta(venta, "Venta " + ventaId, usuario));
    }

    private MovimientoCuentaCorriente pago(String importe) {
        return registrar(MovimientoCuentaCorriente.pago(
                cliente, new BigDecimal(importe), FormaPago.EFECTIVO, "Pago", usuario));
    }

    private MovimientoCuentaCorriente devolucion(long ventaId, String importe) {
        Venta venta = Venta.builder().id(ventaId).formaPago(FormaPago.CUENTA_CORRIENTE).cliente(cliente).build();
        return registrar(MovimientoCuentaCorriente.devolucion(venta, new BigDecimal(importe), "Devolución", usuario));
    }

    private MovimientoCuentaCorriente recargo(String importe) {
        return registrar(MovimientoCuentaCorriente.recargo(cliente, new BigDecimal(importe), "Recargo", usuario));
    }

    private MovimientoCuentaCorriente anular(MovimientoCuentaCorriente original) {
        return registrar(MovimientoCuentaCorriente.anular(original, "Anulación", usuario));
    }

    private ImputacionCuentaCorriente.Resultado imputar() {
        return ImputacionCuentaCorriente.imputar(libro.stream().map(MovimientoImputable::de).toList());
    }

    @Test
    @DisplayName("sin pagos, todas las ventas quedan pendientes por su total")
    void sinPagos() {

        venta(1, "1000");
        venta(2, "500");

        ImputacionCuentaCorriente.Resultado r = imputar();

        assertThat(r.pendientes()).containsExactly(1L, 2L);
        assertThat(r.pagadas()).isEmpty();
        assertThat(r.pendientePorVenta().get(1L)).isEqualByComparingTo("1000");
        assertThat(r.saldoAFavor()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("lo devuelto achica la deuda de su venta y no paga otra; si ya estaba pagada, queda a favor")
    void devoluciones() {

        venta(1, "1000");
        venta(2, "500");
        devolucion(2, "200");

        ImputacionCuentaCorriente.Resultado r = imputar();

        assertThat(r.pendientePorVenta().get(1L)).isEqualByComparingTo("1000");
        assertThat(r.pendientePorVenta().get(2L)).isEqualByComparingTo("300");
        assertThat(r.saldoAFavor()).isEqualByComparingTo("0");

        pago("1300");
        assertThat(imputar().pagadas()).containsExactly(1L, 2L);

        devolucion(1, "400");
        r = imputar();
        assertThat(r.pagadas()).containsExactly(1L, 2L);
        assertThat(r.saldoAFavor()).isEqualByComparingTo("400");
    }

    @Test
    @DisplayName("un pago parcial cancela primero la venta más vieja y deja a cuenta la siguiente")
    void pagoParcialALaMasVieja() {

        venta(1, "1000");
        venta(2, "500");
        venta(3, "300");
        pago("1200");

        ImputacionCuentaCorriente.Resultado r = imputar();

        assertThat(r.pagadas()).containsExactly(1L);
        assertThat(r.pendientes()).containsExactly(2L, 3L);
        assertThat(r.pendientePorVenta().get(2L)).isEqualByComparingTo("300");
        assertThat(r.pendientePorVenta().get(3L)).isEqualByComparingTo("300");
        assertThat(r.saldoAFavor()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("la venta pasa a pagada sólo cuando queda cubierta por completo, con varios pagos")
    void variosPagosCubrenUnaVenta() {

        venta(1, "1000");
        pago("400");

        assertThat(imputar().pendientes()).containsExactly(1L);

        pago("599.99");

        assertThat(imputar().pendientePorVenta().get(1L)).isEqualByComparingTo("0.01");

        pago("0.01");

        assertThat(imputar().pagadas()).containsExactly(1L);
        assertThat(imputar().saldoAFavor()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("lo que sobra queda como saldo a favor y cubre las ventas siguientes")
    void saldoAFavorParaLasProximasDeudas() {

        venta(1, "1000");
        pago("1500");

        ImputacionCuentaCorriente.Resultado r = imputar();
        assertThat(r.pagadas()).containsExactly(1L);
        assertThat(r.saldoAFavor()).isEqualByComparingTo("500");

        venta(2, "300");
        venta(3, "400");

        r = imputar();
        assertThat(r.pagadas()).containsExactly(1L, 2L);
        assertThat(r.pendientes()).containsExactly(3L);
        assertThat(r.pendientePorVenta().get(3L)).isEqualByComparingTo("200");
        assertThat(r.saldoAFavor()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("anular un pago deja pendientes las ventas que ya no alcanza a cubrir")
    void anularPagoVuelveAPendiente() {

        venta(1, "1000");
        venta(2, "500");
        MovimientoCuentaCorriente primero = pago("1000");
        pago("500");

        assertThat(imputar().pagadas()).containsExactly(1L, 2L);

        anular(primero);

        // Queda pagado sólo lo del segundo pago: cubre la venta más vieja a medias.
        ImputacionCuentaCorriente.Resultado r = imputar();
        assertThat(r.pagadas()).isEmpty();
        assertThat(r.pendientePorVenta().get(1L)).isEqualByComparingTo("500");
        assertThat(r.pendientePorVenta().get(2L)).isEqualByComparingTo("500");
    }

    @Test
    @DisplayName("una venta anulada no es deuda: lo que tenía imputado pasa a las siguientes o queda a favor")
    void ventaAnuladaLiberaLoImputado() {

        MovimientoCuentaCorriente vieja = venta(1, "1000");
        venta(2, "500");
        pago("1000");

        assertThat(imputar().pagadas()).containsExactly(1L);

        anular(vieja);

        ImputacionCuentaCorriente.Resultado r = imputar();
        assertThat(r.pendientePorVenta()).containsOnlyKeys(2L);
        assertThat(r.pagadas()).containsExactly(2L);
        assertThat(r.saldoAFavor()).isEqualByComparingTo("500");
    }

    @Test
    @DisplayName("un recargo es deuda en su turno: lo pagado lo cubre según su antigüedad")
    void recargoEnOrden() {

        venta(1, "1000");
        recargo("100");
        venta(2, "500");
        pago("1300");

        ImputacionCuentaCorriente.Resultado r = imputar();

        assertThat(r.pagadas()).containsExactly(1L);
        assertThat(r.pendientePorVenta().get(2L)).isEqualByComparingTo("300");
    }

    @Test
    @DisplayName("el resultado no depende del orden en que llegan los movimientos")
    void ordenDeLlegada() {

        venta(1, "1000");
        venta(2, "500");
        pago("1200");

        Collections.reverse(libro);

        ImputacionCuentaCorriente.Resultado r = imputar();
        assertThat(r.pagadas()).containsExactly(1L);
        assertThat(r.pendientePorVenta().get(2L)).isEqualByComparingTo("300");
    }

    @Test
    @DisplayName("lo pendiente menos el saldo a favor es el saldo del libro")
    void cuadraConElSaldo() {

        venta(1, "1000");
        MovimientoCuentaCorriente p = pago("300");
        recargo("50");
        venta(2, "700");
        anular(p);
        pago("2500");

        ImputacionCuentaCorriente.Resultado r = imputar();

        BigDecimal saldo = libro.stream().map(MovimientoCuentaCorriente::getImporte)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal pendiente = r.pendientePorVenta().values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);

        assertThat(pendiente.subtract(r.saldoAFavor())).isEqualByComparingTo(saldo);
        assertThat(saldo).isEqualByComparingTo("-750");
    }

}
