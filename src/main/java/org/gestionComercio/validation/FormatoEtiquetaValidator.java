package org.gestionComercio.validation;

import lombok.RequiredArgsConstructor;
import org.gestionComercio.dto.etiqueta.FormatoEtiquetaDto;
import org.gestionComercio.entity.FormatoEtiqueta;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.TipoEtiqueta;
import org.gestionComercio.etiqueta.CodigoBarras;
import org.gestionComercio.etiqueta.DisenoEtiqueta;
import org.gestionComercio.repository.FormatoEtiquetaRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Optional;

/**
 * Valida un formato de etiqueta ya normalizado por el servicio (nombre
 * recortado; en rollo térmico, una fila, una columna y sin márgenes ni
 * separaciones). Rechaza los formatos que no entran en la hoja y aquellos en
 * los que un EAN-13 quedaría ilegible, con las reglas de {@link DisenoEtiqueta}.
 */
@Component
@RequiredArgsConstructor
public class FormatoEtiquetaValidator implements Validator<FormatoEtiquetaDto> {

    public static final int NOMBRE_MAX = 60;

    public static final BigDecimal HOJA_A4_ANCHO = new BigDecimal("210");
    public static final BigDecimal HOJA_A4_ALTO = new BigDecimal("297");

    /** Rollos de etiquetas más anchos que el cabezal de una impresora de 4 pulgadas no existen. */
    public static final BigDecimal ROLLO_ANCHO_MAX = new BigDecimal("120");
    public static final BigDecimal ROLLO_ALTO_MAX = new BigDecimal("300");

    public static final int FILAS_COLUMNAS_MAX = 30;

    /* Columnas numeric(6, 2). */
    private static final int DECIMALES_MAX = 2;

    /** Ancho en módulos de un EAN-13, el código de referencia para la legibilidad del formato. */
    private static final int MODULOS_EAN13 = CodigoBarras.de(CodigoBarras.ean13Interno(1))
            .orElseThrow()
            .getAnchoEnModulos();

    private final FormatoEtiquetaRepository repository;

    @Override
    public ValidationResult validate(FormatoEtiquetaDto dto) {

        ValidationResult result = new ValidationResult();

        validarNombre(dto, result);
        validarMedidas(dto, result);

        return result;
    }

    /**
     * Valida sólo el tipo, las medidas y la distribución, sin el nombre: para
     * probar un formato que todavía no se guardó.
     */
    public ValidationResult validarMedidas(FormatoEtiquetaDto dto) {

        ValidationResult result = new ValidationResult();

        validarMedidas(dto, result);

        return result;
    }

    private void validarMedidas(FormatoEtiquetaDto dto, ValidationResult result) {

        if (dto.getTipo() == null) {
            result.addError("tipo", "Elija si las etiquetas son de rollo térmico o de hoja A4.");
            return;
        }

        boolean medidasValidas = validarAnchoYAlto(dto, result);

        if (dto.getTipo() == TipoEtiqueta.HOJA_A4 && validarDistribucion(dto, result) && medidasValidas) {
            validarQueEntraEnLaHoja(dto, result);
        }

        if (medidasValidas) {
            validarLegibilidad(dto, result);
        }
    }

    private void validarNombre(FormatoEtiquetaDto dto, ValidationResult result) {

        if (dto.getNombre() == null || dto.getNombre().isBlank()) {
            result.addError("nombre", "El nombre es obligatorio.");
            return;
        }

        if (dto.getNombre().length() > NOMBRE_MAX) {
            result.addError("nombre", "El nombre no puede superar los " + NOMBRE_MAX + " caracteres.");
        }

        // Sólo cuentan los formatos activos: uno dado de baja libera su nombre.
        Optional<FormatoEtiqueta> existente = dto.getId() == null
                ? repository.findFirstByNombreIgnoreCaseAndEstadoRegistro(dto.getNombre(), EstadoRegistro.ACTIVO)
                : repository.findFirstByNombreIgnoreCaseAndEstadoRegistroAndIdNot(
                        dto.getNombre(), EstadoRegistro.ACTIVO, dto.getId());

        existente.ifPresent(f -> result.addError("nombre", "Ya existe un formato de etiqueta con ese nombre."));
    }

    /** @return true si el ancho y el alto son válidos */
    private boolean validarAnchoYAlto(FormatoEtiquetaDto dto, ValidationResult result) {

        boolean termico = dto.getTipo() == TipoEtiqueta.ROLLO_TERMICO;

        boolean ancho = validarMedidaPositiva(dto.getAncho(), "ancho", "El ancho de la etiqueta",
                termico ? ROLLO_ANCHO_MAX : HOJA_A4_ANCHO, result);
        boolean alto = validarMedidaPositiva(dto.getAlto(), "alto", "El alto de la etiqueta",
                termico ? ROLLO_ALTO_MAX : HOJA_A4_ALTO, result);

        return ancho && alto;
    }

    /** @return true si filas, columnas, márgenes y separaciones son válidos */
    private boolean validarDistribucion(FormatoEtiquetaDto dto, ValidationResult result) {

        boolean valida = validarCantidad(dto.getFilas(), "filas", "La cantidad de filas", result);
        valida &= validarCantidad(dto.getColumnas(), "columnas", "La cantidad de columnas", result);
        valida &= validarMedidaNoNegativa(dto.getMargenSuperior(), "margenSuperior", "El margen superior", result);
        valida &= validarMedidaNoNegativa(dto.getMargenIzquierdo(), "margenIzquierdo", "El margen izquierdo", result);
        valida &= validarMedidaNoNegativa(dto.getSeparacionHorizontal(), "separacionHorizontal",
                "La separación entre columnas", result);
        valida &= validarMedidaNoNegativa(dto.getSeparacionVertical(), "separacionVertical",
                "La separación entre filas", result);

        return valida;
    }

