package org.gestionComercio.service.impl;

import jakarta.persistence.EntityManager;
import org.gestionComercio.config.AuditorProvider;
import org.gestionComercio.config.JpaAuditingConfig;
import org.gestionComercio.dto.promocion.PromocionDto;
import org.gestionComercio.entity.Categoria;
import org.gestionComercio.entity.Empresa;
import org.gestionComercio.entity.Marca;
import org.gestionComercio.entity.Proveedor;
import org.gestionComercio.entity.Rol;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.AlcancePromocion;
import org.gestionComercio.enums.CondicionIVA;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.FiltroEstado;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.TipoDocumento;
import org.gestionComercio.enums.TipoPromocion;
import org.gestionComercio.exception.AuthorizationException;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.PromocionService;
import org.gestionComercio.support.PostgresTestcontainersConfig;
import org.gestionComercio.validation.PromocionValidator;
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
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Alta, edición, baja y habilitación de promociones contra un PostgreSQL real. */
@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.show-sql=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({
        PostgresTestcontainersConfig.class,
        PromocionServiceImpl.class,
        PromocionValidator.class,
        SesionUsuario.class,
        JpaAuditingConfig.class,
        AuditorProvider.class
})
class PromocionServiceIntegrationTest {

    private static final AtomicLong SECUENCIA = new AtomicLong(System.currentTimeMillis() % 1_000_000);

    @Autowired
    private PromocionService servicio;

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
    private Categoria almacen;
    private Marca marca;
    private Proveedor proveedor;

    @BeforeEach
    void setUp() {
        transaccion = new TransactionTemplate(transactionManager);
        sesionUsuario.cerrarSesion();
        sufijo = String.valueOf(SECUENCIA.incrementAndGet());

        usuario = transaccion.execute(status -> {
            Empresa empresa = Empresa.builder()
                    .razonSocial("Empresa " + sufijo).cuit("33" + sufijo)
                    .condicionIva(CondicionIVA.RESPONSABLE_INSCRIPTO)
                    .build();
            Rol rol = Rol.builder().nombre("ROLK" + sufijo).build();
            Usuario u = Usuario.builder()
                    .usuario("promos" + sufijo).password("x").nombre("Luis").apellido("García")
                    .empresa(empresa).rol(rol).tipoDocumento(TipoDocumento.DNI).documento("7" + sufijo)
                    .build();
            bebidas = Categoria.builder().nombre("Bebidas " + sufijo).build();
            almacen = Categoria.builder().nombre("Almacén " + sufijo).build();
            marca = Marca.builder().nombre("Marca " + sufijo).build();
            proveedor = Proveedor.builder().razonSocial("Proveedor " + sufijo).build();
            entityManager.persist(empresa);
            entityManager.persist(rol);
            entityManager.persist(u);
            entityManager.persist(bebidas);
            entityManager.persist(almacen);
            entityManager.persist(marca);
            entityManager.persist(proveedor);
            return u;
        });

        sesionUsuario.iniciarSesion(usuario, EnumSet.allOf(PermisoCodigo.class));
    }

    private PromocionDto nueva() {
        return PromocionDto.builder()
                .nombre("  Promo " + sufijo + " ").tipo(TipoPromocion.PORCENTAJE).porcentaje(new BigDecimal("15"))
                .alcance(AlcancePromocion.CATEGORIA).alcanceId(bebidas.getId())
                .desde(LocalDate.now()).build();
    }

    private void assertErrores(PromocionDto dto, String... campos) {
        assertThatThrownBy(() -> servicio.guardar(dto)).isInstanceOfSatisfying(ValidationException.class, e ->
                assertThat(e.getValidationResult().getErrors()).extracting(ValidationError::getField)
                        .containsExactlyInAnyOrder(campos));
    }

    @Test
    @DisplayName("Crea, edita cambiando tipo y alcance, da de baja y habilita")
    void ciclo() {
        PromocionDto creada = servicio.guardar(nueva());
        assertThat(creada.getNombre()).isEqualTo("Promo " + sufijo);
        assertThat(creada.getAlcanceNombre()).isEqualTo("Bebidas " + sufijo);
        assertThat(creada.getBeneficio()).isEqualTo("15 % de descuento");

        creada.setTipo(TipoPromocion.LLEVA_PAGA);
        creada.setLleva(3);
        creada.setPaga(2);
        creada.setAlcance(AlcancePromocion.MARCA);
        creada.setAlcanceId(marca.getId());
        servicio.guardar(creada);

        assertThat(servicio.buscar("promo " + sufijo, FiltroEstado.ACTIVOS)).singleElement().satisfies(p -> {
            assertThat(p.getId()).isEqualTo(creada.getId());
            assertThat(p.getBeneficio()).isEqualTo("3x2");
            assertThat(p.getPorcentaje()).isNull();
            assertThat(p.getAlcance()).isEqualTo(AlcancePromocion.MARCA);
        });

        servicio.darDeBaja(creada.getId());
        assertThat(servicio.buscar(sufijo, FiltroEstado.ACTIVOS)).isEmpty();
        assertThat(servicio.buscar(sufijo, FiltroEstado.DADOS_DE_BAJA)).hasSize(1);

        servicio.habilitar(creada.getId());
        assertThat(servicio.buscar(sufijo, FiltroEstado.TODOS)).singleElement()
                .matches(PromocionDto::isActiva);
    }

    @Test
    @DisplayName("Rechaza datos incompletos o imposibles, y lo dado de baja salvo que ya lo tuviera")
    void validaciones() {
        assertErrores(new PromocionDto(), "nombre", "tipo", "alcance", "desde");

        PromocionDto dto = nueva();
        dto.setPorcentaje(new BigDecimal("100.5"));
        dto.setAlcanceId(null);
        dto.setHasta(LocalDate.now().minusDays(1));
        assertErrores(dto, "porcentaje", "alcanceId", "hasta");

        PromocionDto unidades = nueva();
        unidades.setTipo(TipoPromocion.LLEVA_PAGA);
        unidades.setLleva(2);
        unidades.setPaga(2);
        assertErrores(unidades, "unidades");

        PromocionDto creada = servicio.guardar(nueva());
        transaccion.executeWithoutResult(status ->
                entityManager.merge(bebidas).setEstadoRegistro(EstadoRegistro.INACTIVO));
        assertErrores(nueva(), "alcanceId");
        assertThat(servicio.guardar(creada).getId()).isEqualTo(creada.getId());
        assertThat(servicio.opciones(AlcancePromocion.CATEGORIA)).extracting(o -> o.nombre())
                .contains("Almacén " + sufijo).doesNotContain("Bebidas " + sufijo);
    }

    @Test
    @DisplayName("Ver no alcanza para cambiar")
    void permisos() {
        PromocionDto creada = servicio.guardar(nueva());
        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.PROMOCION_VER));

        assertThat(servicio.buscar(sufijo, null)).hasSize(1);
        assertThatThrownBy(() -> servicio.guardar(nueva())).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> servicio.darDeBaja(creada.getId())).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> servicio.habilitar(creada.getId())).isInstanceOf(AuthorizationException.class);

        sesionUsuario.iniciarSesion(usuario, EnumSet.of(PermisoCodigo.VENTA_CREAR));
        assertThatThrownBy(() -> servicio.buscar("", null)).isInstanceOf(AuthorizationException.class);
    }

}
