package org.gestionComercio.service;

import org.gestionComercio.dto.cuentaproveedor.CuentaProveedorDto;
import org.gestionComercio.dto.proveedor.ProveedorDto;
import org.gestionComercio.enums.FormaPago;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Cuenta corriente de los proveedores: lo que el comercio les debe.
 *
 * <p>Cada proveedor tiene un libro de movimientos y su saldo es la suma de
 * los importes. Las compras en cuenta corriente suman deuda al registrarlas
 * ({@link CompraService}). Los pagos son contra el saldo total y cubren
 * primero la deuda que vence antes; una sin vencimiento se ordena por su
 * fecha. Lo que se paga de más queda a favor para las próximas compras.
 */
public interface CuentaProveedorService {

    /** Todos, también los dados de baja, que pueden tener deuda. Requiere CUENTA_PROVEEDOR_VER. */
    List<ProveedorDto> listarProveedores();

    /** Requiere CUENTA_PROVEEDOR_VER. */
    CuentaProveedorDto cuenta(Long proveedorId);

    /**
     * Registra un pago total o parcial. En efectivo es un egreso de la caja
     * abierta del usuario, que tiene que alcanzar; con otra forma de pago no
     * mueve la caja. Requiere CUENTA_PROVEEDOR_REGISTRAR_PAGO.
     *
     * @param observacion opcional
     */
    void registrarPago(Long proveedorId, BigDecimal importe, FormaPago formaPago, String observacion);

    /**
     * Carga lo que se le debía al proveedor antes de llevar su cuenta. No
     * mueve la caja ni el stock. Requiere CUENTA_PROVEEDOR_REGISTRAR_PAGO.
     *
     * @param vencimiento opcional
     * @param detalle     obligatorio (por ejemplo, el número de factura)
     */
    void registrarDeudaAnterior(Long proveedorId, BigDecimal importe, LocalDate vencimiento, String detalle);

    /**
     * Anula un pago o una deuda anterior con un movimiento opuesto; nada se
     * borra. El efectivo de un pago vuelve a su caja si sigue abierta, o a la
     * del usuario. Las compras se anulan desde las compras.
     * Requiere CUENTA_PROVEEDOR_ANULAR.
     */
    void anular(Long movimientoId, String motivo);

}
