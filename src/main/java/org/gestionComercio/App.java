package org.gestionComercio;

import javafx.application.Application;
import javafx.application.HostServices;
import javafx.application.Platform;
import javafx.stage.Stage;
import org.gestionComercio.backup.MonitorRestauracion;
import org.gestionComercio.backup.RestauracionEnCursoException;
import org.gestionComercio.config.SpringContext;
import org.gestionComercio.config.conexion.DatosConexion;
import org.gestionComercio.config.conexion.DiagnosticoConexion;
import org.gestionComercio.config.conexion.EntornoArranque;
import org.gestionComercio.controller.conexion.ConexionDialog;
import org.gestionComercio.exception.ManejadorErroresNoCapturados;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.navigation.Navigator;
import org.gestionComercio.navigation.StageManager;
import org.gestionComercio.util.ImageUtils;
import org.gestionComercio.util.dialog.Dialogs;
import org.gestionComercio.version.ControlVersion;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Optional;

@SpringBootApplication
public class App extends Application {

    private final EntornoArranque entorno = EntornoArranque.delSistema();

    private ConfigurableApplicationContext context;

    private HostServices hostServices;

    /** Error que impidió levantar Spring y que se le muestra al usuario. */
    private Throwable errorDeArranque;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void init() {
        // HostServices abre archivos con la aplicación del sistema (por ejemplo,
        // los comprobantes en PDF). Spring corre en modo headless, sin java.awt.Desktop.
        hostServices = getHostServices();

        // Carpeta de conexion.properties, logs y copias (application-prod.properties).
        entorno.publicarDirectorio();

        Thread.setDefaultUncaughtExceptionHandler(new ManejadorErroresNoCapturados(this::mensajeDeConexion));

        // Instalada, la carpeta de la aplicación no admite escritura: los logos van a la de datos.
        if (entorno.esProduccion() && System.getProperty(ImageUtils.PROPIEDAD_CARPETA_LOGOS) == null) {
            System.setProperty(ImageUtils.PROPIEDAD_CARPETA_LOGOS,
                    entorno.directorio().resolve("logos").toAbsolutePath().toString());
        }

        errorDeArranque = iniciarSpring();

        // Otra PC restaurando la base, un problema de conexión o una base de una versión
        // más nueva se avisan en start();
        // cualquier otro error corta el arranque como siempre.
        if (errorDeArranque != null
                && buscarCausa(errorDeArranque, RestauracionEnCursoException.class) == null
                && mensajeDeConexion(errorDeArranque).isEmpty()
                && ControlVersion.mensajeSiNoArranca().isEmpty()) {
            throw errorDeArranque instanceof RuntimeException runtime
                    ? runtime
                    : new IllegalStateException(errorDeArranque);
        }
    }

    /** Levanta Spring. Devuelve null si arrancó, o el error si no. */
    private Throwable iniciarSpring() {

        SpringApplicationBuilder builder = new SpringApplicationBuilder(App.class)
                .initializers(ctx -> ctx.getBeanFactory().registerSingleton("hostServices", hostServices));

        // Sin perfil indicado, arranca como la aplicación instalada.
        if (entorno.perfilesIndicados().length == 0) {
            builder.profiles(EntornoArranque.PERFIL_PRODUCCION);
        }

        try {
            context = builder.run();
        } catch (RuntimeException ex) {
            return ex;
        }
        SpringContext.setContext(context);
        return null;
    }

