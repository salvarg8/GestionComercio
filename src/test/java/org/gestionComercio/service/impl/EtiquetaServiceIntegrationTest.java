package org.gestionComercio.service.impl;

import jakarta.persistence.EntityManager;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.gestionComercio.config.AuditorProvider;
import org.gestionComercio.config.JpaAuditingConfig;
import org.gestionComercio.dto.etiqueta.EtiquetasGeneradas;
import org.gestionComercio.dto.etiqueta.FormatoEtiquetaDto;
import org.gestionComercio.dto.etiqueta.PropuestaEtiquetas;
import org.gestionComercio.dto.etiqueta.SolicitudEtiquetas;
import org.gestionComercio.dto.producto.ProductoDto;
import org.gestionComercio.entity.ActualizacionPrecio;
import org.gestionComercio.entity.ActualizacionPrecioDetalle;
import org.gestionComercio.entity.Categoria;
import org.gestionComercio.entity.Compra;
import org.gestionComercio.entity.DetalleCompra;
import org.gestionComercio.entity.Empresa;
import org.gestionComercio.entity.FormatoEtiqueta;
import org.gestionComercio.entity.ListaPrecio;
import org.gestionComercio.entity.Marca;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.entity.Proveedor;
import org.gestionComercio.entity.Rol;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.CodigoFaltante;
import org.gestionComercio.enums.CondicionIVA;
import org.gestionComercio.enums.EstadoCompra;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.FiltroEstado;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.PrecioActualizado;
import org.gestionComercio.enums.Redondeo;
import org.gestionComercio.enums.TipoDocumento;
import org.gestionComercio.enums.TipoEtiqueta;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.etiqueta.CodigoBarras;
import org.gestionComercio.exception.AuthorizationException;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.EntityNotFoundException;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.mapper.ConfiguracionMapperImpl;
import org.gestionComercio.mapper.FormatoEtiquetaMapperImpl;
import org.gestionComercio.mapper.ProductoMapperImpl;
import org.gestionComercio.precio.PreciosVigentes;
import org.gestionComercio.repository.ProductoRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.EtiquetaService;
import org.gestionComercio.service.FormatoEtiquetaService;
import org.gestionComercio.support.LectorCodigoBarras;
import org.gestionComercio.support.PostgresTestcontainersConfig;
import org.gestionComercio.validation.FormatoEtiquetaValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Etiquetas contra un PostgreSQL real: formatos predefinidos de la migración,
 * asignación de EAN-13 internos sin repetir ni reemplazar códigos, y que el
 * punto de venta encuentre el producto por el código impreso.
 */
@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.show-sql=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({
        PostgresTestcontainersConfig.class,
        EtiquetaServiceImpl.class,
        PreciosVigentes.class,
        ConfiguracionServiceImpl.class,
        ConfiguracionMapperImpl.class,
        FormatoEtiquetaServiceImpl.class,
        FormatoEtiquetaMapperImpl.class,
        ProductoMapperImpl.class,
        FormatoEtiquetaValidator.class,
        SesionUsuario.class,
        JpaAuditingConfig.class,
        AuditorProvider.class
})
class EtiquetaServiceIntegrationTest {

    private static final AtomicLong SECUENCIA = new AtomicLong(System.currentTimeMillis() % 1_000_000);

    @Autowired
    private EtiquetaService etiquetaService;

    @Autowired
    private FormatoEtiquetaService formatoService;

    @Autowired
    private FormatoEtiquetaValidator formatoValidator;

    @Autowired
    private ProductoRepository productoRepository;

    @Autowired
    private SesionUsuario sesionUsuario;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate transaccion;

    private String sufijo;
    private Usuario usuario;
    private Categoria categoria;
    private Marca marca;
    private Proveedor proveedor;
    private Long rollo50x25;

