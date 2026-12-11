package org.gestionComercio.service;

import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.dto.venta.VentaDto;

/**
 * Cobros con QR de Mercado Pago: inicio, seguimiento y cancelación.
 *
 * <p>Cada cobro se guarda en la base antes de llamar a Mercado Pago, con una
 * referencia propia única que se envía como external_reference y como clave
 * de idempotencia. Así, si la llamada se corta, el intento queda registrado
 * (RESULTADO_DESCONOCIDO) y se puede volver a enviar sin duplicar la order.
 *
 * <p>Ninguna llamada a Mercado Pago ocurre dentro de una transacción de la
 * base. Los errores de Mercado Pago no se lanzan: quedan en el estado y el
 * mensaje del cobro devuelto.
 */
public interface CobroQrService {

    /**
     * Si en esta PC se puede cobrar con QR: la licencia incluye el módulo, los
     * cobros con QR están habilitados y la PC tiene una caja de Mercado Pago.
     * No controla la clave del token ni consulta a Mercado Pago. Requiere VENTA_CREAR.
     */
    boolean disponible();

    /**
     * Inicia el cobro de una venta todavía no registrada. Requiere VENTA_CREAR,
     * el módulo COBRO_QR y los cobros con QR habilitados.
     *
     * <p>Valida la venta y la caja como al registrarla y el stock actual (para
     * no cobrar una venta que después no se podría registrar), toma el precio actual
     * de cada producto y calcula los totales como la venta; esos precios e
     * importe quedan fijos en el cobro. La forma de pago es MERCADO_PAGO.
     *
     * @return el cobro: ESPERANDO_PAGO si Mercado Pago creó la order,
     *         RESULTADO_DESCONOCIDO si no se sabe, ERROR si la rechazó
     * @throws org.gestionComercio.exception.ValidationException si la venta no es válida
     * @throws org.gestionComercio.exception.BusinessException si falta la caja, la caja está
     *         bloqueada por efectivo, falta stock, el total es cero o Mercado Pago no está configurado
     */
    CobroQrDto iniciar(VentaDto venta);

    /**
     * Consulta el estado del cobro en Mercado Pago y lo actualiza. Si todavía
     * no se sabe si la order se creó, vuelve a enviarla con la misma
     * referencia. Un cobro que ya no cambia se devuelve sin consultar.
     * Requiere VENTA_CREAR.
     */
    CobroQrDto actualizar(Long cobroId);

    /**
     * Cancela en Mercado Pago un cobro que espera el pago. Requiere VENTA_CREAR.
     * Si Mercado Pago no lo confirma, el cobro sigue esperando el pago (con
     * el mensaje del error) y hay que volver a consultarlo.
     *
     * @throws org.gestionComercio.exception.BusinessException si el cobro no espera el pago o
     *         todavía no se sabe si Mercado Pago lo creó
     */
    CobroQrDto cancelar(Long cobroId);

    /** El cobro con sus renglones, sin consultar a Mercado Pago. Requiere VENTA_CREAR o VENTA_VER. */
    CobroQrDto obtener(Long cobroId);

    /**
     * Asocia la venta recién registrada al cobro acreditado. Se llama dentro de
     * la transacción que registra la venta: si el cobro ya tiene una venta (o
     * no está acreditado) lanza la excepción y la venta no se guarda. Requiere
     * VENTA_CREAR.
     *
     * @throws org.gestionComercio.exception.BusinessException si el cobro no está acreditado o
     *         ya tiene una venta
     * @throws org.springframework.transaction.IllegalTransactionStateException si no hay una
     *         transacción en curso
     */
    void vincularVenta(Long cobroId, Long ventaId);

}
