package org.gestionComercio.enums;

import java.math.BigDecimal;

/**
 * Unidad en la que se mide el stock y se venden los productos. Las unidades
 * fraccionables (kilo, litro, metro) admiten cantidades con decimales, por
 * ejemplo 0,750 kg; el resto sólo admite cantidades enteras.
 *
 * <p>Las unidades de peso, volumen y longitud se pueden convertir entre sí
 * dentro de su misma magnitud (250 g = 0,25 kg).
 */
public enum UnidadMedida implements Descriptible {

    UNIDAD("Unidad", "u", false, null, 1),
    CAJA("Caja", "caja", false, null, 1),
    PAQUETE("Paquete", "paq.", false, null, 1),
    BOLSA("Bolsa", "bolsa", false, null, 1),
    KILOGRAMO("Kilogramo", "kg", true, Magnitud.PESO, 1000),
    GRAMO("Gramo", "g", false, Magnitud.PESO, 1),
    LITRO("Litro", "l", true, Magnitud.VOLUMEN, 1000),
    MILILITRO("Mililitro", "ml", false, Magnitud.VOLUMEN, 1),
    METRO("Metro", "m", true, Magnitud.LONGITUD, 100),
    CENTIMETRO("Centímetro", "cm", false, Magnitud.LONGITUD, 1),
    ROLLO("Rollo", "rollo", false, null, 1);

    /** Qué mide una unidad convertible. */
    public enum Magnitud {
        PESO, VOLUMEN, LONGITUD
    }

    private final String descripcion;

    private final String abreviatura;

    private final boolean fraccionable;

    /** Null en las unidades de conteo (unidad, caja, paquete...), que no se convierten. */
    private final Magnitud magnitud;

    /** Cuántas unidades mínimas de la magnitud contiene (kilo = 1000 gramos). */
    private final int factor;

    UnidadMedida(String descripcion, String abreviatura, boolean fraccionable, Magnitud magnitud, int factor) {
        this.descripcion = descripcion;
        this.abreviatura = abreviatura;
        this.fraccionable = fraccionable;
        this.magnitud = magnitud;
        this.factor = factor;
    }

    @Override
    public String getDescripcion() {
        return descripcion;
    }

    /** Abreviatura para mostrar junto a una cantidad o un precio: "kg", "l", "m". */
    public String getAbreviatura() {
        return abreviatura;
    }

    /** @return true si admite cantidades con decimales. */
    public boolean isFraccionable() {
        return fraccionable;
    }

    /** @return la magnitud, o null si es una unidad de conteo */
    public Magnitud getMagnitud() {
        return magnitud;
    }

    /** @return true si una cantidad en esta unidad se puede expresar en {@code destino}. */
    public boolean convertibleA(UnidadMedida destino) {
        return this == destino || (magnitud != null && destino != null && magnitud == destino.magnitud);
    }

    /**
     * Expresa la cantidad en otra unidad de la misma magnitud: 250 g en
     * kilogramos da 0,25. El resultado es exacto (los factores son potencias de diez).
     *
     * @throws IllegalArgumentException si las unidades no son convertibles
     */
    public BigDecimal convertir(BigDecimal cantidad, UnidadMedida destino) {

        if (this == destino) {
            return cantidad;
        }

        if (!convertibleA(destino)) {
            throw new IllegalArgumentException("No se puede pasar de " + descripcion.toLowerCase()
                    + " a " + (destino == null ? "otra unidad" : destino.descripcion.toLowerCase()) + ".");
        }

        BigDecimal convertida = cantidad.multiply(BigDecimal.valueOf(factor))
                .divide(BigDecimal.valueOf(destino.factor))
                .stripTrailingZeros();

        return convertida.scale() < 0 ? convertida.setScale(0) : convertida;
    }

    @Override
    public String toString() {
        return descripcion;
    }

}
