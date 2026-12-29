package org.gestionComercio.controller.venta;

import org.gestionComercio.dto.venta.DetalleVentaDto;
import org.gestionComercio.dto.venta.DevolucionDto;
import org.gestionComercio.dto.venta.NuevaDevolucion;
import org.gestionComercio.dto.venta.PagoVentaDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.UnidadMedida;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FormularioDevolucionTest {

    private DetalleVentaDto gaseosa;
    private DetalleVentaDto queso;
    private VentaDto venta;

    /** 4 gaseosas a 100 y 0,5 kg de queso a 1200: 1000 − 100 = 900. */
    @BeforeEach
    void setUp() {
        gaseosa = renglon(1L, "Gaseosa", UnidadMedida.UNIDAD, "4", "400.00");
        queso = renglon(2L, "Queso", UnidadMedida.KILOGRAMO, "0.5", "600.00");
        venta = VentaDto.builder()
                .id(10L).cajaId(3L)
                .subtotal(new BigDecimal("1000.00")).descuento(new BigDecimal("100.00"))
                .total(new BigDecimal("900.00"))
                .detalles(List.of(gaseosa, queso))
                .pagos(List.of(new PagoVentaDto(FormaPago.EFECTIVO, new BigDecimal("200.00")),
                        new PagoVentaDto(FormaPago.TRANSFERENCIA, new BigDecimal("700.00"))))
                .build();
        venta.setDevoluciones(List.of());
    }

    private static DetalleVentaDto renglon(Long id, String nombre, UnidadMedida unidad, String cantidad,
                                           String subtotal) {
        DetalleVentaDto renglon = DetalleVentaDto.builder().productoId(id).cantidad(new BigDecimal(cantidad)).build();
        renglon.setId(id);
        renglon.setProductoNombre(nombre);
        renglon.setProductoUnidadMedida(unidad);
        renglon.setSubtotal(new BigDecimal(subtotal));
        return renglon;
    }

    private void devuelta(String cantidad, String subtotal, String importe) {
        venta.setDevoluciones(List.of(new DevolucionDto(5L, 10L, LocalDateTime.now(), "x", "Ana Pérez",
                new BigDecimal(subtotal), new BigDecimal(importe),
                List.of(new DevolucionDto.Renglon(1L, "Gaseosa", new BigDecimal(cantidad),
                        new BigDecimal(importe), true)),
                List.of(new PagoVentaDto(FormaPago.EFECTIVO, new BigDecimal(importe))), null, null, null)));
    }

    @Test
    @DisplayName("Muestra lo que se devuelve con el descuento de la venta y con qué se devuelve")
    void importeYEfectos() {
        FormularioDevolucion formulario = new FormularioDevolucion(venta);
        assertThat(formulario.vacio()).isTrue();
        assertThat(formulario.efectos()).isEmpty();

        formulario.cargar(gaseosa, "1", true);
        formulario.cargar(queso, "0,25", false);

        assertThat(formulario.importe()).isEqualByComparingTo("360.00");
        assertThat(formulario.efectos().split("\n")).hasSize(2);
        assertThat(formulario.efectos()).contains("en efectivo: se registra el egreso", "(Transferencia)",
                "por fuera del sistema");

        formulario.paraCambio(true);
        assertThat(formulario.efectos()).contains("a favor del cliente");

        NuevaDevolucion pedido = formulario.pedido("No le gustó");
        assertThat(pedido.ventaId()).isEqualTo(10L);
        assertThat(pedido.paraCambio()).isTrue();
        assertThat(pedido.renglones()).extracting(NuevaDevolucion.Renglon::reingresaStock)
                .containsExactly(true, false);
    }

    @Test
    @DisplayName("No deja devolver más de lo que queda, ni decimales de un producto por unidad")
    void limites() {
        devuelta("3", "300.00", "270.00");
        FormularioDevolucion formulario = new FormularioDevolucion(venta);

        assertThat(formulario.queda(gaseosa)).isEqualByComparingTo("1");
        assertThatThrownBy(() -> formulario.cargar(gaseosa, "2", true))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("hasta 1");
        assertThatThrownBy(() -> formulario.cargar(gaseosa, "0,5", true))
                .isInstanceOf(IllegalArgumentException.class).hasMessageStartingWith("Gaseosa: ");
        assertThat(formulario.vacio()).isTrue();

        formulario.cargar(gaseosa, "1", true);
        assertThat(formulario.importe()).isEqualByComparingTo("90.00");

        // Una cantidad vacía o cero saca el renglón.
        formulario.cargar(gaseosa, "", true);
        assertThat(formulario.vacio()).isTrue();
        formulario.cargar(gaseosa, "0", true);
        assertThat(formulario.vacio()).isTrue();
    }

    @Test
    @DisplayName("Una venta sin caja avisa que no se registra el egreso")
    void sinCaja() {
        venta.setCajaId(null);
        FormularioDevolucion formulario = new FormularioDevolucion(venta);
        formulario.cargar(gaseosa, "1", true);
        assertThat(formulario.efectos()).contains("sin caja");
    }

    @Test
    @DisplayName("Con todo devuelto no queda nada por devolver")
    void quedaAlgo() {
        assertThat(FormularioDevolucion.quedaAlgo(venta)).isTrue();
        venta.setDetalles(List.of(gaseosa));
        devuelta("4", "400.00", "360.00");
        assertThat(FormularioDevolucion.quedaAlgo(venta)).isFalse();
    }

}
