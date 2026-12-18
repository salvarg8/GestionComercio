package org.gestionComercio.dto.cuentacorriente;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.gestionComercio.dto.BaseDto;
import org.gestionComercio.enums.EstadoVenta;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.TipoMovimientoCuentaCorriente;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Vista de sólo lectura de un movimiento de la cuenta corriente de un cliente.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class MovimientoCuentaCorrienteDto extends BaseDto {

    private Long clienteId;

    private TipoMovimientoCuentaCorriente tipo;

    private LocalDateTime fecha;

    /** Con signo: positivo suma deuda, negativo la descuenta. */
    private BigDecimal importe;

    private String descripcion;

    /** La venta, en el movimiento de una venta y en su anulación. */
    private Long ventaId;

    /** Estado actual de la venta (pendiente o pagada según lo imputado), si el movimiento es de una venta. */
    private EstadoVenta ventaEstado;

    /** Con qué pagó el cliente; sólo en los pagos. */
    private FormaPago formaPago;

    /** La caja a la que ingresó el efectivo; sólo en los pagos en efectivo con caja. */
    private Long cajaId;

    /** El movimiento que éste anula; sólo en las anulaciones. */
    private Long movimientoAnuladoId;

    /** true si otro movimiento anuló a éste. */
    private boolean anulado;

    private Long usuarioId;

    /** Nombre y apellido del responsable. */
    private String usuarioNombreCompleto;

    /**
     * Saldo del cliente después de este movimiento: positivo si debe,
     * negativo si tiene saldo a favor. Sólo en el historial.
     */
    private BigDecimal saldo;

}
