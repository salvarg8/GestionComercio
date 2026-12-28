package org.gestionComercio.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.gestionComercio.dto.inventario.LineaInventario;
import org.gestionComercio.dto.venta.CreditoDevolucion;
import org.gestionComercio.dto.venta.DevolucionDto;
import org.gestionComercio.dto.venta.NuevaDevolucion;
import org.gestionComercio.dto.venta.PagoVentaDto;
import org.gestionComercio.entity.Caja;
import org.gestionComercio.entity.CobroQr;
import org.gestionComercio.entity.DetalleDevolucion;
import org.gestionComercio.entity.DetalleVenta;
import org.gestionComercio.entity.Devolucion;
import org.gestionComercio.entity.MovimientoCaja;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.entity.ReintegroDevolucion;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.entity.Venta;
import org.gestionComercio.enums.EstadoCaja;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.enums.EstadoReembolso;
import org.gestionComercio.enums.EstadoVenta;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.OrigenMovimientoInventario;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.TipoMovimientoCaja;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.EntityNotFoundException;
import org.gestionComercio.mapper.ComprobanteArcaMapper;
import org.gestionComercio.mapper.VentaMapper;
import org.gestionComercio.mercadopago.ClienteMercadoPago;
import org.gestionComercio.mercadopago.CredencialMercadoPago;
import org.gestionComercio.mercadopago.MercadoPagoComunicacionException;
import org.gestionComercio.mercadopago.MercadoPagoException;
import org.gestionComercio.mercadopago.ReembolsosOrder;
import org.gestionComercio.mercadopago.ReembolsosOrder.Reembolso;
import org.gestionComercio.repository.CajaRepository;
import org.gestionComercio.repository.ClienteRepository;
import org.gestionComercio.repository.CobroQrRepository;
import org.gestionComercio.repository.DevolucionRepository;
import org.gestionComercio.repository.MovimientoCajaRepository;
import org.gestionComercio.repository.VentaRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.DevolucionService;
import org.gestionComercio.service.InventarioComprobanteService;
import org.gestionComercio.service.impl.arca.EmisionComprobantesArca;
import org.gestionComercio.service.impl.mercadopago.ConfiguracionMercadoPagoVigente;
import org.gestionComercio.util.CalculoDevolucion;
import org.gestionComercio.util.CalculoDevolucion.Parte;
import org.gestionComercio.util.CantidadUtils;
import org.gestionComercio.util.CurrencyUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Las transacciones son explícitas: el reembolso llama a Mercado Pago, y eso
 * no se hace con una transacción abierta.
 */
@Slf4j
@Service
public class DevolucionServiceImpl implements DevolucionService {

    /** Prefijo de las claves de idempotencia de los reembolsos parciales. */
    static final String PREFIJO_REEMBOLSO = "DEV-";

    private static final int MENSAJE_MAX = 500;

    private final DevolucionRepository devolucionRepository;
    private final VentaRepository ventaRepository;
    private final ClienteRepository clienteRepository;
    private final CajaRepository cajaRepository;
    private final MovimientoCajaRepository movimientoCajaRepository;
    private final CobroQrRepository cobroQrRepository;
    private final InventarioComprobanteService inventarioComprobanteService;
    private final EmisionComprobantesArca emisionComprobantesArca;
    private final LibroCuentaCorriente libroCuentaCorriente;
    private final ConfiguracionMercadoPagoVigente mercadoPago;
    private final ClienteMercadoPago cliente;
    private final ComprobanteArcaMapper comprobanteArcaMapper;
    private final VentaMapper ventaMapper;
    private final SesionUsuario sesionUsuario;
    private final TransactionTemplate transaccion;

