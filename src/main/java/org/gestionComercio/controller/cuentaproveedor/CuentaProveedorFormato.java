package org.gestionComercio.controller.cuentaproveedor;

import org.gestionComercio.dto.cuentaproveedor.CuentaProveedorDto;
import org.gestionComercio.dto.cuentaproveedor.MovimientoProveedorDto;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.TipoMovimientoProveedor;
import org.gestionComercio.util.CurrencyUtils;
import org.gestionComercio.util.DateUtils;
import org.gestionComercio.util.NumberUtils;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Textos y validaciones de la cuenta de un proveedor. No dependen del toolkit de JavaFX. */
final class CuentaProveedorFormato {

    /** Largo de la observación de un pago y del detalle de una deuda (los limita el servicio). */
    static final int DETALLE_MAX = 200;

    static final int MOTIVO_MAX = 255;

    private CuentaProveedorFormato() {
    }

    static String importe(BigDecimal importe) {
        return CurrencyUtils.format(importe);
    }

    /** "$ 1.500,00", "$ 200,00 a favor" o "$ 0,00". */
    static String saldo(BigDecimal saldo) {
        return saldo.signum() < 0 ? importe(saldo.negate()) + " a favor" : importe(saldo);
    }

    static String tituloSaldo(BigDecimal saldo) {
        return saldo.signum() > 0 ? "Se le debe" : saldo.signum() < 0 ? "Saldo a favor" : "Saldo";
    }

    static String valorSaldo(BigDecimal saldo) {
        return saldo.signum() == 0 ? "Al día" : importe(saldo.abs());
    }

    static String vencido(CuentaProveedorDto cuenta) {
        return cuenta.vencido().signum() == 0 ? "Nada vencido" : importe(cuenta.vencido());
    }

    static String proximoVencimiento(CuentaProveedorDto cuenta) {
        return cuenta.proximoVencimiento() == null ? "Sin vencimientos" : DateUtils.format(cuenta.proximoVencimiento());
    }

    /** Lo que el movimiento sumó a la deuda; vacío si la descontó. */
    static String suma(MovimientoProveedorDto m) {
        return m.importe().signum() > 0 ? importe(m.importe()) : "";
    }

    /** Lo que el movimiento descontó de la deuda; vacío si la sumó. */
    static String resta(MovimientoProveedorDto m) {
        return m.importe().signum() < 0 ? importe(m.importe().negate()) : "";
    }

    static String vencimiento(MovimientoProveedorDto m) {
        return m.vencimiento() == null ? "" : DateUtils.format(m.vencimiento());
    }

    /** "Anulado", "Pagada", "Vencida", "Pendiente" o "Falta $ …" si se pagó una parte; null si no lleva estado. */
    static String estado(MovimientoProveedorDto m, LocalDate hoy) {

        if (m.anulado()) {
            return "Anulado";
        }

        if (m.pendiente() == null) {
            return null;
        }

        if (m.pendiente().signum() == 0) {
            return "Pagada";
        }

        String parte = m.pendiente().compareTo(m.importe()) < 0 ? ": falta " + importe(m.pendiente()) : "";
        return (vencida(m, hoy) ? "Vencida" : "Pendiente") + parte;
    }

    static String estiloEstado(MovimientoProveedorDto m, LocalDate hoy) {
        return m.anulado() || vencida(m, hoy) ? "stock-bajo"
                : m.pendiente() != null && m.pendiente().signum() == 0 ? "estado-activo" : "movimiento-ajuste";
    }

    private static boolean vencida(MovimientoProveedorDto m, LocalDate hoy) {
        return m.pendiente() != null && m.pendiente().signum() > 0
                && m.vencimiento() != null && m.vencimiento().isBefore(hoy);
    }

    /** Los pagos y las deudas anteriores sin anular; las compras se anulan desde su listado. */
    static boolean anulable(MovimientoProveedorDto m) {
        return !m.anulado() && (m.tipo() == TipoMovimientoProveedor.PAGO
                || m.tipo() == TipoMovimientoProveedor.DEUDA_ANTERIOR);
    }

    /** El importe que se propone para un pago: toda la deuda, o vacío si no hay. */
    static String importeSugerido(BigDecimal saldo) {
        return saldo.signum() > 0 ? NumberUtils.formatDecimalEditable(saldo) : "";
    }

    /**
     * @return el importe escrito, o null si está vacío
     * @throws IllegalArgumentException con el mensaje para el usuario si no es válido
     */
    static BigDecimal leerImporte(String texto) {

        if (texto == null || texto.isBlank()) {
            return null;
        }

        BigDecimal importe;

        try {
            importe = NumberUtils.parseDecimal(texto);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Ingrese un importe válido.");
        }

        if (importe.signum() <= 0) {
            throw new IllegalArgumentException("El importe debe ser mayor que cero.");
        }

        if (importe.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("El importe admite hasta dos decimales.");
        }

        return importe;
    }

    static String efectosPago(FormaPago formaPago) {
        return formaPago == FormaPago.EFECTIVO
                ? "El efectivo sale de su caja abierta."
                : "No mueve la caja.";
    }

    static String efectosAnulacion(MovimientoProveedorDto m) {

        if (m.tipo() == TipoMovimientoProveedor.DEUDA_ANTERIOR) {
            return "La deuda se descuenta de la cuenta del proveedor. No mueve la caja.";
        }

        return "Se le vuelve a deber " + resta(m) + " al proveedor. " + (m.conCaja()
                ? "Se registrará un ingreso en la caja por el reintegro del efectivo."
                : "No mueve la caja.");
    }

}
