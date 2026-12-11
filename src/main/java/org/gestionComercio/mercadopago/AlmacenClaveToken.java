package org.gestionComercio.mercadopago;

import java.util.Optional;

/**
 * Dónde se guarda, en cada PC, la clave del Access Token de Mercado Pago
 * cargada desde la pantalla. Nunca en la base: así la base y sus copias de
 * seguridad no alcanzan para usar el token.
 */
public interface AlmacenClaveToken {

    Optional<String> leer();

    void guardar(String clave);

    void borrar();

}
