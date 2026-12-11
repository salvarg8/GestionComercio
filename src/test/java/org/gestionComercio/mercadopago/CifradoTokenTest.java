package org.gestionComercio.mercadopago;

import org.gestionComercio.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CifradoTokenTest {

    private static final String TOKEN = "APP_USR-1234567890123456-112525-abcdef0123456789abcdef0123456789-987654321";
    private static final char[] CLAVE = "clave-del-comercio".toCharArray();

    @Test
    @DisplayName("lo cifrado se descifra con la misma clave")
    void idaYVuelta() {
        byte[] cifrado = CifradoToken.cifrar(TOKEN, CLAVE);

        assertThat(CifradoToken.descifrar(cifrado, CLAVE)).isEqualTo(TOKEN);
    }

    @Test
    @DisplayName("el token no aparece en texto plano en lo cifrado")
    void sinTextoPlano() {
        byte[] cifrado = CifradoToken.cifrar(TOKEN, CLAVE);
        String comoTexto = new String(cifrado, StandardCharsets.ISO_8859_1);

        assertThat(comoTexto).doesNotContain(TOKEN).doesNotContain("APP_USR");
        assertThat(cifrado[0]).isEqualTo(CifradoToken.VERSION);
    }

    @Test
    @DisplayName("cada cifrado usa sal e IV nuevos: el mismo token da resultados distintos")
    void salYVectorNuevos() {
        assertThat(CifradoToken.cifrar(TOKEN, CLAVE)).isNotEqualTo(CifradoToken.cifrar(TOKEN, CLAVE));
    }

    @Test
    @DisplayName("con otra clave no se descifra y el mensaje no muestra el token")
    void claveEquivocada() {
        byte[] cifrado = CifradoToken.cifrar(TOKEN, CLAVE);

        assertThatThrownBy(() -> CifradoToken.descifrar(cifrado, "otra-clave-cualquiera".toCharArray()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("no abre el Access Token")
                .hasMessageNotContaining(TOKEN);
    }

    @Test
    @DisplayName("datos alterados o incompletos se rechazan")
    void datosAlterados() {
        byte[] cifrado = CifradoToken.cifrar(TOKEN, CLAVE);
        cifrado[cifrado.length - 1] ^= 1;

        assertThatThrownBy(() -> CifradoToken.descifrar(cifrado, CLAVE)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> CifradoToken.descifrar(new byte[]{1, 2, 3}, CLAVE))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("dañado");
        assertThatThrownBy(() -> CifradoToken.descifrar(null, CLAVE)).isInstanceOf(BusinessException.class);
    }

}