    private void validarQueEntraEnLaHoja(FormatoEtiquetaDto dto, ValidationResult result) {

        BigDecimal anchoOcupado = ocupado(dto.getMargenIzquierdo(), dto.getColumnas(), dto.getAncho(),
                dto.getSeparacionHorizontal());

        if (anchoOcupado.compareTo(HOJA_A4_ANCHO) > 0) {
            result.addError("columnas", "Las etiquetas no entran a lo ancho de la hoja: ocupan "
                    + mm(anchoOcupado) + " mm con el margen y las separaciones, y la hoja A4 mide "
                    + mm(HOJA_A4_ANCHO) + " mm.");
        }

        BigDecimal altoOcupado = ocupado(dto.getMargenSuperior(), dto.getFilas(), dto.getAlto(),
                dto.getSeparacionVertical());

        if (altoOcupado.compareTo(HOJA_A4_ALTO) > 0) {
            result.addError("filas", "Las etiquetas no entran a lo alto de la hoja: ocupan "
                    + mm(altoOcupado) + " mm con el margen y las separaciones, y la hoja A4 mide "
                    + mm(HOJA_A4_ALTO) + " mm.");
        }
    }

    /** margen + cantidad × medida + (cantidad − 1) × separación */
    private static BigDecimal ocupado(BigDecimal margen, int cantidad, BigDecimal medida, BigDecimal separacion) {
        return margen
                .add(medida.multiply(BigDecimal.valueOf(cantidad)))
                .add(separacion.multiply(BigDecimal.valueOf(cantidad - 1L)));
    }

    private void validarLegibilidad(FormatoEtiquetaDto dto, ValidationResult result) {

        boolean termico = dto.getTipo() == TipoEtiqueta.ROLLO_TERMICO;

        DisenoEtiqueta diseno = DisenoEtiqueta.de(dto.getAncho().doubleValue(), dto.getAlto().doubleValue(), termico);

        if (!diseno.entra(MODULOS_EAN13)) {
            result.addError("ancho", "Con " + mm(dto.getAncho()) + " mm de ancho el código de barras "
                    + "quedaría ilegible: la etiqueta tiene que medir al menos "
                    + mmArriba(DisenoEtiqueta.anchoMinimoMm(MODULOS_EAN13, termico)) + " mm de ancho.");
        }

        if (!diseno.barrasLegibles()) {
            result.addError("alto", "Con " + mm(dto.getAlto()) + " mm de alto el código de barras "
                    + "quedaría ilegible: la etiqueta tiene que medir al menos "
                    + mmArriba(DisenoEtiqueta.altoMinimoMm()) + " mm de alto.");
        }
    }

    // ------------------------------------------------------------------
    // Auxiliares
    // ------------------------------------------------------------------

    private boolean validarMedidaPositiva(BigDecimal valor, String campo, String nombre, BigDecimal maximo,
                                          ValidationResult result) {

        if (valor == null) {
            result.addError(campo, nombre + " es obligatorio.");
            return false;
        }

        if (valor.signum() <= 0) {
            result.addError(campo, nombre + " tiene que ser mayor a cero.");
            return false;
        }

        if (valor.compareTo(maximo) > 0) {
            result.addError(campo, nombre + " no puede superar los " + mm(maximo) + " mm.");
            return false;
        }

        return validarDecimales(valor, campo, nombre, result);
    }

    private boolean validarMedidaNoNegativa(BigDecimal valor, String campo, String nombre, ValidationResult result) {

        if (valor == null) {
            result.addError(campo, nombre + " es obligatorio (puede ser 0).");
            return false;
        }

        if (valor.signum() < 0) {
            result.addError(campo, nombre + " no puede ser negativo.");
            return false;
        }

        if (valor.compareTo(HOJA_A4_ALTO) > 0) {
            result.addError(campo, nombre + " no puede superar los " + mm(HOJA_A4_ALTO) + " mm.");
            return false;
        }

        return validarDecimales(valor, campo, nombre, result);
    }

    private boolean validarDecimales(BigDecimal valor, String campo, String nombre, ValidationResult result) {

        if (valor.stripTrailingZeros().scale() > DECIMALES_MAX) {
            result.addError(campo, nombre + " admite hasta " + DECIMALES_MAX + " decimales.");
            return false;
        }

        return true;
    }

    private boolean validarCantidad(Integer valor, String campo, String nombre, ValidationResult result) {

        if (valor == null) {
            result.addError(campo, nombre + " es obligatoria.");
            return false;
        }

        if (valor < 1 || valor > FILAS_COLUMNAS_MAX) {
            result.addError(campo, nombre + " tiene que estar entre 1 y " + FILAS_COLUMNAS_MAX + ".");
            return false;
        }

        return true;
    }

    private static String mm(BigDecimal valor) {
        return formato().format(valor);
    }

    /** Redondea hacia arriba al décimo, para que la medida sugerida siempre alcance. */
    private static String mmArriba(double valor) {
        return formato().format(Math.ceil(valor * 10 - 1e-9) / 10);
    }

    private static DecimalFormat formato() {
        return new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(Locale.of("es", "AR")));
    }
}
