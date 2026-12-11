package org.gestionComercio.dto.mercadopago;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.gestionComercio.enums.AmbienteMercadoPago;
import org.gestionComercio.enums.OrigenClaveMercadoPago;

/**
 * Configuración de los cobros con QR. Nunca trae el Access Token: sólo si
 * está cargado. Para cambiarlo se pasa aparte al guardar.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConfiguracionMercadoPagoDto {

    /**
     * external_id de la caja de Mercado Pago de esta PC (letras y números). No
     * se guarda en la base: cada PC tiene la suya.
     */
    private String externalPosId;

    private boolean habilitada;

    /** Si las credenciales son de prueba o de producción. Al guardar, null conserva el actual. */
    private AmbienteMercadoPago ambiente;

    /** Sólo lectura: hay un Access Token guardado. */
    private boolean tokenCargado;

    /** Sólo lectura: de dónde toma esta PC la clave del Access Token. */
    private OrigenClaveMercadoPago origenClave;

}
