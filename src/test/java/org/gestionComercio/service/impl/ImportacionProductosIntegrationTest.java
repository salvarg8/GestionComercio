package org.gestionComercio.service.impl;

import jakarta.persistence.EntityManager;
import org.gestionComercio.config.AuditorProvider;
import org.gestionComercio.config.JpaAuditingConfig;
import org.gestionComercio.dto.configuracion.ConfiguracionDto;
import org.gestionComercio.dto.importacion.ResultadoImportacion;
import org.gestionComercio.dto.importacion.VistaPreviaImportacion;
import org.gestionComercio.entity.Categoria;
import org.gestionComercio.entity.Empresa;
import org.gestionComercio.entity.Marca;
import org.gestionComercio.entity.MovimientoInventario;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.entity.Proveedor;
import org.gestionComercio.entity.Rol;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.AccionImportacion;
import org.gestionComercio.enums.AlicuotaIVA;
import org.gestionComercio.enums.CondicionIVA;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.TipoDocumento;
import org.gestionComercio.enums.TipoMovimientoInventario;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.exception.AuthorizationException;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.importacion.ColumnaProductos;
import org.gestionComercio.importacion.PlanillaProductos;
import org.gestionComercio.importacion.PlanillaProductos.Celda;
import org.gestionComercio.mapper.ProductoMapperImpl;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.ConfiguracionService;
import org.gestionComercio.service.ImportacionProductosService;
import org.gestionComercio.support.PostgresTestcontainersConfig;
import org.gestionComercio.validation.ProductoValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.gestionComercio.enums.AccionImportacion.ACTUALIZAR;
import static org.gestionComercio.enums.AccionImportacion.CREAR;
import static org.gestionComercio.enums.AccionImportacion.ERROR;
import static org.gestionComercio.enums.AccionImportacion.SIN_CAMBIOS;
import static org.gestionComercio.importacion.ColumnaProductos.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

/** Importación de productos contra un PostgreSQL real: vista previa, guardado y reversión. */
@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.show-sql=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({
        PostgresTestcontainersConfig.class,
        ImportacionProductosServiceImpl.class,
        RegistradorMovimientosInventario.class,
        ProductoMapperImpl.class,
        ProductoValidator.class,
        SesionUsuario.class,
        JpaAuditingConfig.class,
        AuditorProvider.class
})
class ImportacionProductosIntegrationTest {

    private static final AtomicLong SECUENCIA = new AtomicLong(System.currentTimeMillis() % 1_000_000);

    @Autowired
    private ImportacionProductosService servicio;

    @MockitoSpyBean
    private RegistradorMovimientosInventario registrador;

    @MockitoBean
    private ConfiguracionService configuracionService;

    @Autowired
    private SesionUsuario sesionUsuario;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate transaccion;
    private String s;
    private Usuario usuario;
    private Categoria categoria;
    private Marca marca;
    private Proveedor proveedor;

