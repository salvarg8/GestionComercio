package org.gestionComercio.service;

import org.gestionComercio.dto.promocion.OpcionPromocion;
import org.gestionComercio.dto.promocion.PromocionDto;
import org.gestionComercio.enums.AlcancePromocion;
import org.gestionComercio.enums.FiltroEstado;

import java.util.List;

/**
 * Promociones que el punto de venta aplica solas. No se eliminan: se dan de
 * baja y se pueden volver a habilitar. Cambiarlas no altera las ventas ya
 * registradas, que guardan lo que se les aplicó.
 */
public interface PromocionService {

    /** Busca por nombre (texto vacío = todas). Requiere PROMOCION_VER. */
    List<PromocionDto> buscar(String texto, FiltroEstado filtro);

    /**
     * Crea la promoción o, si tiene id, la modifica. Requiere PROMOCION_GESTIONAR.
     *
     * @throws org.gestionComercio.exception.ValidationException si algún dato no es válido
     */
    PromocionDto guardar(PromocionDto dto);

    /** Requiere PROMOCION_GESTIONAR. */
    void darDeBaja(Long id);

    /** Requiere PROMOCION_GESTIONAR. */
    void habilitar(Long id);

    /** Los productos, categorías o marcas activos para elegir. Requiere PROMOCION_GESTIONAR. */
    List<OpcionPromocion> opciones(AlcancePromocion alcance);

}
