package org.gestionComercio.service.impl;

import org.gestionComercio.dto.configuracion.ConfiguracionDto;
import org.gestionComercio.dto.importacion.VistaPreviaImportacion;
import org.gestionComercio.dto.producto.ProductoDto;
import org.gestionComercio.entity.BaseEntity;
import org.gestionComercio.entity.Categoria;
import org.gestionComercio.entity.Marca;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.entity.Proveedor;
import org.gestionComercio.enums.AccionImportacion;
import org.gestionComercio.enums.AlicuotaIVA;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.etiqueta.CodigoBarras;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.importacion.ColumnaProductos;
import org.gestionComercio.importacion.PlanillaProductos;
import org.gestionComercio.importacion.PlanillaProductos.Celda;
import org.gestionComercio.mapper.ProductoMapper;
import org.gestionComercio.util.CantidadUtils;
import org.gestionComercio.util.CurrencyUtils;
import org.gestionComercio.util.NumberUtils;
import org.gestionComercio.validation.CategoriaValidator;
import org.gestionComercio.validation.MarcaValidator;
import org.gestionComercio.validation.ProductoValidator;
import org.gestionComercio.validation.ProveedorValidator;
import org.gestionComercio.validation.ValidationError;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Decide qué hacer con cada fila de una planilla de productos frente a lo que
 * hay cargado. Lo usan la vista previa y la importación, así hacen lo mismo.
 * No guarda nada ni consulta la base: recibe todo cargado, para que una
 * planilla de miles de filas no haga miles de consultas.
 */
final class AnalisisImportacion {

    /** Lo que se necesita para guardar una fila. */
    record Resuelta(VistaPreviaImportacion.Fila vista, ProductoDto dto, Producto existente,
                    String categoria, String marca, String proveedor, BigDecimal stockInicial) {
    }

    /** Las categorías, marcas o proveedores, por nombre. */
    private static final class Relacion<T extends BaseEntity> {

        private final String que;
        private final boolean femenino;
        private final int largoMaximo;
        private final Map<String, List<T>> porNombre = new HashMap<>();
        private final Map<String, String> faltantes = new HashMap<>();
        private final List<String> nombresFaltantes = new ArrayList<>();

        private Relacion(String que, boolean femenino, int largoMaximo, Collection<T> todas,
                         Function<T, String> nombre) {
            this.que = que;
            this.femenino = femenino;
            this.largoMaximo = largoMaximo;
            todas.forEach(t -> porNombre.computeIfAbsent(clave(nombre.apply(t)), c -> new ArrayList<>()).add(t));
        }
    }

    private final ProductoMapper mapper;
    private final ProductoValidator validator;
    private final ConfiguracionDto configuracion;
    private final boolean crearFaltantes;

    private final Relacion<Categoria> categorias;
    private final Relacion<Marca> marcas;
    private final Relacion<Proveedor> proveedores;

    private final Map<String, Producto> porCodigo = new HashMap<>();
    private final Map<String, Producto> porBarras = new HashMap<>();
    private final Map<Integer, Producto> porBalanza = new HashMap<>();
    private final Map<String, Producto> bajasPorCodigo = new HashMap<>();
    private final Map<String, Producto> bajasPorBarras = new HashMap<>();

    /** En qué fila apareció cada código, cada código de barras, etc., para avisar los repetidos. */
    private final Map<String, Integer> vistos = new HashMap<>();

    private final List<Resuelta> filas = new ArrayList<>();

    AnalisisImportacion(ProductoMapper mapper, ProductoValidator validator, ConfiguracionDto configuracion,
                        boolean crearFaltantes, List<Producto> productos, List<Categoria> categorias,
                        List<Marca> marcas, List<Proveedor> proveedores) {

        this.mapper = mapper;
        this.validator = validator;
        this.configuracion = configuracion;
        this.crearFaltantes = crearFaltantes;
        this.categorias = new Relacion<>("categoría", true, CategoriaValidator.NOMBRE_MAX, categorias,
                Categoria::getNombre);
        this.marcas = new Relacion<>("marca", true, MarcaValidator.NOMBRE_MAX, marcas, Marca::getNombre);
        this.proveedores = new Relacion<>("proveedor", false, ProveedorValidator.RAZON_SOCIAL_MAX, proveedores,
                Proveedor::getRazonSocial);

        for (Producto p : productos) {
            boolean activo = p.getEstadoRegistro() == EstadoRegistro.ACTIVO;
            (activo ? porCodigo : bajasPorCodigo).put(clave(p.getCodigo()), p);
            if (p.getCodigoBarras() != null) {
                (activo ? porBarras : bajasPorBarras).put(p.getCodigoBarras(), p);
            }
            if (activo && p.getCodigoBalanza() != null) {
                porBalanza.put(p.getCodigoBalanza(), p);
            }
        }
    }

