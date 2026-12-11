package org.gestionComercio.service.impl;

import org.gestionComercio.dto.mercadopago.NuevaCajaMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.NuevaSucursalMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.SucursalMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.SucursalMercadoPagoDto.CajaMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.SucursalesMercadoPagoDto;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.exception.AuthorizationException;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.mercadopago.CredencialMercadoPago;
import org.gestionComercio.mercadopago.SucursalesMercadoPagoSimulado;
import org.gestionComercio.mercadopago.VerificadorMercadoPago;
import org.gestionComercio.mercadopago.VerificadorMercadoPagoSimulado;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.impl.mercadopago.ConfiguracionMercadoPagoVigente;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Alta y consulta de sucursales y cajas contra Mercado Pago simulado. */
class SucursalesMercadoPagoServiceImplTest {

    private static final String TOKEN = "APP_USR-token-de-prueba";

    private final VerificadorMercadoPagoSimulado verificador = new VerificadorMercadoPagoSimulado();
    private final SucursalesMercadoPagoSimulado api = new SucursalesMercadoPagoSimulado(verificador);
    private final ConfiguracionMercadoPagoVigente vigente = mock(ConfiguracionMercadoPagoVigente.class);
    private final SesionUsuario sesion = new SesionUsuario();
    private final SucursalesMercadoPagoServiceImpl servicio =
            new SucursalesMercadoPagoServiceImpl(vigente, verificador, api, sesion);

    @BeforeEach
    void setUp() {
        api.reiniciar(TOKEN);
        verificador.cuenta(TOKEN, new VerificadorMercadoPago.Cuenta("123", "COMERCIO", true));
        when(vigente.credencialGuardada()).thenReturn(new CredencialMercadoPago(TOKEN, null));
        sesion.iniciarSesion(Usuario.builder().usuario("admin").build(),
                EnumSet.of(PermisoCodigo.MERCADO_PAGO_CONFIGURAR));
    }

    private static NuevaSucursalMercadoPagoDto.NuevaSucursalMercadoPagoDtoBuilder sucursal() {
        return NuevaSucursalMercadoPagoDto.builder()
                .nombre("Centro")
                .externalId("SUC001")
                .calle("Córdoba")
                .numero("1234")
                .ciudad("Rosario")
                .provincia("Santa Fe")
                .coordenadas("-32.9468, -60.6393");
    }

    @Test
    @DisplayName("crea la sucursal y sus cajas; la consulta las muestra con external_id propuestos libres")
    void altaYConsulta() {

        SucursalMercadoPagoDto creada = servicio.crearSucursal(sucursal().build());

        assertThat(creada.externalId()).isEqualTo("SUC001");
        assertThat(creada.cajas()).isEmpty();
        assertThat(creada.externalIdCajaPropuesto()).isEqualTo("SUC001CAJA1");

        CajaMercadoPagoDto caja = servicio.crearCaja(NuevaCajaMercadoPagoDto.builder()
                .sucursalId(creada.id()).nombre("Caja 1").externalId("SUC001CAJA1").build());

        assertThat(caja.externalId()).isEqualTo("SUC001CAJA1");
        assertThat(caja.qrImprimir()).isNotBlank();

        SucursalesMercadoPagoDto consulta = servicio.consultar();

        assertThat(consulta.cuenta()).isEqualTo("COMERCIO");
        assertThat(consulta.externalIdSucursalPropuesto()).isEqualTo("SUC002");
        assertThat(consulta.sucursales()).singleElement().satisfies(s -> {
            assertThat(s.nombre()).isEqualTo("Centro");
            assertThat(s.cajas()).extracting(CajaMercadoPagoDto::externalId).containsExactly("SUC001CAJA1");
            assertThat(s.externalIdCajaPropuesto()).isEqualTo("SUC001CAJA2");
        });

        // La prueba de conexión encuentra la caja creada.
        assertThat(verificador.caja(new CredencialMercadoPago(TOKEN, null), "SUC001CAJA1")).isPresent();
    }

    @Test
    @DisplayName("reintentar la caja después de un corte no la duplica")
    void cajaReintentadaSinDuplicar() {

        SucursalMercadoPagoDto sucursal = servicio.crearSucursal(sucursal().build());
        NuevaCajaMercadoPagoDto caja = NuevaCajaMercadoPagoDto.builder()
                .sucursalId(sucursal.id()).nombre("Caja 1").externalId("SUC001CAJA1").build();

        api.cortarProxima();
        assertThatThrownBy(() -> servicio.crearCaja(caja))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("No se pudo confirmar")
                .hasMessageContaining("no se duplica");

        CajaMercadoPagoDto reintento = servicio.crearCaja(caja);

        assertThat(reintento.externalId()).isEqualTo("SUC001CAJA1");
        assertThat(api.altasDeCajas()).isEqualTo(1);

        // Con la misma clave y otro nombre Mercado Pago rechaza el pedido: se devuelve la caja ya creada.
        caja.setNombre("Caja uno");
        assertThat(servicio.crearCaja(caja).externalId()).isEqualTo("SUC001CAJA1");
        assertThat(api.altasDeCajas()).isEqualTo(1);
    }

