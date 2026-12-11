package org.gestionComercio.repository;

import org.gestionComercio.entity.CobroQr;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CobroQrRepository extends JpaRepository<CobroQr, Long> {

    @EntityGraph(attributePaths = {"detalles", "detalles.producto"})
    Optional<CobroQr> findConDetallesById(Long id);

    Optional<CobroQr> findByReferencia(String referencia);

    /**
     * Asigna la venta a un cobro acreditado que todavía no tiene venta. Si dos
     * transacciones lo intentan a la vez, la segunda espera a la primera y no
     * actualiza nada (además, el índice único de venta_id impide repetirla).
     *
     * @return 1 si se asignó; 0 si el cobro ya tenía venta o no está acreditado
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "update cobros_qr set venta_id = :ventaId, version = version + 1, "
            + "fecha_modificacion = now() "
            + "where id = :cobroId and venta_id is null and estado = 'ACREDITADO'", nativeQuery = true)
    int asignarVenta(@Param("cobroId") Long cobroId, @Param("ventaId") Long ventaId);

}
