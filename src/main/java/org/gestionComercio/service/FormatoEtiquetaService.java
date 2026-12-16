package org.gestionComercio.service;

import org.gestionComercio.dto.etiqueta.FormatoEtiquetaDto;
import org.gestionComercio.enums.FiltroEstado;

import java.util.List;
import java.util.Optional;

/**
 * Formatos de etiqueta compartidos por todas las PC. Crearlos, modificarlos,
 * darlos de baja y habilitarlos requiere CONFIGURACION_EDITAR; verlos,
 * CONFIGURACION_VER o ETIQUETA_GENERAR. Nunca se borran de la base.
 */
public interface FormatoEtiquetaService extends CrudService<FormatoEtiquetaDto, Long> {

    List<FormatoEtiquetaDto> buscar(FiltroEstado filtro);

    void darDeBaja(Long id);

    void habilitar(Long id);

    /**
     * Marca el formato activo como predeterminado (el que viene elegido al
     * imprimir) y desmarca el anterior. Requiere CONFIGURACION_EDITAR.
     */
    void marcarPredeterminado(Long id);

    /** El formato predeterminado, si hay uno. */
    Optional<FormatoEtiquetaDto> predeterminado();

    /**
     * Equivale a {@link #darDeBaja(Long)}: los formatos nunca se borran de la base.
     */
    @Override
    void delete(Long id);

}
