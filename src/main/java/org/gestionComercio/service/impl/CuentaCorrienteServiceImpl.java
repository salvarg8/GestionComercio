package org.gestionComercio.service.impl;

import lombok.RequiredArgsConstructor;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.cuentacorriente.MovimientoCuentaCorrienteDto;
import org.gestionComercio.dto.cuentacorriente.PagoCuentaCorrienteDto;
import org.gestionComercio.dto.cuentacorriente.RecargoCuentaCorrienteDto;
import org.gestionComercio.dto.cuentacorriente.ResumenCuentaCorrienteDto;
import org.gestionComercio.dto.empresa.EmpresaDto;
import org.gestionComercio.entity.Caja;
import org.gestionComercio.entity.Cliente;
import org.gestionComercio.entity.MovimientoCaja;
import org.gestionComercio.entity.MovimientoCuentaCorriente;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.EstadoCaja;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.TipoMovimientoCaja;
import org.gestionComercio.enums.TipoMovimientoCuentaCorriente;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.EntityNotFoundException;
import org.gestionComercio.mapper.ClienteMapper;
import org.gestionComercio.mapper.EmpresaMapper;
import org.gestionComercio.report.ReciboPagoPdf;
import org.gestionComercio.report.ResumenCuentaPdf;
import org.gestionComercio.repository.CajaRepository;
import org.gestionComercio.repository.ClienteRepository;
import org.gestionComercio.repository.EmpresaRepository;
import org.gestionComercio.repository.MovimientoCajaRepository;
import org.gestionComercio.repository.MovimientoCuentaCorrienteRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.ConfiguracionService;
import org.gestionComercio.service.CuentaCorrienteService;
import org.gestionComercio.util.CurrencyUtils;
import org.gestionComercio.util.DateUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.gestionComercio.service.impl.LibroCuentaCorriente.crear;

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
    private final LibroCuentaCorriente libro;
    private final CajaRepository cajaRepository;
    private final MovimientoCajaRepository movimientoCajaRepository;
    private final ConfiguracionService configuracionService;
    private final SesionUsuario sesionUsuario;
    private final ClienteMapper clienteMapper;
    private final EmpresaRepository empresaRepository;
    private final EmpresaMapper empresaMapper;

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

        return armarHistorial(clienteId);
    }

    @Transactional(readOnly = true)
    @Override
    public Map<Long, BigDecimal> saldos() {

        sesionUsuario.requerirPermiso(PermisoCodigo.CUENTA_CORRIENTE_VER);

        Map<Long, BigDecimal> saldos = new HashMap<>();

        for (Object[] fila : movimientoRepository.saldosPorCliente()) {
            saldos.put((Long) fila[0], (BigDecimal) fila[1]);
        }

        return saldos;
    }

    @Transactional(readOnly = true)
    @Override
    public List<ClienteDto> listarClientes() {

        sesionUsuario.requerirPermiso(PermisoCodigo.CUENTA_CORRIENTE_VER);

        return clienteMapper.toDtoList(clienteRepository.buscar("", "", null));
    }

    @Transactional(readOnly = true)
    @Override
    public byte[] generarComprobantePago(Long pagoId) {

        sesionUsuario.requerirAlgunPermiso(PermisoCodigo.CUENTA_CORRIENTE_VER,
                PermisoCodigo.CUENTA_CORRIENTE_REGISTRAR_PAGO);

        if (pagoId == null) {
            throw new BusinessException("Debe indicar el pago.");
        }

        MovimientoCuentaCorriente pago = movimientoRepository.findParaAnular(pagoId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "No existe un movimiento de cuenta corriente con ID: " + pagoId));

        if (pago.getTipo() != TipoMovimientoCuentaCorriente.PAGO) {
            throw new BusinessException("Sólo los pagos tienen comprobante; el movimiento \""
                    + pago.getDescripcion() + "\" es " + pago.getTipo().getDescripcion().toLowerCase() + ".");
        }

        Cliente cliente = pago.getCliente();

        // El saldo que dejó el pago y su anulación, si la tiene, salen del historial completo.
        List<MovimientoCuentaCorrienteDto> historial = armarHistorial(cliente.getId());

        MovimientoCuentaCorrienteDto registrado = historial.stream()
                .filter(m -> pagoId.equals(m.getId()))
                .findFirst()
                .orElseThrow();

        MovimientoCuentaCorrienteDto anulacion = historial.stream()
                .filter(m -> pagoId.equals(m.getMovimientoAnuladoId()))
                .findFirst()
                .orElse(null);

        EmpresaDto empresa = empresaRepository.findFirstByOrderByIdAsc()
                .map(empresaMapper::toDto)
                .orElseThrow(() -> new EntityNotFoundException(
                        "No hay datos de la empresa cargados. Complételos en Configuración."));

        return ReciboPagoPdf.generar(registrado, anulacion, clienteMapper.toDto(cliente), empresa,
                ComprobanteVentaServiceImpl.opciones(configuracionService.vigente()));
    }

    @Transactional(readOnly = true)
    @Override
    public ResumenCuentaCorrienteDto resumen(Long clienteId, LocalDate desde, LocalDate hasta) {

        sesionUsuario.requerirPermiso(PermisoCodigo.CUENTA_CORRIENTE_VER);

        verificarCliente(clienteId);

        LocalDate fin = hasta == null ? LocalDate.now() : hasta;

        if (desde != null && desde.isAfter(fin)) {
            throw new BusinessException("La fecha desde no puede ser posterior a la fecha hasta.");
        }

        LocalDateTime inicio = desde == null ? null : desde.atStartOfDay();
        LocalDateTime limite = DateUtils.finDelDia(fin);

        BigDecimal saldoAnterior = BigDecimal.ZERO;
        BigDecimal saldoFinal = null;
        List<MovimientoCuentaCorrienteDto> delPeriodo = new ArrayList<>();

        // El historial viene en orden y con el saldo que dejó cada movimiento.
        for (MovimientoCuentaCorrienteDto movimiento : armarHistorial(clienteId)) {

            if (inicio != null && movimiento.getFecha().isBefore(inicio)) {
                saldoAnterior = movimiento.getSaldo();
            } else if (!movimiento.getFecha().isAfter(limite)) {
                delPeriodo.add(movimiento);
                saldoFinal = movimiento.getSaldo();
            }
        }

        ClienteDto cliente = clienteMapper.toDto(clienteRepository.findById(clienteId).orElseThrow());

        return new ResumenCuentaCorrienteDto(cliente, desde, fin, saldoAnterior, delPeriodo,
                saldoFinal == null ? saldoAnterior : saldoFinal);
    }

    @Transactional(readOnly = true)
    @Override
    public byte[] generarResumenPdf(Long clienteId, LocalDate desde, LocalDate hasta) {

        ResumenCuentaCorrienteDto resumen = resumen(clienteId, desde, hasta);

        EmpresaDto empresa = empresaRepository.findFirstByOrderByIdAsc()
                .map(empresaMapper::toDto)
                .orElseThrow(() -> new EntityNotFoundException(
                        "No hay datos de la empresa cargados. Complételos en Configuración."));

        return ResumenCuentaPdf.generar(resumen, empresa, LocalDateTime.now());
    }

    /** Los movimientos del cliente, cada uno con el saldo que dejó y si fue anulado. */
    private List<MovimientoCuentaCorrienteDto> armarHistorial(Long clienteId) {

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

    @Transactional(readOnly = true)
    @Override
    public RecargoCuentaCorrienteDto previsualizarRecargo(Long clienteId, BigDecimal porcentaje) {

        sesionUsuario.requerirPermiso(PermisoCodigo.CUENTA_CORRIENTE_RECARGO);

        BigDecimal valido = validarPorcentaje(porcentaje);

        verificarCliente(clienteId);

        return calcularRecargo(movimientoRepository.saldo(clienteId), valido);
    }

    @Override
    public MovimientoCuentaCorrienteDto aplicarRecargo(Long clienteId, BigDecimal porcentaje, String observacion) {

        sesionUsuario.requerirPermiso(PermisoCodigo.CUENTA_CORRIENTE_RECARGO);

        BigDecimal valido = validarPorcentaje(porcentaje);
        String nota = validarObservacion(observacion);

        if (clienteId == null) {
            throw new BusinessException("Debe indicar el cliente.");
        }

        // Bloquea al cliente: el recargo se calcula sobre el saldo que queda en el libro.
        Cliente cliente = clienteRepository.findParaModificar(clienteId)
                .orElseThrow(() -> new EntityNotFoundException("No existe un cliente con ID: " + clienteId));

        RecargoCuentaCorrienteDto recargo = calcularRecargo(movimientoRepository.saldo(clienteId), valido);

        Usuario usuario = sesionUsuario.getUsuario();

        MovimientoCuentaCorriente movimiento = movimientoRepository.save(crear(() -> MovimientoCuentaCorriente.recargo(
                cliente, recargo.importe(), descripcionRecargo(recargo, nota), usuario)));

        MovimientoCuentaCorrienteDto registrado = toDto(movimiento);
        registrado.setSaldo(recargo.saldoDespues());

        // Un saldo a favor posterior cubre también los recargos: se vuelve a imputar.
        imputar(cliente.getId(), usuario);

        return registrado;
    }

    /** El recargo sobre lo que debe; rechaza si no debe nada o si da menos de un centavo. */
    private static RecargoCuentaCorrienteDto calcularRecargo(BigDecimal saldo, BigDecimal porcentaje) {

        if (saldo == null || saldo.signum() <= 0) {
            throw new BusinessException("El cliente no debe nada: no hay deuda que actualizar.");
        }

        RecargoCuentaCorrienteDto recargo = RecargoCuentaCorrienteDto.calcular(saldo, porcentaje);

        if (recargo.importe().signum() <= 0) {
            throw new BusinessException("El recargo da menos de un centavo: no se aplica.");
        }

        return recargo;
    }

    private static BigDecimal validarPorcentaje(BigDecimal porcentaje) {

        if (porcentaje == null) {
            throw new BusinessException("Debe indicar el porcentaje del recargo.");
        }

        if (porcentaje.signum() <= 0) {
            throw new BusinessException("El porcentaje del recargo debe ser mayor que cero.");
        }

        if (porcentaje.compareTo(RecargoCuentaCorrienteDto.PORCENTAJE_MAXIMO) > 0) {
            throw new BusinessException("El porcentaje del recargo no puede superar el 100 %.");
        }

        if (porcentaje.stripTrailingZeros().scale() > 2) {
            throw new BusinessException("El porcentaje del recargo admite como máximo 2 decimales.");
        }

        return porcentaje;
    }

    /** "Recargo del 5 % sobre $ 13.680,00" o "…: Actualización de diciembre". */
    static String descripcionRecargo(RecargoCuentaCorrienteDto recargo, String observacion) {

        String descripcion = "Recargo del " + porcentaje(recargo.porcentaje()) + " % sobre "
                + CurrencyUtils.format(recargo.saldo());

        return recortar(observacion == null ? descripcion : descripcion + ": " + observacion);
    }

    /** "5", "2,5": sin ceros de más, con coma decimal. */
    static String porcentaje(BigDecimal porcentaje) {
        return porcentaje.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    /** Imputa lo pagado a las deudas del cliente (ver {@link LibroCuentaCorriente#imputar}). */
    private void imputar(Long clienteId, Usuario usuario) {
        libro.imputar(clienteId, usuario);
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

        if (formaPago == FormaPago.CREDITO_DEVOLUCION) {
            throw new BusinessException("El crédito de una devolución sólo se usa para pagar otra venta.");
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
