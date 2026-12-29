package org.gestionComercio.repository;

import jakarta.persistence.LockModeType;
import org.gestionComercio.entity.Devolucion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface DevolucionRepository extends JpaRepository<Devolucion, Long> {

    List<Devolucion> findByVentaIdOrderByIdAsc(Long ventaId);

    boolean existsByVentaId(Long ventaId);

    /** Bloqueada hasta el fin de la transacción: dos ventas no usan a la vez el mismo crédito. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Devolucion d where d.id = :id")
    Optional<Devolucion> findParaModificar(@Param("id") Long id);

    /** Lo que ya se usó del crédito de la devolución, sin contar las ventas anuladas. */
    @Query("""
            select coalesce(sum(p.importe), 0) from PagoVenta p
            where p.devolucion.id = :id
              and p.venta.estadoVenta <> org.gestionComercio.enums.EstadoVenta.ANULADA
            """)
    BigDecimal creditoUsado(@Param("id") Long id);

    /**
     * Las devoluciones hechas en el período, con su venta y sus productos,
     * por fecha. Cada fecha null no filtra; las fechas incluyen el extremo.
     */
    @Query("""
            select distinct d from Devolucion d
              join fetch d.usuario
              left join fetch d.caja c
              left join fetch c.usuario
              join fetch d.venta v
              join fetch v.usuario
              left join fetch v.cliente
              join fetch d.detalles r
              join fetch r.detalleVenta dv
              join fetch dv.producto p
              join fetch p.categoria
            where (cast(:desde as LocalDateTime) is null or d.fecha >= :desde)
              and (cast(:hasta as LocalDateTime) is null or d.fecha <= :hasta)
            order by d.fecha, d.id
            """)
    List<Devolucion> buscar(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

}
