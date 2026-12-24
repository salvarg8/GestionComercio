package org.gestionComercio.validation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UsuarioValidatorContactoTest {

    private static ValidationResult validar(String telefono, String email) {
        ValidationResult result = new ValidationResult();
        UsuarioValidator.validarContacto(telefono, email, result);
        return result;
    }

    @Test
    @DisplayName("teléfono y email son opcionales")
    void opcionales() {
        assertFalse(validar(null, null).hasErrors());
        assertFalse(validar("", "  ").hasErrors());
    }

    @Test
    @DisplayName("acepta un teléfono y un email válidos")
    void validos() {
        assertFalse(validar("11 5555-1234", "ana.torres@ejemplo.com").hasErrors());
    }

    @Test
    @DisplayName("rechaza un email sin formato válido")
    void emailInvalido() {
        ValidationResult result = validar(null, "ana.torres");
        assertTrue(result.hasErrors());
        assertEquals("email", result.getErrors().get(0).getField());
    }

    @Test
    @DisplayName("rechaza un teléfono o un email demasiado largos")
    void largos() {
        assertEquals("telefono",
                validar("1".repeat(UsuarioValidator.TELEFONO_MAX + 1), null).getErrors().get(0).getField());
        assertEquals("email",
                validar(null, "a".repeat(UsuarioValidator.EMAIL_MAX) + "@x.com").getErrors().get(0).getField());
    }
}
