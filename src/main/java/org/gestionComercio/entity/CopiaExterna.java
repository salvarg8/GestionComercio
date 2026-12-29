package org.gestionComercio.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;

/**
 * Segunda carpeta para las copias automáticas, fuera de la PC servidor, y cómo
 * viene funcionando (un único registro). Está en la base para que el aviso se
 * vea desde cualquier PC del comercio.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "copia_externa")
public class CopiaExterna extends BaseEntity {

    /** Ruta vista desde la PC servidor; null si no se usa. */
    @Column(length = 500)
    private String carpeta;

    /** Cantidad de copias automáticas que se conservan en la carpeta externa. */
    @Column(nullable = false)
    private Integer retencion;

    /** Cuándo se eligió la carpeta. */
    private LocalDateTime desde;

    /** Fecha de la copia más nueva que quedó completa en la carpeta externa. */
    private LocalDateTime ultimaCopia;

    /** Por qué no se puede copiar; null si la última vez anduvo bien. */
    @Column(length = 500)
    private String error;

    private LocalDateTime errorDesde;
}
