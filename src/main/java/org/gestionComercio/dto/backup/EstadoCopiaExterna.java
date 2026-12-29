package org.gestionComercio.dto.backup;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * Configuración y estado de la copia de seguridad fuera de la PC servidor.
 *
 * @param carpeta      carpeta externa, vista desde la PC servidor; null si no se usa
 * @param retencion    copias automáticas que se conservan en ella
 * @param desde        cuándo se eligió la carpeta
 * @param ultimaCopia  fecha de la copia más nueva que quedó completa; null si todavía no hay
 * @param error        por qué no se puede copiar; null si anda bien
 * @param errorDesde   desde cuándo falla
 */
public record EstadoCopiaExterna(String carpeta, int retencion, LocalDateTime desde, LocalDateTime ultimaCopia,
                                 String error, LocalDateTime errorDesde) {

    public static final int RETENCION_INICIAL = 30;

    /** Días sin una copia externa nueva a partir de los que se avisa. Deja pasar un fin de semana cerrado. */
    static final int DIAS_AVISO = 3;

    private static final DateTimeFormatter FORMATO = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public static EstadoCopiaExterna sinConfigurar() {
        return new EstadoCopiaExterna(null, RETENCION_INICIAL, null, null, null, null);
    }

    public boolean configurada() {
        return carpeta != null;
    }

    /** Fecha de la última copia externa correcta, para mostrar. */
    public String ultimaCopiaTexto() {
        return ultimaCopia == null ? "todavía no hay ninguna" : FORMATO.format(ultimaCopia);
    }

    /** Aviso para Inicio: la copia externa falla o quedó vieja. Vacío si está bien o no se usa. */
    public Optional<String> aviso(LocalDateTime ahora) {

        if (!configurada()) {
            return Optional.empty();
        }

        if (error != null) {
            return Optional.of("No se puede hacer la copia de seguridad fuera de la PC"
                    + (errorDesde == null ? "" : " desde el " + FORMATO.format(errorDesde))
                    + ". Última copia correcta: " + ultimaCopiaTexto() + ".");
        }

        LocalDateTime referencia = ultimaCopia != null ? ultimaCopia : desde;

        if (referencia != null && referencia.isBefore(ahora.minusDays(DIAS_AVISO))) {
            return Optional.of("La copia de seguridad fuera de la PC está desactualizada. Última copia correcta: "
                    + ultimaCopiaTexto() + ".");
        }

        return Optional.empty();
    }
}
