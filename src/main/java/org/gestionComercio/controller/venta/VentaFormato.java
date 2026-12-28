package org.gestionComercio.controller.venta;

import javafx.scene.control.Label;
import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.dto.venta.DevolucionDto;
import org.gestionComercio.dto.venta.PagoVentaDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.enums.EstadoVenta;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.util.CantidadUtils;
import org.gestionComercio.util.CurrencyUtils;
import org.gestionComercio.util.NumberUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Formato y validaciones que comparten las pantallas de ventas. Las funciones
 * de texto no dependen del toolkit de JavaFX, así que se pueden probar sin
 * abrir ventanas.
 */
final class VentaFormato {

    /** Mayor importe que acepta el servicio (columna precision 12, scale 2). */
    static final BigDecimal IMPORTE_MAXIMO = new BigDecimal("9999999999.99");

    /** Largo máximo del motivo de anulación (columna varchar 255). */
    static final int MOTIVO_MAX = 255;

    private VentaFormato() {
    }

    static String importe(BigDecimal importe) {
        return CurrencyUtils.format(importe);
    }

    /**
     * Cantidad de un renglón con su unidad, en formato editable: "0,25 kg",
     * "3 caja". Los productos por unidad muestran sólo el número.
     */
    static String cantidad(BigDecimal cantidad, UnidadMedida unidad) {
        String numero = CantidadUtils.formatearEditable(cantidad);
        return conUnidad(unidad) ? numero + " " + unidad.getAbreviatura() : numero;
    }

    /** Precio unitario con su unidad: "$ 12.000,00 /kg". Los productos por unidad muestran sólo el importe. */
    static String precioUnitario(BigDecimal precio, UnidadMedida unidad) {
        String importe = importe(precio);
        return conUnidad(unidad) ? importe + " /" + unidad.getAbreviatura() : importe;
    }

    private static boolean conUnidad(UnidadMedida unidad) {
        return unidad != null && unidad != UnidadMedida.UNIDAD;
    }

    /** "Nombre Apellido (login)", o sólo el login si no hay nombre. */
    static String usuario(String nombreCompleto, String login) {

        String nombre = nombreCompleto == null ? "" : nombreCompleto.trim();

        if (nombre.isEmpty()) {
            return Objects.toString(login, "");
        }

        return login == null ? nombre : nombre + " (" + login + ")";
    }

    static String estiloEstado(EstadoVenta estado) {

        if (estado == null) {
            return "estado-inactivo";
        }

        return switch (estado) {
            case PAGADA -> "estado-activo";
            case PENDIENTE -> "movimiento-ajuste";
            case CANCELADA, ANULADA -> "stock-bajo";
        };
    }

    /** @return true si la venta todavía se puede anular (pagada o pendiente). */
    static boolean anulable(EstadoVenta estado) {
        return estado == EstadoVenta.PAGADA || estado == EstadoVenta.PENDIENTE;
    }

    /** @return true si la venta cuenta en el importe vendido (no anulada ni cancelada). */
    static boolean sumaAlImporte(EstadoVenta estado) {
        return estado != EstadoVenta.ANULADA && estado != EstadoVenta.CANCELADA;
    }

    /** Qué pasa al anular una venta que no se cobró con QR, para avisarlo antes de confirmar. */
    static String efectosAnulacion(FormaPago formaPago, BigDecimal total) {
        return efectosAnulacion(formaPago, total, null);
    }

    /**
     * Qué pasa al anular la venta, para avisarlo antes de confirmar: con el
     * stock, con la caja y con el dinero cobrado.
     *
     * @param cobroQr el cobro con QR de la venta, o null si no se cobró con QR
     */
    static String efectosAnulacion(FormaPago formaPago, BigDecimal total, CobroQrDto cobroQr) {

        String stock = "Los productos vendidos vuelven al stock.";
        String sinCaja = " No se registra ningún movimiento de caja.";

        if (cobroQr != null && cobroQr.getEstado() == EstadoCobroQr.ACREDITADO) {
            return stock + sinCaja + " Se devolverán " + importe(cobroQr.getImporte()) + " al cliente por "
                    + "Mercado Pago (reembolso total del cobro con QR).";
        }

        if (cobroQr != null && cobroQr.getEstado() != null && cobroQr.getEstado().conPago()) {
            return stock + sinCaja + " El cobro con QR ya tiene un reembolso en Mercado Pago ("
                    + cobroQr.getEstado().getDescripcion().toLowerCase() + "): no se pide otro.";
        }

        if (formaPago == FormaPago.EFECTIVO && total != null && total.signum() > 0) {
            return stock + " Se registrará un egreso de " + importe(total)
                    + " en caja para devolver el efectivo.";
        }

        if (formaPago == FormaPago.MERCADO_PAGO) {
            return stock + sinCaja + " El cobro por Mercado Pago se registró a mano (sin verificar): si corresponde, "
                    + "devuelva el dinero desde Mercado Pago, por fuera del sistema.";
        }

        if (formaPago == FormaPago.CREDITO_DEVOLUCION) {
            return stock + sinCaja + " El crédito de la devolución con que se pagó vuelve a quedar a favor del cliente.";
        }

        if (formaPago == FormaPago.CUENTA_CORRIENTE) {
            return stock + sinCaja + (total != null && total.signum() > 0
                    ? " Se descuentan " + importe(total) + " de la cuenta corriente del cliente: lo que ya haya "
                            + "pagado de esta venta queda como saldo a favor."
                    : "");
        }

        if (formaPago != null) {
            return stock + sinCaja + " Si corresponde devolver el dinero (" + formaPago.getDescripcion().toLowerCase()
                    + "), hágalo por fuera del sistema.";
        }

        return stock + sinCaja;
    }

