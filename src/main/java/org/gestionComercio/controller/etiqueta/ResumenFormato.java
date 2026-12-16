package org.gestionComercio.controller.etiqueta;

import org.gestionComercio.dto.etiqueta.FormatoEtiquetaDto;
import org.gestionComercio.validation.FormatoEtiquetaValidator;

import java.math.BigDecimal;

/**
 * Texto que acompaña al formulario de un formato mientras se escriben las
 * medidas: cuántas etiquetas entran por hoja y cuánto de la hoja ocupan.
 * Es sólo una ayuda; lo que se puede guardar lo decide el validador.
 */
final class ResumenFormato {

    private ResumenFormato() {
    }

    /** @return el resumen, o "" si faltan datos para calcularlo */
    static String de(FormatoEtiquetaDto formato) {

        if (formato.getTipo() == null || formato.getAncho() == null || formato.getAlto() == null) {
            return "";
        }

        if (formato.esTermico()) {
            return "Una etiqueta por página, de " + mm(formato.getAncho()) + " x " + mm(formato.getAlto()) + " mm.";
        }

        if (formato.getFilas() == null || formato.getColumnas() == null
                || formato.getFilas() < 1 || formato.getColumnas() < 1) {
            return "";
        }

        BigDecimal ancho = ocupado(formato.getMargenIzquierdo(), formato.getColumnas(), formato.getAncho(),
                formato.getSeparacionHorizontal());
        BigDecimal alto = ocupado(formato.getMargenSuperior(), formato.getFilas(), formato.getAlto(),
                formato.getSeparacionVertical());

        String resumen = formato.etiquetasPorPagina() + " etiquetas por hoja. Con los márgenes ocupan "
                + mm(ancho) + " x " + mm(alto) + " mm de los " + mm(FormatoEtiquetaValidator.HOJA_A4_ANCHO)
                + " x " + mm(FormatoEtiquetaValidator.HOJA_A4_ALTO) + " mm de la hoja.";

        if (ancho.compareTo(FormatoEtiquetaValidator.HOJA_A4_ANCHO) > 0
                || alto.compareTo(FormatoEtiquetaValidator.HOJA_A4_ALTO) > 0) {
            resumen += " No entran en la hoja.";
        }

        return resumen;
    }

    private static BigDecimal ocupado(BigDecimal margen, int cantidad, BigDecimal medida, BigDecimal separacion) {
        return cero(margen)
                .add(medida.multiply(BigDecimal.valueOf(cantidad)))
                .add(cero(separacion).multiply(BigDecimal.valueOf(cantidad - 1L)));
    }

    private static BigDecimal cero(BigDecimal valor) {
        return valor == null ? BigDecimal.ZERO : valor;
    }

    private static String mm(BigDecimal valor) {
        return valor.stripTrailingZeros().toPlainString().replace('.', ',');
    }
}
