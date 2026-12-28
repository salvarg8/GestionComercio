package org.gestionComercio.datosprueba;

import org.gestionComercio.dto.caja.CajaDto;
import org.gestionComercio.dto.categoria.CategoriaDto;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.compra.CompraDto;
import org.gestionComercio.dto.compra.DetalleCompraDto;
import org.gestionComercio.dto.cuentacorriente.MovimientoCuentaCorrienteDto;
import org.gestionComercio.dto.cuentacorriente.PagoCuentaCorrienteDto;
import org.gestionComercio.dto.marca.MarcaDto;
import org.gestionComercio.dto.permiso.PermisoDto;
import org.gestionComercio.dto.producto.ProductoDto;
import org.gestionComercio.dto.proveedor.ProveedorDto;
import org.gestionComercio.dto.rol.RolDto;
import org.gestionComercio.dto.usuario.UsuarioDto;
import org.gestionComercio.dto.venta.AutorizacionCredito;
import org.gestionComercio.dto.venta.DetalleVentaDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.AlicuotaIVA;
import org.gestionComercio.enums.CondicionIVA;
import org.gestionComercio.enums.EstadoUsuario;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.MotivoAjusteInventario;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.TipoComprobante;
import org.gestionComercio.enums.TipoDocumento;
import org.gestionComercio.enums.TipoMovimientoCaja;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.repository.UsuarioRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.CajaService;
import org.gestionComercio.service.CategoriaService;
import org.gestionComercio.service.ClienteService;
import org.gestionComercio.service.CompraService;
import org.gestionComercio.service.CuentaCorrienteService;
import org.gestionComercio.service.InventarioService;
import org.gestionComercio.service.MarcaService;
import org.gestionComercio.service.PermisoService;
import org.gestionComercio.service.ProductoService;
import org.gestionComercio.service.ProveedorService;
import org.gestionComercio.service.RolService;
import org.gestionComercio.service.UsuarioService;
import org.gestionComercio.service.VentaService;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Datos para probar a mano ventas, caja, stock, cuentas corrientes, usuarios y
 * roles (COM67). Se suman a lo que ya tiene la base, sin modificar nada:
 *
 * <ul>
 *     <li>códigos, documentos, CUIT, usuarios y roles propios (productos
 *         {@code PRB-…}, usuarios {@code ….prueba}, roles {@code … (PRUEBA)}),
 *         que se controlan antes de cargar nada;</li>
 *     <li>las ventas van a cajas propias de los usuarios de prueba, nunca a
 *         las cajas de los usuarios existentes;</li>
 *     <li>si ya están cargados (existe el producto {@code PRB-001}), no hace
 *         nada.</li>
 * </ul>
 *
 * <p>Todo se registra con los servicios de la aplicación, como si se cargara
 * a mano. Para tener historia (deudas de 120 días, cajas cerradas de otros
 * días), cada día se carga hoy y después se corren hacia atrás las fechas de
 * lo que se acaba de crear ({@link Corrimiento}).
 */
final class DatosDePrueba {

    static final String PASSWORD = "prueba123";

    private static final String MARCADOR = "PRB-001";

    private final ApplicationContext ctx;
    private final SesionUsuario sesion;
    private final Corrimiento corrimiento;

    private final Map<String, ProductoDto> productos = new LinkedHashMap<>();
    private final Map<String, Long> clientes = new LinkedHashMap<>();
    private final Map<String, Long> categorias = new LinkedHashMap<>();
    private final Map<String, Long> marcas = new LinkedHashMap<>();
    private final Map<String, Long> proveedores = new LinkedHashMap<>();

    DatosDePrueba(ApplicationContext ctx) {
        this.ctx = ctx;
        this.sesion = ctx.getBean(SesionUsuario.class);
        this.corrimiento = new Corrimiento(ctx.getBean(JdbcTemplate.class),
                new TransactionTemplate(ctx.getBean(PlatformTransactionManager.class)));
    }

    void cargar() {

        JdbcTemplate jdbc = ctx.getBean(JdbcTemplate.class);

        if (existe(jdbc, "SELECT count(*) FROM productos WHERE codigo = ?", MARCADOR)) {
            System.out.println("Los datos de prueba ya están cargados (existe el producto " + MARCADOR + "). No se cargó nada.");
            return;
        }

        controlarQueNoChoquen(jdbc);

        ingresarComo(administrador());

        paso("Catálogo", this::catalogo);
        paso("Clientes", this::clientes);
        paso("Roles y usuarios", this::rolesYUsuarios);

        dia(130, null, "Compras iniciales", this::comprasIniciales);
        dia(120, "cajero.prueba", "Ventas, fiado de Pereyra", this::dia120);
        dia(75, "cajera2.prueba", "Ventas, fiado de Díaz, venta anulada, faltante", this::dia75);
        dia(60, null, "Compra anulada", this::dia60);
        dia(45, "cajero.prueba", "Fiado de Sosa, pago de Díaz, recargo a Pereyra, sobrante", this::dia45);
        dia(20, "encargado.prueba", "Fiados de Molina y Herrera, pago anulado, vencidos", this::dia20);
        dia(7, "cajera2.prueba", "Fiados de Molina y Acosta, Herrera paga todo, faltante", this::dia7);
        dia(2, "cajero.prueba", "Fiado del kiosco, Acosta supera el límite (autorizado)", this::dia2);
        dia(0, "cajero.prueba", "Hoy: caja abierta con ventas, stock bajo y sin stock", this::hoy);

        sesion.cerrarSesion();

        System.out.println();
        System.out.println("Datos de prueba cargados. Usuarios (contraseña " + PASSWORD + "):");
        System.out.println("  encargado.prueba  ENCARGADO (PRUEBA)");
        System.out.println("  cajero.prueba     CAJERO (PRUEBA), con la caja de hoy abierta");
        System.out.println("  cajera2.prueba    CAJERO (PRUEBA)");
        System.out.println("  repositor.prueba  REPOSITOR (PRUEBA)");
        System.out.println("  inactivo.prueba   CAJERO (PRUEBA), inactivo: no puede ingresar");
    }