    @BeforeEach
    void setUp() {
        transaccion = new TransactionTemplate(transactionManager);
        sesionUsuario.cerrarSesion();
        sufijo = String.valueOf(SECUENCIA.incrementAndGet());

        usuario = transaccion.execute(status -> {
            Empresa empresa = Empresa.builder()
                    .razonSocial("Empresa " + sufijo).cuit("32" + sufijo)
                    .condicionIva(CondicionIVA.RESPONSABLE_INSCRIPTO)
                    .build();
            Rol rol = Rol.builder().nombre("ROLE" + sufijo).build();
            Usuario u = Usuario.builder()
                    .usuario("etiq" + sufijo).password("x").nombre("Eva").apellido("Ruiz")
                    .empresa(empresa).rol(rol).tipoDocumento(TipoDocumento.DNI).documento("8" + sufijo)
                    .build();
            categoria = Categoria.builder().nombre("Almacén " + sufijo).build();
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

        rollo50x25 = jdbc.queryForObject("select id from formatos_etiqueta where nombre = 'Rollo 50 x 25 mm' "
                + "and estado_registro = 'ACTIVO'", Long.class);

        sesionUsuario.iniciarSesion(usuario, EnumSet.allOf(PermisoCodigo.class));
    }

    private Long crearProducto(String codigo, String codigoBarras, EstadoRegistro estado) {
        return transaccion.execute(status -> {
            Producto producto = Producto.builder()
                    .codigo(codigo).nombre("Producto " + codigo)
                    .codigoBarras(codigoBarras)
                    .precioCompra(new BigDecimal("100"))
                    .precioVenta(new BigDecimal("150"))
                    .categoria(entityManager.merge(categoria))
                    .marca(entityManager.merge(marca))
                    .proveedor(entityManager.merge(proveedor))
                    .build();
            producto.setEstadoRegistro(estado);
            entityManager.persist(producto);
            return producto.getId();
        });
    }

    private Long crearProducto(String codigoBarras) {
        return crearProducto("E" + sufijo + "-" + SECUENCIA.incrementAndGet(), codigoBarras, EstadoRegistro.ACTIVO);
    }

    private Producto producto(Long id) {
        return transaccion.execute(status -> entityManager.find(Producto.class, id));
    }

    private SolicitudEtiquetas solicitud(CodigoFaltante faltante, Long... productos) {
        return new SolicitudEtiquetas(rollo50x25,
                Arrays.stream(productos).map(id -> new SolicitudEtiquetas.Item(id, 1)).toList(),
                faltante, 1);
    }

    /** Lo que hace el punto de venta con lo que lee el escáner: primero código de barras, después código interno. */
    private Long buscarComoElPuntoDeVenta(String leido) {
        return productoRepository.findFirstByCodigoBarrasAndEstadoRegistro(leido, EstadoRegistro.ACTIVO)
                .or(() -> productoRepository.findFirstByCodigoIgnoreCaseAndEstadoRegistro(leido, EstadoRegistro.ACTIVO))
                .map(Producto::getId)
                .orElse(null);
    }

    private static String leerCodigo(byte[] pdf, int pagina) throws Exception {
        return LectorCodigoBarras.leer(pdf, pagina, LectorCodigoBarras.DPI_TERMICA);
    }

    // ------------------------------------------------------------------
    // Formatos
    // ------------------------------------------------------------------

    @Test
    @DisplayName("la migración deja formatos predefinidos, todos válidos")
    void formatosPredefinidos() {
        List<FormatoEtiquetaDto> formatos = formatoService.buscar(FiltroEstado.ACTIVOS);

        assertThat(formatos).extracting(FormatoEtiquetaDto::getNombre).contains(
                "Rollo 50 x 25 mm", "Rollo 40 x 30 mm", "Rollo 60 x 40 mm",
                "Hoja A4 - 24 etiquetas de 70 x 37 mm", "Hoja A4 - 40 etiquetas de 52,5 x 29,7 mm",
                "Hoja A4 - 65 etiquetas de 38,1 x 21,2 mm");
        assertThat(formatos).allSatisfy(f -> assertThat(formatoValidator.validate(f).getErrors())
                .as(f.getNombre()).isEmpty());
    }

    @Test
    @DisplayName("un formato nuevo se guarda, no repite nombre, se da de baja y se vuelve a habilitar")
    void abmDeFormatos() {
        FormatoEtiquetaDto nuevo = FormatoEtiquetaDto.builder()
                .nombre("Góndola " + sufijo).tipo(TipoEtiqueta.ROLLO_TERMICO)
                .ancho(new BigDecimal("58")).alto(new BigDecimal("30"))
                .filas(4).columnas(2) // en rollo se normalizan a 1
                .build();

        FormatoEtiquetaDto guardado = formatoService.save(nuevo);

        assertThat(guardado.getId()).isNotNull();
        assertThat(guardado.getFilas()).isEqualTo(1);
        assertThat(guardado.getColumnas()).isEqualTo(1);
        assertThat(guardado.getMargenSuperior()).isEqualByComparingTo("0");

        FormatoEtiquetaDto repetido = FormatoEtiquetaDto.builder()
                .nombre("GÓNDOLA " + sufijo).tipo(TipoEtiqueta.ROLLO_TERMICO)
                .ancho(new BigDecimal("50")).alto(new BigDecimal("25")).build();
        assertThatThrownBy(() -> formatoService.save(repetido)).isInstanceOf(ValidationException.class);

        formatoService.darDeBaja(guardado.getId());
        assertThat(formatoService.buscar(FiltroEstado.DADOS_DE_BAJA))
                .extracting(FormatoEtiquetaDto::getId).contains(guardado.getId());

        formatoService.habilitar(guardado.getId());
        assertThat(formatoService.findAll()).extracting(FormatoEtiquetaDto::getId).contains(guardado.getId());
    }

    @Test
    @DisplayName("un formato donde el código quedaría ilegible no se guarda")
    void formatoIlegible() {
        FormatoEtiquetaDto angosto = FormatoEtiquetaDto.builder()
                .nombre("Angosto " + sufijo).tipo(TipoEtiqueta.ROLLO_TERMICO)
                .ancho(new BigDecimal("20")).alto(new BigDecimal("25")).build();

        assertThatThrownBy(() -> formatoService.save(angosto))
                .isInstanceOf(ValidationException.class)
                .satisfies(e -> assertThat(((ValidationException) e).getValidationResult().getMessage())
                        .contains("ilegible"));
    }

    @Test
    @DisplayName("administrar formatos requiere CONFIGURACION_EDITAR")
    void permisosFormatos() {
        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.ETIQUETA_GENERAR));

        assertThat(formatoService.findAll()).isNotEmpty();
        assertThatThrownBy(() -> formatoService.darDeBaja(rollo50x25)).isInstanceOf(AuthorizationException.class);
    }

