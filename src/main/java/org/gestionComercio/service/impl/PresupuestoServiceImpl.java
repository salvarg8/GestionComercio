package org.gestionComercio.service.impl;

import lombok.RequiredArgsConstructor;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.empresa.EmpresaDto;
import org.gestionComercio.dto.presupuesto.PresupuestoDto;
import org.gestionComercio.dto.presupuesto.PresupuestoParaVender;
import org.gestionComercio.dto.venta.DetalleVentaDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.entity.DetallePresupuesto;
import org.gestionComercio.entity.Presupuesto;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.enums.EstadoPresupuesto;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.Redondeo;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.EntityNotFoundException;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.mapper.ClienteMapper;
import org.gestionComercio.mapper.EmpresaMapper;
import org.gestionComercio.mapper.ProductoMapper;
import org.gestionComercio.mapper.VentaMapper;
import org.gestionComercio.precio.PreciosLista;
import org.gestionComercio.precio.PreciosVigentes;
import org.gestionComercio.promocion.ImporteRenglon;
import org.gestionComercio.promocion.ImporteRenglon.ProductoVendido;
import org.gestionComercio.promocion.ReglaPromocion;
import org.gestionComercio.report.ComprobanteVentaPdf;
import org.gestionComercio.repository.ClienteRepository;
import org.gestionComercio.repository.EmpresaRepository;
import org.gestionComercio.repository.PresupuestoRepository;
import org.gestionComercio.repository.ProductoRepository;
import org.gestionComercio.repository.PromocionRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.ConfiguracionService;
import org.gestionComercio.service.PresupuestoService;
import org.gestionComercio.util.CantidadUtils;
import org.gestionComercio.util.DateUtils;
import org.gestionComercio.validation.ValidationResult;
import org.gestionComercio.validation.VentaValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(rollbackFor = Exception.class)
public class PresupuestoServiceImpl implements PresupuestoService {

    static final int OBSERVACIONES_MAX = 500;
    static final int MOTIVO_MAX = 255;

    private final PresupuestoRepository presupuestoRepository;
    private final ProductoRepository productoRepository;
    private final ClienteRepository clienteRepository;
    private final PromocionRepository promocionRepository;
    private final EmpresaRepository empresaRepository;
    private final PreciosVigentes preciosVigentes;
    private final VentaValidator ventaValidator;
    private final ConfiguracionService configuracionService;
    private final VentaMapper ventaMapper;
    private final ProductoMapper productoMapper;
    private final ClienteMapper clienteMapper;
    private final EmpresaMapper empresaMapper;
    private final SesionUsuario sesionUsuario;

    @Override
    public PresupuestoDto guardar(VentaDto carrito, LocalDate validoHasta, String observaciones) {

        sesionUsuario.requerirPermiso(PermisoCodigo.PRESUPUESTO_CREAR);

        if (carrito == null) {
            throw new BusinessException("Debe indicar los productos del presupuesto.");
        }

        // Un presupuesto nuevo siempre se calcula con los precios de hoy.
        carrito.setPresupuestoId(null);
        carrito.setDescuento(Objects.requireNonNullElse(carrito.getDescuento(), BigDecimal.ZERO));

        ValidationResult result = ventaValidator.validarParaPresupuestar(carrito);
        validarValidez(validoHasta, result);
        validarRenglones(carrito.getDetalles(), result);

        String notas = observaciones == null || observaciones.isBlank() ? null : observaciones.trim();

        if (notas != null && notas.length() > OBSERVACIONES_MAX) {
            result.addError("observaciones",
                    "Las observaciones no pueden superar los " + OBSERVACIONES_MAX + " caracteres.");
        }

        if (result.hasErrors()) {
            throw new ValidationException(result);
        }

        PreciosLista precios = preciosVigentes.deCliente(carrito.getClienteId());

        Presupuesto presupuesto = Presupuesto.builder()
                .fecha(LocalDateTime.now())
                .validoHasta(validoHasta)
                .cliente(carrito.getClienteId() == null
                        ? null : clienteRepository.findById(carrito.getClienteId()).orElseThrow())
                .listaPrecios(precios.nombre())
                .usuario(sesionUsuario.getUsuario())
                .observaciones(notas)
                .build();

        calcular(presupuesto, carrito, precios);

        return toDto(presupuestoRepository.save(presupuesto), true);
    }

    private static void validarValidez(LocalDate validoHasta, ValidationResult result) {

        LocalDate hoy = LocalDate.now();

        if (validoHasta == null) {
            result.addError("validoHasta", "Indique hasta cuándo vale el presupuesto.");
        } else if (validoHasta.isBefore(hoy)) {
            result.addError("validoHasta", "La validez no puede ser anterior a hoy.");
        } else if (validoHasta.isAfter(hoy.plusYears(1))) {
            result.addError("validoHasta", "La validez no puede superar un año.");
        }
    }

