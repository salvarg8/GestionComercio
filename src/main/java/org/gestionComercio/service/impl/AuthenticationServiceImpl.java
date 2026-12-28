package org.gestionComercio.service.impl;

import lombok.RequiredArgsConstructor;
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

@Service
@RequiredArgsConstructor
public class AuthenticationServiceImpl implements AuthenticationService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordService passwordService;

    @Override
    public Usuario authenticate(String username, String password) {
        Usuario usuario = usuarioRepository.findByUsuario(username)
                .orElseThrow(() ->
                        new AuthenticationException("Usuario o contraseña incorrectos."));

        if (usuario.getEstadoUsuario() != EstadoUsuario.ACTIVO) {
            throw new AuthenticationException("El usuario no está activo.");
        }

        if (!passwordService.matches(password, usuario.getPassword())) {
            throw new AuthenticationException("Usuario o contraseña incorrectos.");
        }

        return usuario;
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