    // ------------------------------------------------------------------
    // Controles previos
    // ------------------------------------------------------------------

    /** Ningún código, documento, CUIT, usuario ni rol de los datos de prueba puede existir ya. */
    private void controlarQueNoChoquen(JdbcTemplate jdbc) {

        List<String> choques = new ArrayList<>();

        for (Producto p : PRODUCTOS) {
            if (existe(jdbc, "SELECT count(*) FROM productos WHERE codigo = ? OR codigo_barras = ?", p.codigo(), p.ean())) {
                choques.add("producto " + p.codigo() + " / " + p.ean());
            }
        }
        for (Cliente c : CLIENTES) {
            if (existe(jdbc, "SELECT count(*) FROM clientes WHERE numero_documento = ?", c.documento())) {
                choques.add("cliente con documento " + c.documento());
            }
        }
        for (Proveedor p : PROVEEDORES) {
            if (existe(jdbc, "SELECT count(*) FROM proveedores WHERE cuit = ?", p.cuit())) {
                choques.add("proveedor con CUIT " + p.cuit());
            }
        }
        for (UsuarioPrueba u : USUARIOS) {
            if (existe(jdbc, "SELECT count(*) FROM usuarios WHERE lower(usuario) = lower(?) OR documento = ?",
                    u.usuario(), u.documento())) {
                choques.add("usuario " + u.usuario() + " / documento " + u.documento());
            }
        }
        for (String rol : List.of(ROL_ENCARGADO, ROL_CAJERO, ROL_REPOSITOR)) {
            if (existe(jdbc, "SELECT count(*) FROM roles WHERE upper(nombre) = upper(?)", rol)) {
                choques.add("rol " + rol);
            }
        }

        if (!choques.isEmpty()) {
            throw new IllegalStateException("La base ya tiene datos que chocan con los de prueba, no se cargó nada: "
                    + String.join("; ", choques));
        }
    }

    private static boolean existe(JdbcTemplate jdbc, String sql, Object... parametros) {
        Long cantidad = jdbc.queryForObject(sql, Long.class, parametros);
        return cantidad != null && cantidad > 0;
    }

    // ------------------------------------------------------------------
    // Sesión y días
    // ------------------------------------------------------------------

    /** El usuario "admin" o, si no existe, el primero con el rol ADMIN. */
    private Usuario administrador() {

        UsuarioRepository repositorio = ctx.getBean(UsuarioRepository.class);

        return repositorio.findByUsuario("admin").orElseGet(() -> {
            Long id = ctx.getBean(JdbcTemplate.class).queryForObject(
                    "SELECT u.id FROM usuarios u JOIN roles r ON r.id = u.rol_id WHERE r.nombre = 'ADMIN' "
                            + "ORDER BY u.id LIMIT 1", Long.class);
            return repositorio.findById(id).orElseThrow();
        });
    }

    /**
     * Inicia la sesión con todos los permisos: lo que importa es a nombre de
     * quién queda cada operación (la caja, la venta), no qué puede hacer.
     */
    private void ingresarComo(Usuario usuario) {
        sesion.iniciarSesion(usuario, EnumSet.allOf(PermisoCodigo.class));
    }

    private void ingresarComo(String usuario) {
        ingresarComo(ctx.getBean(UsuarioRepository.class).findByUsuario(usuario).orElseThrow());
    }

    private static void paso(String nombre, Runnable carga) {
        System.out.println("- " + nombre);
        carga.run();
    }

    /**
     * Carga un día: con el usuario indicado (o el administrador) y, si es un
     * día pasado, corre hacia atrás las fechas de todo lo creado.
     */
    private void dia(int diasAtras, String usuario, String descripcion, Runnable carga) {

        System.out.println("- Hace " + diasAtras + " días: " + descripcion);

        Map<String, Long> antes = corrimiento.ultimosIds();

        if (usuario == null) {
            ingresarComo(administrador());
        } else {
            ingresarComo(usuario);
        }

        carga.run();

        if (diasAtras > 0) {
            corrimiento.correr(antes, diasAtras);
        }
    }

    // ------------------------------------------------------------------
    // Catálogo, clientes, usuarios
    // ------------------------------------------------------------------