    /** Un renglón por producto y sin importes de etiquetas de balanza, que son de algo ya pesado. */
    private static void validarRenglones(List<DetalleVentaDto> detalles, ValidationResult result) {

        Set<Long> vistos = new HashSet<>();

        for (int i = 0; detalles != null && i < detalles.size(); i++) {

            DetalleVentaDto detalle = detalles.get(i);

            if (detalle == null || detalle.getProductoId() == null) {
                continue;
            }

            if (detalle.getImporteEtiqueta() != null) {
                result.addError("detalles[" + i + "].importeEtiqueta", "Renglón " + (i + 1) + ": se cargó con una "
                        + "etiqueta de balanza con importe. Quítelo y agregue el producto con su peso para "
                        + "presupuestarlo.");
            } else if (!vistos.add(detalle.getProductoId())) {
                result.addError("detalles[" + i + "].productoId",
                        "Renglón " + (i + 1) + ": el producto está repetido.");
            }
        }
    }

    /** Los renglones y los totales, como los calcula la venta. */
    private void calcular(Presupuesto presupuesto, VentaDto carrito, PreciosLista precios) {

        Map<Long, Producto> productos = productoRepository
                .findAllById(carrito.getDetalles().stream().map(DetalleVentaDto::getProductoId).toList())
                .stream()
                .collect(Collectors.toMap(Producto::getId, Function.identity()));

        List<ReglaPromocion> promociones = promocionRepository.reglasDeHoy();
        BigDecimal subtotal = BigDecimal.ZERO.setScale(2);

        for (DetalleVentaDto renglon : carrito.getDetalles()) {

            Producto producto = productos.get(renglon.getProductoId());
            BigDecimal cantidad = CantidadUtils.normalizar(renglon.getCantidad());
            ImporteRenglon importe = ImporteRenglon.calcular(promociones, precios, ProductoVendido.de(producto),
                    cantidad, producto.getPrecioVenta().setScale(2), null);

            presupuesto.getDetalles().add(DetallePresupuesto.builder()
                    .presupuesto(presupuesto)
                    .producto(producto)
                    .cantidad(cantidad)
                    .precioUnitario(importe.precio())
                    .subtotal(importe.subtotal())
                    .promocion(importe.promocion())
                    .descuentoPromocion(importe.descuento())
                    .build());

            subtotal = subtotal.add(importe.subtotal());
        }

        BigDecimal descuento = carrito.getDescuento().setScale(2);
        BigDecimal total = subtotal.subtract(descuento);
        BigDecimal redondeado = Objects.requireNonNullElse(
                configuracionService.vigente().getRedondeo(), Redondeo.SIN_REDONDEO).totalDeVenta(total);

        presupuesto.setSubtotal(subtotal);
        presupuesto.setDescuento(descuento.add(total.subtract(redondeado)));
        presupuesto.setTotal(redondeado);
    }

    @Transactional(readOnly = true)
    @Override
    public List<PresupuestoDto> listar(LocalDate desde, LocalDate hasta, EstadoPresupuesto estado) {

        sesionUsuario.requerirPermiso(PermisoCodigo.PRESUPUESTO_VER);

        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new BusinessException("La fecha desde no puede ser posterior a la fecha hasta.");
        }

        LocalDate hoy = LocalDate.now();

