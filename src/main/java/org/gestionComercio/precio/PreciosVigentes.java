package org.gestionComercio.precio;

import lombok.RequiredArgsConstructor;
import org.gestionComercio.entity.DetallePresupuesto;
import org.gestionComercio.entity.ListaPrecio;
import org.gestionComercio.enums.EstadoPresupuesto;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.exception.EntityNotFoundException;
import org.gestionComercio.precio.PreciosLista.Presupuestado;
import org.gestionComercio.repository.ListaPrecioRepository;
import org.gestionComercio.repository.PresupuestoRepository;
import org.gestionComercio.service.ConfiguracionService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.stream.Collectors;

/** Lee los precios que corresponden a un cliente, a una lista o a un presupuesto, con el redondeo de la configuración. */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PreciosVigentes {

    private final ListaPrecioRepository listaPrecioRepository;
    private final ConfiguracionService configuracionService;
    private final PresupuestoRepository presupuestoRepository;

    /** @return {@link PreciosLista#SIN_LISTA} sin cliente, si no tiene lista o si su lista está dada de baja */
    public PreciosLista deCliente(Long clienteId) {
        return clienteId == null
                ? PreciosLista.SIN_LISTA
                : listaPrecioRepository.findDelCliente(clienteId).map(this::leer).orElse(PreciosLista.SIN_LISTA);
    }

    /**
     * Los de una venta: los del cliente y, si se vende un presupuesto que no
     * venció, los que se ofrecieron en él para sus productos.
     *
     * @param presupuestoId null si no se vende un presupuesto
     */
    public PreciosLista deVenta(Long clienteId, Long presupuestoId) {

        PreciosLista delCliente = deCliente(clienteId);

        return presupuestoId == null
                ? delCliente
                : presupuestoRepository.findConDetalles(presupuestoId)
                        .filter(p -> p.estadoAl(LocalDate.now()) == EstadoPresupuesto.PENDIENTE)
                        .map(p -> delCliente.conPresupuesto(p.getDetalles().stream()
                                .collect(Collectors.toMap(d -> d.getProducto().getId(), PreciosVigentes::ofrecido))))
                        .orElse(delCliente);
    }

    private static Presupuestado ofrecido(DetallePresupuesto d) {
        return new Presupuestado(d.getCantidad(), d.getPrecioUnitario(),
                d.getSubtotal().add(d.getDescuentoPromocion()), d.getDescuentoPromocion(), d.getPromocion());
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
