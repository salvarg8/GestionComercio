package org.gestionComercio.etiqueta;

/**
 * Cómo se distribuye el contenido dentro de una etiqueta de las medidas
 * indicadas, de arriba hacia abajo: nombre, precio, barras y el número
 * legible. Los textos crecen o se achican con el alto de la etiqueta y las
 * barras ocupan el resto.
 *
 * <p>Es la única fuente de las reglas de legibilidad: la usan tanto la
 * validación de los formatos como la generación del PDF, así un formato que
 * se pudo guardar siempre se puede imprimir.
 *
 * <p>Todas las medidas públicas están en milímetros; los tamaños de letra, en puntos.
 */
public final class DisenoEtiqueta {

    public static final double PUNTOS_POR_MM = 72 / 25.4;

    /** Margen interno a cada lado de la etiqueta. */
    public static final double MARGEN_MM = 1.5;

    /**
     * Ancho mínimo de una barra (módulo). 0,25 mm es el 75 % del tamaño
     * nominal del EAN-13 (0,33 mm): por debajo, muchos lectores fallan.
     */
    public static final double MODULO_MINIMO_MM = 0.25;

    /** Ancho máximo de un módulo: más ancho no mejora la lectura y alarga el código. */
    static final double MODULO_MAXIMO_MM = 0.5;

    /** Alto mínimo de las barras para que se lean con un lector de mano. */
    public static final double ALTO_BARRAS_MINIMO_MM = 7;

    /** En etiquetas altas las barras no pasan de este alto y el contenido se centra. */
    static final double ALTO_BARRAS_MAXIMO_MM = 25;

    /**
     * Un punto de una impresora térmica de 203 dpi, la resolución más común.
     * En rollo térmico cada módulo mide una cantidad entera de puntos: si no,
     * la impresora redondea barras vecinas a anchos distintos y el código se
     * deforma.
     */
    static final double PUNTO_TERMICO_MM = 25.4 / 203;

    /** Con este alto útil los textos salen en su tamaño base. */
    private static final double ALTO_REFERENCIA_MM = 22;
    private static final double ESCALA_MINIMA = 0.8;
    private static final double ESCALA_MAXIMA = 1.8;

    private static final double NOMBRE_PT = 8;
    private static final double PRECIO_PT = 12;
    private static final double NUMERO_PT = 7;
    private static final double INTERLINEA = 1.2;
    private static final double SEPARACION_PT = 1.25;

    private final double anchoMm;
    private final double altoMm;
    private final boolean termico;
    private final double escala;

    private DisenoEtiqueta(double anchoMm, double altoMm, boolean termico) {
        this.anchoMm = anchoMm;
        this.altoMm = altoMm;
        this.termico = termico;
        this.escala = Math.max(ESCALA_MINIMA, Math.min(ESCALA_MAXIMA, altoUtilMm() / ALTO_REFERENCIA_MM));
    }

    /**
     * @param termico true para rollo de impresora térmica: el ancho de las
     *                barras se ajusta a los puntos de la impresora
     */
    public static DisenoEtiqueta de(double anchoMm, double altoMm, boolean termico) {
        return new DisenoEtiqueta(anchoMm, altoMm, termico);
    }

    // ------------------------------------------------------------------
    // Legibilidad
    // ------------------------------------------------------------------

    /** @return true si las barras alcanzan el alto mínimo para leerse */
    public boolean barrasLegibles() {
        return altoBarrasMm() >= ALTO_BARRAS_MINIMO_MM - 1e-9;
    }

    /**
     * @param modulos ancho del código en módulos, con las zonas blancas
     * @return true si el código entra con módulos de al menos {@link #MODULO_MINIMO_MM}
     */
    public boolean entra(int modulos) {
        return moduloMm(modulos) >= MODULO_MINIMO_MM - 1e-9;
    }

    /** @return true si el código entra en el ancho y las barras alcanzan el alto mínimo */
    public boolean legible(CodigoBarras codigo) {
        return barrasLegibles() && entra(codigo.getAnchoEnModulos());
    }

    /** Ancho mínimo de una etiqueta donde entra un código de esa cantidad de módulos. */
    public static double anchoMinimoMm(int modulos, boolean termico) {
        return modulos * moduloMinimoMm(termico) + 2 * MARGEN_MM;
    }

    /** Alto mínimo de una etiqueta para que las barras alcancen el alto mínimo. */
    public static double altoMinimoMm() {

        double alto = 2 * MARGEN_MM + ALTO_BARRAS_MINIMO_MM;

        while (!de(100, alto, false).barrasLegibles()) {
            alto += 0.05;
        }

        return alto;
    }

    /** Módulo más angosto que se usa: en rollo térmico, el primer múltiplo del punto que alcanza el mínimo. */
    private static double moduloMinimoMm(boolean termico) {
        return termico ? Math.ceil(MODULO_MINIMO_MM / PUNTO_TERMICO_MM - 1e-9) * PUNTO_TERMICO_MM : MODULO_MINIMO_MM;
    }

    // ------------------------------------------------------------------
    // Medidas
    // ------------------------------------------------------------------

    public double anchoMm() {
        return anchoMm;
    }

    public double altoMm() {
        return altoMm;
    }

    public double anchoUtilMm() {
        return anchoMm - 2 * MARGEN_MM;
    }

    public double altoUtilMm() {
        return altoMm - 2 * MARGEN_MM;
    }

    /**
     * Ancho de cada módulo para un código de ese ancho en módulos: el mayor
     * que entra en el ancho útil, hasta {@link #MODULO_MAXIMO_MM}. En rollo
     * térmico se redondea hacia abajo a un múltiplo del punto de la impresora.
     * Puede quedar por debajo del mínimo: ver {@link #entra(int)}.
     */
    public double moduloMm(int modulos) {

        double modulo = Math.min(MODULO_MAXIMO_MM, anchoUtilMm() / modulos);

        if (termico) {
            modulo = Math.floor(modulo / PUNTO_TERMICO_MM + 1e-9) * PUNTO_TERMICO_MM;
        }

        return modulo;
    }

    public double tamanioNombre() {
        return NOMBRE_PT * escala;
    }

    public double tamanioPrecio() {
        return PRECIO_PT * escala;
    }

    public double tamanioNumero() {
        return NUMERO_PT * escala;
    }

    /** Alto de un renglón de texto del tamaño indicado, en milímetros. */
    public static double renglonMm(double tamanio) {
        return tamanio * INTERLINEA / PUNTOS_POR_MM;
    }

    /** Espacio entre el precio y las barras, y entre las barras y el número. */
    public double separacionMm() {
        return SEPARACION_PT * escala / PUNTOS_POR_MM;
    }

    /** Alto que ocupan los textos y sus separaciones. */
    public double altoTextosMm() {
        return renglonMm(tamanioNombre()) + renglonMm(tamanioPrecio()) + renglonMm(tamanioNumero())
                + 2 * separacionMm();
    }

    /** Alto de las barras: lo que dejan los textos, hasta {@link #ALTO_BARRAS_MAXIMO_MM}. */
    public double altoBarrasMm() {
        return Math.min(ALTO_BARRAS_MAXIMO_MM, altoUtilMm() - altoTextosMm());
    }

    /** Alto total del contenido; si es menor que el alto útil, se centra verticalmente. */
    public double altoContenidoMm() {
        return altoTextosMm() + altoBarrasMm();
    }

}