    private void catalogo() {

        CategoriaService categoriaService = ctx.getBean(CategoriaService.class);
        Map<String, Long> existentes = categoriaService.findAll().stream()
                .collect(Collectors.toMap(c -> c.getNombre().toLowerCase(), CategoriaDto::getId, (a, b) -> a));
        for (Producto p : PRODUCTOS) {
            categorias.computeIfAbsent(p.categoria(), nombre -> existentes.getOrDefault(nombre.toLowerCase(),
                    null));
            if (categorias.get(p.categoria()) == null) {
                categorias.put(p.categoria(), categoriaService.save(CategoriaDto.builder().nombre(p.categoria()).build()).getId());
            }
        }

        MarcaService marcaService = ctx.getBean(MarcaService.class);
        Map<String, Long> marcasExistentes = marcaService.findAll().stream()
                .collect(Collectors.toMap(m -> m.getNombre().toLowerCase(), MarcaDto::getId, (a, b) -> a));
        for (Producto p : PRODUCTOS) {
            if (!marcas.containsKey(p.marca())) {
                Long id = marcasExistentes.get(p.marca().toLowerCase());
                marcas.put(p.marca(), id != null ? id : marcaService.save(MarcaDto.builder().nombre(p.marca()).build()).getId());
            }
        }

        ProveedorService proveedorService = ctx.getBean(ProveedorService.class);
        for (Proveedor p : PROVEEDORES) {
            proveedores.put(p.clave(), proveedorService.save(ProveedorDto.builder()
                    .razonSocial(p.razonSocial()).cuit(p.cuit()).telefono(p.telefono())
                    .observaciones("Datos de prueba").build()).getId());
        }

        ProductoService productoService = ctx.getBean(ProductoService.class);
        for (Producto p : PRODUCTOS) {
            productos.put(p.codigo(), productoService.save(ProductoDto.builder()
                    .codigo(p.codigo())
                    .codigoBarras(p.porKilo() ? null : p.ean())
                    .nombre(p.nombre())
                    .precioCompra(new BigDecimal(p.compra()))
                    .precioVenta(new BigDecimal(p.venta()))
                    .stockMinimo(new BigDecimal(p.minimo()))
                    .manejaStock(p.manejaStock())
                    .permiteStockNegativo(false)
                    .unidadMedida(p.porKilo() ? UnidadMedida.KILOGRAMO : UnidadMedida.UNIDAD)
                    .alicuotaIVA(AlicuotaIVA.IVA_21)
                    .categoriaId(categorias.get(p.categoria()))
                    .marcaId(marcas.get(p.marca()))
                    .proveedorId(proveedores.get(p.proveedor()))
                    .build()));
        }
    }

    private void clientes() {

        ClienteService servicio = ctx.getBean(ClienteService.class);

        for (Cliente c : CLIENTES) {
            ClienteDto guardado = servicio.save(ClienteDto.builder()
                    .nombre(c.nombre()).apellido(c.apellido())
                    .tipoDocumento(c.tipo()).numeroDocumento(c.documento())
                    .condicionIva(c.condicion())
                    .telefono(c.telefono())
                    .limiteCredito(c.limite() == null ? null : new BigDecimal(c.limite()))
                    .build());
            clientes.put(c.clave(), guardado.getId());
        }

        // Un cliente dado de baja (baja lógica), para probar el filtro y "Habilitar".
        servicio.darDeBaja(clientes.get("Torres"));
    }

    private static final String ROL_ENCARGADO = "ENCARGADO (PRUEBA)";
    private static final String ROL_CAJERO = "CAJERO (PRUEBA)";
    private static final String ROL_REPOSITOR = "REPOSITOR (PRUEBA)";

    private void rolesYUsuarios() {

        Map<PermisoCodigo, Long> permisos = ctx.getBean(PermisoService.class).findAll().stream()
                .collect(Collectors.toMap(PermisoDto::getCodigo, PermisoDto::getId));

        RolService roles = ctx.getBean(RolService.class);
        Map<String, Long> idsRol = new LinkedHashMap<>();
        idsRol.put(ROL_ENCARGADO, roles.save(rol(ROL_ENCARGADO,
                "Ventas, anulaciones, todas las cajas, cuentas corrientes, compras y reportes",
                permisos, ENCARGADO)).getId());
        idsRol.put(ROL_CAJERO, roles.save(rol(ROL_CAJERO,
                "Vende, maneja su caja y cobra cuentas corrientes", permisos, CAJERO)).getId());
        idsRol.put(ROL_REPOSITOR, roles.save(rol(ROL_REPOSITOR,
                "Productos, stock, compras y etiquetas", permisos, REPOSITOR)).getId());

        UsuarioService usuarios = ctx.getBean(UsuarioService.class);
        for (UsuarioPrueba u : USUARIOS) {
            usuarios.save(UsuarioDto.builder()
                    .usuario(u.usuario()).nombre(u.nombre()).apellido(u.apellido())
                    .tipoDocumento(TipoDocumento.DNI).documento(u.documento())
                    .estadoUsuario(u.activo() ? EstadoUsuario.ACTIVO : EstadoUsuario.INACTIVO)
                    .rolId(idsRol.get(u.rol()))
                    .password(PASSWORD)
                    .build());
        }

        // Para probar se usan con la contraseña documentada, sin el cambio obligatorio.
        UsuarioRepository repositorio = ctx.getBean(UsuarioRepository.class);
        for (UsuarioPrueba u : USUARIOS) {
            Usuario usuario = repositorio.findByUsuario(u.usuario()).orElseThrow();
            usuario.setDebeCambiarPassword(false);
            repositorio.save(usuario);
        }
    }

