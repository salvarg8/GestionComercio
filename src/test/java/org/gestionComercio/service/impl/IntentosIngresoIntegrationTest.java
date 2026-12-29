package org.gestionComercio.service.impl;

import org.gestionComercio.support.PostgresTestcontainersConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** El límite de intentos contra PostgreSQL: la cuenta, el bloqueo y su vencimiento. */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({PostgresTestcontainersConfig.class, IntentosIngreso.class})
class IntentosIngresoIntegrationTest {

    @Autowired
    private IntentosIngreso intentos;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private String usuario;

    @BeforeEach
    void otroUsuario() {
        usuario = "u" + UUID.randomUUID();
    }

    private void fallar(int veces) {
        for (int i = 0; i < veces; i++) {
            intentos.registrarFallido(usuario);
        }
    }

    private int fallidos() {
        return jdbc.queryForObject("select fallidos from intentos_ingreso where clave = ?", Integer.class,
                IntentosIngreso.clave(usuario));
    }

    @Test
    @DisplayName("se bloquea al llegar al límite, no antes, y sin distinguir mayúsculas")
    void bloqueaAlLlegarAlLimite() {

        fallar(IntentosIngreso.LIMITE - 1);
        assertThat(intentos.bloqueo(usuario)).isEmpty();

        assertThat(intentos.registrarFallido(usuario.toUpperCase())).hasValueSatisfying(restante ->
                assertThat(restante).isBetween(IntentosIngreso.BLOQUEO.minusSeconds(5), IntentosIngreso.BLOQUEO));
        assertThat(intentos.bloqueo(usuario)).isPresent();
        assertThat(intentos.bloqueo("otro-" + usuario)).isEmpty();
    }

    @Test
    @DisplayName("el bloqueo vence solo y se vuelve a contar desde cero")
    void venceSolo() {

        fallar(IntentosIngreso.LIMITE);
        jdbc.update("update intentos_ingreso set bloqueado_hasta = now() - interval '1 second' where clave = ?",
                IntentosIngreso.clave(usuario));

        assertThat(intentos.bloqueo(usuario)).isEmpty();
        assertThat(intentos.registrarFallido(usuario)).isEmpty();
        assertThat(fallidos()).isEqualTo(1);
    }

    @Test
    @DisplayName("insistir durante el bloqueo no lo alarga")
    void noSeAlarga() {

        fallar(IntentosIngreso.LIMITE);
        jdbc.update("update intentos_ingreso set bloqueado_hasta = now() + interval '30 seconds' where clave = ?",
                IntentosIngreso.clave(usuario));
        fallar(3);

        assertThat(intentos.bloqueo(usuario)).hasValueSatisfying(restante ->
                assertThat(restante).isLessThanOrEqualTo(Duration.ofSeconds(30)));
    }

    @Test
    @DisplayName("un ingreso correcto reinicia el contador")
    void reiniciar() {

        fallar(IntentosIngreso.LIMITE - 1);
        intentos.reiniciar(usuario);
        fallar(IntentosIngreso.LIMITE - 1);

        assertThat(intentos.bloqueo(usuario)).isEmpty();
    }

    @Test
    @DisplayName("el intento queda registrado aunque se revierta la operación que pidió la contraseña")
    void sobreviveAlRollback() {

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            intentos.registrarFallido(usuario);
            status.setRollbackOnly();
        });

        assertThat(fallidos()).isEqualTo(1);
    }

    @Test
    @DisplayName("los intentos simultáneos desde varias PC se cuentan todos")
    void simultaneos() {

        IntStream.range(0, 4).parallel().forEach(i -> intentos.registrarFallido(usuario));

        assertThat(fallidos()).isEqualTo(4);
    }
}
