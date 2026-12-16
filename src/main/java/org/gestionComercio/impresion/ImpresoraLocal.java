package org.gestionComercio.impresion;

import org.gestionComercio.exception.BusinessException;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/**
 * Impresoras elegidas en esta PC: la de los comprobantes y la de las
 * etiquetas, que suele ser otra (una impresora de etiquetas o una láser con
 * hojas autoadhesivas). Cada PC tiene las suyas, así que se guardan en las
 * preferencias del usuario de Windows (registro, HKEY_CURRENT_USER) y no en
 * la base compartida. Sin impresora elegida, el PDF se abre en el visor.
 */
@Component
public class ImpresoraLocal {

    private static final String NODO = "/org/gestionComercio/impresion";
    private static final String CLAVE_COMPROBANTES = "impresora-comprobantes";
    private static final String CLAVE_ETIQUETAS = "impresora-etiquetas";

    /** @return el nombre de la impresora de comprobantes, o vacío si se usa el visor de PDF */
    public Optional<String> leer() {
        return leer(CLAVE_COMPROBANTES);
    }

    /** @param impresora nombre de la impresora de comprobantes; null o vacío para volver al visor de PDF */
    public void guardar(String impresora) {
        guardar(CLAVE_COMPROBANTES, impresora);
    }

    /** @return el nombre de la impresora de etiquetas, o vacío si se usa el visor de PDF */
    public Optional<String> leerEtiquetas() {
        return leer(CLAVE_ETIQUETAS);
    }

    /** @param impresora nombre de la impresora de etiquetas; null o vacío para volver al visor de PDF */
    public void guardarEtiquetas(String impresora) {
        guardar(CLAVE_ETIQUETAS, impresora);
    }

    private static Optional<String> leer(String clave) {
        String valor = nodo().get(clave, null);
        return valor == null || valor.isBlank() ? Optional.empty() : Optional.of(valor);
    }

    private static void guardar(String clave, String impresora) {

        if (impresora == null || impresora.isBlank()) {
            nodo().remove(clave);
        } else {
            nodo().put(clave, impresora.strip());
        }

        try {
            nodo().flush();
        } catch (BackingStoreException e) {
            throw new BusinessException("No se pudo guardar la impresora en esta PC: " + e.getMessage(), e);
        }
    }

    private static Preferences nodo() {
        return Preferences.userRoot().node(NODO);
    }

}
