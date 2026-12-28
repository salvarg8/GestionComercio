package org.gestionComercio.balanza;

import org.gestionComercio.balanza.FormatoEtiquetaBalanza.Lectura;
import org.gestionComercio.dto.configuracion.ConfiguracionDto;
import org.gestionComercio.enums.ContenidoBalanza;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.etiqueta.CodigoBarras;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FormatoEtiquetaBalanzaTest {

    private static FormatoEtiquetaBalanza formato(int posicion, int codigo, int valor, ContenidoBalanza contenido) {
        return new FormatoEtiquetaBalanza(21, posicion, codigo, valor, contenido);
    }

    private static String conVerificador(String doceDigitos) {
        return doceDigitos + CodigoBarras.digitoVerificador(doceDigitos);
    }

    @Test
    @DisplayName("Lee el código y el peso, en kilos")
    void peso() {
        Lectura lectura = formato(3, 5, 5, ContenidoBalanza.PESO).leer(conVerificador("210012501250"));

        assertThat(lectura.codigo()).isEqualTo(125);
        assertThat(lectura.peso()).isEqualByComparingTo("1.250");
        assertThat(lectura.importe()).isNull();
    }

    @Test
    @DisplayName("Lee el importe con o sin centavos, y saltea los dígitos entre el código y el valor")
    void importe() {
        assertThat(formato(3, 5, 5, ContenidoBalanza.IMPORTE).leer(conVerificador("210012501250")).importe())
                .isEqualByComparingTo("1250");
        assertThat(formato(3, 4, 6, ContenidoBalanza.IMPORTE_CON_CENTAVOS).leer(conVerificador("210125125050"))
                .importe()).isEqualByComparingTo("1250.50");

        Lectura conControl = formato(3, 4, 5, ContenidoBalanza.IMPORTE).leer(conVerificador("210125901250"));
        assertThat(conControl.codigo()).isEqualTo(125);
        assertThat(conControl.importe()).isEqualByComparingTo("1250");
    }

    @Test
    @DisplayName("Sólo son etiquetas los códigos de 13 dígitos con el prefijo configurado")
    void esEtiqueta() {
        FormatoEtiquetaBalanza formato = formato(3, 5, 5, ContenidoBalanza.PESO);

        assertThat(formato.esEtiqueta("2100125012500")).isTrue();
        for (String otro : new String[]{null, "", "210012501250", "2000125012500", "7790001000011", "21001250125AB"}) {
            assertThat(formato.esEtiqueta(otro)).as(otro).isFalse();
        }
        assertThat(FormatoEtiquetaBalanza.de(ConfiguracionDto.porDefecto())).isEmpty();
    }

    @Test
    @DisplayName("Rechaza una etiqueta mal leída o sin valor")
    void invalidas() {
        FormatoEtiquetaBalanza formato = formato(3, 5, 5, ContenidoBalanza.PESO);
        String buena = conVerificador("210012501250");
        String mala = buena.substring(0, 12) + (buena.charAt(12) == '9' ? '0' : '9');

        assertThatThrownBy(() -> formato.leer(mala)).hasMessageContaining("Vuelva a escanearla");
        assertThatThrownBy(() -> formato.leer(conVerificador("210012500000"))).hasMessageContaining("no trae el peso");
    }

    @Test
    @DisplayName("Rechaza un formato en el que el código y el valor se superponen; los posibles tienen su ejemplo")
    void formatos() {
        assertThat(formato(3, 6, 6, ContenidoBalanza.PESO).error()).contains("superponen");
        assertThat(formato(2, 5, 5, ContenidoBalanza.PESO).error()).isNotNull();
        assertThat(new FormatoEtiquetaBalanza(20, 3, 5, 5, ContenidoBalanza.PESO).error()).contains("prefijo");

        assertThat(formato(3, 5, 5, ContenidoBalanza.PESO).ejemplo()).contains(conVerificador("210012501250"), "1,25 kg");

        for (ContenidoBalanza contenido : ContenidoBalanza.values()) {
            for (int posicion = 3; posicion <= 6; posicion++) {
                for (int codigo = 3; codigo <= 6; codigo++) {
                    for (int valor = 4; valor <= 6; valor++) {
                        FormatoEtiquetaBalanza formato = formato(posicion, codigo, valor, contenido);
                        if (formato.error() == null) {
                            assertThat(formato.ejemplo()).as(formato.toString()).contains("código de balanza 125 ");
                        }
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("La cantidad sale del importe: a los gramos si se pesa, exacta si no")
    void cantidadPara() {
        assertThat(cantidad("1234", "8990", UnidadMedida.KILOGRAMO)).isEqualByComparingTo("0.137");
        assertThat(cantidad("1234", "8.99", UnidadMedida.GRAMO)).isEqualByComparingTo("137");
        assertThat(cantidad("3000", "1500", UnidadMedida.UNIDAD)).isEqualByComparingTo("2");
        assertThat(cantidad("3100", "1500", UnidadMedida.UNIDAD)).isNull();
        assertThat(cantidad("1", "8990", UnidadMedida.KILOGRAMO)).isNull();
        assertThat(cantidad("1234", "0", UnidadMedida.KILOGRAMO)).isNull();
    }

    private static BigDecimal cantidad(String importe, String precio, UnidadMedida unidad) {
        return FormatoEtiquetaBalanza.cantidadPara(new BigDecimal(importe), new BigDecimal(precio), unidad);
    }

}