    @BeforeEach
    void setUp() {
        transaccion = new TransactionTemplate(transactionManager);
        when(configuracionService.vigente()).thenReturn(ConfiguracionDto.porDefecto());
        sesionUsuario.cerrarSesion();
        s = String.valueOf(SECUENCIA.incrementAndGet());

        usuario = transaccion.execute(status -> {
            Empresa empresa = Empresa.builder().razonSocial("Empresa " + s).cuit("32" + s)
                    .condicionIva(CondicionIVA.RESPONSABLE_INSCRIPTO).build();
            Rol rol = Rol.builder().nombre("ROLI" + s).build();
            Usuario u = Usuario.builder().usuario("importa" + s).password("x").nombre("Luis").apellido("García")
                    .empresa(empresa).rol(rol).tipoDocumento(TipoDocumento.DNI).documento("8" + s).build();
            categoria = Categoria.builder().nombre("Bebidas " + s).build();
            marca = Marca.builder().nombre("Marca " + s).build();
            proveedor = Proveedor.builder().razonSocial("Proveedor " + s).build();
            List.of(empresa, rol, u, categoria, marca, proveedor).forEach(entityManager::persist);
            return u;
        });

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.PRODUCTO_IMPORTAR));
    }

    // ------------------------------------------------------------------
    // Armado de datos
    // ------------------------------------------------------------------

    private Producto existente(String codigo, String barras, EstadoRegistro estado) {
        return transaccion.execute(status -> {
            Producto p = Producto.builder().codigo(codigo + s).codigoBarras(barras).nombre("Agua " + codigo + s)
                    .precioCompra(new BigDecimal("50.00")).precioVenta(new BigDecimal("100.00"))
                    .categoria(entityManager.merge(categoria)).marca(entityManager.merge(marca))
                    .proveedor(entityManager.merge(proveedor)).estadoRegistro(estado).build();
            entityManager.persist(p);
            return p;
        });
    }

    /** @param valores columna, valor, columna, valor...; un String es una celda de texto y un Number, numérica */
    private static Map<ColumnaProductos, Celda> fila(Object... valores) {
        Map<ColumnaProductos, Celda> fila = new EnumMap<>(ColumnaProductos.class);
        for (int i = 0; i < valores.length; i += 2) {
            Object valor = valores[i + 1];
            fila.put((ColumnaProductos) valores[i], valor instanceof Number
                    ? new Celda(valor.toString(), new BigDecimal(valor.toString()))
                    : new Celda(valor.toString(), null));
        }
        return fila;
    }

    private Map<ColumnaProductos, Celda> nueva(String codigo, Object... mas) {
        Map<ColumnaProductos, Celda> fila = fila(CODIGO, codigo + s, NOMBRE, "Nuevo " + codigo,
                CATEGORIA, "bebidas " + s, MARCA, "MARCA " + s, PROVEEDOR, "Proveedor " + s, PRECIO_VENTA, 200);
        fila.putAll(fila(mas));
        return fila;
    }

    @SafeVarargs
    private static PlanillaProductos planilla(Map<ColumnaProductos, Celda>... filas) {
        List<PlanillaProductos.Fila> lista = new ArrayList<>();
        for (Map<ColumnaProductos, Celda> fila : filas) {
            lista.add(new PlanillaProductos.Fila(lista.size() + 2, fila));
        }
        return new PlanillaProductos(List.of(ColumnaProductos.values()), List.of(), lista);
    }

    private ResultadoImportacion importar(PlanillaProductos planilla, boolean crear) {
        return servicio.importar(planilla, crear, servicio.previsualizar(planilla, crear));
    }

    private void espera(Map<ColumnaProductos, Celda> fila, AccionImportacion accion, String detalle) {
        VistaPreviaImportacion.Fila vista = servicio.previsualizar(planilla(fila), false).filas().get(0);
        assertThat(vista.detalle()).contains(detalle);
        assertThat(vista.accion()).isEqualTo(accion);
    }

    private List<Producto> porCodigo(String codigo) {
        return transaccion.execute(status -> entityManager.createQuery("""
                select p from Producto p join fetch p.categoria join fetch p.marca join fetch p.proveedor
                 where p.codigo = :codigo""", Producto.class).setParameter("codigo", codigo + s).getResultList());
    }

    private long contar(String entidad, String campo, String valor) {
        return entityManager.createQuery("select count(e) from " + entidad + " e where e." + campo + " = :v",
                Long.class).setParameter("v", valor).getSingleResult();
    }

    // ------------------------------------------------------------------

    @Test
    @DisplayName("Crea los nuevos con sus valores por defecto, los ceros del código y el stock como movimiento")
    void crea() {

        PlanillaProductos planilla = planilla(
                nueva("0A", CODIGO_BARRAS, "00" + s, STOCK_INICIAL, 12),
                nueva("0B", UNIDAD, "kg", STOCK_INICIAL, "1,5", IVA, 0.105, PRECIO_COMPRA, "1.234,50", PRECIO_VENTA, "$ 2.000,00",
                        MANEJA_STOCK, "si"));

        VistaPreviaImportacion vista = servicio.previsualizar(planilla, false);

        assertThat(vista.filas()).extracting(VistaPreviaImportacion.Fila::accion).containsExactly(CREAR, CREAR);
        assertThat(porCodigo("0A")).as("la vista previa no guarda").isEmpty();

        assertThat(servicio.importar(planilla, false, vista))
                .isEqualTo(new ResultadoImportacion(2, 0, 2, 0, 0, 0));

        Producto a = porCodigo("0A").get(0);
        assertThat(a.getCodigoBarras()).isEqualTo("00" + s);
        assertThat(a.getStock()).isEqualByComparingTo("12");
        assertThat(a.getAlicuotaIVA()).isEqualTo(AlicuotaIVA.IVA_21);
        assertThat(a.getCategoria().getId()).isEqualTo(categoria.getId());

        Producto b = porCodigo("0B").get(0);
        assertThat(b.getUnidadMedida()).isEqualTo(UnidadMedida.KILOGRAMO);
        assertThat(b.getStock()).isEqualByComparingTo("1.5");
        assertThat(b.getPrecioCompra()).isEqualByComparingTo("1234.50");

        MovimientoInventario movimiento = entityManager.createQuery(
                "select m from MovimientoInventario m join fetch m.usuario where m.producto.id = :id",
                MovimientoInventario.class).setParameter("id", a.getId()).getSingleResult();
        assertThat(movimiento.getTipo()).isEqualTo(TipoMovimientoInventario.ENTRADA);
        assertThat(movimiento.getUsuario().getId()).isEqualTo(usuario.getId());
        assertThat(movimiento.getMotivo()).isEqualTo(ImportacionProductosServiceImpl.MOTIVO_STOCK);
    }

    @Test
    @DisplayName("Reconoce los existentes por código o por código de barras y sólo cambia lo que trae la planilla")
    void actualiza() {

        existente("E1", "11" + s, EstadoRegistro.ACTIVO);
        existente("E2", "22" + s, EstadoRegistro.ACTIVO);

        PlanillaProductos planilla = planilla(
                fila(CODIGO, "e1" + s, PRECIO_VENTA, 120, STOCK_INICIAL, 5),
                fila(CODIGO_BARRAS, "22" + s, NOMBRE, "Soda"));

        VistaPreviaImportacion vista = servicio.previsualizar(planilla, false);

        assertThat(vista.filas()).extracting(VistaPreviaImportacion.Fila::accion)
                .containsExactly(ACTUALIZAR, ACTUALIZAR);
        assertThat(vista.filas().get(0).detalle()).contains("Precio de venta", "100", "→", "120", "no se usa");

        assertThat(servicio.importar(planilla, false, vista))
                .isEqualTo(new ResultadoImportacion(0, 2, 0, 0, 0, 0));

        assertThat(porCodigo("E1")).singleElement().satisfies(p -> {
            assertThat(p.getPrecioVenta()).isEqualByComparingTo("120");
            assertThat(p.getPrecioCompra()).isEqualByComparingTo("50");
            assertThat(p.getCodigoBarras()).isEqualTo("11" + s);
            assertThat(p.getStock()).isEqualByComparingTo("0");
            assertThat(p.getMarca().getId()).isEqualTo(marca.getId());
        });
        assertThat(porCodigo("E2")).singleElement().extracting(Producto::getNombre).isEqualTo("Soda");

        // La misma planilla otra vez ya no cambia nada.
        assertThat(servicio.previsualizar(planilla, false).filas())
                .extracting(VistaPreviaImportacion.Fila::accion).containsOnly(SIN_CAMBIOS);
        assertThatThrownBy(() -> importar(planilla, false)).hasMessageContaining("No hay nada para importar");
    }

    @Test
    @DisplayName("Lo que no existe es un error, o se crea una sola vez si se pide")
    void creaFaltantes() {

        PlanillaProductos planilla = planilla(
                nueva("F1", CATEGORIA, "Kiosco " + s, PROVEEDOR, "Mayorista " + s),
                nueva("F2", CATEGORIA, "KIOSCO  " + s, MARCA, "Otra " + s));

        VistaPreviaImportacion sinCrear = servicio.previsualizar(planilla, false);
        assertThat(sinCrear.cantidad(ERROR)).isEqualTo(2);
        assertThat(sinCrear.categoriasFaltantes()).containsExactly("Kiosco " + s);

        assertThat(importar(planilla, true)).isEqualTo(new ResultadoImportacion(2, 0, 0, 1, 1, 1));

        assertThat(contar("Categoria", "nombre", "Kiosco " + s)).isEqualTo(1);
        assertThat(porCodigo("F2").get(0).getCategoria().getNombre()).isEqualTo("Kiosco " + s);
        assertThat(porCodigo("F1").get(0).getProveedor().getRazonSocial()).isEqualTo("Mayorista " + s);
    }

    @Test
    @DisplayName("Cada error dice la fila y el motivo, y las demás filas se importan")
    void errores() {

        existente("B", "33" + s, EstadoRegistro.INACTIVO);
        existente("C", "44" + s, EstadoRegistro.ACTIVO);
        existente("D", "55" + s, EstadoRegistro.ACTIVO);

        espera(fila(NOMBRE, "Sin código"), ERROR, "Falta el código o el código de barras");
        espera(nueva("B"), ERROR, "dado de baja");
        espera(fila(CODIGO, "C" + s, CODIGO_BARRAS, "55" + s), ERROR, "el código de barras es de");
        espera(nueva("X", PRECIO_VENTA, "abc"), ERROR, "no es un número: abc");
        espera(fila(CODIGO, "C" + s, PRECIO_VENTA, "$"), ERROR, "no es un número");
        espera(nueva("X", PRECIO_VENTA, "1.500"), ERROR, "es de miles");
        espera(nueva("X", IVA, 22), ERROR, "El IVA tiene que ser");
        espera(nueva("X", UNIDAD, "docena"), ERROR, "docena");
        espera(nueva("X", STOCK_INICIAL, 1.5), ERROR, "número entero");
        espera(nueva("X", STOCK_INICIAL, -1), ERROR, "negativo");
        espera(nueva("X", CODIGO_BARRAS, 12345678905L), ERROR, "ceros de adelante");
        espera(nueva("X", CODIGO_BARRAS, 1234567890123456789L), ERROR, "demasiado largo");

        PlanillaProductos planilla = planilla(nueva("Y"), nueva("Y"), nueva("Z", MANEJA_STOCK, "quizás"));
        VistaPreviaImportacion vista = servicio.previsualizar(planilla, false);

        assertThat(vista.filas().get(1).numero()).isEqualTo(3);
        assertThat(vista.filas().get(1).detalle()).contains("el código de la fila 2");
        assertThat(servicio.importar(planilla, false, vista).creados()).isEqualTo(1);
        assertThat(porCodigo("Y")).hasSize(1);
        assertThat(porCodigo("Z")).isEmpty();
    }

    @Test
    @DisplayName("Si falla a mitad de camino no queda nada: ni productos, ni categorías, ni cambios")
    void revierteTodo() {

        existente("R", null, EstadoRegistro.ACTIVO);
        doThrow(new IllegalStateException("corte")).when(registrador).registrar(any(List.class));

        PlanillaProductos planilla = planilla(
                fila(CODIGO, "R" + s, PRECIO_VENTA, 999),
                nueva("S", CATEGORIA, "Nunca " + s, STOCK_INICIAL, 3));

        assertThatThrownBy(() -> importar(planilla, true)).hasMessageContaining("corte");

        assertThat(porCodigo("S")).isEmpty();
        assertThat(contar("Categoria", "nombre", "Nunca " + s)).isZero();
        assertThat(porCodigo("R").get(0).getPrecioVenta()).isEqualByComparingTo("100");
    }

    @Test
    @DisplayName("Si los productos cambiaron después de la vista previa, hay que revisarla de nuevo")
    void vistaVencida() {

        PlanillaProductos planilla = planilla(nueva("V"));
        VistaPreviaImportacion vista = servicio.previsualizar(planilla, false);
        existente("V", null, EstadoRegistro.ACTIVO);

        assertThatThrownBy(() -> servicio.importar(planilla, false, vista))
                .isInstanceOf(BusinessException.class).hasMessageContaining("cambiaron");
        assertThat(porCodigo("V")).singleElement().extracting(Producto::getNombre).isEqualTo("Agua V" + s);
    }

    @Test
    @DisplayName("Sin el permiso de importar no se puede ni ver la vista previa, aunque se puedan crear productos")
    void exigePermiso() {

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.PRODUCTO_CREAR, PermisoCodigo.PRODUCTO_EDITAR));
        PlanillaProductos planilla = planilla(nueva("P"));

        assertThatThrownBy(() -> servicio.planillaModelo()).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> servicio.leer(new byte[0])).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> servicio.previsualizar(planilla, false)).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> servicio.importar(planilla, false, null)).isInstanceOf(AuthorizationException.class);
    }

}
