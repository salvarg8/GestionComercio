package org.gestionComercio.service.impl;

import lombok.RequiredArgsConstructor;
import org.gestionComercio.dto.cuentacorriente.MovimientoCuentaCorrienteDto;
import org.gestionComercio.dto.cuentacorriente.PagoCuentaCorrienteDto;
import org.gestionComercio.entity.Caja;
import org.gestionComercio.entity.Cliente;
import org.gestionComercio.entity.MovimientoCaja;
import org.gestionComercio.entity.MovimientoCuentaCorriente;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.EstadoCaja;
import org.gestionComercio.enums.EstadoVenta;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.TipoMovimientoCaja;
import org.gestionComercio.enums.TipoMovimientoCuentaCorriente;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.EntityNotFoundException;
import org.gestionComercio.repository.CajaRepository;
import org.gestionComercio.repository.ClienteRepository;
import org.gestionComercio.repository.MovimientoCajaRepository;
import org.gestionComercio.repository.MovimientoCuentaCorrienteRepository;
import org.gestionComercio.repository.VentaRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.ConfiguracionService;
import org.gestionComercio.service.CuentaCorrienteService;
import org.gestionComercio.util.CurrencyUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Cualquier excepción revierte la transacción completa: movimiento de cuenta
 * corriente, movimiento de caja y estado de las ventas se confirman o se
 * descartan juntos.
 */
@Service
@RequiredArgsConstructor
@Transactional(rollbackFor = Exception.class)
public class CuentaCorrienteServiceImpl implements CuentaCorrienteService {

    /** Largo de las columnas de texto (descripciones y motivos). */
    static final int TEXTO_MAX = MovimientoCuentaCorriente.DESCRIPCION_MAX;

    private final MovimientoCuentaCorrienteRepository movimientoRepository;
    private final ClienteRepository clienteRepository;
    private final VentaRepository ventaRepository;
    private final CajaRepository cajaRepository;
    private final MovimientoCajaRepository movimientoCajaRepository;
    private final ConfiguracionService configuracionService;
    private final SesionUsuario sesionUsuario;

    @Transactional(readOnly = true)
    @Override
    public BigDecimal saldo(Long clienteId) {

        sesionUsuario.requerirPermiso(PermisoCodigo.CUENTA_CORRIENTE_VER);

        verificarCliente(clienteId);

        return movimientoRepository.saldo(clienteId);
    }

    @Transactional(readOnly = true)
    @Override
    public List<MovimientoCuentaCorrienteDto> historial(Long clienteId) {

        sesionUsuario.requerirPermiso(PermisoCodigo.CUENTA_CORRIENTE_VER);

        verificarCliente(clienteId);

        List<MovimientoCuentaCorriente> movimientos = movimientoRepository.findHistorial(clienteId);

        Set<Long> anulados = movimientos.stream()
                .filter(MovimientoCuentaCorriente::esAnulacion)
                .map(m -> m.getMovimientoAnulado().getId())
                .collect(Collectors.toSet());

        List<MovimientoCuentaCorrienteDto> historial = new ArrayList<>(movimientos.size());
        BigDecimal saldo = BigDecimal.ZERO;

        for (MovimientoCuentaCorriente movimiento : movimientos) {

            saldo = saldo.add(movimiento.getImporte());

            MovimientoCuentaCorrienteDto dto = toDto(movimiento);
            dto.setAnulado(anulados.contains(movimiento.getId()));
            dto.setSaldo(saldo);
            historial.add(dto);
        }

        return historial;
    }

    @Override
    public MovimientoCuentaCorrienteDto registrarPago(PagoCuentaCorrienteDto dto) {

        sesionUsuario.requerirPermiso(PermisoCodigo.CUENTA_CORRIENTE_REGISTRAR_PAGO);

        if (dto == null) {
            throw new BusinessException("Debe indicar los datos del pago.");
        }

        if (dto.getClienteId() == null) {
            throw new BusinessException("Debe indicar el cliente.");
        }

        BigDecimal importe = validarImporte(dto.getImporte());
        FormaPago formaPago = validarFormaPago(dto.getFormaPago());
        String observacion = validarObservacion(dto.getObservacion());

        // Bloquea al cliente: sus pagos y anulaciones se imputan de a uno.
        Cliente cliente = clienteRepository.findParaModificar(dto.getClienteId())
                .orElseThrow(() -> new EntityNotFoundException("No existe un cliente con ID: " + dto.getClienteId()));

        Usuario usuario = sesionUsuario.getUsuario();
        Caja caja = formaPago == FormaPago.EFECTIVO ? cajaParaCobro(usuario) : null;

        MovimientoCuentaCorriente pago = movimientoRepository.save(crear(() -> MovimientoCuentaCorriente.pago(
                cliente, importe, formaPago, caja, descripcionPago(formaPago, observacion), usuario)));

        if (caja != null) {
            movimientoCajaRepository.save(MovimientoCaja.builder()
                    .fecha(pago.getFecha())
                    .tipo(TipoMovimientoCaja.COBRO)
                    .descripcion(recortar("Cobro de cuenta corriente: " + nombre(cliente)))
                    .importe(importe)
                    .caja(caja)
                    .usuario(usuario)
                    .build());
        }

        // Antes de imputar: actualizar las ventas vacía el contexto de persistencia.
        MovimientoCuentaCorrienteDto registrado = toDto(pago);

        imputar(cliente.getId(), usuario);

        return registrado;
    }

