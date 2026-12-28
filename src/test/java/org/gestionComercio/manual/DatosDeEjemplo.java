package org.gestionComercio.manual;

import org.gestionComercio.dto.categoria.CategoriaDto;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.compra.CompraDto;
import org.gestionComercio.dto.compra.DetalleCompraDto;
import org.gestionComercio.dto.configuracion.ConfiguracionDto;
import org.gestionComercio.dto.cuentacorriente.PagoCuentaCorrienteDto;
import org.gestionComercio.dto.empresa.EmpresaDto;
import org.gestionComercio.dto.listaprecio.ListaPrecioDto;
import org.gestionComercio.dto.listaprecio.PrecioFijoDto;
import org.gestionComercio.dto.marca.MarcaDto;
import org.gestionComercio.dto.permiso.PermisoDto;
import org.gestionComercio.dto.producto.ProductoDto;
import org.gestionComercio.dto.promocion.PromocionDto;
import org.gestionComercio.dto.proveedor.ProveedorDto;
import org.gestionComercio.dto.rol.RolDto;
import org.gestionComercio.dto.usuario.UsuarioDto;
import org.gestionComercio.dto.venta.DetalleVentaDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.enums.AlcancePromocion;
import org.gestionComercio.enums.AlicuotaIVA;
import org.gestionComercio.enums.CondicionIVA;
import org.gestionComercio.enums.EstadoUsuario;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.MotivoAjusteInventario;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.Rubro;
import org.gestionComercio.enums.TipoComprobante;
import org.gestionComercio.enums.TipoDocumento;
import org.gestionComercio.enums.TipoMovimientoCaja;
import org.gestionComercio.enums.TipoPromocion;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.service.CajaService;
import org.gestionComercio.service.CategoriaService;
import org.gestionComercio.service.ClienteService;
import org.gestionComercio.service.CompraService;
import org.gestionComercio.service.ConfiguracionService;
import org.gestionComercio.service.CuentaCorrienteService;
import org.gestionComercio.service.CuentaProveedorService;
import org.gestionComercio.service.EmpresaService;
import org.gestionComercio.service.InventarioService;
import org.gestionComercio.service.ListaPrecioService;
import org.gestionComercio.service.MarcaService;
import org.gestionComercio.service.PermisoService;
import org.gestionComercio.service.PresupuestoService;
import org.gestionComercio.service.ProductoService;
import org.gestionComercio.service.PromocionService;
import org.gestionComercio.service.ProveedorService;
import org.gestionComercio.service.RolService;
import org.gestionComercio.service.UsuarioService;
import org.gestionComercio.service.VentaService;
import org.springframework.context.ApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Datos de ejemplo de un almacén para las capturas del manual: empresa,
 * categorías, marcas, proveedores, clientes, productos, un cajero, una compra,
 * ventas y movimientos de caja y de stock. Se cargan con los servicios de la
 * aplicación, con la sesión del administrador, como si se cargaran a mano.
 */
final class DatosDeEjemplo {

    private final ApplicationContext ctx;

    private final Map<String, Long> categorias = new HashMap<>();
    private final Map<String, Long> marcas = new HashMap<>();
    private final Map<String, Long> proveedores = new HashMap<>();
    private final Map<String, ProductoDto> productos = new HashMap<>();

    DatosDeEjemplo(ApplicationContext ctx) {
        this.ctx = ctx;
    }

    /** Empresa, catálogo, clientes, usuarios, una compra recibida y la caja abierta del administrador. */
    void cargarBase() {
        empresa();
        configuracion();
        catalogo();
        clientes();
        usuarios();
        compraInicial();
    }

