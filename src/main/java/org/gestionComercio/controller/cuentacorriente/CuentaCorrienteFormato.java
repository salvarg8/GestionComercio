package org.gestionComercio.controller.cuentacorriente;

import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.cuentacorriente.MovimientoCuentaCorrienteDto;
import org.gestionComercio.dto.cuentacorriente.RecargoCuentaCorrienteDto;
import org.gestionComercio.enums.EstadoVenta;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.TipoMovimientoCuentaCorriente;
import org.gestionComercio.report.ReciboPagoPdf;
import org.gestionComercio.util.CurrencyUtils;
import org.gestionComercio.util.DateUtils;
import org.gestionComercio.util.NumberUtils;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Textos, estilos y validaciones de la pantalla de cuenta corriente. No
 * dependen del toolkit de JavaFX, así que se pueden probar sin abrir ventanas.
 *
 * <p>En el libro el saldo es positivo si el cliente debe y negativo si tiene
 * saldo a favor; los importes de los movimientos llevan signo (positivo suma
 * deuda, negativo la descuenta).
 */
final class CuentaCorrienteFormato {

    /** Mayor importe que acepta la base (precision 12, scale 2). */
    static final BigDecimal IMPORTE_MAXIMO = new BigDecimal("9999999999.99");

    /** Largo máximo de la observación de un pago (el servicio la agrega a la descripción). */
    static final int OBSERVACION_MAX = 200;

    /** Largo máximo del motivo de anulación (columna varchar 255). */
    static final int MOTIVO_MAX = 255;

    private CuentaCorrienteFormato() {
    }

    static String importe(BigDecimal importe) {
        return CurrencyUtils.format(importe);
    }

    /** "$ 1.500,00", "$ 200,00 a favor" o "$ 0,00": un saldo como se lee en la tabla. */
    static String saldo(BigDecimal saldo) {
        BigDecimal valor = Objects.requireNonNullElse(saldo, BigDecimal.ZERO);
        return valor.signum() < 0 ? importe(valor.negate()) + " a favor" : importe(valor);
    }

    /** Título de la tarjeta del saldo: "Debe", "Saldo a favor" o "Saldo". */
    static String tituloSaldo(BigDecimal saldo) {
        int signo = Objects.requireNonNullElse(saldo, BigDecimal.ZERO).signum();
        return signo > 0 ? "Debe" : signo < 0 ? "Saldo a favor" : "Saldo";
    }

    /** Valor de la tarjeta del saldo, sin signo: "$ 1.500,00", o "Al día" si no debe nada. */
    static String valorSaldo(BigDecimal saldo) {
        BigDecimal valor = Objects.requireNonNullElse(saldo, BigDecimal.ZERO);
        return valor.signum() == 0 ? "Al día" : importe(valor.abs());
    }

    /** Clase de estilo de la tarjeta del saldo: en rojo si debe, destacada si tiene saldo a favor. */
    static String estiloSaldo(BigDecimal saldo) {
        int signo = Objects.requireNonNullElse(saldo, BigDecimal.ZERO).signum();
        return signo > 0 ? "tarjeta-peligro" : signo < 0 ? "tarjeta-destacada" : null;
    }

    /** Columna "Debe": lo que el movimiento sumó a la deuda; vacío si la descontó. */
    static String debe(MovimientoCuentaCorrienteDto movimiento) {
        BigDecimal valor = movimiento.getImporte();
        return valor != null && valor.signum() > 0 ? importe(valor) : "";
    }

    /** Columna "Haber": lo que el movimiento descontó de la deuda; vacío si la sumó. */
    static String haber(MovimientoCuentaCorrienteDto movimiento) {
        BigDecimal valor = movimiento.getImporte();
        return valor != null && valor.signum() < 0 ? importe(valor.negate()) : "";
    }

    /**
     * Estado que se muestra en la fila: el de la venta (pendiente, pagada o
     * anulada) en el movimiento de una venta, "Anulado" en un pago anulado.
     *
     * @return null si no lleva distintivo
     */
    static String estado(MovimientoCuentaCorrienteDto movimiento) {

        TipoMovimientoCuentaCorriente tipo = movimiento.getTipo();

        if (tipo == TipoMovimientoCuentaCorriente.VENTA) {
            return movimiento.getVentaEstado() == null ? null : movimiento.getVentaEstado().getDescripcion();
        }

        return movimiento.isAnulado() ? "Anulado" : null;
    }

