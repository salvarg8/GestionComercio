package org.gestionComercio.dto.venta;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.gestionComercio.dto.BaseDto;
import org.gestionComercio.enums.UnidadMedida;

import java.math.BigDecimal;

/**
 * Renglón de una venta. Para registrarla sólo se informan el producto y la
 * cantidad: el precio unitario lo toma el servicio del producto y el subtotal
 * lo calcula él; el resto de los campos se completan al leerla.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class DetalleVentaDto extends BaseDto {

    private Long productoId;

    private String productoCodigo;

    private String productoNombre;

    private UnidadMedida productoUnidadMedida;

    private BigDecimal cantidad;

    /**
     * Precio del producto al momento de la venta. Al registrar es el que se
     * mostró: con una lista de precios, si no coincide con el que corresponde
     * ahora, la venta no se registra. Con null no se controla.
     */
    private BigDecimal precioUnitario;

    /**
     * Sólo al registrar: el importe que trae la etiqueta de balanza con la que
     * se cargó el renglón, que pasa a ser su subtotal. La cantidad tiene que
     * ser la que corresponde a ese importe con el precio actual.
     */
    private BigDecimal importeEtiqueta;

    /** Lo que se cobra: cantidad × precio unitario (o el importe de la etiqueta de balanza) menos la promoción. */
    private BigDecimal subtotal;

    /** Nombre de la promoción que se aplicó; null si no hubo. */
    private String promocion;

    /**
     * Lo que descontó la promoción (cero si no hubo). Al registrar es lo que
     * se le mostró al cliente: si no coincide con lo que corresponde ahora, la
     * venta no se registra. Con null no se controla.
     */
    private BigDecimal descuentoPromocion;

    /** true si tiene una promoción aplicada. */
    public boolean conPromocion() {
        return promocion != null && descuentoPromocion != null && descuentoPromocion.signum() > 0;
    }

    /** Lo que valdría el renglón sin la promoción. */
    public BigDecimal subtotalSinPromocion() {
        return conPromocion() ? subtotal.add(descuentoPromocion) : subtotal;
    }

}
