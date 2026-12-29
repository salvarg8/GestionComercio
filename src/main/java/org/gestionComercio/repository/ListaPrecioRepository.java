package org.gestionComercio.repository;

import org.gestionComercio.entity.ListaPrecio;
import org.gestionComercio.entity.ListaPrecioProducto;
import org.gestionComercio.enums.EstadoRegistro;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ListaPrecioRepository extends JpaRepository<ListaPrecio, Long> {

    /** @param estado null = todas */
    @Query("""
            select l from ListaPrecio l
            where (:estado is null or l.estadoRegistro = :estado)
              and (:texto = '' or lower(l.nombre) like lower(concat('%', :texto, '%')))
            order by lower(l.nombre) asc, l.id asc
            """)
    List<ListaPrecio> buscar(@Param("texto") String texto, @Param("estado") EstadoRegistro estado);

    Optional<ListaPrecio> findByIdAndEstadoRegistro(Long id, EstadoRegistro estadoRegistro);

    Optional<ListaPrecio> findFirstByNombreIgnoreCaseAndEstadoRegistro(String nombre, EstadoRegistro estadoRegistro);

    /** La lista del cliente, si está activa. */
    @Query("""
            select l from Cliente c join c.listaPrecio l
            where c.id = :clienteId
              and l.estadoRegistro = org.gestionComercio.enums.EstadoRegistro.ACTIVO
            """)
    Optional<ListaPrecio> findDelCliente(@Param("clienteId") Long clienteId);

    /** Los precios fijos vigentes de la lista. */
    @Query("""
            select p from ListaPrecioProducto p
            where p.lista.id = :listaId
              and p.estadoRegistro = org.gestionComercio.enums.EstadoRegistro.ACTIVO
            """)
    List<ListaPrecioProducto> buscarFijos(@Param("listaId") Long listaId);

    /** Los precios fijos vigentes de todas las listas activas. */
    @Query("""
            select p from ListaPrecioProducto p
              join fetch p.lista l
            where p.estadoRegistro = org.gestionComercio.enums.EstadoRegistro.ACTIVO
              and l.estadoRegistro = org.gestionComercio.enums.EstadoRegistro.ACTIVO
            order by lower(l.nombre) asc, p.id asc
            """)
    List<ListaPrecioProducto> buscarFijosDeListasActivas();

    @Query("""
            select count(p) from ListaPrecioProducto p
            where p.lista.id = :listaId
              and p.estadoRegistro = org.gestionComercio.enums.EstadoRegistro.ACTIVO
            """)
    long contarFijos(@Param("listaId") Long listaId);

    /** Los clientes activos que tienen la lista. */
    @Query("""
            select count(c) from Cliente c
            where c.listaPrecio.id = :listaId
              and c.estadoRegistro = org.gestionComercio.enums.EstadoRegistro.ACTIVO
            """)
    long contarClientes(@Param("listaId") Long listaId);

}
