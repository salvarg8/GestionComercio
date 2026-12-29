package org.gestionComercio.importacion;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Las columnas que se reconocen en una planilla de productos, en el orden de la planilla modelo. */
public enum ColumnaProductos {

    CODIGO("Código", "Código interno, único. Obligatorio en los productos nuevos.", "Código interno"),
    CODIGO_BARRAS("Código de barras", "Opcional. Con formato de texto, para no perder los ceros de adelante.",
            "EAN"),
    NOMBRE("Nombre", "Obligatorio en los productos nuevos.", "Producto"),
    DESCRIPCION("Descripción", "Opcional."),
    CATEGORIA("Categoría", "Obligatoria en los productos nuevos.", "Rubro"),
    MARCA("Marca", "Obligatoria en los productos nuevos."),
    PROVEEDOR("Proveedor", "Razón social. Obligatorio en los productos nuevos."),
    PRECIO_COMPRA("Precio de compra", "Vacío en un producto nuevo: cero.", "Costo", "Precio de costo"),
    PRECIO_VENTA("Precio de venta", "Obligatorio en los productos nuevos.", "Precio"),
    UNIDAD("Unidad de medida", "Unidad, Kilogramo, Litro, Metro, Caja, etc. Vacío en un producto nuevo: la de "
            + "Parámetros del sistema.", "Unidad"),
    IVA("IVA", "21, 10,5, 27 o Exento. Vacío en un producto nuevo: 21."),
    MANEJA_STOCK("Maneja stock", "Sí o No. Vacío en un producto nuevo: Sí."),
    STOCK_MINIMO("Stock mínimo", "Vacío en un producto nuevo: cero."),
    VENDER_SIN_STOCK("Vender sin stock", "Sí o No. Vacío en un producto nuevo: lo de Parámetros del sistema."),
    CODIGO_BALANZA("Código de balanza", "Opcional. El número del producto en la balanza."),
    STOCK_INICIAL("Stock inicial", "Sólo para los productos nuevos: entra como movimiento de stock.", "Stock");

    private final String titulo;
    private final String ayuda;
    private final List<String> otrosTitulos;

    ColumnaProductos(String titulo, String ayuda, String... otrosTitulos) {
        this.titulo = titulo;
        this.ayuda = ayuda;
        this.otrosTitulos = List.of(otrosTitulos);
    }

    public String getTitulo() {
        return titulo;
    }

    public String getAyuda() {
        return ayuda;
    }

    /** La columna con ese título, sin distinguir mayúsculas, acentos ni signos ("CODIGO *" es "Código"). */
    public static Optional<ColumnaProductos> deTitulo(String texto) {

        String buscado = simplificar(texto);

        for (ColumnaProductos columna : values()) {
            if (simplificar(columna.titulo).equals(buscado)
                    || columna.otrosTitulos.stream().anyMatch(t -> simplificar(t).equals(buscado))) {
                return Optional.of(columna);
            }
        }

        return Optional.empty();
    }

    /** Minúsculas, sin acentos ni signos y con un solo espacio entre palabras. */
    static String simplificar(String texto) {
        return Normalizer.normalize(texto == null ? "" : texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9%]+", " ")
                .trim();
    }

}
