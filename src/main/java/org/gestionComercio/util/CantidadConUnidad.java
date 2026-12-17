package org.gestionComercio.util;

import org.gestionComercio.enums.UnidadMedida;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cantidad escrita por el usuario, con unidad opcional: "2", "0,250",
 * "250g", "1,5 kg", "750 ml". Sin unidad se toma en la unidad del producto;
 * con unidad se convierte a la del producto si son de la misma magnitud
 * (250 g de un producto por kilo son 0,25 kg).
 *
 * @param valor  el número escrito
 * @param unidad la unidad escrita, o null si no se indicó
 */
public record CantidadConUnidad(BigDecimal valor, UnidadMedida unidad) {

    private static final Pattern FORMATO = Pattern.compile("(-?[0-9.,]+)\\s*([\\p{L}.]*)");

    /** Lo que se acepta después del número, en minúsculas y sin puntos. */
    private static final Map<String, UnidadMedida> SUFIJOS = Map.ofEntries(
            Map.entry("kg", UnidadMedida.KILOGRAMO),
            Map.entry("kgs", UnidadMedida.KILOGRAMO),
            Map.entry("kilo", UnidadMedida.KILOGRAMO),
            Map.entry("kilos", UnidadMedida.KILOGRAMO),
            Map.entry("g", UnidadMedida.GRAMO),
            Map.entry("gr", UnidadMedida.GRAMO),
            Map.entry("grs", UnidadMedida.GRAMO),
            Map.entry("gramo", UnidadMedida.GRAMO),
            Map.entry("gramos", UnidadMedida.GRAMO),
            Map.entry("l", UnidadMedida.LITRO),
            Map.entry("lt", UnidadMedida.LITRO),
            Map.entry("lts", UnidadMedida.LITRO),
            Map.entry("litro", UnidadMedida.LITRO),
            Map.entry("litros", UnidadMedida.LITRO),
            Map.entry("ml", UnidadMedida.MILILITRO),
            Map.entry("cc", UnidadMedida.MILILITRO),
            Map.entry("m", UnidadMedida.METRO),
            Map.entry("mt", UnidadMedida.METRO),
            Map.entry("mts", UnidadMedida.METRO),
            Map.entry("metro", UnidadMedida.METRO),
            Map.entry("metros", UnidadMedida.METRO),
            Map.entry("cm", UnidadMedida.CENTIMETRO));

    private static final String UNIDADES_ACEPTADAS = "kg, g, l, ml, m o cm";

    public CantidadConUnidad {
        Objects.requireNonNull(valor, "El valor es obligatorio.");
    }

    /**
     * Interpreta lo escrito.
     *
     * @return la cantidad, o null si el texto está vacío
     * @throws IllegalArgumentException con un mensaje para el usuario si no se entiende
     */
    public static CantidadConUnidad leer(String texto) {

        if (texto == null || texto.isBlank()) {
            return null;
        }

        Matcher matcher = FORMATO.matcher(texto.trim());

        if (!matcher.matches()) {
            throw new IllegalArgumentException("Ingrese una cantidad válida, por ejemplo 2, 0,250 o 250 g.");
        }

        BigDecimal valor;

        try {
            valor = NumberUtils.parseDecimal(matcher.group(1));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Ingrese una cantidad válida, por ejemplo 2, 0,250 o 250 g.");
        }

        String sufijo = matcher.group(2).replace(".", "").toLowerCase(Locale.ROOT);

        if (sufijo.isEmpty()) {
            return new CantidadConUnidad(valor, null);
        }

        UnidadMedida unidad = SUFIJOS.get(sufijo);

        if (unidad == null) {
            throw new IllegalArgumentException("No se reconoce la unidad \"" + matcher.group(2)
                    + "\". Use " + UNIDADES_ACEPTADAS + ".");
        }

        return new CantidadConUnidad(valor, unidad);
    }

    /**
     * Lee el texto y lo expresa en la unidad del producto.
     *
     * @param destino unidad del producto; null se toma como unidad
     * @return la cantidad, o null si el texto está vacío
     * @throws IllegalArgumentException si no se entiende o la unidad no corresponde al producto
     */
    public static BigDecimal leer(String texto, UnidadMedida destino) {
        CantidadConUnidad cantidad = leer(texto);
        return cantidad == null ? null : cantidad.en(destino);
    }

    /**
     * La cantidad en la unidad del producto.
     *
     * @param destino unidad del producto; null se toma como unidad
     * @throws IllegalArgumentException si la unidad escrita no es de la misma magnitud
     */
    public BigDecimal en(UnidadMedida destino) {

        UnidadMedida producto = destino == null ? UnidadMedida.UNIDAD : destino;

        if (unidad == null || unidad == producto) {
            return valor;
        }

        if (!unidad.convertibleA(producto)) {
            throw new IllegalArgumentException("El producto se vende por " + producto.getDescripcion().toLowerCase()
                    + ": no se puede indicar la cantidad en " + unidad.getAbreviatura() + ".");
        }

        return unidad.convertir(valor, producto);
    }
}