    /** Ventas del día, un gasto, un ajuste de stock y una venta anulada (con la caja ya abierta). */
    void cargarMovimientos() {

        CajaService caja = ctx.getBean(CajaService.class);
        caja.registrarMovimiento(TipoMovimientoCaja.GASTO, new BigDecimal("3500"), "Flete de mercadería");
        caja.registrarMovimiento(TipoMovimientoCaja.INGRESO_MANUAL, new BigDecimal("5000"), "Cambio para la caja");

        vender(FormaPago.EFECTIVO, null, renglon("BEB-001", 2), renglon("ALM-002", 1), renglon("LAC-001", 2));
        vender(FormaPago.TARJETA_DEBITO, null, renglon("LIM-001", 1), renglon("ALM-004", 3));
        vender(FormaPago.EFECTIVO, null, renglon("GOL-001", 4), renglon("BEB-003", 1));
        vender(FormaPago.TRANSFERENCIA, "González", renglon("ALM-001", 5), renglon("ALM-003", 2), renglon("FIA-001", 1));
        vender(FormaPago.EFECTIVO, null, renglon("PAN-001", 1), renglon("LAC-002", 1));
        VentaDto anulada = vender(FormaPago.EFECTIVO, null, renglon("BEB-002", 1));
        vender(FormaPago.TARJETA_CREDITO, "Fernández", renglon("PER-001", 2), renglon("LIM-002", 1));

        ctx.getBean(VentaService.class).anular(anulada.getId(), "El cliente devolvió la mercadería");

        // Cuenta corriente: dos compras fiadas de Romero y un pago a cuenta en efectivo.
        VentaDto fiada = vender(FormaPago.CUENTA_CORRIENTE, "Romero", renglon("ALM-001", 3), renglon("BEB-001", 2));
        vender(FormaPago.CUENTA_CORRIENTE, "Romero", renglon("LAC-001", 4), renglon("PAN-001", 1));
        ctx.getBean(CuentaCorrienteService.class).registrarPago(PagoCuentaCorrienteDto.builder()
                .clienteId(fiada.getClienteId())
                .importe(new BigDecimal("5000"))
                .formaPago(FormaPago.EFECTIVO)
                .build());
        vender(FormaPago.CUENTA_CORRIENTE, "Fernández", renglon("ALM-004", 1), renglon("LAC-001", 2));

        // Lo que se le debe a un proveedor: una compra por vencer, una deuda anterior y un pago parcial.
        Long proveedor = proveedores.get("Bebidas Córdoba");
        ctx.getBean(CompraService.class).registrar(CompraDto.builder()
                .fecha(LocalDateTime.now().minusDays(1))
                .proveedorId(proveedor)
                .numeroFactura("A-0002-00004410")
                .formaPago(FormaPago.CUENTA_CORRIENTE)
                .fechaVencimiento(LocalDate.now().plusDays(15))
                .detalles(List.of(DetalleCompraDto.builder().productoId(productos.get("BEB-001").getId())
                        .cantidad(new BigDecimal("24")).precioCompra(new BigDecimal("1850")).build()))
                .build());
        CuentaProveedorService cuenta = ctx.getBean(CuentaProveedorService.class);
        cuenta.registrarDeudaAnterior(proveedor, new BigDecimal("38000"), LocalDate.now().minusDays(5),
                "Factura A-0002-00004102");
        cuenta.registrarPago(proveedor, new BigDecimal("20000"), FormaPago.TRANSFERENCIA, "Transferencia 88120");

        ctx.getBean(PresupuestoService.class).guardar(VentaDto.builder()
                .clienteId(cliente("González"))
                .descuento(BigDecimal.ZERO)
                .detalles(detalles(renglon("ALM-001", 20), renglon("ALM-003", 10)))
                .build(), LocalDate.now().plusDays(15), "Entrega en 48 horas");

        InventarioService inventario = ctx.getBean(InventarioService.class);
        inventario.ajustarStock(productos.get("LAC-002").getId(), new BigDecimal("3"),
                MotivoAjusteInventario.VENCIMIENTO, "Yogures vencidos");
        inventario.ajustarStock(productos.get("FIA-002").getId(), BigDecimal.ZERO,
                MotivoAjusteInventario.RECUENTO, null);
        inventario.registrarEntrada(productos.get("GOL-002").getId(), new BigDecimal("6"), "Devolución de cliente");
    }

