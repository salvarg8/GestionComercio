package org.gestionComercio.repository;

import org.gestionComercio.entity.MovimientoProveedor;
import org.gestionComercio.enums.TipoMovimientoProveedor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/** Sólo alta y consultas, como {@link MovimientoCuentaCorrienteRepository}: los movimientos no se borran. */
@org.springframework.stereotype.Repository
public interface MovimientoProveedorRepository extends Repository<MovimientoProveedor, Long> {

    MovimientoProveedor save(MovimientoProveedor movimiento);

    @Query("""
            select m from MovimientoProveedor m
              join fetch m.proveedor
              left join fetch m.caja
            where m.id = :id
            """)
    Optional<MovimientoProveedor> findParaAnular(@Param("id") Long id);

    Optional<MovimientoProveedor> findByCompraIdAndTipo(Long compraId, TipoMovimientoProveedor tipo);

    boolean existsByMovimientoAnuladoId(Long movimientoAnuladoId);

    /**
     * Los movimientos del más antiguo al más reciente.
     *
     * @param proveedorId null para los de todos los proveedores
     */
    @Query("""
            select m from MovimientoProveedor m
              join fetch m.proveedor
              join fetch m.usuario
              left join fetch m.compra
            where (:proveedorId is null or m.proveedor.id = :proveedorId)
            order by m.fecha, m.id
            """)
    List<MovimientoProveedor> findHistorial(@Param("proveedorId") Long proveedorId);

}
