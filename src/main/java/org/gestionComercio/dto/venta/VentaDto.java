package org.gestionComercio.dto.venta;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.gestionComercio.dto.BaseDto;
import org.gestionComercio.dto.arca.ComprobanteArcaDto;
import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.enums.EstadoVenta;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.TipoComprobante;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Una venta con sus renglones.
 *
 * <p>Para registrarla se informan el tipo de comprobante (opcional, ticket por
 * defecto), el cliente (opcional), la forma de pago, el descuento (opcional,
 * importe en pesos) y los renglones. La fecha, el número de comprobante, el
 * usuario, la caja, los precios y los totales los completa el servicio.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class VentaDto extends BaseDto {

    /** Lo que ahorró el cliente por las promociones; ya está descontado del subtotal. */
    public BigDecimal ahorroPorPromociones() {
        return detalles == null ? BigDecimal.ZERO : detalles.stream()
                .filter(DetalleVentaDto::conPromocion)
                .map(DetalleVentaDto::getDescuentoPromocion)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public static final String CONSUMIDOR_FINAL = "Consumidor final";

    private LocalDateTime fecha;

    /**
     * Al registrar: null = ticket. Se aceptan ticket, remito y, con la
     * facturación electrónica habilitada, la factura que corresponda al cliente.
     */
    private TipoComprobante tipoComprobante;

    /** Correlativo dentro del tipo; lo asigna el servicio. Null en las facturas (ver {@link #factura}). */
    private Long numeroComprobante;

    /** Null para consumidor final. */
    private Long clienteId;

    /** "Apellido, Nombre" del cliente, o "Consumidor final" si no tiene. */
    private String clienteNombre;

    /**
     * Nombre de la lista de precios con que se calculó; null si se usó el
     * precio de venta. Al registrar es la que se mostró: la que se aplica es
     * siempre la del cliente.
     */
    private String listaPrecios;

    /**
     * El presupuesto del que sale la venta; null si no sale de uno. Al
     * registrarla, el presupuesto queda convertido y, si no venció, se
     * respetan sus precios. No se informa en los listados.
     */
    private Long presupuestoId;

    /** La forma de pago de toda la venta; null si se combinaron varias (ver {@link #pagos}). */
    private FormaPago formaPago;

    /**
     * Cuánto se pagó con cada forma de pago. Al registrar se completa sólo para
     * combinar varias, y tienen que sumar el total de la venta.
     */
    @Builder.Default
    private List<PagoVentaDto> pagos = new ArrayList<>();

    /** Suma de los subtotales de los renglones. */
    private BigDecimal subtotal;

    /** Importe que se descuenta del subtotal (cero o más). */
    private BigDecimal descuento;

    /** Subtotal − descuento. */
    private BigDecimal total;

    private EstadoVenta estadoVenta;

    private Long cajaId;

    private Long usuarioId;

    /** Nombre de usuario (login) del vendedor. */
    private String usuarioNombre;

    /** Nombre y apellido del vendedor. */
    private String usuarioNombreCompleto;

    /** Sólo en ventas anuladas. */
    private LocalDateTime fechaAnulacion;

    /** Sólo en ventas anuladas. */
    private String motivoAnulacion;

    /** Nombre y apellido de quien anuló la venta (sólo en ventas anuladas). */
    private String usuarioAnulacionNombreCompleto;

    /** Quién autorizó superar el límite de crédito del cliente; null si no hizo falta. */
    private String usuarioAutorizacionCreditoNombreCompleto;

    @Builder.Default
    private List<DetalleVentaDto> detalles = new ArrayList<>();

    /** Factura electrónica (sólo en facturas). */
    private ComprobanteArcaDto factura;

    /** Nota de crédito electrónica (sólo en facturas anuladas después de autorizadas). */
    private ComprobanteArcaDto notaCredito;

    /**
     * Cobro con QR de Mercado Pago con que se pagó la venta (sin renglones):
     * en una venta anulada, muestra cómo va su reembolso. Null si no se cobró
     * con QR y en los listados.
     */
    private CobroQrDto cobroQr;

    /** Suma de las devoluciones; null en una venta recién registrada. */
    private BigDecimal importeDevuelto;

    /** Las devoluciones de la venta, de la más vieja a la más nueva. Sólo al pedir una venta, no en los listados. */
    @Builder.Default
    private List<DevolucionDto> devoluciones = new ArrayList<>();

    /** @return true si el cliente devolvió algo de esta venta */
    public boolean tieneDevoluciones() {
        return devoluciones != null && !devoluciones.isEmpty()
                || importeDevuelto != null && importeDevuelto.signum() > 0;
    }

    /** Lo que queda de la venta después de sus devoluciones. */
    public BigDecimal getTotalNeto() {
        return total == null || importeDevuelto == null ? total : total.subtract(importeDevuelto);
    }

    /** @return true si se combinaron varias formas de pago */
    public boolean esPagoCombinado() {
        return formaPago == null && pagos != null && pagos.size() > 1;
    }

    /** "Efectivo", o "Efectivo + Transferencia" si se combinaron; vacío si no tiene. */
    public String getFormaPagoDescripcion() {

        if (!esPagoCombinado()) {
            return Objects.toString(formaPago, "");
        }

        return pagos.stream()
                .map(p -> p.formaPago().getDescripcion())
                .distinct()
                .collect(Collectors.joining(" + "));
    }

    /**
     * "Ticket N° 00000012", "Factura B N° 0003-00000123" o "Factura B
     * (pendiente de CAE)"; vacío si la venta todavía no tiene comprobante.
     */
    public String getComprobante() {

        if (factura != null) {
            return factura.getComprobante();
        }

        return TipoComprobante.formatear(tipoComprobante, numeroComprobante);
    }

}