    private static RolDto rol(String nombre, String descripcion, Map<PermisoCodigo, Long> ids, Set<PermisoCodigo> codigos) {
        return RolDto.builder().nombre(nombre).descripcion(descripcion)
                .permisoIds(codigos.stream().map(ids::get).filter(java.util.Objects::nonNull).collect(Collectors.toSet()))
                .build();
    }

    private static final Set<PermisoCodigo> CAJERO = EnumSet.of(
            PermisoCodigo.VENTA_VER, PermisoCodigo.VENTA_CREAR,
            PermisoCodigo.CAJA_VER, PermisoCodigo.CAJA_ABRIR, PermisoCodigo.CAJA_CERRAR,
            PermisoCodigo.CAJA_REGISTRAR_MOVIMIENTO,
            PermisoCodigo.CLIENTE_VER, PermisoCodigo.CLIENTE_CREAR,
            PermisoCodigo.PRODUCTO_VER, PermisoCodigo.INVENTARIO_VER,
            PermisoCodigo.CUENTA_CORRIENTE_VER, PermisoCodigo.CUENTA_CORRIENTE_REGISTRAR_PAGO);

    private static final Set<PermisoCodigo> REPOSITOR = EnumSet.of(
            PermisoCodigo.PRODUCTO_VER, PermisoCodigo.PRODUCTO_CREAR, PermisoCodigo.PRODUCTO_EDITAR,
            PermisoCodigo.PRODUCTO_IMPORTAR, PermisoCodigo.PRODUCTO_ACTUALIZAR_PRECIOS, PermisoCodigo.ETIQUETA_GENERAR,
            PermisoCodigo.INVENTARIO_VER, PermisoCodigo.INVENTARIO_REGISTRAR_ENTRADA,
            PermisoCodigo.INVENTARIO_REGISTRAR_SALIDA, PermisoCodigo.INVENTARIO_AJUSTAR,
            PermisoCodigo.CATEGORIA_VER, PermisoCodigo.MARCA_VER, PermisoCodigo.PROVEEDOR_VER,
            PermisoCodigo.COMPRA_VER, PermisoCodigo.COMPRA_CREAR, PermisoCodigo.REPORTE_INVENTARIO);

    private static final Set<PermisoCodigo> ENCARGADO = encargado();

    private static Set<PermisoCodigo> encargado() {
        Set<PermisoCodigo> permisos = EnumSet.copyOf(CAJERO);
        permisos.addAll(REPOSITOR);
        permisos.addAll(EnumSet.of(
                PermisoCodigo.PROMOCION_VER, PermisoCodigo.PROMOCION_GESTIONAR,
                PermisoCodigo.LISTA_PRECIO_VER, PermisoCodigo.LISTA_PRECIO_GESTIONAR,
                PermisoCodigo.VENTA_ANULAR, PermisoCodigo.VENTA_DEVOLVER,
                PermisoCodigo.PRESUPUESTO_VER, PermisoCodigo.PRESUPUESTO_CREAR, PermisoCodigo.PRESUPUESTO_ANULAR,
                PermisoCodigo.CAJA_VER_ABIERTAS_TODAS, PermisoCodigo.CAJA_VER_CERRADAS_TODAS,
                PermisoCodigo.CAJA_ABRIR_OTRO_USUARIO, PermisoCodigo.CAJA_CERRAR_OTRO_USUARIO,
                PermisoCodigo.CAJA_CONFIRMAR_RETIRO,
                PermisoCodigo.CLIENTE_EDITAR, PermisoCodigo.CLIENTE_DAR_BAJA, PermisoCodigo.CLIENTE_HABILITAR,
                PermisoCodigo.CUENTA_CORRIENTE_ANULAR_PAGO, PermisoCodigo.CUENTA_CORRIENTE_AUTORIZAR_LIMITE,
                PermisoCodigo.CUENTA_CORRIENTE_RECARGO,
                PermisoCodigo.COMPRA_ANULAR,
                PermisoCodigo.REPORTE_VENTAS, PermisoCodigo.REPORTE_COMPRAS, PermisoCodigo.REPORTE_CAJA,
                PermisoCodigo.CUENTA_PROVEEDOR_VER, PermisoCodigo.CUENTA_PROVEEDOR_REGISTRAR_PAGO,
                PermisoCodigo.CUENTA_PROVEEDOR_ANULAR,
                PermisoCodigo.REPORTE_CUENTA_CORRIENTE, PermisoCodigo.REPORTE_CUENTA_PROVEEDOR,
                PermisoCodigo.REPORTE_LIBRO_IVA));
        return permisos;
    }

    // ------------------------------------------------------------------
    // Días
    // ------------------------------------------------------------------

