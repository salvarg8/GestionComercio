package org.gestionComercio.repository;

import jakarta.persistence.LockModeType;
import org.gestionComercio.entity.Presupuesto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface PresupuestoRepository extends JpaRepository<Presupuesto, Long> {

    @Query("""
            select p from Presupuesto p
              join fetch p.usuario
              left join fetch p.cliente
              left join fetch p.venta
              left join fetch p.usuarioAnulacion
              left join fetch p.detalles d
              left join fetch d.producto
            where p.id = :id
            """)
    Optional<Presupuesto> findConDetalles(@Param("id") Long id);

    /** Sin renglones, del más nuevo al más viejo. */
    @Query("""
            select p from Presupuesto p
              join fetch p.usuario
              left join fetch p.cliente
              left join fetch p.venta
              left join fetch p.usuarioAnulacion
            where (cast(:desde as LocalDateTime) is null or p.fecha >= :desde)
              and (cast(:hasta as LocalDateTime) is null or p.fecha <= :hasta)
            order by p.fecha desc, p.id desc
            """)
    List<Presupuesto> buscar(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

    /** Bloqueado hasta el fin de la transacción: no se convierte mientras se anula. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Presupuesto p where p.id = :id")
    Optional<Presupuesto> findParaModificar(@Param("id") Long id);

    /** El presupuesto del que salió la venta, si salió de uno. */
    @Query("select p.id from Presupuesto p where p.venta.id = :ventaId")
    Optional<Long> findIdPorVenta(@Param("ventaId") Long ventaId);

    /**
     * Lo convierte en esa venta si sigue pendiente (o vencido). Si dos ventas lo
     * intentan a la vez, la segunda espera a la primera y no cambia nada.
     *
     * @return 1 si se convirtió; 0 si ya se había convertido o anulado
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "update presupuestos set estado = 'CONVERTIDO', venta_id = :ventaId, "
            + "fecha_modificacion = now(), usuario_modificacion_id = :usuarioId "
            + "where id = :id and estado = 'PENDIENTE'", nativeQuery = true)
    int convertir(@Param("id") Long id, @Param("ventaId") Long ventaId, @Param("usuarioId") Long usuarioId);

}