    @Override
    public MovimientoCuentaCorrienteDto anularPago(Long movimientoId, String motivo) {

        sesionUsuario.requerirPermiso(PermisoCodigo.CUENTA_CORRIENTE_ANULAR_PAGO);

        if (movimientoId == null) {
            throw new BusinessException("Debe indicar el pago a anular.");
        }

        String motivoAnulacion = validarMotivo(motivo);

        MovimientoCuentaCorriente pago = movimientoRepository.findParaAnular(movimientoId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "No existe un movimiento de cuenta corriente con ID: " + movimientoId));

        if (pago.getTipo() != TipoMovimientoCuentaCorriente.PAGO) {
            throw new BusinessException("Sólo se pueden anular pagos; el movimiento \""
                    + pago.getDescripcion() + "\" es " + pago.getTipo().getDescripcion().toLowerCase() + ".");
        }

        // Bloquea al cliente antes de controlar que no esté anulado: dos anulaciones a la vez van de a una.
        clienteRepository.findParaModificar(pago.getCliente().getId()).orElseThrow();

        if (movimientoRepository.existsByMovimientoAnuladoId(pago.getId())) {
            throw new BusinessException("El pago \"" + pago.getDescripcion() + "\" ya está anulado.");
        }

        Usuario usuario = sesionUsuario.getUsuario();

        // Primero la caja: si no se puede devolver el efectivo, no se anula nada.
        Caja caja = pago.getCaja() != null ? cajaParaDevolucion(pago, usuario) : null;

        MovimientoCuentaCorriente anulacion = movimientoRepository.save(crear(() -> MovimientoCuentaCorriente.anular(
                pago, recortar("Anulación de " + pago.getDescripcion() + ": " + motivoAnulacion), usuario)));

        if (caja != null) {
            movimientoCajaRepository.save(MovimientoCaja.builder()
                    .fecha(anulacion.getFecha())
                    .tipo(TipoMovimientoCaja.ANULACION_COBRO)
                    .descripcion(recortar("Anulación de cobro de cuenta corriente: " + nombre(pago.getCliente())))
                    .importe(pago.getImporte().negate())
                    .caja(caja)
                    .usuario(usuario)
                    .build());
        }

        MovimientoCuentaCorrienteDto anulado = toDto(anulacion);

        imputar(pago.getCliente().getId(), usuario);

