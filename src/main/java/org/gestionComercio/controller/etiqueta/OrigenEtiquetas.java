package org.gestionComercio.controller.etiqueta;

import org.gestionComercio.navigation.AppView;

/**
 * Dato para abrir {@link AppView#ETIQUETAS} con la lista ya cargada: lo que
 * entró en una compra o los productos que cambiaron de precio en una
 * actualización masiva. La lista se revisa antes de imprimir; nada se
 * imprime solo.
 */
public sealed interface OrigenEtiquetas {

    /** Una compra recibida. */
    record Compra(Long compraId) implements OrigenEtiquetas {
    }

    /** Una actualización masiva de precios aplicada. */
    record ActualizacionPrecios(Long actualizacionId) implements OrigenEtiquetas {
    }
}
