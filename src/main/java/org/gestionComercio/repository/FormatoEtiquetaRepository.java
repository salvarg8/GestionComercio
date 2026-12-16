package org.gestionComercio.repository;

import org.gestionComercio.entity.FormatoEtiqueta;
import org.gestionComercio.enums.EstadoRegistro;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FormatoEtiquetaRepository extends BaseRepository<FormatoEtiqueta, Long> {

    List<FormatoEtiqueta> findByEstadoRegistroOrderByNombreAsc(EstadoRegistro estadoRegistro);

    List<FormatoEtiqueta> findAllByOrderByNombreAsc();

    Optional<FormatoEtiqueta> findByIdAndEstadoRegistro(Long id, EstadoRegistro estadoRegistro);

    Optional<FormatoEtiqueta> findFirstByPredeterminadoTrue();

    /* El nombre es único sólo entre los formatos activos: uno dado de baja lo libera. */
    Optional<FormatoEtiqueta> findFirstByNombreIgnoreCaseAndEstadoRegistro(String nombre, EstadoRegistro estado);

    Optional<FormatoEtiqueta> findFirstByNombreIgnoreCaseAndEstadoRegistroAndIdNot(
            String nombre, EstadoRegistro estado, Long id);
}
