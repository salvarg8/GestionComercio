package org.gestionComercio.service.impl;

import jakarta.persistence.EntityManager;
import org.gestionComercio.config.AuditorProvider;
import org.gestionComercio.config.JpaAuditingConfig;
import org.gestionComercio.dto.listaprecio.ListaPrecioDto;
import org.gestionComercio.dto.listaprecio.OpcionListaPrecio;
import org.gestionComercio.dto.listaprecio.PrecioFijoDto;
import org.gestionComercio.entity.Categoria;
import org.gestionComercio.entity.Empresa;
import org.gestionComercio.entity.ListaPrecio;
import org.gestionComercio.entity.Marca;
import org.gestionComercio.entity.Producto;
import org.gestionComercio.entity.Proveedor;
import org.gestionComercio.entity.Rol;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.CondicionIVA;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.FiltroEstado;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.TipoDocumento;
import org.gestionComercio.exception.AuthorizationException;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ConcurrencyException;
import org.gestionComercio.exception.EntityNotFoundException;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.mapper.ConfiguracionMapperImpl;
import org.gestionComercio.precio.PreciosLista;
import org.gestionComercio.precio.PreciosVigentes;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.ListaPrecioService;
import org.gestionComercio.support.PostgresTestcontainersConfig;
import org.gestionComercio.validation.ListaPrecioValidator;
import org.gestionComercio.validation.ValidationError;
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
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Alta, edición, baja y habilitación de listas de precios contra un PostgreSQL real. */
@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.show-sql=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({
        PostgresTestcontainersConfig.class,
        ListaPrecioServiceImpl.class,
        PreciosVigentes.class,
        ConfiguracionServiceImpl.class,
        ConfiguracionMapperImpl.class,
        ListaPrecioValidator.class,
        SesionUsuario.class,
        JpaAuditingConfig.class,
        AuditorProvider.class
})
class ListaPrecioServiceIntegrationTest {

    private static final AtomicLong SECUENCIA = new AtomicLong(System.currentTimeMillis() % 1_000_000);

    @Autowired
    private ListaPrecioService servicio;

    @Autowired
    private SesionUsuario sesionUsuario;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate transaccion;

    private String sufijo;
    private Usuario usuario;
    private Categoria bebidas;
    private Marca marca;
    private Proveedor proveedor;
    private Long cola;
    private Long jugo;

    @BeforeEach
    void setUp() {
        transaccion = new TransactionTemplate(transactionManager);
        sesionUsuario.cerrarSesion();
        sufijo = String.valueOf(SECUENCIA.incrementAndGet());

        usuario = transaccion.execute(status -> {
            Empresa empresa = Empresa.builder()
                    .razonSocial("Empresa " + sufijo).cuit("34" + sufijo)
                    .condicionIva(CondicionIVA.RESPONSABLE_INSCRIPTO)
                    .build();
            Rol rol = Rol.builder().nombre("ROLL" + sufijo).build();
            Usuario u = Usuario.builder()
                    .usuario("listas" + sufijo).password("x").nombre("Luis").apellido("García")
                    .empresa(empresa).rol(rol).tipoDocumento(TipoDocumento.DNI).documento("6" + sufijo)
                    .build();
            bebidas = Categoria.builder().nombre("Bebidas " + sufijo).build();
            marca = Marca.builder().nombre("Marca " + sufijo).build();
            proveedor = Proveedor.builder().razonSocial("Proveedor " + sufijo).build();
            entityManager.persist(empresa);
            entityManager.persist(rol);
            entityManager.persist(u);
            entityManager.persist(bebidas);
            entityManager.persist(marca);
            entityManager.persist(proveedor);
            return u;
        });

        cola = crearProducto("Cola", "1000.00");
        jugo = crearProducto("Jugo", "500.00");

        sesionUsuario.iniciarSesion(usuario, EnumSet.allOf(PermisoCodigo.class));
    }

    private Long crearProducto(String nombre, String precio) {
        return transaccion.execute(status -> {
            Producto producto = Producto.builder()
                    .codigo(nombre + sufijo).nombre(nombre + " " + sufijo).precioVenta(new BigDecimal(precio))
                    .categoria(entityManager.merge(bebidas)).marca(entityManager.merge(marca))
                    .proveedor(entityManager.merge(proveedor)).build();
            entityManager.persist(producto);
            return producto.getId();
        });
    }

    private static PrecioFijoDto fijo(Long productoId, String precio) {
        return new PrecioFijoDto(productoId, "", "Producto", null, new BigDecimal(precio));
    }

    private ListaPrecioDto nueva(PrecioFijoDto... fijos) {
        return ListaPrecioDto.builder().nombre(" Mayorista " + sufijo + " ").porcentaje(new BigDecimal("-15"))
                .fijos(new ArrayList<>(List.of(fijos))).build();
    }

