package org.gestionComercio.entity;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.SuperBuilder;
import org.gestionComercio.enums.AmbienteMercadoPago;

/**
 * Configuración de los cobros con QR de Mercado Pago (un único registro).
 * Está en la base para que todas las PC del comercio la compartan. La caja
 * de Mercado Pago no: es de cada PC ({@code AlmacenCajaMercadoPago}).
 *
 * <p>El Access Token se guarda cifrado ({@code CifradoToken}) con la clave
 * {@code mercadopago.clave-token} (variable de entorno
 * {@code MERCADOPAGO_CLAVE_TOKEN} o la cargada en cada PC), que no está en la base.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@ToString(onlyExplicitlyIncluded = true)
@Entity
@Table(name = "configuracion_mercado_pago")
public class ConfiguracionMercadoPago extends BaseEntity {

    /** Access Token cifrado; null si todavía no se cargó. */
    @Basic(fetch = FetchType.LAZY)
    private byte[] accessToken;

    /** Si está deshabilitada no se ofrecen cobros con QR. */
    @Column(nullable = false)
    @Builder.Default
    @ToString.Include
    private Boolean habilitada = false;

    /** Si el Access Token es de prueba o de producción. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    @ToString.Include
    private AmbienteMercadoPago ambiente = AmbienteMercadoPago.PRUEBA;

}
