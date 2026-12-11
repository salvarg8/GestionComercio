package org.gestionComercio.dto.mercadopago;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Datos para dar de alta una sucursal en Mercado Pago. Mercado Pago pide la
 * ubicación real del local.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NuevaSucursalMercadoPagoDto {

    private String nombre;

    /** Letras y números, hasta 60 caracteres, único en la cuenta. */
    private String externalId;

    private String calle;

    private String numero;

    private String ciudad;

    private String provincia;

    /**
     * Latitud y longitud separadas por coma, como las copia Google Maps (por
     * ejemplo "-34.6037, -58.3816").
     */
    private String coordenadas;

    /** Opcional: una referencia para encontrar el local. */
    private String referencia;

}