    /** La mercadería: una compra por proveedor, por transferencia (no pasa por la caja). */
    private void comprasIniciales() {

        Map<Long, List<DetalleCompraDto>> porProveedor = new LinkedHashMap<>();
        for (Producto p : PRODUCTOS) {
            if (!p.manejaStock()) {
                continue;
            }
            ProductoDto producto = productos.get(p.codigo());
            porProveedor.computeIfAbsent(producto.getProveedorId(), id -> new ArrayList<>())
                    .add(DetalleCompraDto.builder().productoId(producto.getId())
                            .cantidad(new BigDecimal(p.compraInicial())).precioCompra(producto.getPrecioCompra()).build());
        }

        int factura = 9001;
        for (Map.Entry<Long, List<DetalleCompraDto>> compra : porProveedor.entrySet()) {
            ctx.getBean(CompraService.class).registrar(CompraDto.builder()
                    .fecha(java.time.LocalDateTime.now())
                    .proveedorId(compra.getKey())
                    .numeroFactura("A-0099-0000" + factura++)
                    .formaPago(FormaPago.TRANSFERENCIA)
                    .detalles(compra.getValue())
                    .build());
        }
    }

    private void dia120() {
        abrirCaja("10000");
        vender(FormaPago.EFECTIVO, null, r("PRB-001", 2), r("PRB-007", 1), r("PRB-011", 3));
        vender(FormaPago.TARJETA_DEBITO, "Gómez", r("PRB-004", 1), r("PRB-017", 1));
        vender(FormaPago.EFECTIVO, null, r("PRB-015", 6), r("PRB-009", 4));
        vender(FormaPago.CUENTA_CORRIENTE, "Pereyra", r("PRB-003", 2), r("PRB-004", 1), r("PRB-021", 1));
        caja().registrarMovimiento(TipoMovimientoCaja.GASTO, new BigDecimal("2500"), "Artículos de limpieza para el local");
        cerrarCaja(BigDecimal.ZERO, null);
    }

    private void dia75() {
        abrirCaja("8000");
        vender(FormaPago.EFECTIVO, null, r("PRB-002", 3), r("PRB-005", 2));
        VentaDto anulada = vender(FormaPago.EFECTIVO, null, r("PRB-020", 1));
        vender(FormaPago.TRANSFERENCIA, null, r("PRB-022", 2), r("PRB-014", 1));
        vender(FormaPago.CUENTA_CORRIENTE, "Díaz", r("PRB-013", "1.250"), r("PRB-007", 2), r("PRB-019", 2), r("PRB-004", 1));
        ctx.getBean(VentaService.class).anular(anulada.getId(), "El cliente devolvió el producto");
        cerrarCaja(new BigDecimal("-500"), "Faltan $ 500 en el arqueo");
    }

    /** Una compra registrada por error y anulada (por transferencia: no mueve la caja). */
    private void dia60() {
        ProductoDto yerba = productos.get("PRB-004");
        CompraDto compra = ctx.getBean(CompraService.class).registrar(CompraDto.builder()
                .fecha(java.time.LocalDateTime.now())
                .proveedorId(yerba.getProveedorId())
                .numeroFactura("A-0099-00009100")
                .formaPago(FormaPago.TRANSFERENCIA)
                .detalles(List.of(DetalleCompraDto.builder().productoId(yerba.getId())
                        .cantidad(new BigDecimal("12")).precioCompra(yerba.getPrecioCompra()).build()))
                .build());
        ctx.getBean(CompraService.class).anular(compra.getId(), "Se cargó dos veces la misma factura");
    }

    private void dia45() {
        abrirCaja("10000");
        vender(FormaPago.EFECTIVO, null, r("PRB-011", 4), r("PRB-021", 1));
        vender(FormaPago.TARJETA_CREDITO, "Gómez", r("PRB-020", 2), r("PRB-016", 3));
        vender(FormaPago.CUENTA_CORRIENTE, "Sosa", r("PRB-001", 3), r("PRB-006", 2), r("PRB-012", 2));
        pagar("Díaz", "6000", "Pago a cuenta");
        ctx.getBean(CuentaCorrienteService.class).aplicarRecargo(clientes.get("Pereyra"), new BigDecimal("8"),
                "Actualización por mora");
        caja().registrarMovimiento(TipoMovimientoCaja.RETIRO, new BigDecimal("5000"), "Retiro para depósito");
        cerrarCaja(new BigDecimal("200"), "Sobran $ 200");
    }

    private void dia20() {
        abrirCaja("10000");
        vender(FormaPago.EFECTIVO, null, r("PRB-009", 6), r("PRB-010", 5));
        vender(FormaPago.CUENTA_CORRIENTE, "Molina", r("PRB-003", 1), r("PRB-002", 4), r("PRB-011", 6));
        vender(FormaPago.CUENTA_CORRIENTE, "Herrera", r("PRB-017", 1), r("PRB-018", 2), r("PRB-019", 1));
        MovimientoCuentaCorrienteDto duplicado = pagar("Díaz", "3000", null);
        ctx.getBean(CuentaCorrienteService.class).anularPago(duplicado.getId(), "Se registró dos veces");
        ctx.getBean(InventarioService.class).ajustarStock(productos.get("PRB-012").getId(),
                stock("PRB-012").subtract(new BigDecimal("3")), MotivoAjusteInventario.VENCIMIENTO, "Yogures vencidos");
        cerrarCaja(BigDecimal.ZERO, null);
    }

