package org.gestionComercio.dto.mercadopago;

import java.util.List;

/**
 * Resultado de la prueba de conexión con Mercado Pago, paso por paso: el
 * Access Token, el ambiente y la caja de esta PC. Si un paso falla, los que
 * dependen de él quedan sin verificar.
 *
 * @param pasos      lo verificado, en orden
 * @param qrImprimir dirección del PDF con el QR de la caja para imprimir; null si no se encontró
 */
public record PruebaConexionMercadoPago(List<Paso> pasos, String qrImprimir) {

    public enum Resultado {
        CORRECTO,
        /** Funciona, pero conviene revisarlo. */
        ADVERTENCIA,
        ERROR,
        /** No se llegó a verificar porque falló un paso anterior. */
        SIN_VERIFICAR
    }

    /**
     * @param nombre    qué se verifica ("Access Token", "Caja de esta PC", ...)
     * @param resultado cómo salió
     * @param detalle   lo encontrado, o el motivo del error y cómo corregirlo
     */
    public record Paso(String nombre, Resultado resultado, String detalle) {
    }

    public PruebaConexionMercadoPago {
        pasos = List.copyOf(pasos);
    }

    /** @return true si ningún paso tuvo error ni quedó sin verificar. */
    public boolean exitosa() {
        return !pasos.isEmpty() && pasos.stream()
                .allMatch(p -> p.resultado() == Resultado.CORRECTO || p.resultado() == Resultado.ADVERTENCIA);
    }

    /** El primer paso con error, o null si no hubo. */
    public Paso primerError() {
        return pasos.stream().filter(p -> p.resultado() == Resultado.ERROR).findFirst().orElse(null);
    }

}
