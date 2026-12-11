package org.gestionComercio.view.component;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Un paso de una guía de configuración (facturación electrónica, Mercado
 * Pago): número, título, estado (hecho o no), su contenido y, si sus
 * acciones están deshabilitadas, el motivo.
 */
public final class PasoGuia {

    private static final String HECHO = "paso-hecho";

    private final VBox caja;
    private final Label lblEstado = new Label();
    private final Label lblMotivo = new Label();

    public PasoGuia(int numero, String titulo, Node... contenido) {

        Label lblNumero = new Label(String.valueOf(numero));
        lblNumero.getStyleClass().add("paso-numero");

        Label lblTitulo = new Label(titulo);
        lblTitulo.getStyleClass().add("paso-titulo");

        lblEstado.getStyleClass().add("paso-estado");

        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);

        HBox encabezado = new HBox(10, lblNumero, lblTitulo, espacio, lblEstado);
        encabezado.setAlignment(Pos.CENTER_LEFT);

        VBox cuerpo = new VBox(8, contenido);
        lblMotivo.getStyleClass().add("form-hint");
        lblMotivo.setWrapText(true);
        mostrar(lblMotivo, false);
        cuerpo.getChildren().add(lblMotivo);
        cuerpo.setPadding(new Insets(0, 0, 0, 38));

        caja = new VBox(8, encabezado, cuerpo);
        caja.getStyleClass().add("paso-guia");
    }

    public VBox caja() {
        return caja;
    }

    /** Por qué las acciones del paso están deshabilitadas; null si no lo están. */
    public void motivo(String texto) {
        lblMotivo.setText(texto == null ? "" : texto);
        mostrar(lblMotivo, texto != null);
    }

    public void estado(String texto, boolean hecho) {

        lblEstado.setText(hecho ? "✓ " + texto : texto);
        caja.getStyleClass().remove(HECHO);

        if (hecho) {
            caja.getStyleClass().add(HECHO);
        }
    }

    private static void mostrar(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }

}
