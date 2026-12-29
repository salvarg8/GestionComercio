package org.gestionComercio.validation;

import org.gestionComercio.dto.listaprecio.ListaPrecioDto;
import org.gestionComercio.dto.listaprecio.PrecioFijoDto;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/** Valida una lista de precios. El nombre repetido y que existan los productos lo controla el servicio. */
@Component
public class ListaPrecioValidator implements Validator<ListaPrecioDto> {

    public static final int NOMBRE_MAX = 80;

    /** Una rebaja del 100 % dejaría los precios en cero. */
    private static final BigDecimal PORCENTAJE_MINIMO = new BigDecimal("-100");

    /** Para frenar errores de tipeo (ej.: 1500 en vez de 15). */
    private static final BigDecimal PORCENTAJE_MAXIMO = new BigDecimal("1000");

    @Override
    public ValidationResult validate(ListaPrecioDto dto) {

        ValidationResult result = new ValidationResult();

        ValidationUtils.required(dto.getNombre(), "nombre", "El nombre es obligatorio.", result);

        if (dto.getNombre() != null && dto.getNombre().length() > NOMBRE_MAX) {
            result.addError("nombre", "El nombre no puede superar los " + NOMBRE_MAX + " caracteres.");
        }

        validarPorcentaje(dto.getPorcentaje(), result);

        for (PrecioFijoDto fijo : dto.getFijos()) {
            String error = errorPrecio(fijo.precio());
            if (error != null) {
                result.addError("fijos", "\"" + fijo.nombre() + "\": " + error);
            }
        }

        if (dto.getFijos().stream().map(PrecioFijoDto::productoId).distinct().count() < dto.getFijos().size()) {
            result.addError("fijos", "Hay un producto con más de un precio fijo.");
        }

        return result;
    }

    private static void validarPorcentaje(BigDecimal porcentaje, ValidationResult result) {
        if (porcentaje == null) {
            result.addError("porcentaje", "Ingrese un número, por ejemplo -15 o 10 (0 si los precios no cambian).");
        } else if (porcentaje.compareTo(PORCENTAJE_MINIMO) <= 0) {
            result.addError("porcentaje", "La rebaja tiene que ser menor al 100 %.");
        } else if (porcentaje.compareTo(PORCENTAJE_MAXIMO) > 0) {
            result.addError("porcentaje", "El aumento no puede superar el " + PORCENTAJE_MAXIMO + " %.");
        } else if (porcentaje.stripTrailingZeros().scale() > 2) {
            result.addError("porcentaje", "El porcentaje admite como máximo dos decimales.");
        }
    }

    /** @return el mensaje para el usuario; null si el precio fijo es válido */
    public static String errorPrecio(BigDecimal precio) {
        if (precio == null || precio.signum() <= 0) {
            return "el precio tiene que ser mayor que cero.";
        }
        if (precio.stripTrailingZeros().scale() > VentaValidator.IMPORTE_DECIMALES_MAX) {
            return "el precio admite como máximo dos decimales.";
        }
        return precio.compareTo(VentaValidator.IMPORTE_MAXIMO) > 0 ? "el precio es demasiado grande." : null;
    }

}
