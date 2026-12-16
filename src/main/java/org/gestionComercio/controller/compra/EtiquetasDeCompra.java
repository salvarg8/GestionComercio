package org.gestionComercio.controller.compra;

import org.gestionComercio.controller.etiqueta.OrigenEtiquetas;
import org.gestionComercio.dto.compra.CompraDto;
import org.gestionComercio.enums.EstadoCompra;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.navigation.Navigator;
import org.gestionComercio.util.dialog.Dialogs;

/**
 * Atajo de una compra recibida a la pantalla de etiquetas, con la lista
 * cargada con lo que entró. Sólo abre la pantalla: las etiquetas se revisan
 * e imprimen ahí.
 */
final class EtiquetasDeCompra {

    private EtiquetasDeCompra() {
    }

    /**
     * Informa que la compra se registró o recibió y, si su mercadería entró
     * y el usuario puede imprimir etiquetas, le ofrece hacerlo.
     *
     * @return true si eligió imprimir las etiquetas (y se abrió esa pantalla)
     */
    static boolean informarYOfrecer(Navigator navigator, CompraDto compra, String mensaje) {

        if (compra.getEstadoCompra() != EstadoCompra.RECIBIDA || !navigator.puedeAcceder(AppView.ETIQUETAS)) {
            Dialogs.exito("Operación realizada", mensaje);
            return false;
        }

        if (!Dialogs.ofrecer(Dialogs.Tipo.EXITO, "Operación realizada",
                mensaje + "\n\n¿Desea imprimir las etiquetas de lo que entró? Antes de imprimir podrá revisar "
                        + "los productos y las cantidades.",
                "Ahora no", "Imprimir etiquetas")) {
            return false;
        }

        navigator.navigate(AppView.ETIQUETAS, new OrigenEtiquetas.Compra(compra.getId()));
        return true;
    }
}
