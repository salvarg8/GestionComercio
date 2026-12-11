package org.gestionComercio.mercadopago;

import org.gestionComercio.enums.OrigenClaveMercadoPago;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Clave con que se cifra el Access Token de Mercado Pago guardado en la base.
 * Tiene que ser la misma en todas las PC. Se toma de la variable de entorno
 * MERCADOPAGO_CLAVE_TOKEN si está definida; si no, de la cargada desde la
 * pantalla en esta PC ({@link AlmacenClaveToken}).
 */
@Component
public class ClaveTokenMercadoPago {

    /** Largo mínimo de una clave cargada desde la pantalla. */
    public static final int LARGO_MINIMO = 8;

    private final MercadoPagoProperties properties;
    private final AlmacenClaveToken almacen;

    public ClaveTokenMercadoPago(MercadoPagoProperties properties, AlmacenClaveToken almacen) {
        this.properties = properties;
        this.almacen = almacen;
    }

    public OrigenClaveMercadoPago origen() {

        if (properties.tieneClaveToken()) {
            return OrigenClaveMercadoPago.VARIABLE_ENTORNO;
        }

        return almacen.leer().isPresent() ? OrigenClaveMercadoPago.ESTA_PC : OrigenClaveMercadoPago.SIN_CONFIGURAR;
    }

    public boolean configurada() {
        return origen() != OrigenClaveMercadoPago.SIN_CONFIGURAR;
    }

    /** @return la clave, o vacío si esta PC no la tiene */
    public Optional<char[]> obtener() {

        if (properties.tieneClaveToken()) {
            return Optional.of(properties.claveToken().toCharArray());
        }

        return almacen.leer().map(String::toCharArray);
    }

    /** Guarda la clave en esta PC (la variable de entorno, si está, sigue teniendo prioridad). */
    public void guardarEnEstaPc(char[] clave) {
        almacen.guardar(new String(clave));
    }

    public void borrarDeEstaPc() {
        almacen.borrar();
    }

}
