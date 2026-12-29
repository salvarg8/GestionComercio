package org.gestionComercio.service.impl;

import lombok.RequiredArgsConstructor;
import org.gestionComercio.dto.cuentaproveedor.CuentaProveedorDto;
import org.gestionComercio.dto.cuentaproveedor.MovimientoProveedorDto;
import org.gestionComercio.dto.proveedor.ProveedorDto;
import org.gestionComercio.entity.Caja;
import org.gestionComercio.entity.MovimientoCaja;
import org.gestionComercio.entity.MovimientoProveedor;
import org.gestionComercio.entity.Proveedor;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.EstadoCaja;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.TipoMovimientoCaja;
import org.gestionComercio.enums.TipoMovimientoProveedor;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.EntityNotFoundException;
import org.gestionComercio.mapper.ProveedorMapper;
import org.gestionComercio.repository.CajaRepository;
import org.gestionComercio.repository.MovimientoCajaRepository;
import org.gestionComercio.repository.MovimientoProveedorRepository;
import org.gestionComercio.repository.ProveedorRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.CuentaProveedorService;
import org.gestionComercio.util.CurrencyUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Cualquier excepción revierte juntos el movimiento de la cuenta y el de la caja. */
@Service
@RequiredArgsConstructor
@Transactional(rollbackFor = Exception.class)
public class CuentaProveedorServiceImpl implements CuentaProveedorService {

    /** Deja lugar en la descripción para "Pago (forma): " y "Deuda anterior: ". */
    static final int DETALLE_MAX = 200;

    static final int MOTIVO_MAX = MovimientoProveedor.DESCRIPCION_MAX;

    private static final BigDecimal IMPORTE_MAXIMO = new BigDecimal("9999999999.99");

    private final MovimientoProveedorRepository movimientoRepository;
    private final ProveedorRepository proveedorRepository;
    private final CajaRepository cajaRepository;
    private final MovimientoCajaRepository movimientoCajaRepository;
    private final ProveedorMapper proveedorMapper;
    private final SesionUsuario sesionUsuario;

    @Transactional(readOnly = true)
    @Override
    public List<ProveedorDto> listarProveedores() {
        sesionUsuario.requerirPermiso(PermisoCodigo.CUENTA_PROVEEDOR_VER);
        return proveedorMapper.toDtoList(proveedorRepository.buscar("", "", null));
    }

    @Transactional(readOnly = true)
    @Override
    public CuentaProveedorDto cuenta(Long proveedorId) {

        sesionUsuario.requerirPermiso(PermisoCodigo.CUENTA_PROVEEDOR_VER);

        if (proveedorId == null) {
            throw new BusinessException("Debe indicar el proveedor.");
        }

        if (!proveedorRepository.existsById(proveedorId)) {
            throw new EntityNotFoundException("No existe un proveedor con ID: " + proveedorId);
        }

        List<MovimientoProveedor> movimientos = movimientoRepository.findHistorial(proveedorId);
        Set<Long> anulados = ImputacionProveedor.anulados(movimientos);
        Map<MovimientoProveedor, BigDecimal> pendientes = ImputacionProveedor.pendientes(movimientos);

        List<MovimientoProveedorDto> dtos = new ArrayList<>();
        BigDecimal saldo = BigDecimal.ZERO;

        for (MovimientoProveedor m : movimientos) {
            saldo = saldo.add(m.getImporte());
            dtos.add(new MovimientoProveedorDto(m.getId(), m.getTipo(), m.getFecha(), m.getDescripcion(),
                    m.getImporte(), m.getVencimiento(), m.getFormaPago(), m.getCaja() != null,
                    anulados.contains(m.getId()), pendientes.get(m), saldo,
                    m.getUsuario().getNombre() + " " + m.getUsuario().getApellido()));
        }

        LocalDate hoy = LocalDate.now();
        BigDecimal vencido = BigDecimal.ZERO;
        LocalDate proximo = null;

        for (Map.Entry<MovimientoProveedor, BigDecimal> deuda : pendientes.entrySet()) {

            LocalDate vencimiento = deuda.getKey().getVencimiento();

            if (vencimiento == null || deuda.getValue().signum() == 0) {
                continue;
            }

            if (vencimiento.isBefore(hoy)) {
                vencido = vencido.add(deuda.getValue());
            } else if (proximo == null || vencimiento.isBefore(proximo)) {
                proximo = vencimiento;
            }
        }

        return new CuentaProveedorDto(saldo, vencido, proximo, dtos);
    }

