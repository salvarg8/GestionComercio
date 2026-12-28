package org.gestionComercio.controller.presupuesto;

import javafx.stage.FileChooser;
import javafx.stage.Window;
import lombok.RequiredArgsConstructor;
import org.gestionComercio.dto.presupuesto.PresupuestoDto;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.impresion.SalidaPdf;
import org.gestionComercio.service.PresupuestoService;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * El PDF de un presupuesto: se abre en el visor, desde donde se imprime, o se
 * guarda para enviarlo. No va a la impresora de comprobantes, que suele ser de
 * tickets, porque sale en una hoja A4.
 */
@Component
@RequiredArgsConstructor
public class SalidaPresupuesto {

    private static final String CARPETA = "presupuestos";

    private final PresupuestoService presupuestoService;
    private final SalidaPdf salidaPdf;

    public void abrir(PresupuestoDto presupuesto) {
        salidaPdf.abrir(presupuestoService.generarPdf(presupuesto.id()), CARPETA, nombreArchivo(presupuesto));
    }

    /**
     * Pregunta dónde guardarlo.
     *
     * @return el archivo, o null si se canceló
     */
    public Path guardar(PresupuestoDto presupuesto, Window ventana) {

        byte[] pdf = presupuestoService.generarPdf(presupuesto.id());

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Guardar presupuesto");
        chooser.setInitialFileName(nombreArchivo(presupuesto) + ".pdf");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF (*.pdf)", "*.pdf"));

        File elegido = chooser.showSaveDialog(ventana);

        if (elegido == null) {
            return null;
        }

        Path archivo = elegido.getName().toLowerCase().endsWith(".pdf")
                ? elegido.toPath()
                : elegido.toPath().resolveSibling(elegido.getName() + ".pdf");

        try {
            return Files.write(archivo, pdf);
        } catch (IOException e) {
            throw new BusinessException("No se pudo guardar el archivo " + archivo.getFileName()
                    + ". Si está abierto en otro programa, ciérrelo e intente de nuevo.", e);
        }
    }

    /** "Presupuesto-00000012". */
    static String nombreArchivo(PresupuestoDto presupuesto) {
        return presupuesto.titulo().replace(" N° ", "-");
    }

}
