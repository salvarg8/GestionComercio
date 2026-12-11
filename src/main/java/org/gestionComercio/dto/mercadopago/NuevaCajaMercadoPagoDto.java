package org.gestionComercio.dto.mercadopago;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Datos para dar de alta una caja en una sucursal de Mercado Pago. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NuevaCajaMercadoPagoDto {

    /** id de la sucursal en Mercado Pago. */
    private String sucursalId;

    /** Letras, números, guiones y espacios, hasta 45 caracteres. */
    private String nombre;

    /** Letras y números, hasta 40 caracteres, único en la cuenta: el que se indica en cada PC. */
    private String externalId;

}