    /** Promociones y listas de precios: después de las ventas de ejemplo, que se cobran al precio de venta. */
    void cargarPrecios() {

        PromocionService promociones = ctx.getBean(PromocionService.class);
        promociones.guardar(PromocionDto.builder().nombre("2x1 en alfajores").tipo(TipoPromocion.LLEVA_PAGA)
                .lleva(2).paga(1).alcance(AlcancePromocion.PRODUCTO).alcanceId(productos.get("GOL-001").getId())
                .desde(LocalDate.now()).hasta(LocalDate.now().plusDays(10)).build());
        promociones.guardar(PromocionDto.builder().nombre("10 % en lácteos").tipo(TipoPromocion.PORCENTAJE)
                .porcentaje(BigDecimal.TEN).alcance(AlcancePromocion.CATEGORIA).alcanceId(categorias.get("Lácteos"))
                .desde(LocalDate.now().plusDays(7)).build());

        ProductoDto aceite = productos.get("ALM-003");
        ctx.getBean(ListaPrecioService.class).guardar(ListaPrecioDto.builder().nombre("Mayorista")
                .porcentaje(new BigDecimal("-15"))
                .fijos(List.of(new PrecioFijoDto(aceite.getId(), aceite.getCodigo(), aceite.getNombre(),
                        aceite.getPrecioVenta(), new BigDecimal("2700"))))
                .build());
    }

    ProductoDto producto(String codigo) {
        return productos.get(codigo);
    }

    // ------------------------------------------------------------------

    private void empresa() {
        EmpresaService servicio = ctx.getBean(EmpresaService.class);
        EmpresaDto empresa = servicio.obtener();
        empresa.setRazonSocial("Almacén Don Pedro S.R.L.");
        empresa.setNombreFantasia("Almacén Don Pedro");
        empresa.setCuit(cuit("3071562843"));
        empresa.setIngresosBrutos("901-123456-7");
        empresa.setCondicionIva(CondicionIVA.RESPONSABLE_INSCRIPTO);
        empresa.setFechaInicioActividades(LocalDate.of(2015, 3, 1));
        empresa.setDireccion("Av. San Martín 1234, Córdoba");
        empresa.setTelefono("351 555-1234");
        empresa.setEmail("ventas@almacendonpedro.com.ar");
        empresa.setMontoMaximoCaja(new BigDecimal("150000"));
        empresa.setClientesAntesDeBloqueo(5);
        servicio.actualizar(empresa);
    }

    private void configuracion() {
        ConfiguracionService servicio = ctx.getBean(ConfiguracionService.class);
        servicio.cargarDatosIniciales(Rubro.ALMACEN);
        ConfiguracionDto configuracion = servicio.obtener();
        configuracion.setPieComprobante("Lunes a sábados de 8 a 21 h · Cambios dentro de los 30 días con el ticket");
        servicio.actualizar(configuracion);
    }

