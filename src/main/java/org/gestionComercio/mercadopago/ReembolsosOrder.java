package org.gestionComercio.mercadopago;

import org.gestionComercio.enums.EstadoReembolso;

import java.math.BigDecimal;
import java.util.List;

/**
 * El pago de una order y los reembolsos que Mercado Pago ya recibió.
 *
 * @param pagoId     identificador del pago (PAY…), que pide el reembolso parcial
 * @param importe    lo que se cobró
 * @param reembolsos los reembolsos de la order, hechos o en proceso
 */
public record ReembolsosOrder(String pagoId, BigDecimal importe, List<Reembolso> reembolsos) {

    /**
     * @param id     identificador del reembolso (REF…)
     * @param estado {@link EstadoReembolso#EN_PROCESO}, {@link EstadoReembolso#DEVUELTO} o
     *               {@link EstadoReembolso#RECHAZADO}
     */
    public record Reembolso(String id, BigDecimal importe, EstadoReembolso estado) {
    }

}
