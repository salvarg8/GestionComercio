package org.gestionComercio.service;

import org.gestionComercio.dto.importacion.ResultadoImportacion;
import org.gestionComercio.dto.importacion.VistaPreviaImportacion;
import org.gestionComercio.importacion.PlanillaProductos;

/** Alta y actualización de productos desde una planilla de Excel. */
public interface ImportacionProductosService {

    /** @return el .xlsx con los títulos y las instrucciones */
    byte[] planillaModelo();

    /** @throws org.gestionComercio.exception.BusinessException si el archivo no es una planilla de productos */
    PlanillaProductos leer(byte[] archivo);

    /**
     * Calcula qué se crearía, qué se actualizaría y qué filas tienen errores. No guarda nada.
     *
     * @param crearFaltantes si se van a crear las categorías, marcas y proveedores que no existen; si no,
     *                       las filas que los usan tienen error
     */
    VistaPreviaImportacion previsualizar(PlanillaProductos planilla, boolean crearFaltantes);

    /**
     * Importa las filas sin errores, todas o ninguna.
     *
     * @param aprobada la vista previa que revisó el usuario
     * @throws org.gestionComercio.exception.BusinessException si lo que se haría ya no es lo que se revisó
     */
    ResultadoImportacion importar(PlanillaProductos planilla, boolean crearFaltantes, VistaPreviaImportacion aprobada);

}
