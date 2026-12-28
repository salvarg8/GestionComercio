package org.gestionComercio.service;

import org.gestionComercio.dto.presupuesto.PresupuestoDto;
import org.gestionComercio.dto.presupuesto.PresupuestoParaVender;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.enums.EstadoPresupuesto;

import java.time.LocalDate;
import java.util.List;

/** Presupuestos. No mueven stock, caja ni cuenta corriente. */
public interface PresupuestoService {

    /**
     * Guarda como presupuesto lo cargado en el punto de venta, con los precios
     * y las promociones de hoy. No hace falta caja abierta ni stock. Requiere
     * PRESUPUESTO_CREAR.
     *
     * @param carrito       cliente, descuento y renglones; el resto no se usa
     * @param validoHasta   último día en que se respetan los precios, desde hoy hasta un año
     * @param observaciones opcional
     * @throws org.gestionComercio.exception.ValidationException si los datos no son válidos o
     *         cambió un precio desde que se mostró
     */
    PresupuestoDto guardar(VentaDto carrito, LocalDate validoHasta, String observaciones);

    /**
     * Requiere PRESUPUESTO_VER.
     *
     * @param estado null para todos
     */
    List<PresupuestoDto> listar(LocalDate desde, LocalDate hasta, EstadoPresupuesto estado);

    /** Con sus renglones. Requiere PRESUPUESTO_VER. */
    PresupuestoDto obtener(Long id);

    /** Requiere PRESUPUESTO_VER o PRESUPUESTO_CREAR. */
    byte[] generarPdf(Long id);

    /**
     * Lo que se carga en el punto de venta para convertirlo. No cambia nada: se
     * convierte al registrar la venta. Requiere PRESUPUESTO_VER y VENTA_CREAR.
     *
     * @throws org.gestionComercio.exception.BusinessException si ya se convirtió o se anuló
     */
    PresupuestoParaVender paraVender(Long id);

    /** Anula uno pendiente o vencido; sigue en el listado. Requiere PRESUPUESTO_ANULAR. */
    PresupuestoDto anular(Long id, String motivo);

}