    // ------------------------------------------------------------------
    // Generación de etiquetas
    // ------------------------------------------------------------------

    @Test
    @DisplayName("con una lista de precios se imprime el precio de la lista")
    void conListaDePrecios() throws Exception {
        Long id = crearProducto((String) null);
        BigDecimal precio = producto(id).getPrecioVenta();
        Long listaId = transaccion.execute(status -> {
            ListaPrecio lista = ListaPrecio.builder()
                    .nombre("Doble " + sufijo).porcentaje(new BigDecimal("100")).build();
            entityManager.persist(lista);
            return lista.getId();
        });
        SolicitudEtiquetas comun = solicitud(CodigoFaltante.GENERAR_EAN13, id);

        assertThat(texto(etiquetaService.generar(comun).pdf())).contains(importe(precio));
        assertThat(texto(etiquetaService.generar(new SolicitudEtiquetas(comun.formatoId(), comun.items(),
                comun.codigoFaltante(), 1, listaId)).pdf())).contains(importe(precio.add(precio)));
        assertThatThrownBy(() -> etiquetaService.generar(new SolicitudEtiquetas(comun.formatoId(), comun.items(),
                comun.codigoFaltante(), 1, -1L))).isInstanceOf(EntityNotFoundException.class);
    }

    private static String texto(byte[] pdf) throws Exception {
        try (PDDocument documento = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(documento);
        }
    }

    private static String importe(BigDecimal precio) {
        return NumberFormat.getNumberInstance(Locale.of("es", "AR")).format(precio.longValue());
    }

