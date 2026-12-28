package org.gestionComercio.exception;

import javafx.application.Platform;
import org.gestionComercio.util.dialog.Dialogs;

import java.sql.SQLException;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/**
 * Último recurso para las excepciones que ninguna pantalla captura (por
 * ejemplo, si se corta la base al ingresar): las registra en el log y, si
 * ocurrieron en la interfaz, le avisa al usuario. Las de otros hilos sólo se
 * registran.
 */
public final class ManejadorErroresNoCapturados implements Thread.UncaughtExceptionHandler {

    /** Muestra el aviso y espera a que se cierre. */
    @FunctionalInterface
    interface Aviso {
        void mostrar(boolean esError, String titulo, String mensaje);
    }

    private final Function<Throwable, Optional<String>> mensajeDeConexion;
    private final BooleanSupplier enInterfaz;
    private final Executor interfaz;
    private final Aviso aviso;

    /** Un error que se repite (por ejemplo, al dibujar la pantalla) no debe apilar ventanas. */
    private final AtomicBoolean avisando = new AtomicBoolean();

    /**
     * @param mensajeDeConexion mensaje para el usuario si el error es de conexión con la base, o vacío
     */
    public ManejadorErroresNoCapturados(Function<Throwable, Optional<String>> mensajeDeConexion) {
        this(mensajeDeConexion, Platform::isFxApplicationThread, Platform::runLater,
                (esError, titulo, mensaje) -> {
                    if (esError) {
                        Dialogs.error(titulo, mensaje);
                    } else {
                        Dialogs.advertencia(titulo, mensaje);
                    }
                });
    }

    ManejadorErroresNoCapturados(Function<Throwable, Optional<String>> mensajeDeConexion,
                                 BooleanSupplier enInterfaz, Executor interfaz, Aviso aviso) {
        this.mensajeDeConexion = mensajeDeConexion;
        this.enInterfaz = enInterfaz;
        this.interfaz = interfaz;
        this.aviso = aviso;
    }

    @Override
    public void uncaughtException(Thread hilo, Throwable error) {

        ErroresInesperados.registrar("no capturado en el hilo " + hilo.getName(), error);

        if (!enInterfaz.getAsBoolean() || !avisando.compareAndSet(false, true)) {
            return;
        }

        // Más tarde: JavaFX no permite abrir una ventana y esperarla mientras dibuja la pantalla.
        interfaz.execute(() -> {
            try {
                avisar(error);
            } catch (RuntimeException e) {
                ErroresInesperados.registrar("al avisar un error no capturado", e);
            } finally {
                avisando.set(false);
            }
        });
    }

    private void avisar(Throwable error) {

        Throwable causa = ErroresInesperados.causaReal(error);

        if (causa instanceof BusinessException) {
            aviso.mostrar(false, "No se pudo completar la operación", causa.getMessage());
            return;
        }

        Optional<String> conexion = esDeBaseDeDatos(error) ? mensajeDeConexion.apply(error) : Optional.empty();

        if (conexion.isPresent()) {
            aviso.mostrar(true, "Sin conexión con la base de datos", conexion.get());
            return;
        }

        aviso.mostrar(true, "Ocurrió un error inesperado", "Si el problema persiste, comuníquese con soporte.");
    }

    /** Una conexión rechazada también puede ser de otro servicio (ARCA, Mercado Pago). */
    private static boolean esDeBaseDeDatos(Throwable error) {
        for (Throwable causa = error; causa != null; causa = causa.getCause()) {
            if (causa instanceof SQLException) {
                return true;
            }
        }
        return false;
    }
}
