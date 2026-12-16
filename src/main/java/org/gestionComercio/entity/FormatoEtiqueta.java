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
import org.gestionComercio.enums.TipoEtiqueta;

import java.math.BigDecimal;

/**
 * Medidas de las etiquetas de productos, en milímetros. Se guardan en la base
 * para que todas las PC usen los mismos formatos; la impresora de etiquetas,
 * en cambio, es de cada PC (ver {@code ImpresoraLocal}).
 *
 * <p>En rollo térmico se imprime una etiqueta por página, del ancho y alto
 * indicados: filas y columnas valen 1, y márgenes y separaciones, 0. En hoja
 * A4 las etiquetas se ubican en filas y columnas desde el margen superior
 * izquierdo, con la separación indicada entre ellas.
 *
 * <p>El nombre es único entre los formatos activos (índice único parcial en
 * V15__etiquetas.sql).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "formatos_etiqueta")
public class FormatoEtiqueta extends BaseEntity {

    @Column(nullable = false, length = 60)
    private String nombre;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoEtiqueta tipo;

    @Column(nullable = false, precision = 6, scale = 2)
    private BigDecimal ancho;

    @Column(nullable = false, precision = 6, scale = 2)
    private BigDecimal alto;

    @Column(nullable = false)
    @Builder.Default
    private Integer filas = 1;

    @Column(nullable = false)
    @Builder.Default
    private Integer columnas = 1;

    @Column(nullable = false, precision = 6, scale = 2)
    @Builder.Default
    private BigDecimal margenSuperior = BigDecimal.ZERO;

    @Column(nullable = false, precision = 6, scale = 2)
    @Builder.Default
    private BigDecimal margenIzquierdo = BigDecimal.ZERO;

    /** Espacio entre dos columnas de etiquetas. */
    @Column(nullable = false, precision = 6, scale = 2)
    @Builder.Default
    private BigDecimal separacionHorizontal = BigDecimal.ZERO;

    /** Espacio entre dos filas de etiquetas. */
    @Column(nullable = false, precision = 6, scale = 2)
    @Builder.Default
    private BigDecimal separacionVertical = BigDecimal.ZERO;

    /**
     * El que viene elegido al imprimir. Hay a lo sumo uno, y activo (índice
     * único parcial y restricción en V15__etiquetas.sql). Sólo lo cambia
     * {@code FormatoEtiquetaService.marcarPredeterminado}.
     */
    @Column(nullable = false)
    @Builder.Default
    private Boolean predeterminado = false;

}
