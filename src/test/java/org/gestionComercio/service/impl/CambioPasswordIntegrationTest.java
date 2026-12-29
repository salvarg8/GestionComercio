package org.gestionComercio.service.impl;

import org.gestionComercio.bootstrap.DataInitializer;
import org.gestionComercio.config.JpaAuditingConfig;
import org.gestionComercio.config.AuditorProvider;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.exception.AuthenticationException;
import org.gestionComercio.repository.UsuarioRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.AuthenticationService;
import org.gestionComercio.support.PostgresTestcontainersConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** El cambio de contraseña obligatorio de una instalación nueva, contra PostgreSQL y con BCrypt. */
@DataJpaTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresTestcontainersConfig.class, DataInitializer.class, BCryptPasswordService.class,
        AuthenticationServiceImpl.class, IntentosIngreso.class, SesionUsuario.class, JpaAuditingConfig.class, AuditorProvider.class})
class CambioPasswordIntegrationTest {

    @Autowired
    private DataInitializer datosIniciales;

    @Autowired
    private AuthenticationService autenticacion;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private TestEntityManager em;

    @BeforeEach
    void instalacionNueva() {
        datosIniciales.run();
        em.flush();
        em.clear();
    }

    @Test
    @DisplayName("el admin inicial tiene que cambiar admin123 y después no se le vuelve a pedir")
    void adminInicial() {

        assertTrue(autenticacion.debeCambiarPassword(autenticacion.authenticate("admin", "admin123"), "admin123"));

        autenticacion.cambiarPasswordPendiente("admin", "admin123", "mi-clave-1");
        em.flush();
        em.clear();

        // Otro arranque de la aplicación no repone la contraseña ni la marca.
        datosIniciales.run();

        assertThrows(AuthenticationException.class, () -> autenticacion.authenticate("admin", "admin123"));
        assertFalse(autenticacion.debeCambiarPassword(
                autenticacion.authenticate("admin", "mi-clave-1"), "mi-clave-1"));
    }

    @Test
    @DisplayName("en una instalación existente sin la marca, sólo se le pide a quien usa admin123")
    void instalacionExistente() {

        Usuario admin = usuarios.findByUsuario("admin").orElseThrow();
        admin.setDebeCambiarPassword(false);
        em.flush();
        em.clear();

        assertTrue(autenticacion.debeCambiarPassword(autenticacion.authenticate("admin", "admin123"), "admin123"));

        autenticacion.cambiarPasswordPendiente("admin", "admin123", "mi-clave-1");

        assertFalse(autenticacion.debeCambiarPassword(
                autenticacion.authenticate("admin", "mi-clave-1"), "mi-clave-1"));
    }
}
