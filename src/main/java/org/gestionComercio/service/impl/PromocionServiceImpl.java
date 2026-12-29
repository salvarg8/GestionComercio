package org.gestionComercio.service.impl;

import lombok.RequiredArgsConstructor;
import org.gestionComercio.dto.promocion.OpcionPromocion;
import org.gestionComercio.dto.promocion.PromocionDto;
import org.gestionComercio.entity.BaseEntity;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.entity.Promocion;
import org.gestionComercio.enums.AlcancePromocion;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.FiltroEstado;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.exception.EntityNotFoundException;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.repository.CategoriaRepository;
import org.gestionComercio.repository.MarcaRepository;
import org.gestionComercio.repository.ProductoRepository;
import org.gestionComercio.repository.PromocionRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.PromocionService;
import org.gestionComercio.validation.PromocionValidator;
import org.gestionComercio.validation.ValidationResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional
public class PromocionServiceImpl implements PromocionService {

    private final PromocionRepository promocionRepository;
    private final ProductoRepository productoRepository;
    private final CategoriaRepository categoriaRepository;
    private final MarcaRepository marcaRepository;
    private final PromocionValidator promocionValidator;
    private final SesionUsuario sesionUsuario;

    @Transactional(readOnly = true)
    @Override
    public List<PromocionDto> buscar(String texto, FiltroEstado filtro) {

        sesionUsuario.requerirPermiso(PermisoCodigo.PROMOCION_VER);

        EstadoRegistro estado = switch (filtro == null ? FiltroEstado.ACTIVOS : filtro) {
            case ACTIVOS -> EstadoRegistro.ACTIVO;
            case DADOS_DE_BAJA -> EstadoRegistro.INACTIVO;
            case TODOS -> null;
        };

        return promocionRepository.buscar(texto == null ? "" : texto.trim(), estado).stream()
                .map(PromocionServiceImpl::toDto)
                .toList();
    }

    @Override
    public PromocionDto guardar(PromocionDto dto) {

        sesionUsuario.requerirPermiso(PermisoCodigo.PROMOCION_GESTIONAR);

        dto.setNombre(dto.getNombre() == null ? null : dto.getNombre().trim());

        Promocion promocion = dto.getId() == null
                ? new Promocion()
                : buscar(dto.getId(), EstadoRegistro.ACTIVO);

        ValidationResult result = promocionValidator.validate(dto);

        if (!result.hasErrors()) {
            asignarAlcance(promocion, dto, result);
        }

        if (result.hasErrors()) {
            throw new ValidationException(result);
        }

        boolean conPorcentaje = dto.getTipo().usaPorcentaje();

        promocion.setNombre(dto.getNombre());
        promocion.setTipo(dto.getTipo());
        promocion.setPorcentaje(conPorcentaje ? dto.getPorcentaje().setScale(2) : null);
        promocion.setLleva(conPorcentaje ? null : dto.getLleva());
        promocion.setPaga(conPorcentaje ? null : dto.getPaga());
        promocion.setDesde(dto.getDesde());
        promocion.setHasta(dto.getHasta());

        return toDto(promocionRepository.save(promocion));
    }

    @Override
    public void darDeBaja(Long id) {
        sesionUsuario.requerirPermiso(PermisoCodigo.PROMOCION_GESTIONAR);
        promocionRepository.save(cambiarEstado(buscar(id, EstadoRegistro.ACTIVO), EstadoRegistro.INACTIVO));
    }

    @Override
    public void habilitar(Long id) {
        sesionUsuario.requerirPermiso(PermisoCodigo.PROMOCION_GESTIONAR);
        promocionRepository.save(cambiarEstado(buscar(id, EstadoRegistro.INACTIVO), EstadoRegistro.ACTIVO));
    }

