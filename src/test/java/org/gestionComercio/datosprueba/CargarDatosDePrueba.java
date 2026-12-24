package org.gestionComercio.datosprueba;

import javafx.application.Application;
import javafx.application.HostServices;
import javafx.application.Platform;
import javafx.stage.Stage;
import org.gestionComercio.App;
import org.gestionComercio.config.SpringContext;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Suma a la base de desarrollo los datos de prueba de {@link DatosDePrueba}
 * (COM67), para probar a mano ventas, caja, stock, cuentas corrientes,
 * usuarios y roles.
 *
 * <p>Usa la base del perfil {@code dev} (la del docker-compose), o la que
 * indiquen las variables DB_SERVIDOR, DB_PUERTO, DB_BASE, DB_USUARIO y
 * DB_CONTRASENA. No borra ni modifica nada de lo que ya hay: sólo agrega.
 * Si los datos ya están cargados, no hace nada.
 *
 * <p>Se ejecuta con {@code scripts/datos-prueba/cargar-datos-prueba.ps1}, con
 * la aplicación cerrada. Ver {@code docs/pruebas/datos-de-prueba.md}.
 */
public final class CargarDatosDePrueba {

    private CargarDatosDePrueba() {
    }

    public static void main(String[] args) {

        System.setProperty("spring.profiles.active", System.getProperty("spring.profiles.active", "dev"));
        System.setProperty("spring.jpa.show-sql", "false");
        System.setProperty("backup.automatico", "false");

        // JavaFX sólo hace falta por HostServices, que piden algunos componentes de la aplicación.
        // (La clase principal no puede extender Application: Java pediría los módulos de JavaFX.)
        Application.launch(Carga.class, args);

        Throwable error = Carga.error;
        if (error != null) {
            System.err.println();
            System.err.println("No se pudieron cargar los datos de prueba: " + error.getMessage());
            error.printStackTrace();
            System.exit(1);
        }
        System.exit(0);
    }

    /** Levanta Spring, carga los datos y cierra. */
    public static final class Carga extends Application {

        private static Throwable error;

        @Override
        public void init() {

            HostServices hostServices = getHostServices();

            try (ConfigurableApplicationContext ctx = new SpringApplicationBuilder(App.class)
                    .initializers(c -> c.getBeanFactory().registerSingleton("hostServices", hostServices))
                    .run()) {

                SpringContext.setContext(ctx);
                new DatosDePrueba(ctx).cargar();

            } catch (Throwable e) {
                error = e;
            }
        }

        @Override
        public void start(Stage stage) {
            Platform.exit();
        }
    }
}
