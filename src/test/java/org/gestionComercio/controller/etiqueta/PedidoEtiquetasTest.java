package org.gestionComercio.controller.etiqueta;

import org.gestionComercio.dto.etiqueta.SolicitudEtiquetas;
import org.gestionComercio.dto.producto.ProductoDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PedidoEtiquetasTest {

    private static ProductoDto producto(long id, String codigoBarras) {
        return ProductoDto.builder().id(id).codigo("P" + id).nombre("Producto " + id)
                .codigoBarras(codigoBarras).build();
    }

    @Test
    @DisplayName("se imprimen las cantidades indicadas de cada producto, en el orden en que se agregaron")
    void cantidades() {
        PedidoEtiquetas pedido = new PedidoEtiquetas();

        pedido.agregar(producto(2, "7790895000782"), 3);
        pedido.agregar(producto(1, null), 1);

        assertThat(pedido.items()).containsExactly(
                new SolicitudEtiquetas.Item(2L, 3),
                new SolicitudEtiquetas.Item(1L, 1));
        assertThat(pedido.total()).isEqualTo(4);
    }

    @Test
    @DisplayName("agregar un producto que ya está suma a su cantidad")
    void agregarRepetido() {
        PedidoEtiquetas pedido = new PedidoEtiquetas();

        pedido.agregar(producto(1, null), 2);
        pedido.agregar(producto(1, null), 5);

        assertThat(pedido.renglones()).hasSize(1);
        assertThat(pedido.items()).containsExactly(new SolicitudEtiquetas.Item(1L, 7));
    }

    @Test
    @DisplayName("la cantidad de un producto queda entre 1 y el máximo permitido")
    void cantidadAcotada() {
        PedidoEtiquetas pedido = new PedidoEtiquetas();

        pedido.agregar(producto(1, null), 0);
        assertThat(pedido.total()).isEqualTo(1);

        pedido.agregar(producto(1, null), SolicitudEtiquetas.COPIAS_MAX);
        assertThat(pedido.total()).isEqualTo(SolicitudEtiquetas.COPIAS_MAX);

        pedido.renglones().get(0).cambiarCantidad(-3);
        assertThat(pedido.total()).isEqualTo(1);
    }

    @Test
    @DisplayName("cambiar la cantidad de un renglón avisa a la lista, para actualizar el total")
    void cambioDeCantidadNotifica() {
        PedidoEtiquetas pedido = new PedidoEtiquetas();
        pedido.agregar(producto(1, null), 1);
        int[] avisos = {0};
        pedido.renglones().addListener((javafx.collections.ListChangeListener<PedidoEtiquetas.Renglon>) c ->
                avisos[0]++);

        pedido.renglones().get(0).cambiarCantidad(4);

        assertThat(avisos[0]).isEqualTo(1);
        assertThat(pedido.total()).isEqualTo(4);
    }

    @Test
    @DisplayName("cuenta los productos sin código de barras y refleja el código que se les asigna")
    void sinCodigoBarras() {
        PedidoEtiquetas pedido = new PedidoEtiquetas();
        pedido.agregar(producto(1, null), 1);
        pedido.agregar(producto(2, " "), 1);
        pedido.agregar(producto(3, "7790895000782"), 1);

        assertThat(pedido.sinCodigoBarras()).isEqualTo(2);

        pedido.codigoAsignado(1L, "2000000000015");

        assertThat(pedido.sinCodigoBarras()).isEqualTo(1);
        assertThat(pedido.renglones().get(0).producto().getCodigoBarras()).isEqualTo("2000000000015");
    }

    @Test
    @DisplayName("quitar y vaciar")
    void quitarYVaciar() {
        PedidoEtiquetas pedido = new PedidoEtiquetas();
        pedido.agregar(producto(1, null), 1);
        pedido.agregar(producto(2, null), 2);

        pedido.quitar(pedido.renglones().get(0));
        assertThat(pedido.items()).containsExactly(new SolicitudEtiquetas.Item(2L, 2));

        pedido.vaciar();
        assertThat(pedido.estaVacio()).isTrue();
        assertThat(pedido.total()).isZero();
    }
}
