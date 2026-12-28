package org.gestionComercio.service.impl;

import jakarta.persistence.EntityManager;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.gestionComercio.config.AuditorProvider;
import org.gestionComercio.config.JpaAuditingConfig;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.cuentacorriente.MovimientoCuentaCorrienteDto;
import org.gestionComercio.dto.cuentacorriente.PagoCuentaCorrienteDto;
import org.gestionComercio.dto.producto.ProductoDto;
import org.gestionComercio.dto.venta.AutorizacionCredito;
import org.gestionComercio.dto.venta.DetalleVentaDto;
import org.gestionComercio.dto.venta.ResumenVentas;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.dto.venta.VentasPorCaja;
import org.gestionComercio.entity.Caja;
import org.gestionComercio.entity.Categoria;
import org.gestionComercio.entity.Cliente;
import org.gestionComercio.entity.CobroQr;
import org.gestionComercio.entity.DetalleCobroQr;
import org.gestionComercio.entity.Empresa;
import org.gestionComercio.entity.Marca;
import org.gestionComercio.entity.MovimientoCaja;
import org.gestionComercio.entity.Permiso;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.entity.Proveedor;
import org.gestionComercio.entity.Rol;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.entity.Venta;
import org.gestionComercio.enums.CondicionIVA;
import org.gestionComercio.enums.EstadoCaja;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.EstadoUsuario;
import org.gestionComercio.enums.EstadoVenta;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.OrigenMovimientoInventario;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.TipoComprobante;
import org.gestionComercio.enums.TipoDocumento;
import org.gestionComercio.enums.TipoMovimientoCaja;
import org.gestionComercio.enums.TipoMovimientoCuentaCorriente;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.exception.AuthenticationException;
import org.gestionComercio.exception.AuthorizationException;
import org.gestionComercio.exception.LimiteCreditoExcedidoException;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.arca.AlmacenClaveEnMemoria;
import org.gestionComercio.arca.ArcaConfig;
import org.gestionComercio.arca.ClaveCertificadoArca;
import org.gestionComercio.dto.configuracion.ConfiguracionDto;
import org.gestionComercio.dto.presupuesto.PresupuestoDto;
import org.gestionComercio.dto.venta.EtiquetaBalanzaDto;
import org.gestionComercio.dto.venta.PagoVentaDto;
import org.gestionComercio.entity.ListaPrecio;
import org.gestionComercio.entity.ListaPrecioProducto;
import org.gestionComercio.entity.Presupuesto;
import org.gestionComercio.entity.Promocion;
import org.gestionComercio.enums.ContenidoBalanza;
import org.gestionComercio.enums.EstadoPresupuesto;
import org.gestionComercio.enums.TipoPromocion;
import org.gestionComercio.etiqueta.CodigoBarras;
import org.gestionComercio.mapper.ClienteMapperImpl;
import org.gestionComercio.mapper.ComprobanteArcaMapperImpl;
import org.gestionComercio.mapper.ConfiguracionMapperImpl;
import org.gestionComercio.mapper.DetalleVentaMapperImpl;
import org.gestionComercio.mapper.EmpresaMapperImpl;
import org.gestionComercio.mapper.ProductoMapperImpl;
import org.gestionComercio.mapper.MovimientoInventarioMapperImpl;
import org.gestionComercio.mapper.VentaMapperImpl;
import org.gestionComercio.repository.MovimientoCajaRepository;
import org.gestionComercio.repository.MovimientoInventarioRepository;
import org.gestionComercio.repository.NumeradorComprobanteRepository;
import org.gestionComercio.repository.VentaRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.ComprobanteVentaService;
import org.gestionComercio.service.CuentaCorrienteService;
import org.gestionComercio.service.InventarioService;
import org.gestionComercio.service.VentaService;
import org.gestionComercio.licencia.ModulosTodosHabilitados;
import org.gestionComercio.precio.PreciosVigentes;
import org.gestionComercio.promocion.ReglaPromocion;
import org.gestionComercio.service.ConfiguracionService;
import org.gestionComercio.service.PresupuestoService;
import org.gestionComercio.service.impl.arca.ConfiguracionArcaVigente;
import org.gestionComercio.service.impl.arca.EmisionComprobantesArca;
import org.gestionComercio.support.PostgresTestcontainersConfig;
import org.gestionComercio.validation.VentaValidator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Prueba el registro de ventas contra un PostgreSQL real (Testcontainers) para verificar que
 * venta, stock y caja se confirmen o se reviertan juntos.
 */
@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.show-sql=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({
        PostgresTestcontainersConfig.class,
        VentaServiceImpl.class,
        PresupuestoServiceImpl.class,
        AutorizadorEncargado.class,
        AuthenticationServiceImpl.class,
        IntentosIngreso.class,
        BCryptPasswordService.class,
        ControlEfectivoCaja.class,
        ConfiguracionServiceImpl.class,
        ConfiguracionMapperImpl.class,
        NumeradorComprobanteRepository.class,
        ComprobanteVentaServiceImpl.class,
        EmpresaMapperImpl.class,
        VentaValidator.class,
        PreciosVigentes.class,
        EmisionComprobantesArca.class,
        ConfiguracionArcaVigente.class,
        ModulosTodosHabilitados.class,
        ClaveCertificadoArca.class,
        AlmacenClaveEnMemoria.class,
        ArcaConfig.class,
        ComprobanteArcaMapperImpl.class,
        VentaMapperImpl.class,
        DetalleVentaMapperImpl.class,
        ProductoMapperImpl.class,
        ClienteMapperImpl.class,
        LibroCuentaCorriente.class,
        CuentaCorrienteServiceImpl.class,
        InventarioServiceImpl.class,
        InventarioComprobanteServiceImpl.class,
        RegistradorMovimientosInventario.class,
        MovimientoInventarioMapperImpl.class,
        SesionUsuario.class,
        JpaAuditingConfig.class,
        AuditorProvider.class
})
class VentaServiceIntegrationTest {

    private static final AtomicLong SECUENCIA = new AtomicLong(System.currentTimeMillis() % 1_000_000);

    @Autowired
    private VentaService ventaService;

    @Autowired
    private PresupuestoService presupuestoService;

    @Autowired
    private ComprobanteVentaService comprobanteVentaService;

    @Autowired
    private CuentaCorrienteService cuentaCorrienteService;

    @Autowired
    private InventarioService inventarioService;

    @Autowired
    private ConfiguracionService configuracionService;

    @Autowired
    private VentaRepository ventaRepository;

    @Autowired
    private MovimientoCajaRepository movimientoCajaRepository;

    @Autowired
    private MovimientoInventarioRepository movimientoInventarioRepository;

    @Autowired
    private SesionUsuario sesionUsuario;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate transaccion;

    private String sufijo;

    private Usuario usuario;
    private Categoria categoria;
    private Marca marca;
    private Proveedor proveedor;

    @BeforeEach
    void setUp() {
        transaccion = new TransactionTemplate(transactionManager);
        sesionUsuario.cerrarSesion();

        sufijo = String.valueOf(SECUENCIA.incrementAndGet());

        usuario = transaccion.execute(status -> {
            Empresa empresa = Empresa.builder()
                    .razonSocial("Empresa " + sufijo).cuit("30" + sufijo)
                    .condicionIva(CondicionIVA.RESPONSABLE_INSCRIPTO)
                    .build();
            Rol rol = Rol.builder().nombre("ROL" + sufijo).build();
            Usuario u = Usuario.builder()
                    .usuario("user" + sufijo).password("x").nombre("Ana").apellido("Pérez")
                    .empresa(empresa).rol(rol).tipoDocumento(TipoDocumento.DNI).documento(sufijo)
                    .build();
            categoria = Categoria.builder().nombre("Categoria " + sufijo).build();
            marca = Marca.builder().nombre("Marca " + sufijo).build();
            proveedor = Proveedor.builder().razonSocial("Proveedor " + sufijo).build();
            entityManager.persist(empresa);
            entityManager.persist(rol);
            entityManager.persist(u);
            entityManager.persist(categoria);
            entityManager.persist(marca);
            entityManager.persist(proveedor);
            return u;
        });

        sesionUsuario.iniciarSesion(usuario, EnumSet.allOf(PermisoCodigo.class));
    }

    private Long abrirCaja() {
        return transaccion.execute(status -> {
            Caja caja = Caja.builder()
                    .fechaApertura(LocalDateTime.now())
                    .saldoInicial(new BigDecimal("1000.00"))
                    .estadoCaja(EstadoCaja.ABIERTA)
                    .usuario(entityManager.merge(usuario))
                    .usuarioApertura(entityManager.merge(usuario))
                    .build();
            entityManager.persist(caja);
            return caja.getId();
        });
    }

    private Long crearProducto(String nombre, String precio, String stock, UnidadMedida unidad, boolean manejaStock) {
        Long id = transaccion.execute(status -> {
            Producto producto = Producto.builder()
                    .codigo(nombre + sufijo).nombre(nombre + " " + sufijo).unidadMedida(unidad)
                    .precioVenta(new BigDecimal(precio))
                    .manejaStock(manejaStock)
                    .categoria(entityManager.merge(categoria))
                    .marca(entityManager.merge(marca))
                    .proveedor(entityManager.merge(proveedor))
                    .build();
            entityManager.persist(producto);
            return producto.getId();
        });

        if (new BigDecimal(stock).signum() > 0) {
            inventarioService.registrarEntrada(id, new BigDecimal(stock), "Stock inicial");
        }

        return id;
    }

    private Long crearCliente(EstadoRegistro estado) {
        return transaccion.execute(status -> {
            Cliente cliente = Cliente.builder()
                    .nombre("Juan").apellido("Gómez")
                    .tipoDocumento(TipoDocumento.DNI).numeroDocumento("2" + sufijo)
                    .build();
            cliente.setEstadoRegistro(estado);
            entityManager.persist(cliente);
            return cliente.getId();
        });
    }

    private BigDecimal stockDe(Long productoId) {
        return transaccion.execute(status -> entityManager.find(Producto.class, productoId).getStock());
    }

    private List<MovimientoCaja> movimientosDeCaja(Long cajaId) {
        return movimientoCajaRepository.findByCajaIdOrderByFechaAscIdAsc(cajaId);
    }

    private static DetalleVentaDto renglon(Long productoId, String cantidad) {
        return DetalleVentaDto.builder().productoId(productoId).cantidad(new BigDecimal(cantidad)).build();
    }

    private static VentaDto venta(FormaPago formaPago, DetalleVentaDto... renglones) {
        return VentaDto.builder()
                .formaPago(formaPago)
                .detalles(new ArrayList<>(List.of(renglones)))
                .build();
    }

    // ------------------------------------------------------------------
    // Etiquetas de balanza
    // ------------------------------------------------------------------

    /** Un código de balanza que no usa otro test, y el producto que lo tiene. */
    private int asignarCodigoBalanza(Long productoId) {
        int codigo = (int) (SECUENCIA.incrementAndGet() % 90_000) + 10_000;
        transaccion.executeWithoutResult(status ->
                entityManager.find(Producto.class, productoId).setCodigoBalanza(codigo));
        return codigo;
    }

    private static String etiqueta(int codigo, int valor) {
        String sinVerificador = "27" + String.format("%05d%05d", codigo, valor);
        return sinVerificador + CodigoBarras.digitoVerificador(sinVerificador);
    }

    /** La configuración es una sola para toda la base: al terminar vuelve a quedar sin balanza. */
    private void conBalanza(ContenidoBalanza contenido, Runnable prueba) {
        ConfiguracionDto configuracion = configuracionService.obtener();
        configuracion.setBalanzaPrefijo(27);
        configuracion.setBalanzaContenido(contenido);
        configuracionService.actualizar(configuracion);
        try {
            prueba.run();
        } finally {
            configuracion.setBalanzaPrefijo(null);
            configuracionService.actualizar(configuracion);
        }
    }

    private static DetalleVentaDto renglon(EtiquetaBalanzaDto etiqueta) {
        return DetalleVentaDto.builder().productoId(etiqueta.producto().getId())
                .cantidad(etiqueta.cantidad()).importeEtiqueta(etiqueta.importe()).build();
    }

    @Test
    @DisplayName("Una etiqueta con peso da la cantidad en la unidad del producto")
    void etiquetaConPeso() {
        Long queso = crearProducto("Queso", "8000.00", "5", UnidadMedida.KILOGRAMO, true);
        Long pan = crearProducto("Pan", "10.00", "5000", UnidadMedida.GRAMO, true);
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        int codigoQueso = asignarCodigoBalanza(queso);
        int codigoPan = asignarCodigoBalanza(pan);
        int codigoGaseosa = asignarCodigoBalanza(gaseosa);

        assertThat(ventaService.leerEtiquetaBalanza(etiqueta(codigoQueso, 375))).isEmpty();

        conBalanza(ContenidoBalanza.PESO, () -> {

            EtiquetaBalanzaDto leida = ventaService.leerEtiquetaBalanza(etiqueta(codigoQueso, 375)).orElseThrow();
            assertThat(leida.producto().getId()).isEqualTo(queso);
            assertThat(leida.cantidad()).isEqualByComparingTo("0.375");
            assertThat(leida.importe()).isNull();

            assertThat(ventaService.leerEtiquetaBalanza(etiqueta(codigoPan, 375)).orElseThrow().cantidad())
                    .isEqualByComparingTo("375");
            assertThatThrownBy(() -> ventaService.leerEtiquetaBalanza(etiqueta(codigoGaseosa, 375)))
                    .isInstanceOf(BusinessException.class).hasMessageContaining("se vende por unidad");
            assertThatThrownBy(() -> ventaService.leerEtiquetaBalanza(etiqueta(1, 375)))
                    .isInstanceOf(BusinessException.class).hasMessageContaining("ningún producto");
            assertThat(ventaService.leerEtiquetaBalanza("7790001000011")).isEmpty();
        });
    }

