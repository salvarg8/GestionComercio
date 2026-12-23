package org.gestionComercio.repository;

import org.gestionComercio.dto.cuentacorriente.MovimientoImputable;
import org.gestionComercio.entity.MovimientoCuentaCorriente;
import org.gestionComercio.enums.TipoMovimientoCuentaCorriente;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Extiende {@link Repository} y no {@code JpaRepository} a propósito: sólo
 * expone alta y consultas, así no hay forma de borrar movimientos ni de
 * guardarlos en lote. Modificar uno ya guardado lo impiden la entidad y la
 * base.
 */
@org.springframework.stereotype.Repository
public interface MovimientoCuentaCorrienteRepository extends Repository<MovimientoCuentaCorriente, Long> {

    MovimientoCuentaCorriente save(MovimientoCuentaCorriente movimiento);

    Optional<MovimientoCuentaCorriente> findById(Long id);

    /** El movimiento con su cliente y su caja, para anularlo. */
    @Query("""
            select m from MovimientoCuentaCorriente m
              join fetch m.cliente
              left join fetch m.caja
            where m.id = :id
            """)
    Optional<MovimientoCuentaCorriente> findParaAnular(@Param("id") Long id);

    /**
     * Los movimientos del cliente reducidos a lo que hace falta para imputar
     * los pagos, sin cargar entidades.
     */
    @Query("""
            select new org.gestionComercio.dto.cuentacorriente.MovimientoImputable(
                     m.id, m.tipo, m.importe, m.fecha, v.id, a.id)
            from MovimientoCuentaCorriente m
              left join m.venta v
              left join m.movimientoAnulado a
            where m.cliente.id = :clienteId
            order by m.fecha asc, m.id asc
            """)
    List<MovimientoImputable> findImputables(@Param("clienteId") Long clienteId);

    /**
     * El movimiento de un tipo de la venta; con VENTA, la deuda que sumó (a
     * lo sumo una por venta). Vacío si la venta no sumó deuda.
     */
    @Query("""
            select m from MovimientoCuentaCorriente m
              join fetch m.cliente
            where m.venta.id = :ventaId
              and m.tipo = :tipo
            """)
    Optional<MovimientoCuentaCorriente> findByVentaIdAndTipo(
            @Param("ventaId") Long ventaId,
            @Param("tipo") TipoMovimientoCuentaCorriente tipo);

    /** @return true si el movimiento ya fue anulado. */
    boolean existsByMovimientoAnuladoId(Long movimientoAnuladoId);

    /** Saldo del cliente: positivo si debe, negativo si tiene saldo a favor, cero sin movimientos. */
    @Query("""
            select coalesce(sum(m.importe), 0) from MovimientoCuentaCorriente m
            where m.cliente.id = :clienteId
            """)
    BigDecimal saldo(@Param("clienteId") Long clienteId);

    /**
     * Saldo de cada cliente con movimientos: {@code [clienteId, saldo]}. Los
     * clientes sin movimientos no aparecen (su saldo es cero).
     */
    @Query("""
            select m.cliente.id, sum(m.importe) from MovimientoCuentaCorriente m
            group by m.cliente.id
            """)
    List<Object[]> saldosPorCliente();

    /** Movimientos del cliente, del más antiguo al más reciente. */
    @Query("""
            select m from MovimientoCuentaCorriente m
              join fetch m.usuario
              left join fetch m.venta
            where m.cliente.id = :clienteId
            order by m.fecha asc, m.id asc
            """)
    List<MovimientoCuentaCorriente> findHistorial(@Param("clienteId") Long clienteId);

}