    private void dia7() {
        abrirCaja("8000");
        vender(FormaPago.EFECTIVO, null, r("PRB-015", 10), r("PRB-008", 2));
        vender(FormaPago.CUENTA_CORRIENTE, "Molina", r("PRB-022", 1), r("PRB-014", 2));
        vender(FormaPago.CUENTA_CORRIENTE, "Acosta", r("PRB-003", 2), r("PRB-004", 1));
        BigDecimal deudaHerrera = ctx.getBean(CuentaCorrienteService.class).saldo(clientes.get("Herrera"));
        pagar("Herrera", deudaHerrera.toPlainString(), "Cancela la deuda");
        ctx.getBean(InventarioService.class).registrarSalida(productos.get("PRB-016").getId(),
                new BigDecimal("2"), "Rotura");
        cerrarCaja(new BigDecimal("-1200"), "Falta un billete de $ 1.000 y monedas");
    }

    private void dia2() {
        abrirCaja("10000");
        vender(FormaPago.TRANSFERENCIA, null, r("PRB-001", 5), r("PRB-005", 5));
        vender(FormaPago.CUENTA_CORRIENTE, "Kiosco", r("PRB-009", 12), r("PRB-015", 12), r("PRB-010", 10));
        // Acosta tiene límite de $ 15.000: esta venta lo supera y la autoriza la sesión (permiso del encargado).
        venderAutorizado("Acosta", r("PRB-020", 2));
        cerrarCaja(BigDecimal.ZERO, null);
    }

    private void hoy() {
        abrirCaja("10000");
        vender(FormaPago.EFECTIVO, null, r("PRB-011", 2), r("PRB-021", 1));
        vender(FormaPago.TARJETA_DEBITO, null, r("PRB-007", 2), r("PRB-015", 4));
        vender(FormaPago.EFECTIVO, null, r("PRB-023", 2));
        vender(FormaPago.CUENTA_CORRIENTE, "Sosa", r("PRB-011", 2));

        // Sin stock (en cero) y con stock bajo (por debajo del mínimo).
        InventarioService inventario = ctx.getBean(InventarioService.class);
        inventario.ajustarStock(productos.get("PRB-024").getId(), BigDecimal.ZERO,
                MotivoAjusteInventario.RECUENTO, "Recuento: no quedan");
        // La caja de cajero.prueba queda abierta: se ve en Inicio y en Caja.
    }

    // ------------------------------------------------------------------
    // Ayudas
    // ------------------------------------------------------------------

    private CajaService caja() {
        return ctx.getBean(CajaService.class);
    }

    private void abrirCaja(String saldoInicial) {
        caja().abrir(new BigDecimal(saldoInicial));
    }

    /** Cierra la caja de la sesión contando el saldo esperado más la diferencia indicada. */
    private void cerrarCaja(BigDecimal diferencia, String observacion) {
        CajaDto abierta = caja().obtenerCajaAbierta().orElseThrow();
        caja().cerrar(abierta.getSaldoEsperado().add(diferencia), observacion);
    }

    private BigDecimal stock(String codigo) {
        return ctx.getBean(ProductoService.class).findById(productos.get(codigo).getId()).orElseThrow().getStock();
    }

    private MovimientoCuentaCorrienteDto pagar(String cliente, String importe, String observacion) {
        return ctx.getBean(CuentaCorrienteService.class).registrarPago(PagoCuentaCorrienteDto.builder()
                .clienteId(clientes.get(cliente))
                .importe(new BigDecimal(importe).setScale(2, RoundingMode.HALF_UP))
                .formaPago(FormaPago.EFECTIVO)
                .observacion(observacion)
                .build());
    }

    private record Renglon(String codigo, BigDecimal cantidad) {
    }

    private static Renglon r(String codigo, int cantidad) {
        return new Renglon(codigo, BigDecimal.valueOf(cantidad));
    }

    private static Renglon r(String codigo, String cantidad) {
        return new Renglon(codigo, new BigDecimal(cantidad));
    }

    private VentaDto venta(FormaPago formaPago, String cliente, Renglon... renglones) {

        List<DetalleVentaDto> detalles = new ArrayList<>();
        for (Renglon renglon : renglones) {
            ProductoDto producto = productos.get(renglon.codigo());
            detalles.add(DetalleVentaDto.builder().productoId(producto.getId())
                    .cantidad(renglon.cantidad()).precioUnitario(producto.getPrecioVenta()).build());
        }

        return VentaDto.builder()
                .tipoComprobante(TipoComprobante.TICKET)
                .clienteId(cliente == null ? null : clientes.get(cliente))
                .formaPago(formaPago)
                .descuento(BigDecimal.ZERO)
                .detalles(detalles)
                .build();
    }

