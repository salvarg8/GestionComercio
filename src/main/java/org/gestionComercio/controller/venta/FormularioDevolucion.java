package org.gestionComercio.controller.venta;

import org.gestionComercio.dto.venta.DetalleVentaDto;
import org.gestionComercio.dto.venta.DevolucionDto;
import org.gestionComercio.dto.venta.NuevaDevolucion;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.util.CalculoDevolucion;
import org.gestionComercio.util.CalculoDevolucion.Parte;
import org.gestionComercio.util.CantidadConUnidad;
import org.gestionComercio.util.CantidadUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Lo que se va cargando de una devolución y cuánto se le devuelve al cliente.
 * No depende del toolkit de JavaFX, así que se puede probar sin abrir ventanas.
 */
class FormularioDevolucion {

    /** Lo que se devuelve de un renglón. */
    private record Carga(BigDecimal cantidad, boolean reingresaStock) {
    }

    private final VentaDto venta;
    private final Map<Long, Carga> cargas = new LinkedHashMap<>();
    private boolean paraCambio;

    /** @param venta de {@code VentaService.obtener}, con sus renglones y devoluciones */
    FormularioDevolucion(VentaDto venta) {
        this.venta = venta;
    }

    /** @return true si a la venta le queda algo para devolver */
    static boolean quedaAlgo(VentaDto venta) {
        FormularioDevolucion formulario = new FormularioDevolucion(venta);
        return venta.getDetalles().stream().anyMatch(d -> formulario.queda(d).signum() > 0);
    }

    BigDecimal yaDevuelta(DetalleVentaDto renglon) {
        return venta.getDevoluciones().stream()
                .flatMap(d -> d.renglones().stream())
                .filter(r -> r.detalleVentaId().equals(renglon.getId()))
                .map(DevolucionDto.Renglon::cantidad)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Cuánto se puede devolver todavía del renglón. */
    BigDecimal queda(DetalleVentaDto renglon) {
        return renglon.getCantidad().subtract(yaDevuelta(renglon));
    }

    /**
     * @param texto la cantidad escrita; vacía o cero, no se devuelve nada de ese renglón
     * @throws IllegalArgumentException con el mensaje para el usuario si no es válida
     */
    void cargar(DetalleVentaDto renglon, String texto, boolean reingresaStock) {

        cargas.remove(renglon.getId());

        BigDecimal cantidad;

        try {
            cantidad = "0".equals(texto == null ? null : texto.trim())
                    ? null : CantidadConUnidad.leer(texto, renglon.getProductoUnidadMedida());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(renglon.getProductoNombre() + ": " + e.getMessage());
        }

        if (cantidad == null) {
            return;
        }

        UnidadMedida unidad = renglon.getProductoUnidadMedida();

        if (unidad != null && !unidad.isFraccionable() && !CantidadUtils.esEntera(cantidad)) {
            throw new IllegalArgumentException(renglon.getProductoNombre() + ": la cantidad tiene que ser entera.");
        }

        if (cantidad.compareTo(queda(renglon)) > 0) {
            throw new IllegalArgumentException(renglon.getProductoNombre() + ": se pueden devolver hasta "
                    + VentaFormato.cantidad(queda(renglon), renglon.getProductoUnidadMedida()) + ".");
        }

        cargas.put(renglon.getId(), new Carga(cantidad, reingresaStock));
    }

    void paraCambio(boolean paraCambio) {
        this.paraCambio = paraCambio;
    }

    boolean vacio() {
        return cargas.isEmpty();
    }

    /** Lo que le corresponde al cliente, con su parte del descuento de la venta. */
    BigDecimal importe() {

        BigDecimal subtotal = venta.getDetalles().stream()
                .filter(d -> cargas.containsKey(d.getId()))
                .map(d -> CalculoDevolucion.subtotal(
                        d.getCantidad(), d.getSubtotal(), yaDevuelta(d), cargas.get(d.getId()).cantidad()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return CalculoDevolucion.importe(venta.getSubtotal(), venta.getDescuento(),
                sumar(DevolucionDto::subtotal), sumar(DevolucionDto::importe), subtotal);
    }

    private BigDecimal sumar(Function<DevolucionDto, BigDecimal> importe) {
        return venta.getDevoluciones().stream().map(importe).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Cómo se le devuelve el importe al cliente, para avisarlo antes de confirmar. */
    String efectos() {

        BigDecimal importe = importe();

        if (importe.signum() == 0) {
            return "";
        }

        if (paraCambio) {
            return VentaFormato.importe(importe) + " quedan a favor del cliente, para usarlos en otra venta.";
        }

        List<Parte> pagos = venta.getPagos().stream().map(p -> new Parte(p.formaPago(), p.importe())).toList();
        List<Parte> anteriores = venta.getDevoluciones().stream()
                .flatMap(d -> d.reintegros().stream())
                .map(r -> new Parte(r.formaPago(), r.importe()))
                .toList();

        return CalculoDevolucion.reintegros(pagos, anteriores, importe).stream()
                .map(this::efecto)
                .collect(Collectors.joining("\n"));
    }

    private String efecto(Parte parte) {

        String importe = VentaFormato.importe(parte.importe());

        return switch (parte.formaPago()) {
            case EFECTIVO -> venta.getCajaId() == null
                    ? importe + " en efectivo. La venta se hizo sin caja: no se registra el egreso."
                    : importe + " en efectivo: se registra el egreso en la caja.";
            case CUENTA_CORRIENTE -> importe + " se descuentan de la cuenta corriente del cliente.";
            case CREDITO_DEVOLUCION -> importe + " vuelven a quedar a favor del cliente, para usarlos en otra venta.";
            case MERCADO_PAGO -> conQr()
                    ? importe + " por Mercado Pago: se pide el reembolso de esa parte del cobro con QR."
                    : porFuera(parte.formaPago(), importe);
            case TARJETA_DEBITO, TARJETA_CREDITO, TRANSFERENCIA -> porFuera(parte.formaPago(), importe);
        };
    }

    private boolean conQr() {
        return venta.getCobroQr() != null && venta.getCobroQr().getEstado() == EstadoCobroQr.ACREDITADO;
    }

    private static String porFuera(FormaPago formaPago, String importe) {
        return importe + " (" + formaPago.getDescripcion() + "): devuélvalos por fuera del sistema.";
    }

    NuevaDevolucion pedido(String motivo) {

        List<NuevaDevolucion.Renglon> renglones = new ArrayList<>();
        cargas.forEach((id, c) -> renglones.add(
                new NuevaDevolucion.Renglon(id, c.cantidad(), c.reingresaStock())));

        return new NuevaDevolucion(venta.getId(), motivo, paraCambio, renglones);
    }

}
