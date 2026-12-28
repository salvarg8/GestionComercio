package org.gestionComercio.controller.venta;

import org.gestionComercio.dto.producto.ProductoDto;
import org.gestionComercio.dto.venta.DetalleVentaDto;
import org.gestionComercio.dto.venta.EtiquetaBalanzaDto;
import org.gestionComercio.entity.DetalleVenta;
import org.gestionComercio.enums.Redondeo;
import org.gestionComercio.precio.PreciosLista;
import org.gestionComercio.promocion.ImporteRenglon;
import org.gestionComercio.promocion.ImporteRenglon.ProductoVendido;
import org.gestionComercio.promocion.ReglaPromocion;
import org.gestionComercio.util.CantidadConUnidad;
import org.gestionComercio.util.CantidadUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Carrito del punto de venta: los renglones que se van cargando, con sus
 * subtotales y el total. No depende de JavaFX, así que se puede probar sin
 * abrir ventanas.
 *
 * <p>Los precios (con la lista del cliente, si tiene) y el stock son los del
 * producto al agregarlo; el precio
 * definitivo y el control de stock los hace {@code VentaService} al confirmar.
 * Agregar un producto que ya está en el carrito suma la cantidad a su renglón,
 * salvo las etiquetas de balanza con importe: cada una es un renglón, que vale
 * exactamente lo que dice la etiqueta.
 */
class CarritoVenta {

    /** Un renglón del carrito. */
    final class Renglon {

        private final ProductoDto producto;
        private BigDecimal cantidad;

        /** Lo que dice la etiqueta de balanza; null si vale cantidad × precio. */
        private BigDecimal importeEtiqueta;

        private Renglon(ProductoDto producto, BigDecimal cantidad, BigDecimal importeEtiqueta) {
            this.producto = producto;
            this.cantidad = cantidad;
            this.importeEtiqueta = importeEtiqueta;
        }

        /** Al cambiar la cantidad a mano, deja de valer el importe de la etiqueta. */
        private void setCantidad(BigDecimal cantidad) {
            if (cantidad.compareTo(this.cantidad) != 0) {
                this.cantidad = cantidad;
                importeEtiqueta = null;
            }
        }

        ProductoDto getProducto() {
            return producto;
        }

        BigDecimal getCantidad() {
            return cantidad;
        }

        BigDecimal getPrecioUnitario() {
            return precioDe(producto);
        }

        /** Lo que vale con la lista del cliente y la promoción que le corresponde, como lo calcula el servicio. */
        ImporteRenglon importe() {
            return ImporteRenglon.calcular(promociones, precios, new ProductoVendido(producto.getId(),
                            producto.getCategoriaId(), producto.getMarcaId(), producto.getUnidadMedida()),
                    cantidad, precioVenta(producto), importeEtiqueta);
        }

        /** Lo que se cobra: cantidad × precio o el importe de la etiqueta, menos la promoción. */
        BigDecimal getSubtotal() {
            return importe().subtotal();
        }

        /** La cantidad del producto en toda la venta: puede estar en varios renglones. */
        BigDecimal cantidadEnVenta() {
            return renglones.stream()
                    .filter(r -> Objects.equals(r.producto.getId(), producto.getId()))
                    .map(Renglon::getCantidad)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        /** @return true si el producto controla stock, no admite negativo y lo que se vende supera lo disponible. */
        boolean superaStock() {
            return Boolean.TRUE.equals(producto.getManejaStock())
                    && !Boolean.TRUE.equals(producto.getPermiteStockNegativo())
                    && cantidadEnVenta().compareTo(Objects.requireNonNullElse(producto.getStock(), BigDecimal.ZERO)) > 0;
        }
    }

    private final List<Renglon> renglones = new ArrayList<>();

    private List<ReglaPromocion> promociones = List.of();

    private PreciosLista precios = PreciosLista.SIN_LISTA;

    /** Las promociones vigentes: se aplican también a los renglones ya cargados. */
    void setPromociones(List<ReglaPromocion> promociones) {
        this.promociones = List.copyOf(promociones);
    }

