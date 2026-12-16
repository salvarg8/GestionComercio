package org.gestionComercio.impresion;

import javafx.application.HostServices;
import lombok.RequiredArgsConstructor;
import org.gestionComercio.exception.BusinessException;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Destino de un PDF generado por la aplicación (comprobantes, etiquetas):
 * la impresora elegida en esta PC o, si no hay, el visor de PDF del sistema,
 * desde donde se imprime o se guarda. Los archivos que se abren en el visor
 * quedan en la carpeta temporal del usuario.
 */
@Component
@RequiredArgsConstructor
public class SalidaPdf {

    private static final Path CARPETA_BASE = Path.of(System.getProperty("java.io.tmpdir"), "gestion-comercio");

    private final HostServices hostServices;
    private final ImpresoraPdf impresoraPdf;

    /**
     * Envía el PDF a la impresora indicada, o lo abre en el visor si no hay.
     *
     * @param carpeta subcarpeta de la carpeta temporal donde se guarda si se abre en el visor
     * @param nombre  nombre del archivo (sin extensión) y del trabajo de impresión
     * @throws BusinessException si falla la impresión o no se puede guardar el archivo
     */
    public void enviar(byte[] pdf, String carpeta, String nombre, Optional<String> impresora) {

        if (impresora.isPresent()) {
            impresoraPdf.imprimir(pdf, impresora.get(), nombre);
            return;
        }

        abrir(pdf, carpeta, nombre);
    }

    /**
     * Abre el PDF en el visor del sistema.
     *
     * @throws BusinessException si no se puede guardar el archivo
     */
    public void abrir(byte[] pdf, String carpeta, String nombre) {
        hostServices.showDocument(guardar(pdf, CARPETA_BASE.resolve(carpeta), nombre).toUri().toString());
    }

    /**
     * Si el PDF de una impresión anterior sigue abierto en el visor (Windows
     * lo bloquea), se guarda con otro nombre.
     */
    private static Path guardar(byte[] pdf, Path carpeta, String nombre) {

        try {
            Files.createDirectories(carpeta);

            Path archivo = carpeta.resolve(nombre + ".pdf");

            try {
                return Files.write(archivo, pdf);
            } catch (IOException bloqueado) {
                return Files.write(carpeta.resolve(nombre + "-" + System.currentTimeMillis() + ".pdf"), pdf);
            }

        } catch (IOException e) {
            throw new BusinessException("No se pudo guardar el PDF en " + carpeta + ": " + e.getMessage(), e);
        }
    }
}
