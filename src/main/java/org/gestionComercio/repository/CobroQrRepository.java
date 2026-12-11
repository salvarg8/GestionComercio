package org.gestionComercio.repository;

import org.gestionComercio.entity.CobroQr;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.enums.EstadoVenta;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface CobroQrRepository extends JpaRepository<CobroQr, Long> {

    @EntityGraph(attributePaths = {"detalles", "detalles.producto"})
    Optional<CobroQr> findConDetallesById(Long id);

    Optional<CobroQr> findByReferencia(String referencia);

    /** El cobro con QR con que se pagó la venta, si lo hay. */
    @EntityGraph(attributePaths = {"usuario", "caja", "venta"})
    Optional<CobroQr> findByVentaId(Long ventaId);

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

    /**
     * Cobros sin resolver, del más antiguo al más reciente: los que hay que
     * seguir consultando (pendientes) y los acreditados cuyo dinero no está
     * resuelto: sin venta, o con la venta anulada y sin reembolsar.
     */
    @Query("select c from CobroQr c join fetch c.usuario left join fetch c.caja left join fetch c.venta v "
            + "where c.estado in :pendientes "
            + "or (c.estado = :acreditado and (v is null or v.estadoVenta = :anulada)) "
            + "order by c.fechaCreacion, c.id")
    List<CobroQr> findSinResolver(@Param("pendientes") Collection<EstadoCobroQr> pendientes,
                                  @Param("acreditado") EstadoCobroQr acreditado,
                                  @Param("anulada") EstadoVenta anulada);

    /**
     * Marca como reembolso en proceso un cobro acreditado sin venta o con la
     * venta anulada, con la clave de idempotencia y la fecha del pedido. Si a
     * la vez se registra su venta (o se pide otro reembolso), sólo una de las
     * operaciones lo cambia.
     *
     * <p>Dentro de la transacción que anula la venta, ve la venta ya anulada:
     * el cambio de la venta se envía a la base antes de esta consulta.
     *
     * @return 1 si se marcó; 0 si el cobro tiene una venta vigente o no está acreditado
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "update cobros_qr set estado = 'REEMBOLSO_EN_PROCESO', clave_reembolso = :clave, "
            + "fecha_pedido_reembolso = :fecha, mensaje = null, version = version + 1, "
            + "fecha_modificacion = now() "
            + "where id = :cobroId and estado = 'ACREDITADO' and (venta_id is null or exists ("
            + "select 1 from ventas v where v.id = cobros_qr.venta_id and v.estado_venta = 'ANULADA'))",
            nativeQuery = true)
    int marcarReembolsoEnProceso(@Param("cobroId") Long cobroId, @Param("clave") String clave,
                                 @Param("fecha") LocalDateTime fecha);

}