    /** Los precios del cliente elegido: se aplican también a los renglones ya cargados. */
    void setPrecios(PreciosLista precios) {
        this.precios = precios;
    }

    PreciosLista getPrecios() {
        return precios;
    }

    /** Lo que se le cobra al cliente elegido por el producto. */
    BigDecimal precioDe(ProductoDto producto) {
        return precios.precio(producto.getId(), precioVenta(producto));
    }

    private static BigDecimal precioVenta(ProductoDto producto) {
        return Objects.requireNonNullElse(producto.getPrecioVenta(), BigDecimal.ZERO);
    }

    List<Renglon> getRenglones() {
        return Collections.unmodifiableList(renglones);
    }

    boolean estaVacio() {
        return renglones.isEmpty();
    }

    /**
     * Agrega el producto o suma la cantidad a su renglón.
     *
     * @return el renglón agregado o modificado
     * @throws IllegalArgumentException si la cantidad (o la suma resultante) no es válida
     */
    Renglon agregar(ProductoDto producto, BigDecimal cantidad) {

        Objects.requireNonNull(producto, "El producto es obligatorio.");

        Renglon existente = buscar(producto.getId());
        BigDecimal nueva = existente == null ? cantidad : existente.cantidad.add(requerirCantidad(cantidad));

        validar(producto, nueva);

        if (existente != null) {
            existente.setCantidad(nueva);
            return existente;
        }

        return agregarRenglon(new Renglon(producto, cantidad, null));
    }

    /**
     * Agrega lo que dice una etiqueta de balanza.
     *
     * @throws IllegalArgumentException si la cantidad (o la suma resultante) no es válida
     */
    Renglon agregar(EtiquetaBalanzaDto etiqueta) {

        if (etiqueta.importe() == null) {
            return agregar(etiqueta.producto(), etiqueta.cantidad());
        }

        validar(etiqueta.producto(), etiqueta.cantidad());
        return agregarRenglon(new Renglon(etiqueta.producto(), etiqueta.cantidad(), etiqueta.importe()));
    }

    private Renglon agregarRenglon(Renglon renglon) {
        renglones.add(renglon);
        return renglon;
    }

    /** @throws IllegalArgumentException si la cantidad no es válida para el producto */
    void cambiarCantidad(Renglon renglon, BigDecimal cantidad) {
        validar(renglon.producto, cantidad);
        renglon.setCantidad(cantidad);
    }

    /**
     * Cambia la cantidad a partir de lo escrito ("0,5", "500 g").
     *
     * @throws IllegalArgumentException si no se entiende o no es válida para el producto
     */
    void cambiarCantidad(Renglon renglon, String texto) {

        CantidadLeida leida = leerCantidad(renglon.producto, texto);

        if (!leida.valida()) {
            throw new IllegalArgumentException(leida.error());
        }

        renglon.setCantidad(leida.cantidad());
    }

    /**
     * Suma (o resta, con un valor negativo) a la cantidad del renglón. Si la
     * cantidad quedaría en cero o menos, no cambia nada.
     *
     * @return true si cambió la cantidad
     */
    boolean sumar(Renglon renglon, BigDecimal diferencia) {

        BigDecimal nueva = renglon.cantidad.add(diferencia);

        if (nueva.signum() <= 0) {
            return false;
        }

        renglon.setCantidad(nueva);
        return true;
    }

    void quitar(Renglon renglon) {
        renglones.remove(renglon);
    }

    void vaciar() {
        renglones.clear();
    }

    /** Suma de los subtotales de los renglones. */
    BigDecimal subtotal() {
        return renglones.stream()
                .map(Renglon::getSubtotal)
                .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
    }

    /** Lo que se ahorra por las promociones; ya está descontado del subtotal. */
    BigDecimal ahorro() {
        return renglones.stream()
                .map(r -> r.importe().descuento())
                .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
    }

    /** Subtotal − descuento (un descuento null se toma como cero). */
    BigDecimal total(BigDecimal descuento) {
        return subtotal().subtract(Objects.requireNonNullElse(descuento, BigDecimal.ZERO));
    }

