package org.gestionComercio.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.EstadoUsuario;
import org.gestionComercio.exception.AuthenticationException;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.repository.UsuarioRepository;
import org.gestionComercio.service.AuthenticationService;
import org.gestionComercio.service.PasswordService;
import org.gestionComercio.validation.PasswordPolicy;
import org.gestionComercio.validation.ValidationResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthenticationServiceImpl implements AuthenticationService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordService passwordService;
    private final IntentosIngreso intentosIngreso;

    /**
     * Un usuario inexistente, uno inactivo y una contraseña incorrecta se cuentan
     * y se informan igual: los mensajes no revelan qué usuarios existen. Que está
     * inactivo sólo se le dice a quien sabe la contraseña.
     */
    @Override
    public Usuario authenticate(String username, String password) {

        intentosIngreso.bloqueo(username).ifPresent(restante -> {
            throw bloqueado(restante);
        });

        Optional<Usuario> encontrado = usuarioRepository.findByUsuario(username);

        if (encontrado.isEmpty() || !passwordService.matches(password, encontrado.get().getPassword())) {
            throw rechazar(username, encontrado.isPresent());
        }

        Usuario usuario = encontrado.get();

        if (usuario.getEstadoUsuario() != EstadoUsuario.ACTIVO) {
            throw new AuthenticationException("El usuario no está activo.");
        }

        intentosIngreso.reiniciar(username);

        return usuario;
    }

    private AuthenticationException rechazar(String username, boolean existe) {

        Optional<Duration> bloqueo = intentosIngreso.registrarFallido(username);

        if (bloqueo.isEmpty()) {
            return new AuthenticationException("Usuario o contraseña incorrectos.");
        }

        // El texto de un usuario inexistente no va al log: puede ser una contraseña escrita en el campo equivocado.
        log.warn("Ingreso bloqueado por {} minutos después de {} intentos fallidos: {}",
                IntentosIngreso.BLOQUEO.toMinutes(), IntentosIngreso.LIMITE,
                existe ? "usuario " + username : "un usuario que no existe");

        return bloqueado(bloqueo.get());
    }

    private static AuthenticationException bloqueado(Duration restante) {

        long minutos = (restante.toSeconds() + 59) / 60;

        return new AuthenticationException("Demasiados intentos fallidos. Espere "
                + (minutos <= 1 ? "un minuto" : minutos + " minutos") + " y vuelva a intentar.");
    }

    @Override
    public boolean debeCambiarPassword(Usuario usuario, String password) {
        return usuario.isDebeCambiarPassword() || PasswordPolicy.INICIAL.equals(password);
    }

    @Override
    @Transactional
    public Usuario cambiarPasswordPendiente(String username, String passwordActual, String passwordNueva) {

        Usuario usuario = authenticate(username, passwordActual);

        ValidationResult result = new ValidationResult();
        PasswordPolicy.validar(passwordNueva, "passwordNueva", result);

        if (passwordNueva != null && passwordNueva.equals(passwordActual)) {
            result.addError("passwordNueva", "La nueva contraseña debe ser distinta de la actual.");
        }

        if (result.hasErrors()) {
            throw new ValidationException(result);
        }

        usuario.setPassword(passwordService.encode(passwordNueva));
        usuario.setDebeCambiarPassword(false);

        return usuarioRepository.save(usuario);
    }

    @Override
    public Usuario authenticateEncargado(String username, String password) {

        Usuario encargado = authenticate(username, password);

        if (debeCambiarPassword(encargado, password)) {
            throw new BusinessException("El usuario " + encargado.getUsuario()
                    + " tiene que ingresar al sistema y cambiar su contraseña antes de autorizar operaciones.");
        }

        return encargado;
    }
}