        return anulado;
    }

    /**
     * Imputa lo pagado a las deudas del cliente con el libro completo y deja
     * cada venta en cuenta corriente PAGADA si quedó cubierta o PENDIENTE si
     * no. Una venta anulada no se toca.
     */
    private void imputar(Long clienteId, Usuario usuario) {

        ImputacionCuentaCorriente.Resultado resultado =
                ImputacionCuentaCorriente.imputar(movimientoRepository.findImputables(clienteId));

        LocalDateTime ahora = LocalDateTime.now();
        Set<Long> pagadas = resultado.pagadas();
        Set<Long> pendientes = resultado.pendientes();

        if (!pagadas.isEmpty()) {
            ventaRepository.cambiarEstado(pagadas, EstadoVenta.PENDIENTE, EstadoVenta.PAGADA, ahora, usuario);
        }

        if (!pendientes.isEmpty()) {
            ventaRepository.cambiarEstado(pendientes, EstadoVenta.PAGADA, EstadoVenta.PENDIENTE, ahora, usuario);
        }
    }

    /**
     * Caja donde ingresa un pago en efectivo: la caja abierta del usuario.
     *
     * @return null si no tiene y la configuración no exige caja abierta
     */
    private Caja cajaParaCobro(Usuario usuario) {

        Caja caja = cajaRepository
                .findFirstByUsuarioIdAndEstadoCajaOrderByFechaAperturaDesc(usuario.getId(), EstadoCaja.ABIERTA)
                .orElse(null);

        if (caja == null && configuracionService.vigente().exigeCaja()) {
            throw new BusinessException(
                    "No tiene una caja abierta. Debe abrir la caja antes de cobrar en efectivo.");
        }

        return caja;
    }

    /**
     * Caja de la que se devuelve el efectivo de un pago anulado: la del pago
     * si sigue abierta, o la caja abierta del usuario que anula. Controla que
     * su efectivo alcance.
     */
    private Caja cajaParaDevolucion(MovimientoCuentaCorriente pago, Usuario usuario) {

        Caja caja = pago.getCaja().getEstadoCaja() == EstadoCaja.ABIERTA
                ? pago.getCaja()
                : cajaRepository
                .findFirstByUsuarioIdAndEstadoCajaOrderByFechaAperturaDesc(usuario.getId(), EstadoCaja.ABIERTA)
                .orElseThrow(() -> new BusinessException("El pago se cobró en efectivo y su caja ya está "
                        + "cerrada. Abra una caja para registrar la devolución del efectivo."));

        BigDecimal efectivo = movimientoCajaRepository.findByCajaIdOrderByFechaAscIdAsc(caja.getId()).stream()
                .map(m -> m.getImporte().multiply(BigDecimal.valueOf(m.getTipo().getSigno())))
                .reduce(caja.getSaldoInicial(), BigDecimal::add);

        BigDecimal importe = pago.getImporte().negate();

        if (importe.compareTo(efectivo) > 0) {
            throw new BusinessException("No hay efectivo suficiente en caja para devolver el pago: importe "
                    + CurrencyUtils.format(importe) + ", saldo en caja " + CurrencyUtils.format(efectivo) + ".");
        }

        return caja;
    }

    private void verificarCliente(Long clienteId) {

        if (clienteId == null) {
            throw new BusinessException("Debe indicar el cliente.");
        }

        if (!clienteRepository.existsById(clienteId)) {
            throw new EntityNotFoundException("No existe un cliente con ID: " + clienteId);
        }
    }

    private static BigDecimal validarImporte(BigDecimal importe) {

        if (importe == null) {
            throw new BusinessException("Debe indicar el importe del pago.");
        }

        if (importe.signum() <= 0) {
            throw new BusinessException("El importe del pago debe ser mayor que cero.");
        }

        if (importe.stripTrailingZeros().scale() > 2) {
            throw new BusinessException("El importe del pago admite como máximo 2 decimales.");
        }

        return importe;
    }

    private static FormaPago validarFormaPago(FormaPago formaPago) {

        if (formaPago == null) {
            throw new BusinessException("Debe indicar la forma de pago.");
        }

        if (formaPago == FormaPago.CUENTA_CORRIENTE) {
            throw new BusinessException("Un pago no se puede hacer en cuenta corriente.");
        }

        return formaPago;
    }

    /** @return la observación recortada, o null si no hay */
    private static String validarObservacion(String observacion) {

        if (observacion == null || observacion.isBlank()) {
            return null;
        }

        String recortada = observacion.trim();

        // Deja lugar para "Pago (forma): " en la descripción.
        if (recortada.length() > 200) {
            throw new BusinessException("La observación no puede superar los 200 caracteres.");
        }

        return recortada;
    }

    /** @return el motivo recortado */
    private static String validarMotivo(String motivo) {

        if (motivo == null || motivo.isBlank()) {
            throw new BusinessException("Debe indicar el motivo de la anulación.");
        }

        String recortado = motivo.trim();

        if (recortado.length() > TEXTO_MAX) {
            throw new BusinessException("El motivo no puede superar los " + TEXTO_MAX + " caracteres.");
        }

        return recortado;
    }

    /** "Pago (Efectivo)" o "Pago (Transferencia): operación 1234". */
    private static String descripcionPago(FormaPago formaPago, String observacion) {

        String descripcion = "Pago (" + formaPago.getDescripcion() + ")";

        return observacion == null ? descripcion : descripcion + ": " + observacion;
    }

    /** Las fábricas del movimiento rechazan datos inválidos con IllegalArgumentException. */
    private static MovimientoCuentaCorriente crear(Supplier<MovimientoCuentaCorriente> fabrica) {
        try {
            return fabrica.get();
        } catch (IllegalArgumentException e) {
            throw new BusinessException(e.getMessage());
        }
    }

    /** "Apellido, Nombre", o sólo el nombre (razón social) si no tiene apellido. */
    private static String nombre(Cliente cliente) {
        return cliente.getApellido() == null || cliente.getApellido().isBlank()
                ? cliente.getNombre()
                : cliente.getApellido() + ", " + cliente.getNombre();
    }

    private static String recortar(String texto) {
        return texto.length() <= TEXTO_MAX ? texto : texto.substring(0, TEXTO_MAX - 1) + "…";
    }

    private static MovimientoCuentaCorrienteDto toDto(MovimientoCuentaCorriente m) {

        Usuario usuario = m.getUsuario();

        return MovimientoCuentaCorrienteDto.builder()
                .id(m.getId())
                .clienteId(m.getCliente().getId())
                .tipo(m.getTipo())
                .fecha(m.getFecha())
                .importe(m.getImporte())
                .descripcion(m.getDescripcion())
                .ventaId(m.getVenta() == null ? null : m.getVenta().getId())
                .ventaEstado(m.getVenta() == null ? null : m.getVenta().getEstadoVenta())
                .formaPago(m.getFormaPago())
                .cajaId(m.getCaja() == null ? null : m.getCaja().getId())
                .movimientoAnuladoId(m.getMovimientoAnulado() == null ? null : m.getMovimientoAnulado().getId())
                .usuarioId(usuario.getId())
                .usuarioNombreCompleto(usuario.getNombre() + " " + usuario.getApellido())
                .build();
    }

}