    private VentaDto vender(FormaPago formaPago, String cliente, Renglon... renglones) {
        return conCajaDesbloqueada(() -> ctx.getBean(VentaService.class).registrar(venta(formaPago, cliente, renglones)));
    }

    private VentaDto venderAutorizado(String cliente, Renglon... renglones) {
        return conCajaDesbloqueada(() -> ctx.getBean(VentaService.class)
                .registrar(venta(FormaPago.CUENTA_CORRIENTE, cliente, renglones), AutorizacionCredito.deLaSesion()));
    }

    /**
     * Si la empresa tiene un monto máximo de efectivo en caja y la caja quedó
     * bloqueada para vender, retira el efectivo (como haría el encargado) y
     * vuelve a intentar.
     */
    private VentaDto conCajaDesbloqueada(java.util.function.Supplier<VentaDto> registrar) {
        try {
            return registrar.get();
        } catch (BusinessException e) {
            CajaDto abierta = caja().obtenerCajaAbierta().orElseThrow(() -> e);
            if (abierta.getEstadoEfectivo() == null || !abierta.getEstadoEfectivo().bloqueada()) {
                throw e;
            }
            BigDecimal retiro = abierta.getSaldoEsperado().subtract(new BigDecimal("1000")).max(BigDecimal.ONE);
            caja().registrarMovimiento(TipoMovimientoCaja.RETIRO, retiro, "Retiro por exceso de efectivo");
            return registrar.get();
        }
    }

    // ------------------------------------------------------------------
    // Datos
    // ------------------------------------------------------------------

    record Producto(String codigo, String ean, String nombre, String categoria, String marca, String proveedor,
                    String compra, String venta, String minimo, String compraInicial, boolean manejaStock) {

        boolean porKilo() {
            return nombre.endsWith("(kg)");
        }
    }

    private static Producto p(int n, String nombre, String categoria, String marca, String proveedor,
                              String compra, String venta, String minimo, String compraInicial) {
        return new Producto(String.format("PRB-%03d", n), ean13(String.format("779999%06d", n)), nombre, categoria,
                marca, proveedor, compra, venta, minimo, compraInicial, true);
    }

    static final List<Producto> PRODUCTOS = List.of(
            p(1, "Arroz largo fino 1 kg", "Almacén", "Molinos", "CENTRO", "980", "1450", "10", "80"),
            p(2, "Fideos tirabuzón 500 g", "Almacén", "Molinos", "CENTRO", "720", "1100", "12", "80"),
            p(3, "Aceite de girasol 1,5 L", "Almacén", "Marolio", "CENTRO", "2350", "3290", "6", "40"),
            p(4, "Yerba mate 1 kg", "Almacén", "Marolio", "CENTRO", "3100", "4390", "8", "40"),
            p(5, "Azúcar 1 kg", "Almacén", "Ledesma", "CENTRO", "900", "1290", "10", "60"),
            p(6, "Harina 000 1 kg", "Almacén", "Pureza", "CENTRO", "650", "950", "10", "60"),
            p(7, "Gaseosa cola 2,25 L", "Bebidas", "Coca-Cola", "BEBIDAS", "1850", "2690", "12", "80"),
            p(8, "Agua mineral 2 L", "Bebidas", "Villavicencio", "BEBIDAS", "690", "1050", "12", "80"),
            p(9, "Cerveza lata 473 ml", "Bebidas", "Quilmes", "BEBIDAS", "1100", "1650", "24", "120"),
            p(10, "Jugo en polvo naranja", "Bebidas", "Tang", "BEBIDAS", "250", "400", "20", "100"),
            p(11, "Leche entera 1 L", "Lácteos", "La Serenísima", "LACTEOS", "1050", "1490", "24", "120"),
            p(12, "Yogur bebible frutilla 1 L", "Lácteos", "La Serenísima", "LACTEOS", "1600", "2290", "6", "40"),
            p(13, "Queso cremoso (kg)", "Lácteos", "La Serenísima", "LACTEOS", "7800", "11500", "3", "15"),
            p(14, "Manteca 200 g", "Lácteos", "La Serenísima", "LACTEOS", "1900", "2690", "6", "30"),
            p(15, "Alfajor triple chocolate", "Golosinas", "Arcor", "CENTRO", "520", "850", "24", "120"),
            p(16, "Chocolate con leche 100 g", "Golosinas", "Arcor", "CENTRO", "1300", "1890", "10", "40"),
            p(17, "Jabón en polvo 800 g", "Limpieza", "Ala", "CENTRO", "2650", "3790", "6", "30"),
            p(18, "Lavandina 1 L", "Limpieza", "Ayudín", "CENTRO", "800", "1190", "8", "40"),
            p(19, "Detergente 750 ml", "Limpieza", "Magistral", "CENTRO", "1450", "2090", "6", "30"),
            p(20, "Shampoo 400 ml", "Perfumería", "Sedal", "CENTRO", "2900", "4190", "4", "20"),
            p(21, "Pan lactal blanco 550 g", "Panificados", "Bimbo", "CENTRO", "2100", "2990", "6", "40"),
            p(22, "Salame milán 250 g", "Fiambrería", "Paladini", "CENTRO", "3800", "5490", "4", "20"),
            // Queda con stock bajo: se compran 7, se venden 2 hoy y el mínimo es 6.
            p(23, "Pilas AA x 4", "Almacén", "Duracell", "CENTRO", "3200", "4590", "6", "7"),
            // Queda sin stock: hoy se ajusta a cero por recuento.
            p(24, "Fósforos x 10 cajas", "Almacén", "Fiat Lux", "CENTRO", "600", "890", "5", "10"),
            new Producto("PRB-025", ean13("779999000025"), "Bolsa de hielo 2 kg (sin control de stock)", "Bebidas",
                    "Genérica", "BEBIDAS", "500", "900", "0", "0", false));

