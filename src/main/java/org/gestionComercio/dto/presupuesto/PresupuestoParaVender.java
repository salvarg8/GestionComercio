package org.gestionComercio.dto.presupuesto;

import org.gestionComercio.dto.producto.ProductoDto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Lo que necesita el punto de venta para cargar un presupuesto.
 *
 * @param renglones     los productos que se pueden vender
 * @param noDisponibles nombre de los productos que se dieron de baja y no se cargan
 */
public record PresupuestoParaVender(PresupuestoDto presupuesto, List<Renglon> renglones,
                                    List<String> noDisponibles) {

    public record Renglon(ProductoDto producto, BigDecimal cantidad) {
    }

}