    public DevolucionServiceImpl(DevolucionRepository devolucionRepository,
                                 VentaRepository ventaRepository,
                                 ClienteRepository clienteRepository,
                                 CajaRepository cajaRepository,
                                 MovimientoCajaRepository movimientoCajaRepository,
                                 CobroQrRepository cobroQrRepository,
                                 InventarioComprobanteService inventarioComprobanteService,
                                 EmisionComprobantesArca emisionComprobantesArca,
                                 LibroCuentaCorriente libroCuentaCorriente,
                                 ConfiguracionMercadoPagoVigente mercadoPago,
                                 ClienteMercadoPago cliente,
                                 ComprobanteArcaMapper comprobanteArcaMapper,
                                 VentaMapper ventaMapper,
                                 SesionUsuario sesionUsuario,
                                 PlatformTransactionManager transactionManager) {
        this.devolucionRepository = devolucionRepository;
        this.ventaRepository = ventaRepository;
        this.clienteRepository = clienteRepository;
        this.cajaRepository = cajaRepository;
        this.movimientoCajaRepository = movimientoCajaRepository;
        this.cobroQrRepository = cobroQrRepository;
        this.inventarioComprobanteService = inventarioComprobanteService;
        this.emisionComprobantesArca = emisionComprobantesArca;
        this.libroCuentaCorriente = libroCuentaCorriente;
        this.mercadoPago = mercadoPago;
        this.cliente = cliente;
        this.comprobanteArcaMapper = comprobanteArcaMapper;
        this.ventaMapper = ventaMapper;
        this.sesionUsuario = sesionUsuario;
        this.transaccion = new TransactionTemplate(transactionManager);
    }

    // ------------------------------------------------------------------
    // Registro
    // ------------------------------------------------------------------

    @Override
    public DevolucionDto registrar(NuevaDevolucion pedido) {

        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_DEVOLVER);

        if (pedido == null || pedido.ventaId() == null) {
            throw new BusinessException("La venta es obligatoria.");
        }

        String motivo = validarMotivo(pedido.motivo());