    @Override
    public void registrarPago(Long proveedorId, BigDecimal importe, FormaPago formaPago, String observacion) {

        sesionUsuario.requerirPermiso(PermisoCodigo.CUENTA_PROVEEDOR_REGISTRAR_PAGO);

        validarImporte(importe);

        if (formaPago == null) {
            throw new BusinessException("Debe indicar la forma de pago.");
        }

        if (formaPago == FormaPago.CUENTA_CORRIENTE || formaPago == FormaPago.CREDITO_DEVOLUCION) {
            throw new BusinessException("Un pago a un proveedor no se puede hacer con "
                    + formaPago.getDescripcion().toLowerCase() + ".");
        }

        String detalle = validarDetalle(observacion);
        Proveedor proveedor = paraModificar(proveedorId);
        Usuario usuario = sesionUsuario.getUsuario();
        Caja caja = formaPago == FormaPago.EFECTIVO ? cajaParaPago(importe, usuario) : null;

        MovimientoProveedor pago = movimientoRepository.save(MovimientoProveedor.pago(proveedor, importe, formaPago,
                caja, "Pago (" + formaPago.getDescripcion() + ")" + (detalle == null ? "" : ": " + detalle), usuario));

        if (caja != null) {
            moverCaja(pago, caja, TipoMovimientoCaja.PAGO_PROVEEDOR, "Pago a proveedor: ");
        }
    }

    @Override
    public void registrarDeudaAnterior(Long proveedorId, BigDecimal importe, LocalDate vencimiento, String detalle) {

        sesionUsuario.requerirPermiso(PermisoCodigo.CUENTA_PROVEEDOR_REGISTRAR_PAGO);

        validarImporte(importe);

        String descripcion = Optional.ofNullable(validarDetalle(detalle)).orElseThrow(() ->
                new BusinessException("Indique de qué es la deuda, por ejemplo el número de factura."));

        movimientoRepository.save(MovimientoProveedor.deudaAnterior(paraModificar(proveedorId), importe, vencimiento,
                "Deuda anterior: " + descripcion, sesionUsuario.getUsuario()));
    }

    @Override
    public void anular(Long movimientoId, String motivo) {

        sesionUsuario.requerirPermiso(PermisoCodigo.CUENTA_PROVEEDOR_ANULAR);

        if (movimientoId == null) {
            throw new BusinessException("Debe indicar el movimiento a anular.");
        }

        if (motivo == null || motivo.isBlank()) {
            throw new BusinessException("Debe indicar el motivo de la anulación.");
        }

        if (motivo.trim().length() > MOTIVO_MAX) {
            throw new BusinessException("El motivo no puede superar los " + MOTIVO_MAX + " caracteres.");
        }

        MovimientoProveedor original = movimientoRepository.findParaAnular(movimientoId).orElseThrow(() ->
                new EntityNotFoundException("No existe un movimiento de proveedor con ID: " + movimientoId));

        if (original.getTipo() == TipoMovimientoProveedor.COMPRA) {
            throw new BusinessException("La compra se anula desde el listado de compras: así también se corrige "
                    + "el stock.");
        }

        if (original.getTipo().anulacion() == null) {
            throw new BusinessException("Una anulación no se puede anular.");
        }

        // Bloquea al proveedor antes de controlar que no esté anulado: dos anulaciones a la vez van de a una.
        paraModificar(original.getProveedor().getId());

        if (movimientoRepository.existsByMovimientoAnuladoId(movimientoId)) {
            throw new BusinessException("\"" + original.getDescripcion() + "\" ya está anulado.");
        }

        Usuario usuario = sesionUsuario.getUsuario();

        // Primero la caja: si no hay dónde reintegrar el efectivo, no se anula nada.
        Caja caja = original.getCaja() == null ? null : cajaParaReintegro(original.getCaja(), usuario);

        MovimientoProveedor anulacion = movimientoRepository.save(MovimientoProveedor.anular(original,
                recortar("Anulación de " + original.getDescripcion() + ": " + motivo.trim()), usuario));

        if (caja != null) {
            moverCaja(anulacion, caja, TipoMovimientoCaja.ANULACION_PAGO_PROVEEDOR, "Anulación de pago a proveedor: ");
        }
    }

