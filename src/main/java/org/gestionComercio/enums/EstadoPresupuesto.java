package org.gestionComercio.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Cómo está un presupuesto. {@link #VENCIDO} no se guarda: es uno pendiente
 * cuya fecha de validez ya pasó.
 */
@Getter
@RequiredArgsConstructor
public enum EstadoPresupuesto {

    PENDIENTE("Pendiente"),
    VENCIDO("Vencido"),
    CONVERTIDO("Convertido"),
    ANULADO("Anulado");

    private final String descripcion;

    /** @return true si todavía se puede convertir en venta o anular */
    public boolean abierto() {
        return this == PENDIENTE || this == VENCIDO;
    }

    @Override
    public String toString() {
        return descripcion;
    }

}
