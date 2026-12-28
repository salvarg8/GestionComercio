package org.gestionComercio.dto.importacion;

/**
 * Lo que se guardó.
 *
 * @param conStock productos nuevos con stock inicial
 */
public record ResultadoImportacion(int creados, int actualizados, int conStock,
                                   int categorias, int marcas, int proveedores) {
}
