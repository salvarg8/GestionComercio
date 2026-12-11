package org.gestionComercio.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.gestionComercio.dto.configuracion.ConfiguracionDto;
import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.dto.venta.DetalleVentaDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.entity.Caja;
import org.gestionComercio.entity.CobroQr;
import org.gestionComercio.entity.DetalleCobroQr;
import org.gestionComercio.entity.DetalleVenta;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.EstadoCaja;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.Redondeo;
import org.gestionComercio.enums.TipoComprobante;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.EntityNotFoundException;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.mercadopago.ClienteMercadoPago;
import org.gestionComercio.mercadopago.CredencialMercadoPago;
import org.gestionComercio.mercadopago.MercadoPagoComunicacionException;
import org.gestionComercio.mercadopago.MercadoPagoException;
import org.gestionComercio.mercadopago.MercadoPagoProperties;
import org.gestionComercio.mercadopago.OrderMercadoPago;
import org.gestionComercio.mercadopago.PedidoOrder;
import org.gestionComercio.repository.CajaRepository;
import org.gestionComercio.repository.ClienteRepository;
import org.gestionComercio.repository.CobroQrRepository;
import org.gestionComercio.repository.ProductoRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.CobroQrService;
import org.gestionComercio.service.ConfiguracionService;
import org.gestionComercio.service.impl.mercadopago.ConfiguracionMercadoPagoVigente;
import org.gestionComercio.util.CantidadUtils;
import org.gestionComercio.util.CurrencyUtils;
import org.gestionComercio.validation.ValidationResult;
import org.gestionComercio.validation.VentaValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Cada paso que toca la base corre en su propia transacción corta, y las
 * llamadas a Mercado Pago ocurren entre ellas: una respuesta lenta no deja
 * una transacción abierta y un corte no deshace el intento ya guardado.
 */
@Slf4j
@Service
public class CobroQrServiceImpl implements CobroQrService {

    /** Prefijo de las referencias propias (external_reference en Mercado Pago). */
    static final String PREFIJO_REFERENCIA = "GC-";

    static final int MENSAJE_MAX = 500;
    static final int ESTADO_MERCADO_PAGO_MAX = 100;
    /** Un QR más largo no se guarda (recortarlo lo dejaría inválido): queda el impreso de la caja. */
    static final int QR_DATA_MAX = 1000;

    private final CobroQrRepository cobroRepository;
    private final ProductoRepository productoRepository;
    private final ClienteRepository clienteRepository;
    private final CajaRepository cajaRepository;
    private final VentaValidator ventaValidator;
    private final ConfiguracionService configuracionService;
    private final ControlEfectivoCaja controlEfectivoCaja;
    private final ConfiguracionMercadoPagoVigente mercadoPago;
    private final ClienteMercadoPago cliente;
    private final MercadoPagoProperties properties;
    private final SesionUsuario sesionUsuario;
    private final TransactionTemplate transaccion;

    public CobroQrServiceImpl(CobroQrRepository cobroRepository,
                              ProductoRepository productoRepository,
                              ClienteRepository clienteRepository,
                              CajaRepository cajaRepository,
                              VentaValidator ventaValidator,
                              ConfiguracionService configuracionService,
                              ControlEfectivoCaja controlEfectivoCaja,
                              ConfiguracionMercadoPagoVigente mercadoPago,
                              ClienteMercadoPago cliente,
                              MercadoPagoProperties properties,
                              SesionUsuario sesionUsuario,
                              PlatformTransactionManager transactionManager) {
        this.cobroRepository = cobroRepository;
        this.productoRepository = productoRepository;
        this.clienteRepository = clienteRepository;
        this.cajaRepository = cajaRepository;
        this.ventaValidator = ventaValidator;
        this.configuracionService = configuracionService;
        this.controlEfectivoCaja = controlEfectivoCaja;
        this.mercadoPago = mercadoPago;
        this.cliente = cliente;
        this.properties = properties;
        this.sesionUsuario = sesionUsuario;
        this.transaccion = new TransactionTemplate(transactionManager);
    }

    @Override
    public boolean disponible() {

        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_CREAR);

