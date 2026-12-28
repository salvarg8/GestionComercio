package org.gestionComercio.controller.venta;

import org.gestionComercio.dto.venta.CreditoDevolucion;
import org.gestionComercio.dto.venta.PagoVentaDto;
import org.gestionComercio.enums.FormaPago;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Los pagos con que se cubre el total de una venta entre varias formas de
 * pago, mientras se cargan en el punto de venta.
 */
class PagosCombinados {

    private final BigDecimal total;
    private final List<PagoVentaDto> pagos = new ArrayList<>();

    /** Efectivo recibido; null si no se indicó (paga justo). */
    private BigDecimal pagaCon;

    PagosCombinados(BigDecimal total) {
        this.total = total;
    }

    /**
     * Suma un pago. Otro con la misma forma de pago se agrega aparte (por
     * ejemplo, dos tarjetas), salvo el efectivo, que se junta en uno solo.
     *
     * @param texto importe escrito; vacío = todo lo que falta
     * @throws IllegalArgumentException con el mensaje para el usuario si no es válido
     */
    void agregar(FormaPago formaPago, String texto) {

        if (formaPago == null) {
            throw new IllegalArgumentException("Elija la forma de pago.");
        }

        BigDecimal falta = falta();

        if (falta.signum() == 0) {
            throw new IllegalArgumentException("El total ya está cubierto.");
        }

        BigDecimal importe = VentaFormato.leerImporte(texto, "El importe");

        if (importe == null) {
            importe = falta;
        }

        if (importe.signum() == 0) {
            throw new IllegalArgumentException("El importe debe ser mayor que cero.");
        }

        if (importe.compareTo(falta) > 0) {
            throw new IllegalArgumentException("El importe supera lo que falta cubrir ("
                    + VentaFormato.importe(falta) + ")."
                    + (formaPago == FormaPago.EFECTIVO
                            ? " Si paga con más efectivo, indíquelo en \"Paga con\" para calcular el vuelto."
                            : ""));
        }

        if (formaPago == FormaPago.EFECTIVO) {
            for (int i = 0; i < pagos.size(); i++) {
                if (pagos.get(i).formaPago() == FormaPago.EFECTIVO) {
                    pagos.set(i, new PagoVentaDto(FormaPago.EFECTIVO, pagos.get(i).importe().add(importe)));
                    return;
                }
            }
        }

        pagos.add(new PagoVentaDto(formaPago, importe));
    }

    /**
     * Usa lo que el cliente tiene a favor por una devolución: todo el saldo, o
     * lo que falta cubrir si es menos.
     *
     * @throws IllegalArgumentException si ya se está usando o no falta cubrir nada
     */
    void usarCredito(CreditoDevolucion credito) {

        if (pagos.stream().anyMatch(p -> credito.devolucionId().equals(p.devolucionId()))) {
            throw new IllegalArgumentException(
                    "La devolución N° " + credito.devolucionId() + " ya está entre los pagos.");
        }

        if (completo()) {
            throw new IllegalArgumentException("El total ya está cubierto.");
        }

        pagos.add(new PagoVentaDto(FormaPago.CREDITO_DEVOLUCION, credito.saldo().min(falta()),
                credito.devolucionId()));
    }

    void quitar(int posicion) {
        pagos.remove(posicion);
    }

    List<PagoVentaDto> pagos() {
        return List.copyOf(pagos);
    }

    /** Lo que falta para cubrir el total; nunca es negativo. */
    BigDecimal falta() {
        return pagos.stream().map(PagoVentaDto::importe).reduce(total, BigDecimal::subtract);
    }

    boolean completo() {
        return falta().signum() == 0;
    }

    /** La parte en efectivo; cero si no hay. */
    BigDecimal efectivo() {
        return pagos.stream()
                .filter(p -> p.formaPago() == FormaPago.EFECTIVO)
                .map(PagoVentaDto::importe)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * El efectivo recibido por la parte en efectivo.
     *
     * @param texto importe escrito; vacío = paga justo
     * @throws IllegalArgumentException con el mensaje para el usuario si no es válido o no alcanza
     */
    void recibir(String texto) {

        pagaCon = null;

        BigDecimal recibido = VentaFormato.leerImporte(texto, "El importe recibido");

        if (efectivo().signum() == 0 || recibido == null) {
            return;
        }

        if (recibido.compareTo(efectivo()) < 0) {
            throw new IllegalArgumentException("El importe recibido es menor que la parte en efectivo: faltan "
                    + VentaFormato.importe(efectivo().subtract(recibido)) + ".");
        }

        pagaCon = recibido;
    }

    /** @return null si no se indicó con cuánto paga la parte en efectivo */
    BigDecimal vuelto() {
        return pagaCon == null ? null : pagaCon.subtract(efectivo());
    }
}
