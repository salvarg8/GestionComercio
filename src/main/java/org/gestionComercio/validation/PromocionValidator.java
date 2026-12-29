package org.gestionComercio.validation;

import org.gestionComercio.dto.promocion.PromocionDto;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/** Valida una promoción. Que exista el producto, la categoría o la marca lo controla el servicio. */
@Component
public class PromocionValidator implements Validator<PromocionDto> {

    public static final int NOMBRE_MAX = 80;
    public static final int UNIDADES_MAX = 100;

    private static final BigDecimal CIEN = new BigDecimal("100");

    @Override
    public ValidationResult validate(PromocionDto dto) {

        ValidationResult result = new ValidationResult();

        ValidationUtils.required(dto.getNombre(), "nombre", "El nombre es obligatorio.", result);

        if (dto.getNombre() != null && dto.getNombre().length() > NOMBRE_MAX) {
            result.addError("nombre", "El nombre no puede superar los " + NOMBRE_MAX + " caracteres.");
        }

        ValidationUtils.notNull(dto.getTipo(), "tipo", "Debe elegir el tipo de promoción.", result);

        if (dto.getTipo() != null) {
            if (dto.getTipo().usaPorcentaje()) {
                validarPorcentaje(dto.getPorcentaje(), result);
            } else {
                validarUnidades(dto, result);
            }
        }

        ValidationUtils.notNull(dto.getAlcance(), "alcance", "Debe elegir a qué se aplica.", result);

        if (dto.getAlcance() != null) {
            ValidationUtils.notNull(dto.getAlcanceId(), "alcanceId",
                    "Debe elegir " + switch (dto.getAlcance()) {
                        case PRODUCTO -> "el producto.";
                        case CATEGORIA -> "la categoría.";
                        case MARCA -> "la marca.";
                    }, result);
        }

        ValidationUtils.notNull(dto.getDesde(), "desde", "Debe indicar desde qué día vale.", result);

        if (dto.getDesde() != null && dto.getHasta() != null && dto.getHasta().isBefore(dto.getDesde())) {
            result.addError("hasta", "No puede terminar antes de empezar.");
        }

        return result;
    }

    private static void validarPorcentaje(BigDecimal porcentaje, ValidationResult result) {
        if (porcentaje == null || porcentaje.signum() <= 0 || porcentaje.compareTo(CIEN) > 0) {
            result.addError("porcentaje", "El porcentaje tiene que ser mayor que cero y hasta 100.");
        } else if (porcentaje.stripTrailingZeros().scale() > 2) {
            result.addError("porcentaje", "El porcentaje admite como máximo dos decimales.");
        }
    }

    private static void validarUnidades(PromocionDto dto, ValidationResult result) {
        if (dto.getLleva() == null || dto.getPaga() == null || dto.getPaga() < 1
                || dto.getLleva() <= dto.getPaga() || dto.getLleva() > UNIDADES_MAX) {
            result.addError("unidades", "Indique cuántas unidades se llevan (hasta " + UNIDADES_MAX
                    + ") y cuántas se pagan, que tienen que ser menos.");
        }
    }

}
