package org.gestionComercio.service;

import org.gestionComercio.dto.venta.CreditoDevolucion;
import org.gestionComercio.dto.venta.DevolucionDto;
import org.gestionComercio.dto.venta.NuevaDevolucion;

/** Devolución de parte de una venta, y cambio de productos. */
public interface DevolucionService {

    /**
     * Registra lo que un cliente devuelve de una venta, sin modificar la venta:
     * reingresa al stock lo que corresponda, devuelve el dinero según cómo se
     * pagó y, si la venta está facturada, deja pendiente de CAE la nota de
     * crédito parcial.
     *
     * <ul>
     *   <li>Efectivo: egreso de la caja de la venta si sigue abierta, o de la
     *       del usuario. Una venta hecha sin caja no mueve ninguna.</li>
     *   <li>Cuenta corriente: descuenta la deuda del cliente.</li>
     *   <li>Cobro con QR: deja pendiente el reembolso parcial, que se pide
     *       después con {@link #reembolsar}.</li>
     *   <li>Otras: se devuelve por fuera del sistema.</li>
     *   <li>Cambio: queda como crédito para pagar otra venta.</li>
     * </ul>
     *
     * Requiere VENTA_DEVOLVER.
     *
     * @throws org.gestionComercio.exception.BusinessException si se devuelve más de
     *         lo que queda de la venta, está anulada, su factura no está autorizada
     *         o no hay efectivo suficiente en la caja
     */
    DevolucionDto registrar(NuevaDevolucion pedido);

    /**
     * Pide a Mercado Pago el reembolso de una devolución, o consulta cómo va si
     * ya lo recibió. Se puede repetir: antes de pedirlo mira los reembolsos que
     * Mercado Pago ya tiene, para no devolver dos veces. No se llama dentro de
     * una transacción.
     *
     * <p>Requiere VENTA_DEVOLVER o COBRO_QR_RESOLVER.
     *
     * @return la devolución con el estado de su reembolso
     */
    DevolucionDto reembolsar(Long devolucionId);

    /**
     * Lo que queda a favor del cliente de una devolución hecha para un cambio.
     * Requiere VENTA_CREAR.
     *
     * @throws org.gestionComercio.exception.BusinessException si no tiene saldo a favor
     */
    CreditoDevolucion credito(Long devolucionId);

}
