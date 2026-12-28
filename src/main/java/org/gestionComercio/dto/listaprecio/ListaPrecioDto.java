package org.gestionComercio.dto.listaprecio;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.gestionComercio.dto.BaseDto;
import org.gestionComercio.enums.EstadoRegistro;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class ListaPrecioDto extends BaseDto {

    /** La leída al abrirla: si cambió mientras se editaba, no se guarda. */
    private Long version;

    private String nombre;

    /** Aumento (positivo) o rebaja (negativa) sobre el precio de venta; cero = el mismo precio. */
    private BigDecimal porcentaje;

    /** Todos los precios fijos: al guardar, los que no estén se quitan. Vacío en los listados. */
    @Builder.Default
    private List<PrecioFijoDto> fijos = new ArrayList<>();

    /** Sólo lectura. */
    private long cantidadFijos;

    /** Sólo lectura: clientes activos que tienen la lista. */
    private long cantidadClientes;

    /** Sólo lectura: el estado se cambia con darDeBaja/habilitar, nunca al guardar. */
    private EstadoRegistro estadoRegistro;

    public boolean isActiva() {
        return estadoRegistro == null || estadoRegistro == EstadoRegistro.ACTIVO;
    }

}