    /** La forma de pago; si se combinaron varias, una por renglón con su importe. */
    static String formaPago(VentaDto venta) {

        if (!venta.esPagoCombinado()) {
            return venta.getFormaPagoDescripcion();
        }

        return venta.getPagos().stream()
                .map(p -> p.formaPago().getDescripcion() + ": " + importe(p.importe()))
                .collect(Collectors.joining("\n"));
    }

    /** Qué pasa al anular una venta con pago combinado: cada parte se devuelve según su forma de pago. */
    static String efectosAnulacionCombinada(List<PagoVentaDto> pagos) {

        BigDecimal efectivo = pagos.stream()
                .filter(p -> p.formaPago() == FormaPago.EFECTIVO)
                .map(PagoVentaDto::importe)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        boolean conCredito = pagos.stream().anyMatch(p -> p.formaPago() == FormaPago.CREDITO_DEVOLUCION);

        String resto = pagos.stream()
                .filter(p -> p.formaPago() != FormaPago.EFECTIVO && p.formaPago() != FormaPago.CREDITO_DEVOLUCION)
                .map(p -> importe(p.importe()) + " (" + p.formaPago().getDescripcion().toLowerCase() + ")")
                .collect(Collectors.joining(" y "));

        return "Los productos vendidos vuelven al stock."
                + (efectivo.signum() > 0
                        ? " Se registrará un egreso de " + importe(efectivo) + " en caja para devolver el efectivo."
                        : " No se registra ningún movimiento de caja.")
                + (conCredito ? " El crédito de la devolución que se usó vuelve a quedar a favor del cliente." : "")
                + (resto.isEmpty() ? "" : " Si corresponde devolver " + resto + ", hágalo por fuera del sistema.");
    }

    /**
     * Lo que se informa al registrar una venta en cuenta corriente: a qué
     * cuenta se cargó y, si el saldo a favor del cliente la cubrió, que quedó
     * pagada.
     *
     * @return null si la venta no es en cuenta corriente
     */
    static String cargaCuentaCorriente(VentaDto venta) {

        if (venta.getFormaPago() != FormaPago.CUENTA_CORRIENTE) {
            return null;
        }

        String cargada = "Se cargó a la cuenta corriente de " + venta.getClienteNombre() + ".";

        if (venta.getEstadoVenta() == EstadoVenta.PAGADA && venta.getTotal() != null && venta.getTotal().signum() > 0) {
            return cargada + " El saldo a favor del cliente la cubrió: quedó pagada.";
        }

        return cargada;
    }

    /**
     * Lo que se informa en el punto de venta cuando el cobro con QR terminó
     * sin pago (cancelado, vencido, rechazado o con error): la venta no se
     * registró y sigue cargada para cobrarla con otro medio de pago.
     */
    static String cobroQrSinVenta(CobroQrDto cobro) {

        String importe = importe(cobro.getImporte());
        EstadoCobroQr estado = cobro.getEstado();

        String queOcurrio = estado == EstadoCobroQr.CANCELADO
                ? "Se canceló el cobro con QR de " + importe + "."
                : "El cobro con QR de " + importe + " terminó sin pago ("
                        + (estado == null ? "sin estado" : estado.getDescripcion().toLowerCase()) + ").";

        return queOcurrio + " La venta NO se registró y no se cobró nada.\n\n"
                + "La venta sigue cargada: elija otro medio de pago y confírmela de nuevo para cobrarla.";
    }

    /**
     * Resultado del reembolso pedido al anular una venta cobrada con QR.
     *
     * @param hecho   true si Mercado Pago confirmó la devolución
     * @param mensaje qué pasó y, si no se confirmó, cómo seguirlo
     */
    record ResultadoReembolso(boolean hecho, String mensaje) {
    }

