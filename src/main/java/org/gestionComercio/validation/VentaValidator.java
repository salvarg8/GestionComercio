package org.gestionComercio.validation;

import lombok.RequiredArgsConstructor;
import org.gestionComercio.balanza.FormatoEtiquetaBalanza;
import org.gestionComercio.dto.venta.DetalleVentaDto;
import org.gestionComercio.dto.venta.PagoVentaDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.entity.Presupuesto;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.TipoComprobante;
import org.gestionComercio.precio.PreciosLista;
import org.gestionComercio.precio.PreciosVigentes;
import org.gestionComercio.promocion.ImporteRenglon;
import org.gestionComercio.promocion.ImporteRenglon.ProductoVendido;
import org.gestionComercio.promocion.ReglaPromocion;
import org.gestionComercio.repository.ClienteRepository;
import org.gestionComercio.repository.PresupuestoRepository;
import org.gestionComercio.repository.ProductoRepository;
import org.gestionComercio.repository.PromocionRepository;
import org.gestionComercio.util.CurrencyUtils;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Valida una venta nueva ya normalizada por el servicio (descuento null como
 * cero, lista de renglones no nula). Informa todos los errores juntos.
 *
 * <p>No controla el stock: lo hace el servicio de inventario al descontarlo,
 * que también informa juntos todos los faltantes.
 *
 * <p>Los errores de un renglón usan el campo {@code detalles[i].campo}
 * (i desde cero) y su mensaje indica el número de renglón (desde uno).
 */
@Component
@RequiredArgsConstructor
public class VentaValidator implements Validator<VentaDto> {

    /** Mayor importe que admite una columna precision 12, scale 2. */
    public static final BigDecimal IMPORTE_MAXIMO = new BigDecimal("9999999999.99");

    public static final int IMPORTE_DECIMALES_MAX = 2;

    private final ProductoRepository productoRepository;
    private final ClienteRepository clienteRepository;
    private final PromocionRepository promocionRepository;
    private final PreciosVigentes preciosVigentes;
    private final PresupuestoRepository presupuestoRepository;

    @Override
    public ValidationResult validate(VentaDto dto) {

        ValidationResult result = new ValidationResult();

        validarTipoComprobante(dto.getTipoComprobante(), result);
        validarFormaPago(dto, result);
        validarCliente(dto.getClienteId(), result);
        validarPagos(dto.getPagos(), result);
        validarPresupuesto(dto, result);
        validarImportes(dto, result);

        return result;
    }

    /** Valida lo que tiene un presupuesto nuevo: cliente, descuento y renglones, sin forma de pago ni comprobante. */
    public ValidationResult validarParaPresupuestar(VentaDto dto) {

        ValidationResult result = new ValidationResult();

        validarCliente(dto.getClienteId(), result);
        validarImportes(dto, result);

        return result;
    }

    private void validarImportes(VentaDto dto, ValidationResult result) {

        boolean descuentoValido = validarDescuento(dto.getDescuento(), result);
        BigDecimal subtotal = validarDetalles(dto, result);

        if (subtotal != null) {
            validarTotales(subtotal, descuentoValido ? dto.getDescuento() : null, result);
        }
    }

    /**
     * Que el presupuesto se pueda convertir y sea del cliente elegido. Uno
     * vencido se puede convertir, pero con los precios actuales.
     */
    private void validarPresupuesto(VentaDto dto, ValidationResult result) {

        if (dto.getPresupuestoId() == null) {
            return;
        }

        Presupuesto presupuesto = presupuestoRepository.findById(dto.getPresupuestoId()).orElse(null);

        if (presupuesto == null) {
            result.addError("presupuestoId", "El presupuesto no existe.");
            return;
        }

        if (!presupuesto.getEstado().abierto()) {
            result.addError("presupuestoId", "El presupuesto ya está "
                    + presupuesto.getEstado().getDescripcion().toLowerCase() + ": no se puede convertir en venta.");
        }

        // Sus precios son los que se le ofrecieron a ese cliente.
        if (presupuesto.getCliente() != null
                && !presupuesto.getCliente().getId().equals(dto.getClienteId())) {
            result.addError("clienteId", "El presupuesto es de otro cliente. Elija el cliente del presupuesto o "
                    + "vacíe la venta y cárguela sin él.");
        }
    }