    @Test
    @DisplayName("un external_id de caja que ya es de otra sucursal se rechaza")
    void cajaDeOtraSucursal() {

        api.agregarCaja(new VerificadorMercadoPago.Caja("7", "Otra", "CAJA1", "999", true, null));
        SucursalMercadoPagoDto sucursal = servicio.crearSucursal(sucursal().build());

        assertThatThrownBy(() -> servicio.crearCaja(NuevaCajaMercadoPagoDto.builder()
                .sucursalId(sucursal.id()).nombre("Caja 1").externalId("CAJA1").build()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Ya existe otra caja con el external_id CAJA1");
    }

    @Test
    @DisplayName("reintentar la sucursal no la duplica; otro nombre con el mismo external_id se rechaza")
    void sucursalReintentada() {

        api.cortarProxima();
        assertThatThrownBy(() -> servicio.crearSucursal(sucursal().build()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("no se duplica");

        assertThat(servicio.crearSucursal(sucursal().build()).externalId()).isEqualTo("SUC001");
        assertThat(api.altasDeSucursales()).isEqualTo(1);

        assertThatThrownBy(() -> servicio.crearSucursal(sucursal().nombre("Norte").build()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Ya existe la sucursal \"Centro\"");
        assertThat(api.altasDeSucursales()).isEqualTo(1);
    }

    @Test
    @DisplayName("valida los datos antes de llamar a Mercado Pago")
    void validaciones() {

        assertThatThrownBy(() -> servicio.crearSucursal(NuevaSucursalMercadoPagoDto.builder().build()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Falta el nombre")
                .hasMessageContaining("Falta la provincia")
                .hasMessageContaining("Faltan las coordenadas");

        assertThatThrownBy(() -> servicio.crearSucursal(sucursal().externalId("SUC-1").build()))
                .hasMessageContaining("sólo puede tener letras y números");
        assertThatThrownBy(() -> servicio.crearSucursal(sucursal().coordenadas("Rosario").build()))
                .hasMessageContaining("latitud y la longitud");
        // Invertidas: no caen en la Argentina.
        assertThatThrownBy(() -> servicio.crearSucursal(sucursal().coordenadas("-60.6393, -32.9468").build()))
                .hasMessageContaining("no corresponden a un lugar de la Argentina");

        assertThatThrownBy(() -> servicio.crearCaja(NuevaCajaMercadoPagoDto.builder()
                .sucursalId("1").nombre("Caja Nº1").externalId("CAJA 1").build()))
                .hasMessageContaining("El nombre de la caja")
                .hasMessageContaining("El external_id de la caja");

        assertThat(api.altasDeSucursales()).isZero();
        assertThat(api.altasDeCajas()).isZero();
        assertThat(verificador.tokensUsados()).isEmpty();
    }

    @Test
    @DisplayName("acepta coordenadas separadas por espacios o punto y coma")
    void formatosDeCoordenadas() {
        assertThat(servicio.crearSucursal(sucursal().coordenadas("  -32.9468 -60.6393 ").build())).isNotNull();
        assertThat(servicio.crearSucursal(sucursal().externalId("SUC002").coordenadas("-32.9;-60.6").build()))
                .isNotNull();
    }

    @Test
    @DisplayName("un token inválido se informa")
    void tokenInvalido() {
        when(vigente.credencialGuardada()).thenReturn(new CredencialMercadoPago("APP_USR-otro", null));

        assertThatThrownBy(servicio::consultar)
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("rechazó las credenciales");
    }

    @Test
    @DisplayName("sin MERCADO_PAGO_CONFIGURAR no se consulta ni se crea")
    void permiso() {
        sesion.iniciarSesion(Usuario.builder().usuario("cajero").build(), EnumSet.of(PermisoCodigo.VENTA_CREAR));

        assertThatThrownBy(servicio::consultar).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> servicio.crearSucursal(sucursal().build())).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> servicio.crearCaja(new NuevaCajaMercadoPagoDto("1", "Caja", "CAJA1")))
                .isInstanceOf(AuthorizationException.class);
        assertThat(verificador.tokensUsados()).isEmpty();
    }

    @Test
    @DisplayName("propone external_id libres")
    void propuestos() {
        assertThat(SucursalesMercadoPagoServiceImpl.proponerSucursal(List.of())).isEqualTo("SUC001");
        assertThat(SucursalesMercadoPagoServiceImpl.proponerSucursal(List.of("suc001", "SUC003"))).isEqualTo("SUC002");
        assertThat(SucursalesMercadoPagoServiceImpl.proponerCaja("SUC001", List.of("SUC001CAJA1")))
                .isEqualTo("SUC001CAJA2");
        // Sin external_id de sucursal, o uno que no sirve de prefijo.
        assertThat(SucursalesMercadoPagoServiceImpl.proponerCaja(null, List.of())).isEqualTo("CAJA1");
        assertThat(SucursalesMercadoPagoServiceImpl.proponerCaja("X".repeat(39), List.of())).isEqualTo("CAJA1");
        assertThat(SucursalesMercadoPagoServiceImpl.enArgentina(new BigDecimal("-54.8"), new BigDecimal("-68.3")))
                .isTrue();
    }

}
