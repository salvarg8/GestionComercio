package org.gestionComercio.service.impl;

import lombok.RequiredArgsConstructor;
import org.gestionComercio.dto.importacion.ResultadoImportacion;
import org.gestionComercio.dto.importacion.VistaPreviaImportacion;
import org.gestionComercio.entity.BaseEntity;
import org.gestionComercio.entity.Categoria;
import org.gestionComercio.entity.Marca;
import org.gestionComercio.entity.MovimientoInventario;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.entity.Proveedor;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.AccionImportacion;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.TipoMovimientoInventario;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ConcurrencyException;
import org.gestionComercio.importacion.ExcelProductos;
import org.gestionComercio.importacion.PlanillaProductos;
import org.gestionComercio.mapper.ProductoMapper;
import org.gestionComercio.repository.CategoriaRepository;
import org.gestionComercio.repository.MarcaRepository;
import org.gestionComercio.repository.ProductoRepository;
import org.gestionComercio.repository.ProveedorRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.ConfiguracionService;
import org.gestionComercio.service.ImportacionProductosService;
import org.gestionComercio.validation.ProductoValidator;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Cualquier excepción revierte la importación completa.
 *
 * <p>{@link PermisoCodigo#PRODUCTO_IMPORTAR} alcanza para todo lo que hace:
 * crear y editar productos, crear lo que falte y registrar el stock inicial.
 */
@Service
@RequiredArgsConstructor
@Transactional(rollbackFor = Exception.class)
public class ImportacionProductosServiceImpl implements ImportacionProductosService {

    static final String MOTIVO_STOCK = "Stock inicial (importación de productos)";

    private final ProductoRepository productoRepository;
    private final CategoriaRepository categoriaRepository;
    private final MarcaRepository marcaRepository;
    private final ProveedorRepository proveedorRepository;
    private final ProductoMapper productoMapper;
    private final ProductoValidator productoValidator;
    private final ConfiguracionService configuracionService;
    private final RegistradorMovimientosInventario registradorInventario;
    private final SesionUsuario sesionUsuario;

    @Transactional(readOnly = true)
    @Override
    public byte[] planillaModelo() {
        sesionUsuario.requerirPermiso(PermisoCodigo.PRODUCTO_IMPORTAR);
        return ExcelProductos.modelo();
    }

    @Transactional(readOnly = true)
    @Override
    public PlanillaProductos leer(byte[] archivo) {
        sesionUsuario.requerirPermiso(PermisoCodigo.PRODUCTO_IMPORTAR);
        return ExcelProductos.leer(archivo);
    }

    @Transactional(readOnly = true)
    @Override
    public VistaPreviaImportacion previsualizar(PlanillaProductos planilla, boolean crearFaltantes) {
        sesionUsuario.requerirPermiso(PermisoCodigo.PRODUCTO_IMPORTAR);
        return analizar(planilla, crearFaltantes).vista();
    }

    @Override
    public ResultadoImportacion importar(PlanillaProductos planilla, boolean crearFaltantes,
                                         VistaPreviaImportacion aprobada) {

        sesionUsuario.requerirPermiso(PermisoCodigo.PRODUCTO_IMPORTAR);

        AnalisisImportacion analisis = analizar(planilla, crearFaltantes);

        if (!analisis.vista().equals(aprobada)) {
            throw new BusinessException("Los productos cambiaron desde que se hizo la vista previa. "
                    + "No se importó nada: vuelva a elegir la planilla y revísela de nuevo.");
        }

        if (aprobada.cantidad(AccionImportacion.CREAR) + aprobada.cantidad(AccionImportacion.ACTUALIZAR) == 0) {
            throw new BusinessException("No hay nada para importar.");
        }

        try {
            return guardar(analisis.filas());
        } catch (OptimisticLockingFailureException e) {
            throw new ConcurrencyException("Otra operación modificó alguno de los productos durante la importación. "
                    + "No se importó nada; intente nuevamente.", e);
        } catch (DataIntegrityViolationException e) {
            throw new ConcurrencyException("Mientras se importaba, alguien cargó un producto, una categoría, una marca "
                    + "o un proveedor igual a uno de la planilla. No se importó nada; intente nuevamente.", e);
        }
    }

    private AnalisisImportacion analizar(PlanillaProductos planilla, boolean crearFaltantes) {

        if (planilla == null) {
            throw new BusinessException("Debe elegir la planilla.");
        }

        return new AnalisisImportacion(productoMapper, productoValidator, configuracionService.vigente(),
                crearFaltantes, productoRepository.buscar("", null), categoriaRepository.findAll(),
                marcaRepository.findAll(), proveedorRepository.findAll())
                .analizar(planilla);
    }

    private ResultadoImportacion guardar(List<AnalisisImportacion.Resuelta> filas) {

        Map<String, Categoria> categorias = new HashMap<>();
        Map<String, Marca> marcas = new HashMap<>();
        Map<String, Proveedor> proveedores = new HashMap<>();

        Map<Producto, BigDecimal> stock = new HashMap<>();
        List<Producto> conStock = new ArrayList<>();
        int creados = 0;
        int actualizados = 0;

        for (AnalisisImportacion.Resuelta fila : filas) {

            AccionImportacion accion = fila.vista().accion();

            if (accion != AccionImportacion.CREAR && accion != AccionImportacion.ACTUALIZAR) {
                continue;
            }

            Producto producto = fila.existente();

            if (producto == null) {
                producto = productoMapper.toEntity(fila.dto());
                producto.setId(null);
                producto.setEstadoRegistro(EstadoRegistro.ACTIVO);
                producto.inicializarStock();
                creados++;
            } else {
                productoMapper.updateEntity(fila.dto(), producto);
                actualizados++;
            }

            if (fila.categoria() != null) {
                producto.setCategoria(resolver(fila.dto().getCategoriaId(), fila.categoria(), categorias,
                        categoriaRepository::getReferenceById,
                        nombre -> categoriaRepository.save(Categoria.builder().nombre(nombre).build())));
            }

            if (fila.marca() != null) {
                producto.setMarca(resolver(fila.dto().getMarcaId(), fila.marca(), marcas,
                        marcaRepository::getReferenceById,
                        nombre -> marcaRepository.save(Marca.builder().nombre(nombre).build())));
            }

            if (fila.proveedor() != null) {
                producto.setProveedor(resolver(fila.dto().getProveedorId(), fila.proveedor(), proveedores,
                        proveedorRepository::getReferenceById,
                        nombre -> proveedorRepository.save(Proveedor.builder().razonSocial(nombre).build())));
            }

            producto = productoRepository.save(producto);

            if (fila.stockInicial() != null) {
                stock.put(producto, fila.stockInicial());
                conStock.add(producto);
            }
        }

        productoRepository.flush();
        registrarStock(conStock, stock);

        return new ResultadoImportacion(creados, actualizados, conStock.size(),
                categorias.size(), marcas.size(), proveedores.size());
    }

    /** @param creadas las que ya se crearon en esta importación, por nombre */
    private static <T extends BaseEntity> T resolver(Long id, String nombre, Map<String, T> creadas,
                                                     Function<Long, T> existente, Function<String, T> crear) {
        return id != null ? existente.apply(id)
                : creadas.computeIfAbsent(AnalisisImportacion.clave(nombre), clave -> crear.apply(nombre));
    }

    private void registrarStock(List<Producto> productos, Map<Producto, BigDecimal> stock) {

        if (productos.isEmpty()) {
            return;
        }

        Usuario usuario = registradorInventario.usuarioResponsable();

        registradorInventario.registrar(productos.stream()
                .<Supplier<MovimientoInventario>>map(producto -> () -> MovimientoInventario.nuevo()
                        .producto(producto)
                        .tipo(TipoMovimientoInventario.ENTRADA)
                        .cantidad(stock.get(producto))
                        .motivo(MOTIVO_STOCK)
                        .usuario(usuario)
                        .registrar())
                .toList());
    }

}
