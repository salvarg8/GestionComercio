package org.gestionComercio.precio;

import lombok.RequiredArgsConstructor;
import org.gestionComercio.entity.ListaPrecio;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.exception.EntityNotFoundException;
import org.gestionComercio.repository.ListaPrecioRepository;
import org.gestionComercio.service.ConfiguracionService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.stream.Collectors;

/** Lee los precios que corresponden a un cliente o a una lista, con el redondeo de la configuración. */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PreciosVigentes {

    private final ListaPrecioRepository listaPrecioRepository;
    private final ConfiguracionService configuracionService;

    /** @return {@link PreciosLista#SIN_LISTA} sin cliente, si no tiene lista o si su lista está dada de baja */
    public PreciosLista deCliente(Long clienteId) {
        return clienteId == null
                ? PreciosLista.SIN_LISTA
                : listaPrecioRepository.findDelCliente(clienteId).map(this::leer).orElse(PreciosLista.SIN_LISTA);
    }

    /**
     * @param listaId null = el precio de venta
     * @throws EntityNotFoundException si no existe o está dada de baja
     */
    public PreciosLista deLista(Long listaId) {
        return listaId == null
                ? PreciosLista.SIN_LISTA
                : listaPrecioRepository.findByIdAndEstadoRegistro(listaId, EstadoRegistro.ACTIVO)
                        .map(this::leer)
                        .orElseThrow(() -> new EntityNotFoundException(
                                "La lista de precios elegida no existe o fue dada de baja."));
    }

    private PreciosLista leer(ListaPrecio lista) {
        return new PreciosLista(lista.getNombre(), lista.getPorcentaje(),
                configuracionService.vigente().getRedondeo(),
                listaPrecioRepository.buscarFijos(lista.getId()).stream()
                        .collect(Collectors.toMap(p -> p.getProducto().getId(), p -> p.getPrecio())));
    }

}
