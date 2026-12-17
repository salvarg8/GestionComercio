package org.gestionComercio.manual;

import javafx.application.Platform;
import javafx.stage.Stage;
import org.gestionComercio.App;
import org.gestionComercio.config.SpringContext;

import java.nio.file.Path;

/**
 * La aplicación real, con un guion que la recorre después de abrir el login
 * ({@link GuionCapturas}). Al terminar se cierra sin guardar el estado de la
 * ventana en esta PC (lo que sí hace la aplicación al salir).
 */
public class AplicacionCapturas extends App {

    static Path destino;

    static volatile Throwable error;

    @Override
    public void start(Stage primaryStage) {

        super.start(primaryStage);

        Thread guion = new Thread(() -> {
            try {
                new GuionCapturas(SpringContext.getContext(), primaryStage, destino).ejecutar();
            } catch (Throwable e) {
                error = e;
                e.printStackTrace();
            } finally {
                Platform.exit();
            }
        }, "guion-capturas");

        guion.setDaemon(true);
        guion.start();
    }

    @Override
    public void stop() {
        if (SpringContext.getContext() != null) {
            SpringContext.getContext().close();
        }
    }
}