    /**
     * Ticket, remito o factura. Las notas de crédito no se registran como
     * venta: se emiten al anular. Si la factura corresponde (ARCA habilitado,
     * letra, datos del cliente) lo controla el servicio de ventas.
     */
    private void validarTipoComprobante(TipoComprobante tipo, ValidationResult result) {

        if (tipo == null) {
            result.addError("tipoComprobante", "Debe seleccionar el tipo de comprobante.");
            return;
        }

        if (!tipo.seRegistraComoVenta()) {
            result.addError("tipoComprobante", "No se puede registrar una venta con "
                    + tipo.getDescripcion().toLowerCase() + ": se emite al anular una venta facturada.");
        }
    }

    private static void validarFormaPago(VentaDto dto, ValidationResult result) {

        if (dto.getPagos() == null || dto.getPagos().isEmpty()) {
            ValidationUtils.notNull(dto.getFormaPago(), "formaPago", "Debe seleccionar la forma de pago.", result);

            if (dto.getFormaPago() == FormaPago.CREDITO_DEVOLUCION) {
                result.addError("formaPago", "Para usar lo devuelto de otra venta, indique el número de la devolución.");
            }
        }

        if (dto.getClienteId() == null && dto.getFormaPago() == FormaPago.CUENTA_CORRIENTE) {
            result.addError("clienteId",
                    "Para vender en cuenta corriente debe seleccionar un cliente.");
        }
    }

    private void validarCliente(Long clienteId, ValidationResult result) {

        if (clienteId != null
                && clienteRepository.findByIdAndEstadoRegistro(clienteId, EstadoRegistro.ACTIVO).isEmpty()) {
            result.addError("clienteId", "El cliente seleccionado no existe o fue dado de baja.");
        }
    }

    /**
     * Los pagos de una venta que combina formas de pago. Que sumen el total lo
     * controla el servicio de ventas, que es quien lo calcula. La cuenta
     * corriente no se combina, porque la venta entera queda a cuenta del
     * cliente.
     */
    private static void validarPagos(List<PagoVentaDto> pagos, ValidationResult result) {

        if (pagos == null) {
            return;
        }

        for (int i = 0; i < pagos.size(); i++) {

            PagoVentaDto pago = pagos.get(i);
            String campo = "pagos[" + i + "]";

            if (pago == null || pago.formaPago() == null) {
                result.addError(campo + ".formaPago", "Pago " + (i + 1) + ": debe seleccionar la forma de pago.");
                continue;
            }

            if (pago.formaPago() == FormaPago.CUENTA_CORRIENTE) {
                result.addError(campo + ".formaPago",
                        "La cuenta corriente no se puede combinar con otras formas de pago.");
            }

            if ((pago.formaPago() == FormaPago.CREDITO_DEVOLUCION) != (pago.devolucionId() != null)) {
                result.addError(campo + ".devolucionId", "Pago " + (i + 1)
                        + ": el crédito por devolución debe indicar el número de la devolución.");
            }

            if (pago.importe() == null || pago.importe().signum() <= 0) {
                result.addError(campo + ".importe", "Pago " + (i + 1) + ": el importe debe ser mayor que cero.");
            } else if (pago.importe().stripTrailingZeros().scale() > IMPORTE_DECIMALES_MAX) {
                result.addError(campo + ".importe", "Pago " + (i + 1) + ": el importe no puede tener más de "
                        + IMPORTE_DECIMALES_MAX + " decimales.");
            }
        }
    }

    /** @return true si el descuento no tiene errores. */
    private boolean validarDescuento(BigDecimal descuento, ValidationResult result) {

        if (descuento == null) {
            result.addError("descuento", "El descuento es obligatorio (puede ser cero).");
            return false;
        }

        if (descuento.signum() < 0) {
            result.addError("descuento", "El descuento no puede ser negativo.");
            return false;
        }

        if (descuento.stripTrailingZeros().scale() > IMPORTE_DECIMALES_MAX) {
            result.addError("descuento",
                    "El descuento no puede tener más de " + IMPORTE_DECIMALES_MAX + " decimales.");
            return false;
        }

        return true;
    }

    /**
     * Valida los renglones contra los productos.
     *
     * @return el subtotal de la venta, o null si algún renglón tiene errores
     */
    private BigDecimal validarDetalles(VentaDto dto, ValidationResult result) {

        List<DetalleVentaDto> detalles = dto.getDetalles();

        if (detalles == null || detalles.isEmpty()) {
            result.addError("detalles", "La venta debe tener al menos un producto.");
            return null;
        }

        List<Long> ids = detalles.stream()
                .filter(Objects::nonNull)
                .map(DetalleVentaDto::getProductoId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        Map<Long, Producto> productos = productoRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Producto::getId, Function.identity()));

