package org.gestionComercio.dto.etiqueta;

import java.util.List;

/**
 * Resultado de generar etiquetas.
 *
 * @param pdf               el PDF listo para imprimir
 * @param cantidad          etiquetas que contiene
 * @param codigosAsignados  EAN-13 internos asignados al generarlas, para avisarlo y mostrarlos
 */
public record EtiquetasGeneradas(byte[] pdf, int cantidad, List<CodigoAsignado> codigosAsignados) {

    /** Código de barras asignado a un producto que no tenía. */
    public record CodigoAsignado(Long productoId, String producto, String codigo) {
    }

    public EtiquetasGeneradas {
        codigosAsignados = List.copyOf(codigosAsignados);
    }
}