    @Override
    public void start(Stage primaryStage) {

        if (errorDeArranque != null) {

            Throwable restauracion = buscarCausa(errorDeArranque, RestauracionEnCursoException.class);

            if (restauracion != null) {
                Dialogs.advertencia("No se puede iniciar la aplicación", restauracion.getMessage());
                Platform.exit();
                return;
            }

            Optional<String> problemaDeConexion = mensajeDeConexion(errorDeArranque);

            if (problemaDeConexion.isEmpty()) {
                Dialogs.advertencia("No se puede iniciar la aplicación",
                        ControlVersion.mensajeSiNoArranca().orElseThrow());
                Platform.exit();
                return;
            }

            boolean conectado = ConexionDialog.mostrar(
                    problemaDeConexion.get(),
                    datosConexion(),
                    entorno.esProduccion(),
                    entorno.archivoConexion(),
                    this::reintentar);

            if (!conectado) {
                Platform.exit();
                return;
            }
        }

        context.getBean(MonitorRestauracion.class).iniciar();
        context.getBean(ControlVersion.class).iniciar();

        StageManager stageManager = context.getBean(StageManager.class);
        Navigator navigator = context.getBean(Navigator.class);

        stageManager.setPrimaryStage(primaryStage);

        var icono = App.class.getResource("/org/gestionComercio/images/Logo3.png");
        if (icono != null) {
            primaryStage.getIcons().add(new javafx.scene.image.Image(icono.toExternalForm()));
        }

        navigator.navigate(AppView.LOGIN);
    }

    /**
     * Vuelve a intentar desde la pantalla de conexión. En producción, primero
     * prueba los datos ingresados y los guarda en conexion.properties.
     *
     * @param datos los datos ingresados, o null si no se pueden editar (desarrollo)
     */
    private Optional<String> reintentar(DatosConexion datos) {

        if (datos != null) {

            try {
                datos.probar();
            } catch (SQLException ex) {
                return Optional.of(DiagnosticoConexion.mensaje(ex, datos)
                        .orElse("No se pudo conectar con la base de datos: " + ex.getMessage()));
            }

            Path archivo = entorno.archivoConexion();
            try {
                datos.guardar(archivo);
            } catch (IOException ex) {
                return Optional.of("La conexión funciona, pero no se pudieron guardar los datos en "
                        + archivo.toAbsolutePath() + ". Esta PC necesita permiso de escritura en esa carpeta.");
            }
        }

        Throwable error = iniciarSpring();
        if (error == null) {
            return Optional.empty();
        }

        Throwable restauracion = buscarCausa(error, RestauracionEnCursoException.class);
        if (restauracion != null) {
            return Optional.of(restauracion.getMessage());
        }
        return Optional.of(mensajeDeConexion(error)
                .or(ControlVersion::mensajeSiNoArranca)
                .orElse("No se pudo iniciar la aplicación: " + error.getMessage()));
    }

    /** Mensaje para el usuario si el error es de conexión con la base, o vacío. */
    private Optional<String> mensajeDeConexion(Throwable error) {

        Optional<String> mensaje = DiagnosticoConexion.mensaje(error, datosConexion());

        if (mensaje.isPresent() && entorno.esProduccion() && !Files.exists(entorno.archivoConexion())
                && System.getenv("DB_USUARIO") == null) {
            return Optional.of("Todavía no se configuró la conexión con la base de datos. "
                    + "Completá los datos del servidor.");
        }
        if (mensaje.isPresent() && !entorno.esProduccion()) {
            return Optional.of(mensaje.get()
                    + " En desarrollo, la base se levanta con \"docker compose up -d\".");
        }
        return mensaje;
    }

    /** Datos de conexión actuales: los de conexion.properties en producción. */
    private DatosConexion datosConexion() {
        Path archivo = entorno.esProduccion() ? entorno.archivoConexion() : null;
        try {
            return DatosConexion.leer(archivo, System.getenv());
        } catch (IOException ex) {
            return DatosConexion.porDefecto();
        }
    }

    @Override
    public void stop() {

        if (context != null) {
            // Para abrir la ventana principal como se dejó la próxima vez en esta PC.
            context.getBean(StageManager.class).guardarEstadoVentana();
            context.close();
        }

        Platform.exit();
    }

    private static Throwable buscarCausa(Throwable error, Class<? extends Throwable> tipo) {
        for (Throwable causa = error; causa != null; causa = causa.getCause()) {
            if (tipo.isInstance(causa)) {
                return causa;
            }
        }
        return null;
    }
}
