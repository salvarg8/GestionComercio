package org.gestionComercio.service;

import org.gestionComercio.dto.etiqueta.EtiquetasGeneradas;
import org.gestionComercio.dto.etiqueta.FormatoEtiquetaDto;
import org.gestionComercio.dto.etiqueta.PropuestaEtiquetas;
import org.gestionComercio.dto.etiqueta.SolicitudEtiquetas;
import org.gestionComercio.dto.producto.ProductoDto;

import java.util.List;

/**
 * Etiquetas de productos con código de barras. Requiere ETIQUETA_GENERAR,
 * salvo la muestra de un formato.
 *
 * <p>El código de barras de un producto nunca se reemplaza: sólo se asigna un
 * EAN-13 interno a los productos que no tienen ninguno, y nunca uno que ya use
 * otro producto (como código de barras o como código interno).
 */
public interface EtiquetaService {

    /**
     * Productos activos para etiquetar, ordenados por nombre.
     *
     * @param texto       parte del nombre o del código, o el código de barras completo (null o vacío = todos)
     * @param categoriaId null = todas
     * @param marcaId     null = todas
     * @param proveedorId null = todos
     */
    List<ProductoDto> buscarProductos(String texto, Long categoriaId, Long marcaId, Long proveedorId);

    /**
     * Lo que entró en una compra recibida, en el orden de la compra: una
     * etiqueta por unidad recibida (hasta {@link SolicitudEtiquetas#COPIAS_MAX})
     * y una sola en las unidades fraccionables (kilo, litro, metro). Un
     * producto repetido en la compra aparece una vez. Los productos dados de
     * baja no se proponen.
     *
     * @throws org.gestionComercio.exception.BusinessException si la compra no está recibida
     *                                                         o no le queda ningún producto activo
     */
    PropuestaEtiquetas proponerDeCompra(Long compraId);

    /**
     * Los productos activos a los que una actualización masiva les cambió el
     * precio de venta, una etiqueta de cada uno, ordenados por nombre. Las
     * etiquetas llevan el precio vigente del producto, aunque después de la
     * actualización haya vuelto a cambiar.
     *
     * @throws org.gestionComercio.exception.BusinessException si no cambió el precio de venta
     *                                                         de ningún producto activo
     */
    PropuestaEtiquetas proponerDeActualizacion(Long actualizacionId);

    /**
     * Genera el PDF de las etiquetas. Si se pide {@code GENERAR_EAN13}, a los
     * productos sin código de barras se les asigna uno interno, que queda
     * guardado aunque después no se imprima. Si algún producto no se puede
     * etiquetar no se genera nada ni se asigna ningún código, y el mensaje
     * los enumera.
     */
    EtiquetasGeneradas generar(SolicitudEtiquetas solicitud);

    /**
     * Asigna un EAN-13 interno al producto activo indicado.
     *
     * @return el código asignado
     * @throws org.gestionComercio.exception.BusinessException si el producto ya tiene código de barras
     */
    String asignarCodigoInterno(Long productoId);

    /**
     * Etiquetas de ejemplo con el formato indicado, aunque todavía no esté
     * guardado, para probar las medidas: una en rollo térmico y una hoja
     * completa en A4. No toca ningún producto. Requiere CONFIGURACION_VER o
     * ETIQUETA_GENERAR.
     *
     * @throws org.gestionComercio.exception.ValidationException si el formato no es válido
     */
    byte[] generarMuestra(FormatoEtiquetaDto formato);

}
