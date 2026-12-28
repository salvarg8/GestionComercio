package org.gestionComercio.service.impl;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.persistence.EntityManager;
import org.gestionComercio.config.AuditorProvider;
import org.gestionComercio.config.JpaAuditingConfig;
import org.gestionComercio.controller.mercadopago.CobroQrFormato;
import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.dto.mercadopago.ConfiguracionMercadoPagoDto;
import org.gestionComercio.dto.venta.DetalleVentaDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.entity.Caja;
import org.gestionComercio.entity.Categoria;
import org.gestionComercio.entity.Empresa;
import org.gestionComercio.entity.Marca;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.entity.Proveedor;
import org.gestionComercio.entity.Rol;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.entity.Venta;
import org.gestionComercio.enums.CondicionIVA;
import org.gestionComercio.enums.EstadoCaja;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.OrigenClaveMercadoPago;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.TipoComprobante;
import org.gestionComercio.enums.TipoDocumento;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.exception.AuthorizationException;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.licencia.ModuloLicencia;
import org.gestionComercio.licencia.ModulosHabilitados;
import org.gestionComercio.mapper.ConfiguracionMapperImpl;
import org.gestionComercio.mercadopago.AlmacenCajaMercadoPagoEnMemoria;
import org.gestionComercio.mercadopago.AlmacenClaveTokenEnMemoria;
import org.gestionComercio.mercadopago.ClaveTokenMercadoPago;
import org.gestionComercio.mercadopago.ClienteMercadoPagoSimulado;
import org.gestionComercio.mercadopago.ClienteMercadoPagoSimulado.Falla;
import org.gestionComercio.mercadopago.CredencialMercadoPago;
import org.gestionComercio.mercadopago.MercadoPagoConfig;
import org.gestionComercio.mercadopago.PedidoOrder;
import org.gestionComercio.mercadopago.VerificadorMercadoPago;
import org.gestionComercio.mercadopago.VerificadorMercadoPagoSimulado;
import org.gestionComercio.dto.mercadopago.PruebaConexionMercadoPago;
import org.gestionComercio.dto.mercadopago.PruebaConexionMercadoPago.Resultado;
import org.gestionComercio.entity.DetallePresupuesto;
import org.gestionComercio.entity.Presupuesto;
import org.gestionComercio.entity.Promocion;
import org.gestionComercio.enums.AmbienteMercadoPago;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.TipoPromocion;
import org.gestionComercio.precio.PreciosVigentes;
import org.gestionComercio.repository.CobroQrRepository;
import org.gestionComercio.repository.EmpresaRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.CobroQrService;
import org.gestionComercio.service.ConfiguracionMercadoPagoService;
import org.gestionComercio.service.impl.mercadopago.ConfiguracionMercadoPagoVigente;
import org.gestionComercio.support.PostgresTestcontainersConfig;
import org.gestionComercio.validation.VentaValidator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Base de los cobros con QR contra un PostgreSQL real y un Mercado Pago
 * simulado ({@link ClienteMercadoPagoSimulado}): configuración con el token
 * cifrado, intento guardado antes de llamar, resultado desconocido y
 * reintento sin duplicar, acreditación, cancelación y una sola venta por cobro.
 */
@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.show-sql=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({
        PostgresTestcontainersConfig.class,
        CobrosQrIntegrationTest.Dobles.class,
        MercadoPagoConfig.class,
        CobroQrServiceImpl.class,
        ConfiguracionMercadoPagoServiceImpl.class,
        ConfiguracionMercadoPagoVigente.class,
        ClaveTokenMercadoPago.class,
        AlmacenClaveTokenEnMemoria.class,
        AlmacenCajaMercadoPagoEnMemoria.class,
        VentaValidator.class,
        PreciosVigentes.class,
        ConfiguracionServiceImpl.class,
        ConfiguracionMapperImpl.class,
        ControlEfectivoCaja.class,
        SesionUsuario.class,
        JpaAuditingConfig.class,
        AuditorProvider.class
})
class CobrosQrIntegrationTest {

    private static final String TOKEN = "APP_USR-1111222233334444-112525-tokendeprueba0123456789-555666777";
    private static final String CLAVE = "clave-del-comercio";
    private static final String CAJA_MP = "CAJA001";
    private static final AtomicLong SECUENCIA = new AtomicLong(System.currentTimeMillis() % 1_000_000);

    /** Módulos de la licencia que cada test puede habilitar o no. */
    public static class ModulosDePrueba implements ModulosHabilitados {

        private volatile boolean cobroQr = true;

        public void cobroQr(boolean habilitado) {
            this.cobroQr = habilitado;
        }