    // ------------------------------------------------------------------

    private void moverCaja(MovimientoProveedor movimiento, Caja caja, TipoMovimientoCaja tipo, String prefijo) {
        movimientoCajaRepository.save(MovimientoCaja.builder()
                .fecha(movimiento.getFecha())
                .tipo(tipo)
                .descripcion(recortar(prefijo + movimiento.getProveedor().getRazonSocial()))
                .importe(movimiento.getImporte().abs())
                .caja(caja)
                .usuario(movimiento.getUsuario())
                .build());
    }

    private Optional<Caja> cajaAbierta(Usuario usuario) {
        return cajaRepository.findFirstByUsuarioIdAndEstadoCajaOrderByFechaAperturaDesc(
                usuario.getId(), EstadoCaja.ABIERTA);
    }

    private Caja cajaParaPago(BigDecimal importe, Usuario usuario) {

        Caja caja = cajaAbierta(usuario).orElseThrow(() -> new BusinessException(
                "Para pagar en efectivo debe tener una caja abierta. Abra la caja o elija otra forma de pago."));

        BigDecimal saldo = VentaServiceImpl.saldo(caja, movimientoCajaRepository);

        if (importe.compareTo(saldo) > 0) {
            throw new BusinessException("No hay efectivo suficiente en caja para el pago: importe "
                    + CurrencyUtils.format(importe) + ", saldo en caja " + CurrencyUtils.format(saldo) + ".");
        }

        return caja;
    }

    private Caja cajaParaReintegro(Caja original, Usuario usuario) {
        return original.getEstadoCaja() == EstadoCaja.ABIERTA ? original
                : cajaAbierta(usuario).orElseThrow(() -> new BusinessException("El pago se hizo en efectivo y su "
                        + "caja ya está cerrada. Abra una caja para registrar el reintegro del efectivo."));
    }

    private Proveedor paraModificar(Long proveedorId) {

        if (proveedorId == null) {
            throw new BusinessException("Debe indicar el proveedor.");
        }

        return proveedorRepository.findParaModificar(proveedorId).orElseThrow(() ->
                new EntityNotFoundException("No existe un proveedor con ID: " + proveedorId));
    }

    private static void validarImporte(BigDecimal importe) {

        if (importe == null || importe.signum() <= 0) {
            throw new BusinessException("El importe debe ser mayor que cero.");
        }

        if (importe.stripTrailingZeros().scale() > 2) {
            throw new BusinessException("El importe admite como máximo 2 decimales.");
        }

        if (importe.compareTo(IMPORTE_MAXIMO) > 0) {
            throw new BusinessException("El importe supera el máximo permitido.");
        }
    }

    /** @return el texto recortado, o null si está vacío */
    private static String validarDetalle(String texto) {

        String recortado = Objects.toString(texto, "").trim();

        if (recortado.length() > DETALLE_MAX) {
            throw new BusinessException("El detalle no puede superar los " + DETALLE_MAX + " caracteres.");
        }

        return recortado.isEmpty() ? null : recortado;
    }

    private static String recortar(String texto) {
        return texto.length() <= MOTIVO_MAX ? texto : texto.substring(0, MOTIVO_MAX - 1) + "…";
    }

}
