package org.gestionComercio.enums;

import org.gestionComercio.util.CantidadUtils;

import java.math.BigDecimal;

public enum TipoPromocion implements Descriptible {

    PORCENTAJE("Porcentaje de descuento"),
    LLEVA_PAGA("Lleva y paga (2x1, 3x2)"),
    SEGUNDA_UNIDAD("Descuento en la segunda unidad");

    private final String descripcion;

    TipoPromocion(String descripcion) {
        this.descripcion = descripcion;
    }

    @Override
    public String getDescripcion() {
        return descripcion;
    }

    /** true si el descuento es un porcentaje; false si es por unidades que se llevan y se pagan. */
    public boolean usaPorcentaje() {
        return this != LLEVA_PAGA;
    }

    /** El beneficio en pocas palabras: "20 % de descuento", "3x2", "2.ª unidad al 50 % de descuento". */
    public String beneficio(BigDecimal porcentaje, Integer lleva, Integer paga) {
        return switch (this) {
            case PORCENTAJE -> CantidadUtils.formatear(porcentaje) + " % de descuento";
            case LLEVA_PAGA -> lleva + "x" + paga;
            case SEGUNDA_UNIDAD -> "2.ª unidad con " + CantidadUtils.formatear(porcentaje) + " % de descuento";
        };
    }

    @Override
    public String toString() {
        return descripcion;
    }

}
