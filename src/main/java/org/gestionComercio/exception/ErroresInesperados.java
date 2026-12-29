package org.gestionComercio.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.InvocationTargetException;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;

/**
 * Deja en el log, con su traza, los errores que al usuario sólo se le muestran
 * como "comuníquese con soporte". Las reglas de negocio (BusinessException) no
 * son fallas: el usuario ve el motivo y no se registran.
 */
public final class ErroresInesperados {

    private static final Logger log = LoggerFactory.getLogger(ErroresInesperados.class);

    private ErroresInesperados() {
    }

    /**
     * @param operacion qué se estaba haciendo, sin datos sensibles (contraseñas, tokens, certificados)
     */
    public static void registrar(String operacion, Throwable error) {
        if (!(causaReal(error) instanceof BusinessException)) {
            log.error("Error inesperado: {}", operacion, error);
        }
    }

    /**
     * El error original, sin lo que le agregan los hilos en segundo plano y
     * JavaFX al llamar a los métodos de los controladores (los envuelve en una
     * RuntimeException con una InvocationTargetException).
     */
    static Throwable causaReal(Throwable error) {

        Throwable actual = error;

        while (actual != null && actual.getCause() != null && esEnvoltorio(actual)) {
            actual = actual.getCause();
        }
        return actual;
    }

    private static boolean esEnvoltorio(Throwable error) {
        return error instanceof InvocationTargetException
                || error instanceof CompletionException
                || error instanceof ExecutionException
                || error.getCause() instanceof InvocationTargetException;
    }
}
