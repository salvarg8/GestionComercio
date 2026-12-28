package org.gestionComercio.service.impl;

import com.icegreen.greenmail.configuration.GreenMailConfiguration;
import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;
import jakarta.mail.internet.MimeMessage;
import org.gestionComercio.backup.ConexionPostgres;
import org.gestionComercio.bootstrap.DataInitializer;
import org.gestionComercio.config.AuditorProvider;
import org.gestionComercio.config.JpaAuditingConfig;
import org.gestionComercio.correo.EnvioCorreo;
import org.gestionComercio.dto.correo.ConfiguracionCorreoDto;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.EstadoUsuario;
import org.gestionComercio.enums.SeguridadCorreo;
import org.gestionComercio.exception.AuthenticationException;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.licencia.LicenciasDePrueba;
import org.gestionComercio.licencia.VerificadorLicencia;
import org.gestionComercio.repository.ConfiguracionCorreoRepository;
import org.gestionComercio.repository.UsuarioRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.AuthenticationService;
import org.gestionComercio.service.RecuperacionPasswordService;
import org.gestionComercio.support.PostgresTestcontainersConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Properties;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/** Recuperar la contraseña contra PostgreSQL y un servidor SMTP reales, sin transacción de test: se envía en otro hilo. */
@DataJpaTest(properties = {
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@ExtendWith(OutputCaptureExtension.class)
@Import({PostgresTestcontainersConfig.class, DataInitializer.class, BCryptPasswordService.class,
        AuthenticationServiceImpl.class, IntentosIngreso.class, SesionUsuario.class, JpaAuditingConfig.class,
        AuditorProvider.class, ConfiguracionCorreoServiceImpl.class, RecuperacionPasswordServiceImpl.class,
        RecuperacionPasswordIntegrationTest.Config.class})
class RecuperacionPasswordIntegrationTest {

    private static final String CLAVE_CORREO = "clave-del-correo";
    private static final String ANTERIOR = "anterior-1";
    private static final String NUEVA = "nueva-clave-2";
    private static final String CODIGO_INVALIDO = "El código no es válido o venció. Revíselo o pida uno nuevo.";

    private final GreenMail smtp = new GreenMail(new ServerSetup(0, "127.0.0.1", ServerSetup.PROTOCOL_SMTPS))
            .withConfiguration(GreenMailConfiguration.aConfig().withUser("comercio@prueba.com", "comercio",
                    CLAVE_CORREO));

    @TestConfiguration
    static class Config {

        @Bean
        EnvioCorreo envioCorreo() {
            // El servidor de prueba usa un certificado propio.
            Properties p = new Properties();
            p.setProperty("mail.smtp.ssl.trust", "*");
            p.setProperty("mail.smtp.ssl.checkserveridentity", "false");
            return new EnvioCorreo(p);
        }

        @Bean
        VerificadorLicencia verificadorLicencia() {
            return LicenciasDePrueba.verificador();
        }

        @Bean
        ConexionPostgres conexionPostgres() {
            return new ConexionPostgres("localhost", 5432, "base", "usuario", "clave-de-la-base");
        }
    }

    @Autowired
    private DataInitializer datosIniciales;

    @Autowired
    private RecuperacionPasswordService recuperacion;

    @Autowired
    private AuthenticationService autenticacion;

    @Autowired
    private BCryptPasswordService passwords;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private ConfiguracionCorreoRepository configuraciones;

    @Autowired
    private EnvioCorreo envio;

    @Autowired
    private ConexionPostgres conexion;

    @Autowired
    private JdbcTemplate jdbc;

    private String usuario;

    @BeforeEach
    void preparar() {
        smtp.start();
        datosIniciales.run();
        configurarCorreo(true, smtp.getSmtps().getPort(), CLAVE_CORREO);
        usuario = crear("ana", "ana@prueba.com", EstadoUsuario.ACTIVO);
    }

    @AfterEach
    void detener() {
        smtp.stop();
    }

    private void configurarCorreo(boolean habilitada, int puerto, String clave) {
        // Con otra sesión, que tiene el permiso.
        new ConfiguracionCorreoServiceImpl(configuraciones, envio, conexion, mock(SesionUsuario.class))
                .guardar(new ConfiguracionCorreoDto(habilitada, "127.0.0.1", puerto, SeguridadCorreo.SSL, "comercio",
                        "comercio@prueba.com", false), clave);
    }

    private String crear(String prefijo, String email, EstadoUsuario estado) {

        Usuario admin = usuarios.findByUsuario("admin").orElseThrow();
        String unico = UUID.randomUUID().toString().substring(0, 8);

        return usuarios.save(Usuario.builder().usuario(prefijo + "-" + unico).password(passwords.encode(ANTERIOR))
                .nombre("Ana").apellido("Prueba").email(email).estadoUsuario(estado)
                .empresa(admin.getEmpresa()).rol(admin.getRol()).tipoDocumento(admin.getTipoDocumento())
                .documento(unico).build()).getUsuario();
    }

    /** Pide el código y espera a que termine el hilo que lo envía. */
    private void pedir(String nombre) throws InterruptedException {
        recuperacion.enviarCodigo(nombre);
        for (Thread hilo : Thread.getAllStackTraces().keySet()) {
            if ("recuperar-contrasena".equals(hilo.getName())) {
                hilo.join(20_000);
                assertThat(hilo.isAlive()).isFalse();
            }
        }
    }

    private String ultimoCodigo() throws Exception {
        MimeMessage[] mensajes = smtp.getReceivedMessages();
        assertThat(mensajes).isNotEmpty();
        Matcher codigo = Pattern.compile("Su código es: (\\d{8})\\b")
                .matcher(mensajes[mensajes.length - 1].getContent().toString());
        assertThat(codigo.find()).isTrue();
        return codigo.group(1);
    }

    private void adelantar(String nombre, String intervalo) {
        assertThat(jdbc.update("""
                update codigos_recuperacion set creado = creado - ?::interval, vence = vence - ?::interval
                where usuario_id = (select id from usuarios where usuario = ?)
                """, intervalo, intervalo, nombre)).isPositive();
    }

    private void ingresaCon(String nombre, String password) {
        assertThatCode(() -> autenticacion.authenticate(nombre, password)).doesNotThrowAnyException();
    }

    private static String distinto(String codigo) {
        return (codigo.charAt(0) == '9' ? '0' : (char) (codigo.charAt(0) + 1)) + codigo.substring(1);
    }

    // ------------------------------------------------------------------
    // Por email
    // ------------------------------------------------------------------

    @Test
    @DisplayName("con el código del email elige otra contraseña, una sola vez, y nada secreto queda en el log ni en la base")
    void porEmail(CapturedOutput log) throws Exception {

        pedir(usuario);

        MimeMessage mensaje = smtp.getReceivedMessages()[0];
        String codigo = ultimoCodigo();

        assertThat(smtp.getReceivedMessages()).hasSize(1);
        assertThat(mensaje.getAllRecipients()[0]).hasToString("ana@prueba.com");
        assertThat(mensaje.getFrom()[0]).hasToString("comercio@prueba.com");
        assertThat(jdbc.queryForObject("select codigo from codigos_recuperacion where usuario_id = "
                + "(select id from usuarios where usuario = ?)", String.class, usuario))
                .startsWith("$2").doesNotContain(codigo);

        recuperacion.cambiarConCodigo(usuario, " " + codigo.substring(0, 4) + " " + codigo.substring(4), NUEVA);

        ingresaCon(usuario, NUEVA);
        assertThatThrownBy(() -> autenticacion.authenticate(usuario, ANTERIOR))
                .isInstanceOf(AuthenticationException.class);
        assertThatThrownBy(() -> recuperacion.cambiarConCodigo(usuario, codigo, "otra-clave-3"))
                .isInstanceOf(BusinessException.class).hasMessage(CODIGO_INVALIDO);
        ingresaCon(usuario, NUEVA);

        assertThat(log.getAll()).contains("Contraseña recuperada")
                .doesNotContain(codigo).doesNotContain(NUEVA).doesNotContain(CLAVE_CORREO);
    }

    @Test
    @DisplayName("un código vencido no sirve")
    void vencido() throws Exception {

        pedir(usuario);
        adelantar(usuario, "16 minutes");

        String codigo = ultimoCodigo();
        assertThatThrownBy(() -> recuperacion.cambiarConCodigo(usuario, codigo, NUEVA)).hasMessage(CODIGO_INVALIDO);
        ingresaCon(usuario, ANTERIOR);
    }

    @Test
    @DisplayName("pedir otro anula el anterior, y no se manda otro antes del minuto")
    void reemplazado() throws Exception {

        pedir(usuario);
        String primero = ultimoCodigo();

        pedir(usuario);
        assertThat(smtp.getReceivedMessages()).hasSize(1);

        adelantar(usuario, "61 seconds");
        pedir(usuario);
        assertThat(smtp.getReceivedMessages()).hasSize(2);
        String segundo = ultimoCodigo();

        assertThatThrownBy(() -> recuperacion.cambiarConCodigo(usuario, primero, NUEVA)).hasMessage(CODIGO_INVALIDO);
        recuperacion.cambiarConCodigo(usuario, segundo, NUEVA);
        ingresaCon(usuario, NUEVA);
    }

    @Test
    @DisplayName("si no existe, está inactivo o no tiene email, responde igual y no manda nada")
    void mismaRespuesta() throws Exception {

        String[] sinCodigo = {"no-existe", crear("baja", "baja@prueba.com", EstadoUsuario.INACTIVO),
                crear("sin", null, EstadoUsuario.ACTIVO)};

        for (String nombre : sinCodigo) {
            pedir(nombre);
            assertThatThrownBy(() -> recuperacion.cambiarConCodigo(nombre, "12345678", NUEVA))
                    .as(nombre).isInstanceOf(BusinessException.class).hasMessage(CODIGO_INVALIDO);
        }

        assertThat(smtp.getReceivedMessages()).isEmpty();
    }

    @Test
    @DisplayName("si se lo desactiva después de pedirlo, el código ya no sirve")
    void desactivadoDespues() throws Exception {

        pedir(usuario);
        String codigo = ultimoCodigo();
        jdbc.update("update usuarios set estado_usuario = 'INACTIVO' where usuario = ?", usuario);

        assertThatThrownBy(() -> recuperacion.cambiarConCodigo(usuario, codigo, NUEVA)).hasMessage(CODIGO_INVALIDO);
    }

    @Test
    @DisplayName("al quinto intento se bloquea, incluso con el código correcto y aunque el usuario no exista")
    void intentosLimitados() throws Exception {

        pedir(usuario);
        String codigo = ultimoCodigo();

        for (String nombre : new String[]{usuario, "inexistente"}) {
            for (int i = 1; i < IntentosIngreso.LIMITE; i++) {
                assertThatThrownBy(() -> recuperacion.cambiarConCodigo(nombre, distinto(codigo), NUEVA))
                        .hasMessage(CODIGO_INVALIDO);
            }
            assertThatThrownBy(() -> recuperacion.cambiarConCodigo(nombre, distinto(codigo), NUEVA))
                    .hasMessageStartingWith("Demasiados intentos.");
            assertThatThrownBy(() -> recuperacion.cambiarConCodigo(nombre, codigo, NUEVA))
                    .hasMessageStartingWith("Demasiados intentos.");
        }

        // El bloqueo es de la recuperación: con la contraseña se sigue pudiendo ingresar.
        ingresaCon(usuario, ANTERIOR);
    }

    @Test
    @DisplayName("una contraseña que no se acepta no gasta el código")
    void passwordInvalida() throws Exception {

        pedir(usuario);
        String codigo = ultimoCodigo();

        assertThatThrownBy(() -> recuperacion.cambiarConCodigo(usuario, codigo, "1"))
                .isInstanceOf(ValidationException.class);

        recuperacion.cambiarConCodigo(usuario, codigo, NUEVA);
        ingresaCon(usuario, NUEVA);
    }

    @Test
    @DisplayName("si el ingreso estaba bloqueado por intentos fallidos, al recuperarla se puede ingresar")
    void desbloqueaElIngreso() throws Exception {

        for (int i = 0; i < IntentosIngreso.LIMITE; i++) {
            assertThatThrownBy(() -> autenticacion.authenticate(usuario, "no-la-recuerdo"))
                    .isInstanceOf(AuthenticationException.class);
        }

        pedir(usuario);
        recuperacion.cambiarConCodigo(usuario, ultimoCodigo(), NUEVA);

        ingresaCon(usuario, NUEVA);
    }

    @Test
    @DisplayName("sin correo configurado, sin conexión o con la cuenta rechazada explica cómo seguir, exista o no el usuario")
    void sinCorreo(CapturedOutput log) {

        for (String nombre : new String[]{usuario, "no-existe"}) {

            configurarCorreo(false, smtp.getSmtps().getPort(), CLAVE_CORREO);
            assertThatThrownBy(() -> recuperacion.enviarCodigo(nombre))
                    .hasMessageContaining("no tiene configurado").hasMessageContaining("administrador")
                    .hasMessageContaining("soporte");

            // Nadie escucha en el puerto 1.
            configurarCorreo(true, 1, CLAVE_CORREO);
            assertThatThrownBy(() -> recuperacion.enviarCodigo(nombre))
                    .hasMessageContaining("internet").hasMessageContaining("soporte");

            configurarCorreo(true, smtp.getSmtps().getPort(), "clave-equivocada");
            assertThatThrownBy(() -> recuperacion.enviarCodigo(nombre))
                    .hasMessageContaining("rechazó").hasMessageContaining("soporte");
        }

        assertThat(log.getAll()).doesNotContain(CLAVE_CORREO).doesNotContain("clave-equivocada");
    }

    // ------------------------------------------------------------------
    // Con soporte
    // ------------------------------------------------------------------

    @Test
    @DisplayName("el código de soporte sirve sin correo, una vez y sólo para esa solicitud y ese usuario")
    void conSoporte() {

        configurarCorreo(false, 1, CLAVE_CORREO);

        String anterior = recuperacion.pedirASoporte(usuario);
        String solicitud = recuperacion.pedirASoporte(usuario);
        assertThat(solicitud).matches("[2-9A-Z]{4}-[2-9A-Z]{4}-[2-9A-Z]{4}").isNotEqualTo(anterior);

        for (String ajeno : new String[]{LicenciasDePrueba.codigoSoporte(anterior, usuario),
                LicenciasDePrueba.codigoSoporte(solicitud, "admin"), solicitud}) {
            assertThatThrownBy(() -> recuperacion.cambiarConSoporte(usuario, ajeno, NUEVA))
                    .hasMessageContaining("no es válido");
        }

        String codigo = LicenciasDePrueba.codigoSoporte(solicitud, usuario);
        recuperacion.cambiarConSoporte(usuario, codigo, NUEVA);
        ingresaCon(usuario, NUEVA);

        assertThatThrownBy(() -> recuperacion.cambiarConSoporte(usuario, codigo, "otra-clave-3"))
                .hasMessageContaining("ya se usó");
        ingresaCon(usuario, NUEVA);
    }

    @Test
    @DisplayName("el código de soporte vence, y no sirve para un usuario inactivo o que no existe")
    void soporteVencidoOInactivo() {

        String solicitud = recuperacion.pedirASoporte(usuario);
        adelantar(usuario, "49 hours");
        assertThatThrownBy(() -> recuperacion.cambiarConSoporte(usuario,
                LicenciasDePrueba.codigoSoporte(solicitud, usuario), NUEVA)).hasMessageContaining("venció");

        for (String nombre : new String[]{crear("baja", null, EstadoUsuario.INACTIVO), "nadie"}) {
            String pedida = recuperacion.pedirASoporte(nombre);
            assertThat(pedida).hasSameSizeAs(solicitud);
            assertThatThrownBy(() -> recuperacion.cambiarConSoporte(nombre,
                    LicenciasDePrueba.codigoSoporte(pedida, nombre), NUEVA)).hasMessageContaining("no es válido");
        }
    }
}
