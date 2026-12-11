package org.gestionComercio.controller.mercadopago;

import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.service.impl.mercadopago.SeguimientoCobroQr;

import java.time.LocalDateTime;

/**
 * Situación de un cobro con QR sin resolver y las acciones que admite, para
 * la pantalla de cobros sin resolver. Sin interfaz, para poder probarlo.
 */
public final class CobroQrFormato {

    /** Qué le pasa al cobro, desde el punto de vista de quien lo resuelve. */
    public enum Situacion {

        PAGADO_SIN_VENTA("Pagado sin venta", "sin-stock"),
        /** La venta se anuló y el dinero todavía no se devolvió (el reembolso falló o no se pidió). */
        REEMBOLSO_PENDIENTE("Venta anulada sin reembolso", "sin-stock"),
        ESPERANDO_PAGO("Esperando pago", "factura-pendiente"),
        VENCIDO_SIN_CONFIRMAR("Vencido sin confirmar", "stock-bajo"),
        CREACION_SIN_CONFIRMAR("Sin confirmar si se creó", "stock-bajo"),
        REEMBOLSO_EN_PROCESO("Reembolso en proceso", "movimiento-ajuste"),
        RESUELTO("Resuelto", "estado-inactivo");

        private final String texto;
        private final String estilo;

        Situacion(String texto, String estilo) {
            this.texto = texto;
            this.estilo = estilo;
        }

        public String texto() {
            return texto;
        }

        /** Clase de estilo de la etiqueta (estado-badge). */
        public String estilo() {
            return estilo;
        }
    }

    private CobroQrFormato() {
    }

    public static Situacion situacion(CobroQrDto cobro, LocalDateTime ahora) {

        EstadoCobroQr estado = cobro.getEstado();

        if (estado == null) {
            return Situacion.CREACION_SIN_CONFIRMAR;
        }

        if (estado == EstadoCobroQr.ACREDITADO) {
            if (cobro.getVentaId() == null) {
                return Situacion.PAGADO_SIN_VENTA;
            }
            return cobro.isVentaAnulada() ? Situacion.REEMBOLSO_PENDIENTE : Situacion.RESUELTO;
        }

        if (estado == EstadoCobroQr.REEMBOLSO_EN_PROCESO) {
            return Situacion.REEMBOLSO_EN_PROCESO;
        }

        if (estado.sinOrderConfirmada()) {
            return Situacion.CREACION_SIN_CONFIRMAR;
        }

        if (estado == EstadoCobroQr.ESPERANDO_PAGO) {
            return vencido(cobro, ahora) ? Situacion.VENCIDO_SIN_CONFIRMAR : Situacion.ESPERANDO_PAGO;
        }

        return Situacion.RESUELTO;
    }

    /** Si pasó el vencimiento más el margen en que Mercado Pago todavía puede informarlo. */
    public static boolean vencido(CobroQrDto cobro, LocalDateTime ahora) {
        return cobro.getVencimiento() != null
                && ahora.isAfter(cobro.getVencimiento().plus(SeguimientoCobroQr.MARGEN_VENCIMIENTO));
    }

    /** Volver a consultarlo en Mercado Pago (o reenviarlo, si no se sabe si se creó). */
    public static boolean puedeConsultar(CobroQrDto cobro) {
        return cobro.getEstado() != null && cobro.getEstado().pendiente();
    }

    public static boolean puedeCancelar(CobroQrDto cobro) {
        return cobro.getEstado() == EstadoCobroQr.ESPERANDO_PAGO;
    }

    public static boolean puedeRegistrarVenta(CobroQrDto cobro) {
        return cobro.getEstado() == EstadoCobroQr.ACREDITADO && cobro.getVentaId() == null;
    }

    /**
     * Pedir el reembolso, o repetir el pedido si quedó en proceso: de un cobro
     * sin venta o con la venta anulada.
     */
    public static boolean puedeReembolsar(CobroQrDto cobro) {
        return (cobro.getVentaId() == null || cobro.isVentaAnulada())
                && (cobro.getEstado() == EstadoCobroQr.ACREDITADO
                || cobro.getEstado() == EstadoCobroQr.REEMBOLSO_EN_PROCESO);
    }

    /** Sólo uno del que no se sabe si se creó, una vez vencido. */
    public static boolean puedeDescartar(CobroQrDto cobro, LocalDateTime ahora) {
        return cobro.getEstado() != null && cobro.getEstado().sinOrderConfirmada()
                && cobro.getVencimiento() != null && !ahora.isBefore(cobro.getVencimiento());
    }

    /** "Abierta", "Cerrada" o "Sin caja". */
    public static String caja(CobroQrDto cobro) {
        if (cobro.getCajaAbierta() == null) {
            return "Sin caja";
        }
        return cobro.getCajaAbierta() ? "Abierta" : "Cerrada";
    }

    /**
     * Cómo va la devolución del dinero de una venta anulada cobrada con QR,
     * para el detalle de la venta; null si no corresponde (la venta no está
     * anulada o no tiene cobro).
     */
    public static String reembolso(CobroQrDto cobro) {

        if (cobro == null || !cobro.isVentaAnulada() || cobro.getEstado() == null) {
            return null;
        }

        return switch (cobro.getEstado()) {
            case REEMBOLSADO -> "Mercado Pago confirmó la devolución al cliente.";
            case REEMBOLSO_EN_PROCESO -> "Pedido a Mercado Pago; todavía no confirmó la devolución. "
                    + "Se sigue consultando.";
            case ACREDITADO -> "Sin devolver: Mercado Pago no hizo el reembolso. Vuelva a pedirlo.";
            default -> cobro.getEstado().getDescripcion();
        };
    }

}