        return mercadoPago.habilitada();
    }

    @Override
    public CobroQrDto iniciar(VentaDto dto) {

        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_CREAR);

        if (dto == null) {
            throw new BusinessException("Debe indicar los datos de la venta.");
        }

        CredencialMercadoPago credencial = mercadoPago.credencial();

        // El intento queda guardado antes de llamar a Mercado Pago.
        Long id = transaccion.execute(status -> registrarIntento(dto, credencial.externalPosId()).getId());

        return crearOrder(id, credencial);
    }

    @Override
    public CobroQrDto actualizar(Long cobroId) {

        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_CREAR);

        CobroQr cobro = transaccion.execute(status -> buscar(cobroId));

        if (cobro.getEstado().sinOrderConfirmada()) {
            // Mismo pedido, misma clave de idempotencia: si la order existe, Mercado Pago la devuelve.
            return crearOrder(cobroId, mercadoPago.credencial());
        }

        if (!cobro.getEstado().pendiente()) {
            return obtenerDto(cobroId);
        }

        CredencialMercadoPago credencial = mercadoPago.credencial();

        try {
            OrderMercadoPago order = cliente.consultar(credencial, cobro.getOrderId());
            return guardar(cobroId, c -> aplicar(c, order));
        } catch (MercadoPagoException e) {
            log.warn("No se pudo consultar el cobro con QR {}: {}", cobro.getReferencia(), e.getMessage());
            return guardar(cobroId, c -> c.setMensaje(recortar(e.getMessage(), MENSAJE_MAX)));
        }
    }

    @Override
    public CobroQrDto cancelar(Long cobroId) {

        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_CREAR);

        CobroQr cobro = transaccion.execute(status -> buscar(cobroId));

        if (cobro.getEstado().sinOrderConfirmada()) {
            throw new BusinessException("Todavía no se sabe si Mercado Pago creó el cobro. "
                    + "Consulte su estado antes de cancelarlo.");
        }

        if (cobro.getEstado() != EstadoCobroQr.ESPERANDO_PAGO) {
            throw new BusinessException("No se puede cancelar un cobro "
                    + cobro.getEstado().getDescripcion().toLowerCase() + ".");
        }

        CredencialMercadoPago credencial = mercadoPago.credencial();

        try {
            OrderMercadoPago order = cliente.cancelar(credencial, cobro.getOrderId());
            return guardar(cobroId, c -> aplicar(c, order));
        } catch (MercadoPagoException e) {
            log.warn("No se pudo cancelar el cobro con QR {}: {}", cobro.getReferencia(), e.getMessage());
            return guardar(cobroId, c -> c.setMensaje(recortar(e.getMessage(), MENSAJE_MAX)));
        }
    }

    @Override
    public CobroQrDto obtener(Long cobroId) {

        sesionUsuario.requerirAlgunPermiso(PermisoCodigo.VENTA_CREAR, PermisoCodigo.VENTA_VER);

        return obtenerDto(cobroId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void vincularVenta(Long cobroId, Long ventaId) {

        sesionUsuario.requerirPermiso(PermisoCodigo.VENTA_CREAR);

        if (cobroId == null || ventaId == null) {
            throw new BusinessException("Debe indicar el cobro y la venta.");
        }

        if (cobroRepository.asignarVenta(cobroId, ventaId) == 0) {
            throw new BusinessException("El cobro con QR no está acreditado o ya tiene una venta registrada.");
        }
    }

    // ------------------------------------------------------------------
    // Inicio del cobro
    // ------------------------------------------------------------------

    /** Valida la venta como al registrarla y guarda el intento, todavía sin llamar a Mercado Pago. */
    private CobroQr registrarIntento(VentaDto dto, String externalPosId) {

        Usuario usuario = sesionUsuario.getUsuario();
        ConfiguracionDto configuracion = configuracionService.vigente();

        Caja caja = cajaRepository
                .findFirstByUsuarioIdAndEstadoCajaOrderByFechaAperturaDesc(usuario.getId(), EstadoCaja.ABIERTA)
                .orElse(null);

        if (caja == null && configuracion.exigeCaja()) {
            throw new BusinessException(
                    "No tiene una caja abierta. Debe abrir la caja antes de cobrar una venta.");
        }

        if (caja != null) {
            controlEfectivoCaja.verificarQuePuedeVender(caja);
        }

        normalizar(dto);

        ValidationResult result = ventaValidator.validate(dto);

        if (result.hasErrors()) {
            throw new ValidationException(result);
        }

        // Antes de pedir el pago: si falta stock, la venta del cobro no se podría registrar.
        List<String> faltantes = StockDisponible.faltantes(productoRepository, dto.getDetalles());

        if (!faltantes.isEmpty()) {
            throw new BusinessException("No se puede cobrar la venta. " + String.join(" ", faltantes));
        }

        CobroQr cobro = armarCobro(dto, usuario, caja, externalPosId, configuracion.getRedondeo());

        if (cobro.getImporte().signum() <= 0) {
            throw new BusinessException("El total a cobrar con QR tiene que ser mayor que cero.");
        }

        return cobroRepository.save(cobro);
    }

    /** Sin tipo = ticket; descuento vacío = sin descuento; la forma de pago es siempre Mercado Pago. */
    private static void normalizar(VentaDto dto) {

        if (dto.getFormaPago() != null && dto.getFormaPago() != FormaPago.MERCADO_PAGO) {
            throw new BusinessException("El cobro con QR es sólo para ventas con forma de pago Mercado Pago.");
        }

        dto.setFormaPago(FormaPago.MERCADO_PAGO);

        if (dto.getTipoComprobante() == null) {
            dto.setTipoComprobante(TipoComprobante.TICKET);
        }

        if (dto.getDescuento() == null) {
            dto.setDescuento(BigDecimal.ZERO);
        }

        if (dto.getDetalles() == null) {
            dto.setDetalles(new ArrayList<>());
        }
    }

    /**
     * Arma el cobro con el precio actual de cada producto y los totales
     * calculados como en la venta: el total se redondea hacia abajo según la
     * configuración y la diferencia se suma al descuento.
     */
    private CobroQr armarCobro(VentaDto dto, Usuario usuario, Caja caja, String externalPosId,
                               Redondeo redondeo) {

        Map<Long, Producto> productos = productoRepository
                .findAllById(dto.getDetalles().stream().map(DetalleVentaDto::getProductoId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(Producto::getId, Function.identity()));

        LocalDateTime ahora = LocalDateTime.now();

        CobroQr cobro = CobroQr.builder()
                .referencia(PREFIJO_REFERENCIA + UUID.randomUUID())
                .externalPosId(externalPosId)
                .estado(EstadoCobroQr.CREANDO)
                .vencimiento(ahora.plus(properties.vencimientoCobro()))
                .usuario(usuario)
                .caja(caja)
                .tipoComprobante(dto.getTipoComprobante())
                .cliente(dto.getClienteId() == null ? null : clienteRepository.getReferenceById(dto.getClienteId()))
                .build();

        BigDecimal subtotal = BigDecimal.ZERO.setScale(2);

        for (DetalleVentaDto renglon : dto.getDetalles()) {

            Producto producto = productos.get(renglon.getProductoId());
            BigDecimal cantidad = CantidadUtils.normalizar(renglon.getCantidad());
            BigDecimal precio = producto.getPrecioVenta().setScale(2);
            BigDecimal importe = DetalleVenta.calcularSubtotal(cantidad, precio);

            cobro.getDetalles().add(DetalleCobroQr.builder()
                    .cobro(cobro)
                    .producto(producto)
                    .cantidad(cantidad)
                    .precioUnitario(precio)
                    .subtotal(importe)
                    .build());

            subtotal = subtotal.add(importe);
        }

        BigDecimal descuento = dto.getDescuento().setScale(2);
        BigDecimal total = subtotal.subtract(descuento);
        BigDecimal redondeado = (redondeo == null ? Redondeo.SIN_REDONDEO : redondeo).totalDeVenta(total);

        cobro.setSubtotal(subtotal);
        cobro.setDescuento(descuento.add(total.subtract(redondeado)));
        cobro.setImporte(redondeado);

        return cobro;
    }

    /**
     * Pide a Mercado Pago la order del cobro (o la ya creada, si se repite con
     * la misma referencia) y guarda el resultado.
     */
    private CobroQrDto crearOrder(Long cobroId, CredencialMercadoPago credencial) {

        CobroQr cobro = transaccion.execute(status -> buscar(cobroId));
        Duration restante = Duration.between(LocalDateTime.now(), cobro.getVencimiento());

        if (restante.isNegative() || restante.isZero()) {
            // No se pide una order nueva para un cobro vencido: si existía, ya venció también.
            return guardar(cobroId, c -> c.setMensaje("El cobro venció sin que se confirmara si Mercado Pago "
                    + "lo había creado. Búsquelo en Mercado Pago por la referencia " + c.getReferencia() + "."));
        }

        // Siempre en la caja donde se inició el cobro, aunque se reintente desde otra PC.
        CredencialMercadoPago enSuCaja =
                new CredencialMercadoPago(credencial.accessToken(), cobro.getExternalPosId());

        // La vigencia sale de datos guardados (no de la hora actual): un reintento con la misma
        // clave de idempotencia tiene que ser el mismo pedido, o Mercado Pago lo rechaza.
        Duration vigencia = cobro.getFechaCreacion() == null
                ? properties.vencimientoCobro()
                : Duration.between(cobro.getFechaCreacion(), cobro.getVencimiento());

        PedidoOrder pedido = new PedidoOrder(cobro.getReferencia(), cobro.getImporte(),
                "Compra " + CurrencyUtils.format(cobro.getImporte()), vigencia);

        try {
            OrderMercadoPago order = cliente.crear(enSuCaja, pedido);

            if (order == null || order.id() == null || order.id().isBlank()) {
                throw new MercadoPagoComunicacionException(
                        "Mercado Pago respondió sin el identificador del cobro.");
            }

            return guardar(cobroId, c -> aplicar(c, order));

        } catch (MercadoPagoComunicacionException e) {
            log.warn("No se sabe si Mercado Pago creó el cobro con QR {}: {}", cobro.getReferencia(), e.getMessage());
            return guardar(cobroId, c -> {
                cambiarEstado(c, EstadoCobroQr.RESULTADO_DESCONOCIDO);
                c.setMensaje(recortar(e.getMessage(), MENSAJE_MAX));
            });

        } catch (MercadoPagoException e) {
            log.warn("Mercado Pago rechazó el cobro con QR {}: {}", cobro.getReferencia(), e.getMessage());
            return guardar(cobroId, c -> {
                // En un reintento, un rechazo no prueba que el primer envío no haya creado la order.
                if (c.getEstado() == EstadoCobroQr.CREANDO) {
                    cambiarEstado(c, EstadoCobroQr.ERROR);
                }
                c.setMensaje(recortar(e.getMessage(), MENSAJE_MAX));
            });
        }
    }

    // ------------------------------------------------------------------
    // Estado
    // ------------------------------------------------------------------

    /**
     * Aplica al cobro lo que informa Mercado Pago. Ignora un estado al que el
     * cobro no puede pasar (por ejemplo, de acreditado a esperando el pago) y
     * no acredita un pago por un importe distinto del cobro.
     */
    private void aplicar(CobroQr cobro, OrderMercadoPago order) {

        if (order.referencia() != null && !order.referencia().equals(cobro.getReferencia())) {
            throw new IllegalStateException("La order " + order.id() + " es de otra referencia ("
                    + order.referencia() + "), no de " + cobro.getReferencia() + ".");
        }

        if (cobro.getOrderId() == null) {
            cobro.setOrderId(order.id());
        } else if (order.id() != null && !order.id().equals(cobro.getOrderId())) {
            throw new IllegalStateException("Mercado Pago devolvió la order " + order.id()
                    + " para el cobro " + cobro.getReferencia() + ", que tiene la order " + cobro.getOrderId() + ".");
        }

        // Mercado Pago informa el QR del cobro sólo al crear la order: se conserva el primero.
        if (cobro.getQrData() == null && order.qrData() != null && order.qrData().length() <= QR_DATA_MAX) {
            cobro.setQrData(order.qrData());
        }

        cobro.setEstadoMercadoPago(recortar(order.estadoMercadoPago(), ESTADO_MERCADO_PAGO_MAX));
        cobro.setMensaje(null);

        EstadoCobroQr nuevo = order.estado();

        if (nuevo == EstadoCobroQr.ACREDITADO && order.importe() != null
                && order.importe().compareTo(cobro.getImporte()) != 0) {
            cobro.setMensaje("Mercado Pago informa un pago de " + CurrencyUtils.format(order.importe())
                    + " y el cobro es de " + CurrencyUtils.format(cobro.getImporte())
                    + ". Revise el cobro en Mercado Pago.");
            log.error("Importe distinto en el cobro con QR {}: Mercado Pago {} / cobro {}",
                    cobro.getReferencia(), order.importe(), cobro.getImporte());
            return;
        }

        cambiarEstado(cobro, nuevo);
    }

    private static void cambiarEstado(CobroQr cobro, EstadoCobroQr nuevo) {

        if (!cobro.getEstado().puedePasarA(nuevo)) {
            if (nuevo != cobro.getEstado()) {
                log.warn("Se ignora el paso del cobro con QR {} de {} a {}.", cobro.getReferencia(),
                        cobro.getEstado(), nuevo);
            }
            return;
        }

        cobro.setEstado(nuevo);

        if (nuevo.conPago() && cobro.getFechaAcreditacion() == null) {
            cobro.setFechaAcreditacion(LocalDateTime.now());
        }
    }

    // ------------------------------------------------------------------
    // Auxiliares
    // ------------------------------------------------------------------

    private CobroQr buscar(Long id) {

        if (id == null) {
            throw new BusinessException("Debe indicar el cobro.");
        }

        return cobroRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("No existe un cobro con QR con ID: " + id));
    }

    /** Modifica el cobro en una transacción nueva y lo devuelve como DTO. */
    private CobroQrDto guardar(Long id, Consumer<CobroQr> cambio) {
        return transaccion.execute(status -> {
            CobroQr cobro = buscar(id);
            cambio.accept(cobro);
            return toDto(cobroRepository.saveAndFlush(cobro));
        });
    }

    private CobroQrDto obtenerDto(Long id) {
        return transaccion.execute(status -> toDto(cobroRepository.findConDetallesById(id)
                .orElseThrow(() -> new EntityNotFoundException("No existe un cobro con QR con ID: " + id))));
    }

    private static String recortar(String texto, int largo) {
        return texto == null || texto.length() <= largo ? texto : texto.substring(0, largo);
    }

    private static CobroQrDto toDto(CobroQr cobro) {
        return CobroQrDto.builder()
                .id(cobro.getId())
                .referencia(cobro.getReferencia())
                .orderId(cobro.getOrderId())
                .externalPosId(cobro.getExternalPosId())
                .qrData(cobro.getQrData())
                .estado(cobro.getEstado())
                .estadoMercadoPago(cobro.getEstadoMercadoPago())
                .mensaje(cobro.getMensaje())
                .importe(cobro.getImporte())
                .fechaCreacion(cobro.getFechaCreacion())
                .vencimiento(cobro.getVencimiento())
                .fechaAcreditacion(cobro.getFechaAcreditacion())
                .usuarioId(cobro.getUsuario().getId())
                .cajaId(cobro.getCaja() == null ? null : cobro.getCaja().getId())
                .ventaId(cobro.getVenta() == null ? null : cobro.getVenta().getId())
                .tipoComprobante(cobro.getTipoComprobante())
                .clienteId(cobro.getCliente() == null ? null : cobro.getCliente().getId())
                .subtotal(cobro.getSubtotal())
                .descuento(cobro.getDescuento())
                .detalles(cobro.getDetalles().stream()
                        .map(d -> DetalleVentaDto.builder()
                                .productoId(d.getProducto().getId())
                                .productoCodigo(d.getProducto().getCodigo())
                                .productoNombre(d.getProducto().getNombre())
                                .productoUnidadMedida(d.getProducto().getUnidadMedida())
                                .cantidad(d.getCantidad())
                                .precioUnitario(d.getPrecioUnitario())
                                .subtotal(d.getSubtotal())
                                .build())
                        .collect(Collectors.toCollection(ArrayList::new)))
                .build();
    }

}
