package org.gestionComercio.service.impl;

import lombok.RequiredArgsConstructor;
import org.gestionComercio.entity.MovimientoCuentaCorriente;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.entity.Venta;
import org.gestionComercio.enums.EstadoVenta;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.TipoMovimientoCuentaCorriente;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.repository.MovimientoCuentaCorrienteRepository;
import org.gestionComercio.repository.VentaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Lo que las ventas y los pagos hacen en el libro de cuenta corriente de un
 * cliente: una venta en cuenta corriente suma deuda, su anulación la descuenta
 * y, después de cada cambio, lo pagado se vuelve a imputar a las deudas.
 *
 * <p>Corre dentro de la transacción de quien lo llama (ventas o cuenta
 * corriente), que es quien controla los permisos. Quien llama bloquea al
 * cliente antes ({@code ClienteRepository.findParaModificar}): así las
 * operaciones de un mismo cliente se imputan de a una.
 *
 * <p>Imputar actualiza las ventas con una consulta que vacía el contexto de
 * persistencia: las entidades cargadas antes quedan desconectadas.
 */
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
class LibroCuentaCorriente {

    private final MovimientoCuentaCorrienteRepository movimientoRepository;
    private final VentaRepository ventaRepository;

    /**
     * Carga a la cuenta del cliente una venta en cuenta corriente recién
     * guardada y la imputa: si el cliente tenía saldo a favor que la cubre,
     * queda PAGADA. Una venta de importe cero no suma deuda y no se carga.
     *
     * @param descripcion la referencia del comprobante
     */
    void cargarVenta(Venta venta, String descripcion, Usuario usuario) {

        if (venta.getFormaPago() != FormaPago.CUENTA_CORRIENTE || venta.getTotal().signum() == 0) {
            return;
        }

        movimientoRepository.save(crear(() -> MovimientoCuentaCorriente.venta(venta, descripcion, usuario)));

        imputar(venta.getCliente().getId(), usuario);
    }

    /**
     * Descuenta de la cuenta del cliente la deuda de una venta que se está
     * anulando y vuelve a imputar: lo que se había pagado de ella cubre las
     * deudas siguientes o queda como saldo a favor. Si la venta no sumó deuda
     * (no es en cuenta corriente, o fue de importe cero) no hace nada.
     *
     * @param descripcion "Anulación de venta Ticket N° …: motivo"
     */
    void anularVenta(Venta venta, String descripcion, Usuario usuario) {

        MovimientoCuentaCorriente deuda = movimientoRepository
                .findByVentaIdAndTipo(venta.getId(), TipoMovimientoCuentaCorriente.VENTA)
                .orElse(null);

        if (deuda == null) {
            return;
        }

        // La venta se anula una sola vez (la bloquea quien llama), y la base no deja anular dos veces un movimiento.
        movimientoRepository.save(crear(() -> MovimientoCuentaCorriente.anular(deuda, descripcion, usuario)));

        imputar(deuda.getCliente().getId(), usuario);
    }

    /**
     * Descuenta de la deuda de la venta lo que el cliente devolvió y vuelve a
     * imputar: si ya la había pagado, queda como saldo a favor.
     */
    void devolver(Venta venta, BigDecimal importe, String descripcion, Usuario usuario) {

        movimientoRepository.save(
                crear(() -> MovimientoCuentaCorriente.devolucion(venta, importe, descripcion, usuario)));

        imputar(venta.getCliente().getId(), usuario);
    }

    /**
     * Imputa lo pagado a las deudas del cliente con el libro completo y deja
     * cada venta en cuenta corriente PAGADA si quedó cubierta o PENDIENTE si
     * no. Una venta anulada no se toca.
     */
    void imputar(Long clienteId, Usuario usuario) {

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

    /** Las fábricas del movimiento rechazan datos inválidos con IllegalArgumentException. */
    static MovimientoCuentaCorriente crear(Supplier<MovimientoCuentaCorriente> fabrica) {
        try {
            return fabrica.get();
        } catch (IllegalArgumentException e) {
            throw new BusinessException(e.getMessage());
        }
    }

}
