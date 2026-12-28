package org.gestionComercio.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.gestionComercio.balanza.FormatoEtiquetaBalanza;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.caja.EstadoEfectivoCaja;
import org.gestionComercio.dto.configuracion.ConfiguracionDto;
import org.gestionComercio.dto.inventario.LineaInventario;
import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.dto.producto.ProductoDto;
import org.gestionComercio.dto.venta.AutorizacionCredito;
import org.gestionComercio.dto.venta.DetalleVentaDto;
import org.gestionComercio.dto.venta.EtiquetaBalanzaDto;
import org.gestionComercio.dto.venta.PagoVentaDto;
import org.gestionComercio.dto.venta.ResumenVentas;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.dto.venta.VentasPorCaja;
import org.gestionComercio.entity.Caja;
import org.gestionComercio.entity.Cliente;
import org.gestionComercio.entity.CobroQr;
import org.gestionComercio.entity.ComprobanteArca;
import org.gestionComercio.entity.DetalleCobroQr;
import org.gestionComercio.entity.DetalleVenta;
import org.gestionComercio.entity.Devolucion;
import org.gestionComercio.entity.MovimientoCaja;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.entity.Venta;
import org.gestionComercio.enums.EstadoCaja;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.EstadoVenta;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.OrigenMovimientoInventario;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.Redondeo;
import org.gestionComercio.enums.TipoComprobante;
import org.gestionComercio.enums.TipoMovimientoCaja;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.EntityNotFoundException;
import org.gestionComercio.exception.LimiteCreditoExcedidoException;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.mapper.ClienteMapper;
import org.gestionComercio.mapper.ComprobanteArcaMapper;
import org.gestionComercio.mapper.ProductoMapper;
import org.gestionComercio.mapper.VentaMapper;
import org.gestionComercio.precio.PreciosLista;
import org.gestionComercio.precio.PreciosVigentes;
import org.gestionComercio.promocion.ImporteRenglon;
import org.gestionComercio.promocion.ImporteRenglon.ProductoVendido;
import org.gestionComercio.promocion.ReglaPromocion;
import org.gestionComercio.repository.CajaRepository;
import org.gestionComercio.repository.ClienteRepository;
import org.gestionComercio.repository.CobroQrRepository;
import org.gestionComercio.repository.DevolucionRepository;
import org.gestionComercio.repository.MovimientoCajaRepository;
import org.gestionComercio.repository.MovimientoCuentaCorrienteRepository;
import org.gestionComercio.repository.NumeradorComprobanteRepository;
import org.gestionComercio.repository.PresupuestoRepository;
import org.gestionComercio.repository.ProductoRepository;
import org.gestionComercio.repository.PromocionRepository;
import org.gestionComercio.repository.VentaRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.util.DateUtils;
import org.gestionComercio.service.ConfiguracionService;
import org.gestionComercio.service.InventarioComprobanteService;
import org.gestionComercio.service.VentaService;
import org.gestionComercio.service.impl.arca.EmisionComprobantesArca;
import org.gestionComercio.util.CantidadUtils;
import org.gestionComercio.util.CurrencyUtils;
import org.gestionComercio.validation.ValidationResult;
import org.gestionComercio.validation.VentaValidator;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Cualquier excepción revierte la transacción completa: venta, stock y caja
 * se confirman o se descartan juntos.
 */
@Service
@RequiredArgsConstructor
@Transactional(rollbackFor = Exception.class)
@Slf4j
public class VentaServiceImpl implements VentaService {

    /** Largo de las columnas de texto (motivos y descripciones). */
    static final int TEXTO_MAX = 255;

    private final VentaRepository ventaRepository;
    private final NumeradorComprobanteRepository numeradorComprobanteRepository;
    private final ProductoRepository productoRepository;
    private final ClienteRepository clienteRepository;
    private final CajaRepository cajaRepository;
    private final MovimientoCajaRepository movimientoCajaRepository;
    private final InventarioComprobanteService inventarioComprobanteService;
    private final EmisionComprobantesArca emisionComprobantesArca;
    private final VentaValidator ventaValidator;
    private final VentaMapper ventaMapper;
    private final ProductoMapper productoMapper;
    private final ClienteMapper clienteMapper;
    private final SesionUsuario sesionUsuario;
    private final ConfiguracionService configuracionService;
    private final ControlEfectivoCaja controlEfectivoCaja;
    private final CobroQrRepository cobroQrRepository;
    private final LibroCuentaCorriente libroCuentaCorriente;
    private final MovimientoCuentaCorrienteRepository movimientoCuentaCorrienteRepository;
    private final AutorizadorEncargado autorizadorEncargado;
    private final DevolucionRepository devolucionRepository;
    private final PromocionRepository promocionRepository;
    private final PreciosVigentes preciosVigentes;
    private final PresupuestoRepository presupuestoRepository;
    private final ComprobanteArcaMapper comprobanteArcaMapper;

    @Override
    public VentaDto registrar(VentaDto dto) {
        return registrar(dto, null);
    }

