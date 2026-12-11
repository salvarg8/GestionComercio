package org.gestionComercio.service;

import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.dto.venta.VentaDto;

import java.util.Collection;
import java.util.List;

/**
 * Cobros con QR de Mercado Pago: inicio, seguimiento, cancelación y
 * resolución de los que quedaron pendientes o pagados sin venta.
 *
 * <p>Cada cobro se guarda en la base antes de llamar a Mercado Pago, con una
 * referencia propia única que se envía como external_reference y como clave
 * de idempotencia. Así, si la llamada se corta, el intento queda registrado
 * (RESULTADO_DESCONOCIDO) y se puede volver a enviar sin duplicar la order.
 *
 * <p>Ninguna llamada a Mercado Pago ocurre dentro de una transacción de la
 * base. Los errores de Mercado Pago no se lanzan: quedan en el estado y el
 * mensaje del cobro devuelto.
 *
 * <p>Un cobro está <em>sin resolver</em> mientras hay que seguir consultándolo
 * (creándose, con resultado desconocido, esperando el pago o con el reembolso
 * en proceso) o si está acreditado y todavía no tiene venta o su venta se
 * anuló: no desaparece hasta registrar su venta o reembolsarlo. Consultar, cancelar y reembolsar
 * funcionan desde cualquier PC (cada cobro conoce su caja de Mercado Pago),
 * aunque los cobros con QR se hayan deshabilitado después.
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
     * Requiere VENTA_CREAR o COBRO_QR_RESOLVER.
     */
    CobroQrDto actualizar(Long cobroId);

    /**
     * Cancela en Mercado Pago un cobro que espera el pago. Requiere VENTA_CREAR
     * o COBRO_QR_RESOLVER. Si Mercado Pago no lo confirma, el cobro sigue
     * esperando el pago (con el mensaje del error) y hay que volver a consultarlo.
     *
     * @throws org.gestionComercio.exception.BusinessException si el cobro no espera el pago o
     *         todavía no se sabe si Mercado Pago lo creó
     */
    CobroQrDto cancelar(Long cobroId);

    /**
     * El cobro con sus renglones, sin consultar a Mercado Pago. Requiere VENTA_CREAR, VENTA_VER o
     * COBRO_QR_RESOLVER.
     */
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

    // ------------------------------------------------------------------
    // Recuperación (COM50)
    // ------------------------------------------------------------------

    /**
     * Los cobros sin resolver, del más antiguo al más reciente, sin consultar a
     * Mercado Pago (sin renglones). Requiere COBRO_QR_RESOLVER o VENTA_CREAR.
     */
    List<CobroQrDto> listarSinResolver();

    /**
     * Vuelve a consultar en Mercado Pago los cobros que esperan el pago o el
     * reembolso, de cualquier PC, y devuelve los que siguen sin resolver. Lo
     * usa la recuperación al iniciar y mientras la aplicación está abierta.
     *
     * <p>No vuelve a enviar los cobros de los que no se sabe si Mercado Pago
     * creó la order: hacerlo crearía un cobro nuevo en la caja si el anterior
     * no existía. Ésos se resuelven a mano ({@link #actualizar} o {@link #descartar}).
     * Una falla con un cobro no corta la consulta de los demás; si esta PC no
     * puede consultar a Mercado Pago (sin módulo, token o clave), sólo lista.
     * Requiere COBRO_QR_RESOLVER o VENTA_CREAR.
     *
     * @param excluidos cobros que no se consultan (los que esta PC ya está siguiendo)
     */
    List<CobroQrDto> actualizarPendientes(Collection<Long> excluidos);

    /**
     * Pide a Mercado Pago el reembolso total de un cobro pagado sin venta o
     * cuya venta se anuló. Requiere COBRO_QR_RESOLVER; el de una venta anulada
     * también lo puede pedir quien tiene VENTA_ANULAR.
     *
     * <p>Antes de llamar, marca el cobro como reembolso en proceso: desde ese
     * momento no se puede registrar su venta, y si dos PC lo intentan a la vez
     * sólo una pide el reembolso. Un reintento (con el reembolso en proceso,
     * como lo deja la anulación de la venta) repite el pedido con la misma
     * clave de idempotencia. Si Mercado Pago lo rechaza, el cobro vuelve a
     * estar acreditado (sin venta o con la venta anulada), con el motivo, y
     * sigue sin resolver hasta que se reembolse.
     *
     * @throws org.gestionComercio.exception.BusinessException si el cobro tiene una venta
     *         vigente (se reembolsa al anularla), no está acreditado, u otra PC acaba de
     *         registrar su venta
     */
    CobroQrDto reembolsar(Long cobroId);

    /**
     * Da por no cobrado un cobro del que nunca se supo si Mercado Pago creó la
     * order, una vez vencido (quien lo descarta lo verificó en Mercado Pago por
     * su referencia). Queda como ERROR, con quién y cuándo lo descartó.
     * Requiere COBRO_QR_RESOLVER.
     *
     * @throws org.gestionComercio.exception.BusinessException si se sabe si la order existe
     *         o todavía no venció
     */
    CobroQrDto descartar(Long cobroId);

}
