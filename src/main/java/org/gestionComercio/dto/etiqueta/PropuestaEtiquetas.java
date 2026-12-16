package org.gestionComercio.dto.etiqueta;

import org.gestionComercio.dto.producto.ProductoDto;

import java.util.List;

/**
 * Productos y cantidades de etiquetas propuestos a partir de una compra o de
 * una actualización masiva de precios, para revisarlos antes de imprimir.
 *
 * @param origen    de dónde salen, en texto (por ejemplo "Compra N° 12 de Distribuidora Sur")
 * @param items     productos activos con la cantidad propuesta, con su precio vigente
 * @param omitidos  productos que no se propusieron y por qué (por ejemplo, dados de baja)
 */
public record PropuestaEtiquetas(String origen, List<Item> items, List<String> omitidos) {

    /** @param cantidad etiquetas propuestas, entre 1 y {@link SolicitudEtiquetas#COPIAS_MAX} */
    public record Item(ProductoDto producto, int cantidad) {
    }

    public PropuestaEtiquetas {
        items = items == null ? List.of() : List.copyOf(items);
        omitidos = omitidos == null ? List.of() : List.copyOf(omitidos);
    }
}
