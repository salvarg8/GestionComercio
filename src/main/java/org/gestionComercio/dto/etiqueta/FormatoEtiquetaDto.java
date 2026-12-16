package org.gestionComercio.dto.etiqueta;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.gestionComercio.dto.BaseDto;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.TipoEtiqueta;

import java.math.BigDecimal;

/** Medidas en milímetros. Ver {@code FormatoEtiqueta}. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class FormatoEtiquetaDto extends BaseDto {

    private String nombre;

    private TipoEtiqueta tipo;

    private BigDecimal ancho;

    private BigDecimal alto;

    private Integer filas;

    private Integer columnas;

    private BigDecimal margenSuperior;

    private BigDecimal margenIzquierdo;

    private BigDecimal separacionHorizontal;

    private BigDecimal separacionVertical;

    /** Sólo lectura: el estado se cambia con darDeBaja/habilitar, nunca al guardar. */
    private EstadoRegistro estadoRegistro;

    /** Sólo lectura: se cambia con marcarPredeterminado, nunca al guardar. */
    private boolean predeterminado;

    /** "50 x 25 mm" o "70 x 37 mm, 24 por hoja". */
    public String getMedidas() {
        String medidas = mm(ancho) + " x " + mm(alto) + " mm";
        return esTermico() ? medidas : medidas + ", " + etiquetasPorPagina() + " por hoja";
    }

    private static String mm(BigDecimal valor) {
        return valor == null ? "?" : valor.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    public boolean isActivo() {
        return estadoRegistro == null || estadoRegistro == EstadoRegistro.ACTIVO;
    }

    public boolean esTermico() {
        return tipo == TipoEtiqueta.ROLLO_TERMICO;
    }

    /** Etiquetas por página: 1 en rollo térmico; filas por columnas en hoja A4. */
    public int etiquetasPorPagina() {
        if (esTermico() || filas == null || columnas == null) {
            return 1;
        }
        return filas * columnas;
    }

    @Override
    public String toString() {
        return nombre;
    }
}
