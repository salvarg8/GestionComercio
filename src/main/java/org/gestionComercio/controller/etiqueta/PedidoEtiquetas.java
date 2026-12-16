package org.gestionComercio.controller.etiqueta;

import javafx.beans.Observable;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.gestionComercio.dto.etiqueta.SolicitudEtiquetas;
import org.gestionComercio.dto.producto.ProductoDto;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Productos elegidos para imprimir sus etiquetas, cada uno con su cantidad,
 * en el orden en que se agregaron. Un producto aparece una sola vez: volver a
 * agregarlo suma a su cantidad.
 */
final class PedidoEtiquetas {

    /** Un producto del pedido y cuántas etiquetas lleva. */
    static final class Renglon {

        private final ProductoDto producto;
        private final IntegerProperty cantidad;

        private Renglon(ProductoDto producto, int cantidad) {
            this.producto = producto;
            this.cantidad = new SimpleIntegerProperty(cantidad);
        }

        ProductoDto producto() {
            return producto;
        }

        IntegerProperty cantidadProperty() {
            return cantidad;
        }

        int cantidad() {
            return cantidad.get();
        }

        /** Ajusta la cantidad al rango permitido (1 a {@link SolicitudEtiquetas#COPIAS_MAX}). */
        void cambiarCantidad(int nueva) {
            cantidad.set(acotar(nueva));
        }

        boolean tieneCodigoBarras() {
            return producto.getCodigoBarras() != null && !producto.getCodigoBarras().isBlank();
        }
    }

    private final ObservableList<Renglon> renglones = FXCollections.observableArrayList(
            r -> new Observable[]{r.cantidad});

    ObservableList<Renglon> renglones() {
        return renglones;
    }

    /** Agrega el producto, o suma la cantidad si ya estaba. */
    void agregar(ProductoDto producto, int cantidad) {

        Objects.requireNonNull(producto, "producto");

        Optional<Renglon> existente = buscar(producto.getId());

        if (existente.isPresent()) {
            existente.get().cambiarCantidad(existente.get().cantidad() + cantidad);
        } else {
            renglones.add(new Renglon(producto, acotar(cantidad)));
        }
    }

    void quitar(Renglon renglon) {
        renglones.remove(renglon);
    }

    void vaciar() {
        renglones.clear();
    }

    boolean estaVacio() {
        return renglones.isEmpty();
    }

    /** Total de etiquetas del pedido. */
    int total() {
        return renglones.stream().mapToInt(Renglon::cantidad).sum();
    }

    /** Productos del pedido que no tienen código de barras. */
    long sinCodigoBarras() {
        return renglones.stream().filter(r -> !r.tieneCodigoBarras()).count();
    }

    /** Los renglones en el formato del servicio de etiquetas. */
    List<SolicitudEtiquetas.Item> items() {
        return renglones.stream()
                .map(r -> new SolicitudEtiquetas.Item(r.producto().getId(), r.cantidad()))
                .toList();
    }

    /**
     * Refleja el código de barras que se le asignó a un producto al generar
     * las etiquetas (la tabla se tiene que refrescar para mostrarlo).
     */
    void codigoAsignado(Long productoId, String codigo) {

        buscar(productoId).ifPresent(renglon -> renglon.producto.setCodigoBarras(codigo));
    }

    private Optional<Renglon> buscar(Long productoId) {
        return renglones.stream()
                .filter(r -> Objects.equals(r.producto().getId(), productoId))
                .findFirst();
    }

    private static int acotar(int cantidad) {
        return Math.max(1, Math.min(SolicitudEtiquetas.COPIAS_MAX, cantidad));
    }
}