    /** Clase de estilo del distintivo de {@link #estado}. */
    static String estiloEstado(MovimientoCuentaCorrienteDto movimiento) {

        if (movimiento.getTipo() == TipoMovimientoCuentaCorriente.VENTA && movimiento.getVentaEstado() != null) {
            return switch (movimiento.getVentaEstado()) {
                case PAGADA -> "estado-activo";
                case PENDIENTE -> "movimiento-ajuste";
                case CANCELADA, ANULADA -> "stock-bajo";
            };
        }

        return "stock-bajo";
    }

    /** Sólo los pagos tienen comprobante para imprimir. */
    static boolean tieneComprobante(MovimientoCuentaCorrienteDto movimiento) {
        return movimiento.getTipo() == TipoMovimientoCuentaCorriente.PAGO;
    }

    /** Se anulan los pagos que todavía no se anularon. */
    static boolean anulable(MovimientoCuentaCorrienteDto movimiento) {
        return movimiento.getTipo() == TipoMovimientoCuentaCorriente.PAGO && !movimiento.isAnulado();
    }

    /** "Pendientes: 3 ventas" o "Sin ventas pendientes". */
    static String ventasPendientes(List<MovimientoCuentaCorrienteDto> historial) {

        long pendientes = historial.stream()
                .filter(m -> m.getTipo() == TipoMovimientoCuentaCorriente.VENTA)
                .filter(m -> m.getVentaEstado() == EstadoVenta.PENDIENTE)
                .count();

        return pendientes == 0 ? "Sin ventas pendientes"
                : pendientes == 1 ? "1 venta pendiente" : pendientes + " ventas pendientes";
    }

    /** "Resumen-cuenta_Romero-Carla_2026-12-23.pdf": sin acentos ni espacios. */
    static String nombreArchivoResumen(ClienteDto cliente, LocalDate hasta) {

        String nombre = Normalizer.normalize(Objects.toString(cliente.getNombreCompleto(), ""), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^\\p{Alnum}]+", "-")
                .replaceAll("(^-|-$)", "");

        return "Resumen-cuenta_" + nombre + "_" + hasta + ".pdf";
    }

    /** "Sin límite", "Sin crédito" (límite cero) o el importe del límite. */
    static String limite(BigDecimal limite) {
        return limite == null ? "Sin límite" : limite.signum() == 0 ? "Sin crédito" : importe(limite);
    }

    /**
     * Cuánto puede comprar todavía en cuenta corriente: "Disponible: $ 2.000,00",
     * "Excedido en $ 500,00" si debe más que su límite (porque se autorizó), o
     * vacío sin límite.
     */
    static String disponible(BigDecimal limite, BigDecimal saldo) {

        if (limite == null) {
            return "";
        }

        BigDecimal disponible = limite.subtract(saldo == null ? BigDecimal.ZERO : saldo);

        return disponible.signum() < 0
                ? "Excedido en " + importe(disponible.negate())
                : "Disponible: " + importe(disponible);
    }

    /** "$ 5.000,00 el 18/12/2026 10:30" del último pago vigente, o "Sin pagos". */
    static String ultimoPago(List<MovimientoCuentaCorrienteDto> historial) {

        MovimientoCuentaCorrienteDto ultimo = null;

        for (MovimientoCuentaCorrienteDto m : historial) {
            if (m.getTipo() == TipoMovimientoCuentaCorriente.PAGO && !m.isAnulado()) {
                ultimo = m;
            }
        }

        return ultimo == null ? "Sin pagos"
                : importe(ultimo.getImporte().negate()) + " el "
                + DateUtils.format(ultimo.getFecha());
    }

    /** Formas de pago con que se puede pagar la cuenta (todas menos cuenta corriente). */
    static FormaPago[] formasDePago() {
        return FormaPago.delPuntoDeVenta();
    }

    /** Importe que se propone al registrar un pago: la deuda, o vacío si no debe. */
    static String importeSugerido(BigDecimal saldo) {
        return saldo != null && saldo.signum() > 0 ? NumberUtils.formatDecimalEditable(saldo) : "";
    }