    /** Los productos que superan el stock que tenían al agregarlos: el primer renglón de cada uno. */
    List<Renglon> sinStockSuficiente() {
        Set<Long> vistos = new HashSet<>();
        return renglones.stream()
                .filter(Renglon::superaStock)
                .filter(r -> vistos.add(r.producto.getId()))
                .toList();
    }

    /**
     * Renglones para {@code VentaService}: producto, cantidad, el precio y lo
     * que descuenta la promoción que se mostraron y el importe si lo fija una etiqueta de balanza.
     */
    List<DetalleVentaDto> toDetalles() {
        return renglones.stream()
                .<DetalleVentaDto>map(r -> DetalleVentaDto.builder()
                        .productoId(r.producto.getId())
                        .cantidad(r.cantidad)
                        .precioUnitario(r.getPrecioUnitario())
                        .importeEtiqueta(r.importeEtiqueta)
                        .descuentoPromocion(r.importe().descuento())
                        .build())
                .toList();
    }

    // ------------------------------------------------------------------
    // Reglas
    // ------------------------------------------------------------------

    /**
     * Valida una cantidad para un producto: mayor que cero, hasta tres
     * decimales y entera si la unidad no es fraccionable.
     *
     * @return el mensaje de error, o null si es válida
     */
    static String errorCantidad(ProductoDto producto, BigDecimal cantidad) {

        if (cantidad == null) {
            return "Ingrese la cantidad.";
        }

        if (cantidad.signum() <= 0) {
            return "La cantidad debe ser mayor que cero.";
        }

        if (!CantidadUtils.escalaValida(cantidad)) {
            return "La cantidad admite como máximo " + CantidadUtils.ESCALA + " decimales.";
        }

        if (!CantidadUtils.dentroDelMaximo(cantidad)) {
            return "La cantidad es demasiado grande.";
        }

        if (producto.getUnidadMedida() != null
                && !producto.getUnidadMedida().isFraccionable()
                && !CantidadUtils.esEntera(cantidad)) {
            return "\"" + producto.getNombre() + "\" se vende por "
                    + producto.getUnidadMedida().getDescripcion().toLowerCase()
                    + ": la cantidad debe ser un número entero.";
        }

        return null;
    }

    /** @return true si al agregar el producto hay que pedir cuánto se vende (peso, volumen o largo). */
    static boolean pideCantidad(ProductoDto producto) {
        return producto.getUnidadMedida() != null && producto.getUnidadMedida().isFraccionable();
    }

    /**
     * Cantidad escrita para un producto, ya expresada en su unidad.
     *
     * @param cantidad la cantidad en la unidad del producto; null si hay error
     * @param subtotal cantidad × precio; null si hay error
     * @param error    mensaje para el usuario; null si es válida
     */
    record CantidadLeida(BigDecimal cantidad, BigDecimal subtotal, String error) {

        boolean valida() {
            return error == null;
        }
    }

    /**
     * Interpreta lo escrito como cantidad del producto: "0,250" en su unidad o
     * con unidad explícita ("250 g" de un producto por kilo son 0,25 kg), y la
     * valida con {@link #errorCantidad}.
     */
    static CantidadLeida leerCantidad(ProductoDto producto, String texto) {
        return leerCantidad(producto, texto, precioVenta(producto));
    }

    /** @param precio el que se le cobra al cliente, para el subtotal */
    static CantidadLeida leerCantidad(ProductoDto producto, String texto, BigDecimal precio) {

        BigDecimal cantidad;

        try {
            cantidad = CantidadConUnidad.leer(texto, producto.getUnidadMedida());
        } catch (IllegalArgumentException e) {
            return new CantidadLeida(null, null, e.getMessage());
        }

        String error = errorCantidad(producto, cantidad);

        if (error != null) {
            return new CantidadLeida(null, null, error);
        }

        return new CantidadLeida(cantidad, DetalleVenta.calcularSubtotal(cantidad, precio), null);
    }

