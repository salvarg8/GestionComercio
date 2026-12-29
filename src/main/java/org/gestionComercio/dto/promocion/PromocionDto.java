package org.gestionComercio.dto.promocion;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.gestionComercio.dto.BaseDto;
import org.gestionComercio.enums.AlcancePromocion;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.TipoPromocion;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class PromocionDto extends BaseDto {

    private String nombre;

    private TipoPromocion tipo;

    /** En PORCENTAJE y SEGUNDA_UNIDAD. */
    private BigDecimal porcentaje;

    /** En LLEVA_PAGA, igual que {@link #paga}. */
    private Integer lleva;

    private Integer paga;

    private AlcancePromocion alcance;

    /** Id del producto, la categoría o la marca, según el alcance. */
    private Long alcanceId;

    /** Sólo lectura. */
    private String alcanceNombre;

    private LocalDate desde;

    /** Último día de vigencia; null = sin vencimiento. */
    private LocalDate hasta;

    /** Sólo lectura: el estado se cambia con darDeBaja/habilitar, nunca al guardar. */
    private EstadoRegistro estadoRegistro;

    public boolean isActiva() {
        return estadoRegistro == null || estadoRegistro == EstadoRegistro.ACTIVO;
    }

    /** "20 % de descuento", "3x2"... */
    public String getBeneficio() {
        return tipo.beneficio(porcentaje, lleva, paga);
    }
}