        return transaccion.execute(status -> registrar(pedido, motivo));
    }

    private DevolucionDto registrar(NuevaDevolucion pedido, String motivo) {

        Long ventaId = pedido.ventaId();

        // En cuenta corriente, primero el cliente y después la venta: el mismo orden que pagos y anulaciones.
        ventaRepository.findClienteCuentaCorriente(ventaId).ifPresent(clienteRepository::findParaModificar);

        // Bloqueada: dos devoluciones simultáneas no devuelven juntas más de lo vendido.
        Venta venta = ventaRepository.findParaModificar(ventaId)
                .orElseThrow(() -> new EntityNotFoundException("No existe una venta con ID: " + ventaId));

        String referencia = VentaServiceImpl.referencia(venta);

        if (venta.getEstadoVenta() != EstadoVenta.PAGADA && venta.getEstadoVenta() != EstadoVenta.PENDIENTE) {
            throw new BusinessException("La venta " + referencia + " está "
                    + venta.getEstadoVenta().getDescripcion().toLowerCase() + ": no se puede devolver nada de ella.");
        }

        if (pedido.paraCambio() && venta.getFormaPago() == FormaPago.CUENTA_CORRIENTE) {
            throw new BusinessException("La venta es en cuenta corriente: lo devuelto se descuenta de la deuda del "
                    + "cliente. Registre la devolución y venda lo que se lleva como otra venta en cuenta corriente.");
        }

        Usuario usuario = sesionUsuario.getUsuario();
        List<Devolucion> anteriores = devolucionRepository.findByVentaIdOrderByIdAsc(ventaId);

        Devolucion devolucion = Devolucion.builder()
                .venta(venta)
                .fecha(LocalDateTime.now())
                .motivo(motivo)
                .usuario(usuario)
                .build();

        agregarRenglones(devolucion, anteriores, pedido.renglones());
        agregarReintegros(devolucion, anteriores, pedido.paraCambio());

        BigDecimal efectivo = venta.getCaja() == null
                ? BigDecimal.ZERO : devolucion.reintegradoCon(FormaPago.EFECTIVO);

        devolucion.setCaja(efectivo.signum() > 0 ? cajaConEfectivo(venta, efectivo, usuario) : cajaDe(usuario));

        if (devolucion.reintegradoCon(FormaPago.MERCADO_PAGO).signum() > 0 && cobradaConQr(ventaId)) {
            devolucion.setEstadoReembolso(EstadoReembolso.PENDIENTE);
            devolucion.setClaveReembolso(nuevaClave());
        }

        Devolucion guardada = devolucionRepository.save(devolucion);
        String descripcion = VentaServiceImpl.recortar(
                "Devolución N° " + guardada.getId() + " de " + referencia + ": " + motivo);

        // Falla (y no queda nada) si la factura no está autorizada.
        guardada.setNotaCredito(emisionComprobantesArca.registrarDevolucion(guardada));

        reingresarStock(guardada, descripcion);

        if (efectivo.signum() > 0) {
            movimientoCajaRepository.save(MovimientoCaja.builder()
                    .fecha(guardada.getFecha())
                    .tipo(TipoMovimientoCaja.DEVOLUCION_VENTA)
                    .descripcion(descripcion)
                    .importe(efectivo)
                    .caja(guardada.getCaja())
                    .usuario(usuario)
                    .build());
        }

        DevolucionDto dto = toDto(guardada, comprobanteArcaMapper);

        // Último: imputar vacía el contexto de persistencia.
        BigDecimal cuentaCorriente = guardada.reintegradoCon(FormaPago.CUENTA_CORRIENTE);

        if (cuentaCorriente.signum() > 0) {
            libroCuentaCorriente.devolver(venta, cuentaCorriente, descripcion, usuario);
        }

        return dto;
    }

    private static String validarMotivo(String motivo) {

        if (motivo == null || motivo.isBlank()) {
            throw new BusinessException("Debe indicar el motivo de la devolución.");
        }

        String recortado = motivo.trim();

        if (recortado.length() > VentaServiceImpl.TEXTO_MAX) {
            throw new BusinessException(
                    "El motivo no puede superar los " + VentaServiceImpl.TEXTO_MAX + " caracteres.");
        }

        return recortado;
    }

    /** Valida lo que se devuelve contra lo vendido y lo ya devuelto, y calcula los importes. */
    private static void agregarRenglones(Devolucion devolucion, List<Devolucion> anteriores,
                                         List<NuevaDevolucion.Renglon> renglones) {

        if (renglones == null || renglones.isEmpty()) {
            throw new BusinessException("Indique qué productos se devuelven.");
        }

        Venta venta = devolucion.getVenta();
        Map<Long, DetalleVenta> vendidos = venta.getDetalles().stream()
                .collect(Collectors.toMap(DetalleVenta::getId, d -> d));
        Map<Long, BigDecimal> devueltos = new HashMap<>();

        anteriores.stream().flatMap(d -> d.getDetalles().stream()).forEach(d ->
                devueltos.merge(d.getDetalleVenta().getId(), d.getCantidad(), BigDecimal::add));

        Set<Long> vistos = new HashSet<>();
        BigDecimal subtotal = BigDecimal.ZERO.setScale(2);

        for (NuevaDevolucion.Renglon renglon : renglones) {

            DetalleVenta vendido = vendidos.get(renglon.detalleVentaId());

            if (vendido == null || !vistos.add(renglon.detalleVentaId())) {
                throw new BusinessException("Los productos a devolver no corresponden a la venta. Vuelva a abrirla.");
            }

            BigDecimal yaDevuelta = devueltos.getOrDefault(vendido.getId(), BigDecimal.ZERO);
            BigDecimal cantidad = validarCantidad(vendido, yaDevuelta, renglon.cantidad());
            BigDecimal importe = CalculoDevolucion.subtotal(
                    vendido.getCantidad(), vendido.getSubtotal(), yaDevuelta, cantidad);

            devolucion.getDetalles().add(DetalleDevolucion.builder()
                    .devolucion(devolucion)
                    .detalleVenta(vendido)
                    .cantidad(cantidad)
                    .subtotal(importe)
                    .reingresaStock(renglon.reingresaStock())
                    .build());

            subtotal = subtotal.add(importe);
        }

        devolucion.setSubtotal(subtotal);
        devolucion.setImporte(CalculoDevolucion.importe(venta.getSubtotal(), venta.getDescuento(),
                sumar(anteriores, Devolucion::getSubtotal), sumar(anteriores, Devolucion::getImporte), subtotal));

        List<BigDecimal> importes = CalculoDevolucion.repartir(devolucion.getImporte(),
                devolucion.getDetalles().stream().map(DetalleDevolucion::getSubtotal).toList());

        for (int i = 0; i < importes.size(); i++) {
            devolucion.getDetalles().get(i).setImporte(importes.get(i));
        }
    }

    private static BigDecimal validarCantidad(DetalleVenta vendido, BigDecimal yaDevuelta, BigDecimal cantidad) {

        Producto producto = vendido.getProducto();
        String nombre = "\"" + producto.getNombre() + "\"";

        if (cantidad == null || cantidad.signum() <= 0) {
            throw new BusinessException("La cantidad a devolver de " + nombre + " debe ser mayor que cero.");
        }

        if (!CantidadUtils.escalaValida(cantidad)
                || producto.getUnidadMedida() != null && !producto.getUnidadMedida().isFraccionable()
                        && !CantidadUtils.esEntera(cantidad)) {
            throw new BusinessException("La cantidad a devolver de " + nombre + " tiene demasiados decimales.");
        }

        BigDecimal queda = vendido.getCantidad().subtract(yaDevuelta);

        if (cantidad.compareTo(queda) > 0) {
            throw new BusinessException(queda.signum() == 0
                    ? "De " + nombre + " ya se devolvió todo lo vendido."
                    : "De " + nombre + " se pueden devolver hasta " + CantidadUtils.formatear(queda)
                            + (yaDevuelta.signum() == 0 ? " (lo vendido)." : ": se vendieron "
                                    + CantidadUtils.formatear(vendido.getCantidad()) + " y ya se devolvieron "
                                    + CantidadUtils.formatear(yaDevuelta) + "."));
        }

        return CantidadUtils.normalizar(cantidad);
    }

    private static BigDecimal sumar(List<Devolucion> devoluciones,
                                    Function<Devolucion, BigDecimal> importe) {
        return devoluciones.stream().map(importe).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static void agregarReintegros(Devolucion devolucion, List<Devolucion> anteriores, boolean paraCambio) {

        if (devolucion.getImporte().signum() == 0) {
            return;
        }

        List<Parte> partes = paraCambio
                ? List.of(new Parte(FormaPago.CREDITO_DEVOLUCION, devolucion.getImporte()))
                : CalculoDevolucion.reintegros(
                        devolucion.getVenta().getPagos().stream()
                                .map(p -> new Parte(p.getFormaPago(), p.getImporte())).toList(),
                        anteriores.stream().flatMap(d -> d.getReintegros().stream())
                                .map(r -> new Parte(r.getFormaPago(), r.getImporte())).toList(),
                        devolucion.getImporte());

        partes.forEach(p -> devolucion.getReintegros().add(ReintegroDevolucion.builder()
                .devolucion(devolucion)
                .formaPago(p.formaPago())
                .importe(p.importe())
                .build()));
    }

    /** La caja de la venta si sigue abierta, o la de quien registra la devolución; con efectivo suficiente. */
    private Caja cajaConEfectivo(Venta venta, BigDecimal efectivo, Usuario usuario) {

        Caja caja = venta.getCaja().getEstadoCaja() == EstadoCaja.ABIERTA ? venta.getCaja() : cajaDe(usuario);

        if (caja == null) {
            throw new BusinessException("La venta se cobró en efectivo y su caja ya está cerrada. Abra una caja "
                    + "para registrar la devolución del efectivo.");
        }

        BigDecimal saldo = VentaServiceImpl.saldo(caja, movimientoCajaRepository);

        if (efectivo.compareTo(saldo) > 0) {
            throw new BusinessException("No hay efectivo suficiente en caja para la devolución: se devuelven "
                    + CurrencyUtils.format(efectivo) + " y en la caja hay " + CurrencyUtils.format(saldo) + ".");
        }

        return caja;
    }

    private Caja cajaDe(Usuario usuario) {
        return cajaRepository.findFirstByUsuarioIdAndEstadoCajaOrderByFechaAperturaDesc(
                usuario.getId(), EstadoCaja.ABIERTA).orElse(null);
    }

    /** Sólo un cobro acreditado se reembolsa: si ya se devolvió desde Mercado Pago, no se pide nada. */
    private boolean cobradaConQr(Long ventaId) {
        return cobroQrRepository.findByVentaId(ventaId)
                .map(CobroQr::getEstado)
                .filter(e -> e == EstadoCobroQr.ACREDITADO)
                .isPresent();
    }

    private static String nuevaClave() {
        return PREFIJO_REEMBOLSO + UUID.randomUUID();
    }

    private void reingresarStock(Devolucion devolucion, String descripcion) {

        List<LineaInventario> lineas = devolucion.getDetalles().stream()
                .filter(DetalleDevolucion::isReingresaStock)
                .map(d -> new LineaInventario(d.getDetalleVenta().getProducto().getId(), d.getCantidad()))
                .toList();

        if (!lineas.isEmpty()) {
            inventarioComprobanteService.registrarEntradas(
                    OrigenMovimientoInventario.DEVOLUCION, devolucion.getId(), lineas, descripcion);
        }
    }

    // ------------------------------------------------------------------
    // Reembolso por Mercado Pago
    // ------------------------------------------------------------------

    /** Lo que hace falta para pedir el reembolso, leído antes de llamar a Mercado Pago. */
    private record Pedido(String orderId, BigDecimal importe, EstadoReembolso estado, String clave,
                          String reembolsoId, Set<String> deOtras, Long sinConfirmar) {
    }

    @Override
    public DevolucionDto reembolsar(Long devolucionId) {

        sesionUsuario.requerirAlgunPermiso(PermisoCodigo.VENTA_DEVOLVER, PermisoCodigo.COBRO_QR_RESOLVER);

        Pedido pedido = transaccion.execute(status -> leerPedido(devolucionId));

        if (pedido.estado() == EstadoReembolso.DEVUELTO) {
            return guardar(devolucionId, d -> { });
        }

        // Si no se sabe cómo quedó uno anterior, no se podría distinguir de éste cuando el importe es el mismo.
        if (pedido.sinConfirmar() != null) {
            return guardar(devolucionId, d -> d.setMensajeReembolso("Primero vuelva a pedir el reembolso de la "
                    + "devolución N° " + pedido.sinConfirmar() + " de la misma venta, que quedó sin confirmar."));
        }

        CredencialMercadoPago credencial = mercadoPago.credencialParaResolver();

        try {
            Reembolso reembolso = pedir(credencial, pedido);
            return guardar(devolucionId, d -> aplicar(d, reembolso));

        } catch (MercadoPagoComunicacionException e) {
            log.warn("No se sabe cómo quedó el reembolso de la devolución {}: {}", devolucionId, e.getMessage());
            return guardar(devolucionId, d -> {
                if (d.getReembolsoId() == null) {
                    d.setEstadoReembolso(EstadoReembolso.PENDIENTE);
                }
                d.setMensajeReembolso(recortar("No se pudo confirmar con Mercado Pago ("
                        + e.getMessage() + "). Vuelva a intentarlo: no se devuelve dos veces."));
            });

        } catch (MercadoPagoException e) {
            log.warn("Mercado Pago rechazó el reembolso de la devolución {}: {}", devolucionId, e.getMessage());

            // Hay otro reembolso de la misma order en curso: éste no se procesó y se repite igual.
            boolean ocupado = e.esCodigo("order_refund_already_in_process", "refund_in_progress");

            return guardar(devolucionId, d -> {
                if (!ocupado) {
                    rechazar(d);
                }
                d.setMensajeReembolso(recortar("Mercado Pago no hizo el reembolso: " + e.getMessage()));
            });
        }
    }

    private Pedido leerPedido(Long devolucionId) {

        Devolucion devolucion = buscar(devolucionId);

        if (devolucion.getEstadoReembolso() == null) {
            throw new BusinessException(
                    "La devolución N° " + devolucionId + " no tiene un reembolso por Mercado Pago.");
        }

        Long ventaId = devolucion.getVenta().getId();
        CobroQr cobro = cobroQrRepository.findByVentaId(ventaId).orElseThrow();

        List<Devolucion> otras = devolucionRepository.findByVentaIdOrderByIdAsc(ventaId).stream()
                .filter(d -> !d.getId().equals(devolucionId))
                .toList();

        Long sinConfirmar = otras.stream()
                .filter(d -> d.getId() < devolucionId && d.getEstadoReembolso() == EstadoReembolso.PENDIENTE)
                .map(Devolucion::getId)
                .findFirst()
                .orElse(null);

        Set<String> deOtras = otras.stream()
                .map(Devolucion::getReembolsoId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        return new Pedido(cobro.getOrderId(), devolucion.reintegradoCon(FormaPago.MERCADO_PAGO),
                devolucion.getEstadoReembolso(), devolucion.getClaveReembolso(), devolucion.getReembolsoId(), deOtras,
                sinConfirmar);
    }

    /**
     * El reembolso de la devolución: el que Mercado Pago ya tiene o, si no lo
     * recibió, uno nuevo. Se busca antes de pedirlo porque un pedido anterior
     * pudo llegar sin que llegara la respuesta.
     */
    private Reembolso pedir(CredencialMercadoPago credencial, Pedido pedido) {

        ReembolsosOrder order = cliente.reembolsos(credencial, pedido.orderId());

        return order.reembolsos().stream()
                .filter(r -> pedido.reembolsoId() != null
                        ? r.id().equals(pedido.reembolsoId())
                        : r.estado() != EstadoReembolso.RECHAZADO
                                && r.importe().compareTo(pedido.importe()) == 0
                                && !pedido.deOtras().contains(r.id()))
                .findFirst()
                .orElseGet(() -> cliente.reembolsarParte(
                        credencial, pedido.orderId(), order, pedido.importe(), pedido.clave()));
    }

    private static void aplicar(Devolucion devolucion, Reembolso reembolso) {

        if (reembolso.estado() == EstadoReembolso.RECHAZADO) {
            rechazar(devolucion);
            devolucion.setMensajeReembolso("Mercado Pago no hizo el reembolso. Vuelva a pedirlo.");
            return;
        }

        devolucion.setReembolsoId(reembolso.id());
        devolucion.setEstadoReembolso(reembolso.estado());
        devolucion.setMensajeReembolso(null);
    }

    /** El próximo intento es un pedido nuevo, con otra clave. */
    private static void rechazar(Devolucion devolucion) {
        devolucion.setEstadoReembolso(EstadoReembolso.RECHAZADO);
        devolucion.setClaveReembolso(nuevaClave());
        devolucion.setReembolsoId(null);
    }

    private static String recortar(String mensaje) {
        return mensaje.length() <= MENSAJE_MAX ? mensaje : mensaje.substring(0, MENSAJE_MAX - 1) + "…";
    }

    private DevolucionDto guardar(Long devolucionId, Consumer<Devolucion> cambio) {
        return transaccion.execute(status -> {
            Devolucion devolucion = devolucionRepository.findParaModificar(devolucionId).orElseThrow();
            // Otra PC pudo confirmarlo mientras tanto.
            if (devolucion.getEstadoReembolso() != EstadoReembolso.DEVUELTO) {
                cambio.accept(devolucion);
            }
            return toDto(devolucion, comprobanteArcaMapper);
        });
    }

    // ------------------------------------------------------------------
    // Crédito para un cambio
    // ------------------------------------------------------------------

    @Override
    public CreditoDevolucion credito(Long devolucionId) {

        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_CREAR);

        return transaccion.execute(status -> {

            Devolucion devolucion = buscar(devolucionId);
            BigDecimal credito = devolucion.reintegradoCon(FormaPago.CREDITO_DEVOLUCION);
            BigDecimal saldo = credito.subtract(devolucionRepository.creditoUsado(devolucionId));

            if (saldo.signum() <= 0) {
                throw new BusinessException(credito.signum() == 0
                        ? "La devolución N° " + devolucionId + " no se hizo para un cambio: el dinero ya se devolvió."
                        : "El crédito de la devolución N° " + devolucionId + " ya se usó.");
            }

            return new CreditoDevolucion(devolucionId, saldo,
                    ventaMapper.nombreCliente(devolucion.getVenta().getCliente()));
        });
    }

    private Devolucion buscar(Long id) {

        if (id == null) {
            throw new BusinessException("Indique el número de la devolución.");
        }

        return devolucionRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("No existe la devolución N° " + id + "."));
    }

    static DevolucionDto toDto(Devolucion d, ComprobanteArcaMapper comprobantes) {

        List<DevolucionDto.Renglon> renglones = new ArrayList<>();

        for (DetalleDevolucion r : d.getDetalles()) {
            renglones.add(new DevolucionDto.Renglon(r.getDetalleVenta().getId(),
                    r.getDetalleVenta().getProducto().getNombre(), r.getCantidad(), r.getImporte(),
                    r.isReingresaStock()));
        }

        return new DevolucionDto(d.getId(), d.getVenta().getId(), d.getFecha(), d.getMotivo(),
                d.getUsuario().getNombre() + " " + d.getUsuario().getApellido(),
                d.getSubtotal(), d.getImporte(), renglones,
                d.getReintegros().stream().map(r -> new PagoVentaDto(r.getFormaPago(), r.getImporte())).toList(),
                comprobantes.toDto(d.getNotaCredito()), d.getEstadoReembolso(), d.getMensajeReembolso());
    }

}
