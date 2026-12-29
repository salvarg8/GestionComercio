package org.gestionComercio.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.gestionComercio.correo.CuentaCorreo;
import org.gestionComercio.correo.EnvioCorreo;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.EstadoUsuario;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.licencia.VerificadorLicencia;
import org.gestionComercio.repository.UsuarioRepository;
import org.gestionComercio.service.ConfiguracionCorreoService;
import org.gestionComercio.service.PasswordService;
import org.gestionComercio.service.RecuperacionPasswordService;
import org.gestionComercio.validation.PasswordPolicy;
import org.gestionComercio.validation.ValidationResult;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Optional;
import java.util.function.BiPredicate;

@Slf4j
@Service
@RequiredArgsConstructor
public class RecuperacionPasswordServiceImpl implements RecuperacionPasswordService {

    static final Duration VIGENCIA_EMAIL = Duration.ofMinutes(15);
    static final Duration VIGENCIA_SOPORTE = Duration.ofHours(48);

    /** Entre un email y otro al mismo usuario. */
    static final Duration ESPERA = Duration.ofMinutes(1);

    static final String COMO_SEGUIR = "Pídale a un administrador que le asigne una contraseña nueva. "
            + "Si es el único administrador, use \"Pedir ayuda a soporte\".";

    private static final String EMAIL = "EMAIL";
    private static final String SOPORTE = "SOPORTE";

    /** Sin 0, O, 1, I ni L, que se confunden al dictarlos. */
    private static final String LETRAS = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    private static final int LARGO_SOLICITUD = 12;

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UsuarioRepository usuarioRepository;
    private final PasswordService passwordService;
    private final IntentosIngreso intentos;
    private final ConfiguracionCorreoService correo;
    private final EnvioCorreo envio;
    private final VerificadorLicencia verificador;
    private final JdbcTemplate jdbc;

    /** Para comparar igual, y tardar lo mismo, cuando no hay ningún código pedido. */
    private volatile String hashFicticio;

    // ------------------------------------------------------------------
    // Por email
    // ------------------------------------------------------------------

    @Override
    public void enviarCodigo(String usuario) {

        exigirUsuario(usuario);

        CuentaCorreo cuenta;

        try {
            cuenta = correo.cuenta().orElseThrow(() -> new BusinessException(
                    "Este comercio no tiene configurado el envío de emails."));
            // Se prueba siempre, exista o no el usuario: el resultado no dice nada sobre él.
            envio.probarConexion(cuenta);
        } catch (BusinessException ex) {
            throw new BusinessException(ex.getMessage() + "\n\n" + COMO_SEGUIR, ex);
        }

        // Aparte: si se esperara el envío, la demora delataría a los usuarios que existen.
        Thread hilo = new Thread(() -> generarYEnviar(usuario, cuenta), "recuperar-contrasena");
        hilo.setDaemon(true);
        hilo.start();
    }

    private void generarYEnviar(String nombre, CuentaCorreo cuenta) {
        try {
            Usuario usuario = activo(nombre)
                    .filter(u -> u.getEmail() != null && !u.getEmail().isBlank())
                    .orElse(null);

            if (usuario == null) {
                return;
            }

            String codigo = String.format("%08d", RANDOM.nextInt(100_000_000));

            if (!registrar(usuario, EMAIL, passwordService.encode(codigo), VIGENCIA_EMAIL, ESPERA)) {
                return;
            }

            envio.enviar(cuenta, usuario.getEmail(), "Código para recuperar su contraseña", """
                    Hola, %s:

                    Se pidió recuperar la contraseña del usuario "%s" del sistema de gestión.

                    Su código es: %s

                    Vence en %d minutos y sirve una sola vez.

                    Si no lo pidió, no haga nada: su contraseña no cambió. No le pase este código a nadie.
                    """.formatted(usuario.getNombre(), usuario.getUsuario(), codigo, VIGENCIA_EMAIL.toMinutes()));

            log.info("Código de recuperación enviado al usuario {}", usuario.getUsuario());

        } catch (RuntimeException ex) {
            // EnvioCorreo ya registró el motivo; acá no hay a quién avisarle.
            log.warn("No se pudo enviar un código de recuperación: {}", ex.getClass().getSimpleName());
        }
    }

    @Override
    @Transactional
    public void cambiarConCodigo(String usuario, String codigo, String passwordNueva) {

        String ingresado = codigo == null ? "" : codigo.replaceAll("\\s", "");

        cambiar(usuario, EMAIL, passwordNueva,
                (guardado, encontrado) -> passwordService.matches(ingresado, guardado),
                "El código no es válido o venció. Revíselo o pida uno nuevo.");
    }

    // ------------------------------------------------------------------
    // Con soporte
    // ------------------------------------------------------------------

