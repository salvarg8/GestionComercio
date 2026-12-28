package org.gestionComercio.dto.venta;

import org.gestionComercio.dto.arca.ComprobanteArcaDto;
import org.gestionComercio.enums.EstadoReembolso;
import org.gestionComercio.enums.FormaPago;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Una devolución registrada.
 *
 * @param usuario          nombre y apellido de quien la registró
 * @param subtotal         lo devuelto a los precios de la venta
 * @param importe          lo que le corresponde al cliente, con el descuento de la venta
 * @param reintegros       cómo se le devolvió
 * @param notaCredito      la nota de crédito parcial; null si la venta no se facturó
 * @param estadoReembolso  cómo va el reembolso por Mercado Pago; null si no corresponde
 * @param mensajeReembolso el último problema con el reembolso, o null
 */
public record DevolucionDto(
        Long id,
        Long ventaId,
        LocalDateTime fecha,
        String motivo,
        String usuario,
        BigDecimal subtotal,
        BigDecimal importe,
        List<Renglon> renglones,
        List<PagoVentaDto> reintegros,
        ComprobanteArcaDto notaCredito,
        EstadoReembolso estadoReembolso,
        String mensajeReembolso) {

    /** Lo devuelto de un renglón de la venta. */
    public record Renglon(Long detalleVentaId, String producto, BigDecimal cantidad, BigDecimal importe,
                          boolean reingresaStock) {
    }

    /** Lo reintegrado con esa forma de pago; cero si no se usó. */
    public BigDecimal reintegradoCon(FormaPago forma) {
        return reintegros.stream()
                .filter(r -> r.formaPago() == forma)
                .map(PagoVentaDto::importe)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** "Efectivo + Transferencia"; vacío si no hubo nada que devolver. */
    public String reintegrosDescripcion() {
        return reintegros.stream()
                .map(r -> r.formaPago().getDescripcion())
                .collect(Collectors.joining(" + "));
    }

    /** @return true si falta que Mercado Pago devuelva el dinero */
    public boolean faltaReembolsar() {
        return estadoReembolso != null && estadoReembolso != EstadoReembolso.DEVUELTO;
    }

}
