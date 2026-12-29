package org.gestionComercio.service;

import org.gestionComercio.dto.listaprecio.ListaPrecioDto;
import org.gestionComercio.dto.listaprecio.OpcionListaPrecio;
import org.gestionComercio.dto.listaprecio.PrecioFijoDto;
import org.gestionComercio.enums.FiltroEstado;
import org.gestionComercio.precio.PreciosLista;

import java.util.List;

/**
 * Listas de precios que se asignan a los clientes. No se eliminan: se dan de
 * baja (sus clientes pasan a pagar el precio de venta) y se pueden volver a
 * habilitar. Cambiarlas no altera las ventas ya registradas.
 */
public interface ListaPrecioService {

    /** Busca por nombre (texto vacío = todas), sin sus precios fijos. Requiere LISTA_PRECIO_VER. */
    List<ListaPrecioDto> buscar(String texto, FiltroEstado filtro);

    /** La lista con sus precios fijos. Requiere LISTA_PRECIO_GESTIONAR. */
    ListaPrecioDto obtener(Long id);

    /**
     * Crea la lista o, si tiene id, la modifica. Requiere LISTA_PRECIO_GESTIONAR.
     *
     * @throws org.gestionComercio.exception.ValidationException  si algún dato no es válido
     * @throws org.gestionComercio.exception.ConcurrencyException si otra persona la modificó mientras tanto
     */
    ListaPrecioDto guardar(ListaPrecioDto dto);

    /** Requiere LISTA_PRECIO_GESTIONAR. */
    void darDeBaja(Long id);

    /** Requiere LISTA_PRECIO_GESTIONAR. */
    void habilitar(Long id);

    /** Los productos activos para ponerles un precio fijo. Requiere LISTA_PRECIO_GESTIONAR. */
    List<PrecioFijoDto> productos();

    /** Las listas activas, para elegir una en un cliente o en las etiquetas. */
    List<OpcionListaPrecio> opciones();

    /** @param listaId null = el precio de venta */
    PreciosLista precios(Long listaId);

}