        List<ReglaPromocion> promociones = promocionRepository.reglasDeHoy();
        PreciosLista precios = preciosVigentes.deVenta(dto.getClienteId(), dto.getPresupuestoId());
        boolean controlarPrecio = precios.esLista() || dto.getListaPrecios() != null || dto.getPresupuestoId() != null;
        boolean conErrores = false;
        BigDecimal subtotal = BigDecimal.ZERO;

        for (int i = 0; i < detalles.size(); i++) {

            DetalleVentaDto detalle = detalles.get(i);
            String campo = "detalles[" + i + "]";
            String renglon = "Renglón " + (i + 1) + ": ";

            if (detalle == null || detalle.getProductoId() == null) {
                result.addError(campo + ".productoId", renglon + "debe seleccionar un producto.");
                conErrores = true;
                continue;
            }

            Producto producto = productos.get(detalle.getProductoId());

            if (producto == null || producto.getEstadoRegistro() != EstadoRegistro.ACTIVO) {
                result.addError(campo + ".productoId",
                        renglon + "el producto seleccionado no existe o fue dado de baja.");
                conErrores = true;
                continue;
            }

            if (!CantidadRenglonValidacion.validar(
                    detalle.getCantidad(), producto, campo + ".cantidad", renglon, "se vende", result)) {
                conErrores = true;
                continue;
            }

            if (!importeEtiquetaValido(detalle, producto)) {
                result.addError(campo + ".importeEtiqueta", renglon + "el importe de la etiqueta de balanza no "
                        + "corresponde al precio actual de \"" + producto.getNombre()
                        + "\". Quite el renglón y vuelva a escanearla.");
                conErrores = true;
                continue;
            }

            ImporteRenglon importe = ImporteRenglon.calcular(promociones, precios, ProductoVendido.de(producto),
                    detalle.getCantidad(), producto.getPrecioVenta(), detalle.getImporteEtiqueta());

            // Lo que se le mostró al cliente tiene que ser lo que se cobra.
            if (controlarPrecio && detalle.getPrecioUnitario() != null
                    && detalle.getPrecioUnitario().compareTo(importe.precio()) != 0) {
                result.addError(campo + ".precioUnitario", renglon + "cambió la lista de precios del cliente o el "
                        + (dto.getPresupuestoId() == null ? "" : "presupuesto venció, o cambió el ") + "precio de \"" + producto.getNombre() + "\". Revise el total y vuelva a confirmar; si el "
                        + "aviso se repite, quite el renglón y vuelva a agregarlo.");
                conErrores = true;
                continue;
            }

            if (detalle.getDescuentoPromocion() != null
                    && detalle.getDescuentoPromocion().compareTo(importe.descuento()) != 0) {
                result.addError(campo + ".descuentoPromocion", renglon + "cambió la promoción o el precio de \""
                        + producto.getNombre() + "\". Revise el total y vuelva a confirmar; si el aviso se repite, "
                        + "quite el renglón y vuelva a agregarlo.");
                conErrores = true;
                continue;
            }

            subtotal = subtotal.add(importe.subtotal());
        }

        return conErrores ? null : subtotal;
    }

    /** La cantidad tiene que salir del importe: así no se puede cobrar otra cosa que lo que se descuenta del stock. */
    private static boolean importeEtiquetaValido(DetalleVentaDto detalle, Producto producto) {

        BigDecimal importe = detalle.getImporteEtiqueta();

        if (importe == null) {
            return true;
        }

        BigDecimal cantidad = FormatoEtiquetaBalanza.cantidadPara(
                importe, producto.getPrecioVenta(), producto.getUnidadMedida());

        return cantidad != null
                && cantidad.compareTo(detalle.getCantidad()) == 0
                && importe.stripTrailingZeros().scale() <= IMPORTE_DECIMALES_MAX;
    }

    private void validarTotales(BigDecimal subtotal, BigDecimal descuento, ValidationResult result) {

        if (subtotal.compareTo(IMPORTE_MAXIMO) > 0) {
            result.addError("detalles", "El subtotal de la venta (" + CurrencyUtils.format(subtotal)
                    + ") supera el máximo permitido (" + CurrencyUtils.format(IMPORTE_MAXIMO) + ").");
            return;
        }

        if (descuento != null && descuento.compareTo(subtotal) > 0) {
            result.addError("descuento", "El descuento (" + CurrencyUtils.format(descuento)
                    + ") no puede superar el subtotal de la venta (" + CurrencyUtils.format(subtotal) + ").");
        }
    }

}