    record Proveedor(String clave, String razonSocial, String cuit, String telefono) {
    }

    static final List<Proveedor> PROVEEDORES = List.of(
            new Proveedor("CENTRO", "Distribuidora Prueba Centro S.A.", cuitValido(3079990001L), "351 400-0001"),
            new Proveedor("BEBIDAS", "Bebidas Prueba S.R.L.", cuitValido(3079990101L), "351 400-0002"),
            new Proveedor("LACTEOS", "Lácteos Prueba S.A.", cuitValido(3079990201L), "351 400-0003"));

    record Cliente(String clave, String nombre, String apellido, TipoDocumento tipo, String documento,
                   CondicionIVA condicion, String telefono, String limite) {
    }

    static final List<Cliente> CLIENTES = List.of(
            new Cliente("Pereyra", "Ana", "Pereyra", TipoDocumento.DNI, "49100001", CondicionIVA.CONSUMIDOR_FINAL,
                    "351 600-0001", null),
            new Cliente("Díaz", "Jorge", "Díaz", TipoDocumento.DNI, "49100002", CondicionIVA.CONSUMIDOR_FINAL,
                    "351 600-0002", null),
            new Cliente("Sosa", "Laura", "Sosa", TipoDocumento.DNI, "49100003", CondicionIVA.CONSUMIDOR_FINAL,
                    null, null),
            new Cliente("Molina", "Ricardo", "Molina", TipoDocumento.DNI, "49100004", CondicionIVA.CONSUMIDOR_FINAL,
                    "351 600-0004", "30000"),
            new Cliente("Acosta", "Valeria", "Acosta", TipoDocumento.DNI, "49100005", CondicionIVA.CONSUMIDOR_FINAL,
                    "351 600-0005", "15000"),
            new Cliente("Herrera", "Pablo", "Herrera", TipoDocumento.DNI, "49100006", CondicionIVA.CONSUMIDOR_FINAL,
                    null, null),
            new Cliente("Kiosco", "Kiosco La Esquina Prueba S.R.L.", null, TipoDocumento.CUIT,
                    cuitValido(3079990301L), CondicionIVA.RESPONSABLE_INSCRIPTO, "351 600-0007", null),
            new Cliente("Gómez", "Rosa", "Gómez", TipoDocumento.DNI, "49100008", CondicionIVA.CONSUMIDOR_FINAL,
                    "351 600-0008", null),
            new Cliente("Torres", "Miguel", "Torres", TipoDocumento.DNI, "49100009", CondicionIVA.CONSUMIDOR_FINAL,
                    null, null));

    record UsuarioPrueba(String usuario, String nombre, String apellido, String documento, String rol, boolean activo) {
    }

    static final List<UsuarioPrueba> USUARIOS = List.of(
            new UsuarioPrueba("encargado.prueba", "Elena", "Encargada", "49200001", ROL_ENCARGADO, true),
            new UsuarioPrueba("cajero.prueba", "Carlos", "Cajero", "49200002", ROL_CAJERO, true),
            new UsuarioPrueba("cajera2.prueba", "Camila", "Cajera", "49200003", ROL_CAJERO, true),
            new UsuarioPrueba("repositor.prueba", "Raúl", "Repositor", "49200004", ROL_REPOSITOR, true),
            new UsuarioPrueba("inactivo.prueba", "Iván", "Inactivo", "49200005", ROL_CAJERO, false));

    /** Un EAN-13 válido a partir de sus 12 primeros dígitos (agrega el dígito verificador). */
    static String ean13(String doceDigitos) {
        int suma = 0;
        for (int i = 0; i < 12; i++) {
            suma += (doceDigitos.charAt(i) - '0') * (i % 2 == 0 ? 1 : 3);
        }
        return doceDigitos + (10 - suma % 10) % 10;
    }

    /** El primer CUIT válido desde los 10 dígitos indicados (salta los que darían verificador 10). */
    static String cuitValido(long diezDigitos) {
        int[] pesos = {5, 4, 3, 2, 7, 6, 5, 4, 3, 2};
        for (long base = diezDigitos; ; base++) {
            String digitos = Long.toString(base);
            int suma = 0;
            for (int i = 0; i < 10; i++) {
                suma += (digitos.charAt(i) - '0') * pesos[i];
            }
            int verificador = 11 - suma % 11;
            if (verificador == 11) {
                verificador = 0;
            }
            if (verificador != 10) {
                return digitos.substring(0, 2) + "-" + digitos.substring(2) + "-" + verificador;
            }
        }
    }
}
