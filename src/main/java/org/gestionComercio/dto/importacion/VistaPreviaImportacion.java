package org.gestionComercio.dto.importacion;

import org.gestionComercio.enums.AccionImportacion;

import java.util.List;

/**
 * Lo que haría la importación de una planilla.
 *
 * @param categoriasFaltantes nombres de la planilla que no existen (también las marcas y los proveedores)
 */
public record VistaPreviaImportacion(List<Fila> filas, List<String> categoriasFaltantes,
                                     List<String> marcasFaltantes, List<String> proveedoresFaltantes) {

    /**
     * @param numero  el de la fila en Excel
     * @param detalle lo que cambia o, si es un error, los motivos
     */
    public record Fila(int numero, AccionImportacion accion, String codigo, String nombre, String detalle) {
    }

    public long cantidad(AccionImportacion accion) {
        return filas.stream().filter(f -> f.accion() == accion).count();
    }

    public boolean faltanDatos() {
        return !categoriasFaltantes.isEmpty() || !marcasFaltantes.isEmpty() || !proveedoresFaltantes.isEmpty();
    }

}