    private void catalogo() {

        for (CategoriaDto categoria : ctx.getBean(CategoriaService.class).findAll()) {
            categorias.put(categoria.getNombre(), categoria.getId());
        }

        MarcaService marcaService = ctx.getBean(MarcaService.class);
        for (String nombre : List.of("La Serenísima", "Coca-Cola", "Arcor", "Molinos", "Ala", "Paladini",
                "Bimbo", "Dove", "Marolio")) {
            marcas.put(nombre, marcaService.save(MarcaDto.builder().nombre(nombre).build()).getId());
        }

        ProveedorService proveedorService = ctx.getBean(ProveedorService.class);
        proveedores.put("Distribuidora del Centro", proveedorService.save(ProveedorDto.builder()
                .razonSocial("Distribuidora del Centro S.A.").cuit(cuit("3070998877"))
                .telefono("351 444-9000").email("pedidos@distcentro.com.ar")
                .direccion("Ruta 9 km 695, Córdoba").observaciones("Visita los martes. Pedido mínimo $ 150.000.")
                .build()).getId());
        proveedores.put("Lácteos del Sur", proveedorService.save(ProveedorDto.builder()
                .razonSocial("Lácteos del Sur S.R.L.").cuit(cuit("3071122334")).telefono("351 422-1100")
                .build()).getId());
        proveedores.put("Bebidas Córdoba", proveedorService.save(ProveedorDto.builder()
                .razonSocial("Bebidas Córdoba S.A.").cuit(cuit("3069876543")).telefono("351 477-2020")
                .build()).getId());

        producto("ALM-001", "7790070318107", "Arroz largo fino 1 kg", "Almacén", "Molinos", "Distribuidora del Centro", "980", "1450", "10");
        producto("ALM-002", "7790580660000", "Fideos spaghetti 500 g", "Almacén", "Molinos", "Distribuidora del Centro", "720", "1100", "12");
        producto("ALM-003", "7790060023718", "Aceite de girasol 1,5 L", "Almacén", "Marolio", "Distribuidora del Centro", "2350", "3290", "6");
        producto("ALM-004", "7790070411716", "Yerba mate 1 kg", "Almacén", "Marolio", "Distribuidora del Centro", "3100", "4390", "8");
        producto("BEB-001", "7790895000997", "Gaseosa cola 2,25 L", "Bebidas", "Coca-Cola", "Bebidas Córdoba", "1850", "2690", "12");
        producto("BEB-002", "7790895001017", "Gaseosa lima limón 2,25 L", "Bebidas", "Coca-Cola", "Bebidas Córdoba", "1750", "2550", "6");
        producto("BEB-003", "7790895067556", "Agua mineral 2 L", "Bebidas", "Coca-Cola", "Bebidas Córdoba", "690", "1050", "12");
        producto("LAC-001", "7790742033901", "Leche entera 1 L", "Lácteos", "La Serenísima", "Lácteos del Sur", "1050", "1490", "24");
        producto("LAC-002", "7790742366306", "Yogur bebible frutilla 1 L", "Lácteos", "La Serenísima", "Lácteos del Sur", "1600", "2290", "6");
        producto("LAC-003", "7790742181107", "Manteca 200 g", "Lácteos", "La Serenísima", "Lácteos del Sur", "1900", "2690", "6");
        producto("FIA-001", "2000000000015", "Jamón cocido feteado (kg)", "Fiambrería", "Paladini", "Distribuidora del Centro", "9800", "14500", "2");
        producto("FIA-002", "7790360720072", "Salame milán 250 g", "Fiambrería", "Paladini", "Distribuidora del Centro", "3800", "5490", "4");
        producto("PAN-001", "7790040613201", "Pan lactal blanco 550 g", "Panificados", "Bimbo", "Distribuidora del Centro", "2100", "2990", "6");
        producto("GOL-001", "7790580402202", "Alfajor triple chocolate", "Golosinas", "Arcor", "Distribuidora del Centro", "520", "850", "24");
        producto("GOL-002", "7790580127402", "Caramelos masticables x 800 g", "Golosinas", "Arcor", "Distribuidora del Centro", "2800", "3990", "3");
        producto("LIM-001", "7791290012345", "Jabón en polvo 800 g", "Limpieza", "Ala", "Distribuidora del Centro", "2650", "3790", "6");
        producto("LIM-002", "7791290798700", "Detergente 750 ml", "Limpieza", "Ala", "Distribuidora del Centro", "1450", "2090", "6");
        producto("PER-001", "7791293045721", "Jabón de tocador x 3", "Perfumería", "Dove", "Distribuidora del Centro", "2400", "3450", "6");
    }

