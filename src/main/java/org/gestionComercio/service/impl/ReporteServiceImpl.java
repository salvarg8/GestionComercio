package org.gestionComercio.service.impl;

import lombok.RequiredArgsConstructor;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.inventario.StockProductoDto;
import org.gestionComercio.dto.reporte.ColumnaReporte;
import org.gestionComercio.dto.reporte.ComprasPorProveedor;
import org.gestionComercio.dto.reporte.DeudorCuentaCorriente;
import org.gestionComercio.dto.reporte.FormatoDato;
import org.gestionComercio.dto.reporte.Ganancia;
import org.gestionComercio.dto.reporte.ProductoValorizado;
import org.gestionComercio.dto.reporte.ProductoVendido;
import org.gestionComercio.dto.reporte.RenglonVendido;
import org.gestionComercio.dto.reporte.Reporte;
import org.gestionComercio.dto.reporte.VentasPorDia;
import org.gestionComercio.dto.reporte.VentasPorFormaPago;
import org.gestionComercio.dto.reporte.VentasPorUsuario;
import org.gestionComercio.entity.Cliente;
import org.gestionComercio.entity.Devolucion;
import org.gestionComercio.entity.Empresa;
import org.gestionComercio.entity.MovimientoCaja;
import org.gestionComercio.entity.MovimientoProveedor;
import org.gestionComercio.entity.Proveedor;
import org.gestionComercio.entity.ReintegroDevolucion;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.EstadoComprobanteArca;
import org.gestionComercio.enums.FiltroStock;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.SituacionStock;
import org.gestionComercio.enums.TipoReporte;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.mapper.ClienteMapper;
import org.gestionComercio.repository.ClienteRepository;
import org.gestionComercio.repository.CompraRepository;
import org.gestionComercio.repository.ComprobanteArcaRepository;
import org.gestionComercio.repository.DetalleVentaRepository;
import org.gestionComercio.repository.DevolucionRepository;
import org.gestionComercio.repository.EmpresaRepository;
import org.gestionComercio.repository.MovimientoCajaRepository;
import org.gestionComercio.repository.MovimientoCuentaCorrienteRepository;
import org.gestionComercio.repository.MovimientoProveedorRepository;
import org.gestionComercio.repository.ProductoRepository;
import org.gestionComercio.repository.VentaRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.ReporteService;
import org.gestionComercio.util.CantidadUtils;
import org.gestionComercio.util.CuitUtils;
import org.gestionComercio.util.DateUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static org.gestionComercio.dto.reporte.ColumnaReporte.de;
import static org.gestionComercio.dto.reporte.ColumnaReporte.texto;
import static org.gestionComercio.dto.reporte.Reporte.fila;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReporteServiceImpl implements ReporteService {

    static final String TOTAL = "Total";

    /** Una deuda que vence dentro de estos días se marca como próxima a vencer. */
    private static final int DIAS_PROXIMA_A_VENCER = 7;

    private final VentaRepository ventaRepository;
    private final DetalleVentaRepository detalleVentaRepository;
    private final CompraRepository compraRepository;
    private final MovimientoCajaRepository movimientoCajaRepository;
    private final ProductoRepository productoRepository;
    private final EmpresaRepository empresaRepository;
    private final MovimientoCuentaCorrienteRepository movimientoCuentaCorrienteRepository;
    private final ClienteRepository clienteRepository;
    private final DevolucionRepository devolucionRepository;
    private final MovimientoProveedorRepository movimientoProveedorRepository;
    private final ComprobanteArcaRepository comprobanteArcaRepository;
    private final ClienteMapper clienteMapper;
    private final SesionUsuario sesionUsuario;

    @Override
    public List<TipoReporte> disponibles() {

        if (!sesionUsuario.estaAutenticado()) {
            return List.of();
        }

        return TipoReporte.permitidos(sesionUsuario::tienePermiso);
    }

    @Override
    public Reporte generar(TipoReporte tipo, LocalDate desde, LocalDate hasta) {

        if (tipo == null) {
            throw new BusinessException("Seleccione el reporte a generar.");
        }

        sesionUsuario.requerirPermiso(tipo.getPermiso());

        if (tipo.isUsaFechas() && desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new BusinessException("La fecha desde no puede ser posterior a la fecha hasta.");
        }

        LocalDateTime inicio = tipo.isUsaFechas() && desde != null ? desde.atStartOfDay() : null;
        LocalDateTime fin = tipo.isUsaFechas() && hasta != null ? DateUtils.finDelDia(hasta) : null;
        LocalDateTime ahora = LocalDateTime.now();

        Contenido contenido = switch (tipo) {
            case VENTAS_POR_PERIODO -> ventasPorPeriodo(inicio, fin);
            case VENTAS_POR_FORMA_PAGO -> ventasPorFormaPago(inicio, fin);
            case VENTAS_POR_USUARIO -> ventasPorUsuario(inicio, fin);
            case DEVOLUCIONES -> devoluciones(inicio, fin);
            case PRODUCTOS_MAS_VENDIDOS -> productosMasVendidos(inicio, fin);
            case GANANCIA_POR_PRODUCTO -> gananciaPorProducto(inicio, fin);
            case GANANCIA_POR_CATEGORIA -> gananciaPorCategoria(inicio, fin);
            case LIBRO_IVA_VENTAS -> libroIvaVentas(desde, hasta);
            case VALORIZACION_INVENTARIO -> valorizacionInventario();
            case STOCK_BAJO -> stockBajo();
            case COMPRAS_POR_PROVEEDOR -> comprasPorProveedor(inicio, fin);
            case MOVIMIENTOS_CAJA -> movimientosCaja(inicio, fin);
            case DEUDORES_CUENTA_CORRIENTE -> deudores(ahora.toLocalDate());
            case DEUDA_PROVEEDORES -> deudaProveedores(ahora.toLocalDate());
        };

        String filtros = tipo.isUsaFechas() ? periodo(desde, hasta) : "Situación al " + DateUtils.format(ahora);

        String empresa = tipo == TipoReporte.LIBRO_IVA_VENTAS ? empresaConCuit() : empresa();

        return new Reporte(tipo, empresa, filtros, ahora,
                contenido.columnas(), contenido.filas(), contenido.totales(), contenido.aviso());
    }

    // ------------------------------------------------------------------
    // Ventas
    // ------------------------------------------------------------------

    private Contenido ventasPorPeriodo(LocalDateTime desde, LocalDateTime hasta) {

        Map<LocalDate, BigDecimal> devueltoPorDia = DescuentoDevoluciones.agrupar(
                devolucionRepository.buscar(desde, hasta), d -> d.getFecha().toLocalDate());

        // Un día sin ventas aparece igual si hubo devoluciones.
        Map<LocalDate, VentasPorDia> dias = new TreeMap<>();
        devueltoPorDia.keySet().forEach(dia -> dias.put(dia, new VentasPorDia(dia, null, null, null, null)));
        ventaRepository.totalizarPorDia(desde, hasta).forEach(dia -> dias.put(dia.fecha(), dia));

        List<List<Object>> filas = new ArrayList<>();
        long cantidad = 0;
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal descuento = BigDecimal.ZERO;
        BigDecimal devoluciones = BigDecimal.ZERO;
        BigDecimal total = BigDecimal.ZERO;

        for (VentasPorDia dia : dias.values()) {
            BigDecimal devuelto = devueltoPorDia.getOrDefault(dia.fecha(), BigDecimal.ZERO);
            BigDecimal neto = dia.total().subtract(devuelto);
            filas.add(fila(dia.fecha(), dia.cantidad(), dia.subtotal(), dia.descuento(), devuelto, neto));
            cantidad += dia.cantidad();
            subtotal = subtotal.add(dia.subtotal());
            descuento = descuento.add(dia.descuento());
            devoluciones = devoluciones.add(devuelto);
            total = total.add(neto);
        }

        return new Contenido(
                List.of(de("Fecha", FormatoDato.FECHA),
                        de("Ventas", FormatoDato.ENTERO),
                        de("Subtotal", FormatoDato.IMPORTE),
                        de("Descuentos", FormatoDato.IMPORTE),
                        de("Devoluciones", FormatoDato.IMPORTE),
                        de("Total", FormatoDato.IMPORTE)),
                filas,
                fila(TOTAL, cantidad, subtotal, descuento, devoluciones, total));
    }

    private Contenido ventasPorFormaPago(LocalDateTime desde, LocalDateTime hasta) {

        Map<FormaPago, VentasPorFormaPago> porForma = new EnumMap<>(FormaPago.class);
        ventaRepository.totalizarPorFormaPago(desde, hasta).forEach(f -> porForma.put(f.formaPago(), f));

        // Lo devuelto se resta de la forma de pago con que se devolvió.
        for (Devolucion devolucion : devolucionRepository.buscar(desde, hasta)) {
            for (ReintegroDevolucion r : devolucion.getReintegros()) {
                porForma.merge(r.getFormaPago(),
                        new VentasPorFormaPago(r.getFormaPago(), 0L, r.getImporte().negate()),
                        (a, b) -> new VentasPorFormaPago(a.formaPago(), a.cantidad(), a.total().add(b.total())));
            }
        }

        List<VentasPorFormaPago> formas = porForma.values().stream()
                .sorted(Comparator.comparing(VentasPorFormaPago::total).reversed()
                        .thenComparing(f -> f.formaPago().name()))
                .toList();

        // Una venta con pago combinado está en varias filas: en el total se cuenta una sola vez.
        long cantidad = ventaRepository.totalizarPorDia(desde, hasta).stream().mapToLong(VentasPorDia::cantidad).sum();
        BigDecimal total = formas.stream().map(VentasPorFormaPago::total).reduce(BigDecimal.ZERO, BigDecimal::add);

        List<List<Object>> filas = new ArrayList<>();

        for (VentasPorFormaPago forma : formas) {
            filas.add(fila(forma.formaPago().getDescripcion(), forma.cantidad(), forma.total(),
                    porcentaje(forma.total(), total)));
        }

        return new Contenido(
                List.of(texto("Forma de pago"),
                        de("Ventas", FormatoDato.ENTERO),
                        de("Total", FormatoDato.IMPORTE),
                        de("% del total", FormatoDato.PORCENTAJE)),
                filas,
                fila(TOTAL, cantidad, total, total.signum() == 0 ? null : BigDecimal.ONE));
    }

    private Contenido ventasPorUsuario(LocalDateTime desde, LocalDateTime hasta) {

        // Lo devuelto se le resta a quien hizo la venta.
        Map<Long, VentasPorUsuario> porUsuario = new LinkedHashMap<>();
        ventaRepository.totalizarPorUsuario(desde, hasta).forEach(u -> porUsuario.put(u.usuarioId(), u));

        for (Devolucion devolucion : devolucionRepository.buscar(desde, hasta)) {
            Usuario vendedor = devolucion.getVenta().getUsuario();
            porUsuario.merge(vendedor.getId(),
                    new VentasPorUsuario(vendedor.getId(), nombreCompleto(vendedor), 0L,
                            devolucion.getImporte().negate()),
                    (a, b) -> new VentasPorUsuario(a.usuarioId(), a.usuarioNombreCompleto(), a.cantidad(),
                            a.total().add(b.total())));
        }

        List<VentasPorUsuario> usuarios = porUsuario.values().stream()
                .sorted(Comparator.comparing(VentasPorUsuario::total).reversed()
                        .thenComparing(VentasPorUsuario::usuarioNombreCompleto))
                .toList();

        List<List<Object>> filas = new ArrayList<>();
        long cantidad = 0;
        BigDecimal total = BigDecimal.ZERO;

        for (VentasPorUsuario usuario : usuarios) {
            filas.add(fila(usuario.usuarioNombreCompleto(), usuario.cantidad(), usuario.total(),
                    promedio(usuario.total(), usuario.cantidad())));
            cantidad += usuario.cantidad();
            total = total.add(usuario.total());
        }

        return new Contenido(
                List.of(texto("Vendedor"),
                        de("Ventas", FormatoDato.ENTERO),
                        de("Total", FormatoDato.IMPORTE),
                        de("Promedio por venta", FormatoDato.IMPORTE)),
                filas,
                fila(TOTAL, cantidad, total, promedio(total, cantidad)));
    }

    private Contenido devoluciones(LocalDateTime desde, LocalDateTime hasta) {

        List<Devolucion> devoluciones = devolucionRepository.buscar(desde, hasta);
        List<List<Object>> filas = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;

        for (Devolucion d : devoluciones) {
            filas.add(fila(d.getFecha(),
                    d.getId().toString(),
                    VentaServiceImpl.referencia(d.getVenta()),
                    d.getDetalles().stream()
                            .map(r -> CantidadUtils.formatear(r.getCantidad()) + " × "
                                    + r.getDetalleVenta().getProducto().getNombre()
                                    + (r.isReingresaStock() ? "" : " (no volvió al stock)"))
                            .collect(Collectors.joining(", ")),
                    d.getMotivo(),
                    nombreCompleto(d.getUsuario()),
                    d.getReintegros().stream()
                            .map(r -> r.getFormaPago().getDescripcion())
                            .collect(Collectors.joining(" + ")),
                    d.getImporte()));
            total = total.add(d.getImporte());
        }

        return new Contenido(
                List.of(de("Fecha", FormatoDato.FECHA_HORA),
                        texto("N°"),
                        texto("Venta"),
                        texto("Productos"),
                        texto("Motivo"),
                        texto("Registró"),
                        texto("Se devolvió en"),
                        de("Importe", FormatoDato.IMPORTE)),
                filas,
                fila(TOTAL, null, cantidadDe(devoluciones.size(), "devolución", "devoluciones"),
                        null, null, null, null, total));
    }

    private Contenido productosMasVendidos(LocalDateTime desde, LocalDateTime hasta) {

        List<ProductoVendido> productos = DescuentoDevoluciones.porProducto(
                detalleVentaRepository.totalizarPorProducto(desde, hasta), devolucionRepository.buscar(desde, hasta));

        List<List<Object>> filas = new ArrayList<>();
        BigDecimal importe = BigDecimal.ZERO;
        int posicion = 0;

        for (ProductoVendido producto : productos) {
            filas.add(fila((long) ++posicion, producto.codigo(), producto.nombre(),
                    producto.unidadMedida() == null ? null : producto.unidadMedida().getDescripcion(),
                    producto.cantidad(), producto.importe()));
            importe = importe.add(producto.importe());
        }

        // Las cantidades no se suman: pueden estar en unidades distintas.
        return new Contenido(
                List.of(de("Puesto", FormatoDato.ENTERO),
                        texto("Código"),
                        texto("Producto"),
                        texto("Unidad"),
                        de("Cantidad vendida", FormatoDato.CANTIDAD),
                        de("Importe", FormatoDato.IMPORTE)),
                filas,
                fila(null, TOTAL, cantidadDe(productos.size(), "producto", "productos"), null, null, importe));
    }

    // ------------------------------------------------------------------
    // Ganancia
    // ------------------------------------------------------------------

    private record ProductoDelReporte(String codigo, String nombre) {
    }

    private Contenido gananciaPorProducto(LocalDateTime desde, LocalDateTime hasta) {

        Map<ProductoDelReporte, Ganancia> productos = Ganancia.agrupar(
                detalleVentaRepository.renglonesVendidos(desde, hasta),
                r -> new ProductoDelReporte(r.codigo(), r.producto()));

        DescuentoDevoluciones.ganancia(productos, devolucionRepository.buscar(desde, hasta),
                p -> new ProductoDelReporte(p.getCodigo(), p.getNombre()));

        List<List<Object>> filas = new ArrayList<>();
        Ganancia total = Ganancia.CERO;

        for (Map.Entry<ProductoDelReporte, Ganancia> producto : Ganancia.ordenar(productos)) {
            Ganancia g = producto.getValue();
            filas.add(fila(producto.getKey().codigo(), producto.getKey().nombre(),
                    g.ventas(), g.costo(), g.ganancia(), g.margen(), g.sinCosto()));
            total = total.mas(g);
        }

        return new Contenido(
                List.of(texto("Código"),
                        texto("Producto"),
                        de("Ventas", FormatoDato.IMPORTE),
                        de("Costo", FormatoDato.IMPORTE),
                        de("Ganancia", FormatoDato.IMPORTE),
                        de("Margen", FormatoDato.PORCENTAJE),
                        de("Vendido sin costo", FormatoDato.IMPORTE)),
                filas,
                fila(TOTAL, cantidadDe(productos.size(), "producto", "productos"),
                        total.ventas(), total.costo(), total.ganancia(), total.margen(), total.sinCosto()));
    }

    private Contenido gananciaPorCategoria(LocalDateTime desde, LocalDateTime hasta) {

        Map<String, Ganancia> categorias = Ganancia.agrupar(
                detalleVentaRepository.renglonesVendidos(desde, hasta), RenglonVendido::categoria);

        DescuentoDevoluciones.ganancia(categorias, devolucionRepository.buscar(desde, hasta),
                p -> p.getCategoria().getNombre());

        List<List<Object>> filas = new ArrayList<>();
        Ganancia total = Ganancia.CERO;

        for (Map.Entry<String, Ganancia> categoria : Ganancia.ordenar(categorias)) {
            Ganancia g = categoria.getValue();
            filas.add(fila(categoria.getKey(), g.ventas(), g.costo(), g.ganancia(), g.margen(), g.sinCosto()));
            total = total.mas(g);
        }

        return new Contenido(
                List.of(texto("Categoría"),
                        de("Ventas", FormatoDato.IMPORTE),
                        de("Costo", FormatoDato.IMPORTE),
                        de("Ganancia", FormatoDato.IMPORTE),
                        de("Margen", FormatoDato.PORCENTAJE),
                        de("Vendido sin costo", FormatoDato.IMPORTE)),
                filas,
                fila(TOTAL, total.ventas(), total.costo(), total.ganancia(), total.margen(), total.sinCosto()));
    }

    // ------------------------------------------------------------------
    // Inventario
    // ------------------------------------------------------------------

    private Contenido valorizacionInventario() {

        List<ProductoValorizado> productos = productoRepository.consultarValorizacion();

        List<List<Object>> filas = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;

        for (ProductoValorizado producto : productos) {
            BigDecimal valor = producto.valor();
            filas.add(fila(producto.codigo(), producto.nombre(), producto.categoriaNombre(),
                    producto.stock(), producto.precioCompra(), valor));
            total = total.add(valor);
        }

        return new Contenido(
                List.of(texto("Código"),
                        texto("Producto"),
                        texto("Categoría"),
                        de("Stock", FormatoDato.CANTIDAD),
                        de("Precio de compra", FormatoDato.IMPORTE),
                        de("Valor", FormatoDato.IMPORTE)),
                filas,
                fila(TOTAL, cantidadDe(productos.size(), "producto", "productos"), null, null, null, total));
    }

    private Contenido stockBajo() {

        List<StockProductoDto> productos =
                productoRepository.consultarStock("", null, FiltroStock.STOCK_BAJO.name());

        List<List<Object>> filas = new ArrayList<>();
        long sinStock = 0;

        for (StockProductoDto producto : productos) {
            SituacionStock situacion = producto.situacion();
            filas.add(fila(producto.codigo(), producto.nombre(), producto.categoriaNombre(),
                    producto.stock(), producto.stockMinimo(), situacion.getDescripcion()));
            if (situacion == SituacionStock.SIN_STOCK) {
                sinStock++;
            }
        }

        return new Contenido(
                List.of(texto("Código"),
                        texto("Producto"),
                        texto("Categoría"),
                        de("Stock", FormatoDato.CANTIDAD),
                        de("Stock mínimo", FormatoDato.CANTIDAD),
                        texto("Situación")),
                filas,
                fila(TOTAL, cantidadDe(productos.size(), "producto", "productos"), null, null, null,
                        sinStock + " sin stock"));
    }

    // ------------------------------------------------------------------
    // Cuenta corriente
    // ------------------------------------------------------------------

    /**
     * Clientes con saldo deudor, de la deuda más vieja a la más nueva. La
     * antigüedad se cuenta desde la venta pendiente más vieja: como los pagos
     * se imputan a las ventas más viejas, es la primera que falta pagar.
     */
    private Contenido deudores(LocalDate hoy) {

        Map<Long, BigDecimal> saldos = new HashMap<>();

        for (Object[] fila : movimientoCuentaCorrienteRepository.saldosPorCliente()) {
            BigDecimal saldo = (BigDecimal) fila[1];
            if (saldo != null && saldo.signum() > 0) {
                saldos.put((Long) fila[0], saldo);
            }
        }

        Map<Long, LocalDate> masViejas = new HashMap<>();

        for (Object[] fila : ventaRepository.ventaPendienteMasViejaPorCliente()) {
            masViejas.put((Long) fila[0], ((LocalDateTime) fila[1]).toLocalDate());
        }

        List<DeudorCuentaCorriente> deudores = new ArrayList<>();

        for (Cliente cliente : clienteRepository.findAllById(saldos.keySet())) {
            ClienteDto dto = clienteMapper.toDto(cliente);
            deudores.add(new DeudorCuentaCorriente(dto.getNombreCompleto(), dto.getDocumentoFormateado(),
                    dto.getTelefono(), saldos.get(cliente.getId()), masViejas.get(cliente.getId())));
        }

        deudores.sort(DeudorCuentaCorriente.POR_ANTIGUEDAD);

        List<List<Object>> filas = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;

        for (DeudorCuentaCorriente deudor : deudores) {
            filas.add(fila(deudor.cliente(), deudor.documento(), deudor.telefono(), deudor.ventaMasVieja(),
                    deudor.dias(hoy), deudor.tramo(hoy), deudor.saldo()));
            total = total.add(deudor.saldo());
        }

        return new Contenido(
                List.of(texto("Cliente"),
                        texto("Documento"),
                        texto("Teléfono"),
                        de("Venta más vieja sin pagar", FormatoDato.FECHA),
                        de("Días", FormatoDato.ENTERO),
                        texto("Antigüedad"),
                        de("Debe", FormatoDato.IMPORTE)),
                filas,
                fila(TOTAL, cantidadDe(deudores.size(), "cliente", "clientes"), null, null, null, null, total));
    }

    // ------------------------------------------------------------------
    // Compras y caja
    // ------------------------------------------------------------------

    private Contenido comprasPorProveedor(LocalDateTime desde, LocalDateTime hasta) {

        List<ComprasPorProveedor> proveedores = compraRepository.totalizarPorProveedor(desde, hasta);

        List<List<Object>> filas = new ArrayList<>();
        long cantidad = 0;
        BigDecimal total = BigDecimal.ZERO;

        for (ComprasPorProveedor proveedor : proveedores) {
            filas.add(fila(proveedor.razonSocial(),
                    proveedor.cuit() == null ? null : CuitUtils.formatear(proveedor.cuit()),
                    proveedor.cantidad(), proveedor.total()));
            cantidad += proveedor.cantidad();
            total = total.add(proveedor.total());
        }

        return new Contenido(
                List.of(texto("Proveedor"),
                        texto("CUIT"),
                        de("Compras", FormatoDato.ENTERO),
                        de("Total", FormatoDato.IMPORTE)),
                filas,
                fila(TOTAL, null, cantidad, total));
    }

    /** Cada deuda pendiente: las vencidas, las que vencen antes y, al final, las que no tienen vencimiento. */
    private Contenido deudaProveedores(LocalDate hoy) {

        Map<Long, List<MovimientoProveedor>> porProveedor = movimientoProveedorRepository.findHistorial(null).stream()
                .collect(Collectors.groupingBy(m -> m.getProveedor().getId()));

        List<Map.Entry<MovimientoProveedor, BigDecimal>> deudas = porProveedor.values().stream()
                .flatMap(movimientos -> ImputacionProveedor.pendientes(movimientos).entrySet().stream())
                .filter(d -> d.getValue().signum() > 0)
                .sorted(Comparator
                        .comparing((Map.Entry<MovimientoProveedor, BigDecimal> d) -> d.getKey().getVencimiento(),
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(d -> ImputacionProveedor.fecha(d.getKey()))
                        .thenComparing(d -> d.getKey().getId()))
                .toList();

        List<List<Object>> filas = new ArrayList<>();
        BigDecimal vencido = BigDecimal.ZERO;
        BigDecimal total = BigDecimal.ZERO;

        for (Map.Entry<MovimientoProveedor, BigDecimal> d : deudas) {

            MovimientoProveedor deuda = d.getKey();
            Proveedor proveedor = deuda.getProveedor();
            LocalDate vencimiento = deuda.getVencimiento();

            filas.add(fila(proveedor.getRazonSocial(), proveedor.getTelefono(), deuda.getDescripcion(),
                    ImputacionProveedor.fecha(deuda), vencimiento, situacion(vencimiento, hoy),
                    deuda.getImporte(), d.getValue()));

            total = total.add(d.getValue());

            if (vencimiento != null && vencimiento.isBefore(hoy)) {
                vencido = vencido.add(d.getValue());
            }
        }

        return new Contenido(
                List.of(texto("Proveedor"),
                        texto("Teléfono"),
                        texto("Detalle"),
                        de("Fecha", FormatoDato.FECHA),
                        de("Vencimiento", FormatoDato.FECHA),
                        texto("Situación"),
                        de("Importe", FormatoDato.IMPORTE),
                        de("Falta pagar", FormatoDato.IMPORTE)),
                filas,
                fila(TOTAL, null, cantidadDe(deudas.size(), "deuda", "deudas"), null, null,
                        "Vencido: " + FormatoDato.IMPORTE.formatear(vencido), null, total));
    }

    /** "Vencida hace 3 días", "Vence hoy", "Próxima a vencer: en 5 días", "Vence en 20 días" o "Sin vencimiento". */
    static String situacion(LocalDate vencimiento, LocalDate hoy) {

        if (vencimiento == null) {
            return "Sin vencimiento";
        }

        long dias = ChronoUnit.DAYS.between(hoy, vencimiento);
        String cuantos = Math.abs(dias) + (Math.abs(dias) == 1 ? " día" : " días");

        if (dias < 0) {
            return "Vencida hace " + cuantos;
        }

        if (dias == 0) {
            return "Vence hoy";
        }

        return (dias <= DIAS_PROXIMA_A_VENCER ? "Próxima a vencer: en " : "Vence en ") + cuantos;
    }

    private Contenido movimientosCaja(LocalDateTime desde, LocalDateTime hasta) {

        List<MovimientoCaja> movimientos = movimientoCajaRepository.buscarIngresosYEgresos(desde, hasta);

        List<List<Object>> filas = new ArrayList<>();
        BigDecimal ingresos = BigDecimal.ZERO;
        BigDecimal egresos = BigDecimal.ZERO;

        for (MovimientoCaja movimiento : movimientos) {

            boolean ingreso = movimiento.getTipo().esIngreso();
            BigDecimal importe = movimiento.getImporte();

            filas.add(fila(movimiento.getFecha(),
                    nombreCompleto(movimiento.getCaja().getUsuario()),
                    movimiento.getTipo().getDescripcion(),
                    movimiento.getDescripcion(),
                    nombreCompleto(movimiento.getUsuario()),
                    ingreso ? importe : null,
                    ingreso ? null : importe));

            if (ingreso) {
                ingresos = ingresos.add(importe);
            } else {
                egresos = egresos.add(importe);
            }
        }

        BigDecimal neto = ingresos.subtract(egresos);

        return new Contenido(
                List.of(de("Fecha", FormatoDato.FECHA_HORA),
                        texto("Caja de"),
                        texto("Tipo"),
                        texto("Descripción"),
                        texto("Registró"),
                        de("Ingreso", FormatoDato.IMPORTE),
                        de("Egreso", FormatoDato.IMPORTE)),
                filas,
                fila(TOTAL, null, null, "Neto: " + FormatoDato.IMPORTE.formatear(neto), null, ingresos, egresos));
    }

    // ------------------------------------------------------------------
    // Auxiliares
    // ------------------------------------------------------------------

    /** Columnas, filas y totales de un reporte. */
    private record Contenido(List<ColumnaReporte> columnas, List<List<Object>> filas, List<Object> totales,
                             String aviso) {

        private Contenido(List<ColumnaReporte> columnas, List<List<Object>> filas, List<Object> totales) {
            this(columnas, filas, totales, null);
        }
    }

    // ------------------------------------------------------------------
    // Libro IVA
    // ------------------------------------------------------------------

    private Contenido libroIvaVentas(LocalDate desde, LocalDate hasta) {

        LocalDate inicio = desde != null ? desde : LocalDate.of(1900, 1, 1);
        LocalDate fin = hasta != null ? hasta : LocalDate.of(9999, 12, 31);

        LibroIvaVentas libro = LibroIvaVentas.de(comprobanteArcaRepository.findLibroIva(inicio, fin));

        long sinCae = comprobanteArcaRepository.contarSinCae(
                Arrays.stream(EstadoComprobanteArca.values()).filter(EstadoComprobanteArca::faltaAutorizar).toList(),
                inicio, fin);

        String aviso = sinCae == 0 ? null : (sinCae == 1 ? "Hay 1 comprobante del período sin CAE y no está incluido"
                : "Hay " + sinCae + " comprobantes del período sin CAE y no están incluidos")
                + ". Resuélvalo antes de entregar el libro: se ve en Ventas, en los comprobantes pendientes de CAE.";

        return new Contenido(libro.columnas(), libro.filas(), libro.totales(), aviso);
    }

    private String empresaConCuit() {
        return empresaRepository.findFirstByOrderByIdAsc()
                .map(empresa -> empresa.getRazonSocial() + " - CUIT " + empresa.getCuit())
                .orElse("");
    }

    private String empresa() {
        return empresaRepository.findFirstByOrderByIdAsc()
                .map(Empresa::getRazonSocial)
                .orElse("");
    }

    static String periodo(LocalDate desde, LocalDate hasta) {

        if (desde != null && hasta != null) {
            return desde.equals(hasta)
                    ? "Día " + DateUtils.format(desde)
                    : "Del " + DateUtils.format(desde) + " al " + DateUtils.format(hasta);
        }

        if (desde != null) {
            return "Desde el " + DateUtils.format(desde);
        }

        if (hasta != null) {
            return "Hasta el " + DateUtils.format(hasta);
        }

        return "Todas las fechas";
    }

    /** Parte sobre total como fracción con cuatro decimales; null si el total es cero. */
    static BigDecimal porcentaje(BigDecimal parte, BigDecimal total) {
        return total.signum() == 0 ? null : parte.divide(total, 4, RoundingMode.HALF_UP);
    }

    /** Importe promedio por operación, en centavos; null si no hay operaciones. */
    static BigDecimal promedio(BigDecimal total, long cantidad) {
        return cantidad == 0 ? null : total.divide(BigDecimal.valueOf(cantidad), 2, RoundingMode.HALF_UP);
    }

    private static String cantidadDe(long cantidad, String singular, String plural) {
        return cantidad + " " + (cantidad == 1 ? singular : plural);
    }

    private static String nombreCompleto(Usuario usuario) {
        return usuario == null ? "" : usuario.getNombre() + " " + usuario.getApellido();
    }
}
