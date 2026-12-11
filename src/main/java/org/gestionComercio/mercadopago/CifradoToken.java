package org.gestionComercio.mercadopago;

import org.gestionComercio.exception.BusinessException;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

/**
 * Cifra el Access Token de Mercado Pago para guardarlo en la base, con una
 * clave que no está en la base ({@link ClaveTokenMercadoPago}): así la base y
 * sus copias de seguridad no alcanzan para usar la cuenta del comercio.
 *
 * <p>AES-256-GCM con una clave derivada por PBKDF2-HMAC-SHA256 y una sal y un
 * vector de inicialización nuevos en cada cifrado. Formato:
 * versión (1 byte) | sal (16) | IV (12) | texto cifrado + etiqueta GCM (16).
 * GCM detecta tanto una clave equivocada como datos alterados.
 */
public final class CifradoToken {

    static final byte VERSION = 1;
    static final int ITERACIONES = 210_000;

    private static final int LARGO_SAL = 16;
    private static final int LARGO_IV = 12;
    private static final int BITS_ETIQUETA = 128;
    private static final int BITS_CLAVE = 256;

    private static final SecureRandom RANDOM = new SecureRandom();

    private CifradoToken() {
    }

    public static byte[] cifrar(String token, char[] clave) {

        byte[] sal = aleatorio(LARGO_SAL);
        byte[] iv = aleatorio(LARGO_IV);
        byte[] plano = token.getBytes(StandardCharsets.UTF_8);

        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, derivar(clave, sal), new GCMParameterSpec(BITS_ETIQUETA, iv));
            cipher.updateAAD(new byte[]{VERSION});
            byte[] cifrado = cipher.doFinal(plano);

            return ByteBuffer.allocate(1 + LARGO_SAL + LARGO_IV + cifrado.length)
                    .put(VERSION).put(sal).put(iv).put(cifrado)
                    .array();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo cifrar el Access Token: " + e.getMessage(), e);
        } finally {
            Arrays.fill(plano, (byte) 0);
        }
    }

    /**
     * @throws BusinessException si la clave no es la que se usó para cifrarlo o los datos están dañados
     */
    public static String descifrar(byte[] datos, char[] clave) {

        if (datos == null || datos.length < 1 + LARGO_SAL + LARGO_IV + BITS_ETIQUETA / 8 || datos[0] != VERSION) {
            throw new BusinessException("El Access Token guardado está dañado. Vuelva a cargarlo.");
        }

        ByteBuffer buffer = ByteBuffer.wrap(datos);
        byte version = buffer.get();
        byte[] sal = new byte[LARGO_SAL];
        byte[] iv = new byte[LARGO_IV];
        byte[] cifrado = new byte[buffer.remaining() - LARGO_SAL - LARGO_IV];
        buffer.get(sal).get(iv).get(cifrado);

        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, derivar(clave, sal), new GCMParameterSpec(BITS_ETIQUETA, iv));
            cipher.updateAAD(new byte[]{version});
            return new String(cipher.doFinal(cifrado), StandardCharsets.UTF_8);
        } catch (AEADBadTagException e) {
            throw new BusinessException("La clave de esta PC no abre el Access Token de Mercado Pago: "
                    + "tiene que ser la misma con que se guardó.", e);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo descifrar el Access Token: " + e.getMessage(), e);
        }
    }

    private static SecretKeySpec derivar(char[] clave, byte[] sal) throws GeneralSecurityException {

        PBEKeySpec spec = new PBEKeySpec(clave, sal, ITERACIONES, BITS_CLAVE);

        try {
            byte[] bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return new SecretKeySpec(bytes, "AES");
        } finally {
            spec.clearPassword();
        }
    }

    private static byte[] aleatorio(int largo) {
        byte[] bytes = new byte[largo];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

}
