package org.gestionComercio.mercadopago;

import org.gestionComercio.exception.BusinessException;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/**
 * Guarda la caja de Mercado Pago de esta PC en las preferencias del usuario
 * de Windows (registro, HKEY_CURRENT_USER), como la impresora.
 */
@Component
public class PreferenciasAlmacenCajaMercadoPago implements AlmacenCajaMercadoPago {

    private static final String NODO = "/org/gestionComercio/mercadopago";
    private static final String CLAVE = "caja-external-id";

    @Override
    public Optional<String> leer() {
        String valor = nodo().get(CLAVE, null);
        return valor == null || valor.isBlank() ? Optional.empty() : Optional.of(valor.strip());
    }

    @Override
    public void guardar(String externalPosId) {

        if (externalPosId == null || externalPosId.isBlank()) {
            nodo().remove(CLAVE);
        } else {
            nodo().put(CLAVE, externalPosId.strip());
        }

        try {
            nodo().flush();
        } catch (BackingStoreException e) {
            throw new BusinessException("No se pudo guardar la caja de Mercado Pago en esta PC: "
                    + e.getMessage(), e);
        }
    }

    private static Preferences nodo() {
        return Preferences.userRoot().node(NODO);
    }

}
