package org.gestionComercio.dto.cuentacorriente;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.gestionComercio.enums.FormaPago;

import java.math.BigDecimal;

/**
 * Datos de un pago de un cliente a su cuenta corriente.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PagoCuentaCorrienteDto {

    private Long clienteId;

    /** Lo que paga, mayor que cero y con hasta dos decimales. Puede superar la deuda. */
    private BigDecimal importe;

    /** Cualquiera menos cuenta corriente. */
    private FormaPago formaPago;

    /** Opcional: se agrega a la descripción del movimiento (por ejemplo, el número de operación). */
    private String observacion;

}