    @Override
    public String pedirASoporte(String usuario) {

        exigirUsuario(usuario);

        StringBuilder solicitud = new StringBuilder();

        for (int i = 0; i < LARGO_SOLICITUD; i++) {
            if (i > 0 && i % 4 == 0) {
                solicitud.append('-');
            }
            solicitud.append(LETRAS.charAt(RANDOM.nextInt(LETRAS.length())));
        }

        activo(usuario).ifPresent(u ->
                registrar(u, SOPORTE, solicitud.toString(), VIGENCIA_SOPORTE, Duration.ZERO));

        return solicitud.toString();
    }

    @Override
    @Transactional
    public void cambiarConSoporte(String usuario, String codigoSoporte, String passwordNueva) {
        cambiar(usuario, SOPORTE, passwordNueva,
                (solicitud, encontrado) -> encontrado != null
                        && verificador.esCodigoDeSoporte(codigoSoporte, solicitud, encontrado.getUsuario()),
                "El código de soporte no es válido para esta solicitud, ya se usó o venció. Pida uno nuevo.");
    }

    // ------------------------------------------------------------------
    // Común
    // ------------------------------------------------------------------

    private void cambiar(String nombre, String medio, String passwordNueva,
                         BiPredicate<String, Usuario> coincide, String mensajeSiNo) {

        exigirUsuario(nombre);

        String claveIntentos = "recuperar|" + nombre;

        intentos.bloqueo(claveIntentos).ifPresent(restante -> {
            throw demasiados(restante);
        });

        // Antes que el código, para no gastarlo con una contraseña que no se acepta.
        ValidationResult result = new ValidationResult();
        PasswordPolicy.validar(passwordNueva, "passwordNueva", result);
        if (result.hasErrors()) {
            throw new ValidationException(result);
        }

        Usuario usuario = activo(nombre).orElse(null);
        String guardado = usuario == null ? null : vigente(usuario, medio);

        boolean valido = coincide.test(guardado != null ? guardado : ficticio(), usuario) && guardado != null
                && marcarUsado(usuario, medio, guardado);

        if (!valido) {
            throw intentos.registrarFallido(claveIntentos)
                    .map(RecuperacionPasswordServiceImpl::demasiados)
                    .orElseGet(() -> new BusinessException(mensajeSiNo));
        }

        usuario.setPassword(passwordService.encode(passwordNueva));
        usuario.setDebeCambiarPassword(false);
        usuarioRepository.save(usuario);

        intentos.reiniciar(claveIntentos);
        // Si se bloqueó probando la contraseña que no recordaba, ya puede ingresar.
        intentos.reiniciar(nombre);

        log.info("Contraseña recuperada ({}): usuario {}", medio.toLowerCase(), usuario.getUsuario());
    }

    private Optional<Usuario> activo(String nombre) {
        return usuarioRepository.findByUsuario(nombre)
                .filter(u -> u.getEstadoUsuario() == EstadoUsuario.ACTIVO
                        && u.getEstadoRegistro() == EstadoRegistro.ACTIVO);
    }

    /** @return false si ya se pidió otro hace menos de la espera */
    private boolean registrar(Usuario usuario, String medio, String codigo, Duration vigencia, Duration espera) {
        return jdbc.update("""
                insert into codigos_recuperacion as c (usuario_id, medio, codigo, creado, vence, usado)
                values (?, ?, ?, now(), now() + make_interval(secs => ?), false)
                on conflict (usuario_id, medio) do update
                set codigo = excluded.codigo, creado = excluded.creado, vence = excluded.vence, usado = false
                where c.creado <= now() - make_interval(secs => ?)
                """, usuario.getId(), medio, codigo, vigencia.toSeconds(), espera.toSeconds()) > 0;
    }

    private String vigente(Usuario usuario, String medio) {
        return jdbc.queryForList("""
                        select codigo from codigos_recuperacion
                        where usuario_id = ? and medio = ? and not usado and vence > now()
                        """, String.class, usuario.getId(), medio)
                .stream().findFirst().orElse(null);
    }

    /** Condicionado al código leído: dos PC no lo pueden usar a la vez, ni sirve si se acaba de pedir otro. */
    private boolean marcarUsado(Usuario usuario, String medio, String codigo) {
        return jdbc.update("""
                update codigos_recuperacion set usado = true
                where usuario_id = ? and medio = ? and codigo = ? and not usado
                """, usuario.getId(), medio, codigo) > 0;
    }

    private String ficticio() {
        if (hashFicticio == null) {
            hashFicticio = passwordService.encode(String.valueOf(RANDOM.nextLong()));
        }
        return hashFicticio;
    }

    private static void exigirUsuario(String usuario) {
        if (usuario == null || usuario.isBlank()) {
            throw new BusinessException("Ingrese su usuario.");
        }
    }

    private static BusinessException demasiados(Duration restante) {
        long minutos = (restante.toSeconds() + 59) / 60;
        return new BusinessException("Demasiados intentos. Espere "
                + (minutos <= 1 ? "un minuto" : minutos + " minutos") + " y vuelva a intentar.");
    }
}
