package org.gestionComercio.repository;

import org.gestionComercio.entity.CopiaExterna;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface CopiaExternaRepository extends JpaRepository<CopiaExterna, Long> {

    /** Hay un único registro: se toma el primero. */
    Optional<CopiaExterna> findFirstByOrderByIdAsc();

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("update CopiaExterna c set c.ultimaCopia = :fecha where c.id = :id")
    void registrarCopia(Long id, LocalDateTime fecha);

    /** Con error null, deja asentado que la última vez anduvo bien. */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("update CopiaExterna c set c.error = :error, c.errorDesde = :desde where c.id = :id")
    void registrarError(Long id, String error, LocalDateTime desde);
}
