package org.gestionComercio.service.impl;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Cuenta los intentos fallidos de ingreso de cada usuario y lo bloquea por un
 * rato al llegar al límite. Está en la base para que valga en todas las PC.
 *
 * <p>Usa su propia transacción: el intento queda registrado aunque la operación
 * que pidió la contraseña (por ejemplo, un retiro de caja) se revierta.
 */
@Component
class IntentosIngreso {

    static final int LIMITE = 5;
    static final Duration BLOQUEO = Duration.ofMinutes(5);

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaccionNueva;

    IntentosIngreso(JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.transaccionNueva = new TransactionTemplate(transactionManager);
        this.transaccionNueva.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Cuánto falta para que el usuario pueda volver a intentar, o vacío si no está bloqueado. */
    Optional<Duration> bloqueo(String usuario) {
        return transaccionNueva.execute(status -> consultarBloqueo(clave(usuario)));
    }

    /**
     * Registra un intento fallido. Con un bloqueo ya vencido se empieza a contar de nuevo.
     *
     * @return cuánto dura el bloqueo si con este intento se llegó al límite, o vacío
     */
    Optional<Duration> registrarFallido(String usuario) {

        String clave = clave(usuario);

        return transaccionNueva.execute(status -> {

            // En una sola sentencia, para no perder intentos simultáneos desde dos PC.
            jdbc.update("""
                    insert into intentos_ingreso as i (clave, fallidos) values (?, 1)
                    on conflict (clave) do update
                    set fallidos = case when i.bloqueado_hasta <= now() then 1 else i.fallidos + 1 end,
                        bloqueado_hasta = case when i.bloqueado_hasta <= now() then null else i.bloqueado_hasta end
                    """, clave);

            jdbc.update("""
                    update intentos_ingreso set bloqueado_hasta = now() + make_interval(secs => ?)
                    where clave = ? and fallidos >= ? and bloqueado_hasta is null
                    """, BLOQUEO.toSeconds(), clave, LIMITE);

            return consultarBloqueo(clave);
        });
    }

    /** Un ingreso correcto vuelve el contador a cero. */
    void reiniciar(String usuario) {
        transaccionNueva.executeWithoutResult(status -> jdbc.update(
                "update intentos_ingreso set fallidos = 0, bloqueado_hasta = null where clave = ? and fallidos > 0",
                clave(usuario)));
    }

    private Optional<Duration> consultarBloqueo(String clave) {

        List<Long> segundos = jdbc.queryForList("""
                select ceil(extract(epoch from bloqueado_hasta - now()))::bigint
                from intentos_ingreso where clave = ? and bloqueado_hasta > now()
                """, Long.class, clave);

        return segundos.stream().findFirst().map(Duration::ofSeconds);
    }

    static String clave(String usuario) {
        String normalizado = usuario == null ? "" : usuario.trim().toLowerCase(Locale.ROOT);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(normalizado.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Falta SHA-256 en la instalación de Java", e);
        }
    }
}
