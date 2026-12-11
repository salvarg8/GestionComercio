package org.gestionComercio.service.impl;

import org.gestionComercio.dto.venta.DetalleVentaDto;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.repository.ProductoRepository;
import org.gestionComercio.util.CantidadUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Control del stock actual de los renglones de una venta, sin registrar nada.
 * Lo usan el punto de venta antes de confirmar y el cobro con QR antes de
 * pedir el pago: el control definitivo es el del inventario al descontarlo.
 */
final class StockDisponible {

    private StockDisponible() {
    }

    /**
     * Los renglones del mismo producto se suman. Los productos que no manejan
     * stock o permiten stock negativo nunca faltan.
     *
     * @return un mensaje por producto sin stock suficiente; vacío si alcanza para todos
     */
    static List<String> faltantes(ProductoRepository productoRepository, List<DetalleVentaDto> detalles) {

        if (detalles == null || detalles.isEmpty()) {
            return List.of();
        }

        Map<Long, BigDecimal> cantidades = new LinkedHashMap<>();

        for (DetalleVentaDto detalle : detalles) {
            if (detalle != null && detalle.getProductoId() != null && detalle.getCantidad() != null) {
                cantidades.merge(detalle.getProductoId(), detalle.getCantidad(), BigDecimal::add);
            }
        }

        Map<Long, Producto> productos = productoRepository.findAllById(cantidades.keySet()).stream()
                .collect(Collectors.toMap(Producto::getId, Function.identity()));

        List<String> faltantes = new ArrayList<>();

        cantidades.forEach((productoId, cantidad) -> {

            Producto producto = productos.get(productoId);

            if (producto == null
                    || !Boolean.TRUE.equals(producto.getManejaStock())
                    || Boolean.TRUE.equals(producto.getPermiteStockNegativo())
                    || producto.getStock().compareTo(cantidad) >= 0) {
                return;
            }

            faltantes.add("Stock insuficiente para \"" + producto.getNombre() + "\": disponible "
                    + CantidadUtils.formatear(producto.getStock()) + ", solicitado "
                    + CantidadUtils.formatear(cantidad) + ".");
        });

        return faltantes;
    }

}