    @Override
    public VentaDto registrar(VentaDto dto, AutorizacionCredito autorizacion) {

        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_CREAR);

        if (dto == null) {
            throw new BusinessException("Debe indicar los datos de la venta.");
        }

        Usuario usuario = sesionUsuario.getUsuario();
        ConfiguracionDto configuracion = configuracionService.vigente();

        // Sin caja abierta, la venta queda sin caja si la configuración lo permite.
        Caja caja = cajaRepository
                .findFirstByUsuarioIdAndEstadoCajaOrderByFechaAperturaDesc(usuario.getId(), EstadoCaja.ABIERTA)
                .orElse(null);

        if (caja == null && configuracion.exigeCaja()) {
            throw new BusinessException(
                    "No tiene una caja abierta. Debe abrir la caja antes de registrar una venta.");
        }

        // Con demasiado efectivo en caja, no se vende hasta retirar dinero.
        if (caja != null) {
            controlEfectivoCaja.verificarQuePuedeVender(caja);
        }

        normalizar(dto);

        ValidationResult result = ventaValidator.validate(dto);

        if (result.hasErrors()) {
            throw new ValidationException(result);
        }

        Venta venta = armarVenta(dto, usuario, caja, configuracion.getRedondeo());

        venta.setUsuarioAutorizacionCredito(controlarLimiteCredito(venta, autorizacion));

        // Antes de convertir el presupuesto: esa actualización vacía el contexto de persistencia.
        VentaDto guardada = ventaMapper.toDto(guardar(venta));

        if (dto.getPresupuestoId() != null) {

            // Si otra venta lo convirtió a la vez, ésta se revierte entera.
            if (presupuestoRepository.convertir(dto.getPresupuestoId(), guardada.getId(), usuario.getId()) == 0) {
                throw new BusinessException("El presupuesto ya se convirtió en otra venta o fue anulado.");
            }

            guardada.setPresupuestoId(dto.getPresupuestoId());
        }

