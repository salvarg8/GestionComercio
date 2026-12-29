package org.gestionComercio.exception;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.lang.reflect.InvocationTargetException;
import java.net.ConnectException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletionException;

import static org.assertj.core.api.Assertions.assertThat;

class ErroresInesperadosTest {

    private final Logger logger = (Logger) LoggerFactory.getLogger(ErroresInesperados.class);
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();

    private final List<String> avisos = new ArrayList<>();
    private final List<Runnable> pendientes = new ArrayList<>();

    @BeforeEach
    void capturarLog() {
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void soltarLog() {
        logger.detachAppender(logs);
    }

    /** Como JavaFX entrega lo que lanza un método de un controlador. */
    private static RuntimeException desdeJavaFx(Throwable causa) {
        return new RuntimeException(new InvocationTargetException(causa));
    }

    private ManejadorErroresNoCapturados manejador(boolean enInterfaz) {
        return new ManejadorErroresNoCapturados(e -> Optional.of("El servidor no responde."),
                () -> enInterfaz, pendientes::add,
                (esError, titulo, mensaje) -> avisos.add(esError + "|" + titulo + "|" + mensaje));
    }

    private void ocurre(ManejadorErroresNoCapturados manejador, Throwable error) {
        manejador.uncaughtException(Thread.currentThread(), error);
    }

    private void correrPendientes() {
        List<Runnable> tareas = List.copyOf(pendientes);
        pendientes.clear();
        tareas.forEach(Runnable::run);
    }

    @Test
    void registraElErrorConSuTraza() {

        ErroresInesperados.registrar("registrar la venta", new IllegalStateException("falla"));

        assertThat(logs.list).singleElement().satisfies(e -> {
            assertThat(e.getLevel()).isEqualTo(Level.ERROR);
            assertThat(e.getFormattedMessage()).contains("registrar la venta");
            assertThat(e.getThrowableProxy().getMessage()).isEqualTo("falla");
            assertThat(e.getThrowableProxy().getStackTraceElementProxyArray()).isNotEmpty();
        });
    }

    @Test
    void noRegistraLosErroresDeNegocioAunqueVenganEnvueltos() {

        BusinessException negocio = new BusinessException("Stock insuficiente");

        ErroresInesperados.registrar("x", negocio);
        ErroresInesperados.registrar("x", new AuthenticationException("Usuario o contraseña incorrectos."));
        ErroresInesperados.registrar("x", new CompletionException(negocio));
        ErroresInesperados.registrar("x", desdeJavaFx(negocio));

        assertThat(logs.list).isEmpty();
    }

    @Test
    void sinCapturarEnLaInterfazSeRegistraYSeAvisa() {

        ocurre(manejador(true), desdeJavaFx(new IllegalStateException("falla")));
        correrPendientes();

        assertThat(logs.list).hasSize(1);
        assertThat(avisos).singleElement().asString().startsWith("true|Ocurrió un error inesperado|");
    }

    @Test
    void sinConexionConLaBaseSeExplicaElMotivo() {

        ocurre(manejador(true), desdeJavaFx(new IllegalStateException(
                new SQLException("refused", "08001", new ConnectException("refused")))));
        correrPendientes();

        assertThat(logs.list).hasSize(1);
        assertThat(avisos).containsExactly("true|Sin conexión con la base de datos|El servidor no responde.");
    }

    @Test
    void sinConexionConOtroServicioNoCulpaALaBase() {

        ocurre(manejador(true), new IllegalStateException(new ConnectException("refused")));
        correrPendientes();

        assertThat(avisos).singleElement().asString().startsWith("true|Ocurrió un error inesperado|");
    }

    @Test
    void unaReglaDeNegocioSinCapturarSeMuestraPeroNoSeRegistra() {

        ocurre(manejador(true), desdeJavaFx(new BusinessException("La caja está cerrada.")));
        correrPendientes();

        assertThat(logs.list).isEmpty();
        assertThat(avisos).containsExactly("false|No se pudo completar la operación|La caja está cerrada.");
    }

    @Test
    void erroresSeguidosNoApilanVentanas() {

        ManejadorErroresNoCapturados manejador = manejador(true);

        ocurre(manejador, new IllegalStateException("uno"));
        ocurre(manejador, new IllegalStateException("dos"));
        correrPendientes();

        assertThat(logs.list).hasSize(2);
        assertThat(avisos).hasSize(1);

        ocurre(manejador, new IllegalStateException("tres"));
        correrPendientes();

        assertThat(avisos).hasSize(2);
    }

    @Test
    void enOtrosHilosSoloSeRegistra() {

        ocurre(manejador(false), new IllegalStateException("falla"));

        assertThat(logs.list).hasSize(1);
        assertThat(pendientes).isEmpty();
    }
}