    @Transactional(readOnly = true)
    @Override
    public List<OpcionPromocion> opciones(AlcancePromocion alcance) {

        sesionUsuario.requerirPermiso(PermisoCodigo.PROMOCION_GESTIONAR);

        return switch (alcance) {
            case PRODUCTO -> productoRepository.buscar("", EstadoRegistro.ACTIVO).stream()
                    .map(p -> new OpcionPromocion(p.getId(), nombre(p))).toList();
            case CATEGORIA -> categoriaRepository.findAll().stream()
                    .filter(PromocionServiceImpl::activa)
                    .map(c -> new OpcionPromocion(c.getId(), c.getNombre()))
                    .sorted((a, b) -> a.nombre().compareToIgnoreCase(b.nombre())).toList();
            case MARCA -> marcaRepository.findByEstadoRegistroOrderByNombreAsc(EstadoRegistro.ACTIVO).stream()
                    .map(m -> new OpcionPromocion(m.getId(), m.getNombre())).toList();
        };
    }

    /** Uno nuevo tiene que estar activo; el que ya tenía se conserva aunque se haya dado de baja. */
    private void asignarAlcance(Promocion promocion, PromocionDto dto, ValidationResult result) {

        Long id = dto.getAlcanceId();
        var producto = dto.getAlcance() == AlcancePromocion.PRODUCTO
                ? elegido(productoRepository.findById(id), promocion.getProducto(), result) : null;
        var categoria = dto.getAlcance() == AlcancePromocion.CATEGORIA
                ? elegido(categoriaRepository.findById(id), promocion.getCategoria(), result) : null;
        var marca = dto.getAlcance() == AlcancePromocion.MARCA
                ? elegido(marcaRepository.findById(id), promocion.getMarca(), result) : null;

        if (!result.hasErrors()) {
            promocion.setProducto(producto);
            promocion.setCategoria(categoria);
            promocion.setMarca(marca);
        }
    }

    private static <T extends BaseEntity> T elegido(Optional<T> elegido, T actual, ValidationResult result) {

        boolean valido = elegido.isPresent() && (activa(elegido.get())
                || (actual != null && elegido.get().getId().equals(actual.getId())));

        if (!valido) {
            result.addError("alcanceId", "Lo elegido no existe o fue dado de baja.");
        }

        return elegido.orElse(null);
    }

    private static boolean activa(BaseEntity entidad) {
        return entidad.getEstadoRegistro() == EstadoRegistro.ACTIVO;
    }

    private static Promocion cambiarEstado(Promocion promocion, EstadoRegistro estado) {
        promocion.setEstadoRegistro(estado);
        return promocion;
    }

    private Promocion buscar(Long id, EstadoRegistro estado) {
        return promocionRepository.findByIdAndEstadoRegistro(id, estado)
                .orElseThrow(() -> new EntityNotFoundException("No existe una promoción "
                        + (estado == EstadoRegistro.ACTIVO ? "activa" : "dada de baja") + " con ID: " + id));
    }

    private static String nombre(Producto producto) {
        return producto.getNombre() + " (" + producto.getCodigo() + ")";
    }

    private static PromocionDto toDto(Promocion p) {

        AlcancePromocion alcance = p.getProducto() != null ? AlcancePromocion.PRODUCTO
                : p.getCategoria() != null ? AlcancePromocion.CATEGORIA : AlcancePromocion.MARCA;

        BaseEntity elegido = switch (alcance) {
            case PRODUCTO -> p.getProducto();
            case CATEGORIA -> p.getCategoria();
            case MARCA -> p.getMarca();
        };
        String nombre = switch (alcance) {
            case PRODUCTO -> nombre(p.getProducto());
            case CATEGORIA -> p.getCategoria().getNombre();
            case MARCA -> p.getMarca().getNombre();
        };

        return PromocionDto.builder()
                .id(p.getId())
                .nombre(p.getNombre())
                .tipo(p.getTipo())
                .porcentaje(p.getPorcentaje())
                .lleva(p.getLleva())
                .paga(p.getPaga())
                .alcance(alcance)
                .alcanceId(elegido.getId())
                .alcanceNombre(nombre)
                .desde(p.getDesde())
                .hasta(p.getHasta())
                .estadoRegistro(p.getEstadoRegistro())
                .build();
    }

}