    private void producto(String codigo, String codigoBarras, String nombre, String categoria, String marca,
                          String proveedor, String compra, String venta, String minimo) {

        boolean porKilo = nombre.endsWith("(kg)");

        ProductoDto guardado = ctx.getBean(ProductoService.class).save(ProductoDto.builder()
                .codigo(codigo)
                .codigoBarras(porKilo ? null : ean13(codigoBarras.substring(0, 12)))
                .nombre(nombre)
                .precioCompra(new BigDecimal(compra))
                .precioVenta(new BigDecimal(venta))
                .stockMinimo(new BigDecimal(minimo))
                .manejaStock(true)
                .permiteStockNegativo(false)
                .unidadMedida(porKilo ? UnidadMedida.KILOGRAMO : UnidadMedida.UNIDAD)
                .alicuotaIVA(AlicuotaIVA.IVA_21)
                .categoriaId(categorias.get(categoria))
                .marcaId(marcas.get(marca))
                .proveedorId(proveedores.get(proveedor))
                .build());

        productos.put(codigo, guardado);
    }

    private void clientes() {
        ClienteService servicio = ctx.getBean(ClienteService.class);
        servicio.save(ClienteDto.builder().nombre("Lucía").apellido("González").tipoDocumento(TipoDocumento.DNI)
                .numeroDocumento("30123456").condicionIva(CondicionIVA.CONSUMIDOR_FINAL)
                .telefono("351 612-3344").email("lucia.gonzalez@mail.com").build());
        servicio.save(ClienteDto.builder().nombre("Martín").apellido("Fernández").tipoDocumento(TipoDocumento.DNI)
                .numeroDocumento("27456789").condicionIva(CondicionIVA.CONSUMIDOR_FINAL).build());
        servicio.save(ClienteDto.builder().nombre("Bar El Encuentro S.R.L.").tipoDocumento(TipoDocumento.CUIT)
                .numeroDocumento(cuit("3071456789")).condicionIva(CondicionIVA.RESPONSABLE_INSCRIPTO)
                .telefono("351 423-8899").direccion("Bv. Illia 456, Córdoba").build());
        servicio.save(ClienteDto.builder().nombre("Carla").apellido("Romero").tipoDocumento(TipoDocumento.CUIT)
                .numeroDocumento(cuit("2731234567")).condicionIva(CondicionIVA.MONOTRIBUTISTA)
                .email("carla.romero@mail.com").limiteCredito(new BigDecimal("20000")).build());
    }

    private void usuarios() {

        Set<PermisoCodigo> deCajero = Set.of(
                PermisoCodigo.VENTA_VER, PermisoCodigo.VENTA_CREAR,
                PermisoCodigo.CAJA_VER, PermisoCodigo.CAJA_ABRIR, PermisoCodigo.CAJA_CERRAR,
                PermisoCodigo.CAJA_REGISTRAR_MOVIMIENTO,
                PermisoCodigo.CLIENTE_VER, PermisoCodigo.CLIENTE_CREAR,
                PermisoCodigo.PRODUCTO_VER, PermisoCodigo.INVENTARIO_VER);

        Set<Long> permisos = ctx.getBean(PermisoService.class).findAll().stream()
                .filter(p -> deCajero.contains(p.getCodigo()))
                .map(PermisoDto::getId)
                .collect(Collectors.toSet());

        RolDto cajero = ctx.getBean(RolService.class).save(RolDto.builder()
                .nombre("CAJERO").descripcion("Vende y maneja su caja").permisoIds(permisos).build());

        UsuarioService usuarios = ctx.getBean(UsuarioService.class);
        usuarios.save(UsuarioDto.builder().usuario("mgomez").nombre("María").apellido("Gómez")
                .tipoDocumento(TipoDocumento.DNI).documento("33444555").estadoUsuario(EstadoUsuario.ACTIVO)
                .rolId(cajero.getId()).password("cajero123").build());
        usuarios.save(UsuarioDto.builder().usuario("jperez").nombre("Juan").apellido("Pérez")
                .tipoDocumento(TipoDocumento.DNI).documento("35666777").estadoUsuario(EstadoUsuario.ACTIVO)
                .rolId(cajero.getId()).password("cajero123").build());
    }