    @Test
    @DisplayName("un producto con código de barras se etiqueta con ese código, sin modificarlo")
    void conCodigoDeFabrica() throws Exception {
        // Un EAN-13 de fábrica con prefijo argentino (779) y dígito verificador válido.
        String doce = "779" + String.format("%09d", SECUENCIA.incrementAndGet() % 1_000_000_000L);
        String fabrica = doce + digito(doce);
        Long id = crearProducto(fabrica);
        Producto antes = producto(id);

        EtiquetasGeneradas generadas = etiquetaService.generar(solicitud(CodigoFaltante.GENERAR_EAN13, id));

        assertThat(generadas.cantidad()).isEqualTo(1);
        assertThat(generadas.codigosAsignados()).isEmpty();
        assertThat(producto(id).getCodigoBarras()).isEqualTo(fabrica);
        assertThat(producto(id).getVersion()).isEqualTo(antes.getVersion());
        assertThat(buscarComoElPuntoDeVenta(leerCodigo(generadas.pdf(), 0))).isEqualTo(id);
    }

    @Test
    @DisplayName("sin código de barras se asigna un EAN-13 interno distinto a cada producto, y el punto de venta "
            + "lo encuentra")
    void generaEan13Interno() throws Exception {
        Long primero = crearProducto(null);
        Long segundo = crearProducto(null);

        EtiquetasGeneradas generadas = etiquetaService.generar(new SolicitudEtiquetas(rollo50x25, List.of(
                new SolicitudEtiquetas.Item(primero, 2),
                new SolicitudEtiquetas.Item(segundo, 1)), CodigoFaltante.GENERAR_EAN13, 1));

        String codigoPrimero = producto(primero).getCodigoBarras();
        String codigoSegundo = producto(segundo).getCodigoBarras();

        assertThat(codigoPrimero).startsWith("20").hasSize(13).isNotEqualTo(codigoSegundo);
        assertThat(CodigoBarras.esGtinValido(codigoPrimero)).isTrue();
        assertThat(CodigoBarras.esGtinValido(codigoSegundo)).isTrue();
        assertThat(generadas.cantidad()).isEqualTo(3);
        assertThat(generadas.codigosAsignados()).containsExactly(
                new EtiquetasGeneradas.CodigoAsignado(primero, "Producto " + producto(primero).getCodigo(),
                        codigoPrimero),
                new EtiquetasGeneradas.CodigoAsignado(segundo, "Producto " + producto(segundo).getCodigo(),
                        codigoSegundo));

        assertThat(leerCodigo(generadas.pdf(), 0)).isEqualTo(codigoPrimero);
        assertThat(leerCodigo(generadas.pdf(), 2)).isEqualTo(codigoSegundo);
        assertThat(buscarComoElPuntoDeVenta(leerCodigo(generadas.pdf(), 0))).isEqualTo(primero);
        assertThat(buscarComoElPuntoDeVenta(leerCodigo(generadas.pdf(), 2))).isEqualTo(segundo);
    }

    @Test
    @DisplayName("no se genera un código que ya use otro producto, como código de barras o como código interno")
    void saltaCodigosUsados() {
        long ultimo = jdbc.queryForObject("select nextval('seq_codigo_barras_interno')", Long.class);

        // Los dos números siguientes ya están tomados: uno por un producto dado de baja y otro como código interno.
        crearProducto("B" + sufijo, CodigoBarras.ean13Interno(ultimo + 1), EstadoRegistro.INACTIVO);
        crearProducto(CodigoBarras.ean13Interno(ultimo + 2), null, EstadoRegistro.ACTIVO);
        Long id = crearProducto(null);

        String asignado = etiquetaService.asignarCodigoInterno(id);

        assertThat(asignado).isEqualTo(CodigoBarras.ean13Interno(ultimo + 3));
        assertThat(producto(id).getCodigoBarras()).isEqualTo(asignado);
    }

    @Test
    @DisplayName("nunca se reemplaza un código de barras existente")
    void nuncaReemplaza() {
        Long id = crearProducto("P" + sufijo);

        assertThatThrownBy(() -> etiquetaService.asignarCodigoInterno(id))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("nunca se reemplaza");
        assertThat(producto(id).getCodigoBarras()).isEqualTo("P" + sufijo);
    }

