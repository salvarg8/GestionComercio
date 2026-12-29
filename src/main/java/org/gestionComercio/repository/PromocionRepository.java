package org.gestionComercio.repository;

import org.gestionComercio.entity.Promocion;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.promocion.ReglaPromocion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface PromocionRepository extends JpaRepository<Promocion, Long> {

    /** @param estado null = todas */
    @Query("""
            select p from Promocion p
              left join fetch p.producto
              left join fetch p.categoria
              left join fetch p.marca
            where (:estado is null or p.estadoRegistro = :estado)
              and (:texto = '' or lower(p.nombre) like lower(concat('%', :texto, '%')))
            order by p.desde desc, p.nombre asc, p.id asc
            """)
    List<Promocion> buscar(@Param("texto") String texto, @Param("estado") EstadoRegistro estado);

    Optional<Promocion> findByIdAndEstadoRegistro(Long id, EstadoRegistro estadoRegistro);

    /** Las activas cuya vigencia incluye el día. */
    @Query("""
            select p from Promocion p
            where p.estadoRegistro = org.gestionComercio.enums.EstadoRegistro.ACTIVO
              and p.desde <= :dia
              and (p.hasta is null or p.hasta >= :dia)
            order by p.id asc
            """)
    List<Promocion> buscarVigentes(@Param("dia") LocalDate dia);

    /** Las de hoy, listas para calcular. */
    default List<ReglaPromocion> reglasDeHoy() {
        return buscarVigentes(LocalDate.now()).stream().map(ReglaPromocion::de).toList();
    }

}