    /** La mercadería inicial: una compra por proveedor, recibida, pagada por transferencia. */
    private void compraInicial() {

        Map<Long, List<DetalleCompraDto>> porProveedor = new HashMap<>();

        for (ProductoDto producto : productos.values()) {
            BigDecimal cantidad = producto.getUnidadMedida() == UnidadMedida.KILOGRAMO
                    ? new BigDecimal("6.5")
                    : producto.getStockMinimo().multiply(new BigDecimal("3"));
            porProveedor.computeIfAbsent(producto.getProveedorId(), id -> new ArrayList<>())
                    .add(DetalleCompraDto.builder().productoId(producto.getId()).cantidad(cantidad)
                            .precioCompra(producto.getPrecioCompra()).build());
        }

        int factura = 1520;
        for (Map.Entry<Long, List<DetalleCompraDto>> compra : porProveedor.entrySet()) {
            ctx.getBean(CompraService.class).registrar(CompraDto.builder()
                    .fecha(LocalDateTime.now().minusDays(2))
                    .proveedorId(compra.getKey())
                    .numeroFactura("A-0003-0000" + factura++)
                    .formaPago(FormaPago.TRANSFERENCIA)
                    .detalles(compra.getValue())
                    .build());
        }
    }

    private record Renglon(String codigo, int cantidad) {
    }

    private static Renglon renglon(String codigo, int cantidad) {
        return new Renglon(codigo, cantidad);
    }

    private VentaDto vender(FormaPago formaPago, String apellidoCliente, Renglon... renglones) {

        return ctx.getBean(VentaService.class).registrar(VentaDto.builder()
                .tipoComprobante(TipoComprobante.TICKET)
                .clienteId(apellidoCliente == null ? null : cliente(apellidoCliente))
                .formaPago(formaPago)
                .descuento(BigDecimal.ZERO)
                .detalles(detalles(renglones))
                .build());
    }

    private Long cliente(String apellido) {
        return ctx.getBean(ClienteService.class).findAll().stream()
                .filter(c -> apellido.equals(c.getApellido()))
                .findFirst().orElseThrow().getId();
    }

    private List<DetalleVentaDto> detalles(Renglon... renglones) {

        List<DetalleVentaDto> detalles = new ArrayList<>();
        for (Renglon renglon : renglones) {
            ProductoDto producto = productos.get(renglon.codigo());
            detalles.add(DetalleVentaDto.builder().productoId(producto.getId())
                    .cantidad(BigDecimal.valueOf(renglon.cantidad())).precioUnitario(producto.getPrecioVenta()).build());
        }
        return detalles;
    }

    /** Un EAN-13 válido a partir de sus 12 primeros dígitos (agrega el dígito verificador). */
    static String ean13(String doceDigitos) {
        int suma = 0;
        for (int i = 0; i < 12; i++) {
            suma += (doceDigitos.charAt(i) - '0') * (i % 2 == 0 ? 1 : 3);
        }
        return doceDigitos + (10 - suma % 10) % 10;
    }

    /** Un CUIT válido a partir de sus 10 primeros dígitos (agrega el dígito verificador). */
    static String cuit(String diezDigitos) {
        int[] pesos = {5, 4, 3, 2, 7, 6, 5, 4, 3, 2};
        int suma = 0;
        for (int i = 0; i < 10; i++) {
            suma += (diezDigitos.charAt(i) - '0') * pesos[i];
        }
        int verificador = 11 - suma % 11;
        if (verificador == 11) {
            verificador = 0;
        }
        if (verificador == 10) {
            throw new IllegalArgumentException("Elija otros dígitos para el CUIT de ejemplo: " + diezDigitos);
        }
        return diezDigitos.substring(0, 2) + "-" + diezDigitos.substring(2) + "-" + verificador;
    }
}
