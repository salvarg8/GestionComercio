package org.gestionComercio.balanza;

import org.gestionComercio.dto.configuracion.ConfiguracionDto;
import org.gestionComercio.enums.ContenidoBalanza;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.etiqueta.CodigoBarras;
import org.gestionComercio.util.CantidadUtils;
import org.gestionComercio.util.CurrencyUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/**
 * Formato del EAN-13 que imprime la balanza: el prefijo, el código del
 * producto, el peso o el importe y el dígito verificador. Los dígitos que
 * queden entre el código y el valor (algunas balanzas agregan un control) se
 * ignoran.
 *
 * @param prefijo        los dos primeros dígitos, de {@value #PREFIJO_MIN} a {@value #PREFIJO_MAX}
 * @param codigoPosicion en qué dígito empieza el código del producto (el primero es el 1)
 * @param codigoDigitos  cuántos dígitos tiene el código
 * @param valorDigitos   cuántos dígitos tiene el valor, que termina justo antes del verificador
 * @param contenido      qué es el valor
 */
public record FormatoEtiquetaBalanza(int prefijo, int codigoPosicion, int codigoDigitos, int valorDigitos,
                                     ContenidoBalanza contenido) {

    /** El 20 es el de los códigos internos que genera el sistema. */
    public static final int PREFIJO_MIN = 21;
    public static final int PREFIJO_MAX = 29;

    public static final int POSICION_MIN = 3;

    public static final int CODIGO_DIGITOS_MIN = 3;
    public static final int CODIGO_DIGITOS_MAX = 6;

    public static final int VALOR_DIGITOS_MIN = 4;
    public static final int VALOR_DIGITOS_MAX = 6;

    /** El mayor código de balanza que puede tener un producto. */
    public static final int CODIGO_MAX = 999_999;

    private static final int LARGO = 13;

    /** @return vacío si no se configuró una balanza */
    public static Optional<FormatoEtiquetaBalanza> de(ConfiguracionDto c) {
        return c.getBalanzaPrefijo() == null
                ? Optional.empty()
                : Optional.of(new FormatoEtiquetaBalanza(c.getBalanzaPrefijo(), c.getBalanzaCodigoPosicion(),
                        c.getBalanzaCodigoDigitos(), c.getBalanzaValorDigitos(), c.getBalanzaContenido()));
    }

    /** @return el mensaje para el usuario si los datos no forman un formato posible; null si son válidos */
    public String error() {

        if (prefijo < PREFIJO_MIN || prefijo > PREFIJO_MAX) {
            return "El prefijo de la balanza tiene que estar entre " + PREFIJO_MIN + " y " + PREFIJO_MAX + ".";
        }

        if (codigoPosicion < POSICION_MIN
                || codigoDigitos < CODIGO_DIGITOS_MIN || codigoDigitos > CODIGO_DIGITOS_MAX
                || valorDigitos < VALOR_DIGITOS_MIN || valorDigitos > VALOR_DIGITOS_MAX) {
            return "El formato de la etiqueta de balanza no es válido.";
        }

        // El último dígito es el verificador.
        if (codigoPosicion - 1 + codigoDigitos + valorDigitos > LARGO - 1) {
            return "El código del producto y el valor se superponen: revise la posición y la cantidad de dígitos.";
        }

        return null;
    }

    /** @return true si es un código de 13 dígitos con el prefijo de la balanza (puede estar mal leído). */
    public boolean esEtiqueta(String texto) {
        return texto != null && texto.matches("\\d{" + LARGO + "}") && texto.startsWith(String.valueOf(prefijo));
    }

    /**
     * Lo que dice una etiqueta.
     *
     * @param codigo  código del producto en la balanza
     * @param peso    en kilos; null si la etiqueta trae el importe
     * @param importe en pesos; null si la etiqueta trae el peso
     */
    public record Lectura(int codigo, BigDecimal peso, BigDecimal importe) {
    }

    /**
     * @param texto un código para el que {@link #esEtiqueta} dio true
     * @throws IllegalArgumentException con el mensaje para el usuario si está mal leída o no trae valor
     */
    public Lectura leer(String texto) {

        if (!CodigoBarras.esGtinValido(texto)) {
            throw new IllegalArgumentException("La etiqueta de balanza no se leyó bien. Vuelva a escanearla.");
        }

        int codigo = Integer.parseInt(texto.substring(codigoPosicion - 1, codigoPosicion - 1 + codigoDigitos));
        BigDecimal valor = BigDecimal.valueOf(
                Long.parseLong(texto.substring(LARGO - 1 - valorDigitos, LARGO - 1)), contenido.getDecimales());

        if (valor.signum() == 0) {
            throw new IllegalArgumentException("La etiqueta de balanza no trae "
                    + (contenido == ContenidoBalanza.PESO ? "el peso." : "el importe."));
        }

        return contenido == ContenidoBalanza.PESO
                ? new Lectura(codigo, valor, null)
                : new Lectura(codigo, null, valor);
    }

    /** Explica el formato con una etiqueta de ejemplo del producto 125, para compararla con una real. */
    public String ejemplo() {

        long valor = contenido == ContenidoBalanza.IMPORTE_CON_CENTAVOS ? 250_050 : 1250;

        if (valorDigitos < String.valueOf(valor).length()) {
            valor = 9_950;
        }

        String codigo = String.format("%0" + codigoDigitos + "d", 125);
        String medio = "0".repeat(LARGO - 1 - valorDigitos - codigoDigitos - (codigoPosicion - 1));
        String sinVerificador = prefijo + "0".repeat(codigoPosicion - POSICION_MIN) + codigo + medio
                + String.format("%0" + valorDigitos + "d", valor);

        String etiqueta = sinVerificador + CodigoBarras.digitoVerificador(sinVerificador);
        Lectura lectura = leer(etiqueta);

        return "Ejemplo: " + etiqueta + " es el producto con código de balanza " + lectura.codigo() + " por "
                + (lectura.peso() != null
                        ? CantidadUtils.formatear(lectura.peso()) + " kg."
                        : CurrencyUtils.format(lectura.importe()) + ".")
                + " Compárelo con una etiqueta de su balanza.";
    }

    /**
     * La cantidad que corresponde a un importe: importe / precio, redondeada a
     * los gramos. En los productos que no se pesan, el importe tiene que ser de
     * una cantidad exacta.
     *
     * @return null si no hay una cantidad que corresponda
     */
    public static BigDecimal cantidadPara(BigDecimal importe, BigDecimal precio, UnidadMedida unidad) {

        if (importe == null || importe.signum() <= 0 || precio == null || precio.signum() <= 0) {
            return null;
        }

        boolean fraccionable = unidad != null && unidad.isFraccionable();
        BigDecimal cantidad = importe.divide(precio, fraccionable ? CantidadUtils.ESCALA : 0, RoundingMode.HALF_UP);

        if (cantidad.signum() == 0) {
            return null;
        }

        boolean sePesa = fraccionable || unidad == UnidadMedida.GRAMO;
        return sePesa || cantidad.multiply(precio).compareTo(importe) == 0 ? cantidad : null;
    }

}
