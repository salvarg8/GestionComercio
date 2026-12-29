package org.gestionComercio.service.impl;

import lombok.RequiredArgsConstructor;
import org.gestionComercio.dto.listaprecio.ListaPrecioDto;
import org.gestionComercio.dto.listaprecio.OpcionListaPrecio;
import org.gestionComercio.dto.listaprecio.PrecioFijoDto;
import org.gestionComercio.entity.ListaPrecio;
import org.gestionComercio.entity.ListaPrecioProducto;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.FiltroEstado;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ConcurrencyException;
import org.gestionComercio.exception.EntityNotFoundException;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.precio.PreciosLista;
import org.gestionComercio.precio.PreciosVigentes;
import org.gestionComercio.repository.ListaPrecioRepository;
import org.gestionComercio.repository.ProductoRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.ListaPrecioService;
import org.gestionComercio.validation.ListaPrecioValidator;
import org.gestionComercio.validation.ValidationResult;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class ListaPrecioServiceImpl implements ListaPrecioService {

    private final ListaPrecioRepository listaPrecioRepository;
    private final ProductoRepository productoRepository;
    private final ListaPrecioValidator listaPrecioValidator;
    private final PreciosVigentes preciosVigentes;
    private final SesionUsuario sesionUsuario;

    @Transactional(readOnly = true)
    @Override
    public List<ListaPrecioDto> buscar(String texto, FiltroEstado filtro) {

        sesionUsuario.requerirPermiso(PermisoCodigo.LISTA_PRECIO_VER);

        EstadoRegistro estado = switch (filtro == null ? FiltroEstado.ACTIVOS : filtro) {
            case ACTIVOS -> EstadoRegistro.ACTIVO;
            case DADOS_DE_BAJA -> EstadoRegistro.INACTIVO;
            case TODOS -> null;
        };

        return listaPrecioRepository.buscar(texto == null ? "" : texto.trim(), estado).stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    @Override
    public ListaPrecioDto obtener(Long id) {

        sesionUsuario.requerirPermiso(PermisoCodigo.LISTA_PRECIO_GESTIONAR);

        ListaPrecio lista = buscar(id, EstadoRegistro.ACTIVO);
        ListaPrecioDto dto = toDto(lista);

        dto.setFijos(lista.getProductos().stream()
                .filter(ListaPrecioServiceImpl::vigente)
                .map(p -> opcion(p.getProducto()).conPrecio(p.getPrecio()))
                .sorted(Comparator.comparing(PrecioFijoDto::nombre, String.CASE_INSENSITIVE_ORDER))
                .collect(Collectors.toCollection(ArrayList::new)));

        return dto;
    }

    @Override
    public ListaPrecioDto guardar(ListaPrecioDto dto) {

        sesionUsuario.requerirPermiso(PermisoCodigo.LISTA_PRECIO_GESTIONAR);

        dto.setNombre(dto.getNombre() == null ? null : dto.getNombre().trim());

        ListaPrecio lista = dto.getId() == null ? new ListaPrecio() : buscar(dto.getId(), EstadoRegistro.ACTIVO);

        if (dto.getId() != null && !Objects.equals(dto.getVersion(), lista.getVersion())) {
            throw modificada(lista, null);
        }

        ValidationResult result = listaPrecioValidator.validate(dto);

        if (!result.hasErrors() && nombreRepetido(dto.getNombre(), dto.getId())) {
            result.addError("nombre", "Ya existe una lista con ese nombre.");
        }

        if (result.hasErrors()) {
            throw new ValidationException(result);
        }

        lista.setNombre(dto.getNombre());
        lista.setPorcentaje(dto.getPorcentaje().setScale(2));
        asignarFijos(lista, dto.getFijos());

        // Para que la versión cambie también cuando sólo cambian los precios fijos.
        lista.setFechaModificacion(LocalDateTime.now());

        try {
            return toDto(listaPrecioRepository.saveAndFlush(lista));
        } catch (OptimisticLockingFailureException e) {
            throw modificada(lista, e);
        }
    }

    /** Actualiza los que siguen, agrega los nuevos (o reactiva los que se habían quitado) y quita los que no están. */
    private void asignarFijos(ListaPrecio lista, List<PrecioFijoDto> fijos) {

        Map<Long, ListaPrecioProducto> actuales = lista.getProductos().stream()
                .collect(Collectors.toMap(p -> p.getProducto().getId(), Function.identity()));
        Map<Long, BigDecimal> nuevos = fijos.stream()
                .collect(Collectors.toMap(PrecioFijoDto::productoId, f -> f.precio().setScale(2)));

        actuales.forEach((productoId, actual) -> {
            BigDecimal precio = nuevos.get(productoId);
            actual.setEstadoRegistro(precio == null ? EstadoRegistro.INACTIVO : EstadoRegistro.ACTIVO);
            if (precio != null) {
                actual.setPrecio(precio);
            }
        });

        Map<Long, Producto> productos = productoRepository.findAllById(nuevos.keySet()).stream()
                .collect(Collectors.toMap(Producto::getId, Function.identity()));

        nuevos.forEach((productoId, precio) -> {

            if (actuales.containsKey(productoId)) {
                return;
            }

            Producto producto = productos.get(productoId);

            if (producto == null || producto.getEstadoRegistro() != EstadoRegistro.ACTIVO) {
                throw new BusinessException("Uno de los productos con precio fijo no existe o fue dado de baja. "
                        + "Quítelo de la lista.");
            }

            lista.getProductos().add(ListaPrecioProducto.builder()
                    .lista(lista).producto(producto).precio(precio).build());
        });
    }

    @Override
    public void darDeBaja(Long id) {

        sesionUsuario.requerirPermiso(PermisoCodigo.LISTA_PRECIO_GESTIONAR);

        ListaPrecio lista = buscar(id, EstadoRegistro.ACTIVO);
        lista.setEstadoRegistro(EstadoRegistro.INACTIVO);
        listaPrecioRepository.save(lista);
    }

    @Override
    public void habilitar(Long id) {

        sesionUsuario.requerirPermiso(PermisoCodigo.LISTA_PRECIO_GESTIONAR);

        ListaPrecio lista = buscar(id, EstadoRegistro.INACTIVO);

        if (nombreRepetido(lista.getNombre(), id)) {
            throw new BusinessException("No se puede habilitar: ya hay otra lista activa con el nombre \""
                    + lista.getNombre() + "\".");
        }

        lista.setEstadoRegistro(EstadoRegistro.ACTIVO);
        listaPrecioRepository.save(lista);
    }

    @Transactional(readOnly = true)
    @Override
    public List<PrecioFijoDto> productos() {

        sesionUsuario.requerirPermiso(PermisoCodigo.LISTA_PRECIO_GESTIONAR);

        return productoRepository.buscar("", EstadoRegistro.ACTIVO).stream()
                .map(ListaPrecioServiceImpl::opcion)
                .toList();
    }

    @Transactional(readOnly = true)
    @Override
    public List<OpcionListaPrecio> opciones() {

        requerirConsulta();

        return listaPrecioRepository.buscar("", EstadoRegistro.ACTIVO).stream()
                .map(l -> new OpcionListaPrecio(l.getId(), l.getNombre()))
                .toList();
    }

    @Transactional(readOnly = true)
    @Override
    public PreciosLista precios(Long listaId) {
        requerirConsulta();
        return preciosVigentes.deLista(listaId);
    }

    private void requerirConsulta() {
        sesionUsuario.requerirAlgunPermiso(PermisoCodigo.LISTA_PRECIO_VER, PermisoCodigo.LISTA_PRECIO_GESTIONAR,
                PermisoCodigo.CLIENTE_CREAR, PermisoCodigo.CLIENTE_EDITAR, PermisoCodigo.ETIQUETA_GENERAR);
    }

    private boolean nombreRepetido(String nombre, Long id) {
        return listaPrecioRepository.findFirstByNombreIgnoreCaseAndEstadoRegistro(nombre, EstadoRegistro.ACTIVO)
                .filter(l -> !l.getId().equals(id))
                .isPresent();
    }

    private static boolean vigente(ListaPrecioProducto precio) {
        return precio.getEstadoRegistro() == EstadoRegistro.ACTIVO;
    }

    private static ConcurrencyException modificada(ListaPrecio lista, Throwable causa) {
        return new ConcurrencyException("Otra persona modificó la lista \"" + lista.getNombre()
                + "\" mientras la editaba (o una actualización de precios cambió sus precios fijos). "
                + "Vuelva a abrirla para ver los datos actuales.", causa);
    }

    private ListaPrecio buscar(Long id, EstadoRegistro estado) {
        return listaPrecioRepository.findByIdAndEstadoRegistro(id, estado)
                .orElseThrow(() -> new EntityNotFoundException("No existe una lista de precios "
                        + (estado == EstadoRegistro.ACTIVO ? "activa" : "dada de baja") + " con ID: " + id));
    }

    private static PrecioFijoDto opcion(Producto p) {
        return new PrecioFijoDto(p.getId(), p.getCodigo(), p.getNombre(), p.getPrecioVenta(), null);
    }

    private ListaPrecioDto toDto(ListaPrecio lista) {
        return ListaPrecioDto.builder()
                .id(lista.getId())
                .version(lista.getVersion())
                .nombre(lista.getNombre())
                .porcentaje(lista.getPorcentaje())
                .cantidadFijos(listaPrecioRepository.contarFijos(lista.getId()))
                .cantidadClientes(listaPrecioRepository.contarClientes(lista.getId()))
                .estadoRegistro(lista.getEstadoRegistro())
                .build();
    }

}
