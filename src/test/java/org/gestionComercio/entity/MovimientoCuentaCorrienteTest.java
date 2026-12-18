package org.gestionComercio.entity;

import org.gestionComercio.enums.EstadoVenta;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.TipoMovimientoCuentaCorriente;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MovimientoCuentaCorrienteTest {

    private Cliente cliente;
    private Usuario usuario;

    @BeforeEach
    void setUp() {
        cliente = Cliente.builder().id(1L).nombre("Juan").apellido("García").build();
        usuario = Usuario.builder().id(5L).usuario("admin").nombre("Ana").apellido("Pérez").build();
    }

    private Venta venta(String total) {
        return Venta.builder()
                .id(10L)
                .formaPago(FormaPago.CUENTA_CORRIENTE)
                .estadoVenta(EstadoVenta.PENDIENTE)
                .cliente(cliente)
                .total(new BigDecimal(total))
                .build();
    }

    private static BigDecimal saldo(List<MovimientoCuentaCorriente> movimientos) {
        return movimientos.stream().map(MovimientoCuentaCorriente::getImporte).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    // ------------------------------------------------------------------
    // Signo de cada tipo
    // ------------------------------------------------------------------

    @Test
    void laVentaSumaElTotalAlClienteDeLaVenta() {

        LocalDateTime antes = LocalDateTime.now();
        Venta venta = venta("1500");

        MovimientoCuentaCorriente m = MovimientoCuentaCorriente.venta(venta, "  Ticket N° 00000001  ", usuario);

        assertThat(m.getTipo()).isEqualTo(TipoMovimientoCuentaCorriente.VENTA);
        assertThat(m.getCliente()).isSameAs(cliente);
        assertThat(m.getVenta()).isSameAs(venta);
        assertThat(m.getImporte()).isEqualByComparingTo("1500");
        assertThat(m.getImporte().scale()).isEqualTo(2);
        assertThat(m.getDescripcion()).isEqualTo("Ticket N° 00000001");
        assertThat(m.getUsuario()).isSameAs(usuario);
        assertThat(m.getFecha()).isAfterOrEqualTo(antes).isBeforeOrEqualTo(LocalDateTime.now());
        assertThat(m.getFormaPago()).isNull();
        assertThat(m.esAnulacion()).isFalse();
    }

    @Test
    void elPagoDescuentaYGuardaLaFormaDePago() {

        MovimientoCuentaCorriente m = MovimientoCuentaCorriente.pago(
                cliente, new BigDecimal("400.5"), FormaPago.EFECTIVO, "Pago", usuario);

        assertThat(m.getTipo()).isEqualTo(TipoMovimientoCuentaCorriente.PAGO);
        assertThat(m.getImporte()).isEqualByComparingTo("-400.50");
        assertThat(m.getFormaPago()).isEqualTo(FormaPago.EFECTIVO);
        assertThat(m.getVenta()).isNull();
    }

    @Test
    void elPagoEnEfectivoGuardaLaCajaALaQueIngreso() {

        Caja caja = Caja.builder().id(3L).build();

        MovimientoCuentaCorriente m = MovimientoCuentaCorriente.pago(
                cliente, new BigDecimal("400"), FormaPago.EFECTIVO, caja, "Pago", usuario);

        assertThat(m.getCaja()).isSameAs(caja);
        assertThat(MovimientoCuentaCorriente.pago(cliente, BigDecimal.TEN, FormaPago.EFECTIVO, "Pago", usuario)
                .getCaja()).isNull();
    }

    @Test
    void soloLosPagosEnEfectivoIngresanAUnaCaja() {

        Caja caja = Caja.builder().id(3L).build();

        assertThatThrownBy(() -> MovimientoCuentaCorriente.pago(
                cliente, BigDecimal.TEN, FormaPago.TRANSFERENCIA, caja, "Pago", usuario))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Sólo los pagos en efectivo ingresan a una caja.");
    }

    @Test
    void elRecargoSumaDeuda() {

        MovimientoCuentaCorriente m = MovimientoCuentaCorriente.recargo(cliente, new BigDecimal("100"), "Recargo 10%", usuario);

        assertThat(m.getTipo()).isEqualTo(TipoMovimientoCuentaCorriente.RECARGO);
        assertThat(m.getImporte()).isEqualByComparingTo("100");
    }

    @Test
    void elSaldoEsLaSumaDelLibro() {

        MovimientoCuentaCorriente venta = MovimientoCuentaCorriente.venta(venta("1000"), "Venta", usuario);
        MovimientoCuentaCorriente pago = MovimientoCuentaCorriente.pago(
                cliente, new BigDecimal("300"), FormaPago.TRANSFERENCIA, "Pago", usuario);
        MovimientoCuentaCorriente recargo = MovimientoCuentaCorriente.recargo(cliente, new BigDecimal("70"), "Recargo", usuario);

        assertThat(saldo(List.of(venta, pago, recargo))).isEqualByComparingTo("770");
    }

    // ------------------------------------------------------------------
    // Anulaciones
    // ------------------------------------------------------------------

    @Test
    void anularUnaVentaDescuentaLoMismoYApuntaALaVentaYAlMovimiento() {

        MovimientoCuentaCorriente venta = MovimientoCuentaCorriente.venta(venta("1000"), "Venta", usuario);

        MovimientoCuentaCorriente anulacion = MovimientoCuentaCorriente.anular(venta, "Anulación", usuario);

        assertThat(anulacion.getTipo()).isEqualTo(TipoMovimientoCuentaCorriente.ANULACION_VENTA);
        assertThat(anulacion.getImporte()).isEqualByComparingTo("-1000");
        assertThat(anulacion.getVenta()).isSameAs(venta.getVenta());
        assertThat(anulacion.getMovimientoAnulado()).isSameAs(venta);
        assertThat(anulacion.esAnulacion()).isTrue();
        assertThat(saldo(List.of(venta, anulacion))).isZero();
    }

    @Test
    void anularUnPagoVuelveASumarLaDeuda() {

        MovimientoCuentaCorriente pago = MovimientoCuentaCorriente.pago(
                cliente, new BigDecimal("300"), FormaPago.EFECTIVO, "Pago", usuario);

        MovimientoCuentaCorriente anulacion = MovimientoCuentaCorriente.anular(pago, "Anulación", usuario);

        assertThat(anulacion.getTipo()).isEqualTo(TipoMovimientoCuentaCorriente.ANULACION_PAGO);
        assertThat(anulacion.getImporte()).isEqualByComparingTo("300");
        assertThat(anulacion.getFormaPago()).isNull();
        assertThat(anulacion.getVenta()).isNull();
    }

    @Test
    void loPagadoDeUnaVentaAnuladaQuedaComoSaldoAFavor() {

        MovimientoCuentaCorriente venta = MovimientoCuentaCorriente.venta(venta("1000"), "Venta", usuario);
        MovimientoCuentaCorriente pago = MovimientoCuentaCorriente.pago(
                cliente, new BigDecimal("400"), FormaPago.EFECTIVO, "Pago", usuario);
        MovimientoCuentaCorriente anulacion = MovimientoCuentaCorriente.anular(venta, "Anulación", usuario);

        assertThat(saldo(List.of(venta, pago, anulacion))).isEqualByComparingTo("-400");
    }

    @Test
    void noSeAnulanAnulacionesNiRecargos() {

        MovimientoCuentaCorriente pago = MovimientoCuentaCorriente.pago(
                cliente, new BigDecimal("300"), FormaPago.EFECTIVO, "Pago", usuario);
        MovimientoCuentaCorriente anulacion = MovimientoCuentaCorriente.anular(pago, "Anulación", usuario);
        MovimientoCuentaCorriente recargo = MovimientoCuentaCorriente.recargo(cliente, BigDecimal.TEN, "Recargo", usuario);

        assertThatThrownBy(() -> MovimientoCuentaCorriente.anular(anulacion, "Otra", usuario))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Sólo se pueden anular ventas y pagos");
        assertThatThrownBy(() -> MovimientoCuentaCorriente.anular(recargo, "Otra", usuario))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("recargo");
    }

    // ------------------------------------------------------------------
    // Datos inválidos
    // ------------------------------------------------------------------

    @Test
    void soloSumanDeudaLasVentasEnCuentaCorrienteNoAnuladasYConCliente() {

        Venta contado = venta("100");
        contado.setFormaPago(FormaPago.EFECTIVO);
        Venta anulada = venta("100");
        anulada.setEstadoVenta(EstadoVenta.ANULADA);
        Venta sinCliente = venta("100");
        sinCliente.setCliente(null);

        assertThatThrownBy(() -> MovimientoCuentaCorriente.venta(contado, "Venta", usuario))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cuenta corriente");
        assertThatThrownBy(() -> MovimientoCuentaCorriente.venta(anulada, "Venta", usuario))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("anulada");
        assertThatThrownBy(() -> MovimientoCuentaCorriente.venta(sinCliente, "Venta", usuario))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cliente");
    }

    @Test
    void unaVentaSinImporteNoSumaDeuda() {

        assertThatThrownBy(() -> MovimientoCuentaCorriente.venta(venta("0"), "Venta", usuario))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("positivo");
    }

    @Test
    void losImportesSeRecibenPositivosYConHastaDosDecimales() {

        assertThatThrownBy(() -> MovimientoCuentaCorriente.pago(cliente, null, FormaPago.EFECTIVO, "Pago", usuario))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El importe es obligatorio.");
        assertThatThrownBy(() -> MovimientoCuentaCorriente.pago(
                cliente, new BigDecimal("-5"), FormaPago.EFECTIVO, "Pago", usuario))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El importe debe ser mayor que cero.");
        assertThatThrownBy(() -> MovimientoCuentaCorriente.recargo(cliente, BigDecimal.ZERO, "Recargo", usuario))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El importe debe ser mayor que cero.");
        assertThatThrownBy(() -> MovimientoCuentaCorriente.recargo(
                cliente, new BigDecimal("1.005"), "Recargo", usuario))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("2 decimales");

        assertThat(MovimientoCuentaCorriente.recargo(cliente, new BigDecimal("1.500"), "Recargo", usuario).getImporte())
                .isEqualByComparingTo("1.50");
    }

    @Test
    void elPagoExigeUnaFormaDePagoQueNoSeaCuentaCorriente() {

        assertThatThrownBy(() -> MovimientoCuentaCorriente.pago(cliente, BigDecimal.TEN, null, "Pago", usuario))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("La forma de pago es obligatoria.");
        assertThatThrownBy(() -> MovimientoCuentaCorriente.pago(
                cliente, BigDecimal.TEN, FormaPago.CUENTA_CORRIENTE, "Pago", usuario))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cuenta corriente");
    }

    @Test
    void exigeClienteUsuarioYDescripcion() {

        assertThatThrownBy(() -> MovimientoCuentaCorriente.recargo(null, BigDecimal.TEN, "Recargo", usuario))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El cliente es obligatorio.");
        assertThatThrownBy(() -> MovimientoCuentaCorriente.recargo(cliente, BigDecimal.TEN, "Recargo", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El usuario responsable es obligatorio.");
        assertThatThrownBy(() -> MovimientoCuentaCorriente.recargo(cliente, BigDecimal.TEN, "   ", usuario))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("La descripción es obligatoria.");
        assertThatThrownBy(() -> MovimientoCuentaCorriente.recargo(
                cliente, BigDecimal.TEN, "x".repeat(MovimientoCuentaCorriente.DESCRIPCION_MAX + 1), usuario))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no puede superar");
    }

    // ------------------------------------------------------------------
    // Inmutabilidad
    // ------------------------------------------------------------------

    @Test
    void noSePuedeModificarNiBorrar() {

        MovimientoCuentaCorriente m = MovimientoCuentaCorriente.recargo(cliente, BigDecimal.TEN, "Recargo", usuario);

        assertThatThrownBy(m::impedirModificacion)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no se pueden modificar");
        assertThatThrownBy(m::impedirBorrado)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no se pueden eliminar");
    }

}
