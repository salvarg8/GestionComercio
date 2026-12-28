package org.gestionComercio.service.impl;

import org.gestionComercio.backup.ConexionPostgres;
import org.gestionComercio.correo.CuentaCorreo;
import org.gestionComercio.correo.EnvioCorreo;
import org.gestionComercio.dto.correo.ConfiguracionCorreoDto;
import org.gestionComercio.entity.ConfiguracionCorreo;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.SeguridadCorreo;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.repository.ConfiguracionCorreoRepository;
import org.gestionComercio.security.SesionUsuario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConfiguracionCorreoServiceImplTest {

    private static final ConfiguracionCorreoDto COMPLETA = new ConfiguracionCorreoDto(true, " smtp.prueba.com ", 587,
            SeguridadCorreo.STARTTLS, "comercio", "comercio@prueba.com", false);

    private final ConfiguracionCorreo guardada = ConfiguracionCorreo.builder().build();
    private final ConfiguracionCorreoRepository repository = mock(ConfiguracionCorreoRepository.class);
    private final EnvioCorreo envio = mock(EnvioCorreo.class);
    private final SesionUsuario sesion = mock(SesionUsuario.class);

    private final ConfiguracionCorreoServiceImpl service = conClaveDeBase("clave-base");

    private ConfiguracionCorreoServiceImpl conClaveDeBase(String clave) {
        return new ConfiguracionCorreoServiceImpl(repository, envio,
                new ConexionPostgres("localhost", 5432, "base", "usuario", clave), sesion);
    }

    @BeforeEach
    void setUp() {
        when(repository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(guardada));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    @DisplayName("la contraseña se guarda cifrada, no se muestra y se conserva si se deja en blanco")
    void cifrada() {

        ConfiguracionCorreoDto dto = service.guardar(COMPLETA, "secreta-123");

        assertThat(dto.tieneClave()).isTrue();
        assertThat(dto.servidor()).isEqualTo("smtp.prueba.com");
        assertThat(new String(guardada.getClave(), StandardCharsets.ISO_8859_1)).doesNotContain("secreta-123");

        service.guardar(COMPLETA, " ");

        CuentaCorreo cuenta = service.cuenta().orElseThrow();
        assertThat(cuenta.clave()).isEqualTo("secreta-123");
        assertThat(cuenta.toString()).doesNotContain("secreta-123");
    }

    @Test
    @DisplayName("si cambió la contraseña de la base, pide volver a cargar la del correo")
    void cambioLaDeLaBase() {

        service.guardar(COMPLETA, "secreta-123");

        ConfiguracionCorreoServiceImpl despues = conClaveDeBase("otra-clave");
        assertThatThrownBy(despues::cuenta).isInstanceOf(BusinessException.class)
                .hasMessageContaining("Vuelva a cargarla");

        despues.guardar(COMPLETA, "secreta-456");
        assertThat(despues.cuenta().orElseThrow().clave()).isEqualTo("secreta-456");
    }

    @Test
    @DisplayName("habilitada exige todos los datos; deshabilitada no")
    void validacion() {

        ConfiguracionCorreoDto vacia = new ConfiguracionCorreoDto(true, "", 0, null, null, "sin-arroba", false);

        assertThatThrownBy(() -> service.guardar(vacia, null)).isInstanceOf(BusinessException.class)
                .hasMessageContainingAll("servidor", "puerto", "seguridad", "usuario", "contraseña", "remitente");
        verify(repository, never()).save(any());

        service.guardar(new ConfiguracionCorreoDto(false, "", null, null, null, null, false), null);

        assertThat(service.habilitado()).isFalse();
        assertThat(service.cuenta()).isEmpty();
    }

    @Test
    @DisplayName("la prueba usa lo que está en pantalla, sin guardarlo, y la contraseña guardada si no se escribió otra")
    void prueba() {

        service.guardar(COMPLETA, "secreta-123");
        ConfiguracionCorreoDto enPantalla = new ConfiguracionCorreoDto(false, "smtp.otro.com", 465,
                SeguridadCorreo.SSL, "otro", "otro@prueba.com", true);

        service.probar(enPantalla, "", " yo@prueba.com ");

        ArgumentCaptor<CuentaCorreo> cuenta = ArgumentCaptor.forClass(CuentaCorreo.class);
        verify(envio).enviar(cuenta.capture(), eq("yo@prueba.com"), anyString(), anyString());
        assertThat(cuenta.getValue()).isEqualTo(new CuentaCorreo("smtp.otro.com", 465, SeguridadCorreo.SSL, "otro",
                "secreta-123", "otro@prueba.com"));
        assertThat(guardada.getServidor()).isEqualTo("smtp.prueba.com");

        assertThatThrownBy(() -> service.probar(enPantalla, "", "no-es-email"))
                .hasMessageContaining("email válido");
    }

    @Test
    @DisplayName("ver, guardar y probar requieren el permiso")
    void permiso() {

        doThrow(new BusinessException("sin permiso")).when(sesion).requerirPermiso(PermisoCodigo.CORREO_CONFIGURAR);

        assertThatThrownBy(service::obtener).hasMessage("sin permiso");
        assertThatThrownBy(() -> service.guardar(COMPLETA, "x")).hasMessage("sin permiso");
        assertThatThrownBy(() -> service.probar(COMPLETA, "x", "yo@prueba.com")).hasMessage("sin permiso");
        verify(repository, never()).save(any());
    }
}
