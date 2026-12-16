package org.gestionComercio.validation;

import org.gestionComercio.dto.etiqueta.FormatoEtiquetaDto;
import org.gestionComercio.entity.FormatoEtiqueta;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.TipoEtiqueta;
import org.gestionComercio.repository.FormatoEtiquetaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FormatoEtiquetaValidatorTest {

    @Mock
    private FormatoEtiquetaRepository repository;

    private FormatoEtiquetaValidator validator;

    @BeforeEach
    void setUp() {
        validator = new FormatoEtiquetaValidator(repository);
        lenient().when(repository.findFirstByNombreIgnoreCaseAndEstadoRegistro(anyString(), any()))
                .thenReturn(Optional.empty());
        lenient().when(repository.findFirstByNombreIgnoreCaseAndEstadoRegistroAndIdNot(anyString(), any(), any()))
                .thenReturn(Optional.empty());
    }

    static FormatoEtiquetaDto rollo(String ancho, String alto) {
        return FormatoEtiquetaDto.builder()
                .nombre("Rollo").tipo(TipoEtiqueta.ROLLO_TERMICO)
                .ancho(new BigDecimal(ancho)).alto(new BigDecimal(alto))
                .filas(1).columnas(1)
                .margenSuperior(BigDecimal.ZERO).margenIzquierdo(BigDecimal.ZERO)
                .separacionHorizontal(BigDecimal.ZERO).separacionVertical(BigDecimal.ZERO)
                .build();
    }

    static FormatoEtiquetaDto hoja(String ancho, String alto, int filas, int columnas, String margenSuperior,
                                   String margenIzquierdo, String separacionHorizontal, String separacionVertical) {
        return FormatoEtiquetaDto.builder()
                .nombre("Hoja").tipo(TipoEtiqueta.HOJA_A4)
                .ancho(new BigDecimal(ancho)).alto(new BigDecimal(alto))
                .filas(filas).columnas(columnas)
                .margenSuperior(new BigDecimal(margenSuperior)).margenIzquierdo(new BigDecimal(margenIzquierdo))
                .separacionHorizontal(new BigDecimal(separacionHorizontal))
                .separacionVertical(new BigDecimal(separacionVertical))
                .build();
    }

    private List<String> campos(FormatoEtiquetaDto dto) {
        return validator.validate(dto).getErrors().stream().map(ValidationError::getField).toList();
    }

    private String mensaje(FormatoEtiquetaDto dto) {
        return validator.validate(dto).getMessage();
    }

    @Test
    @DisplayName("los formatos predefinidos de la migración son válidos")
    void predefinidos() {
        assertThat(campos(rollo("50", "25"))).isEmpty();
        assertThat(campos(rollo("40", "30"))).isEmpty();
        assertThat(campos(rollo("60", "40"))).isEmpty();
        assertThat(campos(hoja("70", "37", 8, 3, "0.5", "0", "0", "0"))).isEmpty();
        assertThat(campos(hoja("52.5", "29.7", 10, 4, "0", "0", "0", "0"))).isEmpty();
        assertThat(campos(hoja("38.1", "21.2", 13, 5, "10.7", "4.7", "2.5", "0"))).isEmpty();
    }

    @Test
    @DisplayName("no se puede guardar un formato que no entra a lo ancho de la hoja")
    void noEntraAloAncho() {
        // 5 + 3 × 70 = 215 mm > 210 mm
        FormatoEtiquetaDto dto = hoja("70", "37", 8, 3, "0", "5", "0", "0");

        assertThat(campos(dto)).containsExactly("columnas");
        assertThat(mensaje(dto)).contains("215").contains("210");
    }

    @Test
    @DisplayName("no se puede guardar un formato que no entra a lo alto de la hoja, contando las separaciones")
    void noEntraAloAlto() {
        // 10 × 29,7 + 9 × 1 = 306 mm > 297 mm
        assertThat(campos(hoja("52.5", "29.7", 10, 4, "0", "0", "0", "1"))).containsExactly("filas");
    }

    @Test
    @DisplayName("no se puede guardar un formato donde el código quedaría ilegible por angosto")
    void ilegiblePorAngosto() {
        FormatoEtiquetaDto dto = rollo("25", "25");

        assertThat(campos(dto)).containsExactly("ancho");
        assertThat(mensaje(dto)).contains("ilegible").contains("al menos");
    }

    @Test
    @DisplayName("no se puede guardar un formato donde el código quedaría ilegible por bajo")
    void ilegiblePorBajo() {
        assertThat(campos(rollo("50", "15"))).containsExactly("alto");
        assertThat(campos(hoja("38.1", "16.9", 16, 5, "0", "0", "0", "0"))).containsExactly("alto");
    }

    @Test
    @DisplayName("medidas obligatorias, positivas, con hasta dos decimales y dentro del máximo")
    void medidas() {
        FormatoEtiquetaDto sinAncho = rollo("50", "25");
        sinAncho.setAncho(null);
        assertThat(campos(sinAncho)).containsExactly("ancho");

        assertThat(campos(rollo("0", "25"))).containsExactly("ancho");
        assertThat(campos(rollo("50", "-1"))).containsExactly("alto");
        assertThat(campos(rollo("50.125", "25"))).containsExactly("ancho");
        assertThat(campos(rollo("130", "25"))).containsExactly("ancho");
        assertThat(campos(hoja("70", "37", 0, 3, "0", "0", "0", "0"))).containsExactly("filas");
        assertThat(campos(hoja("70", "37", 8, 3, "-1", "0", "0", "0"))).containsExactly("margenSuperior");
    }

    @Test
    @DisplayName("nombre y tipo obligatorios; el nombre no se repite entre formatos activos")
    void nombreYTipo() {
        FormatoEtiquetaDto sinNombre = rollo("50", "25");
        sinNombre.setNombre(" ");
        assertThat(campos(sinNombre)).containsExactly("nombre");

        FormatoEtiquetaDto sinTipo = rollo("50", "25");
        sinTipo.setTipo(null);
        assertThat(campos(sinTipo)).containsExactly("tipo");

        when(repository.findFirstByNombreIgnoreCaseAndEstadoRegistro(eq("Rollo"), eq(EstadoRegistro.ACTIVO)))
                .thenReturn(Optional.of(new FormatoEtiqueta()));
        assertThat(mensaje(rollo("50", "25"))).contains("Ya existe");
    }
}