    /** Lo que se informa después de enviar a Mercado Pago el reembolso de una venta anulada. */
    static ResultadoReembolso resultadoReembolso(CobroQrDto cobro) {

        String importe = importe(cobro.getImporte());
        String detalle = cobro.getMensaje() == null || cobro.getMensaje().isBlank() ? "" : " " + cobro.getMensaje();
        String seguir = " Su estado se ve en el detalle de la venta y en Ventas > Cobros con QR sin resolver.";

        return switch (cobro.getEstado()) {
            case REEMBOLSADO -> new ResultadoReembolso(true, "Mercado Pago devolvió " + importe + " al cliente.");
            case REEMBOLSO_EN_PROCESO -> new ResultadoReembolso(false, "Se pidió a Mercado Pago el reembolso de "
                    + importe + " y todavía no lo confirmó." + detalle + " Se sigue consultando: no se reembolsa "
                    + "dos veces." + seguir);
            default -> new ResultadoReembolso(false, "Mercado Pago no hizo el reembolso de " + importe
                    + ": el dinero sigue sin devolver." + detalle + " Vuelva a pedirlo." + seguir);
        };
    }

    /** Lo que se informa si no se pudo enviar el reembolso desde esta PC (queda pedido, sin enviar). */
    static ResultadoReembolso reembolsoNoEnviado(CobroQrDto cobro, String error) {
        return new ResultadoReembolso(false, "No se pudo pedir a Mercado Pago el reembolso de "
                + importe(cobro.getImporte()) + (error == null || error.isBlank() ? "." : ": " + error)
                + " La venta quedó anulada y el reembolso pendiente: vuelva a pedirlo desde el detalle de la venta "
                + "o desde Ventas > Cobros con QR sin resolver (no se reembolsa dos veces).");
    }

    /**
     * Si al anular la venta quedó pedido un reembolso que hay que enviar a
     * Mercado Pago (la anulación lo deja en proceso, sin llamar).
     */
    static boolean reembolsoPorEnviar(VentaDto venta) {
        return venta != null && venta.getCobroQr() != null
                && venta.getCobroQr().getEstado() == EstadoCobroQr.REEMBOLSO_EN_PROCESO;
    }

    /** Cómo va el reembolso por Mercado Pago de una devolución. */
    static String reembolso(DevolucionDto devolucion) {

        String importe = importe(devolucion.reintegradoCon(FormaPago.MERCADO_PAGO));
        String detalle = devolucion.mensajeReembolso() == null ? "" : " " + devolucion.mensajeReembolso();

        return switch (devolucion.estadoReembolso()) {
            case DEVUELTO -> "Mercado Pago devolvió " + importe + " al cliente.";
            case EN_PROCESO -> "Mercado Pago recibió el pedido de reembolso de " + importe
                    + " y todavía no lo terminó. Consúltelo desde el detalle de la venta." + detalle;
            case PENDIENTE, RECHAZADO -> "Falta que Mercado Pago devuelva " + importe + "." + detalle
                    + " Se puede volver a pedir desde el detalle de la venta.";
        };
    }

    /** El estado de la venta; si está pagada y el cliente devolvió algo, "Con devolución". */
    static Label badgeEstado(VentaDto venta) {

        Label badge = badgeEstado(venta.getEstadoVenta());

        if (venta.getEstadoVenta() == EstadoVenta.PAGADA && venta.tieneDevoluciones()) {
            badge.setText("Con devolución");
            badge.getStyleClass().setAll("label", "estado-badge", "movimiento-ajuste");
        }

        return badge;
    }

    static Label badgeEstado(EstadoVenta estado) {
        Label badge = new Label(estado == null ? "" : estado.getDescripcion());
        badge.getStyleClass().setAll("label", "estado-badge", estiloEstado(estado));
        return badge;
    }

    /**
     * Interpreta un importe opcional escrito por el usuario (descuento, paga con).
     *
     * @return el importe, o null si el campo está vacío
     * @throws IllegalArgumentException con el mensaje para el usuario si no es válido
     */
    static BigDecimal leerImporte(String texto, String campo) {

        BigDecimal importe;

        try {
            importe = NumberUtils.parseDecimal(texto);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(campo + ": ingrese un importe válido.");
        }

        if (importe == null) {
            return null;
        }

        if (importe.signum() < 0) {
            throw new IllegalArgumentException(campo + " no puede ser negativo.");
        }

        if (importe.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException(campo + " admite hasta dos decimales.");
        }

        if (importe.compareTo(IMPORTE_MAXIMO) > 0) {
            throw new IllegalArgumentException(campo + " supera el máximo permitido.");
        }

        return importe;
    }
}
