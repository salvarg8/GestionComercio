package org.gestionComercio.service.impl;

import lombok.RequiredArgsConstructor;
import org.gestionComercio.dto.etiqueta.EtiquetasGeneradas;
import org.gestionComercio.dto.etiqueta.FormatoEtiquetaDto;
import org.gestionComercio.dto.etiqueta.PropuestaEtiquetas;
import org.gestionComercio.dto.etiqueta.SolicitudEtiquetas;
import org.gestionComercio.dto.producto.ProductoDto;
import org.gestionComercio.entity.ActualizacionPrecio;
import org.gestionComercio.entity.ActualizacionPrecioDetalle;
import org.gestionComercio.entity.Compra;
import org.gestionComercio.entity.DetalleCompra;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.enums.CodigoFaltante;
import org.gestionComercio.enums.EstadoCompra;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.etiqueta.CodigoBarras;
import org.gestionComercio.etiqueta.DisenoEtiqueta;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ConcurrencyException;
import org.gestionComercio.exception.EntityNotFoundException;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.mapper.FormatoEtiquetaMapper;
import org.gestionComercio.mapper.ProductoMapper;
import org.gestionComercio.precio.PreciosLista;
import org.gestionComercio.precio.PreciosVigentes;
import org.gestionComercio.report.EtiquetasPdf;
import org.gestionComercio.repository.ActualizacionPrecioRepository;
import org.gestionComercio.repository.CompraRepository;
import org.gestionComercio.repository.FormatoEtiquetaRepository;
import org.gestionComercio.repository.ProductoRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.EtiquetaService;
import org.gestionComercio.util.DateUtils;
import org.gestionComercio.util.NumberUtils;
import org.gestionComercio.validation.FormatoEtiquetaValidator;
import org.gestionComercio.validation.ValidationResult;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional
public class EtiquetaServiceImpl implements EtiquetaService {

    /** Problemas que se enumeran en el mensaje; del resto sólo se informa la cantidad. */
    private static final int PROBLEMAS_LISTADOS = 10;

    /** Intentos de encontrar un EAN-13 interno libre antes de desistir. */
    private static final int INTENTOS_CODIGO_LIBRE = 1000;

    private final ProductoRepository productoRepository;
    private final FormatoEtiquetaRepository formatoRepository;
    private final FormatoEtiquetaMapper formatoMapper;
    private final FormatoEtiquetaValidator formatoValidator;
    private final ProductoMapper productoMapper;
    private final CompraRepository compraRepository;
    private final ActualizacionPrecioRepository actualizacionPrecioRepository;
    private final PreciosVigentes preciosVigentes;
    private final SesionUsuario sesionUsuario;

    /** Producto de las etiquetas de muestra: nombre largo y precio con miles, el caso más exigente. */
    private static final EtiquetasPdf.Etiqueta MUESTRA = new EtiquetasPdf.Etiqueta(
            "Producto de ejemplo con un nombre largo", new BigDecimal("12345.50"),
            CodigoBarras.de(CodigoBarras.ean13Interno(1)).orElseThrow());