        return guardada;
    }

    /**
     * En cuenta corriente, bloquea al cliente (hasta el fin de la transacción,
     * así dos ventas simultáneas no pasan juntas el límite) y controla que su
     * saldo más el total no supere su límite de crédito.
     *
     * @return quien autorizó superar el límite, o null si no hizo falta
     */
    private Usuario controlarLimiteCredito(Venta venta, AutorizacionCredito autorizacion) {

        if (venta.getFormaPago() != FormaPago.CUENTA_CORRIENTE || venta.getTotal().signum() <= 0) {
            return null;
        }

        Cliente cliente = clienteRepository.findParaModificar(venta.getCliente().getId()).orElseThrow();

        BigDecimal limite = cliente.getLimiteCredito();

        if (limite == null) {
            return null;
        }

        BigDecimal saldo = movimientoCuentaCorrienteRepository.saldo(cliente.getId());

        if (saldo.add(venta.getTotal()).compareTo(limite) <= 0) {
            return null;
        }

        if (autorizacion == null) {
            throw new LimiteCreditoExcedidoException(
                    clienteMapper.toDto(cliente).getNombreCompleto(), limite, saldo, venta.getTotal());
        }

        return autorizadorEncargado.autorizar(PermisoCodigo.CUENTA_CORRIENTE_AUTORIZAR_LIMITE,
                autorizacion.usuario(), autorizacion.password(), "superar el límite de crédito del cliente");
    }

    @Override
    public VentaDto registrarCobroQr(Long cobroId) {

        sesionUsuario.requerirAlgunPermiso(PermisoCodigo.VENTA_CREAR, PermisoCodigo.COBRO_QR_RESOLVER);

        if (cobroId == null) {
            throw new BusinessException("Debe indicar el cobro con QR.");
        }

        CobroQr cobro = cobroQrRepository.findConDetallesById(cobroId)
                .orElseThrow(() -> new EntityNotFoundException("No existe un cobro con QR con ID: " + cobroId));

        if (cobro.getVenta() != null) {
            throw new BusinessException("El cobro con QR " + cobro.getReferencia()
                    + " ya tiene una venta registrada.");
        }

        if (cobro.getEstado() != EstadoCobroQr.ACREDITADO) {
            throw new BusinessException("El cobro con QR " + cobro.getReferencia() + " no está acreditado ("
                    + cobro.getEstado().getDescripcion().toLowerCase() + "): no se puede registrar su venta.");
        }

        // No se controla el efectivo de la caja: un cobro con QR no le suma efectivo.
        Venta venta = guardar(armarVenta(cobro, cajaDeLaVenta(cobro)));

        Long presupuestoId = cobro.getPresupuesto() == null ? null : cobro.getPresupuesto().getId();

        // Antes de asignar la venta al cobro: esa actualización vacía el contexto de persistencia.
        VentaDto guardada = ventaMapper.toDto(venta);

        // Si otra transacción registró la venta de este cobro a la vez, ésta se revierte entera.
        if (cobroQrRepository.asignarVenta(cobro.getId(), venta.getId()) == 0) {
            throw new BusinessException("El cobro con QR " + cobro.getReferencia()
                    + " no está acreditado o ya tiene una venta registrada.");
        }

        if (presupuestoId != null) {

            // El cliente ya pagó: si mientras tanto se convirtió en otra venta o se anuló, ésta queda sin presupuesto.
            if (presupuestoRepository.convertir(presupuestoId, guardada.getId(),
                    sesionUsuario.getUsuario().getId()) == 1) {
                guardada.setPresupuestoId(presupuestoId);
            } else {
                log.warn("La venta {} se cobró con el presupuesto {}, que ya no estaba pendiente.",
                        guardada.getId(), presupuestoId);
            }
        }

        return guardada;
    }

    /**
     * Numera (salvo las facturas), guarda la venta, registra su factura, la
     * salida de stock y, con caja, el ingreso de lo cobrado en efectivo. Una
     * venta en cuenta corriente no mueve caja: suma su total a la cuenta del
     * cliente (y queda PAGADA si el saldo a favor del cliente la cubre).
     *
     * @return la venta guardada; si es en cuenta corriente, leída de nuevo con su estado final
     */
    private Venta guardar(Venta venta) {

        // Las facturas no usan la numeración interna: su número lo da ARCA al autorizarlas.
        if (!venta.getTipoComprobante().esFactura()) {
            venta.setNumeroComprobante(numeradorComprobanteRepository.siguiente(venta.getTipoComprobante()));
        }

        venta = ventaRepository.save(venta);

        if (venta.getTipoComprobante().esFactura()) {
            emisionComprobantesArca.registrarFactura(venta);
        }

        String referencia = referencia(venta);

        inventarioComprobanteService.registrarSalidas(
                OrigenMovimientoInventario.VENTA, venta.getId(), lineasDeInventario(venta), referencia);

        Caja caja = venta.getCaja();
        BigDecimal efectivo = venta.pagadoCon(FormaPago.EFECTIVO);

        if (caja != null && efectivo.signum() > 0) {

            movimientoCajaRepository.save(MovimientoCaja.builder()
                    .fecha(venta.getFecha())
                    .tipo(TipoMovimientoCaja.VENTA)
                    .descripcion(referencia)
                    .importe(efectivo)
                    .caja(caja)
                    .usuario(venta.getUsuario())
                    .build());
        }

        if (venta.getFormaPago() == FormaPago.CUENTA_CORRIENTE && venta.getTotal().signum() > 0) {

            // Bloquea al cliente: sus ventas, pagos y anulaciones se imputan de a una.
            clienteRepository.findParaModificar(venta.getCliente().getId()).orElseThrow();

            libroCuentaCorriente.cargarVenta(venta, referencia, venta.getUsuario());

            // Imputar vació el contexto de persistencia y pudo dejar la venta PAGADA.
            venta = ventaRepository.findConDetalles(venta.getId()).orElseThrow();
        }

        return venta;
    }

    @Override
    public VentaDto anular(Long ventaId, String motivo) {

        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_ANULAR);

        if (ventaId == null) {
            throw new BusinessException("La venta es obligatoria.");
        }

        String motivoAnulacion = validarMotivo(motivo);

        // En cuenta corriente, primero el cliente y después la venta: el mismo orden que un pago,
        // que bloquea al cliente y después actualiza sus ventas.
        ventaRepository.findClienteCuentaCorriente(ventaId).ifPresent(clienteRepository::findParaModificar);

        Venta venta = ventaRepository.findParaModificar(ventaId)
                .orElseThrow(() -> new EntityNotFoundException("No existe una venta con ID: " + ventaId));

        String referencia = "venta " + referencia(venta);

        if (venta.getEstadoVenta() == EstadoVenta.ANULADA) {
            throw new BusinessException("La " + referencia + " ya está anulada.");
        }

        if (venta.getEstadoVenta() != EstadoVenta.PAGADA && venta.getEstadoVenta() != EstadoVenta.PENDIENTE) {
            throw new BusinessException("Sólo se pueden anular ventas pagadas o pendientes; la "
                    + referencia + " está " + venta.getEstadoVenta().getDescripcion().toLowerCase()
                    + ".");
        }

        if (devolucionRepository.existsByVentaId(ventaId)) {
            throw new BusinessException("La " + referencia + " tiene devoluciones: no se puede anular entera. "
                    + "Para dejarla sin efecto, registre la devolución de lo que queda.");
        }

        Usuario usuario = sesionUsuario.getUsuario();

        // Si estaba facturada: nota de crédito pendiente, o se cancela la factura no enviada.
        // Falla (sin tocar nada) si la factura se envió y no se sabe si ARCA la autorizó.
        emisionComprobantesArca.anularVenta(venta);

        // Primero la caja: si no se puede devolver el efectivo, no se toca nada.
        // Una venta registrada sin caja no ingresó efectivo a ninguna, así que no se devuelve de una.
        // De un pago combinado, por la caja vuelve sólo la parte en efectivo.
        BigDecimal efectivo = venta.pagadoCon(FormaPago.EFECTIVO);
        boolean devuelveEfectivo = venta.getCaja() != null && efectivo.signum() > 0;
        Caja caja = devuelveEfectivo ? cajaParaDevolucion(venta, efectivo, usuario) : null;

        inventarioComprobanteService.revertir(OrigenMovimientoInventario.VENTA, venta.getId(),
                recortar("Anulación de " + referencia + ": " + motivoAnulacion));

        LocalDateTime ahora = LocalDateTime.now();

        if (devuelveEfectivo) {

            movimientoCajaRepository.save(MovimientoCaja.builder()
                    .fecha(ahora)
                    .tipo(TipoMovimientoCaja.ANULACION_VENTA)
                    .descripcion("Anulación de " + referencia)
                    .importe(efectivo)
                    .caja(caja)
                    .usuario(usuario)
                    .build());
        }

        venta.setEstadoVenta(EstadoVenta.ANULADA);
        venta.setFechaAnulacion(ahora);
        venta.setMotivoAnulacion(motivoAnulacion);
        venta.setUsuarioAnulacion(usuario);

        // Antes de descontar la deuda y de pedir el reembolso: las dos vacían el contexto de persistencia.
        VentaDto anulada = ventaMapper.toDto(ventaRepository.save(venta));

        // En cuenta corriente se descuenta la deuda: lo que ya se había pagado queda como saldo a favor.
        libroCuentaCorriente.anularVenta(venta, recortar("Anulación de " + referencia + ": " + motivoAnulacion),
                usuario);

        // Último paso: el reembolso queda pedido sólo si todo lo anterior se pudo hacer.
        anulada.setCobroQr(pedirReembolso(venta.getId(), referencia, ahora));

        return anulada;
    }

    /**
     * Si la venta se cobró con QR, deja pedido el reembolso total del cobro:
     * lo marca como reembolso en proceso con su clave de idempotencia, en esta
     * misma transacción y sin llamar a Mercado Pago. Si la anulación se
     * revierte, no queda nada pedido. El pedido se envía después, fuera de la
     * transacción ({@link org.gestionComercio.service.CobroQrService#reembolsar}).
     *
     * @return el cobro de la venta, o null si no se cobró con QR
     */
    private CobroQrDto pedirReembolso(Long ventaId, String referencia, LocalDateTime ahora) {

        CobroQr cobro = cobroQrRepository.findByVentaId(ventaId).orElse(null);

        if (cobro == null) {
            return null;
        }

        // Un reembolso ya en proceso o hecho (por ejemplo, desde Mercado Pago) no se vuelve a pedir.
        if (cobro.getEstado() == EstadoCobroQr.ACREDITADO) {

            String clave = CobroQrServiceImpl.PREFIJO_REEMBOLSO + UUID.randomUUID();

            if (cobroQrRepository.marcarReembolsoEnProceso(cobro.getId(), clave, ahora) == 0) {
                throw new BusinessException("El cobro con QR de la " + referencia
                        + " cambió mientras se anulaba. Vuelva a intentarlo.");
            }
        }

        return cobroQrRepository.findByVentaId(ventaId)
                .map(c -> CobroQrServiceImpl.toDto(c, false))
                .orElseThrow();
    }

    @Transactional(readOnly = true)
    @Override
    public VentaDto obtener(Long id) {

        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_VER);

        if (id == null) {
            throw new BusinessException("La venta es obligatoria.");
        }

        VentaDto venta = ventaRepository.findConDetalles(id)
                .map(ventaMapper::toDto)
                .orElseThrow(() -> new EntityNotFoundException("No existe una venta con ID: " + id));

        venta.setCobroQr(cobroQrRepository.findByVentaId(id)
                .map(c -> CobroQrServiceImpl.toDto(c, false))
                .orElse(null));

        venta.setPresupuestoId(presupuestoRepository.findIdPorVenta(id).orElse(null));

        venta.setDevoluciones(devolucionRepository.findByVentaIdOrderByIdAsc(id).stream()
                .map(d -> DevolucionServiceImpl.toDto(d, comprobanteArcaMapper))
                .collect(Collectors.toCollection(ArrayList::new)));

        return venta;
    }

    @Transactional(readOnly = true)
    @Override
    public List<VentaDto> listar(LocalDate desde, LocalDate hasta, EstadoVenta estado) {

        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_VER);

        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new BusinessException("La fecha desde no puede ser posterior a la fecha hasta.");
        }

        return ventaMapper.toResumenList(ventaRepository.buscar(
                desde == null ? null : desde.atStartOfDay(),
                DateUtils.finDelDia(hasta),
                estado));
    }

    @Transactional(readOnly = true)
    @Override
    public List<VentasPorCaja> ventasDelDiaPorCaja() {

        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_VER);

        // Las cajas abiertas aparecen siempre, aunque hoy no hayan vendido.
        Map<Long, VentasPorCaja> porCaja = new LinkedHashMap<>();

        for (Caja caja : cajaRepository.findAbiertas()) {
            porCaja.put(caja.getId(), new VentasPorCaja(
                    caja.getId(),
                    caja.getUsuario().getNombre() + " " + caja.getUsuario().getApellido(),
                    caja.getEstadoCaja(),
                    caja.getFechaApertura(),
                    0L,
                    BigDecimal.ZERO));
        }

        // Las que vendieron hoy (abiertas o ya cerradas) con sus totales.
        List<VentasPorCaja> sinCaja = new ArrayList<>();

        for (VentasPorCaja ventas : totalizarHoyPorCaja(null)) {
            if (ventas.sinCaja()) {
                sinCaja.add(ventas);
            } else {
                porCaja.put(ventas.cajaId(), ventas);
            }
        }

        // Lo vendido sin caja (si la configuración lo permite) va al final, por vendedor.
        List<VentasPorCaja> resultado = new ArrayList<>(porCaja.values().stream()
                .sorted(Comparator.comparing(VentasPorCaja::fechaApertura)
                        .thenComparing(VentasPorCaja::cajaId))
                .toList());
        resultado.addAll(sinCaja);

        return resultado;
    }

    @Transactional(readOnly = true)
    @Override
    public ResumenVentas ventasDelDiaPropias() {

        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_CREAR);

        return ResumenVentas.de(totalizarHoyPorCaja(sesionUsuario.getUsuario().getId()));
    }

    /**
     * Lo vendido hoy en cada caja y, después, lo vendido sin caja por vendedor.
     *
     * @param usuarioId responsable de las cajas (o vendedor); null para todos
     */
    private List<VentasPorCaja> totalizarHoyPorCaja(Long usuarioId) {

        LocalDate hoy = LocalDate.now();
        LocalDateTime desde = hoy.atStartOfDay();
        LocalDateTime hasta = DateUtils.finDelDia(hoy);

        List<VentasPorCaja> ventas = new ArrayList<>(ventaRepository.totalizarPorCaja(desde, hasta, usuarioId));
        ventas.addAll(ventaRepository.totalizarSinCaja(desde, hasta, usuarioId));

        return DescuentoDevoluciones.porCaja(ventas, devolucionRepository.buscar(desde, hasta), usuarioId);
    }

    // ------------------------------------------------------------------
    // Consultas del punto de venta
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    @Override
    public boolean tieneCajaAbierta() {

        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_CREAR);

        return cajaRepository.existsByUsuarioIdAndEstadoCaja(sesionUsuario.getUsuario().getId(), EstadoCaja.ABIERTA);
    }

    @Transactional(readOnly = true)
    @Override
    public Optional<EstadoEfectivoCaja> estadoEfectivoCaja() {

        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_CREAR);

        return cajaRepository
                .findFirstByUsuarioIdAndEstadoCajaOrderByFechaAperturaDesc(
                        sesionUsuario.getUsuario().getId(), EstadoCaja.ABIERTA)
                .flatMap(controlEfectivoCaja::estado);
    }

    @Transactional(readOnly = true)
    @Override
    public List<ReglaPromocion> promocionesVigentes() {
        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_CREAR);
        return promocionRepository.reglasDeHoy();
    }

    @Transactional(readOnly = true)
    @Override
    public PreciosLista preciosDelCliente(Long clienteId) {
        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_CREAR);
        return preciosVigentes.deCliente(clienteId);
    }

    @Transactional(readOnly = true)
    @Override
    public PreciosLista preciosDelPresupuesto(Long clienteId, Long presupuestoId) {
        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_CREAR);
        return preciosVigentes.deVenta(clienteId, presupuestoId);
    }

    @Transactional(readOnly = true)
    @Override
    public List<ProductoDto> buscarProductos(String texto) {

        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_CREAR);

        return productoMapper.toDtoList(productoRepository.buscar(
                texto == null ? "" : texto.trim(), EstadoRegistro.ACTIVO));
    }

    @Transactional(readOnly = true)
    @Override
    public List<ProductoDto> sugerirProductos(String texto, int maximo) {

        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_CREAR);

        if (texto == null || texto.isBlank() || maximo <= 0) {
            return List.of();
        }

        return productoMapper.toDtoList(productoRepository.sugerir(texto.trim(), PageRequest.of(0, maximo)));
    }

    @Transactional(readOnly = true)
    @Override
    public Optional<ProductoDto> buscarProductoPorCodigo(String codigo) {

        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_CREAR);

        if (codigo == null || codigo.isBlank()) {
            return Optional.empty();
        }

        String limpio = codigo.trim();

        return productoRepository.findFirstByCodigoBarrasAndEstadoRegistro(limpio, EstadoRegistro.ACTIVO)
                .or(() -> productoRepository.findFirstByCodigoIgnoreCaseAndEstadoRegistro(limpio, EstadoRegistro.ACTIVO))
                .map(productoMapper::toDto);
    }

    @Transactional(readOnly = true)
    @Override
    public Optional<EtiquetaBalanzaDto> leerEtiquetaBalanza(String codigo) {

        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_CREAR);

        String limpio = codigo == null ? "" : codigo.trim();

        return FormatoEtiquetaBalanza.de(configuracionService.vigente())
                .filter(formato -> formato.esEtiqueta(limpio))
                .map(formato -> leerEtiqueta(formato, limpio));
    }

    private EtiquetaBalanzaDto leerEtiqueta(FormatoEtiquetaBalanza formato, String codigo) {

        FormatoEtiquetaBalanza.Lectura lectura;

        try {
            lectura = formato.leer(codigo);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(e.getMessage());
        }

        ProductoDto producto = productoRepository
                .findFirstByCodigoBalanzaAndEstadoRegistro(lectura.codigo(), EstadoRegistro.ACTIVO)
                .map(productoMapper::toDto)
                .orElseThrow(() -> new BusinessException("La etiqueta de balanza es del código " + lectura.codigo()
                        + ", que no corresponde a ningún producto. Cárguelo en \"Código de balanza\" del producto."));

        UnidadMedida unidad = producto.getUnidadMedida();

        if (lectura.peso() != null) {

            if (!UnidadMedida.KILOGRAMO.convertibleA(unidad)) {
                throw new BusinessException("La etiqueta trae un peso, pero \"" + producto.getNombre()
                        + "\" se vende por " + unidad.getDescripcion().toLowerCase() + ".");
            }

            return new EtiquetaBalanzaDto(producto, UnidadMedida.KILOGRAMO.convertir(lectura.peso(), unidad), null);
        }

        BigDecimal cantidad = FormatoEtiquetaBalanza.cantidadPara(
                lectura.importe(), producto.getPrecioVenta(), unidad);

        if (cantidad == null) {
            throw new BusinessException("El importe de la etiqueta (" + CurrencyUtils.format(lectura.importe())
                    + ") no corresponde al precio de \"" + producto.getNombre() + "\" ("
                    + CurrencyUtils.format(producto.getPrecioVenta()) + ").");
        }

        return new EtiquetaBalanzaDto(producto, cantidad, lectura.importe());
    }

    @Transactional(readOnly = true)
    @Override
    public List<ClienteDto> listarClientes() {

        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_CREAR);

        return clienteMapper.toDtoList(clienteRepository.buscar("", "", EstadoRegistro.ACTIVO));
    }

    @Transactional(readOnly = true)
    @Override
    public List<String> verificarStock(List<DetalleVentaDto> detalles) {

        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_CREAR);

        return StockDisponible.faltantes(productoRepository, detalles);
    }

    /** @return el motivo recortado */
    private String validarMotivo(String motivo) {

        if (motivo == null || motivo.isBlank()) {
            throw new BusinessException("Debe indicar el motivo de la anulación.");
        }

        String recortado = motivo.trim();

        if (recortado.length() > TEXTO_MAX) {
            throw new BusinessException("El motivo no puede superar los " + TEXTO_MAX + " caracteres.");
        }

        return recortado;
    }

    /**
     * "Ticket N° 00000012", "Factura B N° 0003-00000123", o para una factura
     * todavía sin número, "Factura B (venta 45)".
     */
    static String referencia(Venta venta) {

        if (!venta.getTipoComprobante().esFactura()) {
            return TipoComprobante.formatear(venta.getTipoComprobante(), venta.getNumeroComprobante());
        }

        ComprobanteArca factura = venta.getFacturaArca();

        return factura != null && factura.getNumero() != null
                ? TipoComprobante.formatear(factura.getTipoComprobante(), factura.getPuntoVenta(), factura.getNumero())
                : venta.getTipoComprobante().getDescripcion() + " (venta " + venta.getId() + ")";
    }

    static String recortar(String texto) {
        return texto.length() <= TEXTO_MAX ? texto : texto.substring(0, TEXTO_MAX - 1) + "…";
    }

    /**
     * Caja donde se registra la devolución del efectivo de una venta anulada:
     * la de la venta si sigue abierta, o la caja abierta del usuario que anula.
     * Controla que el efectivo de esa caja alcance para devolver el total.
     */
    private Caja cajaParaDevolucion(Venta venta, BigDecimal efectivo, Usuario usuario) {

        Caja caja = venta.getCaja().getEstadoCaja() == EstadoCaja.ABIERTA
                ? venta.getCaja()
                : cajaRepository
                .findFirstByUsuarioIdAndEstadoCajaOrderByFechaAperturaDesc(usuario.getId(), EstadoCaja.ABIERTA)
                .orElseThrow(() -> new BusinessException("La venta se cobró en efectivo y su caja ya está "
                        + "cerrada. Abra una caja para registrar la devolución del efectivo."));

        BigDecimal saldo = saldo(caja, movimientoCajaRepository);

        if (efectivo.compareTo(saldo) > 0) {
            throw new BusinessException("No hay efectivo suficiente en caja para devolver la venta: "
                    + (venta.getFormaPago() == null ? "parte en efectivo " : "total ")
                    + CurrencyUtils.format(efectivo) + ", saldo en caja "
                    + CurrencyUtils.format(saldo) + ".");
        }

        return caja;
    }

    /** El efectivo que tiene que haber en la caja según sus movimientos. */
    static BigDecimal saldo(Caja caja, MovimientoCajaRepository movimientos) {
        return movimientos.findByCajaIdOrderByFechaAscIdAsc(caja.getId()).stream()
                .map(m -> m.getImporte().multiply(BigDecimal.valueOf(m.getTipo().getSigno())))
                .reduce(caja.getSaldoInicial(), BigDecimal::add);
    }

    /**
     * Sin tipo = ticket; descuento vacío = sin descuento; listas nunca nulas.
     * Con pagos, la forma de pago de la venta sale de ellos.
     */
    private void normalizar(VentaDto dto) {

        if (dto.getTipoComprobante() == null) {
            dto.setTipoComprobante(TipoComprobante.TICKET);
        }

        if (dto.getDescuento() == null) {
            dto.setDescuento(BigDecimal.ZERO);
        }

        if (dto.getDetalles() == null) {
            dto.setDetalles(new ArrayList<>());
        }

        if (dto.getPagos() == null) {
            dto.setPagos(new ArrayList<>());
        }

        if (!dto.getPagos().isEmpty()) {
            PagoVentaDto unico = dto.getPagos().size() == 1 ? dto.getPagos().get(0) : null;
            dto.setFormaPago(unico == null ? null : unico.formaPago());
        }
    }

    /**
     * Arma la venta ya validada con el precio actual de cada producto (el de la
     * lista del cliente, si tiene) y calcula los totales. El total se redondea hacia abajo según la configuración y
     * la diferencia se suma al descuento.
     *
     * @param caja null si se vende sin caja
     */
    private Venta armarVenta(VentaDto dto, Usuario usuario, Caja caja, Redondeo redondeo) {

        Map<Long, Producto> productos = productoRepository
                .findAllById(dto.getDetalles().stream().map(DetalleVentaDto::getProductoId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(Producto::getId, Function.identity()));

        Cliente cliente = dto.getClienteId() == null
                ? null
                : clienteRepository.findById(dto.getClienteId()).orElseThrow(() ->
                        new EntityNotFoundException("No existe un cliente con ID: " + dto.getClienteId()));

        Venta venta = Venta.builder()
                .fecha(LocalDateTime.now())
                .tipoComprobante(dto.getTipoComprobante())
                .formaPago(dto.getFormaPago())
                .cliente(cliente)
                .usuario(usuario)
                .caja(caja)
                .build();

        PreciosLista precios = preciosVigentes.deVenta(dto.getClienteId(), dto.getPresupuestoId());
        venta.setListaPrecios(precios.nombre());

        List<ReglaPromocion> promociones = promocionRepository.reglasDeHoy();
        BigDecimal subtotal = BigDecimal.ZERO.setScale(2);

        for (DetalleVentaDto renglon : dto.getDetalles()) {

            Producto producto = productos.get(renglon.getProductoId());
            BigDecimal cantidad = CantidadUtils.normalizar(renglon.getCantidad());
            ImporteRenglon importe = ImporteRenglon.calcular(promociones, precios, ProductoVendido.de(producto),
                    cantidad, producto.getPrecioVenta().setScale(2), renglon.getImporteEtiqueta());

            venta.getDetalles().add(DetalleVenta.builder()
                    .venta(venta)
                    .producto(producto)
                    .cantidad(cantidad)
                    .precioUnitario(importe.precio())
                    .costoUnitario(DetalleVenta.costoDe(producto))
                    .subtotal(importe.subtotal())
                    .promocion(importe.promocion())
                    .descuentoPromocion(importe.descuento())
                    .build());

            subtotal = subtotal.add(importe.subtotal());
        }

        BigDecimal descuento = dto.getDescuento().setScale(2);
        BigDecimal total = subtotal.subtract(descuento);
        BigDecimal redondeado = (redondeo == null ? Redondeo.SIN_REDONDEO : redondeo).totalDeVenta(total);

        venta.setSubtotal(subtotal);
        venta.setDescuento(descuento.add(total.subtract(redondeado)));
        venta.setTotal(redondeado);

        // En cuenta corriente queda pendiente hasta que la cubran los pagos; con total cero no se debe nada.
        venta.setEstadoVenta(dto.getFormaPago() == FormaPago.CUENTA_CORRIENTE && redondeado.signum() > 0
                ? EstadoVenta.PENDIENTE
                : EstadoVenta.PAGADA);

        agregarPagos(venta, dto.getPagos());

        return venta;
    }

    /**
     * Sin pagos indicados, uno por el total con la forma de pago de la venta. Si
     * se indicaron, tienen que sumar exactamente el total: no lo hacen, por
     * ejemplo, si cambió un precio mientras se cobraba.
     */
    private void agregarPagos(Venta venta, List<PagoVentaDto> pagos) {

        if (pagos.isEmpty()) {
            venta.agregarPago(venta.getFormaPago(), venta.getTotal());
            return;
        }

        BigDecimal suma = pagos.stream().map(PagoVentaDto::importe).reduce(BigDecimal.ZERO, BigDecimal::add);

        if (suma.compareTo(venta.getTotal()) != 0) {
            throw new BusinessException("Los pagos suman " + CurrencyUtils.format(suma)
                    + " y el total de la venta es " + CurrencyUtils.format(venta.getTotal())
                    + ". Si cambió algún precio, vuelva a cargar los productos.");
        }

        pagos.forEach(p -> venta.agregarPago(p.formaPago(), p.importe().setScale(2), creditoUsado(p)));
    }

    /**
     * La devolución cuyo crédito se usa en el pago, bloqueada para que otra
     * venta no use a la vez el mismo saldo.
     *
     * @return null si el pago no usa el crédito de una devolución
     */
    private Devolucion creditoUsado(PagoVentaDto pago) {

        if (pago.formaPago() != FormaPago.CREDITO_DEVOLUCION) {
            return null;
        }

        Devolucion devolucion = devolucionRepository.findParaModificar(pago.devolucionId())
                .orElseThrow(() -> new EntityNotFoundException(
                        "No existe la devolución N° " + pago.devolucionId() + "."));

        BigDecimal saldo = devolucion.reintegradoCon(FormaPago.CREDITO_DEVOLUCION)
                .subtract(devolucionRepository.creditoUsado(devolucion.getId()));

        if (pago.importe().compareTo(saldo) > 0) {
            throw new BusinessException(saldo.signum() <= 0
                    ? "La devolución N° " + devolucion.getId() + " no tiene saldo a favor."
                    : "A la devolución N° " + devolucion.getId() + " le quedan " + CurrencyUtils.format(saldo)
                            + " a favor y se quieren usar " + CurrencyUtils.format(pago.importe()) + ".");
        }

        return devolucion;
    }

    /**
     * Caja de la venta de un cobro con QR: la del cobro si sigue abierta. Si ya
     * se cerró (el pago se resolvió después, por ejemplo al día siguiente), la
     * caja abierta de quien registra la venta; sin ella, la venta queda sin
     * caja si la configuración lo permite. Como el cobro no es efectivo, no
     * cambia el arqueo de ninguna caja.
     */
    private Caja cajaDeLaVenta(CobroQr cobro) {

        Caja original = cobro.getCaja();

        // Un cobro iniciado sin caja (la configuración no la exigía) da una venta sin caja.
        if (original == null || original.getEstadoCaja() == EstadoCaja.ABIERTA) {
            return original;
        }

        Caja propia = cajaRepository.findFirstByUsuarioIdAndEstadoCajaOrderByFechaAperturaDesc(
                sesionUsuario.getUsuario().getId(), EstadoCaja.ABIERTA).orElse(null);

        if (propia == null && configuracionService.vigente().exigeCaja()) {
            throw new BusinessException("La caja en la que se inició el cobro con QR " + cobro.getReferencia()
                    + " ya está cerrada y usted no tiene una caja abierta. Abra su caja para registrar la venta "
                    + "en ella. El pago sigue acreditado sin venta.");
        }

        return propia;
    }

    /**
     * Arma la venta de un cobro con QR acreditado con lo que se cobró: los
     * renglones con su precio, el descuento y el total del cobro (no los
     * precios actuales), su cliente, comprobante y vendedor (quien lo cobró).
     * El costo es el del momento de registrarla, como en cualquier venta.
     */
    private static Venta armarVenta(CobroQr cobro, Caja caja) {

        Venta venta = Venta.builder()
                .fecha(LocalDateTime.now())
                .tipoComprobante(cobro.getTipoComprobante())
                .formaPago(FormaPago.MERCADO_PAGO)
                .cliente(cobro.getCliente())
                .listaPrecios(cobro.getListaPrecios())
                .usuario(cobro.getUsuario())
                .caja(caja)
                .estadoVenta(EstadoVenta.PAGADA)
                .subtotal(cobro.getSubtotal())
                .descuento(cobro.getDescuento())
                .total(cobro.getImporte())
                .build();

        venta.agregarPago(FormaPago.MERCADO_PAGO, cobro.getImporte());

        for (DetalleCobroQr renglon : cobro.getDetalles()) {
            venta.getDetalles().add(DetalleVenta.builder()
                    .venta(venta)
                    .producto(renglon.getProducto())
                    .cantidad(renglon.getCantidad())
                    .precioUnitario(renglon.getPrecioUnitario())
                    .costoUnitario(DetalleVenta.costoDe(renglon.getProducto()))
                    .subtotal(renglon.getSubtotal())
                    .promocion(renglon.getPromocion())
                    .descuentoPromocion(renglon.getDescuentoPromocion())
                    .build());
        }

        return venta;
    }

    private List<LineaInventario> lineasDeInventario(Venta venta) {

        return venta.getDetalles().stream()
                .map(d -> new LineaInventario(d.getProducto().getId(), d.getCantidad()))
                .toList();
    }

}