    @Test
    @DisplayName("con el código interno en Code 128 no se modifica el producto y el punto de venta lo encuentra")
    void codigoInternoEnCode128() throws Exception {
        String codigo = "CI-" + sufijo;
        Long id = crearProducto(codigo, null, EstadoRegistro.ACTIVO);

        EtiquetasGeneradas generadas = etiquetaService.generar(solicitud(CodigoFaltante.USAR_CODIGO_INTERNO, id));

        assertThat(producto(id).getCodigoBarras()).isNull();
        assertThat(generadas.codigosAsignados()).isEmpty();
        assertThat(leerCodigo(generadas.pdf(), 0)).isEqualTo(codigo);
        assertThat(buscarComoElPuntoDeVenta(codigo)).isEqualTo(id);
    }

    @Test
    @DisplayName("si un producto no se puede etiquetar no se genera nada ni queda asignado ningún código")
    void productoQueNoSePuedeEtiquetar() {
        Long sinCodigo = crearProducto(null);
        Long conAcento = crearProducto("CAFÉ" + sufijo);

        assertThatThrownBy(() -> etiquetaService.generar(
                solicitud(CodigoFaltante.GENERAR_EAN13, sinCodigo, conAcento)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Producto ")
                .hasMessageContaining("CAFÉ" + sufijo);

        assertThat(producto(sinCodigo).getCodigoBarras()).isNull();
    }

    @Test
    @DisplayName("generar etiquetas requiere ETIQUETA_GENERAR")
    void permisoEtiquetas() {
        Long id = crearProducto(null);
        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.PRODUCTO_VER, PermisoCodigo.PRODUCTO_EDITAR));

        assertThatThrownBy(() -> etiquetaService.generar(solicitud(CodigoFaltante.GENERAR_EAN13, id)))
                .isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> etiquetaService.asignarCodigoInterno(id))
                .isInstanceOf(AuthorizationException.class);
        assertThat(producto(id).getCodigoBarras()).isNull();
    }

    @Test
    @DisplayName("no se etiquetan productos dados de baja ni con formatos dados de baja")
    void soloActivos() {
        Long inactivo = crearProducto("X" + sufijo, null, EstadoRegistro.INACTIVO);

        assertThatThrownBy(() -> etiquetaService.generar(solicitud(CodigoFaltante.GENERAR_EAN13, inactivo)))
                .isInstanceOf(EntityNotFoundException.class);

        Long formatoInactivo = transaccion.execute(status -> {
            FormatoEtiqueta f = FormatoEtiqueta.builder().nombre("Baja " + sufijo).tipo(TipoEtiqueta.ROLLO_TERMICO)
                    .ancho(new BigDecimal("50")).alto(new BigDecimal("25")).build();
            f.setEstadoRegistro(EstadoRegistro.INACTIVO);
            entityManager.persist(f);
            return f.getId();
        });
        Long activo = crearProducto("Y" + sufijo);

        assertThatThrownBy(() -> etiquetaService.generar(new SolicitudEtiquetas(formatoInactivo,
                List.of(new SolicitudEtiquetas.Item(activo, 1)), CodigoFaltante.GENERAR_EAN13, 1)))
                .isInstanceOf(EntityNotFoundException.class);
    }

    // ------------------------------------------------------------------
    // Interfaz: búsqueda, predeterminado y muestra
    // ------------------------------------------------------------------

    @Test
    @DisplayName("la búsqueda para etiquetas filtra por texto, categoría, marca y proveedor, sólo entre activos")
    void buscarProductos() {
        Long conCodigo = crearProducto("BUS" + sufijo);
        Long inactivo = crearProducto("Z" + sufijo, null, EstadoRegistro.INACTIVO);

        Long otraCategoria = transaccion.execute(status -> {
            Categoria otra = Categoria.builder().nombre("Otra " + sufijo).build();
            entityManager.persist(otra);
            Producto producto = Producto.builder()
                    .codigo("OC" + sufijo).nombre("Otra categoría " + sufijo)
                    .categoria(otra).marca(entityManager.merge(marca)).proveedor(entityManager.merge(proveedor))
                    .build();
            entityManager.persist(producto);
            return producto.getId();
        });

        assertThat(etiquetaService.buscarProductos("BUS" + sufijo, null, null, null))
                .extracting(ProductoDto::getId).containsExactly(conCodigo);
        assertThat(etiquetaService.buscarProductos(null, categoria.getId(), marca.getId(), proveedor.getId()))
                .extracting(ProductoDto::getId).contains(conCodigo).doesNotContain(otraCategoria, inactivo);
        assertThat(etiquetaService.buscarProductos("", null, marca.getId(), null))
                .extracting(ProductoDto::getId).contains(conCodigo, otraCategoria);
    }

    @Test
    @DisplayName("hay un solo formato predeterminado: marcar otro desmarca el anterior, y darlo de baja lo desmarca")
    void formatoPredeterminado() {
        assertThat(formatoService.predeterminado()).isPresent();

        FormatoEtiquetaDto nuevo = formatoService.save(FormatoEtiquetaDto.builder()
                .nombre("Predeterminado " + sufijo).tipo(TipoEtiqueta.ROLLO_TERMICO)
                .ancho(new BigDecimal("50")).alto(new BigDecimal("30")).build());
        assertThat(nuevo.isPredeterminado()).isFalse();

        Long anterior = formatoService.predeterminado().orElseThrow().getId();
        try {
            formatoService.marcarPredeterminado(nuevo.getId());

            assertThat(formatoService.predeterminado()).get().extracting(FormatoEtiquetaDto::getId)
                    .isEqualTo(nuevo.getId());
            assertThat(formatoService.findById(anterior)).get()
                    .extracting(FormatoEtiquetaDto::isPredeterminado).isEqualTo(false);
            assertThat(jdbc.queryForObject("select count(*) from formatos_etiqueta where predeterminado",
                    Integer.class)).isEqualTo(1);

            formatoService.darDeBaja(nuevo.getId());
            assertThat(formatoService.predeterminado()).isEmpty();
        } finally {
            formatoService.marcarPredeterminado(anterior);
        }
    }

    @Test
    @DisplayName("guardar un formato no cambia cuál es el predeterminado")
    void guardarNoCambiaPredeterminado() {
        FormatoEtiquetaDto predeterminado = formatoService.predeterminado().orElseThrow();

        predeterminado.setPredeterminado(false);
        FormatoEtiquetaDto actualizado = formatoService.update(predeterminado);

        assertThat(actualizado.isPredeterminado()).isTrue();
    }

    @Test
    @DisplayName("la muestra usa las medidas del formato aunque no esté guardado, y rechaza uno ilegible")
    void muestra() throws Exception {
        FormatoEtiquetaDto hoja = FormatoEtiquetaDto.builder()
                .tipo(TipoEtiqueta.HOJA_A4)
                .ancho(new BigDecimal("70")).alto(new BigDecimal("37")).filas(8).columnas(3)
                .margenSuperior(new BigDecimal("0.5")).margenIzquierdo(BigDecimal.ZERO)
                .separacionHorizontal(BigDecimal.ZERO).separacionVertical(BigDecimal.ZERO)
                .build();

        byte[] pdf = etiquetaService.generarMuestra(hoja);

        try (PDDocument documento = Loader.loadPDF(pdf)) {
            assertThat(documento.getNumberOfPages()).isEqualTo(1);
            String texto = new PDFTextStripper().getText(documento);
            assertThat(texto.split(CodigoBarras.ean13Interno(1), -1)).hasSize(25);
        }

        FormatoEtiquetaDto angosto = FormatoEtiquetaDto.builder().tipo(TipoEtiqueta.ROLLO_TERMICO)
                .ancho(new BigDecimal("20")).alto(new BigDecimal("25")).build();
        assertThatThrownBy(() -> etiquetaService.generarMuestra(angosto)).isInstanceOf(ValidationException.class);

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.PRODUCTO_VER));
        assertThatThrownBy(() -> etiquetaService.generarMuestra(hoja)).isInstanceOf(AuthorizationException.class);
    }

    // ------------------------------------------------------------------
    // Propuestas desde compras y actualizaciones de precios
    // ------------------------------------------------------------------

    private Long crearProducto(String nombre, UnidadMedida unidad, EstadoRegistro estado, String precioVenta) {
        return transaccion.execute(status -> {
            Producto producto = Producto.builder()
                    .codigo("C" + sufijo + "-" + SECUENCIA.incrementAndGet()).nombre(nombre + " " + sufijo)
                    .precioCompra(new BigDecimal("100"))
                    .precioVenta(new BigDecimal(precioVenta))
                    .unidadMedida(unidad)
                    .categoria(entityManager.merge(categoria))
                    .marca(entityManager.merge(marca))
                    .proveedor(entityManager.merge(proveedor))
                    .build();
            producto.setEstadoRegistro(estado);
            entityManager.persist(producto);
            return producto.getId();
        });
    }

    /** @param renglones pares (producto, cantidad), en el orden de carga */
    private Long crearCompra(EstadoCompra estado, Object... renglones) {
        return transaccion.execute(status -> {
            Compra compra = Compra.builder()
                    .fecha(LocalDateTime.now())
                    .subtotal(BigDecimal.TEN).total(BigDecimal.TEN)
                    .formaPago(FormaPago.TRANSFERENCIA)
                    .proveedor(entityManager.merge(proveedor))
                    .usuario(entityManager.merge(usuario))
                    .estadoCompra(estado)
                    .build();
            for (int i = 0; i < renglones.length; i += 2) {
                compra.getDetalles().add(DetalleCompra.builder()
                        .compra(compra)
                        .producto(entityManager.find(Producto.class, renglones[i]))
                        .cantidad(new BigDecimal((String) renglones[i + 1]))
                        .precioCompra(BigDecimal.ONE).subtotal(BigDecimal.ONE)
                        .build());
            }
            entityManager.persist(compra);
            return compra.getId();
        });
    }

    /** @param cambios ternas (producto, precio de venta anterior, nuevo) */
    private Long crearActualizacion(PrecioActualizado precio, Object... cambios) {
        return transaccion.execute(status -> {
            ActualizacionPrecio actualizacion = ActualizacionPrecio.builder()
                    .porcentaje(new BigDecimal("10")).precio(precio).redondeo(Redondeo.SIN_REDONDEO)
                    .filtro("Todos los productos").cantidadProductos(cambios.length / 3)
                    .build();
            for (int i = 0; i < cambios.length; i += 3) {
                actualizacion.getDetalles().add(ActualizacionPrecioDetalle.builder()
                        .actualizacion(actualizacion)
                        .producto(entityManager.find(Producto.class, cambios[i]))
                        .precioCompraAnterior(new BigDecimal("100")).precioCompraNuevo(new BigDecimal("110"))
                        .precioVentaAnterior(new BigDecimal((String) cambios[i + 1]))
                        .precioVentaNuevo(new BigDecimal((String) cambios[i + 2]))
                        .build());
            }
            entityManager.persist(actualizacion);
            return actualizacion.getId();
        });
    }

    private static List<String> resumen(PropuestaEtiquetas propuesta) {
        return propuesta.items().stream()
                .map(i -> i.producto().getNombre().replaceAll(" \\d+$", "") + " x" + i.cantidad())
                .toList();
    }

    @Test
    @DisplayName("una compra recibida propone lo que entró, una etiqueta en fraccionables, sin los dados de baja")
    void proponerDeCompra() {
        Long yerba = crearProducto("Yerba", UnidadMedida.UNIDAD, EstadoRegistro.ACTIVO, "150");
        Long queso = crearProducto("Queso", UnidadMedida.KILOGRAMO, EstadoRegistro.ACTIVO, "900");
        Long fideos = crearProducto("Fideos", UnidadMedida.PAQUETE, EstadoRegistro.ACTIVO, "80");
        Long baja = crearProducto("Discontinuado", UnidadMedida.UNIDAD, EstadoRegistro.INACTIVO, "50");

        Long compra = crearCompra(EstadoCompra.RECIBIDA,
                yerba, "12", queso, "3.750", fideos, "2", baja, "5", yerba, "6");

        PropuestaEtiquetas propuesta = etiquetaService.proponerDeCompra(compra);

        assertThat(resumen(propuesta)).containsExactly("Yerba x18", "Queso x1", "Fideos x2");
        assertThat(propuesta.origen()).isEqualTo("Compra N° " + compra + " de Proveedor " + sufijo);
        assertThat(propuesta.omitidos()).singleElement().asString().contains("Discontinuado").contains("baja");
        assertThat(propuesta.items().get(0).producto().getPrecioVenta()).isEqualByComparingTo("150");
    }

    @Test
    @DisplayName("no propone etiquetas de una compra pendiente, cancelada o sin productos activos")
    void compraQueNoSeEtiqueta() {
        Long yerba = crearProducto("Yerba", UnidadMedida.UNIDAD, EstadoRegistro.ACTIVO, "150");
        Long baja = crearProducto("Discontinuado", UnidadMedida.UNIDAD, EstadoRegistro.INACTIVO, "50");

        Long pendiente = crearCompra(EstadoCompra.PENDIENTE, yerba, "3");
        Long cancelada = crearCompra(EstadoCompra.CANCELADA, yerba, "3");
        Long soloBajas = crearCompra(EstadoCompra.RECIBIDA, baja, "3");

        assertThatThrownBy(() -> etiquetaService.proponerDeCompra(pendiente))
                .isInstanceOf(BusinessException.class).hasMessageContaining("todavía no se recibió");
        assertThatThrownBy(() -> etiquetaService.proponerDeCompra(cancelada))
                .isInstanceOf(BusinessException.class).hasMessageContaining("está cancelada");
        assertThatThrownBy(() -> etiquetaService.proponerDeCompra(soloBajas))
                .isInstanceOf(BusinessException.class).hasMessageContaining("no hay nada que etiquetar");
        assertThatThrownBy(() -> etiquetaService.proponerDeCompra(-1L))
                .isInstanceOf(EntityNotFoundException.class);

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.COMPRA_VER));
        Long recibida = crearCompra(EstadoCompra.RECIBIDA, yerba, "3");
        assertThatThrownBy(() -> etiquetaService.proponerDeCompra(recibida))
                .isInstanceOf(AuthorizationException.class);
    }

    @Test
    @DisplayName("una actualización propone, con el precio vigente, los productos activos que cambiaron de precio de venta")
    void proponerDeActualizacion() {
        Long cafe = crearProducto("Café", UnidadMedida.UNIDAD, EstadoRegistro.ACTIVO, "1200");
        Long azucar = crearProducto("Azúcar", UnidadMedida.KILOGRAMO, EstadoRegistro.ACTIVO, "500");
        Long igual = crearProducto("Sal", UnidadMedida.UNIDAD, EstadoRegistro.ACTIVO, "300");
        Long baja = crearProducto("Discontinuado", UnidadMedida.UNIDAD, EstadoRegistro.INACTIVO, "50");

        // El café volvió a cambiar después de la actualización: la etiqueta lleva el precio de hoy (1200).
        Long actualizacion = crearActualizacion(PrecioActualizado.AMBOS,
                cafe, "1000", "1100", azucar, "450", "500", igual, "300", "300", baja, "40", "50");

        PropuestaEtiquetas propuesta = etiquetaService.proponerDeActualizacion(actualizacion);

        assertThat(resumen(propuesta)).containsExactly("Azúcar x1", "Café x1");
        assertThat(propuesta.items().get(1).producto().getPrecioVenta()).isEqualByComparingTo("1200");
        assertThat(propuesta.omitidos()).singleElement().asString().contains("Discontinuado");
        assertThat(propuesta.origen()).startsWith("Actualización de precios del ").contains("+10,00 %");

        Long soloCompra = crearActualizacion(PrecioActualizado.COMPRA, cafe, "1200", "1200");
        assertThatThrownBy(() -> etiquetaService.proponerDeActualizacion(soloCompra))
                .isInstanceOf(BusinessException.class).hasMessageContaining("no cambió el precio de venta");
    }

    private static int digito(String doce) {
        int suma = 0;
        for (int i = 0; i < doce.length(); i++) {
            int d = doce.charAt(doce.length() - 1 - i) - '0';
            suma += i % 2 == 0 ? d * 3 : d;
        }
        return (10 - suma % 10) % 10;
    }
}
