package org.gestionComercio.dto.presupuesto;

import org.gestionComercio.dto.venta.DetalleVentaDto;
import org.gestionComercio.enums.EstadoPresupuesto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Un presupuesto leído.
 *
 * @param clienteId        null si no se identificó al cliente
 * @param clienteNombre    "Consumidor final" sin cliente
 * @param listaPrecios     la lista con que se calculó; null si se usó el precio de venta
 * @param descuento        incluye el redondeo del total
 * @param estado           el de hoy: VENCIDO si está pendiente y pasó su validez
 * @param ventaComprobante el de la venta en que se convirtió; null si no se convirtió
 * @param detalles         vacío en los listados
 */
public record PresupuestoDto(
        Long id,
        LocalDateTime fecha,
        LocalDate validoHasta,
        Long clienteId,
        String clienteNombre,
        String listaPrecios,
        String usuario,
        BigDecimal subtotal,
        BigDecimal descuento,
        BigDecimal total,
        String observaciones,
        EstadoPresupuesto estado,
        Long ventaId,
        String ventaComprobante,
        LocalDateTime fechaAnulacion,
        String motivoAnulacion,
        String usuarioAnulacion,
        List<DetalleVentaDto> detalles) {

    /** "Presupuesto N° 00000012". */
    public String titulo() {
        return titulo(id);
    }

    public static String titulo(Long id) {
        return "Presupuesto N° " + String.format("%08d", id);
    }

}