    @Test
    @DisplayName("Una etiqueta con importe se vende exactamente por ese importe, también repetida")
    void etiquetaConImporte() {
        abrirCaja();
        Long queso = crearProducto("Queso", "8990.00", "5", UnidadMedida.KILOGRAMO, true);
        int codigo = asignarCodigoBalanza(queso);

        conBalanza(ContenidoBalanza.IMPORTE, () -> {

            EtiquetaBalanzaDto leida = ventaService.leerEtiquetaBalanza(etiqueta(codigo, 1234)).orElseThrow();
            assertThat(leida.cantidad()).isEqualByComparingTo("0.137");

            VentaDto guardada = ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(leida), renglon(leida)));

            // 0,137 × 8990 daría 1231,63.
            assertThat(guardada.getTotal()).isEqualByComparingTo("2468");
            assertThat(guardada.getDetalles()).extracting(DetalleVentaDto::getSubtotal)
                    .usingElementComparator(BigDecimal::compareTo)
                    .containsExactly(new BigDecimal("1234"), new BigDecimal("1234"));
            assertThat(stockDe(queso)).isEqualByComparingTo("4.726");
        });
    }

    @Test
    @DisplayName("No se registra un importe de etiqueta que no corresponde a la cantidad con el precio actual")
    void importeDeEtiquetaQueNoCorresponde() {
        abrirCaja();
        Long queso = crearProducto("Queso", "8990.00", "5", UnidadMedida.KILOGRAMO, true);
        DetalleVentaDto alterado = renglon(queso, "0.500");
        alterado.setImporteEtiqueta(new BigDecimal("1234"));

        assertThatThrownBy(() -> ventaService.registrar(venta(FormaPago.EFECTIVO, alterado)))
                .isInstanceOfSatisfying(ValidationException.class, e ->
                        assertThat(e.getValidationResult().getErrors())
                                .extracting(err -> err.getField()).containsExactly("detalles[0].importeEtiqueta"));
        assertThat(stockDe(queso)).isEqualByComparingTo("5");
    }

    // ------------------------------------------------------------------
    // Listas de precios
    // ------------------------------------------------------------------

    /** Una lista del 10 % menos, con un precio fijo para el producto, asignada al cliente. */
    private Long crearLista(Long clienteId, Long productoId, String fijo) {
        return transaccion.execute(status -> {
            ListaPrecio lista = ListaPrecio.builder()
                    .nombre("Mayorista " + sufijo).porcentaje(new BigDecimal("-10")).build();
            lista.getProductos().add(ListaPrecioProducto.builder().lista(lista)
                    .producto(entityManager.find(Producto.class, productoId)).precio(new BigDecimal(fijo)).build());
            entityManager.persist(lista);
            entityManager.find(Cliente.class, clienteId).setListaPrecio(lista);
            return lista.getId();
        });
    }

    @Test
    @DisplayName("Cobra los precios de la lista del cliente; cambiarla no altera la venta registrada")
    void listaDePrecios() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1000.00", "10", UnidadMedida.UNIDAD, true);
        Long yerba = crearProducto("Yerba", "3000.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteId = crearCliente(EstadoRegistro.ACTIVO);
        Long listaId = crearLista(clienteId, gaseosa, "650.00");

        assertThat(ventaService.preciosDelCliente(clienteId).nombre()).isEqualTo("Mayorista " + sufijo);
        assertThat(ventaService.listarClientes()).filteredOn(c -> c.getId().equals(clienteId))
                .singleElement().satisfies(c -> assertThat(c.getListaPrecioId()).isEqualTo(listaId));

        VentaDto dto = venta(FormaPago.EFECTIVO, renglon(gaseosa, "2"), renglon(yerba, "1"));
        dto.setClienteId(clienteId);
        VentaDto guardada = ventaService.registrar(dto);

        transaccion.executeWithoutResult(s -> {
            ListaPrecio lista = entityManager.find(ListaPrecio.class, listaId);
            lista.setNombre("Otra " + sufijo);
            lista.setPorcentaje(new BigDecimal("50"));
            lista.getProductos().get(0).setEstadoRegistro(EstadoRegistro.INACTIVO);
        });

        VentaDto leida = ventaService.obtener(guardada.getId());
        assertThat(leida.getListaPrecios()).isEqualTo("Mayorista " + sufijo);
        assertThat(leida.getTotal()).isEqualByComparingTo("4000");
        assertThat(leida.getDetalles()).extracting(DetalleVentaDto::getPrecioUnitario)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("650"), new BigDecimal("2700"));

        // Con la lista cambiada: sin el precio fijo, 1000 + 50 %.
        assertThat(ventaService.preciosDelCliente(clienteId).precio(gaseosa, new BigDecimal("1000.00")))
                .isEqualByComparingTo("1500");

        // Dada de baja, y a consumidor final: el precio de venta.
        transaccion.executeWithoutResult(s ->
                entityManager.find(ListaPrecio.class, listaId).setEstadoRegistro(EstadoRegistro.INACTIVO));
        dto = venta(FormaPago.EFECTIVO, renglon(gaseosa, "1"));
        dto.setClienteId(clienteId);
        guardada = ventaService.registrar(dto);
        assertThat(guardada.getTotal()).isEqualByComparingTo("1000");
        assertThat(guardada.getListaPrecios()).isNull();
        assertThat(ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(yerba, "1"))).getTotal())
                .isEqualByComparingTo("3000");
    }

    // ------------------------------------------------------------------
    // Promociones
    // ------------------------------------------------------------------

    /** Una promoción sobre el producto (o sobre la marca de los productos del test, con producto null). */
    private Promocion crearPromocion(String nombre, TipoPromocion tipo, String porcentaje, Long productoId,
                                     LocalDate desde, LocalDate hasta) {
        return transaccion.execute(status -> {
            Promocion promocion = Promocion.builder()
                    .nombre(nombre).tipo(tipo).desde(desde).hasta(hasta)
                    .porcentaje(porcentaje == null ? null : new BigDecimal(porcentaje))
                    .lleva(porcentaje == null ? 2 : null).paga(porcentaje == null ? 1 : null)
                    .producto(productoId == null ? null : entityManager.find(Producto.class, productoId))
                    .marca(productoId == null ? entityManager.merge(marca) : null)
                    .build();
            entityManager.persist(promocion);
            return promocion;
        });
    }

    @Test
    @DisplayName("Aplica sola la promoción vigente más conveniente, sin acumular, y cobra el importe ya descontado")
    void promocionMasConveniente() {
        Long cajaId = abrirCaja();
        LocalDate hoy = LocalDate.now();
        Long gaseosa = crearProducto("Gaseosa", "1000.00", "10", UnidadMedida.UNIDAD, true);
        Long queso = crearProducto("Queso", "8000.00", "5", UnidadMedida.KILOGRAMO, true);
        crearPromocion("2x1", TipoPromocion.LLEVA_PAGA, null, gaseosa, hoy, hoy);
        crearPromocion("10 de la marca", TipoPromocion.PORCENTAJE, "10", null, hoy.minusDays(1), null);
        crearPromocion("Vencida", TipoPromocion.PORCENTAJE, "90", gaseosa, hoy.minusDays(9), hoy.minusDays(1));
        crearPromocion("Futura", TipoPromocion.PORCENTAJE, "90", gaseosa, hoy.plusDays(1), null);
        Promocion deBaja = crearPromocion("De baja", TipoPromocion.PORCENTAJE, "90", gaseosa, hoy, null);
        transaccion.executeWithoutResult(s ->
                entityManager.merge(deBaja).setEstadoRegistro(EstadoRegistro.INACTIVO));

        VentaDto dto = venta(FormaPago.EFECTIVO, renglon(gaseosa, "3"), renglon(queso, "0.5"));
        dto.setDescuento(new BigDecimal("100"));
        VentaDto guardada = ventaService.obtener(ventaService.registrar(dto).getId());

        // 3000 − 1000 (2x1, mejor que el 10 %) + 4000 − 400 (10 %) − 100 de descuento
        assertThat(guardada.getSubtotal()).isEqualByComparingTo("5600");
        assertThat(guardada.getTotal()).isEqualByComparingTo("5500");
        assertThat(guardada.ahorroPorPromociones()).isEqualByComparingTo("1400");
        assertThat(guardada.getDetalles()).extracting(DetalleVentaDto::getPromocion)
                .containsExactly("2x1", "10 de la marca");
        assertThat(guardada.getDetalles().get(0).getSubtotal()).isEqualByComparingTo("2000");
        assertThat(guardada.getDetalles().get(0).getPrecioUnitario()).isEqualByComparingTo("1000");
        assertThat(movimientosDeCaja(cajaId).get(0).getImporte()).isEqualByComparingTo("5500");
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("7");
    }

    @Test
    @DisplayName("Cambiar la promoción no altera la venta registrada, y la siguiente usa la nueva")
    void cambiarPromocionNoAlteraVentas() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1000.00", "10", UnidadMedida.UNIDAD, true);
        Promocion promocion = crearPromocion("Diez", TipoPromocion.PORCENTAJE, "10", gaseosa, LocalDate.now(), null);
        VentaDto antes = ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1")));

        transaccion.executeWithoutResult(s -> {
            Promocion p = entityManager.merge(promocion);
            p.setNombre("Veinte");
            p.setPorcentaje(new BigDecimal("20"));
        });

        VentaDto leida = ventaService.obtener(antes.getId());
        assertThat(leida.getTotal()).isEqualByComparingTo("900");
        assertThat(leida.getDetalles().get(0).getPromocion()).isEqualTo("Diez");
        assertThat(ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1"))).getTotal())
                .isEqualByComparingTo("800");
    }

    @Test
    @DisplayName("Si la promoción que vio el cliente ya no corresponde, no se registra la venta")
    void promocionDistintaDeLaMostrada() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1000.00", "10", UnidadMedida.UNIDAD, true);
        DetalleVentaDto renglon = renglon(gaseosa, "2");
        renglon.setDescuentoPromocion(new BigDecimal("1000"));

        assertThatThrownBy(() -> ventaService.registrar(venta(FormaPago.EFECTIVO, renglon)))
                .isInstanceOfSatisfying(ValidationException.class, e ->
                        assertThat(e.getValidationResult().getErrors()).extracting(err -> err.getField())
                                .containsExactly("detalles[0].descuentoPromocion"));

        crearPromocion("2x1", TipoPromocion.LLEVA_PAGA, null, gaseosa, LocalDate.now(), null);
        assertThat(ventaService.promocionesVigentes()).extracting(ReglaPromocion::productoId).contains(gaseosa);
        assertThat(ventaService.registrar(venta(FormaPago.EFECTIVO, renglon)).getTotal())
                .isEqualByComparingTo("1000");
    }

    // ------------------------------------------------------------------
    // Registro
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Una venta en efectivo guarda renglones con precio, descuenta stock e ingresa el total en caja")
    void ventaEnEfectivo() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long queso = crearProducto("Queso", "8000.00", "5", UnidadMedida.KILOGRAMO, true);

        VentaDto dto = venta(FormaPago.EFECTIVO, renglon(gaseosa, "2"), renglon(queso, "0.375"));
        dto.setDescuento(new BigDecimal("500"));

        VentaDto guardada = ventaService.registrar(dto);

        // 2 × 1500 = 3000; 0,375 × 8000 = 3000; subtotal 6000 − 500 = 5500
        assertThat(guardada.getId()).isNotNull();
        assertThat(guardada.getFecha()).isNotNull();
        assertThat(guardada.getUsuarioId()).isEqualTo(usuario.getId());
        assertThat(guardada.getCajaId()).isEqualTo(cajaId);
        assertThat(guardada.getClienteId()).isNull();
        assertThat(guardada.getClienteNombre()).isEqualTo(VentaDto.CONSUMIDOR_FINAL);
        assertThat(guardada.getEstadoVenta()).isEqualTo(EstadoVenta.PAGADA);
        assertThat(guardada.getSubtotal()).isEqualByComparingTo("6000");
        assertThat(guardada.getDescuento()).isEqualByComparingTo("500");
        assertThat(guardada.getTotal()).isEqualByComparingTo("5500");
        assertThat(guardada.getDetalles()).extracting(DetalleVentaDto::getPrecioUnitario)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("1500"), new BigDecimal("8000"));

        assertThat(stockDe(gaseosa)).isEqualByComparingTo("8");
        assertThat(stockDe(queso)).isEqualByComparingTo("4.625");
        assertThat(movimientoInventarioRepository.findOriginalesDelComprobante(
                OrigenMovimientoInventario.VENTA, guardada.getId())).hasSize(2);

        List<MovimientoCaja> movimientos = movimientosDeCaja(cajaId);
        assertThat(movimientos).hasSize(1);
        assertThat(movimientos.get(0).getTipo()).isEqualTo(TipoMovimientoCaja.VENTA);
        assertThat(movimientos.get(0).getImporte()).isEqualByComparingTo("5500");
        assertThat(guardada.getTipoComprobante()).isEqualTo(TipoComprobante.TICKET);
        assertThat(guardada.getComprobante()).startsWith("Ticket N° ");
        assertThat(movimientos.get(0).getDescripcion()).isEqualTo(guardada.getComprobante());
    }

    @Test
    @DisplayName("El precio queda guardado en el renglón aunque después cambie el precio del producto")
    void precioCongelado() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long ventaId = ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1"))).getId();

        transaccion.executeWithoutResult(status ->
                entityManager.find(Producto.class, gaseosa).setPrecioVenta(new BigDecimal("2000.00")));

        VentaDto leida = ventaService.obtener(ventaId);
        assertThat(leida.getDetalles().get(0).getPrecioUnitario()).isEqualByComparingTo("1500");
        assertThat(leida.getTotal()).isEqualByComparingTo("1500");
    }

    @Test
    @DisplayName("Una venta con otra forma de pago no genera movimiento de caja")
    void ventaConTarjetaNoMueveCaja() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);

        VentaDto guardada = ventaService.registrar(venta(FormaPago.TARJETA_DEBITO, renglon(gaseosa, "1")));

        assertThat(guardada.getCajaId()).isEqualTo(cajaId);
        assertThat(movimientosDeCaja(cajaId)).isEmpty();
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("9");
    }

    private static VentaDto ventaCombinada(List<PagoVentaDto> pagos, DetalleVentaDto... renglones) {
        VentaDto venta = venta(null, renglones);
        venta.setPagos(pagos);
        return venta;
    }

    private static PagoVentaDto pago(FormaPago formaPago, String importe) {
        return new PagoVentaDto(formaPago, new BigDecimal(importe));
    }

    @Test
    @DisplayName("Con pago combinado, a la caja entra sólo el efectivo; al anular vuelve sólo esa parte")
    void pagoCombinado() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);

        VentaDto guardada = ventaService.registrar(ventaCombinada(
                List.of(pago(FormaPago.EFECTIVO, "1000"), pago(FormaPago.TARJETA_DEBITO, "2000")),
                renglon(gaseosa, "2")));

        VentaDto leida = ventaService.obtener(guardada.getId());
        assertThat(leida.getFormaPago()).isNull();
        assertThat(leida.getEstadoVenta()).isEqualTo(EstadoVenta.PAGADA);
        assertThat(leida.esPagoCombinado()).isTrue();
        assertThat(leida.getFormaPagoDescripcion()).isEqualTo("Efectivo + "
                + FormaPago.TARJETA_DEBITO.getDescripcion());
        assertThat(leida.getPagos()).extracting(PagoVentaDto::formaPago)
                .containsExactly(FormaPago.EFECTIVO, FormaPago.TARJETA_DEBITO);

        ventaService.anular(guardada.getId(), "Error en la carga");

        List<MovimientoCaja> movimientos = movimientosDeCaja(cajaId);
        assertThat(movimientos).extracting(MovimientoCaja::getTipo)
                .containsExactly(TipoMovimientoCaja.VENTA, TipoMovimientoCaja.ANULACION_VENTA);
        assertThat(movimientos).allSatisfy(m -> assertThat(m.getImporte()).isEqualByComparingTo("1000"));
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("10");
    }

    @Test
    @DisplayName("Un pago combinado que no suma el total se rechaza y no guarda nada")
    void pagoCombinadoIncompleto() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);

        for (String resto : List.of("1999.99", "2000.01")) {
            VentaDto venta = ventaCombinada(
                    List.of(pago(FormaPago.EFECTIVO, "1000"), pago(FormaPago.TARJETA_DEBITO, resto)),
                    renglon(gaseosa, "2"));

            assertThatThrownBy(() -> ventaService.registrar(venta))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("Los pagos suman");
        }

        assertThat(stockDe(gaseosa)).isEqualByComparingTo("10");
        assertThat(movimientosDeCaja(cajaId)).isEmpty();
    }

    @Test
    @DisplayName("Una venta con una sola forma de pago guarda un pago por el total")
    void pagoUnico() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);

        VentaDto directa = ventaService.registrar(venta(FormaPago.TRANSFERENCIA, renglon(gaseosa, "2")));
        VentaDto conUnPago = ventaService.registrar(ventaCombinada(
                List.of(pago(FormaPago.TRANSFERENCIA, "3000")), renglon(gaseosa, "2")));

        for (VentaDto venta : List.of(directa, conUnPago)) {
            assertThat(venta.getFormaPago()).isEqualTo(FormaPago.TRANSFERENCIA);
            assertThat(venta.esPagoCombinado()).isFalse();
            assertThat(venta.getPagos()).singleElement()
                    .satisfies(p -> assertThat(p.importe()).isEqualByComparingTo("3000"));
        }
    }

    @Test
    @DisplayName("Una venta en cuenta corriente con cliente queda pendiente")
    void cuentaCorrienteQuedaPendiente() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteId = crearCliente(EstadoRegistro.ACTIVO);

        VentaDto dto = venta(FormaPago.CUENTA_CORRIENTE, renglon(gaseosa, "1"));
        dto.setClienteId(clienteId);

        VentaDto guardada = ventaService.registrar(dto);

        assertThat(guardada.getEstadoVenta()).isEqualTo(EstadoVenta.PENDIENTE);
        assertThat(guardada.getClienteId()).isEqualTo(clienteId);
        assertThat(guardada.getClienteNombre()).isEqualTo("Gómez, Juan");
    }

    @Test
    @DisplayName("Los productos que no manejan stock se venden sin movimiento de inventario")
    void productoSinControlDeStock() {
        abrirCaja();
        Long servicio = crearProducto("Servicio", "500.00", "0", UnidadMedida.UNIDAD, false);

        VentaDto guardada = ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(servicio, "3")));

        assertThat(guardada.getTotal()).isEqualByComparingTo("1500");
        assertThat(movimientoInventarioRepository.findOriginalesDelComprobante(
                OrigenMovimientoInventario.VENTA, guardada.getId())).isEmpty();
    }

    // ------------------------------------------------------------------
    // Rechazos: no se guarda nada
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Sin stock suficiente informa todos los faltantes juntos y no guarda venta, stock ni caja")
    void sinStockNoGuardaNada() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "1", UnidadMedida.UNIDAD, true);
        Long queso = crearProducto("Queso", "8000.00", "0.5", UnidadMedida.KILOGRAMO, true);
        Long yerba = crearProducto("Yerba", "3000.00", "10", UnidadMedida.UNIDAD, true);
        long ventasAntes = ventaRepository.count();

        assertThatThrownBy(() -> ventaService.registrar(venta(FormaPago.EFECTIVO,
                renglon(gaseosa, "2"), renglon(queso, "1"), renglon(yerba, "1"))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Gaseosa " + sufijo)
                .hasMessageContaining("Queso " + sufijo)
                .hasMessageNotContaining("Yerba " + sufijo);

        assertThat(ventaRepository.count()).isEqualTo(ventasAntes);
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("1");
        assertThat(stockDe(queso)).isEqualByComparingTo("0.5");
        assertThat(stockDe(yerba)).isEqualByComparingTo("10");
        assertThat(movimientosDeCaja(cajaId)).isEmpty();
    }

    @Test
    @DisplayName("Sin caja abierta no se puede registrar una venta")
    void sinCajaAbierta() {
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        long ventasAntes = ventaRepository.count();

        assertThatThrownBy(() -> ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1"))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("caja abierta");

        assertThat(ventaRepository.count()).isEqualTo(ventasAntes);
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("10");
    }

    // ------------------------------------------------------------------
    // Configuración del sistema
    // ------------------------------------------------------------------

    /** Cambia la fila única de configuración; {@link #restaurarConfiguracion} la deja como estaba. */
    private void configurar(String asignaciones) {
        transaccion.executeWithoutResult(status ->
                entityManager.createNativeQuery("update configuracion set " + asignaciones).executeUpdate());
    }

    @AfterEach
    void restaurarConfiguracion() {
        configurar("venta_exige_caja = true, redondeo = 'SIN_REDONDEO'");
    }

    @Test
    @DisplayName("Si la configuración no exige caja, se vende sin caja: no hay movimiento de caja y se anula sin devolver efectivo")
    void ventaSinCajaPermitida() {
        configurar("venta_exige_caja = false");
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        long movimientosAntes = movimientoCajaRepository.count();

        VentaDto guardada = ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "2")));

        assertThat(guardada.getCajaId()).isNull();
        assertThat(guardada.getTotal()).isEqualByComparingTo("3000");
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("8");
        assertThat(movimientoCajaRepository.count()).isEqualTo(movimientosAntes);

        // Lo vendido sin caja aparece en los totales del día.
        assertThat(ventaService.ventasDelDiaPropias().total()).isEqualByComparingTo("3000");
        assertThat(ventaService.ventasDelDiaPorCaja())
                .filteredOn(VentasPorCaja::sinCaja)
                .filteredOn(v -> v.usuarioNombreCompleto().equals("Ana Pérez"))
                .singleElement()
                .satisfies(v -> {
                    assertThat(v.cantidad()).isGreaterThanOrEqualTo(1L);
                    assertThat(v.total()).isGreaterThanOrEqualTo(new BigDecimal("3000"));
                });

        // Se lee y se imprime aunque no tenga caja.
        assertThat(ventaService.obtener(guardada.getId()).getCajaId()).isNull();
        assertThat(comprobanteVentaService.generarPdf(guardada.getId())).isNotEmpty();

        VentaDto anulada = ventaService.anular(guardada.getId(), "Prueba");

        assertThat(anulada.getEstadoVenta()).isEqualTo(EstadoVenta.ANULADA);
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("10");
        assertThat(movimientoCajaRepository.count()).isEqualTo(movimientosAntes);
    }

    @Test
    @DisplayName("Con caja abierta, la venta va a la caja aunque la configuración no la exija")
    void ventaConCajaSinExigirla() {
        configurar("venta_exige_caja = false");
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);

        VentaDto guardada = ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1")));

        assertThat(guardada.getCajaId()).isEqualTo(cajaId);
        assertThat(movimientosDeCaja(cajaId)).hasSize(1);
    }

    @Test
    @DisplayName("El total se redondea hacia abajo según la configuración y la diferencia se suma al descuento")
    void redondeoDelTotal() {
        configurar("redondeo = 'UN_PESO'");
        Long cajaId = abrirCaja();
        Long yerba = crearProducto("Yerba", "1234.56", "10", UnidadMedida.UNIDAD, true);

        VentaDto dto = venta(FormaPago.EFECTIVO, renglon(yerba, "1"));
        dto.setDescuento(new BigDecimal("10.00"));

        VentaDto guardada = ventaService.registrar(dto);

        // 1234,56 − 10 = 1224,56 → 1224,00; descuento 10 + 0,56
        assertThat(guardada.getSubtotal()).isEqualByComparingTo("1234.56");
        assertThat(guardada.getDescuento()).isEqualByComparingTo("10.56");
        assertThat(guardada.getTotal()).isEqualByComparingTo("1224.00");
        assertThat(movimientosDeCaja(cajaId).get(0).getImporte()).isEqualByComparingTo("1224.00");
    }

    // ------------------------------------------------------------------
    // Comprobante
    // ------------------------------------------------------------------

    private VentaDto registrarComprobante(TipoComprobante tipo, Long productoId) {
        VentaDto dto = venta(FormaPago.TARJETA_DEBITO, renglon(productoId, "1"));
        dto.setTipoComprobante(tipo);
        return ventaService.registrar(dto);
    }

    @Test
    @DisplayName("La numeración es correlativa dentro de cada tipo de comprobante e independiente entre tipos")
    void numeracionCorrelativaPorTipo() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);

        VentaDto ticket1 = registrarComprobante(TipoComprobante.TICKET, gaseosa);
        VentaDto remito1 = registrarComprobante(TipoComprobante.REMITO, gaseosa);
        VentaDto ticket2 = registrarComprobante(TipoComprobante.TICKET, gaseosa);
        VentaDto remito2 = registrarComprobante(TipoComprobante.REMITO, gaseosa);

        assertThat(ticket2.getNumeroComprobante()).isEqualTo(ticket1.getNumeroComprobante() + 1);
        assertThat(remito2.getNumeroComprobante()).isEqualTo(remito1.getNumeroComprobante() + 1);
        assertThat(remito1.getComprobante()).startsWith("Remito N° ");

        VentaDto leida = ventaService.obtener(ticket1.getId());
        assertThat(leida.getTipoComprobante()).isEqualTo(TipoComprobante.TICKET);
        assertThat(leida.getNumeroComprobante()).isEqualTo(ticket1.getNumeroComprobante());
    }

    @Test
    @DisplayName("Sin tipo de comprobante la venta se emite como ticket")
    void ticketPorDefecto() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);

        VentaDto guardada = registrarComprobante(null, gaseosa);

        assertThat(guardada.getTipoComprobante()).isEqualTo(TipoComprobante.TICKET);
        assertThat(guardada.getNumeroComprobante()).isPositive();
    }

    @Test
    @DisplayName("Una venta rechazada no consume número de comprobante")
    void ventaRechazadaNoConsumeNumero() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "1", UnidadMedida.UNIDAD, true);
        Long yerba = crearProducto("Yerba", "3000.00", "10", UnidadMedida.UNIDAD, true);

        VentaDto antes = registrarComprobante(TipoComprobante.TICKET, yerba);

        // El número se reserva antes de descontar el stock; al faltar stock se revierte todo.
        assertThatThrownBy(() -> ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "5"))))
                .isInstanceOf(BusinessException.class);

        VentaDto despues = registrarComprobante(TipoComprobante.TICKET, yerba);

        assertThat(despues.getNumeroComprobante()).isEqualTo(antes.getNumeroComprobante() + 1);
    }

    @Test
    @DisplayName("Sin facturación electrónica configurada no se pueden emitir facturas y no se guarda nada")
    void facturaRechazada() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        long ventasAntes = ventaRepository.count();

        assertThatThrownBy(() -> registrarComprobante(TipoComprobante.FACTURA_B, gaseosa))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("facturación electrónica");
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("10");

        assertThat(ventaRepository.count()).isEqualTo(ventasAntes);
    }

    @Test
    @DisplayName("Ventas simultáneas del mismo tipo obtienen números distintos y consecutivos")
    void numeracionConcurrente() throws Exception {
        abrirCaja();
        int cantidad = 6;

        // Un producto por venta: dos ventas simultáneas del mismo producto chocan en el stock
        // (bloqueo optimista), y acá sólo interesa la numeración.
        List<Long> productos = new ArrayList<>();
        for (int i = 0; i < cantidad; i++) {
            productos.add(crearProducto("Producto" + i, "100.00", "10", UnidadMedida.UNIDAD, true));
        }

        ExecutorService ejecutor = Executors.newFixedThreadPool(cantidad);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Long>> numeros = new ArrayList<>();

        try {
            for (Long producto : productos) {
                numeros.add(ejecutor.submit(() -> {
                    largada.await();
                    return registrarComprobante(TipoComprobante.TICKET, producto).getNumeroComprobante();
                }));
            }

            largada.countDown();

            List<Long> obtenidos = new ArrayList<>();
            for (Future<Long> numero : numeros) {
                obtenidos.add(numero.get(30, TimeUnit.SECONDS));
            }

            long minimo = obtenidos.stream().mapToLong(Long::longValue).min().orElseThrow();
            assertThat(obtenidos).doesNotHaveDuplicates()
                    .allSatisfy(n -> assertThat(n).isBetween(minimo, minimo + cantidad - 1));
        } finally {
            ejecutor.shutdownNow();
        }
    }

    @Test
    @DisplayName("El comprobante en PDF muestra la empresa, el número y, si la venta está anulada, ANULADA")
    void comprobantePdf() throws Exception {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        VentaDto venta = registrarComprobante(TipoComprobante.TICKET, gaseosa);

        // Sólo con VENTA_CREAR: el vendedor imprime al terminar la venta.
        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.VENTA_CREAR));

        String pagada = textoPdf(comprobanteVentaService.generarPdf(venta.getId()));

        assertThat(pagada)
                .contains(venta.getComprobante().replace("Ticket ", ""))
                .contains("TICKET")
                .contains("Gaseosa " + sufijo)
                .doesNotContain("ANULADA");

        sesionUsuario.iniciarSesion(usuario, EnumSet.allOf(PermisoCodigo.class));
        ventaService.anular(venta.getId(), "Cliente arrepentido");

        String anulada = textoPdf(comprobanteVentaService.generarPdf(venta.getId()));

        assertThat(anulada).contains("ANULADA").contains("Cliente arrepentido");

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.CAJA_VER));

        assertThatThrownBy(() -> comprobanteVentaService.generarPdf(venta.getId()))
                .isInstanceOf(AuthorizationException.class);
    }

    private static String textoPdf(byte[] pdf) throws Exception {
        try (PDDocument documento = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(documento);
        }
    }

    @Test
    @DisplayName("Datos inválidos se rechazan con ValidationException y no tocan el stock")
    void datosInvalidos() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteBaja = crearCliente(EstadoRegistro.INACTIVO);

        VentaDto dto = venta(FormaPago.EFECTIVO, renglon(gaseosa, "0"));
        dto.setClienteId(clienteBaja);

        assertThatThrownBy(() -> ventaService.registrar(dto))
                .isInstanceOfSatisfying(ValidationException.class, e ->
                        assertThat(e.getValidationResult().getErrors())
                                .extracting(err -> err.getField())
                                .containsExactlyInAnyOrder("clienteId", "detalles[0].cantidad"));

        assertThat(stockDe(gaseosa)).isEqualByComparingTo("10");
    }

    @Test
    @DisplayName("Registrar exige VENTA_CREAR y consultar exige VENTA_VER")
    void permisos() {
        EnumSet<PermisoCodigo> sinVentas = EnumSet.allOf(PermisoCodigo.class);
        sinVentas.remove(PermisoCodigo.VENTA_CREAR);
        sinVentas.remove(PermisoCodigo.VENTA_VER);
        sesionUsuario.iniciarSesion(usuario, sinVentas);

        assertThatThrownBy(() -> ventaService.registrar(venta(FormaPago.EFECTIVO)))
                .isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> ventaService.obtener(1L)).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> ventaService.listar(null, null, null)).isInstanceOf(AuthorizationException.class);
    }

    // ------------------------------------------------------------------
    // Anulación
    // ------------------------------------------------------------------

    private void cerrarCaja(Long cajaId) {
        transaccion.executeWithoutResult(status -> {
            Caja caja = entityManager.find(Caja.class, cajaId);
            caja.setEstadoCaja(EstadoCaja.CERRADA);
            caja.setFechaCierre(LocalDateTime.now());
            caja.setUsuarioCierre(caja.getUsuario());
        });
    }

    private void retirar(Long cajaId, String importe) {
        transaccion.executeWithoutResult(status -> entityManager.persist(MovimientoCaja.builder()
                .fecha(LocalDateTime.now())
                .tipo(TipoMovimientoCaja.RETIRO)
                .descripcion("Retiro")
                .importe(new BigDecimal(importe))
                .caja(entityManager.find(Caja.class, cajaId))
                .usuario(entityManager.merge(usuario))
                .build()));
    }

    private EstadoVenta estadoDe(Long ventaId) {
        return transaccion.execute(status -> entityManager.find(Venta.class, ventaId).getEstadoVenta());
    }

    @Test
    @DisplayName("Anular una venta en efectivo devuelve el stock, registra el egreso en caja y la deja anulada")
    void anularVentaEnEfectivo() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long servicio = crearProducto("Servicio", "500.00", "0", UnidadMedida.UNIDAD, false);
        Long ventaId = ventaService.registrar(venta(FormaPago.EFECTIVO,
                renglon(gaseosa, "2"), renglon(servicio, "1"))).getId();

        VentaDto anulada = ventaService.anular(ventaId, "  Error en la carga  ");

        assertThat(anulada.getEstadoVenta()).isEqualTo(EstadoVenta.ANULADA);
        assertThat(anulada.getMotivoAnulacion()).isEqualTo("Error en la carga");
        assertThat(anulada.getFechaAnulacion()).isNotNull();
        assertThat(anulada.getUsuarioAnulacionNombreCompleto()).isEqualTo("Ana Pérez");
        assertThat(anulada.getDetalles()).hasSize(2);

        assertThat(stockDe(gaseosa)).isEqualByComparingTo("10");
        assertThat(movimientoInventarioRepository.existsByOrigenAndOrigenIdAndMovimientoRevertidoIsNotNull(
                OrigenMovimientoInventario.VENTA, ventaId)).isTrue();

        List<MovimientoCaja> movimientos = movimientosDeCaja(cajaId);
        assertThat(movimientos).extracting(MovimientoCaja::getTipo)
                .containsExactly(TipoMovimientoCaja.VENTA, TipoMovimientoCaja.ANULACION_VENTA);
        assertThat(movimientos.get(1).getImporte()).isEqualByComparingTo("3500");
        assertThat(movimientos.get(1).getDescripcion()).isEqualTo("Anulación de venta " + anulada.getComprobante());

        // Sigue en el listado, marcada como anulada.
        assertThat(ventaService.listar(null, null, EstadoVenta.ANULADA)).extracting(VentaDto::getId)
                .contains(ventaId);
        VentaDto leida = ventaService.obtener(ventaId);
        assertThat(leida.getEstadoVenta()).isEqualTo(EstadoVenta.ANULADA);
        assertThat(leida.getUsuarioAnulacionNombreCompleto()).isEqualTo("Ana Pérez");
    }

    @Test
    @DisplayName("Anular una venta que no fue en efectivo devuelve el stock sin mover la caja")
    void anularVentaConTarjeta() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long ventaId = ventaService.registrar(venta(FormaPago.TARJETA_DEBITO, renglon(gaseosa, "3"))).getId();

        ventaService.anular(ventaId, "Cliente arrepentido");

        assertThat(stockDe(gaseosa)).isEqualByComparingTo("10");
        assertThat(movimientosDeCaja(cajaId)).isEmpty();
        assertThat(estadoDe(ventaId)).isEqualTo(EstadoVenta.ANULADA);
    }

    @Test
    @DisplayName("Se puede anular una venta pendiente en cuenta corriente")
    void anularVentaPendiente() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        VentaDto cc = venta(FormaPago.CUENTA_CORRIENTE, renglon(gaseosa, "1"));
        cc.setClienteId(crearCliente(EstadoRegistro.ACTIVO));
        Long ventaId = ventaService.registrar(cc).getId();

        ventaService.anular(ventaId, "Venta duplicada");

        assertThat(estadoDe(ventaId)).isEqualTo(EstadoVenta.ANULADA);
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("10");
    }

    // ------------------------------------------------------------------
    // Cuenta corriente (COM59)
    // ------------------------------------------------------------------

    private VentaDto ventaEnCuentaCorriente(Long clienteId, Long productoId, String cantidad) {
        VentaDto dto = venta(FormaPago.CUENTA_CORRIENTE, renglon(productoId, cantidad));
        dto.setClienteId(clienteId);
        return ventaService.registrar(dto);
    }

    private void pagar(Long clienteId, String importe) {
        cuentaCorrienteService.registrarPago(PagoCuentaCorrienteDto.builder()
                .clienteId(clienteId).importe(new BigDecimal(importe)).formaPago(FormaPago.TRANSFERENCIA).build());
    }

    @Test
    @DisplayName("Una venta en cuenta corriente suma su total a la deuda del cliente y no mueve caja")
    void cuentaCorrienteSumaDeuda() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteId = crearCliente(EstadoRegistro.ACTIVO);

        VentaDto guardada = ventaEnCuentaCorriente(clienteId, gaseosa, "2");

        assertThat(guardada.getEstadoVenta()).isEqualTo(EstadoVenta.PENDIENTE);
        assertThat(guardada.getCajaId()).isEqualTo(cajaId);
        assertThat(guardada.getDetalles()).hasSize(1);
        assertThat(movimientosDeCaja(cajaId)).isEmpty();
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("8");

        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("3000.00");
        List<MovimientoCuentaCorrienteDto> historial = cuentaCorrienteService.historial(clienteId);
        assertThat(historial).singleElement().satisfies(m -> {
            assertThat(m.getTipo()).isEqualTo(TipoMovimientoCuentaCorriente.VENTA);
            assertThat(m.getImporte()).isEqualByComparingTo("3000.00");
            assertThat(m.getVentaId()).isEqualTo(guardada.getId());
            assertThat(m.getDescripcion()).isEqualTo(guardada.getComprobante());
            assertThat(m.getUsuarioId()).isEqualTo(usuario.getId());
        });
    }

    @Test
    @DisplayName("En cuenta corriente sin cliente no se registra nada")
    void cuentaCorrienteSinCliente() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        long ventasAntes = ventaRepository.count();

        assertThatThrownBy(() -> ventaService.registrar(venta(FormaPago.CUENTA_CORRIENTE, renglon(gaseosa, "1"))))
                .isInstanceOfSatisfying(ValidationException.class, e ->
                        assertThat(e.getValidationResult().getErrors())
                                .extracting(err -> err.getField())
                                .containsExactly("clienteId"));

        assertThat(ventaRepository.count()).isEqualTo(ventasAntes);
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("10");
    }

    @Test
    @DisplayName("El saldo a favor del cliente cubre la venta en cuenta corriente: queda pagada, o pendiente si no alcanza")
    void saldoAFavorCubreLaVenta() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteId = crearCliente(EstadoRegistro.ACTIVO);
        pagar(clienteId, "2000.00");

        VentaDto cubierta = ventaEnCuentaCorriente(clienteId, gaseosa, "1");
        VentaDto parcial = ventaEnCuentaCorriente(clienteId, gaseosa, "1");

        assertThat(cubierta.getEstadoVenta()).isEqualTo(EstadoVenta.PAGADA);
        assertThat(estadoDe(cubierta.getId())).isEqualTo(EstadoVenta.PAGADA);
        assertThat(parcial.getEstadoVenta()).isEqualTo(EstadoVenta.PENDIENTE);
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("1000.00");
    }

    @Test
    @DisplayName("Una venta en cuenta corriente de total cero queda pagada y no suma deuda")
    void cuentaCorrienteTotalCero() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteId = crearCliente(EstadoRegistro.ACTIVO);
        VentaDto dto = venta(FormaPago.CUENTA_CORRIENTE, renglon(gaseosa, "1"));
        dto.setClienteId(clienteId);
        dto.setDescuento(new BigDecimal("1500.00"));

        VentaDto guardada = ventaService.registrar(dto);

        assertThat(guardada.getEstadoVenta()).isEqualTo(EstadoVenta.PAGADA);
        assertThat(cuentaCorrienteService.historial(clienteId)).isEmpty();

        ventaService.anular(guardada.getId(), "Error de carga");

        assertThat(cuentaCorrienteService.historial(clienteId)).isEmpty();
    }

    // ------------------------------------------------------------------
    // Límite de crédito (COM61)
    // ------------------------------------------------------------------

    private Long clienteConLimite(String limite) {
        Long clienteId = crearCliente(EstadoRegistro.ACTIVO);
        transaccion.executeWithoutResult(status -> entityManager.find(Cliente.class, clienteId)
                .setLimiteCredito(limite == null ? null : new BigDecimal(limite)));
        return clienteId;
    }

    private VentaDto pedidoEnCuentaCorriente(Long clienteId, Long productoId, String cantidad) {
        VentaDto dto = venta(FormaPago.CUENTA_CORRIENTE, renglon(productoId, cantidad));
        dto.setClienteId(clienteId);
        return dto;
    }

    /** Un usuario que entra con "clave", con los permisos indicados en su rol. */
    private Usuario encargado(String login, PermisoCodigo... permisos) {
        return transaccion.execute(status -> {
            Rol rol = Rol.builder().nombre("ROL-" + login).build();
            for (PermisoCodigo codigo : permisos) {
                Permiso permiso = entityManager
                        .createQuery("select p from Permiso p where p.codigo = :codigo", Permiso.class)
                        .setParameter("codigo", codigo).getResultStream().findFirst()
                        .orElseGet(() -> {
                            Permiso nuevo = Permiso.builder().codigo(codigo).descripcion(codigo.name()).build();
                            entityManager.persist(nuevo);
                            return nuevo;
                        });
                rol.getPermisos().add(permiso);
            }
            Usuario u = Usuario.builder()
                    .usuario(login).password(new BCryptPasswordService().encode("clave"))
                    .nombre("Eva").apellido("Encargada").estadoUsuario(EstadoUsuario.ACTIVO)
                    .empresa(entityManager.merge(usuario).getEmpresa()).rol(rol)
                    .tipoDocumento(TipoDocumento.DNI).documento("9" + SECUENCIA.incrementAndGet())
                    .build();
            entityManager.persist(rol);
            entityManager.persist(u);
            return u;
        });
    }

    private Long autorizadorCreditoDe(Long ventaId) {
        return transaccion.execute(status -> {
            Usuario autorizo = entityManager.find(Venta.class, ventaId).getUsuarioAutorizacionCredito();
            return autorizo == null ? null : autorizo.getId();
        });
    }

    @Test
    @DisplayName("Un cliente sin límite de crédito compra en cuenta corriente sin tope")
    void sinLimiteSinTope() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "150000.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteId = clienteConLimite(null);

        VentaDto guardada = ventaService.registrar(pedidoEnCuentaCorriente(clienteId, gaseosa, "5"));

        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("750000.00");
        assertThat(autorizadorCreditoDe(guardada.getId())).isNull();
    }

    @Test
    @DisplayName("Dentro del límite se vende sin autorización; justo en el límite también")
    void dentroDelLimite() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteId = clienteConLimite("3000.00");

        ventaService.registrar(pedidoEnCuentaCorriente(clienteId, gaseosa, "1"));
        VentaDto justa = ventaService.registrar(pedidoEnCuentaCorriente(clienteId, gaseosa, "1"));

        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("3000.00");
        assertThat(autorizadorCreditoDe(justa.getId())).isNull();
    }

    @Test
    @DisplayName("Sin autorización, la venta que supera el límite se rechaza con los importes y no registra nada")
    void superaElLimiteSeRechaza() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteId = clienteConLimite("2000.00");
        ventaService.registrar(pedidoEnCuentaCorriente(clienteId, gaseosa, "1"));
        long ventasAntes = ventaRepository.count();

        assertThatThrownBy(() -> ventaService.registrar(pedidoEnCuentaCorriente(clienteId, gaseosa, "1")))
                .isInstanceOfSatisfying(LimiteCreditoExcedidoException.class, e -> {
                    assertThat(e.getLimite()).isEqualByComparingTo("2000.00");
                    assertThat(e.getSaldo()).isEqualByComparingTo("1500.00");
                    assertThat(e.getImporte()).isEqualByComparingTo("1500.00");
                    assertThat(e.getDisponible()).isEqualByComparingTo("500.00");
                    assertThat(e.getExceso()).isEqualByComparingTo("1000.00");
                    assertThat(e.getCliente()).isEqualTo("Gómez, Juan");
                });

        assertThat(ventaRepository.count()).isEqualTo(ventasAntes);
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("9");
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("1500.00");
        assertThat(movimientosDeCaja(cajaId)).isEmpty();
    }

    @Test
    @DisplayName("Con límite cero no se puede vender en cuenta corriente sin autorización; en efectivo sí")
    void limiteCeroSinCredito() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteId = clienteConLimite("0");

        assertThatThrownBy(() -> ventaService.registrar(pedidoEnCuentaCorriente(clienteId, gaseosa, "1")))
                .isInstanceOf(LimiteCreditoExcedidoException.class)
                .hasMessageContaining("no tiene crédito");

        VentaDto efectivo = venta(FormaPago.EFECTIVO, renglon(gaseosa, "1"));
        efectivo.setClienteId(clienteId);
        assertThat(ventaService.registrar(efectivo).getEstadoVenta()).isEqualTo(EstadoVenta.PAGADA);
    }

    @Test
    @DisplayName("El saldo a favor amplía lo que puede comprar: el límite se compara con el saldo más la venta")
    void saldoAFavorAmpliaElDisponible() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteId = clienteConLimite("1000.00");
        pagar(clienteId, "500.00");

        VentaDto guardada = ventaService.registrar(pedidoEnCuentaCorriente(clienteId, gaseosa, "1"));

        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("1000.00");
        assertThat(autorizadorCreditoDe(guardada.getId())).isNull();
    }

    @Test
    @DisplayName("El usuario de la sesión con permiso autoriza superar el límite y queda guardado en la venta")
    void autorizaLaSesion() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteId = clienteConLimite("1000.00");

        VentaDto guardada = ventaService.registrar(pedidoEnCuentaCorriente(clienteId, gaseosa, "1"),
                AutorizacionCredito.deLaSesion());

        assertThat(guardada.getEstadoVenta()).isEqualTo(EstadoVenta.PENDIENTE);
        assertThat(guardada.getUsuarioAutorizacionCreditoNombreCompleto()).isEqualTo("Ana Pérez");
        assertThat(autorizadorCreditoDe(guardada.getId())).isEqualTo(usuario.getId());
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("1500.00");
    }

    @Test
    @DisplayName("Sin el permiso, el de la sesión no puede autorizar; un encargado con permiso sí, sin cambiar la sesión")
    void autorizaUnEncargado() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteId = clienteConLimite("1000.00");
        Usuario eva = encargado("eva" + sufijo, PermisoCodigo.CUENTA_CORRIENTE_AUTORIZAR_LIMITE);
        Usuario cajero = encargado("cajero" + sufijo, PermisoCodigo.VENTA_CREAR);
        EnumSet<PermisoCodigo> sinAutorizar = EnumSet.allOf(PermisoCodigo.class);
        sinAutorizar.remove(PermisoCodigo.CUENTA_CORRIENTE_AUTORIZAR_LIMITE);
        sesionUsuario.iniciarSesion(usuario, sinAutorizar);

        assertThatThrownBy(() -> ventaService.registrar(pedidoEnCuentaCorriente(clienteId, gaseosa, "1"),
                AutorizacionCredito.deLaSesion()))
                .isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> ventaService.registrar(pedidoEnCuentaCorriente(clienteId, gaseosa, "1"),
                AutorizacionCredito.deEncargado(cajero.getUsuario(), "clave")))
                .isInstanceOf(AuthorizationException.class)
                .hasMessageContaining(cajero.getUsuario());
        assertThatThrownBy(() -> ventaService.registrar(pedidoEnCuentaCorriente(clienteId, gaseosa, "1"),
                AutorizacionCredito.deEncargado(eva.getUsuario(), "mal")))
                .isInstanceOf(AuthenticationException.class);
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("0");

        VentaDto guardada = ventaService.registrar(pedidoEnCuentaCorriente(clienteId, gaseosa, "1"),
                AutorizacionCredito.deEncargado(" " + eva.getUsuario() + " ", "clave"));

        assertThat(autorizadorCreditoDe(guardada.getId())).isEqualTo(eva.getId());
        assertThat(guardada.getUsuarioId()).isEqualTo(usuario.getId());
        assertThat(sesionUsuario.getUsuario().getId()).isEqualTo(usuario.getId());
    }

    @Test
    @DisplayName("Si no hace falta, la autorización se ignora y no queda nadie como autorizante")
    void autorizacionInnecesariaSeIgnora() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteId = clienteConLimite("5000.00");

        VentaDto guardada = ventaService.registrar(pedidoEnCuentaCorriente(clienteId, gaseosa, "1"),
                AutorizacionCredito.deEncargado("nadie", "x"));

        assertThat(autorizadorCreditoDe(guardada.getId())).isNull();
    }

    @Test
    @DisplayName("Dos ventas simultáneas no pasan juntas el límite: el cliente se bloquea y la segunda ve la primera")
    void ventasSimultaneasNoPasanElLimite() throws Exception {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteId = clienteConLimite("2000.00");
        EnumSet<PermisoCodigo> permisos = EnumSet.allOf(PermisoCodigo.class);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch largada = new CountDownLatch(1);

        try {
            List<Future<Boolean>> resultados = new ArrayList<>();

            for (int i = 0; i < 2; i++) {
                resultados.add(executor.submit(() -> {
                    sesionUsuario.iniciarSesion(usuario, permisos);
                    largada.await();
                    try {
                        ventaService.registrar(pedidoEnCuentaCorriente(clienteId, gaseosa, "1"));
                        return true;
                    } catch (LimiteCreditoExcedidoException e) {
                        return false;
                    }
                }));
            }

            largada.countDown();

            int registradas = 0;
            for (Future<Boolean> resultado : resultados) {
                if (resultado.get(30, TimeUnit.SECONDS)) {
                    registradas++;
                }
            }

            assertThat(registradas).isEqualTo(1);
            assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("1500.00");
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("Anular una venta en cuenta corriente pendiente descuenta su deuda con un movimiento de anulación")
    void anularCuentaCorrienteRevierteDeuda() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteId = crearCliente(EstadoRegistro.ACTIVO);
        VentaDto venta = ventaEnCuentaCorriente(clienteId, gaseosa, "1");

        VentaDto anulada = ventaService.anular(venta.getId(), "Venta duplicada");

        assertThat(anulada.getEstadoVenta()).isEqualTo(EstadoVenta.ANULADA);
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("10");
        assertThat(movimientosDeCaja(cajaId)).isEmpty();
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("0");

        List<MovimientoCuentaCorrienteDto> historial = cuentaCorrienteService.historial(clienteId);
        assertThat(historial).extracting(MovimientoCuentaCorrienteDto::getTipo)
                .containsExactly(TipoMovimientoCuentaCorriente.VENTA, TipoMovimientoCuentaCorriente.ANULACION_VENTA);
        assertThat(historial.get(0).isAnulado()).isTrue();
        assertThat(historial.get(1).getMovimientoAnuladoId()).isEqualTo(historial.get(0).getId());
        assertThat(historial.get(1).getImporte()).isEqualByComparingTo("-1500.00");
        assertThat(historial.get(1).getDescripcion())
                .isEqualTo("Anulación de venta " + venta.getComprobante() + ": Venta duplicada");
        assertThat(historial.get(1).getVentaEstado()).isEqualTo(EstadoVenta.ANULADA);
    }

    @Test
    @DisplayName("Lo ya pagado de una venta anulada queda como saldo a favor y cubre la próxima venta")
    void anularConPagoParcialDejaSaldoAFavor() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteId = crearCliente(EstadoRegistro.ACTIVO);
        VentaDto venta = ventaEnCuentaCorriente(clienteId, gaseosa, "1");
        pagar(clienteId, "1000.00");
        assertThat(estadoDe(venta.getId())).isEqualTo(EstadoVenta.PENDIENTE);

        ventaService.anular(venta.getId(), "Devolución");

        assertThat(estadoDe(venta.getId())).isEqualTo(EstadoVenta.ANULADA);
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("-1000.00");

        Long caramelo = crearProducto("Caramelo", "800.00", "10", UnidadMedida.UNIDAD, true);
        VentaDto siguiente = ventaEnCuentaCorriente(clienteId, caramelo, "1");

        assertThat(siguiente.getEstadoVenta()).isEqualTo(EstadoVenta.PAGADA);
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("-200.00");
    }

    @Test
    @DisplayName("Anular una venta ya pagada libera lo pagado para la siguiente deuda")
    void anularVentaPagadaCubreLaSiguiente() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteId = crearCliente(EstadoRegistro.ACTIVO);
        VentaDto primera = ventaEnCuentaCorriente(clienteId, gaseosa, "1");
        VentaDto segunda = ventaEnCuentaCorriente(clienteId, gaseosa, "1");
        pagar(clienteId, "1500.00");
        assertThat(estadoDe(primera.getId())).isEqualTo(EstadoVenta.PAGADA);
        assertThat(estadoDe(segunda.getId())).isEqualTo(EstadoVenta.PENDIENTE);

        VentaDto anulada = ventaService.anular(primera.getId(), "Devolución");

        assertThat(anulada.getEstadoVenta()).isEqualTo(EstadoVenta.ANULADA);
        assertThat(estadoDe(primera.getId())).isEqualTo(EstadoVenta.ANULADA);
        assertThat(estadoDe(segunda.getId())).isEqualTo(EstadoVenta.PAGADA);
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Una venta en cuenta corriente anulada no se puede volver a anular ni deja dos anulaciones")
    void anularCuentaCorrienteDosVeces() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteId = crearCliente(EstadoRegistro.ACTIVO);
        Long ventaId = ventaEnCuentaCorriente(clienteId, gaseosa, "1").getId();
        ventaService.anular(ventaId, "Venta duplicada");

        assertThatThrownBy(() -> ventaService.anular(ventaId, "Otra vez"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("ya está anulada");

        assertThat(cuentaCorrienteService.historial(clienteId)).hasSize(2);
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Anular una venta en cuenta corriente mientras se registra un pago del mismo cliente: van de a una")
    void anulacionYPagoSimultaneos() throws Exception {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteId = crearCliente(EstadoRegistro.ACTIVO);
        Long primera = ventaEnCuentaCorriente(clienteId, gaseosa, "1").getId();
        Long segunda = ventaEnCuentaCorriente(clienteId, gaseosa, "1").getId();

        ExecutorService ejecutor = Executors.newFixedThreadPool(2);
        CountDownLatch largada = new CountDownLatch(1);

        try {
            Future<?> anulacion = ejecutor.submit(() -> {
                largada.await();
                return ventaService.anular(primera, "Devolución");
            });
            Future<?> pago = ejecutor.submit(() -> {
                largada.await();
                pagar(clienteId, "1500.00");
                return null;
            });

            largada.countDown();
            anulacion.get(30, TimeUnit.SECONDS);
            pago.get(30, TimeUnit.SECONDS);
        } finally {
            ejecutor.shutdownNow();
        }

        // Sea cual sea el orden, el pago termina cubriendo la única venta vigente.
        assertThat(estadoDe(primera)).isEqualTo(EstadoVenta.ANULADA);
        assertThat(estadoDe(segunda)).isEqualTo(EstadoVenta.PAGADA);
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("No se puede anular dos veces la misma venta")
    void anularDosVeces() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long ventaId = ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1"))).getId();
        ventaService.anular(ventaId, "Error");

        assertThatThrownBy(() -> ventaService.anular(ventaId, "Otra vez"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("ya está anulada");

        assertThat(stockDe(gaseosa)).isEqualByComparingTo("10");
        assertThat(movimientosDeCaja(cajaId)).hasSize(2);
    }

    @Test
    @DisplayName("Anular exige un motivo")
    void anularSinMotivo() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long ventaId = ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1"))).getId();

        assertThatThrownBy(() -> ventaService.anular(ventaId, "   "))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("motivo");
        assertThatThrownBy(() -> ventaService.anular(ventaId, "x".repeat(256)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("255");

        assertThat(estadoDe(ventaId)).isEqualTo(EstadoVenta.PAGADA);
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("9");
    }

    @Test
    @DisplayName("Anular exige VENTA_ANULAR")
    void anularSinPermiso() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long ventaId = ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1"))).getId();

        EnumSet<PermisoCodigo> sinAnular = EnumSet.allOf(PermisoCodigo.class);
        sinAnular.remove(PermisoCodigo.VENTA_ANULAR);
        sesionUsuario.iniciarSesion(usuario, sinAnular);

        assertThatThrownBy(() -> ventaService.anular(ventaId, "Error"))
                .isInstanceOf(AuthorizationException.class);
        assertThat(estadoDe(ventaId)).isEqualTo(EstadoVenta.PAGADA);
    }

    @Test
    @DisplayName("Si la caja de la venta ya se cerró, el egreso va a la caja abierta del usuario")
    void anularConCajaDeLaVentaCerrada() {
        Long cajaVenta = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "800.00", "10", UnidadMedida.UNIDAD, true);
        Long ventaId = ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1"))).getId();
        cerrarCaja(cajaVenta);
        Long cajaNueva = abrirCaja();

        ventaService.anular(ventaId, "Devolución");

        assertThat(movimientosDeCaja(cajaVenta)).extracting(MovimientoCaja::getTipo)
                .containsExactly(TipoMovimientoCaja.VENTA);
        assertThat(movimientosDeCaja(cajaNueva)).extracting(MovimientoCaja::getTipo)
                .containsExactly(TipoMovimientoCaja.ANULACION_VENTA);
    }

    @Test
    @DisplayName("Una venta en efectivo sin caja abierta donde devolver el dinero no se anula y no toca el stock")
    void anularEnEfectivoSinCajaAbierta() {
        Long cajaVenta = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long ventaId = ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1"))).getId();
        cerrarCaja(cajaVenta);

        assertThatThrownBy(() -> ventaService.anular(ventaId, "Devolución"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Abra una caja");

        assertThat(estadoDe(ventaId)).isEqualTo(EstadoVenta.PAGADA);
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("9");
        assertThat(movimientoInventarioRepository.existsByOrigenAndOrigenIdAndMovimientoRevertidoIsNotNull(
                OrigenMovimientoInventario.VENTA, ventaId)).isFalse();
    }

    @Test
    @DisplayName("Si el efectivo de la caja no alcanza para devolver la venta, no se anula nada")
    void anularSinEfectivoSuficiente() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long ventaId = ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1"))).getId();
        retirar(cajaId, "2000.00"); // 1000 + 1500 − 2000 = 500

        assertThatThrownBy(() -> ventaService.anular(ventaId, "Devolución"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("efectivo suficiente");

        assertThat(estadoDe(ventaId)).isEqualTo(EstadoVenta.PAGADA);
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("9");
        assertThat(movimientosDeCaja(cajaId)).hasSize(2);
    }

    // ------------------------------------------------------------------
    // Consultas
    // ------------------------------------------------------------------

    @Test
    @DisplayName("listar() devuelve las ventas del período de la más reciente a la más antigua")
    void listar() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long primera = ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1"))).getId();
        Long segunda = ventaService.registrar(venta(FormaPago.TRANSFERENCIA, renglon(gaseosa, "2"))).getId();

        List<VentaDto> hoy = ventaService.listar(LocalDate.now(), LocalDate.now(), null);

        assertThat(hoy).extracting(VentaDto::getId).containsSubsequence(segunda, primera);
        assertThat(ventaService.listar(LocalDate.now().plusDays(1), null, null)).isEmpty();
        assertThatThrownBy(() -> ventaService.listar(LocalDate.now(), LocalDate.now().minusDays(1), null))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("listar() no incluye en un día la venta registrada a las 00:00 del día siguiente")
    void listarMedianoche() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long ventaId = ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1"))).getId();

        // Un día propio del test, para no ver ventas de otros tests.
        LocalDate dia = LocalDate.of(1999, 1, 1);
        transaccion.executeWithoutResult(status ->
                entityManager.find(Venta.class, ventaId).setFecha(dia.plusDays(1).atStartOfDay()));

        assertThat(ventaService.listar(dia, dia, null)).extracting(VentaDto::getId).doesNotContain(ventaId);
        assertThat(ventaService.listar(dia.plusDays(1), dia.plusDays(1), null))
                .extracting(VentaDto::getId).containsExactly(ventaId);
    }

    @Test
    @DisplayName("listar() filtra por estado")
    void listarPorEstado() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteId = crearCliente(EstadoRegistro.ACTIVO);
        Long pagada = ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1"))).getId();
        VentaDto cc = venta(FormaPago.CUENTA_CORRIENTE, renglon(gaseosa, "1"));
        cc.setClienteId(clienteId);
        Long pendiente = ventaService.registrar(cc).getId();

        assertThat(ventaService.listar(null, null, EstadoVenta.PENDIENTE)).extracting(VentaDto::getId)
                .contains(pendiente).doesNotContain(pagada);
        assertThat(ventaService.listar(null, null, EstadoVenta.PAGADA)).extracting(VentaDto::getId)
                .contains(pagada).doesNotContain(pendiente);
    }

    /** Registra hoy dos ventas válidas (1500 y 3000) y una anulada (4500) en una caja nueva. */
    private Long cajaConVentasDeHoy() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1")));
        ventaService.registrar(venta(FormaPago.TRANSFERENCIA, renglon(gaseosa, "2")));
        Long anulada = ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "3"))).getId();
        ventaService.anular(anulada, "Error en la carga");
        return cajaId;
    }

    @Test
    @DisplayName("ventasDelDiaPorCaja() totaliza las ventas de hoy de cada caja, sin las anuladas")
    void ventasDelDiaPorCaja() {
        Long cajaId = cajaConVentasDeHoy();

        // La base es compartida con otros tests: puede haber cajas de otros usuarios.
        List<VentasPorCaja> cajas = ventaService.ventasDelDiaPorCaja();
        VentasPorCaja caja = cajas.stream().filter(c -> c.cajaId().equals(cajaId)).findFirst().orElseThrow();

        assertThat(caja.usuarioNombreCompleto()).isEqualTo("Ana Pérez");
        assertThat(caja.estadoCaja()).isEqualTo(EstadoCaja.ABIERTA);
        assertThat(caja.cantidad()).isEqualTo(2);
        assertThat(caja.total()).isEqualByComparingTo("4500");

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.VENTA_CREAR));
        assertThatThrownBy(() -> ventaService.ventasDelDiaPorCaja()).isInstanceOf(AuthorizationException.class);
    }

    @Test
    @DisplayName("ventasDelDiaPorCaja() incluye las cajas abiertas aunque hoy no hayan vendido")
    void ventasDelDiaPorCajaIncluyeAbiertasSinVentas() {
        Long cajaId = abrirCaja();

        VentasPorCaja caja = ventaService.ventasDelDiaPorCaja().stream()
                .filter(c -> c.cajaId().equals(cajaId)).findFirst().orElseThrow();

        assertThat(caja.usuarioNombreCompleto()).isEqualTo("Ana Pérez");
        assertThat(caja.estadoCaja()).isEqualTo(EstadoCaja.ABIERTA);
        assertThat(caja.cantidad()).isZero();
        assertThat(caja.total()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("ventasDelDiaPropias() suma sólo lo vendido hoy en las cajas del usuario")
    void ventasDelDiaPropias() {
        cajaConVentasDeHoy();

        // Otro usuario con ventas hoy: no tiene que sumar.
        Usuario otro = transaccion.execute(status -> {
            Usuario u = Usuario.builder()
                    .usuario("otro" + sufijo).password("x").nombre("Luis").apellido("Díaz")
                    .empresa(entityManager.merge(usuario).getEmpresa()).rol(entityManager.merge(usuario).getRol())
                    .tipoDocumento(TipoDocumento.DNI).documento("9" + sufijo)
                    .build();
            entityManager.persist(u);
            return u;
        });
        Usuario ana = usuario;
        usuario = otro;
        sesionUsuario.iniciarSesion(otro, EnumSet.allOf(PermisoCodigo.class));
        abrirCaja();
        Long queso = crearProducto("Queso", "8000.00", "5", UnidadMedida.UNIDAD, true);
        ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(queso, "1")));

        sesionUsuario.iniciarSesion(ana, EnumSet.of(PermisoCodigo.VENTA_CREAR));
        ResumenVentas propias = ventaService.ventasDelDiaPropias();

        assertThat(propias.cantidad()).isEqualTo(2);
        assertThat(propias.total()).isEqualByComparingTo("4500");

        sesionUsuario.iniciarSesion(ana, EnumSet.of(PermisoCodigo.VENTA_VER));
        assertThatThrownBy(() -> ventaService.ventasDelDiaPropias()).isInstanceOf(AuthorizationException.class);
    }

    // ------------------------------------------------------------------
    // Control del efectivo en caja
    // ------------------------------------------------------------------

    /**
     * Configura el control del efectivo en la empresa que usa el sistema (la
     * primera); {@link #quitarControlEfectivo} lo deja sin control.
     */
    private void controlEfectivo(String montoMaximo, Integer clientesAntesDeBloqueo) {
        transaccion.executeWithoutResult(status -> entityManager.createNativeQuery(
                        "update empresas set monto_maximo_caja = " + montoMaximo
                                + ", clientes_antes_de_bloqueo = " + clientesAntesDeBloqueo
                                + " where id = (select min(id) from empresas)")
                .executeUpdate());
    }

    @AfterEach
    void quitarControlEfectivo() {
        controlEfectivo(null, null);
    }

    @Test
    @DisplayName("Sin monto máximo no hay control del efectivo: se vende como siempre")
    void sinControlDeEfectivo() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "50000.00", "10", UnidadMedida.UNIDAD, true);

        ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1")));
        ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1")));

        assertThat(ventaService.estadoEfectivoCaja()).isEmpty();
    }

    @Test
    @DisplayName("Al alcanzar el monto se avisa; superados los clientes permitidos se bloquea y un retiro desbloquea")
    void avisoBloqueoYDesbloqueo() {
        controlEfectivo("2000", 1);
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);

        // Saldo 1000: todavía no alcanza el monto.
        assertThat(ventaService.estadoEfectivoCaja()).hasValueSatisfying(estado -> {
            assertThat(estado.montoAlcanzado()).isFalse();
            assertThat(estado.bloqueada()).isFalse();
        });

        // 1000 + 1500 = 2500: alcanza el monto con esta venta, que no cuenta para el bloqueo.
        ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1")));

        assertThat(ventaService.estadoEfectivoCaja()).hasValueSatisfying(estado -> {
            assertThat(estado.montoAlcanzado()).isTrue();
            assertThat(estado.saldo()).isEqualByComparingTo("2500");
            assertThat(estado.clientesRestantes()).isEqualTo(1);
            assertThat(estado.bloqueada()).isFalse();
            assertThat(estado.mensaje()).contains("1 cliente más");
        });

        // Las ventas que no son en efectivo también cuentan.
        ventaService.registrar(venta(FormaPago.TARJETA_DEBITO, renglon(gaseosa, "1")));

        assertThat(ventaService.estadoEfectivoCaja()).hasValueSatisfying(estado -> {
            assertThat(estado.clientesRestantes()).isZero();
            assertThat(estado.bloqueada()).isTrue();
        });

        long ventasAntes = ventaRepository.count();

        assertThatThrownBy(() -> ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1"))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("bloqueada");

        assertThat(ventaRepository.count()).isEqualTo(ventasAntes);
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("8");

        // Un retiro que baja el saldo del monto (2500 − 600 = 1900) desbloquea la caja.
        retirar(cajaId, "600");

        assertThat(ventaService.estadoEfectivoCaja()).hasValueSatisfying(estado -> {
            assertThat(estado.montoAlcanzado()).isFalse();
            assertThat(estado.bloqueada()).isFalse();
        });

        // Si vuelve a alcanzar el monto, la cuenta de clientes empieza de nuevo.
        ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1")));

        assertThat(ventaService.estadoEfectivoCaja()).hasValueSatisfying(estado -> {
            assertThat(estado.montoAlcanzado()).isTrue();
            assertThat(estado.clientesRestantes()).isEqualTo(1);
        });
    }

    @Test
    @DisplayName("Con cero clientes la caja se bloquea apenas alcanza el monto")
    void bloqueoInmediato() {
        controlEfectivo("2000", 0);
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);

        ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1")));

        assertThat(ventaService.estadoEfectivoCaja()).hasValueSatisfying(estado ->
                assertThat(estado.bloqueada()).isTrue());
        assertThatThrownBy(() -> ventaService.registrar(venta(FormaPago.TARJETA_DEBITO, renglon(gaseosa, "1"))))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("Sin cantidad de clientes se avisa pero nunca se bloquea")
    void avisoSinBloqueo() {
        controlEfectivo("2000", null);
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);

        for (int i = 0; i < 4; i++) {
            ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1")));
        }

        assertThat(ventaService.estadoEfectivoCaja()).hasValueSatisfying(estado -> {
            assertThat(estado.montoAlcanzado()).isTrue();
            assertThat(estado.bloqueada()).isFalse();
            assertThat(estado.clientesRestantes()).isNull();
            assertThat(estado.mensaje()).contains("Debe retirar dinero");
        });
    }

    @Test
    @DisplayName("Las ventas anuladas no cuentan como clientes atendidos")
    void anuladasNoCuentan() {
        controlEfectivo("2000", 1);
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);

        ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "1")));
        Long conTarjeta = ventaService.registrar(venta(FormaPago.TARJETA_DEBITO, renglon(gaseosa, "1"))).getId();

        assertThat(ventaService.estadoEfectivoCaja()).hasValueSatisfying(estado ->
                assertThat(estado.bloqueada()).isTrue());

        ventaService.anular(conTarjeta, "Error en la carga");

        assertThat(ventaService.estadoEfectivoCaja()).hasValueSatisfying(estado -> {
            assertThat(estado.bloqueada()).isFalse();
            assertThat(estado.clientesRestantes()).isEqualTo(1);
        });
    }

    // ------------------------------------------------------------------
    // Consultas del punto de venta
    // ------------------------------------------------------------------

    @Test
    @DisplayName("tieneCajaAbierta() indica si el usuario puede vender")
    void tieneCajaAbierta() {
        assertThat(ventaService.tieneCajaAbierta()).isFalse();

        abrirCaja();

        assertThat(ventaService.tieneCajaAbierta()).isTrue();
    }

    @Test
    @DisplayName("buscarProductoPorCodigo() encuentra por código de barras o código interno, sólo activos")
    void buscarPorCodigo() {
        Long id = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        transaccion.executeWithoutResult(status ->
                entityManager.find(Producto.class, id).setCodigoBarras("779" + sufijo));

        assertThat(ventaService.buscarProductoPorCodigo("779" + sufijo)).map(ProductoDto::getId).hasValue(id);
        assertThat(ventaService.buscarProductoPorCodigo(("gaseosa" + sufijo).toUpperCase()))
                .map(ProductoDto::getId).hasValue(id);
        assertThat(ventaService.buscarProductoPorCodigo("no-existe")).isEmpty();

        transaccion.executeWithoutResult(status ->
                entityManager.find(Producto.class, id).setEstadoRegistro(EstadoRegistro.INACTIVO));

        assertThat(ventaService.buscarProductoPorCodigo("779" + sufijo)).isEmpty();
        assertThat(ventaService.buscarProductos("Gaseosa " + sufijo)).isEmpty();
    }

    @Test
    @DisplayName("sugerirProductos() trae primero los que empiezan con el texto, hasta el máximo, sólo activos")
    void sugerirProductos() {
        String palabra = "Zeta" + sufijo;
        Long empieza = crearProducto(palabra, "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long contiene = crearProducto("Agua " + palabra, "900.00", "10", UnidadMedida.UNIDAD, true);
        Long otro = crearProducto("Bebida " + palabra, "900.00", "10", UnidadMedida.UNIDAD, true);

        // "Agua..." va antes por orden alfabético, pero "Zeta..." empieza con lo escrito.
        assertThat(ventaService.sugerirProductos(palabra.toLowerCase(), 10)).extracting(ProductoDto::getId)
                .containsExactly(empieza, contiene, otro);
        assertThat(ventaService.sugerirProductos(palabra, 2)).extracting(ProductoDto::getId)
                .containsExactly(empieza, contiene);
        assertThat(ventaService.sugerirProductos("  ", 10)).isEmpty();

        transaccion.executeWithoutResult(status ->
                entityManager.find(Producto.class, contiene).setEstadoRegistro(EstadoRegistro.INACTIVO));

        assertThat(ventaService.sugerirProductos(palabra, 10)).extracting(ProductoDto::getId)
                .containsExactly(empieza, otro);

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.VENTA_VER));

        assertThatThrownBy(() -> ventaService.sugerirProductos(palabra, 10))
                .isInstanceOf(AuthorizationException.class);
    }

    @Test
    @DisplayName("buscarProductos() y listarClientes() sólo exigen VENTA_CREAR")
    void consultasConSoloVentaCrear() {
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long clienteId = crearCliente(EstadoRegistro.ACTIVO);
        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.VENTA_CREAR));

        assertThat(ventaService.buscarProductos("Gaseosa " + sufijo)).extracting(ProductoDto::getId)
                .containsExactly(gaseosa);
        assertThat(ventaService.listarClientes()).extracting(ClienteDto::getId).contains(clienteId);

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.VENTA_VER));

        assertThatThrownBy(() -> ventaService.buscarProductos("")).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> ventaService.listarClientes()).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> ventaService.tieneCajaAbierta()).isInstanceOf(AuthorizationException.class);
    }

    @Test
    @DisplayName("verificarStock() suma renglones del mismo producto e informa todos los faltantes")
    void verificarStock() {
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "3", UnidadMedida.UNIDAD, true);
        Long queso = crearProducto("Queso", "8000.00", "0.5", UnidadMedida.KILOGRAMO, true);
        Long servicio = crearProducto("Servicio", "500.00", "0", UnidadMedida.UNIDAD, false);

        assertThat(ventaService.verificarStock(List.of(renglon(gaseosa, "3"), renglon(servicio, "10")))).isEmpty();

        List<String> faltantes = ventaService.verificarStock(List.of(
                renglon(gaseosa, "2"), renglon(gaseosa, "2"), renglon(queso, "1"), renglon(servicio, "5")));

        assertThat(faltantes).hasSize(2);
        assertThat(faltantes.get(0)).contains("Gaseosa " + sufijo).contains("disponible 3").contains("solicitado 4");
        assertThat(faltantes.get(1)).contains("Queso " + sufijo);
    }

    // ------------------------------------------------------------------
    // Venta de un cobro con QR (COM49)
    // ------------------------------------------------------------------

    /**
     * Un cobro con QR como lo deja CobroQrService: 2 unidades a 1500 cobradas,
     * con 200 de descuento (total 2800).
     */
    private Long crearCobroQr(EstadoCobroQr estado, Long cajaId, Long productoId) {
        return transaccion.execute(status -> {
            LocalDateTime ahora = LocalDateTime.now();
            CobroQr cobro = CobroQr.builder()
                    .referencia("GC-TEST-" + sufijo + "-" + SECUENCIA.incrementAndGet())
                    .orderId("ORD" + SECUENCIA.incrementAndGet())
                    .externalPosId("CAJA001")
                    .estado(estado)
                    .importe(new BigDecimal("2800.00"))
                    .vencimiento(ahora.plusMinutes(5))
                    .fechaAcreditacion(estado.conPago() ? ahora : null)
                    .usuario(entityManager.merge(usuario))
                    .caja(cajaId == null ? null : entityManager.find(Caja.class, cajaId))
                    .tipoComprobante(TipoComprobante.TICKET)
                    .subtotal(new BigDecimal("3000.00"))
                    .descuento(new BigDecimal("200.00"))
                    .build();
            cobro.getDetalles().add(DetalleCobroQr.builder()
                    .cobro(cobro)
                    .producto(entityManager.find(Producto.class, productoId))
                    .cantidad(new BigDecimal("2.000"))
                    .precioUnitario(new BigDecimal("1500.00"))
                    .subtotal(new BigDecimal("3000.00"))
                    .build());
            entityManager.persist(cobro);
            return cobro.getId();
        });
    }

    private Long ventaDelCobro(Long cobroId) {
        return transaccion.execute(status -> {
            Venta venta = entityManager.find(CobroQr.class, cobroId).getVenta();
            return venta == null ? null : venta.getId();
        });
    }

    @Test
    @DisplayName("registrarCobroQr() registra lo cobrado aunque el precio haya cambiado, sin sumar efectivo a la caja")
    void ventaDeCobroQr() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long cobroId = crearCobroQr(EstadoCobroQr.ACREDITADO, cajaId, gaseosa);

        // Cambio de precio durante la espera: no cambia el importe de la venta. Tampoco una promoción
        // nueva: queda la del cobro.
        transaccion.executeWithoutResult(status -> {
            entityManager.find(Producto.class, gaseosa).setPrecioVenta(new BigDecimal("9999.00"));
            DetalleCobroQr detalle = entityManager.find(CobroQr.class, cobroId).getDetalles().get(0);
            detalle.setPromocion("La del cobro");
            detalle.setDescuentoPromocion(new BigDecimal("300.00"));
        });
        crearPromocion("Nueva", TipoPromocion.PORCENTAJE, "50", gaseosa, LocalDate.now(), null);

        VentaDto guardada = ventaService.registrarCobroQr(cobroId);

        assertThat(guardada.getFormaPago()).isEqualTo(FormaPago.MERCADO_PAGO);
        assertThat(guardada.getEstadoVenta()).isEqualTo(EstadoVenta.PAGADA);
        assertThat(guardada.getCajaId()).isEqualTo(cajaId);
        assertThat(guardada.getUsuarioId()).isEqualTo(usuario.getId());
        assertThat(guardada.getTipoComprobante()).isEqualTo(TipoComprobante.TICKET);
        assertThat(guardada.getNumeroComprobante()).isNotNull();
        assertThat(guardada.getSubtotal()).isEqualByComparingTo("3000");
        assertThat(guardada.getDescuento()).isEqualByComparingTo("200");
        assertThat(guardada.getTotal()).isEqualByComparingTo("2800");
        assertThat(guardada.getDetalles()).singleElement().satisfies(d -> {
            assertThat(d.getPrecioUnitario()).isEqualByComparingTo("1500");
            assertThat(d.getCantidad()).isEqualByComparingTo("2");
            assertThat(d.getPromocion()).isEqualTo("La del cobro");
            assertThat(d.getDescuentoPromocion()).isEqualByComparingTo("300");
        });

        assertThat(stockDe(gaseosa)).isEqualByComparingTo("8");
        assertThat(movimientosDeCaja(cajaId)).isEmpty();
        assertThat(ventaDelCobro(cobroId)).isEqualTo(guardada.getId());
    }

    private void cambiarCosto(Long productoId, String costo) {
        transaccion.executeWithoutResult(status ->
                entityManager.find(Producto.class, productoId).setPrecioCompra(new BigDecimal(costo)));
    }

    /** El costo no está en el DTO: se lee de la base. */
    private List<BigDecimal> costosDe(Long ventaId) {
        return transaccion.execute(status -> entityManager.createQuery(
                "select d.costoUnitario from DetalleVenta d where d.venta.id = :id order by d.id", BigDecimal.class)
                .setParameter("id", ventaId).getResultList());
    }

    @Test
    @DisplayName("Toda venta guarda el costo del momento, que no cambia con el precio de compra; sin costo queda vacío")
    void costoCongelado() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long sinCosto = crearProducto("Hielo", "500.00", "10", UnidadMedida.UNIDAD, true);
        cambiarCosto(gaseosa, "900.50");

        Long contado = ventaService.registrar(
                venta(FormaPago.EFECTIVO, renglon(gaseosa, "1"), renglon(sinCosto, "1"))).getId();

        VentaDto fiada = venta(FormaPago.CUENTA_CORRIENTE, renglon(gaseosa, "1"));
        fiada.setClienteId(crearCliente(EstadoRegistro.ACTIVO));
        Long cuentaCorriente = ventaService.registrar(fiada).getId();

        Long qr = ventaService.registrarCobroQr(crearCobroQr(EstadoCobroQr.ACREDITADO, cajaId, gaseosa)).getId();

        cambiarCosto(gaseosa, "1200.00");
        cambiarCosto(sinCosto, "300.00");

        assertThat(costosDe(contado)).containsExactly(new BigDecimal("900.50"), null);
        assertThat(costosDe(cuentaCorriente)).containsExactly(new BigDecimal("900.50"));
        assertThat(costosDe(qr)).containsExactly(new BigDecimal("900.50"));
    }

    @Test
    @DisplayName("un cobro con QR acreditado genera una sola venta")
    void unaSolaVentaPorCobroQr() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long cobroId = crearCobroQr(EstadoCobroQr.ACREDITADO, cajaId, gaseosa);

        VentaDto primera = ventaService.registrarCobroQr(cobroId);
        long ventas = ventaRepository.count();

        assertThatThrownBy(() -> ventaService.registrarCobroQr(cobroId))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("ya tiene una venta");

        assertThat(ventaRepository.count()).isEqualTo(ventas);
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("8");
        assertThat(ventaDelCobro(cobroId)).isEqualTo(primera.getId());
    }

    @Test
    @DisplayName("dos registros simultáneos del mismo cobro con QR generan una sola venta")
    void cobroQrSimultaneo() throws Exception {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long cobroId = crearCobroQr(EstadoCobroQr.ACREDITADO, cajaId, gaseosa);
        long ventas = ventaRepository.count();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch largada = new CountDownLatch(1);

        try {
            List<Future<Boolean>> intentos = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                intentos.add(pool.submit(() -> {
                    largada.await();
                    try {
                        ventaService.registrarCobroQr(cobroId);
                        return true;
                    } catch (RuntimeException e) {
                        return false;
                    }
                }));
            }
            largada.countDown();

            int registradas = 0;
            for (Future<Boolean> intento : intentos) {
                registradas += intento.get(30, TimeUnit.SECONDS) ? 1 : 0;
            }

            assertThat(registradas).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }

        assertThat(ventaRepository.count()).isEqualTo(ventas + 1);
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("8");
        assertThat(ventaDelCobro(cobroId)).isNotNull();
    }

    @Test
    @DisplayName("sin pago acreditado no se registra la venta de un cobro con QR")
    void cobroQrSinAcreditar() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        long ventas = ventaRepository.count();

        for (EstadoCobroQr estado : List.of(EstadoCobroQr.ESPERANDO_PAGO, EstadoCobroQr.CANCELADO,
                EstadoCobroQr.VENCIDO, EstadoCobroQr.RECHAZADO)) {

            Long cobroId = crearCobroQr(estado, cajaId, gaseosa);

            assertThatThrownBy(() -> ventaService.registrarCobroQr(cobroId))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("no está acreditado");
        }

        assertThat(ventaRepository.count()).isEqualTo(ventas);
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("10");
    }

    @Test
    @DisplayName("COM53: cancelar el cobro con QR no registra la venta ni mueve la caja; se registra recién al "
            + "confirmarla con otro medio de pago")
    void cobroQrCanceladoYCobradoEnEfectivo() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        long ventas = ventaRepository.count();

        // El cajero cobra con QR y cancela antes de que el cliente pague.
        Long cobroId = crearCobroQr(EstadoCobroQr.CANCELADO, cajaId, gaseosa);

        assertThatThrownBy(() -> ventaService.registrarCobroQr(cobroId))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("no está acreditado");

        assertThat(ventaRepository.count()).isEqualTo(ventas);
        assertThat(ventaDelCobro(cobroId)).isNull();
        assertThat(movimientosDeCaja(cajaId)).isEmpty();
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("10");

        // La misma venta, cobrada con otro medio de pago: una sola venta, con ese medio.
        VentaDto guardada = ventaService.registrar(venta(FormaPago.EFECTIVO, renglon(gaseosa, "2")));

        assertThat(ventaRepository.count()).isEqualTo(ventas + 1);
        assertThat(guardada.getFormaPago()).isEqualTo(FormaPago.EFECTIVO);
        assertThat(guardada.getCobroQr()).isNull();
        assertThat(movimientosDeCaja(cajaId)).extracting(MovimientoCaja::getTipo)
                .containsExactly(TipoMovimientoCaja.VENTA);
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("8");
        assertThat(ventaDelCobro(cobroId)).isNull();
    }

    @Test
    @DisplayName("si la caja del cobro con QR ya se cerró, la venta va a la caja abierta de quien la registra")
    void cobroQrConCajaCerrada() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long cobroId = crearCobroQr(EstadoCobroQr.ACREDITADO, cajaId, gaseosa);
        cerrarCaja(cajaId);

        // Sin caja abierta (y la configuración la exige) no se registra: el pago sigue sin venta.
        assertThatThrownBy(() -> ventaService.registrarCobroQr(cobroId))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("ya está cerrada")
                .hasMessageContaining("Abra su caja");
        assertThat(ventaDelCobro(cobroId)).isNull();

        Long nueva = abrirCaja();
        VentaDto guardada = ventaService.registrarCobroQr(cobroId);

        assertThat(guardada.getCajaId()).isEqualTo(nueva);
        assertThat(guardada.getUsuarioId()).isEqualTo(usuario.getId());
        assertThat(movimientosDeCaja(nueva)).isEmpty();
        assertThat(ventaDelCobro(cobroId)).isEqualTo(guardada.getId());
    }

    @Test
    @DisplayName("la venta de un cobro con QR no se registra si falta stock ni mientras se reembolsa")
    void cobroQrSinStockOReembolsando() {
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long reembolsando = crearCobroQr(EstadoCobroQr.REEMBOLSO_EN_PROCESO, null, gaseosa);

        assertThatThrownBy(() -> ventaService.registrarCobroQr(reembolsando))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("no está acreditado");

        Long poco = crearProducto("Poco", "1500.00", "1", UnidadMedida.UNIDAD, true);
        Long cobroSinStock = crearCobroQr(EstadoCobroQr.ACREDITADO, null, poco);

        assertThatThrownBy(() -> ventaService.registrarCobroQr(cobroSinStock))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Stock insuficiente");

        assertThat(ventaDelCobro(reembolsando)).isNull();
        assertThat(ventaDelCobro(cobroSinStock)).isNull();
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("10");
        assertThat(stockDe(poco)).isEqualByComparingTo("1");
    }

    @Test
    @DisplayName("registrarCobroQr() requiere VENTA_CREAR o COBRO_QR_RESOLVER")
    void cobroQrRequierePermiso() {
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        // Con caja: una venta sin caja de hoy alteraría ventaSinCajaPermitida().
        Long cobroId = crearCobroQr(EstadoCobroQr.ACREDITADO, abrirCaja(), gaseosa);

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.VENTA_VER));

        assertThatThrownBy(() -> ventaService.registrarCobroQr(cobroId))
                .isInstanceOf(AuthorizationException.class);

        // Un encargado lo resuelve desde Cobros con QR sin resolver.
        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.COBRO_QR_RESOLVER));

        assertThat(ventaService.registrarCobroQr(cobroId).getTotal()).isEqualByComparingTo("2800");
    }

    // ------------------------------------------------------------------
    // Anulación de ventas cobradas con QR (COM51)
    // ------------------------------------------------------------------

    private CobroQr cobroLeido(Long cobroId) {
        return transaccion.execute(status -> entityManager.find(CobroQr.class, cobroId));
    }

    @Test
    @DisplayName("anular una venta cobrada con QR deja pedido el reembolso total, sin mover la caja")
    void anularVentaCobradaConQr() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long cobroId = crearCobroQr(EstadoCobroQr.ACREDITADO, cajaId, gaseosa);
        Long ventaId = ventaService.registrarCobroQr(cobroId).getId();

        assertThat(ventaService.obtener(ventaId).getCobroQr()).satisfies(c -> {
            assertThat(c.getId()).isEqualTo(cobroId);
            assertThat(c.getEstado()).isEqualTo(EstadoCobroQr.ACREDITADO);
            assertThat(c.isVentaAnulada()).isFalse();
        });

        VentaDto anulada = ventaService.anular(ventaId, "Devolución");

        assertThat(anulada.getEstadoVenta()).isEqualTo(EstadoVenta.ANULADA);
        assertThat(anulada.getCobroQr()).satisfies(c -> {
            assertThat(c.getId()).isEqualTo(cobroId);
            assertThat(c.getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSO_EN_PROCESO);
            assertThat(c.isVentaAnulada()).isTrue();
            assertThat(c.getImporte()).isEqualByComparingTo("2800");
        });

        // Pedido guardado con su clave, listo para enviarlo a Mercado Pago fuera de esta transacción.
        CobroQr cobro = cobroLeido(cobroId);
        assertThat(cobro.getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSO_EN_PROCESO);
        assertThat(cobro.getClaveReembolso()).startsWith(CobroQrServiceImpl.PREFIJO_REEMBOLSO);
        assertThat(cobro.getFechaPedidoReembolso()).isNotNull();

        assertThat(stockDe(gaseosa)).isEqualByComparingTo("10");
        assertThat(movimientosDeCaja(cajaId)).isEmpty();
        assertThat(ventaService.obtener(ventaId).getCobroQr().getEstado())
                .isEqualTo(EstadoCobroQr.REEMBOLSO_EN_PROCESO);
    }

    @Test
    @DisplayName("si el cobro ya tiene un reembolso (por ejemplo, hecho desde Mercado Pago), anular no pide otro")
    void anularVentaConCobroYaReembolsado() {
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long cobroId = crearCobroQr(EstadoCobroQr.ACREDITADO, abrirCaja(), gaseosa);
        Long ventaId = ventaService.registrarCobroQr(cobroId).getId();
        transaccion.executeWithoutResult(status ->
                entityManager.find(CobroQr.class, cobroId).setEstado(EstadoCobroQr.REEMBOLSADO));

        VentaDto anulada = ventaService.anular(ventaId, "Devolución");

        assertThat(anulada.getEstadoVenta()).isEqualTo(EstadoVenta.ANULADA);
        assertThat(anulada.getCobroQr().getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSADO);
        assertThat(cobroLeido(cobroId).getClaveReembolso()).isNull();
    }

    @Test
    @DisplayName("una venta con Mercado Pago manual se anula como antes, sin cobro con QR que reembolsar")
    void anularVentaMercadoPagoManual() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long ventaId = ventaService.registrar(venta(FormaPago.MERCADO_PAGO, renglon(gaseosa, "1"))).getId();

        VentaDto anulada = ventaService.anular(ventaId, "Devolución");

        assertThat(anulada.getEstadoVenta()).isEqualTo(EstadoVenta.ANULADA);
        assertThat(anulada.getCobroQr()).isNull();
        assertThat(ventaService.obtener(ventaId).getCobroQr()).isNull();
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("10");
        assertThat(movimientosDeCaja(cajaId)).isEmpty();
    }

    @Test
    @DisplayName("una venta cobrada con QR ya anulada no se vuelve a anular ni a reembolsar")
    void anularDosVecesVentaCobradaConQr() {
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        Long cobroId = crearCobroQr(EstadoCobroQr.ACREDITADO, abrirCaja(), gaseosa);
        Long ventaId = ventaService.registrarCobroQr(cobroId).getId();
        ventaService.anular(ventaId, "Devolución");
        String clave = cobroLeido(cobroId).getClaveReembolso();

        assertThatThrownBy(() -> ventaService.anular(ventaId, "Otra vez"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("ya está anulada");

        assertThat(cobroLeido(cobroId).getClaveReembolso()).isEqualTo(clave);
    }

    // ------------------------------------------------------------------
    // Presupuestos
    // ------------------------------------------------------------------

    private static final LocalDate EN_UNA_SEMANA = LocalDate.now().plusDays(7);

    private void cambiarPrecio(Long productoId, String precio) {
        transaccion.executeWithoutResult(status ->
                entityManager.find(Producto.class, productoId).setPrecioVenta(new BigDecimal(precio)));
    }

    private void vencer(Long presupuestoId) {
        transaccion.executeWithoutResult(status ->
                entityManager.find(Presupuesto.class, presupuestoId).setValidoHasta(LocalDate.now().minusDays(1)));
    }

    private static VentaDto ventaDe(PresupuestoDto presupuesto, DetalleVentaDto... renglones) {
        VentaDto venta = venta(FormaPago.EFECTIVO, renglones);
        venta.setPresupuestoId(presupuesto.id());
        venta.setClienteId(presupuesto.clienteId());
        return venta;
    }

    @Test
    @DisplayName("Un presupuesto se guarda sin caja ni stock y no mueve stock, caja ni cuenta corriente")
    void presupuestoNoMueveNada() throws Exception {
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "1", UnidadMedida.UNIDAD, true);
        Long clienteId = crearCliente(EstadoRegistro.ACTIVO);
        VentaDto carrito = venta(null, renglon(gaseosa, "4"));
        carrito.setClienteId(clienteId);
        carrito.setDescuento(new BigDecimal("500"));

        PresupuestoDto guardado = presupuestoService.guardar(carrito, EN_UNA_SEMANA, " Entrega en 48 horas ");

        assertThat(guardado.estado()).isEqualTo(EstadoPresupuesto.PENDIENTE);
        assertThat(guardado.total()).isEqualByComparingTo("5500");
        assertThat(guardado.observaciones()).isEqualTo("Entrega en 48 horas");
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("1");
        assertThat(cuentaCorrienteService.saldo(clienteId)).isEqualByComparingTo("0");

        assertThat(presupuestoService.listar(LocalDate.now(), LocalDate.now(), EstadoPresupuesto.PENDIENTE))
                .extracting(PresupuestoDto::id).contains(guardado.id());
        assertThat(textoPdf(presupuestoService.generarPdf(guardado.id())))
                .contains("PRESUPUESTO", "Documento no válido como factura", "Entrega en 48 horas");
    }

    @Test
    @DisplayName("Dentro de la validez se respetan los precios y promociones ofrecidos; queda convertido y vinculado")
    void convertirPresupuesto() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1000.00", "10", UnidadMedida.UNIDAD, true);
        Long yerba = crearProducto("Yerba", "3000.00", "10", UnidadMedida.UNIDAD, true);
        Long promocion = crearPromocion("Oferta", TipoPromocion.PORCENTAJE, "10", gaseosa, LocalDate.now(), null).getId();
        PresupuestoDto presupuesto = presupuestoService.guardar(
                venta(null, renglon(gaseosa, "2"), renglon(yerba, "1")), EN_UNA_SEMANA, null);
        assertThat(presupuesto.total()).isEqualByComparingTo("4800");

        cambiarPrecio(gaseosa, "5000.00");
        cambiarPrecio(yerba, "9000.00");
        transaccion.executeWithoutResult(status ->
                entityManager.find(Promocion.class, promocion).setEstadoRegistro(EstadoRegistro.INACTIVO));

        assertThat(ventaService.preciosDelPresupuesto(null, presupuesto.id()).esPresupuesto()).isTrue();

        VentaDto venta = ventaService.registrar(ventaDe(presupuesto, renglon(gaseosa, "2"), renglon(yerba, "1")));

        assertThat(venta.getTotal()).isEqualByComparingTo("4800");
        assertThat(venta.getDetalles().get(0).getPromocion()).isEqualTo(presupuesto.detalles().get(0).getPromocion());
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("8");
        assertThat(movimientosDeCaja(cajaId)).hasSize(1);
        assertThat(ventaService.obtener(venta.getId()).getPresupuestoId()).isEqualTo(presupuesto.id());

        PresupuestoDto convertido = presupuestoService.obtener(presupuesto.id());
        assertThat(convertido.estado()).isEqualTo(EstadoPresupuesto.CONVERTIDO);
        assertThat(convertido.ventaId()).isEqualTo(venta.getId());
        assertThat(convertido.ventaComprobante()).isEqualTo(venta.getComprobante());

        // Una sola vez, y convertido ya no se anula.
        assertThatThrownBy(() -> ventaService.registrar(ventaDe(presupuesto, renglon(yerba, "1"))))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> presupuestoService.paraVender(presupuesto.id())).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> presupuestoService.anular(presupuesto.id(), "Error"))
                .isInstanceOf(BusinessException.class);
        assertThat(stockDe(yerba)).isEqualByComparingTo("9");
    }

    @Test
    @DisplayName("Con otra cantidad se mantiene el precio ofrecido; lo agregado va al precio actual")
    void convertirConCambios() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1000.00", "10", UnidadMedida.UNIDAD, true);
        Long yerba = crearProducto("Yerba", "3000.00", "10", UnidadMedida.UNIDAD, true);
        PresupuestoDto presupuesto =
                presupuestoService.guardar(venta(null, renglon(gaseosa, "2")), EN_UNA_SEMANA, null);
        cambiarPrecio(gaseosa, "5000.00");
        cambiarPrecio(yerba, "3500.00");

        VentaDto venta = ventaService.registrar(ventaDe(presupuesto, renglon(gaseosa, "3"), renglon(yerba, "1")));

        assertThat(venta.getTotal()).isEqualByComparingTo("6500");
    }

    @Test
    @DisplayName("Vencido se convierte con los precios actuales; si se mostró el anterior, no se registra")
    void convertirVencido() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1000.00", "10", UnidadMedida.UNIDAD, true);
        PresupuestoDto presupuesto =
                presupuestoService.guardar(venta(null, renglon(gaseosa, "2")), EN_UNA_SEMANA, null);
        cambiarPrecio(gaseosa, "1200.00");
        vencer(presupuesto.id());

        assertThat(presupuestoService.paraVender(presupuesto.id()).presupuesto().estado())
                .isEqualTo(EstadoPresupuesto.VENCIDO);
        assertThat(presupuestoService.listar(null, null, EstadoPresupuesto.VENCIDO))
                .extracting(PresupuestoDto::id).contains(presupuesto.id());

        DetalleVentaDto viejo = renglon(gaseosa, "2");
        viejo.setPrecioUnitario(new BigDecimal("1000"));
        assertThatThrownBy(() -> ventaService.registrar(ventaDe(presupuesto, viejo)))
                .isInstanceOf(ValidationException.class);

        VentaDto venta = ventaService.registrar(ventaDe(presupuesto, renglon(gaseosa, "2")));

        assertThat(venta.getTotal()).isEqualByComparingTo("2400");
        assertThat(presupuestoService.obtener(presupuesto.id()).estado()).isEqualTo(EstadoPresupuesto.CONVERTIDO);
    }

    @Test
    @DisplayName("Al convertir se controla el stock: si falta, no se registra y el presupuesto sigue pendiente")
    void convertirSinStock() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1000.00", "1", UnidadMedida.UNIDAD, true);
        PresupuestoDto presupuesto =
                presupuestoService.guardar(venta(null, renglon(gaseosa, "2")), EN_UNA_SEMANA, null);

        assertThatThrownBy(() -> ventaService.registrar(ventaDe(presupuesto, renglon(gaseosa, "2"))))
                .isInstanceOf(BusinessException.class);

        assertThat(presupuestoService.obtener(presupuesto.id()).estado()).isEqualTo(EstadoPresupuesto.PENDIENTE);
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("1");
    }

    @Test
    @DisplayName("Un presupuesto de un cliente no se vende a otro; anulado no se convierte")
    void otroClienteYAnulado() {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1000.00", "10", UnidadMedida.UNIDAD, true);
        VentaDto carrito = venta(null, renglon(gaseosa, "1"));
        carrito.setClienteId(crearCliente(EstadoRegistro.ACTIVO));
        PresupuestoDto presupuesto = presupuestoService.guardar(carrito, LocalDate.now(), null);

        VentaDto sinCliente = ventaDe(presupuesto, renglon(gaseosa, "1"));
        sinCliente.setClienteId(null);
        assertThatThrownBy(() -> ventaService.registrar(sinCliente)).isInstanceOf(ValidationException.class);

        assertThatThrownBy(() -> presupuestoService.anular(presupuesto.id(), " "))
                .isInstanceOf(BusinessException.class);
        PresupuestoDto anulado = presupuestoService.anular(presupuesto.id(), "No lo aceptó");
        assertThat(anulado.estado()).isEqualTo(EstadoPresupuesto.ANULADO);
        assertThat(anulado.motivoAnulacion()).isEqualTo("No lo aceptó");
        assertThatThrownBy(() -> ventaService.registrar(ventaDe(presupuesto, renglon(gaseosa, "1"))))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    @DisplayName("No se guarda con validez pasada, sin productos, repetidos o con importe de etiqueta de balanza")
    void presupuestoInvalido() {
        Long gaseosa = crearProducto("Gaseosa", "1000.00", "10", UnidadMedida.UNIDAD, true);
        DetalleVentaDto deBalanza = renglon(gaseosa, "1");
        deBalanza.setImporteEtiqueta(new BigDecimal("1000.00"));

        assertThatThrownBy(() -> presupuestoService.guardar(
                venta(null, renglon(gaseosa, "1")), LocalDate.now().minusDays(1), null))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> presupuestoService.guardar(venta(null), EN_UNA_SEMANA, null))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> presupuestoService.guardar(
                venta(null, renglon(gaseosa, "1"), renglon(gaseosa, "2")), EN_UNA_SEMANA, null))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> presupuestoService.guardar(venta(null, deBalanza), EN_UNA_SEMANA, null))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    @DisplayName("Cobrado con QR se convierte al registrar la venta; si ya se convirtió, la venta se registra igual")
    void presupuestoCobradoConQr() {
        Long cajaId = abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1500.00", "10", UnidadMedida.UNIDAD, true);
        PresupuestoDto presupuesto =
                presupuestoService.guardar(venta(null, renglon(gaseosa, "2")), EN_UNA_SEMANA, null);
        Long primero = crearCobroQr(EstadoCobroQr.ACREDITADO, cajaId, gaseosa);
        Long segundo = crearCobroQr(EstadoCobroQr.ACREDITADO, cajaId, gaseosa);
        transaccion.executeWithoutResult(status -> List.of(primero, segundo).forEach(id ->
                entityManager.find(CobroQr.class, id).setPresupuesto(
                        entityManager.getReference(Presupuesto.class, presupuesto.id()))));

        VentaDto venta = ventaService.registrarCobroQr(primero);
        VentaDto otra = ventaService.registrarCobroQr(segundo);

        assertThat(venta.getPresupuestoId()).isEqualTo(presupuesto.id());
        assertThat(otra.getPresupuestoId()).isNull();
        assertThat(ventaDelCobro(segundo)).isEqualTo(otra.getId());
        assertThat(presupuestoService.obtener(presupuesto.id()).ventaId()).isEqualTo(venta.getId());
    }

    @Test
    @DisplayName("Dos ventas a la vez no convierten el mismo presupuesto: una se revierte entera")
    void convertirALaVez() throws Exception {
        abrirCaja();
        Long gaseosa = crearProducto("Gaseosa", "1000.00", "10", UnidadMedida.UNIDAD, true);
        PresupuestoDto presupuesto =
                presupuestoService.guardar(venta(null, renglon(gaseosa, "1")), EN_UNA_SEMANA, null);

        AtomicInteger registradas = new AtomicInteger();
        List<Thread> hilos = new ArrayList<>();

        for (int i = 0; i < 2; i++) {
            Thread hilo = new Thread(() -> {
                try {
                    ventaService.registrar(ventaDe(presupuesto, renglon(gaseosa, "1")));
                    registradas.incrementAndGet();
                } catch (RuntimeException e) {
                    // La que llega segunda.
                }
            });
            hilos.add(hilo);
            hilo.start();
        }

        for (Thread hilo : hilos) {
            hilo.join();
        }

        assertThat(registradas).hasValue(1);
        assertThat(stockDe(gaseosa)).isEqualByComparingTo("9");
    }

}