        @Override
        public boolean habilitado(ModuloLicencia modulo) {
            return modulo != ModuloLicencia.COBRO_QR || cobroQr;
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Dobles {

        @Bean
        ClienteMercadoPagoSimulado clienteMercadoPagoSimulado() {
            return new ClienteMercadoPagoSimulado();
        }

        @Bean
        VerificadorMercadoPagoSimulado verificadorMercadoPagoSimulado() {
            return new VerificadorMercadoPagoSimulado();
        }

        @Bean
        ModulosDePrueba modulosDePrueba() {
            return new ModulosDePrueba();
        }
    }

    @Autowired private CobroQrService cobros;
    @Autowired private ConfiguracionMercadoPagoService configuracion;
    @Autowired private ConfiguracionMercadoPagoVigente vigente;
    @Autowired private AlmacenClaveTokenEnMemoria almacenClave;
    @Autowired private AlmacenCajaMercadoPagoEnMemoria cajaEstaPc;
    @Autowired private ClienteMercadoPagoSimulado mercadoPago;
    @Autowired private VerificadorMercadoPagoSimulado verificador;
    @Autowired private ModulosDePrueba modulos;
    @Autowired private EmpresaRepository empresaRepository;
    @Autowired private CobroQrRepository cobroRepository;
    @Autowired private SesionUsuario sesionUsuario;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;

    private TransactionTemplate transaccion;
    private String sufijo;
    private Usuario usuario;
    private Long cajaId;
    private Categoria categoria;
    private Marca marca;
    private Proveedor proveedor;

    private Logger raiz;
    private ListAppender<ILoggingEvent> logs;

    @BeforeEach
    void setUp() {
        transaccion = new TransactionTemplate(transactionManager);
        sesionUsuario.cerrarSesion();
        mercadoPago.reiniciar();
        verificador.reiniciar();
        modulos.cobroQr(true);
        sufijo = String.valueOf(SECUENCIA.incrementAndGet());

        raiz = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        logs = new ListAppender<>();
        logs.start();
        raiz.addAppender(logs);

        transaccion.executeWithoutResult(status -> {
            Empresa empresa = empresaRepository.findFirstByOrderByIdAsc().orElseGet(() -> {
                Empresa e = Empresa.builder()
                        .razonSocial("El Centro SRL").cuit("30712345671")
                        .condicionIva(CondicionIVA.RESPONSABLE_INSCRIPTO)
                        .fechaInicioActividades(LocalDate.of(2015, 3, 1))
                        .build();
                entityManager.persist(e);
                return e;
            });

            Rol rol = Rol.builder().nombre("ROL" + sufijo).build();
            usuario = Usuario.builder()
                    .usuario("user" + sufijo).password("x").nombre("Ana").apellido("Pérez")
                    .empresa(empresa).rol(rol).tipoDocumento(TipoDocumento.DNI).documento(sufijo)
                    .build();
            categoria = Categoria.builder().nombre("Categoria " + sufijo).build();
            marca = Marca.builder().nombre("Marca " + sufijo).build();
            proveedor = Proveedor.builder().razonSocial("Proveedor " + sufijo).build();
            entityManager.persist(rol);
            entityManager.persist(usuario);
            entityManager.persist(categoria);
            entityManager.persist(marca);
            entityManager.persist(proveedor);

            Caja caja = Caja.builder()
                    .fechaApertura(LocalDateTime.now())
                    .saldoInicial(new BigDecimal("1000.00"))
                    .estadoCaja(EstadoCaja.ABIERTA)
                    .usuario(usuario)
                    .usuarioApertura(usuario)
                    .build();
            entityManager.persist(caja);
            cajaId = caja.getId();
        });

        sesionUsuario.iniciarSesion(usuario, EnumSet.allOf(PermisoCodigo.class));
        configurarMercadoPago();
    }

    @AfterEach
    void tearDown() {
        raiz.detachAppender(logs);
    }

    private void configurarMercadoPago() {
        almacenClave.borrar();
        configuracion.descartarToken();
        configuracion.guardarClaveEnEstaPc(CLAVE.toCharArray());
        configuracion.guardar(ConfiguracionMercadoPagoDto.builder()
                .ambiente(AmbienteMercadoPago.PRUEBA)
                .externalPosId(CAJA_MP).habilitada(true).build(), TOKEN.toCharArray());
    }

    private Long crearProducto(String precio) {
        return transaccion.execute(status -> {
            Producto producto = Producto.builder()
                    .codigo("P" + sufijo + SECUENCIA.incrementAndGet()).nombre("Producto " + sufijo)
                    .unidadMedida(UnidadMedida.UNIDAD)
                    .precioVenta(new BigDecimal(precio))
                    .manejaStock(false)
                    .categoria(entityManager.merge(categoria))
                    .marca(entityManager.merge(marca))
                    .proveedor(entityManager.merge(proveedor))
                    .build();
            entityManager.persist(producto);
            return producto.getId();
        });
    }

    private static VentaDto venta(Long productoId, String cantidad, String descuento) {
        return VentaDto.builder()
                .formaPago(FormaPago.MERCADO_PAGO)
                .descuento(descuento == null ? null : new BigDecimal(descuento))
                .detalles(new java.util.ArrayList<>(List.of(DetalleVentaDto.builder()
                        .productoId(productoId).cantidad(new BigDecimal(cantidad)).build())))
                .build();
    }

    @Test
    @DisplayName("Al cobrar un presupuesto con QR se piden sus precios y queda guardado en el cobro")
    void cobrarPresupuesto() {
        Long productoId = crearProducto("1000");
        Long presupuestoId = transaccion.execute(status -> {
            Presupuesto presupuesto = Presupuesto.builder()
                    .fecha(LocalDateTime.now()).validoHasta(LocalDate.now()).usuario(entityManager.merge(usuario))
                    .subtotal(new BigDecimal("1600.00")).descuento(BigDecimal.ZERO).total(new BigDecimal("1600.00"))
                    .build();
            presupuesto.getDetalles().add(DetallePresupuesto.builder()
                    .presupuesto(presupuesto).producto(entityManager.find(Producto.class, productoId))
                    .cantidad(new BigDecimal("2")).precioUnitario(new BigDecimal("800.00"))
                    .subtotal(new BigDecimal("1600.00")).build());
            entityManager.persist(presupuesto);
            return presupuesto.getId();
        });
        VentaDto venta = venta(productoId, "2", null);
        venta.setPresupuestoId(presupuestoId);

        CobroQrDto cobro = cobros.iniciar(venta);

        assertThat(cobro.getImporte()).isEqualByComparingTo("1600");
        assertThat(jdbc.queryForObject("select presupuesto_id from cobros_qr where id = ?", Long.class,
                cobro.getId())).isEqualTo(presupuestoId);
    }

    private CobroQrDto cobroEsperandoPago() {
        CobroQrDto cobro = cobros.iniciar(venta(crearProducto("1000"), "1", null));
        assertThat(cobro.getEstado()).isEqualTo(EstadoCobroQr.ESPERANDO_PAGO);
        return cobro;
    }

    private CobroQrDto cobroAcreditado() {
        CobroQrDto cobro = cobroEsperandoPago();
        mercadoPago.pagar(cobro.getOrderId());
        CobroQrDto acreditado = cobros.actualizar(cobro.getId());
        assertThat(acreditado.getEstado()).isEqualTo(EstadoCobroQr.ACREDITADO);
        return acreditado;
    }

    private Long crearVenta() {
        return transaccion.execute(status -> {
            Venta venta = Venta.builder()
                    .fecha(LocalDateTime.now())
                    .tipoComprobante(TipoComprobante.TICKET)
                    .numeroComprobante(SECUENCIA.incrementAndGet())
                    .subtotal(new BigDecimal("1000.00"))
                    .descuento(BigDecimal.ZERO)
                    .total(new BigDecimal("1000.00"))
                    .formaPago(FormaPago.MERCADO_PAGO)
                    .usuario(entityManager.merge(usuario))
                    .build();
            entityManager.persist(venta);
            return venta.getId();
        });
    }

    private int cantidadDeCobros() {
        return jdbc.queryForObject("select count(*) from cobros_qr", Integer.class);
    }

    // ------------------------------------------------------------------
    // Configuración y Access Token
    // ------------------------------------------------------------------

    @Test
    @DisplayName("el Access Token queda cifrado en la base y se recupera con la clave de esta PC")
    void tokenCifrado() {
        byte[] guardado = jdbc.queryForObject(
                "select access_token from configuracion_mercado_pago order by id limit 1", byte[].class);

        assertThat(guardado).isNotEmpty();
        assertThat(new String(guardado, StandardCharsets.ISO_8859_1)).doesNotContain(TOKEN).doesNotContain("APP_USR");
        assertThat(new String(guardado, StandardCharsets.UTF_8)).doesNotContain(TOKEN);

        CredencialMercadoPago credencial = vigente.credencial();
        assertThat(credencial.accessToken()).isEqualTo(TOKEN);
        assertThat(credencial.externalPosId()).isEqualTo(CAJA_MP);

        ConfiguracionMercadoPagoDto dto = configuracion.obtener();
        assertThat(dto.isTokenCargado()).isTrue();
        assertThat(dto.isHabilitada()).isTrue();
        assertThat(dto.getOrigenClave()).isEqualTo(OrigenClaveMercadoPago.ESTA_PC);
    }

    @Test
    @DisplayName("el Access Token no aparece en ningún log al configurar, cobrar ni fallar")
    void tokenFueraDeLosLogs() {
        cobroAcreditado();
        mercadoPago.fallarProxima(Falla.SIN_CONEXION);
        cobros.iniciar(venta(crearProducto("500"), "1", null));
        mercadoPago.fallarProxima(Falla.RECHAZO);
        cobros.iniciar(venta(crearProducto("500"), "1", null));

        assertThat(logs.list).isNotEmpty();
        assertThat(logs.list).allSatisfy(evento -> assertThat(evento.getFormattedMessage()).doesNotContain(TOKEN));
    }

    @Test
    @DisplayName("sin la clave en esta PC no se puede cargar el token ni cobrar")
    void sinClave() {
        almacenClave.borrar();

        assertThatThrownBy(() -> configuracion.guardar(ConfiguracionMercadoPagoDto.builder()
                .externalPosId(CAJA_MP).habilitada(true).build(), "APP_USR-otro".toCharArray()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("clave");
        assertThatThrownBy(() -> cobros.iniciar(venta(crearProducto("100"), "1", null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("MERCADOPAGO_CLAVE_TOKEN");
    }

    @Test
    @DisplayName("una clave que no abre el token guardado se rechaza; descartando el token se puede empezar de nuevo")
    void claveDistinta() {
        assertThatThrownBy(() -> configuracion.guardarClaveEnEstaPc("otra-clave-distinta".toCharArray()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("no abre el Access Token");

        ConfiguracionMercadoPagoDto descartado = configuracion.descartarToken();
        assertThat(descartado.isTokenCargado()).isFalse();
        assertThat(descartado.isHabilitada()).isFalse();

        configuracion.guardarClaveEnEstaPc("otra-clave-distinta".toCharArray());
        configuracion.guardar(ConfiguracionMercadoPagoDto.builder().externalPosId(CAJA_MP).habilitada(true).build(),
                TOKEN.toCharArray());
        assertThat(vigente.credencial().accessToken()).isEqualTo(TOKEN);
    }

    @Test
    @DisplayName("la caja de Mercado Pago sólo admite letras y números, y para habilitar hace falta el token")
    void validacionesDeConfiguracion() {
        assertThatThrownBy(() -> configuracion.guardar(ConfiguracionMercadoPagoDto.builder()
                .externalPosId("CAJA 1").build(), null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("letras y números");
        assertThat(cajaEstaPc.leer()).contains(CAJA_MP);

        configuracion.descartarToken();
        assertThatThrownBy(() -> configuracion.guardar(ConfiguracionMercadoPagoDto.builder()
                .habilitada(true).build(), null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Access Token");
    }

    @Test
    @DisplayName("la caja de Mercado Pago es de cada PC: sin caja no se ofrece el QR y el reintento usa la del cobro")
    void cajaPorPc() {
        assertThat(jdbc.queryForObject("select count(*) from information_schema.columns "
                + "where table_name = 'configuracion_mercado_pago' and column_name = 'external_pos_id'",
                Integer.class)).isZero();
        assertThat(configuracion.obtener().getExternalPosId()).isEqualTo(CAJA_MP);

        // Otra PC, sin caja: el comercio sigue habilitado, pero en esta PC no se ofrece el QR.
        cajaEstaPc.guardar(null);
        assertThat(configuracion.obtener().isHabilitada()).isTrue();
        assertThat(configuracion.obtener().getExternalPosId()).isNull();
        assertThat(vigente.habilitada()).isFalse();
        assertThatThrownBy(() -> cobros.iniciar(venta(crearProducto("100"), "1", null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("caja de Mercado Pago");
        assertThat(mercadoPago.pedidos()).isEmpty();

        // Un cobro iniciado en CAJA_MP que se reintenta desde una PC con otra caja sigue en CAJA_MP.
        cajaEstaPc.guardar(CAJA_MP);
        mercadoPago.fallarProxima(Falla.SIN_CONEXION);
        CobroQrDto cobro = cobros.iniciar(venta(crearProducto("100"), "1", null));
        assertThat(cobro.getExternalPosId()).isEqualTo(CAJA_MP);

        cajaEstaPc.guardar("CAJA002");
        assertThat(cobros.actualizar(cobro.getId()).getEstado()).isEqualTo(EstadoCobroQr.ESPERANDO_PAGO);
        assertThat(mercadoPago.credenciales()).hasSize(2)
                .extracting(CredencialMercadoPago::externalPosId)
                .containsOnly(CAJA_MP);

        // Un cobro nuevo desde esa PC va a su propia caja.
        assertThat(cobros.iniciar(venta(crearProducto("100"), "1", null)).getExternalPosId()).isEqualTo("CAJA002");
    }

    @Test
    @DisplayName("configurar requiere MERCADO_PAGO_CONFIGURAR")
    void permisoDeConfiguracion() {
        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.VENTA_CREAR));

        assertThatThrownBy(() -> configuracion.obtener()).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> configuracion.guardar(ConfiguracionMercadoPagoDto.builder().build(), null))
                .isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> configuracion.probarConexion(null, TOKEN.toCharArray()))
                .isInstanceOf(AuthorizationException.class);
        assertThat(verificador.tokensUsados()).isEmpty();
    }

    // ------------------------------------------------------------------
    // Ambiente y prueba de conexión
    // ------------------------------------------------------------------

    @Test
    @DisplayName("el ambiente se guarda; para cambiarlo hay que cargar el Access Token del ambiente nuevo")
    void ambiente() {
        assertThat(configuracion.obtener().getAmbiente()).isEqualTo(AmbienteMercadoPago.PRUEBA);

        assertThatThrownBy(() -> configuracion.guardar(ConfiguracionMercadoPagoDto.builder()
                .ambiente(AmbienteMercadoPago.PRODUCCION).externalPosId(CAJA_MP).habilitada(true).build(), null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("cargue también el Access Token de producción");
        assertThat(configuracion.obtener().getAmbiente()).isEqualTo(AmbienteMercadoPago.PRUEBA);

        ConfiguracionMercadoPagoDto produccion = configuracion.guardar(ConfiguracionMercadoPagoDto.builder()
                .ambiente(AmbienteMercadoPago.PRODUCCION).externalPosId(CAJA_MP).habilitada(true).build(),
                "APP_USR-produccion".toCharArray());
        assertThat(produccion.getAmbiente()).isEqualTo(AmbienteMercadoPago.PRODUCCION);
        assertThat(vigente.credencial().accessToken()).isEqualTo("APP_USR-produccion");

        // Sin indicar el ambiente se conserva el guardado.
        assertThat(configuracion.guardar(ConfiguracionMercadoPagoDto.builder().externalPosId(CAJA_MP)
                .habilitada(true).build(), null).getAmbiente()).isEqualTo(AmbienteMercadoPago.PRODUCCION);
        assertThat(jdbc.queryForObject("select ambiente from configuracion_mercado_pago", String.class))
                .isEqualTo("PRODUCCION");
    }

    @Test
    @DisplayName("probar la conexión: token válido, ambiente que corresponde y caja existente, con su QR")
    void pruebaCorrecta() {
        verificador.cuenta(TOKEN, new VerificadorMercadoPago.Cuenta("123", "COMERCIO_PRUEBA", true));
        verificador.caja(TOKEN, new VerificadorMercadoPago.Caja("9", "Caja 1", CAJA_MP, "1", true, "https://qr/pdf"));

        // Sin token escrito, prueba el guardado (descifrado con la clave de esta PC).
        PruebaConexionMercadoPago prueba = configuracion.probarConexion(ConfiguracionMercadoPagoDto.builder()
                .ambiente(AmbienteMercadoPago.PRUEBA).externalPosId(CAJA_MP).build(), new char[0]);

        assertThat(prueba.exitosa()).isTrue();
        assertThat(prueba.pasos()).extracting(PruebaConexionMercadoPago.Paso::resultado)
                .containsExactly(Resultado.CORRECTO, Resultado.CORRECTO, Resultado.CORRECTO);
        assertThat(prueba.pasos().get(0).detalle()).contains("COMERCIO_PRUEBA");
        assertThat(prueba.pasos().get(2).detalle()).contains("Caja 1");
        assertThat(prueba.qrImprimir()).isEqualTo("https://qr/pdf");
        assertThat(verificador.tokensUsados()).containsExactly(TOKEN);
    }

    @Test
    @DisplayName("probar la conexión con un token escrito y todavía no guardado no cambia la configuración")
    void pruebaSinGuardar() {
        verificador.cuenta("APP_USR-nuevo", new VerificadorMercadoPago.Cuenta("5", "OTRA", false));
        verificador.caja("APP_USR-nuevo", new VerificadorMercadoPago.Caja("1", "Caja", "CAJA9", "1", true, null));

        PruebaConexionMercadoPago prueba = configuracion.probarConexion(ConfiguracionMercadoPagoDto.builder()
                .ambiente(AmbienteMercadoPago.PRODUCCION).externalPosId("CAJA9").build(),
                "APP_USR-nuevo".toCharArray());

        assertThat(prueba.exitosa()).isTrue();
        assertThat(verificador.tokensUsados()).containsExactly("APP_USR-nuevo");
        assertThat(configuracion.obtener().getAmbiente()).isEqualTo(AmbienteMercadoPago.PRUEBA);
        assertThat(configuracion.obtener().getExternalPosId()).isEqualTo(CAJA_MP);
        assertThat(vigente.credencial().accessToken()).isEqualTo(TOKEN);
    }

    @Test
    @DisplayName("un token inválido se informa al probar la conexión y lo demás queda sin verificar")
    void pruebaTokenInvalido() {
        PruebaConexionMercadoPago prueba = configuracion.probarConexion(ConfiguracionMercadoPagoDto.builder()
                .externalPosId(CAJA_MP).build(), "APP_USR-invalido".toCharArray());

        assertThat(prueba.exitosa()).isFalse();
        assertThat(prueba.primerError().nombre()).isEqualTo("Access Token");
        assertThat(prueba.primerError().detalle()).contains("rechazó las credenciales");
        assertThat(prueba.pasos()).extracting(PruebaConexionMercadoPago.Paso::resultado)
                .containsExactly(Resultado.ERROR, Resultado.SIN_VERIFICAR, Resultado.SIN_VERIFICAR);

        verificador.sinConexion(true);
        assertThat(configuracion.probarConexion(null, null).primerError().detalle()).contains("No se pudo conectar");
    }

    @Test
    @DisplayName("para sucursales y cajas se usa el token guardado, aunque esté deshabilitado y la PC no tenga caja")
    void credencialGuardada() {
        configuracion.guardar(ConfiguracionMercadoPagoDto.builder().habilitada(false).build(), null);

        assertThat(vigente.credencialGuardada().accessToken()).isEqualTo(TOKEN);
        assertThat(vigente.credencialGuardada().externalPosId()).isNull();

        almacenClave.borrar();
        assertThatThrownBy(() -> vigente.credencialGuardada())
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("clave");

        configuracion.descartarToken();
        assertThatThrownBy(() -> vigente.credencialGuardada())
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Falta cargar el Access Token");
    }

    @Test
    @DisplayName("una cuenta de prueba en producción es un error; una caja inexistente también")
    void pruebaAmbienteYCaja() {
        verificador.cuenta(TOKEN, new VerificadorMercadoPago.Cuenta("123", "COMERCIO_PRUEBA", true));

        PruebaConexionMercadoPago prueba = configuracion.probarConexion(ConfiguracionMercadoPagoDto.builder()
                .ambiente(AmbienteMercadoPago.PRODUCCION).externalPosId("NOEXISTE").build(), null);

        assertThat(prueba.pasos()).extracting(PruebaConexionMercadoPago.Paso::resultado)
                .containsExactly(Resultado.CORRECTO, Resultado.ERROR, Resultado.ERROR);
        assertThat(prueba.pasos().get(1).detalle()).contains("cuenta de prueba");
        assertThat(prueba.pasos().get(2).detalle()).contains("NOEXISTE");
        assertThat(prueba.qrImprimir()).isNull();

        // Una cuenta real en el ambiente de prueba: advertencia (los cobros serían reales).
        verificador.cuenta(TOKEN, new VerificadorMercadoPago.Cuenta("123", "COMERCIO", false));
        PruebaConexionMercadoPago real = configuracion.probarConexion(ConfiguracionMercadoPagoDto.builder()
                .ambiente(AmbienteMercadoPago.PRUEBA).externalPosId("").build(), null);
        assertThat(real.pasos().get(1).resultado()).isEqualTo(Resultado.ADVERTENCIA);
        assertThat(real.pasos().get(2).detalle()).contains("Falta indicar la caja");
    }

    @Test
    @DisplayName("sin token guardado ni escrito, o sin la clave en esta PC, la prueba lo informa")
    void pruebaSinToken() {
        almacenClave.borrar();

        assertThat(configuracion.probarConexion(null, null).primerError().detalle())
                .contains("no tiene la clave");

        configuracion.descartarToken();
        assertThat(configuracion.probarConexion(null, null).primerError().detalle())
                .contains("Falta cargar el Access Token");
        assertThat(verificador.tokensUsados()).isEmpty();
    }

    // ------------------------------------------------------------------
    // Inicio del cobro
    // ------------------------------------------------------------------

    @Test
    @DisplayName("el intento queda guardado antes de llamar a Mercado Pago, y la referencia es la clave de idempotencia")
    void intentoGuardadoAntesDeLlamar() {
        AtomicReference<Map<String, Object>> filaAlLlamar = new AtomicReference<>();
        mercadoPago.alCrear(pedido -> filaAlLlamar.set(jdbc.queryForMap(
                "select estado, order_id from cobros_qr where referencia = ?", pedido.referencia())));

        CobroQrDto cobro = cobros.iniciar(venta(crearProducto("1000"), "2", "150"));

        assertThat(filaAlLlamar.get()).containsEntry("estado", "CREANDO").containsEntry("order_id", null);

        PedidoOrder pedido = mercadoPago.pedidos().get(0);
        assertThat(pedido.referencia()).isEqualTo(cobro.getReferencia()).startsWith("GC-");
        assertThat(pedido.importe()).isEqualByComparingTo("1850.00");
        assertThat(pedido.vigencia()).isPositive();
        assertThat(mercadoPago.credenciales().get(0).externalPosId()).isEqualTo(CAJA_MP);

        assertThat(cobro.getEstado()).isEqualTo(EstadoCobroQr.ESPERANDO_PAGO);
        assertThat(cobro.getOrderId()).isNotBlank();
        assertThat(cobro.getImporte()).isEqualByComparingTo("1850.00");
        assertThat(cobro.getSubtotal()).isEqualByComparingTo("2000.00");
        assertThat(cobro.getDescuento()).isEqualByComparingTo("150.00");
        assertThat(cobro.getTipoComprobante()).isEqualTo(TipoComprobante.TICKET);
        assertThat(cobro.getCajaId()).isEqualTo(cajaId);
        assertThat(cobro.getUsuarioId()).isEqualTo(usuario.getId());
        assertThat(cobro.getVentaId()).isNull();
        assertThat(cobro.getVencimiento()).isAfter(LocalDateTime.now());
    }

    @Test
    @DisplayName("la promoción queda fija en el cobro aunque después se dé de baja")
    void promocionFija() {
        Long productoId = crearProducto("1000");
        Promocion promocion = transaccion.execute(status -> {
            Promocion p = Promocion.builder()
                    .nombre("Promo").tipo(TipoPromocion.PORCENTAJE).porcentaje(new BigDecimal("50"))
                    .producto(entityManager.find(Producto.class, productoId)).desde(LocalDate.now()).build();
            entityManager.persist(p);
            return p;
        });

        CobroQrDto cobro = cobros.iniciar(venta(productoId, "3", null));
        transaccion.executeWithoutResult(status ->
                entityManager.merge(promocion).setEstadoRegistro(EstadoRegistro.INACTIVO));

        CobroQrDto leido = cobros.obtener(cobro.getId());

        assertThat(leido.getImporte()).isEqualByComparingTo("1500.00");
        assertThat(leido.getDetalles()).singleElement().satisfies(renglon -> {
            assertThat(renglon.getPromocion()).isEqualTo("Promo");
            assertThat(renglon.getDescuentoPromocion()).isEqualByComparingTo("1500.00");
        });
    }

    @Test
    @DisplayName("los precios quedan fijos en el cobro aunque cambie el precio del producto")
    void preciosFijos() {
        Long productoId = crearProducto("1000");
        CobroQrDto cobro = cobros.iniciar(venta(productoId, "3", null));

        transaccion.executeWithoutResult(status ->
                entityManager.find(Producto.class, productoId).setPrecioVenta(new BigDecimal("1500.00")));

        CobroQrDto leido = cobros.obtener(cobro.getId());
        assertThat(leido.getImporte()).isEqualByComparingTo("3000.00");
        assertThat(leido.getDetalles()).singleElement().satisfies(renglon -> {
            assertThat(renglon.getProductoId()).isEqualTo(productoId);
            assertThat(renglon.getCantidad()).isEqualByComparingTo("3");
            assertThat(renglon.getPrecioUnitario()).isEqualByComparingTo("1000.00");
            assertThat(renglon.getSubtotal()).isEqualByComparingTo("3000.00");
        });
    }

    @Test
    @DisplayName("si se corta después de que Mercado Pago creó la order, reintentar no la duplica")
    void resultadoDesconocidoSinDuplicar() throws InterruptedException {
        mercadoPago.fallarProxima(Falla.CORTE_DESPUES_DE_PROCESAR);

        CobroQrDto cobro = cobros.iniciar(venta(crearProducto("700"), "1", null));

        assertThat(cobro.getEstado()).isEqualTo(EstadoCobroQr.RESULTADO_DESCONOCIDO);
        assertThat(cobro.getOrderId()).isNull();
        assertThat(cobro.getMensaje()).contains("no respondió");

        // El reintento tiene que ser el mismo pedido aunque pase el tiempo (misma clave de idempotencia).
        Thread.sleep(1100);
        CobroQrDto reintento = cobros.actualizar(cobro.getId());

        assertThat(reintento.getEstado()).isEqualTo(EstadoCobroQr.ESPERANDO_PAGO);
        assertThat(reintento.getOrderId()).isNotBlank();
        assertThat(reintento.getMensaje()).isNull();
        assertThat(mercadoPago.cantidadDeOrders()).isEqualTo(1);
        assertThat(mercadoPago.pedidos()).extracting(PedidoOrder::referencia)
                .containsExactly(cobro.getReferencia(), cobro.getReferencia());
        assertThat(mercadoPago.pedidos().get(1)).isEqualTo(mercadoPago.pedidos().get(0));
    }

    @Test
    @DisplayName("sin conexión el cobro queda con resultado desconocido y se crea al reintentar")
    void sinConexion() {
        mercadoPago.fallarProxima(Falla.SIN_CONEXION);

        CobroQrDto cobro = cobros.iniciar(venta(crearProducto("700"), "1", null));

        assertThat(cobro.getEstado()).isEqualTo(EstadoCobroQr.RESULTADO_DESCONOCIDO);
        assertThat(mercadoPago.cantidadDeOrders()).isZero();
        assertThat(cobros.actualizar(cobro.getId()).getEstado()).isEqualTo(EstadoCobroQr.ESPERANDO_PAGO);
    }

    @Test
    @DisplayName("si Mercado Pago rechaza el pedido el cobro queda en error y no se vuelve a enviar")
    void rechazo() {
        mercadoPago.fallarProxima(Falla.RECHAZO);

        CobroQrDto cobro = cobros.iniciar(venta(crearProducto("700"), "1", null));

        assertThat(cobro.getEstado()).isEqualTo(EstadoCobroQr.ERROR);
        assertThat(cobro.getMensaje()).contains("rechazó");
        assertThat(cobros.actualizar(cobro.getId()).getEstado()).isEqualTo(EstadoCobroQr.ERROR);
        assertThat(mercadoPago.pedidos()).hasSize(1);
    }

    @Test
    @DisplayName("un rechazo al reintentar no da por fallido un cobro de resultado desconocido")
    void rechazoAlReintentar() {
        mercadoPago.fallarProxima(Falla.SIN_CONEXION);
        CobroQrDto cobro = cobros.iniciar(venta(crearProducto("700"), "1", null));

        mercadoPago.fallarProxima(Falla.RECHAZO);
        CobroQrDto reintento = cobros.actualizar(cobro.getId());

        assertThat(reintento.getEstado()).isEqualTo(EstadoCobroQr.RESULTADO_DESCONOCIDO);
        assertThat(reintento.getMensaje()).contains("rechazó");
    }

    @Test
    @DisplayName("la forma de pago es Mercado Pago: otra se rechaza sin guardar nada")
    void otraFormaDePago() {
        VentaDto venta = venta(crearProducto("100"), "1", null);
        venta.setFormaPago(FormaPago.EFECTIVO);
        int antes = cantidadDeCobros();

        assertThatThrownBy(() -> cobros.iniciar(venta))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Mercado Pago");
        assertThat(cantidadDeCobros()).isEqualTo(antes);
        assertThat(mercadoPago.pedidos()).isEmpty();
    }

    @Test
    @DisplayName("una venta inválida o con total cero no inicia el cobro")
    void ventaInvalida() {
        int antes = cantidadDeCobros();
        VentaDto sinRenglones = VentaDto.builder().formaPago(FormaPago.MERCADO_PAGO).build();

        assertThatThrownBy(() -> cobros.iniciar(sinRenglones)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> cobros.iniciar(venta(crearProducto("100"), "1", "100")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("mayor que cero");
        assertThat(cantidadDeCobros()).isEqualTo(antes);
        assertThat(mercadoPago.pedidos()).isEmpty();
    }

    @Test
    @DisplayName("el QR del cobro se guarda al crear la order y se conserva al consultarla")
    void qrDelCobro() {
        CobroQrDto cobro = cobroEsperandoPago();

        assertThat(cobro.getQrData()).isEqualTo(ClienteMercadoPagoSimulado.qrData(cobro.getOrderId()));

        // La consulta no trae el QR: el guardado no se pierde.
        CobroQrDto consultado = cobros.actualizar(cobro.getId());
        assertThat(consultado.getQrData()).isEqualTo(cobro.getQrData());
        assertThat(cobros.obtener(cobro.getId()).getQrData()).isEqualTo(cobro.getQrData());
    }

    @Test
    @DisplayName("sin stock suficiente no se inicia el cobro ni se llama a Mercado Pago")
    void sinStock() {
        int antes = cantidadDeCobros();
        Long sinStock = transaccion.execute(status -> {
            Producto producto = Producto.builder()
                    .codigo("S" + sufijo + SECUENCIA.incrementAndGet()).nombre("Sin stock " + sufijo)
                    .unidadMedida(UnidadMedida.UNIDAD)
                    .precioVenta(new BigDecimal("100"))
                    .manejaStock(true)
                    .categoria(entityManager.merge(categoria))
                    .marca(entityManager.merge(marca))
                    .proveedor(entityManager.merge(proveedor))
                    .build();
            entityManager.persist(producto);
            return producto.getId();
        });

        assertThatThrownBy(() -> cobros.iniciar(venta(sinStock, "1", null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Stock insuficiente");
        assertThat(cantidadDeCobros()).isEqualTo(antes);
        assertThat(mercadoPago.pedidos()).isEmpty();
    }

    @Test
    @DisplayName("disponible() indica si esta PC puede cobrar con QR")
    void disponible() {
        assertThat(cobros.disponible()).isTrue();

        cajaEstaPc.guardar(null);
        assertThat(cobros.disponible()).isFalse();
    }

    @Test
    @DisplayName("sin caja abierta no se cobra si la configuración exige caja")
    void sinCaja() {
        Usuario sinCaja = transaccion.execute(status -> {
            Usuario u = Usuario.builder()
                    .usuario("sincaja" + sufijo).password("x").nombre("Luis").apellido("Gómez")
                    .empresa(entityManager.merge(usuario).getEmpresa())
                    .rol(entityManager.merge(usuario).getRol())
                    .tipoDocumento(TipoDocumento.DNI).documento("9" + sufijo)
                    .build();
            entityManager.persist(u);
            return u;
        });
        sesionUsuario.iniciarSesion(sinCaja, EnumSet.allOf(PermisoCodigo.class));

        assertThatThrownBy(() -> cobros.iniciar(venta(crearProducto("100"), "1", null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("caja abierta");
    }

    @Test
    @DisplayName("sin el módulo de la licencia o deshabilitado no se cobra con QR")
    void sinModuloODeshabilitado() {
        modulos.cobroQr(false);
        assertThat(vigente.habilitada()).isFalse();
        assertThatThrownBy(() -> cobros.iniciar(venta(crearProducto("100"), "1", null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("licencia");

        modulos.cobroQr(true);
        configuracion.guardar(ConfiguracionMercadoPagoDto.builder().externalPosId(CAJA_MP).habilitada(false).build(),
                null);
        assertThat(vigente.habilitada()).isFalse();
        assertThatThrownBy(() -> cobros.iniciar(venta(crearProducto("100"), "1", null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("no están habilitados");
        assertThat(mercadoPago.pedidos()).isEmpty();
    }

    @Test
    @DisplayName("cobrar requiere VENTA_CREAR")
    void permisoDeCobro() {
        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.VENTA_VER));

        assertThatThrownBy(() -> cobros.iniciar(venta(crearProducto("100"), "1", null)))
                .isInstanceOf(AuthorizationException.class);
    }

    // ------------------------------------------------------------------
    // Seguimiento
    // ------------------------------------------------------------------

    @Test
    @DisplayName("al pagarse queda acreditado con la fecha de acreditación")
    void acreditacion() {
        CobroQrDto cobro = cobroAcreditado();

        assertThat(cobro.getFechaAcreditacion()).isNotNull();
        assertThat(cobro.getEstadoMercadoPago()).isEqualTo("processed/accredited");
        // Ya no cambia: no se vuelve a consultar ni pasa a otro estado.
        assertThat(cobros.actualizar(cobro.getId()).getEstado()).isEqualTo(EstadoCobroQr.ACREDITADO);
    }

    @Test
    @DisplayName("un pago por otro importe no se acredita")
    void importeDistinto() {
        CobroQrDto cobro = cobroEsperandoPago();
        mercadoPago.pagarConImporte(cobro.getOrderId(), new BigDecimal("1.00"));

        CobroQrDto actualizado = cobros.actualizar(cobro.getId());

        assertThat(actualizado.getEstado()).isEqualTo(EstadoCobroQr.ESPERANDO_PAGO);
        assertThat(actualizado.getMensaje()).contains("informa un pago de").contains("Revise el cobro");
        assertThat(actualizado.getFechaAcreditacion()).isNull();
    }

    @Test
    @DisplayName("un cobro vencido en Mercado Pago queda vencido")
    void vencido() {
        CobroQrDto cobro = cobroEsperandoPago();
        mercadoPago.vencer(cobro.getOrderId());

        assertThat(cobros.actualizar(cobro.getId()).getEstado()).isEqualTo(EstadoCobroQr.VENCIDO);
    }

    @Test
    @DisplayName("si falla la consulta el cobro conserva su estado y guarda el mensaje")
    void consultaFallida() {
        CobroQrDto cobro = cobroEsperandoPago();
        mercadoPago.fallarProxima(Falla.SIN_CONEXION);

        CobroQrDto actualizado = cobros.actualizar(cobro.getId());

        assertThat(actualizado.getEstado()).isEqualTo(EstadoCobroQr.ESPERANDO_PAGO);
        assertThat(actualizado.getMensaje()).contains("Sin conexión");
    }

    @Test
    @DisplayName("cancelar un cobro que espera el pago lo deja cancelado; no se cancela dos veces")
    void cancelar() {
        CobroQrDto cobro = cobroEsperandoPago();

        assertThat(cobros.cancelar(cobro.getId()).getEstado()).isEqualTo(EstadoCobroQr.CANCELADO);
        assertThatThrownBy(() -> cobros.cancelar(cobro.getId()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("cancelado");
    }

    @Test
    @DisplayName("si la cancelación no se confirma el cobro sigue esperando el pago")
    void cancelacionSinConfirmar() {
        CobroQrDto cobro = cobroEsperandoPago();
        mercadoPago.fallarProxima(Falla.SIN_CONEXION);

        CobroQrDto resultado = cobros.cancelar(cobro.getId());

        assertThat(resultado.getEstado()).isEqualTo(EstadoCobroQr.ESPERANDO_PAGO);
        assertThat(resultado.getMensaje()).isNotBlank();
    }

    @Test
    @DisplayName("no se cancela un cobro del que no se sabe si Mercado Pago lo creó")
    void cancelarSinOrder() {
        mercadoPago.fallarProxima(Falla.SIN_CONEXION);
        CobroQrDto cobro = cobros.iniciar(venta(crearProducto("700"), "1", null));

        assertThatThrownBy(() -> cobros.cancelar(cobro.getId()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Todavía no se sabe");
    }

    // ------------------------------------------------------------------
    // Una referencia, un cobro, una venta
    // ------------------------------------------------------------------

    @Test
    @DisplayName("un cobro acreditado genera una sola venta")
    void unaSolaVenta() {
        CobroQrDto cobro = cobroAcreditado();
        Long primera = crearVenta();
        Long segunda = crearVenta();

        transaccion.executeWithoutResult(status -> cobros.vincularVenta(cobro.getId(), primera));

        assertThatThrownBy(() -> transaccion.executeWithoutResult(status ->
                cobros.vincularVenta(cobro.getId(), segunda)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("ya tiene una venta");
        assertThat(cobros.obtener(cobro.getId()).getVentaId()).isEqualTo(primera);
    }

    @Test
    @DisplayName("sólo se registra la venta de un cobro acreditado, y dentro de una transacción")
    void ventaSoloAcreditado() {
        CobroQrDto esperando = cobroEsperandoPago();
        Long venta = crearVenta();

        assertThatThrownBy(() -> transaccion.executeWithoutResult(status ->
                cobros.vincularVenta(esperando.getId(), venta)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("no está acreditado");
        assertThatThrownBy(() -> cobros.vincularVenta(esperando.getId(), venta))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    @DisplayName("una venta no puede quedar asociada a dos cobros")
    void ventaConDosCobros() {
        CobroQrDto uno = cobroAcreditado();
        CobroQrDto otro = cobroAcreditado();
        Long venta = crearVenta();

        transaccion.executeWithoutResult(status -> cobros.vincularVenta(uno.getId(), venta));

        assertThatThrownBy(() -> transaccion.executeWithoutResult(status -> cobros.vincularVenta(otro.getId(), venta)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("una referencia no puede crear dos cobros, ni una order quedar en dos cobros")
    void referenciaYOrderUnicas() {
        CobroQrDto cobro = cobroEsperandoPago();
        String copia = "insert into cobros_qr (estado_registro, fecha_creacion, fecha_modificacion, referencia, "
                + "order_id, external_pos_id, estado, importe, vencimiento, usuario_id, tipo_comprobante, subtotal, "
                + "descuento) "
                + "select estado_registro, now(), now(), ?, ?, external_pos_id, estado, importe, vencimiento, usuario_id, "
                + "tipo_comprobante, subtotal, descuento from cobros_qr where id = ?";

        assertThatThrownBy(() -> jdbc.update(copia, cobro.getReferencia(), "OTRA-ORDER", cobro.getId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_cobros_qr_referencia");
        assertThatThrownBy(() -> jdbc.update(copia, "GC-otra-referencia", cobro.getOrderId(), cobro.getId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_cobros_qr_order");
    }

    // ------------------------------------------------------------------
    // Recuperación de cobros pendientes o sin venta (COM50)
    // ------------------------------------------------------------------

    private CobroQrDto sinResolver(Long cobroId) {
        return cobros.listarSinResolver().stream()
                .filter(c -> c.getId().equals(cobroId))
                .findFirst()
                .orElse(null);
    }

    private void vencer(Long cobroId) {
        jdbc.update("update cobros_qr set vencimiento = now() - interval '1 hour' where id = ?", cobroId);
    }

    @Test
    @DisplayName("la lista de sin resolver tiene los pendientes y los pagados sin venta, con cajero y caja")
    void listaSinResolver() {
        CobroQrDto esperando = cobroEsperandoPago();
        CobroQrDto pagado = cobroAcreditado();
        CobroQrDto conVenta = cobroAcreditado();
        Long venta = crearVenta();
        transaccion.executeWithoutResult(status -> cobros.vincularVenta(conVenta.getId(), venta));
        CobroQrDto cancelado = cobroEsperandoPago();
        cobros.cancelar(cancelado.getId());

        assertThat(sinResolver(esperando.getId())).isNotNull();
        assertThat(sinResolver(pagado.getId())).satisfies(c -> {
            assertThat(c.getEstado()).isEqualTo(EstadoCobroQr.ACREDITADO);
            assertThat(c.getUsuarioNombre()).isEqualTo("Ana Pérez");
            assertThat(c.getCajaId()).isEqualTo(cajaId);
            assertThat(c.getCajaAbierta()).isTrue();
        });
        assertThat(sinResolver(conVenta.getId())).isNull();
        assertThat(sinResolver(cancelado.getId())).isNull();
    }

    @Test
    @DisplayName("si se cerró la aplicación durante la espera y el cliente pagó, la recuperación lo encuentra")
    void pagoConLaAplicacionCerrada() {
        CobroQrDto cobro = cobroEsperandoPago();
        // La ventana "Esperando pago" se cerró con la aplicación: nadie lo sigue.
        mercadoPago.pagar(cobro.getOrderId());

        List<CobroQrDto> lista = cobros.actualizarPendientes(List.of());

        assertThat(lista).filteredOn(c -> c.getId().equals(cobro.getId())).singleElement()
                .satisfies(c -> {
                    assertThat(c.getEstado()).isEqualTo(EstadoCobroQr.ACREDITADO);
                    assertThat(c.getVentaId()).isNull();
                });
    }

    @Test
    @DisplayName("la recuperación no consulta los cobros que sigue esta PC ni reenvía los que no se sabe si se crearon")
    void recuperacionSinDuplicar() {
        CobroQrDto siguiendo = cobroEsperandoPago();
        mercadoPago.fallarProxima(Falla.SIN_CONEXION);
        CobroQrDto desconocido = cobros.iniciar(venta(crearProducto("300"), "1", null));
        assertThat(desconocido.getEstado()).isEqualTo(EstadoCobroQr.RESULTADO_DESCONOCIDO);
        int pedidos = mercadoPago.pedidos().size();
        mercadoPago.pagar(siguiendo.getOrderId());

        List<CobroQrDto> lista = cobros.actualizarPendientes(List.of(siguiendo.getId()));

        assertThat(lista).filteredOn(c -> c.getId().equals(siguiendo.getId())).singleElement()
                .satisfies(c -> assertThat(c.getEstado()).isEqualTo(EstadoCobroQr.ESPERANDO_PAGO));
        assertThat(mercadoPago.pedidos()).hasSize(pedidos);
        assertThat(sinResolver(desconocido.getId()).getEstado()).isEqualTo(EstadoCobroQr.RESULTADO_DESCONOCIDO);
    }

    @Test
    @DisplayName("una PC sin la clave del token no consulta pero lista; otra PC sin caja ni cobros habilitados resuelve")
    void recuperacionDesdeOtraPc() {
        CobroQrDto cobro = cobroEsperandoPago();
        mercadoPago.pagar(cobro.getOrderId());

        almacenClave.borrar();
        long consultas = mercadoPago.consultas();
        assertThat(cobros.actualizarPendientes(List.of())).filteredOn(c -> c.getId().equals(cobro.getId()))
                .singleElement().satisfies(c -> assertThat(c.getEstado()).isEqualTo(EstadoCobroQr.ESPERANDO_PAGO));
        assertThat(mercadoPago.consultas()).isEqualTo(consultas);

        // PC de administración: con la clave, sin caja de Mercado Pago y con los cobros deshabilitados.
        configuracion.guardarClaveEnEstaPc(CLAVE.toCharArray());
        configuracion.guardar(ConfiguracionMercadoPagoDto.builder().externalPosId(null).habilitada(false).build(),
                null);
        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.COBRO_QR_RESOLVER));

        assertThat(cobros.actualizar(cobro.getId()).getEstado()).isEqualTo(EstadoCobroQr.ACREDITADO);
    }

    @Test
    @DisplayName("reembolsar un cobro pagado sin venta lo deja reembolsado y ya no se le puede registrar la venta")
    void reembolso() {
        CobroQrDto cobro = cobroAcreditado();

        CobroQrDto reembolsado = cobros.reembolsar(cobro.getId());

        assertThat(reembolsado.getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSADO);
        assertThat(mercadoPago.reembolsos()).singleElement().asString().startsWith("GC-R-");
        assertThat(sinResolver(cobro.getId())).isNull();
        Long venta = crearVenta();
        assertThatThrownBy(() -> transaccion.executeWithoutResult(status ->
                cobros.vincularVenta(cobro.getId(), venta)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> cobros.reembolsar(cobro.getId()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("reembolsado");
    }

    @Test
    @DisplayName("no se reembolsa un cobro con venta (se devuelve al anular la venta) ni uno sin pagar")
    void reembolsoNoCorresponde() {
        CobroQrDto conVenta = cobroAcreditado();
        Long venta = crearVenta();
        transaccion.executeWithoutResult(status -> cobros.vincularVenta(conVenta.getId(), venta));
        CobroQrDto esperando = cobroEsperandoPago();

        assertThatThrownBy(() -> cobros.reembolsar(conVenta.getId()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("anular");
        assertThatThrownBy(() -> cobros.reembolsar(esperando.getId()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("esperando pago");
        assertThat(mercadoPago.reembolsos()).isEmpty();
    }

    @Test
    @DisplayName("si Mercado Pago rechaza el reembolso el cobro vuelve a estar pagado sin venta, con el motivo")
    void reembolsoRechazado() {
        CobroQrDto cobro = cobroAcreditado();
        mercadoPago.fallarProxima(Falla.RECHAZO);

        CobroQrDto resultado = cobros.reembolsar(cobro.getId());

        assertThat(resultado.getEstado()).isEqualTo(EstadoCobroQr.ACREDITADO);
        assertThat(resultado.getMensaje()).contains("no hizo el reembolso");
        assertThat(jdbc.queryForObject("select clave_reembolso from cobros_qr where id = ?", String.class,
                cobro.getId())).isNull();

        // El próximo intento es un pedido nuevo.
        assertThat(cobros.reembolsar(cobro.getId()).getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSADO);
        assertThat(mercadoPago.reembolsos()).hasSize(2).doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("un reembolso sin respuesta queda en proceso, no se le registra la venta y el reintento repite la clave")
    void reembolsoSinRespuesta() {
        CobroQrDto cobro = cobroAcreditado();
        mercadoPago.fallarProxima(Falla.SIN_CONEXION);

        CobroQrDto enProceso = cobros.reembolsar(cobro.getId());

        assertThat(enProceso.getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSO_EN_PROCESO);
        assertThat(enProceso.getMensaje()).contains("Vuelva a pedirlo");

        // Recién pedido: aunque Mercado Pago todavía no lo muestre, no vuelve a "pagado sin venta".
        assertThat(cobros.actualizar(cobro.getId()).getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSO_EN_PROCESO);
        Long venta = crearVenta();
        assertThatThrownBy(() -> transaccion.executeWithoutResult(status ->
                cobros.vincularVenta(cobro.getId(), venta)))
                .isInstanceOf(BusinessException.class);

        assertThat(cobros.reembolsar(cobro.getId()).getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSADO);
        assertThat(mercadoPago.reembolsos()).hasSize(2).containsOnly(mercadoPago.reembolsos().get(0));
        assertThat(mercadoPago.reembolsosHechos()).isEqualTo(1);
    }

    @Test
    @DisplayName("pasado el margen, si Mercado Pago no muestra el reembolso el cobro vuelve a pagado sin venta")
    void reembolsoQueNoLlego() {
        CobroQrDto cobro = cobroAcreditado();
        mercadoPago.fallarProxima(Falla.SIN_CONEXION);
        cobros.reembolsar(cobro.getId());
        jdbc.update("update cobros_qr set fecha_pedido_reembolso = now() - interval '10 minutes' where id = ?",
                cobro.getId());

        List<CobroQrDto> lista = cobros.actualizarPendientes(List.of());

        assertThat(lista).filteredOn(c -> c.getId().equals(cobro.getId())).singleElement().satisfies(c -> {
            assertThat(c.getEstado()).isEqualTo(EstadoCobroQr.ACREDITADO);
            assertThat(c.getMensaje()).contains("no hizo el reembolso");
        });
        assertThat(jdbc.queryForObject("select clave_reembolso from cobros_qr where id = ?", String.class,
                cobro.getId())).isNull();
    }

    @Test
    @DisplayName("dos reembolsos simultáneos del mismo cobro piden un solo reembolso")
    void reembolsoSimultaneo() throws Exception {
        CobroQrDto cobro = cobroAcreditado();
        java.util.concurrent.CountDownLatch largada = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);

        try {
            List<java.util.concurrent.Future<Boolean>> intentos = new java.util.ArrayList<>();
            for (int i = 0; i < 2; i++) {
                intentos.add(pool.submit(() -> {
                    largada.await();
                    try {
                        cobros.reembolsar(cobro.getId());
                        return true;
                    } catch (BusinessException e) {
                        return false;
                    }
                }));
            }
            largada.countDown();

            for (java.util.concurrent.Future<Boolean> intento : intentos) {
                intento.get(30, java.util.concurrent.TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(mercadoPago.reembolsosHechos()).isEqualTo(1);
        assertThat(cobros.obtener(cobro.getId()).getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSADO);
    }

    @Test
    @DisplayName("reembolsar y descartar requieren COBRO_QR_RESOLVER; consultar alcanza con él")
    void permisosDeResolucion() {
        CobroQrDto cobro = cobroAcreditado();

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.VENTA_CREAR));
        assertThatThrownBy(() -> cobros.reembolsar(cobro.getId())).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> cobros.descartar(cobro.getId())).isInstanceOf(AuthorizationException.class);

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.VENTA_VER));
        assertThatThrownBy(() -> cobros.listarSinResolver()).isInstanceOf(AuthorizationException.class);

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.COBRO_QR_RESOLVER));
        assertThat(cobros.actualizar(cobro.getId()).getEstado()).isEqualTo(EstadoCobroQr.ACREDITADO);
        assertThat(sinResolver(cobro.getId())).isNotNull();
    }

    @Test
    @DisplayName("un cobro del que no se sabe si se creó se descarta recién vencido, y queda con quién lo descartó")
    void descartar() {
        mercadoPago.fallarProxima(Falla.SIN_CONEXION);
        CobroQrDto cobro = cobros.iniciar(venta(crearProducto("450"), "1", null));

        assertThatThrownBy(() -> cobros.descartar(cobro.getId()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("todavía no venció");

        vencer(cobro.getId());
        CobroQrDto descartado = cobros.descartar(cobro.getId());

        assertThat(descartado.getEstado()).isEqualTo(EstadoCobroQr.ERROR);
        assertThat(descartado.getMensaje()).contains("Descartado por Ana Pérez");
        assertThat(sinResolver(cobro.getId())).isNull();

        CobroQrDto esperando = cobroEsperandoPago();
        vencer(esperando.getId());
        assertThatThrownBy(() -> cobros.descartar(esperando.getId()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Sólo se descarta");
    }

    // ------------------------------------------------------------------
    // Reembolso al anular la venta (COM51)
    // ------------------------------------------------------------------

    /** Un cobro acreditado con su venta registrada. */
    private CobroQrDto cobroConVenta() {
        CobroQrDto cobro = cobroAcreditado();
        Long venta = crearVenta();
        transaccion.executeWithoutResult(status -> cobros.vincularVenta(cobro.getId(), venta));
        return cobros.obtener(cobro.getId());
    }

    /**
     * Lo que deja {@code VentaService.anular} en la base: la venta anulada y, en
     * la misma transacción, el reembolso pedido (en proceso, con su clave),
     * sin llamar a Mercado Pago.
     *
     * @return la clave de idempotencia del reembolso
     */
    private String anularVenta(CobroQrDto cobro) {
        String clave = CobroQrServiceImpl.PREFIJO_REEMBOLSO + java.util.UUID.randomUUID();
        int pedidos = mercadoPago.reembolsos().size();
        transaccion.executeWithoutResult(status -> {
            jdbc.update("update ventas set estado_venta = 'ANULADA', fecha_anulacion = now(), "
                    + "motivo_anulacion = 'Devolución', usuario_anulacion_id = ? where id = ?",
                    usuario.getId(), cobro.getVentaId());
            assertThat(cobroRepository.marcarReembolsoEnProceso(cobro.getId(), clave, LocalDateTime.now()))
                    .isEqualTo(1);
        });
        assertThat(mercadoPago.reembolsos()).hasSize(pedidos);
        return clave;
    }

    @Test
    @DisplayName("el reembolso de una venta anulada se envía con la clave que guardó la anulación y la deja reembolsada")
    void reembolsoDeVentaAnulada() {
        CobroQrDto cobro = cobroConVenta();
        String clave = anularVenta(cobro);

        assertThat(sinResolver(cobro.getId())).isNotNull()
                .satisfies(c -> assertThat(c.getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSO_EN_PROCESO));

        CobroQrDto reembolsado = cobros.reembolsar(cobro.getId());

        assertThat(reembolsado.getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSADO);
        assertThat(reembolsado.isVentaAnulada()).isTrue();
        assertThat(reembolsado.getVentaId()).isEqualTo(cobro.getVentaId());
        assertThat(mercadoPago.reembolsos()).containsExactly(clave);
        assertThat(mercadoPago.reembolsosHechos()).isEqualTo(1);
        assertThat(sinResolver(cobro.getId())).isNull();
        assertThatThrownBy(() -> cobros.reembolsar(cobro.getId()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("reembolsado");
    }

    @Test
    @DisplayName("un reembolso rechazado de una venta anulada queda visible como pendiente y el reintento es un pedido nuevo")
    void reembolsoDeVentaAnuladaRechazado() {
        CobroQrDto cobro = cobroConVenta();
        anularVenta(cobro);
        mercadoPago.fallarProxima(Falla.RECHAZO);

        CobroQrDto rechazado = cobros.reembolsar(cobro.getId());

        assertThat(rechazado.getEstado()).isEqualTo(EstadoCobroQr.ACREDITADO);
        assertThat(rechazado.getMensaje()).contains("no hizo el reembolso");
        assertThat(jdbc.queryForObject("select clave_reembolso from cobros_qr where id = ?", String.class,
                cobro.getId())).isNull();

        // No se muestra como reembolsado ni desaparece: sigue sin resolver, como venta anulada sin reembolsar.
        CobroQrDto pendiente = sinResolver(cobro.getId());
        assertThat(pendiente).isNotNull();
        assertThat(pendiente.isVentaAnulada()).isTrue();
        assertThat(CobroQrFormato.situacion(pendiente, LocalDateTime.now()))
                .isEqualTo(CobroQrFormato.Situacion.REEMBOLSO_PENDIENTE);
        assertThat(CobroQrFormato.puedeReembolsar(pendiente)).isTrue();
        assertThat(CobroQrFormato.puedeRegistrarVenta(pendiente)).isFalse();
        Long otraVenta = crearVenta();
        assertThatThrownBy(() -> transaccion.executeWithoutResult(status ->
                cobros.vincularVenta(cobro.getId(), otraVenta)))
                .isInstanceOf(BusinessException.class);

        assertThat(cobros.reembolsar(cobro.getId()).getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSADO);
        assertThat(mercadoPago.reembolsos()).hasSize(2).doesNotHaveDuplicates();
        assertThat(mercadoPago.reembolsosHechos()).isEqualTo(1);
    }

    @Test
    @DisplayName("si se corta la conexión al reembolsar una venta anulada, queda en proceso y nunca se reembolsa dos veces")
    void reembolsoDeVentaAnuladaSinConexion() {
        // Corte antes de llegar a Mercado Pago: el reintento repite el mismo pedido.
        CobroQrDto antes = cobroConVenta();
        String clave = anularVenta(antes);
        mercadoPago.fallarProxima(Falla.SIN_CONEXION);

        CobroQrDto enProceso = cobros.reembolsar(antes.getId());

        assertThat(enProceso.getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSO_EN_PROCESO);
        assertThat(enProceso.getMensaje()).contains("Vuelva a pedirlo");
        assertThat(cobros.reembolsar(antes.getId()).getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSADO);
        assertThat(mercadoPago.reembolsos()).containsExactly(clave, clave);

        // Corte después de que Mercado Pago lo procesó: la consulta lo confirma, sin otro pedido.
        CobroQrDto despues = cobroConVenta();
        anularVenta(despues);
        mercadoPago.fallarProxima(Falla.CORTE_DESPUES_DE_PROCESAR);

        assertThat(cobros.reembolsar(despues.getId()).getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSO_EN_PROCESO);
        int pedidos = mercadoPago.reembolsos().size();

        assertThat(cobros.actualizarPendientes(List.of())).noneMatch(c -> c.getId().equals(despues.getId()));
        assertThat(cobros.obtener(despues.getId()).getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSADO);
        assertThat(mercadoPago.reembolsos()).hasSize(pedidos);
        assertThat(mercadoPago.reembolsosHechos()).isEqualTo(2);
    }

    @Test
    @DisplayName("un reembolso que Mercado Pago deja en proceso no se muestra como reembolsado hasta que lo confirma")
    void reembolsoDeVentaAnuladaEnProceso() {
        CobroQrDto cobro = cobroConVenta();
        anularVenta(cobro);
        mercadoPago.reembolsoEnProceso(true);

        assertThat(cobros.reembolsar(cobro.getId()).getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSO_EN_PROCESO);

        // La recuperación lo sigue consultando mientras Mercado Pago no lo confirma.
        assertThat(cobros.actualizarPendientes(List.of())).filteredOn(c -> c.getId().equals(cobro.getId()))
                .singleElement()
                .satisfies(c -> assertThat(c.getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSO_EN_PROCESO));
        // Repetirlo es el mismo pedido.
        assertThat(cobros.reembolsar(cobro.getId()).getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSO_EN_PROCESO);

        mercadoPago.confirmarReembolso(cobro.getOrderId());

        assertThat(cobros.actualizarPendientes(List.of())).noneMatch(c -> c.getId().equals(cobro.getId()));
        assertThat(cobros.obtener(cobro.getId()).getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSADO);
        assertThat(mercadoPago.reembolsosHechos()).isEqualTo(1);
    }

    @Test
    @DisplayName("un reembolso pedido al anular que nunca llegó a Mercado Pago vuelve a quedar pendiente, visible")
    void reembolsoDeVentaAnuladaNoEnviado() {
        CobroQrDto cobro = cobroConVenta();
        anularVenta(cobro);
        jdbc.update("update cobros_qr set fecha_pedido_reembolso = now() - interval '10 minutes' where id = ?",
                cobro.getId());

        assertThat(cobros.actualizarPendientes(List.of())).filteredOn(c -> c.getId().equals(cobro.getId()))
                .singleElement().satisfies(c -> {
                    assertThat(c.getEstado()).isEqualTo(EstadoCobroQr.ACREDITADO);
                    assertThat(c.isVentaAnulada()).isTrue();
                    assertThat(c.getMensaje()).contains("la venta está anulada");
                });

        assertThat(cobros.reembolsar(cobro.getId()).getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSADO);
        assertThat(mercadoPago.reembolsosHechos()).isEqualTo(1);
    }

    @Test
    @DisplayName("dos PC que reintentan a la vez el reembolso de una venta anulada piden un solo reembolso")
    void reembolsoDeVentaAnuladaSimultaneo() throws Exception {
        CobroQrDto cobro = cobroConVenta();
        mercadoPago.fallarProxima(Falla.RECHAZO);
        anularVenta(cobro);
        cobros.reembolsar(cobro.getId()); // rechazado: queda pendiente, sin clave

        java.util.concurrent.CountDownLatch largada = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);

        try {
            List<java.util.concurrent.Future<?>> intentos = new java.util.ArrayList<>();
            for (int i = 0; i < 2; i++) {
                intentos.add(pool.submit(() -> {
                    largada.await();
                    try {
                        cobros.reembolsar(cobro.getId());
                    } catch (BusinessException e) {
                        // La otra PC lo marcó primero.
                    }
                    return null;
                }));
            }
            largada.countDown();

            for (java.util.concurrent.Future<?> intento : intentos) {
                intento.get(30, java.util.concurrent.TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(mercadoPago.reembolsosHechos()).isEqualTo(1);
        assertThat(cobros.obtener(cobro.getId()).getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSADO);
    }

    @Test
    @DisplayName("quien puede anular ventas reembolsa una venta anulada, pero no un cobro sin venta")
    void permisoDeReembolsoDeVentaAnulada() {
        CobroQrDto anulada = cobroConVenta();
        anularVenta(anulada);
        CobroQrDto sinVenta = cobroAcreditado();

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.VENTA_CREAR, PermisoCodigo.VENTA_VER));
        assertThatThrownBy(() -> cobros.reembolsar(anulada.getId())).isInstanceOf(AuthorizationException.class);

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.VENTA_ANULAR));
        assertThatThrownBy(() -> cobros.reembolsar(sinVenta.getId())).isInstanceOf(AuthorizationException.class);
        assertThat(cobros.reembolsar(anulada.getId()).getEstado()).isEqualTo(EstadoCobroQr.REEMBOLSADO);
        assertThat(mercadoPago.reembolsosHechos()).isEqualTo(1);
    }

}
