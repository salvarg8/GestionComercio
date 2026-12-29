package org.gestionComercio.dto.etiqueta;

import org.gestionComercio.enums.CodigoFaltante;

import java.util.List;

/**
 * Pedido de etiquetas.
 *
 * @param formatoId       formato de etiqueta activo
 * @param items           productos y cuántas etiquetas de cada uno, en el orden en que se imprimen
 * @param codigoFaltante  qué imprimir en los productos sin código de barras
 *                        (null = {@link CodigoFaltante#GENERAR_EAN13})
 * @param posicionInicial en hoja A4, la primera posición libre de la primera hoja, desde 1 y por
 *                        filas, para aprovechar una hoja ya empezada; en rollo térmico se ignora
 * @param listaPrecioId   lista de la que sale el precio impreso; null = el precio de venta
 */
public record SolicitudEtiquetas(
        Long formatoId,
        List<Item> items,
        CodigoFaltante codigoFaltante,
        int posicionInicial,
        Long listaPrecioId) {

    /** Etiquetas de un mismo producto en un pedido. */
    public static final int COPIAS_MAX = 500;

    /** Etiquetas de un pedido, en total. */
    public static final int ETIQUETAS_MAX = 5000;

    /** @param cantidad etiquetas de ese producto */
    public record Item(Long productoId, int cantidad) {
    }

    /** Con el precio de venta. */
    public SolicitudEtiquetas(Long formatoId, List<Item> items, CodigoFaltante codigoFaltante, int posicionInicial) {
        this(formatoId, items, codigoFaltante, posicionInicial, null);
    }

    public SolicitudEtiquetas {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
