package org.gestionComercio.repository;

import org.gestionComercio.dto.inventario.StockProductoDto;
import org.gestionComercio.dto.reporte.ProductoValorizado;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.enums.EstadoRegistro;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProductoRepository extends BaseRepository<Producto, Long> {

    /**
     * Busca por nombre, código interno o código de barras. Trae la categoría,
     * la marca y el proveedor en la misma consulta para mostrarlos en el listado.
     *
     * @param texto  parte del nombre o del código, o el código de barras completo
     *               ("" = sin filtro de texto)
     * @param estado estado del registro (null = todos)
     */
    @Query("""
            select p from Producto p
              join fetch p.categoria
              join fetch p.marca
              join fetch p.proveedor
            where (:estado is null or p.estadoRegistro = :estado)
              and (:texto = ''
                   or lower(p.nombre) like lower(concat('%', :texto, '%'))
                   or lower(p.codigo) like lower(concat('%', :texto, '%'))
                   or p.codigoBarras = :texto)
            order by p.nombre asc
            """)
    List<Producto> buscar(
            @Param("texto") String texto,
            @Param("estado") EstadoRegistro estado);

    /**
     * Sugerencias mientras se escribe en el punto de venta: productos activos
     * cuyo nombre o código contiene el texto, o con ese código de barras.
     * Primero los que empiezan con el texto y después por nombre; sólo
     * trae los primeros que pida {@code pagina}.
     *
     * @param texto parte del nombre o del código (no vacío)
     */
    @Query("""
            select p from Producto p
              join fetch p.categoria
              join fetch p.marca
              join fetch p.proveedor
            where p.estadoRegistro = org.gestionComercio.enums.EstadoRegistro.ACTIVO
              and (lower(p.nombre) like lower(concat('%', :texto, '%'))
                   or lower(p.codigo) like lower(concat('%', :texto, '%'))
                   or p.codigoBarras = :texto)
            order by case when lower(p.nombre) like lower(concat(:texto, '%'))
                            or lower(p.codigo) like lower(concat(:texto, '%')) then 0 else 1 end,
                     p.nombre asc, p.id asc
            """)
    List<Producto> sugerir(@Param("texto") String texto, Pageable pagina);

    /**
     * Productos activos de la categoría, marca y proveedor indicados (cada
     * filtro null no filtra), para la actualización masiva de precios.
     */
    @Query("""
            select p from Producto p
              join fetch p.categoria c
              join fetch p.marca m
              join fetch p.proveedor pr
            where p.estadoRegistro = org.gestionComercio.enums.EstadoRegistro.ACTIVO
              and (:categoriaId is null or c.id = :categoriaId)
              and (:marcaId is null or m.id = :marcaId)
              and (:proveedorId is null or pr.id = :proveedorId)
            order by p.nombre asc, p.id asc
            """)
    List<Producto> buscarParaActualizarPrecios(
            @Param("categoriaId") Long categoriaId,
            @Param("marcaId") Long marcaId,
            @Param("proveedorId") Long proveedorId);

    /**
     * Productos activos para etiquetar: por nombre, código interno o código de
     * barras, y por categoría, marca y proveedor (cada filtro null no filtra).
     *
     * @param texto parte del nombre o del código, o el código de barras completo ("" = sin filtro de texto)
     */
    @Query("""
            select p from Producto p
              join fetch p.categoria c
              join fetch p.marca m
              join fetch p.proveedor pr
            where p.estadoRegistro = org.gestionComercio.enums.EstadoRegistro.ACTIVO
              and (:categoriaId is null or c.id = :categoriaId)
              and (:marcaId is null or m.id = :marcaId)
              and (:proveedorId is null or pr.id = :proveedorId)
              and (:texto = ''
                   or lower(p.nombre) like lower(concat('%', :texto, '%'))
                   or lower(p.codigo) like lower(concat('%', :texto, '%'))
                   or p.codigoBarras = :texto)
            order by p.nombre asc, p.id asc
            """)
    List<Producto> buscarParaEtiquetas(
            @Param("texto") String texto,
            @Param("categoriaId") Long categoriaId,
            @Param("marcaId") Long marcaId,
            @Param("proveedorId") Long proveedorId);

    Optional<Producto> findByIdAndEstadoRegistro(Long id, EstadoRegistro estadoRegistro);

    long countByEstadoRegistro(EstadoRegistro estadoRegistro);

    /*
     * El código interno (sin distinguir mayúsculas) y el código de barras son
     * únicos sólo entre los productos activos: un producto dado de baja libera
     * sus códigos. Por eso las búsquedas por código filtran por estado; entre
     * los dados de baja puede haber varios con el mismo código.
     */
    Optional<Producto> findFirstByCodigoIgnoreCaseAndEstadoRegistro(String codigo, EstadoRegistro estadoRegistro);

    Optional<Producto> findFirstByCodigoIgnoreCaseAndEstadoRegistroAndIdNot(
            String codigo, EstadoRegistro estadoRegistro, Long id);

    Optional<Producto> findFirstByCodigoBarrasAndEstadoRegistro(String codigoBarras, EstadoRegistro estadoRegistro);

    Optional<Producto> findFirstByCodigoBarrasAndEstadoRegistroAndIdNot(
            String codigoBarras, EstadoRegistro estadoRegistro, Long id);

    Optional<Producto> findFirstByCodigoBalanzaAndEstadoRegistro(Integer codigoBalanza, EstadoRegistro estadoRegistro);

    Optional<Producto> findFirstByCodigoBalanzaAndEstadoRegistroAndIdNot(
            Integer codigoBalanza, EstadoRegistro estadoRegistro, Long id);

    boolean existsByCategoriaIdAndEstadoRegistro(Long categoriaId, EstadoRegistro estadoRegistro);

    /**
     * true si algún producto, activo o dado de baja, usa el texto como código
     * de barras o como código interno. Al generar un código de barras interno
     * se descartan también los de productos dados de baja, para que se puedan
     * volver a habilitar sin conflicto.
     */
    boolean existsByCodigoBarrasOrCodigoIgnoreCase(String codigoBarras, String codigo);

    /**
     * Siguiente número para un EAN-13 interno (secuencia de V15__etiquetas.sql).
     * La secuencia no repite números aunque dos PC generen códigos a la vez.
     */
    @Query(value = "select nextval('seq_codigo_barras_interno')", nativeQuery = true)
    long siguienteNumeroCodigoBarrasInterno();

    // ------------------------------------------------------------------
    // Consulta de stock
    // ------------------------------------------------------------------

    /**
     * Existencias de los productos activos, ordenadas por nombre. Las reglas de
     * "stock bajo" y "sin stock" son las de {@code SituacionStock}.
     *
     * @param texto       parte del nombre o del código, o el código de barras completo
     *                    ("" = sin filtro de texto)
     * @param categoriaId categoría (null = todas)
     * @param filtro      nombre de un {@code FiltroStock}: TODOS, STOCK_BAJO o SIN_STOCK
     */
    @Query("""
            select new org.gestionComercio.dto.inventario.StockProductoDto(
                p.id, p.codigo, p.codigoBarras, p.nombre,
                c.id, c.nombre, m.nombre,
                p.unidadMedida, p.stock, p.stockMinimo, p.manejaStock, p.permiteStockNegativo, p.estadoRegistro)
            from Producto p
              join p.categoria c
              join p.marca m
            where p.estadoRegistro = org.gestionComercio.enums.EstadoRegistro.ACTIVO
              and (:categoriaId is null or c.id = :categoriaId)
              and (:texto = ''
                   or lower(p.nombre) like lower(concat('%', :texto, '%'))
                   or lower(p.codigo) like lower(concat('%', :texto, '%'))
                   or p.codigoBarras = :texto)
              and (:filtro = 'TODOS'
                   or (:filtro = 'STOCK_BAJO' and p.manejaStock = true
                       and (p.stock <= 0 or p.stock <= p.stockMinimo))
                   or (:filtro = 'SIN_STOCK' and p.manejaStock = true and p.stock <= 0))
            order by p.nombre asc
            """)
    List<StockProductoDto> consultarStock(
            @Param("texto") String texto,
            @Param("categoriaId") Long categoriaId,
            @Param("filtro") String filtro);

    /** Existencias de un producto, esté activo o dado de baja. */
    @Query("""
            select new org.gestionComercio.dto.inventario.StockProductoDto(
                p.id, p.codigo, p.codigoBarras, p.nombre,
                c.id, c.nombre, m.nombre,
                p.unidadMedida, p.stock, p.stockMinimo, p.manejaStock, p.permiteStockNegativo, p.estadoRegistro)
            from Producto p
              join p.categoria c
              join p.marca m
            where p.id = :id
            """)
    Optional<StockProductoDto> consultarStockDeProducto(@Param("id") Long id);

    /**
     * Existencias de los productos (activos o dados de baja) que tienen al menos
     * un movimiento de inventario, ordenadas por nombre.
     */
    @Query("""
            select new org.gestionComercio.dto.inventario.StockProductoDto(
                p.id, p.codigo, p.codigoBarras, p.nombre,
                c.id, c.nombre, m.nombre,
                p.unidadMedida, p.stock, p.stockMinimo, p.manejaStock, p.permiteStockNegativo, p.estadoRegistro)
            from Producto p
              join p.categoria c
              join p.marca m
            where exists (select 1 from MovimientoInventario mi where mi.producto = p)
            order by p.nombre asc
            """)
    List<StockProductoDto> consultarStockConMovimientos();

    /** Productos activos que manejan stock. */
    @Query("""
            select count(p) from Producto p
            where p.estadoRegistro = org.gestionComercio.enums.EstadoRegistro.ACTIVO
              and p.manejaStock = true
            """)
    long contarConControlDeStock();

    /** Productos activos que manejan stock y están en el mínimo o por debajo (incluye sin stock). */
    @Query("""
            select count(p) from Producto p
            where p.estadoRegistro = org.gestionComercio.enums.EstadoRegistro.ACTIVO
              and p.manejaStock = true
              and (p.stock <= 0 or p.stock <= p.stockMinimo)
            """)
    long contarConStockBajo();

    /** Productos activos que manejan stock y tienen stock en cero o negativo. */
    @Query("""
            select count(p) from Producto p
            where p.estadoRegistro = org.gestionComercio.enums.EstadoRegistro.ACTIVO
              and p.manejaStock = true
              and p.stock <= 0
            """)
    long contarSinStock();

    /**
     * Productos activos que manejan stock y tienen stock positivo, con su
     * precio de compra, ordenados por nombre. Para valorizar el inventario.
     */
    @Query("""
            select new org.gestionComercio.dto.reporte.ProductoValorizado(
                p.id, p.codigo, p.nombre, c.nombre, p.unidadMedida, p.stock, p.precioCompra)
            from Producto p
              join p.categoria c
            where p.estadoRegistro = org.gestionComercio.enums.EstadoRegistro.ACTIVO
              and p.manejaStock = true
              and p.stock > 0
            order by p.nombre asc, p.id asc
            """)
    List<ProductoValorizado> consultarValorizacion();
}