    @Transactional(readOnly = true)
    @Override
    public List<ProductoDto> buscarProductos(String texto, Long categoriaId, Long marcaId, Long proveedorId) {

        sesionUsuario.requerirPermiso(PermisoCodigo.ETIQUETA_GENERAR);

        return productoRepository.buscarParaEtiquetas(texto == null ? "" : texto.strip(),
                        categoriaId, marcaId, proveedorId).stream()
                .map(productoMapper::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    @Override
    public PropuestaEtiquetas proponerDeCompra(Long compraId) {

        sesionUsuario.requerirPermiso(PermisoCodigo.ETIQUETA_GENERAR);

        Compra compra = compraRepository.findConDetalles(compraId)
                .orElseThrow(() -> new EntityNotFoundException("No existe la compra con ID: " + compraId));

        String origen = "Compra N° " + compra.getId() + " de " + compra.getProveedor().getRazonSocial();

        if (compra.getEstadoCompra() != EstadoCompra.RECIBIDA) {
            throw new BusinessException(compra.getEstadoCompra() == EstadoCompra.PENDIENTE
                    ? "La compra N° " + compra.getId()
                    + " todavía no se recibió. Imprima sus etiquetas cuando la marque como recibida."
                    : "La compra N° " + compra.getId() + " está " + compra.getEstadoCompra().getDescripcion()
                    .toLowerCase(Locale.ROOT) + ": no hay mercadería para etiquetar.");
        }

        // Un producto repetido en la compra suma sus cantidades; se respeta el orden de carga.
        Map<Long, Producto> productos = new LinkedHashMap<>();
        Map<Long, BigDecimal> recibido = new LinkedHashMap<>();

        compra.getDetalles().stream()
                .sorted(Comparator.comparing(DetalleCompra::getId))
                .forEach(d -> {
                    productos.putIfAbsent(d.getProducto().getId(), d.getProducto());
                    recibido.merge(d.getProducto().getId(), d.getCantidad(), BigDecimal::add);
                });

        List<PropuestaEtiquetas.Item> items = new ArrayList<>();
        List<String> omitidos = new ArrayList<>();

        for (Producto producto : productos.values()) {

            if (producto.getEstadoRegistro() != EstadoRegistro.ACTIVO) {
                omitidos.add("\"" + producto.getNombre() + "\": está dado de baja.");
                continue;
            }

            items.add(new PropuestaEtiquetas.Item(productoMapper.toDto(producto),
                    etiquetasPorRecibido(producto.getUnidadMedida(), recibido.get(producto.getId()))));
        }

        if (items.isEmpty()) {
            throw new BusinessException("Ningún producto de la compra N° " + compra.getId()
                    + " sigue activo: no hay nada que etiquetar.");
        }

        return new PropuestaEtiquetas(origen, items, omitidos);
    }

    @Transactional(readOnly = true)
    @Override
    public PropuestaEtiquetas proponerDeActualizacion(Long actualizacionId) {

        sesionUsuario.requerirPermiso(PermisoCodigo.ETIQUETA_GENERAR);

        ActualizacionPrecio actualizacion = actualizacionPrecioRepository.findConDetalles(actualizacionId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "No existe la actualización de precios con ID: " + actualizacionId));

        String origen = "Actualización de precios del " + DateUtils.format(actualizacion.getFechaCreacion())
                + " (" + porcentaje(actualizacion.getPorcentaje()) + ", " + actualizacion.getFiltro() + ")";

        List<Producto> cambiaron = actualizacion.getDetalles().stream()
                .filter(d -> d.getListaPrecios() == null)
                .filter(d -> d.getPrecioVentaNuevo().compareTo(d.getPrecioVentaAnterior()) != 0)
                .map(ActualizacionPrecioDetalle::getProducto)
                .distinct()
                .sorted(Comparator.comparing(Producto::getNombre, String.CASE_INSENSITIVE_ORDER))
                .toList();

        if (cambiaron.isEmpty()) {
            throw new BusinessException("La actualización de precios del "
                    + DateUtils.format(actualizacion.getFechaCreacion())
                    + " no cambió el precio de venta de ningún producto: no hay etiquetas que reimprimir.");
        }

        List<PropuestaEtiquetas.Item> items = new ArrayList<>();
        List<String> omitidos = new ArrayList<>();

        for (Producto producto : cambiaron) {

            if (producto.getEstadoRegistro() != EstadoRegistro.ACTIVO) {
                omitidos.add("\"" + producto.getNombre() + "\": está dado de baja.");
            } else {
                items.add(new PropuestaEtiquetas.Item(productoMapper.toDto(producto), 1));
            }
        }

        if (items.isEmpty()) {
            throw new BusinessException("Los productos a los que les cambió el precio en la actualización del "
                    + DateUtils.format(actualizacion.getFechaCreacion())
                    + " ya no están activos: no hay etiquetas que reimprimir.");
        }

        return new PropuestaEtiquetas(origen, items, omitidos);
    }

    /**
     * Etiquetas para lo recibido de un producto: una por unidad (redondeando
     * hacia arriba, entre 1 y {@link SolicitudEtiquetas#COPIAS_MAX}); en las
     * unidades fraccionables, una sola, porque lo recibido no son piezas.
     */
    static int etiquetasPorRecibido(UnidadMedida unidad, BigDecimal cantidad) {

        if ((unidad != null && unidad.isFraccionable()) || cantidad == null || cantidad.signum() <= 0) {
            return 1;
        }

        BigDecimal piezas = cantidad.setScale(0, RoundingMode.CEILING);

        return piezas.compareTo(BigDecimal.valueOf(SolicitudEtiquetas.COPIAS_MAX)) > 0
                ? SolicitudEtiquetas.COPIAS_MAX
                : Math.max(1, piezas.intValue());
    }

    private static String porcentaje(BigDecimal valor) {
        return valor == null ? "" : (valor.signum() > 0 ? "+" : "") + NumberUtils.formatDecimalEditable(valor) + " %";
    }

    @Transactional(readOnly = true)
    @Override
    public byte[] generarMuestra(FormatoEtiquetaDto formato) {

        sesionUsuario.requerirAlgunPermiso(PermisoCodigo.CONFIGURACION_VER, PermisoCodigo.ETIQUETA_GENERAR);

        ValidationResult resultado = formatoValidator.validarMedidas(formato);

        if (resultado.hasErrors()) {
            throw new ValidationException(resultado);
        }

        try {
            return EtiquetasPdf.generar(formato, Collections.nCopies(formato.etiquetasPorPagina(), MUESTRA), 1);
        } catch (IOException e) {
            throw new BusinessException("No se pudo generar la muestra: " + e.getMessage(), e);
        }
    }

    @Override
    public EtiquetasGeneradas generar(SolicitudEtiquetas solicitud) {

        sesionUsuario.requerirPermiso(PermisoCodigo.ETIQUETA_GENERAR);

        FormatoEtiquetaDto formato = formato(solicitud.formatoId());
        Map<Long, Integer> cantidades = cantidades(solicitud);

        if (!formato.esTermico()
                && (solicitud.posicionInicial() < 1 || solicitud.posicionInicial() > formato.etiquetasPorPagina())) {
            throw new BusinessException("La posición inicial tiene que estar entre 1 y "
                    + formato.etiquetasPorPagina() + ", las etiquetas de una hoja de este formato.");
        }

        CodigoFaltante codigoFaltante = solicitud.codigoFaltante() == null
                ? CodigoFaltante.GENERAR_EAN13
                : solicitud.codigoFaltante();

        DisenoEtiqueta diseno = DisenoEtiqueta.de(formato.getAncho().doubleValue(), formato.getAlto().doubleValue(),
                formato.esTermico());

        PreciosLista precios = preciosVigentes.deLista(solicitud.listaPrecioId());
        List<EtiquetasPdf.Etiqueta> etiquetas = new ArrayList<>();
        List<EtiquetasGeneradas.CodigoAsignado> codigosAsignados = new ArrayList<>();
        List<String> problemas = new ArrayList<>();

        for (Map.Entry<Long, Integer> item : cantidades.entrySet()) {

            Producto producto = buscarActivo(item.getKey());

            Optional<CodigoBarras> codigo = codigoAImprimir(producto, codigoFaltante, diseno, formato,
                    codigosAsignados, problemas);

            codigo.ifPresent(c -> {
                EtiquetasPdf.Etiqueta etiqueta = new EtiquetasPdf.Etiqueta(producto.getNombre(),
                        precios.precio(producto.getId(), producto.getPrecioVenta()), c);
                for (int i = 0; i < item.getValue(); i++) {
                    etiquetas.add(etiqueta);
                }
            });
        }

        if (!problemas.isEmpty()) {
            // La excepción revierte la transacción: no queda asignado ningún código.
            throw new BusinessException(mensajeProblemas(problemas));
        }

        try {
            byte[] pdf = EtiquetasPdf.generar(formato, etiquetas, solicitud.posicionInicial());
            return new EtiquetasGeneradas(pdf, etiquetas.size(), codigosAsignados);
        } catch (IOException e) {
            throw new BusinessException("No se pudo generar el PDF de las etiquetas: " + e.getMessage(), e);
        }
    }

    @Override
    public String asignarCodigoInterno(Long productoId) {

        sesionUsuario.requerirPermiso(PermisoCodigo.ETIQUETA_GENERAR);

        Producto producto = buscarActivo(productoId);

        if (producto.getCodigoBarras() != null) {
            throw new BusinessException("El producto \"" + producto.getNombre() + "\" ya tiene el código de barras "
                    + producto.getCodigoBarras() + ". Un código de barras existente nunca se reemplaza.");
        }

        return asignar(producto);
    }

    // ------------------------------------------------------------------
    // Código de cada producto
    // ------------------------------------------------------------------

    /**
     * El código de barras del producto; si no tiene, un EAN-13 interno nuevo o
     * su código interno, según lo pedido. Si no se puede imprimir legible en
     * el formato, agrega el problema y devuelve vacío.
     */
    private Optional<CodigoBarras> codigoAImprimir(Producto producto, CodigoFaltante codigoFaltante,
                                                   DisenoEtiqueta diseno, FormatoEtiquetaDto formato,
                                                   List<EtiquetasGeneradas.CodigoAsignado> codigosAsignados,
                                                   List<String> problemas) {

        String nombre = "\"" + producto.getNombre() + "\"";
        Optional<CodigoBarras> codigo;

        if (producto.getCodigoBarras() != null) {

            codigo = CodigoBarras.de(producto.getCodigoBarras());

            if (codigo.isEmpty()) {
                problemas.add(nombre + ": el código de barras " + producto.getCodigoBarras()
                        + " tiene caracteres que no se pueden imprimir en un código de barras.");
                return Optional.empty();
            }

        } else if (codigoFaltante == CodigoFaltante.GENERAR_EAN13) {

            if (!problemas.isEmpty()) {
                // Ya no se va a generar nada: no hace falta consumir números de la secuencia.
                return Optional.empty();
            }

            String asignado = asignar(producto);
            codigo = CodigoBarras.de(asignado);
            codigosAsignados.add(new EtiquetasGeneradas.CodigoAsignado(producto.getId(), producto.getNombre(), asignado));

        } else {

            codigo = CodigoBarras.de(producto.getCodigo());

            if (codigo.isEmpty()) {
                problemas.add(nombre + ": no tiene código de barras y su código interno " + producto.getCodigo()
                        + " tiene acentos, ñ u otros caracteres que no se pueden imprimir en un código de "
                        + "barras. Genere un código EAN-13 interno.");
                return Optional.empty();
            }
        }

        CodigoBarras barras = codigo.orElseThrow();

        if (!diseno.entra(barras.getAnchoEnModulos())) {
            problemas.add(nombre + ": el código " + barras.getTexto() + " (" + barras.getSimbologia()
                    + ") no entra legible en una etiqueta de " + mm(formato.getAncho().doubleValue())
                    + " mm de ancho; necesita " + mm(DisenoEtiqueta.anchoMinimoMm(barras.getAnchoEnModulos(),
                    formato.esTermico())) + " mm. Use un formato más ancho o un código más corto.");
            return Optional.empty();
        }

        return codigo;
    }

    /**
     * Asigna al producto un EAN-13 interno libre y lo guarda en el momento. La
     * versión del producto impide pisar un código que otro usuario le haya
     * cargado mientras tanto, y el índice único parcial de la base, que dos
     * productos activos queden con el mismo.
     */
    private String asignar(Producto producto) {

        String codigo = codigoInternoLibre();

        producto.setCodigoBarras(codigo);

        try {
            productoRepository.saveAndFlush(producto);
        } catch (OptimisticLockingFailureException e) {
            throw new ConcurrencyException("Otro usuario modificó el producto \"" + producto.getNombre()
                    + "\" mientras se le asignaba el código de barras. Vuelva a intentarlo.", e);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException("No se pudo asignar el código de barras " + codigo + " al producto \""
                    + producto.getNombre() + "\" porque otro producto lo tomó al mismo tiempo. Vuelva a intentarlo.",
                    e);
        }

        return codigo;
    }

    private String codigoInternoLibre() {

        for (int intento = 0; intento < INTENTOS_CODIGO_LIBRE; intento++) {

            String codigo = CodigoBarras.ean13Interno(productoRepository.siguienteNumeroCodigoBarrasInterno());

            if (!productoRepository.existsByCodigoBarrasOrCodigoIgnoreCase(codigo, codigo)) {
                return codigo;
            }
        }

        throw new BusinessException("No se encontró un código de barras interno libre después de "
                + INTENTOS_CODIGO_LIBRE + " intentos.");
    }

    // ------------------------------------------------------------------
    // Auxiliares
    // ------------------------------------------------------------------

    private FormatoEtiquetaDto formato(Long id) {

        if (id == null) {
            throw new BusinessException("Elija el formato de las etiquetas.");
        }

        return formatoRepository.findByIdAndEstadoRegistro(id, EstadoRegistro.ACTIVO)
                .map(formatoMapper::toDto)
                .orElseThrow(() -> new EntityNotFoundException("No existe un formato de etiqueta activo con ID: " + id));
    }

    /** Cantidad por producto, en el orden pedido; un producto repetido suma sus cantidades. */
    private static Map<Long, Integer> cantidades(SolicitudEtiquetas solicitud) {

        Map<Long, Integer> cantidades = new LinkedHashMap<>();

        for (SolicitudEtiquetas.Item item : solicitud.items()) {

            if (item == null || item.productoId() == null) {
                throw new BusinessException("Hay un renglón sin producto.");
            }

            if (item.cantidad() < 1 || item.cantidad() > SolicitudEtiquetas.COPIAS_MAX) {
                throw new BusinessException("La cantidad de etiquetas de cada producto tiene que estar entre 1 y "
                        + SolicitudEtiquetas.COPIAS_MAX + ".");
            }

            cantidades.merge(item.productoId(), item.cantidad(), Integer::sum);
        }

        if (cantidades.isEmpty()) {
            throw new BusinessException("Elija al menos un producto.");
        }

        long total = cantidades.values().stream().mapToLong(Integer::longValue).sum();

        if (total > SolicitudEtiquetas.ETIQUETAS_MAX) {
            throw new BusinessException("Se pueden generar hasta " + SolicitudEtiquetas.ETIQUETAS_MAX + " etiquetas a la vez; se pidieron "
                    + total + ".");
        }

        return cantidades;
    }

    private Producto buscarActivo(Long id) {

        return productoRepository.findByIdAndEstadoRegistro(id, EstadoRegistro.ACTIVO)
                .orElseThrow(() -> new EntityNotFoundException("No existe un producto activo con ID: " + id));
    }

    private static String mensajeProblemas(List<String> problemas) {

        StringBuilder mensaje = new StringBuilder("No se generaron las etiquetas porque ")
                .append(problemas.size() == 1 ? "un producto no se puede etiquetar:" : "hay productos que no se "
                        + "pueden etiquetar:");

        problemas.stream().limit(PROBLEMAS_LISTADOS).forEach(p -> mensaje.append("\n• ").append(p));

        if (problemas.size() > PROBLEMAS_LISTADOS) {
            mensaje.append("\n• y ").append(problemas.size() - PROBLEMAS_LISTADOS).append(" más.");
        }

        return mensaje.toString();
    }

    /** Redondea hacia arriba al décimo, para que la medida sugerida siempre alcance. */
    private static String mm(double valor) {
        return new DecimalFormat("#,##0.#", DecimalFormatSymbols.getInstance(Locale.of("es", "AR")))
                .format(Math.ceil(valor * 10 - 1e-9) / 10);
    }
}
