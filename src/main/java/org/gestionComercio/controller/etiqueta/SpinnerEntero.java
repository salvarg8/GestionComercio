package org.gestionComercio.controller.etiqueta;

import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;

/**
 * Spinner de números enteros editable a mano. Un Spinner sólo toma lo
 * escrito al presionar Enter; éste también lo toma al salir del campo, y si
 * lo escrito no es un número vuelve al valor anterior. Los valores fuera del
 * rango se ajustan al mínimo o al máximo.
 */
final class SpinnerEntero {

    private SpinnerEntero() {
    }

    static void configurar(Spinner<Integer> spinner, int minimo, int maximo, int inicial) {

        spinner.setEditable(true);
        spinner.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(minimo, maximo, inicial));

        spinner.focusedProperty().addListener((obs, antes, enfocado) -> {
            if (!enfocado) {
                confirmar(spinner);
            }
        });
    }

    /** Cambia el rango; si el valor actual queda afuera, se ajusta. */
    static void cambiarRango(Spinner<Integer> spinner, int minimo, int maximo) {

        SpinnerValueFactory.IntegerSpinnerValueFactory valores =
                (SpinnerValueFactory.IntegerSpinnerValueFactory) spinner.getValueFactory();

        valores.setMin(minimo);
        valores.setMax(maximo);
        valores.setValue(Math.max(minimo, Math.min(maximo, valores.getValue())));
    }

    /** Toma lo escrito en el campo, como si se hubiera presionado Enter. */
    static void confirmar(Spinner<Integer> spinner) {

        SpinnerValueFactory<Integer> valores = spinner.getValueFactory();
        String texto = spinner.getEditor().getText();

        try {
            valores.setValue(Integer.parseInt(texto.strip()));
        } catch (NumberFormatException | NullPointerException e) {
            // No es un número: se deja el valor anterior.
        }

        spinner.getEditor().setText(String.valueOf(valores.getValue()));
    }
}