    private void assertErrores(ListaPrecioDto dto, String... campos) {
        assertThatThrownBy(() -> servicio.guardar(dto)).isInstanceOfSatisfying(ValidationException.class, e ->
                assertThat(e.getValidationResult().getErrors()).extracting(ValidationError::getField)
                        .containsExactlyInAnyOrder(campos));
    }

    @Test
    @DisplayName("Crea, cambia los precios fijos (quitar no borra), da de baja y habilita")
    void ciclo() {
        Long id = servicio.guardar(nueva(fijo(cola, "700"))).getId();

        PreciosLista precios = servicio.precios(id);
        assertThat(precios.precio(cola, new BigDecimal("1000"))).isEqualByComparingTo("700");
        assertThat(precios.precio(jugo, new BigDecimal("500"))).isEqualByComparingTo("425");

        ListaPrecioDto leida = servicio.obtener(id);
        assertThat(leida.getNombre()).isEqualTo("Mayorista " + sufijo);
        assertThat(leida.getFijos()).singleElement().satisfies(f -> {
            assertThat(f.nombre()).isEqualTo("Cola " + sufijo);
            assertThat(f.precioVenta()).isEqualByComparingTo("1000");
        });

        leida.setFijos(List.of(fijo(jugo, "400")));
        servicio.guardar(leida);
        assertThat(servicio.precios(id).fijos()).containsOnlyKeys(jugo);

        // Volver a ponerlo reutiliza la fila que había quedado inactiva.
        ListaPrecioDto otraVez = servicio.obtener(id);
        otraVez.setFijos(List.of(fijo(jugo, "400"), fijo(cola, "710")));
        servicio.guardar(otraVez);
        assertThat(servicio.precios(id).precio(cola, BigDecimal.TEN)).isEqualByComparingTo("710");
        transaccion.executeWithoutResult(status ->
                assertThat(entityManager.find(ListaPrecio.class, id).getProductos()).hasSize(2));

        servicio.darDeBaja(id);
        assertThat(servicio.buscar(sufijo, FiltroEstado.ACTIVOS)).isEmpty();
        assertThat(servicio.opciones()).extracting(OpcionListaPrecio::id).doesNotContain(id);
        assertThatThrownBy(() -> servicio.precios(id)).isInstanceOf(EntityNotFoundException.class);

        servicio.habilitar(id);
        assertThat(servicio.buscar(sufijo, FiltroEstado.ACTIVOS)).singleElement()
                .satisfies(l -> assertThat(l.getCantidadFijos()).isEqualTo(2));
    }

    @Test
    @DisplayName("No pisa los cambios de otra persona, aunque sólo hayan sido precios fijos")
    void concurrencia() {
        Long id = servicio.guardar(nueva()).getId();
        ListaPrecioDto una = servicio.obtener(id);
        ListaPrecioDto otra = servicio.obtener(id);

        una.setFijos(List.of(fijo(cola, "700")));
        servicio.guardar(una);

        assertThatThrownBy(() -> servicio.guardar(otra)).isInstanceOf(ConcurrencyException.class);
        assertThat(servicio.precios(id).fijos()).containsOnlyKeys(cola);
    }

    @Test
    @DisplayName("Rechaza datos inválidos, nombres repetidos entre las activas y productos dados de baja")
    void validaciones() {
        assertErrores(new ListaPrecioDto(), "nombre", "porcentaje");

        ListaPrecioDto dto = nueva(fijo(cola, "0"));
        dto.setPorcentaje(new BigDecimal("-100"));
        assertErrores(dto, "porcentaje", "fijos");
        assertErrores(nueva(fijo(cola, "1"), fijo(cola, "2")), "fijos");

        Long id = servicio.guardar(nueva()).getId();
        assertErrores(nueva(), "nombre");

        servicio.darDeBaja(id);
        servicio.guardar(nueva());
        assertThatThrownBy(() -> servicio.habilitar(id)).isInstanceOf(BusinessException.class)
                .hasMessageContaining("otra lista activa");

        transaccion.executeWithoutResult(status ->
                entityManager.find(Producto.class, jugo).setEstadoRegistro(EstadoRegistro.INACTIVO));
        ListaPrecioDto conBaja = nueva(fijo(jugo, "10"));
        conBaja.setNombre("Con baja " + sufijo);
        assertThatThrownBy(() -> servicio.guardar(conBaja)).isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("Ver no alcanza para cambiar, y para etiquetar alcanza con poder elegir la lista")
    void permisos() {
        Long id = servicio.guardar(nueva()).getId();

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.LISTA_PRECIO_VER));
        assertThat(servicio.buscar(sufijo, null)).hasSize(1);
        assertThatThrownBy(() -> servicio.guardar(nueva())).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> servicio.obtener(id)).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> servicio.darDeBaja(id)).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> servicio.habilitar(id)).isInstanceOf(AuthorizationException.class);

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.ETIQUETA_GENERAR));
        assertThat(servicio.opciones()).extracting(OpcionListaPrecio::id).contains(id);
        assertThatThrownBy(() -> servicio.buscar("", null)).isInstanceOf(AuthorizationException.class);
    }

}
