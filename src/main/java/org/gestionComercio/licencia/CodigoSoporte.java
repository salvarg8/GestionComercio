package org.gestionComercio.licencia;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.util.Base64;

/**
 * Código con que soporte autoriza a un usuario a elegir una contraseña nueva,
 * sin email ni internet: {@code GCR1.<firma>}. Es la firma Ed25519, con la
 * clave privada de las licencias, del número de solicitud que muestra el login
 * y del nombre de usuario, así que sólo sirve para esa solicitud y ese usuario.
 */
public final class CodigoSoporte {

    private static final String PREFIJO = "GCR1.";

    /** Al principio de lo firmado: una licencia nunca sirve como código, ni al revés. */
    private static final String CONTEXTO = "GestionComercio|recuperar-contrasena|1|";

    private static final String ALGORITMO = "Ed25519";

    private CodigoSoporte() {
    }

    /** Herramienta interna (scripts/licencias) y tests. */
    public static String firmar(String solicitud, String usuario, PrivateKey clavePrivada) {
        try {
            Signature firma = Signature.getInstance(ALGORITMO);
            firma.initSign(clavePrivada);
            firma.update(datos(solicitud, usuario));
            return PREFIJO + Base64.getUrlEncoder().withoutPadding().encodeToString(firma.sign());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo firmar el código: " + e.getMessage(), e);
        }
    }

    static boolean valido(String codigo, String solicitud, String usuario, PublicKey clavePublica) {

        // Puede llegar cortado en renglones por un mensaje.
        String limpio = codigo == null ? "" : codigo.replaceAll("\\s", "");

        if (!limpio.startsWith(PREFIJO)) {
            return false;
        }

        try {
            Signature verificador = Signature.getInstance(ALGORITMO);
            verificador.initVerify(clavePublica);
            verificador.update(datos(solicitud, usuario));
            return verificador.verify(Base64.getUrlDecoder().decode(limpio.substring(PREFIJO.length())));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    private static byte[] datos(String solicitud, String usuario) {
        return (CONTEXTO + solicitud.strip().toUpperCase(java.util.Locale.ROOT) + "|" + usuario)
                .getBytes(StandardCharsets.UTF_8);
    }
}
