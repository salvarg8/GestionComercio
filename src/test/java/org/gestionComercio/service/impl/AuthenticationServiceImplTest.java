package org.gestionComercio.service.impl;

import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.EstadoUsuario;
import org.gestionComercio.exception.AuthenticationException;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.repository.UsuarioRepository;
import org.gestionComercio.service.PasswordService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthenticationServiceImplTest {

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private PasswordService passwordService;

    @Mock
    private IntentosIngreso intentosIngreso;

    @InjectMocks
    private AuthenticationServiceImpl authenticationService;

    @Test
    @DisplayName("✓ usuario inexistente")
    void testAuthenticate_UsuarioInexistente() {
        // Arrange
        String username = "inexistente";
        String password = "password";
        when(usuarioRepository.findByUsuario(username)).thenReturn(Optional.empty());

        // Act & Assert
        AuthenticationException exception = assertThrows(AuthenticationException.class, () -> {
            authenticationService.authenticate(username, password);
        });
        assertEquals("Usuario o contraseña incorrectos.", exception.getMessage());
    }

    @Test
    @DisplayName("✓ contraseña incorrecta")
    void testAuthenticate_ContraseñaIncorrecta() {
        // Arrange
        String username = "usuario";
        String password = "wrongpassword";
        String encodedPassword = "encodedPassword";

        Usuario usuario = new Usuario();
        usuario.setUsuario(username);
        usuario.setPassword(encodedPassword);
        usuario.setEstadoUsuario(EstadoUsuario.ACTIVO);

        when(usuarioRepository.findByUsuario(username)).thenReturn(Optional.of(usuario));
        when(passwordService.matches(password, encodedPassword)).thenReturn(false);

        // Act & Assert
        AuthenticationException exception = assertThrows(AuthenticationException.class, () -> {
            authenticationService.authenticate(username, password);
        });
        assertEquals("Usuario o contraseña incorrectos.", exception.getMessage());
    }

    @Test
    @DisplayName("✓ usuario inactivo")
    void testAuthenticate_UsuarioInactivo() {
        // Arrange
        String username = "inactivo";
        String password = "password";

        Usuario usuario = new Usuario();
        usuario.setUsuario(username);
        usuario.setPassword("HASH");
        usuario.setEstadoUsuario(EstadoUsuario.INACTIVO); // Estado inactivo
        when(passwordService.matches(password, "HASH")).thenReturn(true);

        when(usuarioRepository.findByUsuario(username)).thenReturn(Optional.of(usuario));

        // Act & Assert
        AuthenticationException exception = assertThrows(AuthenticationException.class, () -> {
            authenticationService.authenticate(username, password);
        });
        assertEquals("El usuario no está activo.", exception.getMessage());
    }

    @Test
    @DisplayName("✓ usuario activo y contraseña correcta")
    void testAuthenticate_UsuarioActivoYContraseñaCorrecta() {
        // Arrange
        String username = "usuario";
        String password = "password";
        String encodedPassword = "encodedPassword";

        Usuario usuario = new Usuario();
        usuario.setUsuario(username);
        usuario.setPassword(encodedPassword);
        usuario.setEstadoUsuario(EstadoUsuario.ACTIVO);

        when(usuarioRepository.findByUsuario(username)).thenReturn(Optional.of(usuario));
        when(passwordService.matches(password, encodedPassword)).thenReturn(true);

        // Act
        Usuario result = authenticationService.authenticate(username, password);

        // Assert
        assertNotNull(result);
        assertEquals(username, result.getUsuario());
    }

    private String mensajeAlIngresar(String username, String password) {
        return assertThrows(AuthenticationException.class,
                () -> authenticationService.authenticate(username, password)).getMessage();
    }

    @Test
    @DisplayName("con la contraseña incorrecta, inexistente, inactivo y activo reciben el mismo mensaje")
    void noRevelaSiElUsuarioExiste() {
        usuarioActivo(false);
        String activo = mensajeAlIngresar("u", "mal");
        usuarioActivo(false).setEstadoUsuario(EstadoUsuario.INACTIVO);
        String inactivo = mensajeAlIngresar("u", "mal");

        assertEquals(activo, inactivo);
        assertEquals(activo, mensajeAlIngresar("nadie", "mal"));
        verify(intentosIngreso, times(2)).registrarFallido("u");
        verify(intentosIngreso).registrarFallido("nadie");
    }

    @Test
    @DisplayName("bloqueado se rechaza aunque la contraseña sea correcta, e indica cuánto falta")
    void bloqueado() {
        usuarioActivo(false);
        when(intentosIngreso.bloqueo("u")).thenReturn(Optional.of(Duration.ofSeconds(181)));
        assertTrue(mensajeAlIngresar("u", "actual1").contains("Espere 4 minutos"));

        when(intentosIngreso.bloqueo("u")).thenReturn(Optional.of(Duration.ofSeconds(20)));
        assertTrue(mensajeAlIngresar("u", "actual1").contains("Espere un minuto"));

        verify(intentosIngreso, never()).registrarFallido("u");
        verify(intentosIngreso, never()).reiniciar("u");
    }

    @Test
    @DisplayName("el intento que llega al límite ya informa el bloqueo; un ingreso correcto reinicia la cuenta")
    void llegaAlLimite() {
        usuarioActivo(false);
        when(intentosIngreso.registrarFallido("u")).thenReturn(Optional.of(Duration.ofMinutes(5)));
        assertTrue(mensajeAlIngresar("u", "mal").contains("Espere 5 minutos"));

        authenticationService.authenticate("u", "actual1");
        verify(intentosIngreso).reiniciar("u");
    }

    private Usuario usuarioActivo(boolean debeCambiar) {
        Usuario usuario = new Usuario();
        usuario.setUsuario("u");
        usuario.setPassword("HASH");
        usuario.setEstadoUsuario(EstadoUsuario.ACTIVO);
        usuario.setDebeCambiarPassword(debeCambiar);
        lenient().when(usuarioRepository.findByUsuario("u")).thenReturn(Optional.of(usuario));
        lenient().when(passwordService.matches("actual1", "HASH")).thenReturn(true);
        lenient().when(passwordService.matches("admin123", "HASH")).thenReturn(true);
        lenient().when(passwordService.encode("nueva123")).thenReturn("HASH_NUEVO");
        lenient().when(usuarioRepository.save(usuario)).thenReturn(usuario);
        return usuario;
    }

    @Test
    @DisplayName("debe cambiar la contraseña quien tiene la marca o sigue usando la inicial")
    void debeCambiarPassword() {
        assertTrue(authenticationService.debeCambiarPassword(usuarioActivo(true), "actual1"));
        assertTrue(authenticationService.debeCambiarPassword(usuarioActivo(false), "admin123"));
        assertFalse(authenticationService.debeCambiarPassword(usuarioActivo(false), "actual1"));
    }

    @Test
    @DisplayName("al cambiarla se borra la marca y no se vuelve a pedir")
    void cambiarPasswordPendiente() {
        Usuario usuario = usuarioActivo(true);

        assertSame(usuario, authenticationService.cambiarPasswordPendiente("u", "actual1", "nueva123"));

        assertEquals("HASH_NUEVO", usuario.getPassword());
        assertFalse(usuario.isDebeCambiarPassword());
        assertFalse(authenticationService.debeCambiarPassword(usuario, "nueva123"));
    }

    @Test
    @DisplayName("la nueva cumple la política y es distinta de la actual y de la inicial")
    void cambiarPasswordPendienteInvalida() {
        Usuario usuario = usuarioActivo(true);

        for (String nueva : new String[]{null, "", "123", "actual1", "admin123"}) {
            assertThrows(ValidationException.class,
                    () -> authenticationService.cambiarPasswordPendiente("u", "actual1", nueva));
        }
        assertThrows(AuthenticationException.class,
                () -> authenticationService.cambiarPasswordPendiente("u", "otra", "nueva123"));

        assertEquals("HASH", usuario.getPassword());
        assertTrue(usuario.isDebeCambiarPassword());
    }

    @Test
    @DisplayName("un encargado con el cambio pendiente no puede autorizar")
    void encargadoConCambioPendiente() {
        usuarioActivo(true);
        assertThrows(BusinessException.class, () -> authenticationService.authenticateEncargado("u", "actual1"));

        Usuario alDia = usuarioActivo(false);
        assertSame(alDia, authenticationService.authenticateEncargado("u", "actual1"));
        assertThrows(BusinessException.class, () -> authenticationService.authenticateEncargado("u", "admin123"));
    }
}