        return presupuestoRepository.buscar(
                        desde == null ? null : desde.atStartOfDay(), DateUtils.finDelDia(hasta)).stream()
                .filter(p -> estado == null || p.estadoAl(hoy) == estado)
                .map(p -> toDto(p, false))
                .toList();
    }

    @Transactional(readOnly = true)
    @Override
    public PresupuestoDto obtener(Long id) {
        sesionUsuario.requerirPermiso(PermisoCodigo.PRESUPUESTO_VER);
        return toDto(buscar(id), true);
    }

    @Transactional(readOnly = true)
    @Override
    public byte[] generarPdf(Long id) {

        sesionUsuario.requerirAlgunPermiso(PermisoCodigo.PRESUPUESTO_VER, PermisoCodigo.PRESUPUESTO_CREAR);

        Presupuesto presupuesto = buscar(id);

        // Directamente del repositorio: no hace falta el permiso de ver la configuración.
        EmpresaDto empresa = empresaRepository.findFirstByOrderByIdAsc()
                .map(empresaMapper::toDto)
                .orElseThrow(() -> new EntityNotFoundException(
                        "No hay datos de la empresa cargados. Complételos en Configuración."));

        ClienteDto cliente = presupuesto.getCliente() == null ? null : clienteMapper.toDto(presupuesto.getCliente());

        return ComprobanteVentaPdf.generarPresupuesto(toDto(presupuesto, true), empresa, cliente,
                ComprobanteVentaServiceImpl.opciones(configuracionService.vigente()));
    }

    @Transactional(readOnly = true)
    @Override
    public PresupuestoParaVender paraVender(Long id) {

        sesionUsuario.requerirPermiso(PermisoCodigo.PRESUPUESTO_VER);
        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_CREAR);

        Presupuesto presupuesto = buscar(id);
        requerirAbierto(presupuesto, "convertir en venta");

        if (presupuesto.getCliente() != null
                && presupuesto.getCliente().getEstadoRegistro() != EstadoRegistro.ACTIVO) {
            throw new BusinessException("El cliente del presupuesto está dado de baja. "
                    + "Vuelva a habilitarlo para convertirlo en venta.");
        }

        List<PresupuestoParaVender.Renglon> renglones = new ArrayList<>();
        List<String> noDisponibles = new ArrayList<>();

        for (DetallePresupuesto d : presupuesto.getDetalles()) {
            if (d.getProducto().getEstadoRegistro() == EstadoRegistro.ACTIVO) {
                renglones.add(new PresupuestoParaVender.Renglon(
                        productoMapper.toDto(d.getProducto()), d.getCantidad()));
            } else {
                noDisponibles.add(d.getProducto().getNombre());
            }
        }

        return new PresupuestoParaVender(toDto(presupuesto, true), renglones, noDisponibles);
    }

    @Override
    public PresupuestoDto anular(Long id, String motivo) {

        sesionUsuario.requerirPermiso(PermisoCodigo.PRESUPUESTO_ANULAR);

        if (motivo == null || motivo.isBlank()) {
            throw new BusinessException("Debe indicar el motivo de la anulación.");
        }

        if (motivo.trim().length() > MOTIVO_MAX) {
            throw new BusinessException("El motivo no puede superar los " + MOTIVO_MAX + " caracteres.");
        }

        Presupuesto presupuesto = presupuestoRepository.findParaModificar(requerirId(id))
                .orElseThrow(() -> noExiste(id));
        requerirAbierto(presupuesto, "anular");

        presupuesto.setEstado(EstadoPresupuesto.ANULADO);
        presupuesto.setFechaAnulacion(LocalDateTime.now());
        presupuesto.setMotivoAnulacion(motivo.trim());
        presupuesto.setUsuarioAnulacion(sesionUsuario.getUsuario());

        return toDto(presupuestoRepository.save(presupuesto), true);
    }

    private static void requerirAbierto(Presupuesto presupuesto, String accion) {
        if (!presupuesto.getEstado().abierto()) {
            throw new BusinessException("El " + PresupuestoDto.titulo(presupuesto.getId()).toLowerCase()
                    + " está " + presupuesto.getEstado().getDescripcion().toLowerCase()
                    + ": no se puede " + accion + ".");
        }
    }

    private Presupuesto buscar(Long id) {
        return presupuestoRepository.findConDetalles(requerirId(id)).orElseThrow(() -> noExiste(id));
    }

    private static Long requerirId(Long id) {
        if (id == null) {
            throw new BusinessException("Debe indicar el presupuesto.");
        }
        return id;
    }

    private static EntityNotFoundException noExiste(Long id) {
        return new EntityNotFoundException("No existe un presupuesto con ID: " + id);
    }

    private PresupuestoDto toDto(Presupuesto p, boolean conDetalles) {
        return new PresupuestoDto(
                p.getId(),
                p.getFecha(),
                p.getValidoHasta(),
                p.getCliente() == null ? null : p.getCliente().getId(),
                ventaMapper.nombreCliente(p.getCliente()),
                p.getListaPrecios(),
                ventaMapper.nombreCompleto(p.getUsuario()),
                p.getSubtotal(),
                p.getDescuento(),
                p.getTotal(),
                p.getObservaciones(),
                p.estadoAl(LocalDate.now()),
                p.getVenta() == null ? null : p.getVenta().getId(),
                p.getVenta() == null ? null : VentaServiceImpl.referencia(p.getVenta()),
                p.getFechaAnulacion(),
                p.getMotivoAnulacion(),
                ventaMapper.nombreCompleto(p.getUsuarioAnulacion()),
                conDetalles ? p.getDetalles().stream().map(PresupuestoServiceImpl::toDto).toList() : List.of());
    }

    private static DetalleVentaDto toDto(DetallePresupuesto d) {
        return DetalleVentaDto.builder()
                .productoId(d.getProducto().getId())
                .productoCodigo(d.getProducto().getCodigo())
                .productoNombre(d.getProducto().getNombre())
                .productoUnidadMedida(d.getProducto().getUnidadMedida())
                .cantidad(d.getCantidad())
                .precioUnitario(d.getPrecioUnitario())
                .subtotal(d.getSubtotal())
                .promocion(d.getPromocion())
                .descuentoPromocion(d.getDescuentoPromocion())
                .build();
    }

}