    /** Saldo que queda después de pagar {@code importe}. */
    static BigDecimal saldoDespuesDelPago(BigDecimal saldo, BigDecimal importe) {
        return Objects.requireNonNullElse(saldo, BigDecimal.ZERO).subtract(importe);
    }

    /**
     * @return el mensaje de error del importe de un pago, o null si es válido
     */
    /** El error del porcentaje de un recargo, o null si es válido (mismas reglas que el servicio). */
    static String errorPorcentaje(BigDecimal porcentaje) {

        if (porcentaje == null) {
            return "Ingrese el porcentaje del recargo.";
        }

        if (porcentaje.signum() <= 0) {
            return "El porcentaje debe ser mayor que cero.";
        }

        if (porcentaje.compareTo(RecargoCuentaCorrienteDto.PORCENTAJE_MAXIMO) > 0) {
            return "El porcentaje no puede superar el 100 %.";
        }

        if (porcentaje.stripTrailingZeros().scale() > 2) {
            return "El porcentaje admite hasta dos decimales.";
        }

        return null;
    }

    /** "Se aplicó un recargo de $ 684,00. Ahora debe $ 14.364,00." */
    static String recargoAplicado(MovimientoCuentaCorrienteDto recargo) {
        return "Se aplicó un recargo de " + importe(recargo.getImporte()) + ". Ahora debe "
                + saldo(recargo.getSaldo()) + ".";
    }

    static String errorImporte(BigDecimal importe) {

        if (importe == null) {
            return "Ingrese el importe que paga el cliente.";
        }

        if (importe.signum() <= 0) {
            return "El importe debe ser mayor que cero.";
        }

        if (importe.stripTrailingZeros().scale() > 2) {
            return "El importe admite hasta dos decimales.";
        }

        if (importe.compareTo(IMPORTE_MAXIMO) > 0) {
            return "El importe supera el máximo permitido.";
        }

        return null;
    }

    /** Qué pasa con la caja según la forma de pago, para avisarlo antes de registrar el pago. */
    static String efectosPago(FormaPago formaPago) {

        if (formaPago == null) {
            return "";
        }

        return switch (formaPago) {
            case EFECTIVO -> "El efectivo ingresa a su caja abierta como un cobro.";
            case MERCADO_PAGO -> "Se registra a mano: no se genera un cobro con QR. Verifique en Mercado Pago "
                    + "que el dinero se acreditó. No mueve la caja.";
            default -> "No mueve la caja.";
        };
    }

    /**
     * Qué pasa al anular un pago: la deuda vuelve a sumar y, si fue en
     * efectivo y entró a una caja, el dinero sale de la caja.
     */
    static String efectosAnulacion(MovimientoCuentaCorrienteDto pago) {

        String importe = importe(pago.getImporte() == null ? BigDecimal.ZERO : pago.getImporte().negate());

        String deuda = "El cliente vuelve a deber " + importe
                + " y las ventas que este pago cubría vuelven a quedar pendientes.";

        if (pago.getFormaPago() == FormaPago.EFECTIVO && pago.getCajaId() != null) {
            return deuda + " Se devuelven " + importe + " en efectivo: salen de la caja del pago si sigue "
                    + "abierta o, si no, de su caja abierta.";
        }

        return deuda + " La devolución del dinero al cliente, si corresponde, se hace por fuera del sistema.";
    }

    /** Mensaje al terminar de anular un pago. */
    static String pagoAnulado(MovimientoCuentaCorrienteDto pago) {

        String importe = importe(pago.getImporte() == null ? BigDecimal.ZERO : pago.getImporte().negate());

        return pago.getFormaPago() == FormaPago.EFECTIVO && pago.getCajaId() != null
                ? "Pago anulado. Se registró en caja la devolución de " + importe + " en efectivo."
                : "Pago anulado. La deuda volvió a sumar " + importe + ".";
    }

    /** "Recibo-00000012": nombre del archivo y del trabajo de impresión. */
    static String nombreArchivo(Long pagoId) {
        return "Recibo-" + ReciboPagoPdf.numero(pagoId);
    }
}