    AnalisisImportacion analizar(PlanillaProductos planilla) {
        planilla.filas().forEach(fila -> filas.add(new Lector(fila).resolver()));
        return this;
    }

    List<Resuelta> filas() {
        return filas;
    }

    VistaPreviaImportacion vista() {
        return new VistaPreviaImportacion(filas.stream().map(Resuelta::vista).toList(),
                List.copyOf(categorias.nombresFaltantes), List.copyOf(marcas.nombresFaltantes),
                List.copyOf(proveedores.nombresFaltantes));
    }

    /** Para comparar nombres y códigos: sin distinguir mayúsculas ni espacios de más. */
    static String clave(String texto) {
        return texto == null ? "" : texto.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    /** Interpreta una fila y junta todos sus errores. */
    private final class Lector {

        private final PlanillaProductos.Fila fila;
        private final List<String> errores = new ArrayList<>();
        private final List<String> notas = new ArrayList<>();

        private Lector(PlanillaProductos.Fila fila) {
            this.fila = fila;
        }

        private Resuelta resolver() {

            String codigo = codigo(ColumnaProductos.CODIGO);
            String barras = codigo(ColumnaProductos.CODIGO_BARRAS);
            verificarCerosPerdidos(barras);

            Producto existente = reconocer(codigo, barras);

            ProductoDto dto = existente == null ? nuevo() : mapper.toDto(existente);
            ProductoDto antes = existente == null ? null : mapper.toDto(existente);

            if (existente == null) {
                dto.setCodigo(codigo);
                if (codigo == null) {
                    errores.add(barras == null ? "Falta el código o el código de barras."
                            : "Falta el código: no hay ningún producto con ese código de barras.");
                }
            } else if (codigo != null && !clave(codigo).equals(clave(existente.getCodigo()))) {
                notas.add("Se reconoció por el código de barras: conserva el código " + existente.getCodigo());
            }

            if (barras != null) {
                dto.setCodigoBarras(barras);
            }

            completar(dto);

            String categoria = relacion(ColumnaProductos.CATEGORIA, categorias, dto.getCategoriaId(),
                    existente == null, dto::setCategoriaId);
            String marca = relacion(ColumnaProductos.MARCA, marcas, dto.getMarcaId(),
                    existente == null, dto::setMarcaId);
            String proveedor = relacion(ColumnaProductos.PROVEEDOR, proveedores, dto.getProveedorId(),
                    existente == null, dto::setProveedorId);

            BigDecimal stockInicial = stockInicial(dto, existente);

            // Con errores al leer, faltan valores: validar repetiría cada uno con otro mensaje.
            if (errores.isEmpty()) {
                ProductoServiceImpl.normalizar(dto);
                validator.validarDatos(dto).getErrors().stream().map(ValidationError::getMessage).forEach(errores::add);
                verificarCambios(dto, existente);
            }

            verificarRepetidos(dto, existente);

            String nombre = Objects.toString(dto.getNombre(), "");
            String mostrado = Objects.toString(dto.getCodigo(), Objects.toString(barras, ""));

            if (!errores.isEmpty()) {
                return new Resuelta(new VistaPreviaImportacion.Fila(fila.numero(), AccionImportacion.ERROR, mostrado,
                        nombre, String.join(" ", errores)), dto, existente, null, null, null, null);
            }

            List<String> cambios = existente == null
                    ? altas(dto, stockInicial)
                    : cambios(antes, dto, categoria, marca, proveedor);
            AccionImportacion accion = existente == null ? AccionImportacion.CREAR
                    : cambios.isEmpty() ? AccionImportacion.SIN_CAMBIOS : AccionImportacion.ACTUALIZAR;
            cambios.addAll(notas);

            return new Resuelta(new VistaPreviaImportacion.Fila(fila.numero(), accion, mostrado, nombre,
                    String.join(". ", cambios)), dto, existente, categoria, marca, proveedor, stockInicial);
        }

        // --------------------------------------------------------------
        // Reconocer el producto
        // --------------------------------------------------------------

        private Producto reconocer(String codigo, String barras) {

            Producto conCodigo = codigo == null ? null : porCodigo.get(clave(codigo));
            Producto conBarras = barras == null ? null : porBarras.get(barras);

            if (conCodigo != null && conBarras != null && conCodigo != conBarras) {
                errores.add("El código es de \"" + conCodigo.getNombre() + "\" y el código de barras es de \""
                        + conBarras.getNombre() + "\".");
                return conCodigo;
            }

            if (conCodigo != null || conBarras != null) {
                return conCodigo != null ? conCodigo : conBarras;
            }

            Producto deBaja = codigo == null ? null : bajasPorCodigo.get(clave(codigo));
            deBaja = deBaja == null && barras != null ? bajasPorBarras.get(barras) : deBaja;

            if (deBaja != null) {
                errores.add("Ya existe dado de baja (\"" + deBaja.getNombre() + "\"): habilítelo antes de importar.");
            }

            return null;
        }

        private void verificarRepetidos(ProductoDto dto, Producto existente) {

            repetido("código " + clave(dto.getCodigo()), dto.getCodigo(), "el código");
            repetido("barras " + dto.getCodigoBarras(), dto.getCodigoBarras(), "el código de barras");
            repetido("balanza " + dto.getCodigoBalanza(), dto.getCodigoBalanza(), "el código de balanza");

            Producto conBalanza = dto.getCodigoBalanza() == null ? null : porBalanza.get(dto.getCodigoBalanza());

            if (conBalanza != null && conBalanza != existente) {
                errores.add("El código de balanza lo usa \"" + conBalanza.getNombre() + "\".");
            }
        }

        private void repetido(String clave, Object valor, String que) {

            if (valor == null) {
                return;
            }

            Integer anterior = vistos.putIfAbsent(clave, fila.numero());

            if (anterior != null) {
                errores.add("Tiene " + que + " de la fila " + anterior + ".");
            }
        }

        // --------------------------------------------------------------
        // Valores
        // --------------------------------------------------------------

        private ProductoDto nuevo() {
            return ProductoDto.builder()
                    .precioCompra(BigDecimal.ZERO)
                    .unidadMedida(Objects.requireNonNullElse(
                            configuracion.getUnidadMedidaPorDefecto(), UnidadMedida.UNIDAD))
                    .alicuotaIVA(AlicuotaIVA.IVA_21)
                    .manejaStock(true)
                    .stockMinimo(BigDecimal.ZERO)
                    .permiteStockNegativo(Boolean.TRUE.equals(configuracion.getStockNegativoPorDefecto()))
                    .build();
        }

        /** Las celdas vacías no cambian nada: quedan los valores del producto, o los de uno nuevo. */
        private void completar(ProductoDto dto) {

            si(ColumnaProductos.NOMBRE, Celda::texto, dto::setNombre);
            si(ColumnaProductos.DESCRIPCION, Celda::texto, dto::setDescripcion);
            si(ColumnaProductos.PRECIO_COMPRA, c -> precio(c, "precio de compra"), dto::setPrecioCompra);
            si(ColumnaProductos.PRECIO_VENTA, c -> precio(c, "precio de venta"), dto::setPrecioVenta);
            si(ColumnaProductos.UNIDAD, this::unidad, dto::setUnidadMedida);
            si(ColumnaProductos.IVA, this::iva, dto::setAlicuotaIVA);
            si(ColumnaProductos.MANEJA_STOCK, c -> siNo(c, "Maneja stock"), dto::setManejaStock);
            si(ColumnaProductos.STOCK_MINIMO, c -> numero(c, "stock mínimo"), dto::setStockMinimo);
            si(ColumnaProductos.VENDER_SIN_STOCK, c -> siNo(c, "Vender sin stock"), dto::setPermiteStockNegativo);
            si(ColumnaProductos.CODIGO_BALANZA, this::codigoBalanza, dto::setCodigoBalanza);

            if (dto.getNombre() == null) {
                errores.add("Falta el nombre.");
            }

            if (dto.getPrecioVenta() == null && !fila.valores().containsKey(ColumnaProductos.PRECIO_VENTA)) {
                errores.add("Falta el precio de venta.");
            }
        }

        private <T> void si(ColumnaProductos columna, Function<Celda, T> leer, java.util.function.Consumer<T> asignar) {

            Celda celda = fila.valores().get(columna);

            if (celda == null) {
                return;
            }

            T valor = leer.apply(celda);

            if (valor != null) {
                asignar.accept(valor);
            }
        }

        private String codigo(ColumnaProductos columna) {

            Celda celda = fila.valores().get(columna);

            if (celda == null) {
                return null;
            }

            // Excel guarda los números con 15 cifras: de un código más largo cambia las últimas.
            if (celda.numero() != null && celda.numero().precision() - celda.numero().scale() > 15) {
                errores.add("El " + columna.getTitulo().toLowerCase() + " es demasiado largo para una celda numérica: "
                        + "déle formato de texto y vuelva a escribirlo.");
            }

            return celda.texto();
        }

        /**
         * Un código de barras escrito en una celda numérica pierde los ceros de
         * adelante. Se nota porque sólo con ellos es un código de fábrica válido.
         */
        private void verificarCerosPerdidos(String barras) {

            Celda celda = fila.valores().get(ColumnaProductos.CODIGO_BARRAS);

            if (celda == null || celda.numero() == null || CodigoBarras.esGtinValido(barras)) {
                return;
            }

            for (int largo : new int[]{8, 12, 13}) {
                if (barras.length() < largo && CodigoBarras.esGtinValido("0".repeat(largo - barras.length()) + barras)) {
                    errores.add("El código de barras " + barras + " parece haber perdido los ceros de adelante: "
                            + "déle a la celda formato de texto y vuelva a escribirlo.");
                    return;
                }
            }
        }

        private BigDecimal precio(Celda celda, String que) {
            // Los precios que salen de una fórmula suelen traer más de dos decimales.
            BigDecimal precio = numero(celda, que);
            return precio == null || celda.numero() == null ? precio : precio.setScale(2, RoundingMode.HALF_UP);
        }

        private BigDecimal numero(Celda celda, String que) {

            if (celda.numero() != null) {
                return celda.numero();
            }

            // "1.500" escrito como texto puede ser mil quinientos o uno y medio.
            if (celda.texto().replace("$", "").strip().matches("-?\\d{1,3}(\\.\\d{3})+")) {
                errores.add("No se sabe si el punto de " + celda.texto() + " en el " + que
                        + " es de miles: escríbalo como número.");
                return null;
            }

            BigDecimal numero;

            try {
                numero = NumberUtils.parseDecimal(celda.texto());
            } catch (NumberFormatException e) {
                numero = null;
            }

            if (numero == null) {
                errores.add("El " + que + " no es un número: " + celda.texto() + ".");
            }

            return numero;
        }

        private UnidadMedida unidad(Celda celda) {

            String buscada = clave(celda.texto()).replaceAll("\\.$", "");

            for (UnidadMedida unidad : UnidadMedida.values()) {
                String nombre = clave(unidad.getDescripcion());
                if (buscada.equals(nombre) || buscada.equals(nombre + "s") || buscada.equals(nombre + "es")
                        || buscada.equals(clave(unidad.getAbreviatura()).replace(".", ""))
                        || (unidad == UnidadMedida.KILOGRAMO && buscada.matches("kilos?"))) {
                    return unidad;
                }
            }

            errores.add("No existe la unidad de medida \"" + celda.texto() + "\".");
            return null;
        }

        private AlicuotaIVA iva(Celda celda) {

            BigDecimal porcentaje = celda.numero();

            if (porcentaje == null) {

                if (clave(celda.texto()).equals("exento")) {
                    return AlicuotaIVA.EXENTO;
                }

                try {
                    porcentaje = NumberUtils.parseDecimal(celda.texto().replace("%", ""));
                } catch (NumberFormatException e) {
                    porcentaje = null;
                }

            } else if (porcentaje.signum() > 0 && porcentaje.compareTo(BigDecimal.ONE) < 0) {
                // Una celda con formato de porcentaje guarda 21 % como 0,21.
                porcentaje = porcentaje.movePointRight(2);
            }

            for (AlicuotaIVA alicuota : AlicuotaIVA.values()) {
                if (porcentaje != null && alicuota.getPorcentaje().compareTo(porcentaje) == 0) {
                    return alicuota;
                }
            }

            errores.add("El IVA tiene que ser 21, 10,5, 27 o Exento, y dice \"" + celda.texto() + "\".");
            return null;
        }

        private Boolean siNo(Celda celda, String columna) {

            return switch (clave(celda.texto())) {
                case "sí", "si", "s", "x", "1", "verdadero" -> true;
                case "no", "n", "0", "falso" -> false;
                default -> {
                    errores.add("\"" + columna + "\" tiene que decir Sí o No, y dice \"" + celda.texto() + "\".");
                    yield null;
                }
            };
        }

        private Integer codigoBalanza(Celda celda) {

            if (!celda.texto().matches("\\d{1,9}")) {
                errores.add("El código de balanza lleva sólo números, y dice \"" + celda.texto() + "\".");
                return null;
            }

            return Integer.valueOf(celda.texto());
        }

        /** @return el stock con el que entra el producto nuevo, o null si no lleva */
        private BigDecimal stockInicial(ProductoDto dto, Producto existente) {

            Celda celda = fila.valores().get(ColumnaProductos.STOCK_INICIAL);
            BigDecimal stock = celda == null ? null : numero(celda, "stock inicial");

            if (stock == null || stock.signum() == 0) {
                return null;
            }

            if (existente != null) {
                notas.add("El stock inicial no se usa: el producto ya existe");
                return null;
            }

            if (stock.signum() < 0) {
                errores.add("El stock inicial no puede ser negativo.");
            } else if (!Boolean.TRUE.equals(dto.getManejaStock())) {
                errores.add("Tiene stock inicial, pero dice que no maneja stock.");
            } else if (!CantidadUtils.escalaValida(stock) || !CantidadUtils.dentroDelMaximo(stock)) {
                errores.add("El stock inicial admite como máximo " + CantidadUtils.ESCALA + " decimales y "
                        + CantidadUtils.ENTEROS_MAX + " enteros.");
            } else if (dto.getUnidadMedida() != null && !dto.getUnidadMedida().isFraccionable()
                    && !CantidadUtils.esEntera(stock)) {
                errores.add("El stock inicial tiene que ser un número entero: se vende por "
                        + dto.getUnidadMedida().getDescripcion().toLowerCase() + ".");
            }

            return stock;
        }

        /**
         * Busca la categoría, marca o proveedor por nombre y asigna su id.
         *
         * @return el nombre si cambia (con id null, hay que crearla); null si queda como estaba
         */
        private <T extends BaseEntity> String relacion(ColumnaProductos columna, Relacion<T> relacion, Long actual,
                                                       boolean obligatoria, java.util.function.Consumer<Long> asignar) {

            Celda celda = fila.valores().get(columna);

            if (celda == null) {
                if (obligatoria) {
                    errores.add("Falta " + (relacion.femenino ? "la " : "el ") + relacion.que + ".");
                }
                return null;
            }

            String nombre = celda.texto().replaceAll("\\s+", " ");
            List<T> encontradas = relacion.porNombre.getOrDefault(clave(nombre), List.of());

            if (actual != null && encontradas.stream().anyMatch(t -> actual.equals(t.getId()))) {
                return null;
            }

            List<T> activas = encontradas.stream()
                    .filter(t -> t.getEstadoRegistro() == EstadoRegistro.ACTIVO).toList();

            if (activas.size() == 1) {
                asignar.accept(activas.get(0).getId());
                return nombre;
            }

            String rotulo = (relacion.femenino ? "la " : "el ") + relacion.que + " \"" + nombre + "\"";

            if (activas.size() > 1) {
                errores.add("Hay más de un " + relacion.que + " \"" + nombre + "\".");
            } else if (!encontradas.isEmpty()) {
                errores.add("Está dad" + (relacion.femenino ? "a" : "o") + " de baja " + rotulo + ".");
            } else if (nombre.length() > relacion.largoMaximo) {
                errores.add("El nombre de " + rotulo + " supera los " + relacion.largoMaximo + " caracteres.");
            } else {
                if (relacion.faltantes.putIfAbsent(clave(nombre), nombre) == null) {
                    relacion.nombresFaltantes.add(nombre);
                }
                if (!crearFaltantes) {
                    errores.add("No existe " + rotulo + ".");
                }
                asignar.accept(null);
                return relacion.faltantes.get(clave(nombre));
            }

            return null;
        }

        private void verificarCambios(ProductoDto dto, Producto existente) {

            if (existente == null) {
                return;
            }

            try {
                ProductoServiceImpl.verificarStockAlCambiar(dto, existente);
            } catch (BusinessException e) {
                errores.add(e.getMessage());
            }
        }

        // --------------------------------------------------------------
        // Lo que se muestra
        // --------------------------------------------------------------

        private List<String> altas(ProductoDto dto, BigDecimal stockInicial) {

            List<String> datos = new ArrayList<>();
            datos.add("Precio de venta " + CurrencyUtils.format(dto.getPrecioVenta()));

            if (stockInicial != null) {
                datos.add("Stock inicial " + CantidadUtils.formatear(stockInicial));
            }

            return datos;
        }

        private List<String> cambios(ProductoDto antes, ProductoDto dto, String categoria, String marca,
                                     String proveedor) {

            List<String> cambios = new ArrayList<>();

            cambio(cambios, "Nombre", antes.getNombre(), dto.getNombre());
            cambio(cambios, "Código de barras", antes.getCodigoBarras(), dto.getCodigoBarras());
            cambio(cambios, "Descripción", antes.getDescripcion(), dto.getDescripcion());
            cambio(cambios, "Categoría", antes.getCategoriaNombre(),
                    Objects.requireNonNullElse(categoria, antes.getCategoriaNombre()));
            cambio(cambios, "Marca", antes.getMarcaNombre(),
                    Objects.requireNonNullElse(marca, antes.getMarcaNombre()));
            cambio(cambios, "Proveedor", antes.getProveedorNombre(),
                    Objects.requireNonNullElse(proveedor, antes.getProveedorNombre()));
            cambio(cambios, "Precio de compra", CurrencyUtils.format(antes.getPrecioCompra()),
                    CurrencyUtils.format(dto.getPrecioCompra()));
            cambio(cambios, "Precio de venta", CurrencyUtils.format(antes.getPrecioVenta()),
                    CurrencyUtils.format(dto.getPrecioVenta()));
            cambio(cambios, "Unidad", antes.getUnidadMedida(), dto.getUnidadMedida());
            cambio(cambios, "IVA", antes.getAlicuotaIVA(), dto.getAlicuotaIVA());
            cambio(cambios, "Maneja stock", siNo(antes.getManejaStock()), siNo(dto.getManejaStock()));
            cambio(cambios, "Stock mínimo", CantidadUtils.formatear(antes.getStockMinimo()),
                    CantidadUtils.formatear(dto.getStockMinimo()));
            cambio(cambios, "Vender sin stock", siNo(antes.getPermiteStockNegativo()),
                    siNo(dto.getPermiteStockNegativo()));
            cambio(cambios, "Código de balanza", antes.getCodigoBalanza(), dto.getCodigoBalanza());

            return cambios;
        }

        private static String siNo(Boolean valor) {
            return Boolean.TRUE.equals(valor) ? "Sí" : "No";
        }

        private static void cambio(List<String> cambios, String que, Object antes, Object despues) {
            if (!Objects.equals(antes, despues)) {
                cambios.add(que + ": " + Objects.toString(antes, "sin dato") + " → " + despues);
            }
        }
    }

}
