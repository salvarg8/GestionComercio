package org.gestionComercio.etiqueta;

import com.google.zxing.oned.Code128Writer;
import com.google.zxing.oned.EAN13Writer;
import com.google.zxing.oned.EAN8Writer;

import java.util.Objects;
import java.util.Optional;

/**
 * Un código de barras listo para dibujar: el texto, su simbología y las barras
 * (un módulo por posición, true = barra negra), con las zonas blancas ya
 * agregadas a los costados.
 *
 * <p>También genera los EAN-13 internos de los productos sin código de
 * fábrica. Empiezan con {@value #PREFIJO_INTERNO}: los prefijos 20 a 29 son
 * de uso interno del comercio (nunca los asigna GS1 a un fabricante), y del
 * 21 al 29 quedan libres para las etiquetas de balanza.
 */
public final class CodigoBarras {

    public static final String PREFIJO_INTERNO = "20";

    /** Dígitos del número correlativo de un EAN-13 interno: 13 - prefijo - dígito verificador. */
    private static final int DIGITOS_NUMERO = 13 - PREFIJO_INTERNO.length() - 1;

    /** Mayor número correlativo que entra en un EAN-13 interno. */
    public static final long NUMERO_INTERNO_MAXIMO = (long) Math.pow(10, DIGITOS_NUMERO) - 1;

    private final String texto;
    private final Simbologia simbologia;
    private final boolean[] modulos;

    private CodigoBarras(String texto, Simbologia simbologia, boolean[] barras) {
        this.texto = texto;
        this.simbologia = simbologia;

        this.modulos = new boolean[simbologia.getSilencioIzquierdo() + barras.length + simbologia.getSilencioDerecho()];
        System.arraycopy(barras, 0, modulos, simbologia.getSilencioIzquierdo(), barras.length);
    }

    /**
     * Arma el código que se imprime para el texto indicado: EAN-13, EAN-8 o
     * UPC-A si es un código de fábrica válido (con su dígito verificador
     * correcto); si no, Code 128.
     *
     * @return vacío si el texto está vacío o tiene caracteres que no se pueden
     *         imprimir en un código de barras (letras con acento, ñ, etc.)
     */
    public static Optional<CodigoBarras> de(String texto) {

        if (texto == null || texto.isBlank()) {
            return Optional.empty();
        }

        if (esGtinValido(texto)) {
            switch (texto.length()) {
                case 13:
                    return Optional.of(new CodigoBarras(texto, Simbologia.EAN_13, new EAN13Writer().encode(texto)));
                case 8:
                    return Optional.of(new CodigoBarras(texto, Simbologia.EAN_8, new EAN8Writer().encode(texto)));
                case 12:
                    // Un UPC-A es un EAN-13 que empieza con 0: las barras son las mismas.
                    return Optional.of(new CodigoBarras(texto, Simbologia.UPC_A,
                            new EAN13Writer().encode("0" + texto)));
                default:
                    break;
            }
        }

        if (!esCode128Imprimible(texto)) {
            return Optional.empty();
        }

        return Optional.of(new CodigoBarras(texto, Simbologia.CODE_128, new Code128Writer().encode(texto)));
    }

    /**
     * EAN-13 interno: el prefijo, el número completado con ceros a la
     * izquierda y el dígito verificador.
     *
     * @param numero correlativo, de 1 a {@link #NUMERO_INTERNO_MAXIMO}
     */
    public static String ean13Interno(long numero) {

        if (numero < 1 || numero > NUMERO_INTERNO_MAXIMO) {
            throw new IllegalArgumentException("El número " + numero + " no entra en un EAN-13 interno.");
        }

        String sinVerificador = PREFIJO_INTERNO + String.format("%0" + DIGITOS_NUMERO + "d", numero);

        return sinVerificador + digitoVerificador(sinVerificador);
    }

    /**
     * @return true si el código es un EAN-8, UPC-A o EAN-13 (sólo dígitos, de
     *         ese largo) con el dígito verificador correcto
     */
    public static boolean esGtinValido(String codigo) {

        if (codigo == null) {
            return false;
        }

        int largo = codigo.length();

        if ((largo != 8 && largo != 12 && largo != 13) || !soloDigitos(codigo)) {
            return false;
        }

        return digitoVerificador(codigo.substring(0, largo - 1)) == codigo.charAt(largo - 1) - '0';
    }

    /**
     * Dígito verificador GS1 (módulo 10) de los dígitos indicados, sin el
     * verificador: desde la derecha, los dígitos se multiplican
     * alternadamente por 3 y por 1.
     */
    public static int digitoVerificador(String digitos) {

        int suma = 0;

        for (int i = 0; i < digitos.length(); i++) {
            int digito = digitos.charAt(digitos.length() - 1 - i) - '0';
            suma += i % 2 == 0 ? digito * 3 : digito;
        }

        return (10 - suma % 10) % 10;
    }

    /** Code 128 sólo admite los caracteres ASCII imprimibles (del espacio a la ~). */
    static boolean esCode128Imprimible(String texto) {
        return !texto.isEmpty() && texto.chars().allMatch(c -> c >= 32 && c <= 126);
    }

    private static boolean soloDigitos(String texto) {
        return texto.chars().allMatch(c -> c >= '0' && c <= '9');
    }

    public String getTexto() {
        return texto;
    }

    public Simbologia getSimbologia() {
        return simbologia;
    }

    /** Ancho total en módulos, incluidas las zonas blancas. */
    public int getAnchoEnModulos() {
        return modulos.length;
    }

    /** @return true si el módulo de esa posición es una barra negra */
    public boolean esBarra(int modulo) {
        return modulos[modulo];
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof CodigoBarras otro && texto.equals(otro.texto) && simbologia == otro.simbologia;
    }

    @Override
    public int hashCode() {
        return Objects.hash(texto, simbologia);
    }

    @Override
    public String toString() {
        return simbologia + " " + texto;
    }

}