    /**
     * Resultado de calcular el cobro con lo que escribió el usuario.
     *
     * @param descuento importe del descuento ingresado (cero si no se indicó); null si no es válido
     * @param total     subtotal − descuento − redondeo
     * @param pagaCon   efectivo recibido; null si no se indicó o no es efectivo
     * @param vuelto    pagaCon − total; null si no se indicó con cuánto paga
     * @param error     mensaje para el usuario; null si se puede confirmar
     * @param redondeo  lo que se descuenta por redondear el total (cero si no se redondea)
     */
    record Cobro(BigDecimal descuento, BigDecimal total, BigDecimal pagaCon, BigDecimal vuelto, String error,
                 BigDecimal redondeo) {

        Cobro(BigDecimal descuento, BigDecimal total, BigDecimal pagaCon, BigDecimal vuelto, String error) {
            this(descuento, total, pagaCon, vuelto, error, BigDecimal.ZERO);
        }

        boolean valido() {
            return error == null;
        }
    }

    /** Sin redondeo del total. */
    static Cobro cobrar(BigDecimal subtotal, String descuentoTexto, boolean efectivo, String pagaConTexto) {
        return cobrar(subtotal, descuentoTexto, efectivo, pagaConTexto, Redondeo.SIN_REDONDEO);
    }

    /**
     * Calcula descuento, total y vuelto a partir de los textos ingresados.
     * Con efectivo, "paga con" es opcional (vacío = paga justo) pero no puede
     * ser menor que el total. El total se redondea hacia abajo como lo hace
     * {@code VentaService} al registrar la venta.
     *
     * @param redondeo redondeo del total de la configuración; null = sin redondeo
     */
    static Cobro cobrar(BigDecimal subtotal, String descuentoTexto, boolean efectivo, String pagaConTexto,
                        Redondeo redondeo) {

        BigDecimal descuento;

        try {
            descuento = Objects.requireNonNullElse(
                    VentaFormato.leerImporte(descuentoTexto, "El descuento"), BigDecimal.ZERO);
        } catch (IllegalArgumentException ex) {
            return new Cobro(null, subtotal, null, null, ex.getMessage());
        }

        if (descuento.compareTo(subtotal) > 0) {
            return new Cobro(null, subtotal, null, null, "El descuento (" + VentaFormato.importe(descuento)
                    + ") no puede superar el subtotal (" + VentaFormato.importe(subtotal) + ").");
        }

        BigDecimal sinRedondear = subtotal.subtract(descuento);
        BigDecimal total = (redondeo == null ? Redondeo.SIN_REDONDEO : redondeo).totalDeVenta(sinRedondear);
        BigDecimal ajuste = sinRedondear.subtract(total);

        if (!efectivo) {
            return new Cobro(descuento, total, null, null, null, ajuste);
        }

        BigDecimal pagaCon;

        try {
            pagaCon = VentaFormato.leerImporte(pagaConTexto, "El importe recibido");
        } catch (IllegalArgumentException ex) {
            return new Cobro(descuento, total, null, null, ex.getMessage(), ajuste);
        }

        if (pagaCon == null) {
            return new Cobro(descuento, total, null, null, null, ajuste);
        }

        BigDecimal vuelto = pagaCon.subtract(total);

        return new Cobro(descuento, total, pagaCon, vuelto, vuelto.signum() < 0
                ? "El importe recibido es menor que el total: faltan " + VentaFormato.importe(vuelto.negate()) + "."
                : null, ajuste);
    }

    private Renglon buscar(Long productoId) {
        return renglones.stream()
                .filter(r -> r.importeEtiqueta == null && Objects.equals(r.producto.getId(), productoId))
                .findFirst()
                .orElse(null);
    }

    private static BigDecimal requerirCantidad(BigDecimal cantidad) {

        if (cantidad == null) {
            throw new IllegalArgumentException("Ingrese la cantidad.");
        }

        return cantidad;
    }

    private static void validar(ProductoDto producto, BigDecimal cantidad) {

        String error = errorCantidad(producto, cantidad);

        if (error != null) {
            throw new IllegalArgumentException(error);
        }
    }
}
