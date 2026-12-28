package org.gestionComercio.repository;

import org.gestionComercio.entity.ConfiguracionCorreo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ConfiguracionCorreoRepository extends JpaRepository<ConfiguracionCorreo, Long> {

    /** Hay un único registro de configuración: se toma el primero. */
    Optional<ConfiguracionCorreo> findFirstByOrderByIdAsc();
}
