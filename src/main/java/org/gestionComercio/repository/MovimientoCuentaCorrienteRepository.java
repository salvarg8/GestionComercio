package org.gestionComercio.repository;

import org.gestionComercio.entity.MovimientoCuentaCorriente;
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

    /** Saldo del cliente: positivo si debe, negativo si tiene saldo a favor, cero sin movimientos. */
    @Query("""
            select coalesce(sum(m.importe), 0) from MovimientoCuentaCorriente m
            where m.cliente.id = :clienteId
            """)
    BigDecimal saldo(@Param("clienteId") Long clienteId);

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
