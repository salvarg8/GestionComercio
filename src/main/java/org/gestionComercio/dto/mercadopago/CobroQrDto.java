package org.gestionComercio.dto.mercadopago;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.gestionComercio.dto.venta.DetalleVentaDto;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.enums.TipoComprobante;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Un cobro con QR con los datos para registrar su venta. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CobroQrDto {

    private Long id;

    /** Referencia propia: external_reference y clave de idempotencia en Mercado Pago. */
    private String referencia;

    /** Null mientras no se sabe si Mercado Pago creó la order. */
    private String orderId;

    /** Caja de Mercado Pago donde se creó la order. */
    private String externalPosId;

    /** Contenido del QR de este cobro, para mostrarlo; null si Mercado Pago no lo informó. */
    private String qrData;

    private EstadoCobroQr estado;

    private String estadoMercadoPago;

    /** Último error al comunicarse con Mercado Pago. */
    private String mensaje;

    private BigDecimal importe;

    private LocalDateTime fechaCreacion;

    private LocalDateTime vencimiento;

    private LocalDateTime fechaAcreditacion;

    private Long usuarioId;

    /** Nombre y apellido de quien inició el cobro (el cajero). */
    private String usuarioNombre;

    private Long cajaId;

    /** Si la caja del cobro sigue abierta; null si se cobró sin caja. */
    private Boolean cajaAbierta;

    private Long ventaId;

    /**
     * Si la venta del cobro se anuló: el dinero se devuelve con el reembolso
     * del cobro. False si no tiene venta.
     */
    private boolean ventaAnulada;

    private TipoComprobante tipoComprobante;

    private Long clienteId;

    private BigDecimal subtotal;

    private BigDecimal descuento;

    /** Renglones con el precio cobrado. */
    @Builder.Default
    private List<DetalleVentaDto> detalles = new ArrayList<>();

}
