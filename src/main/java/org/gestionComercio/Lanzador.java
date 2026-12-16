package org.gestionComercio;

/**
 * Punto de entrada de la aplicación instalada (jpackage).
 * <p>
 * La instalación carga JavaFX desde el classpath, no como módulos. Si la clase
 * principal extiende {@link javafx.application.Application}, el lanzador de Java
 * exige los módulos de JavaFX y no arranca ("JavaFX runtime components are
 * missing"); por eso la clase principal es ésta, que no la extiende.
 */
public final class Lanzador {

    private Lanzador() {
    }

    public static void main(String[] args) {
        App.main(args);
    }
}
