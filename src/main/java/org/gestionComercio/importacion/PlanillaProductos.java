package org.gestionComercio.importacion;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Lo leído de una planilla de productos, todavía sin interpretar.
 *
 * @param columnas           las reconocidas
 * @param columnasIgnoradas  títulos que no se reconocieron
 * @param filas              las que tienen algún dato
 */
public record PlanillaProductos(List<ColumnaProductos> columnas, List<String> columnasIgnoradas, List<Fila> filas) {

    /**
     * @param numero  el de la fila en Excel
     * @param valores sólo las celdas con datos
     */
    public record Fila(int numero, Map<ColumnaProductos, Celda> valores) {
    }

    /**
     * @param texto  lo escrito, sin espacios a los costados
     * @param numero el valor, si la celda es numérica; null si es de texto
     */
    public record Celda(String texto, BigDecimal numero) {
    }

}
