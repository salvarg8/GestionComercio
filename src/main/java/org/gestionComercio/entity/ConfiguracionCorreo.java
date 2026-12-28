package org.gestionComercio.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.gestionComercio.enums.SeguridadCorreo;

/** Cuenta de correo desde la que el comercio envía los emails del sistema (un único registro). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "configuracion_correo")
public class ConfiguracionCorreo extends BaseEntity {

    @Column(nullable = false)
    private boolean habilitada;

    @Column(length = 150)
    private String servidor;

    private Integer puerto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private SeguridadCorreo seguridad = SeguridadCorreo.STARTTLS;

    @Column(length = 150)
    private String usuario;

    /** Contraseña de la cuenta, cifrada. Nunca se muestra. */
    private byte[] clave;

    @Column(length = 100)
    private String remitente;
}
