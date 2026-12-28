package org.gestionComercio.service.impl;

import org.gestionComercio.entity.MovimientoProveedor;
import org.gestionComercio.entity.Proveedor;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.FormaPago;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ImputacionProveedorTest {

    private static final LocalDate HOY = LocalDate.now();

    private final Proveedor proveedor = Proveedor.builder().id(1L).razonSocial("Distribuidora").build();
    private final Usuario usuario = Usuario.builder().id(5L).usuario("admin").build();
    private final List<MovimientoProveedor> libro = new ArrayList<>();

    private MovimientoProveedor registrar(MovimientoProveedor movimiento) {
        movimiento.setId(100L + libro.size());
        libro.add(movimiento);
        return movimiento;
    }

    private MovimientoProveedor deuda(String importe, LocalDate vencimiento) {
        return registrar(MovimientoProveedor.deudaAnterior(
                proveedor, new BigDecimal(importe), vencimiento, "Deuda", usuario));
    }

    private MovimientoProveedor pago(String importe) {
        return registrar(MovimientoProveedor.pago(
                proveedor, new BigDecimal(importe), FormaPago.TRANSFERENCIA, null, "Pago", usuario));
    }

    private String pendiente(MovimientoProveedor deuda) {
        BigDecimal pendiente = ImputacionProveedor.pendientes(libro).get(deuda);
        return pendiente == null ? null : pendiente.toPlainString();
    }

    @Test
    @DisplayName("El pago cubre primero lo que vence antes; lo que no tiene vencimiento, por su fecha")
    void ordenDePago() {
        MovimientoProveedor lejana = deuda("100", HOY.plusDays(30));
        MovimientoProveedor sinVencimiento = deuda("100", null);
        MovimientoProveedor vencida = deuda("100", HOY.minusDays(1));
        pago("150");

        assertThat(ImputacionProveedor.pendientes(libro).keySet()).containsExactly(vencida, sinVencimiento, lejana);
        assertThat(pendiente(vencida)).isEqualTo("0.00");
        assertThat(pendiente(sinVencimiento)).isEqualTo("50.00");
        assertThat(pendiente(lejana)).isEqualTo("100.00");
    }

    @Test
    @DisplayName("Un pago o una deuda anulados no cuentan")
    void anulados() {
        MovimientoProveedor primera = deuda("100", HOY);
        MovimientoProveedor segunda = deuda("200", HOY.plusDays(1));
        pago("150");
        MovimientoProveedor equivocado = pago("70");
        registrar(MovimientoProveedor.anular(primera, "Anulación", usuario));
        registrar(MovimientoProveedor.anular(equivocado, "Anulación", usuario));

        assertThat(pendiente(primera)).isNull();
        assertThat(pendiente(segunda)).isEqualTo("50.00");
    }

    @Test
    @DisplayName("Lo pagado de más no deja pendientes negativos")
    void pagoDeMas() {
        MovimientoProveedor deuda = deuda("100", null);
        pago("500");

        assertThat(pendiente(deuda)).isEqualTo("0.00");
    }

}
