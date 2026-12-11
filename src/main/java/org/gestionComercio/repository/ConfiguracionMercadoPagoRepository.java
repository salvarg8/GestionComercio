package org.gestionComercio.repository;

import org.gestionComercio.entity.ConfiguracionMercadoPago;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ConfiguracionMercadoPagoRepository extends JpaRepository<ConfiguracionMercadoPago, Long> {

    /** Hay un único registro de configuración: se toma el primero. */
    Optional<ConfiguracionMercadoPago> findFirstByOrderByIdAsc();

}
