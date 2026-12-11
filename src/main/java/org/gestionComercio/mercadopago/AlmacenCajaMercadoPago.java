package org.gestionComercio.mercadopago;

import java.util.Optional;

/**
 * Dónde se guarda, en cada PC, la caja de Mercado Pago (su external_id) que
 * recibe las orders. Cada puesto cobra con su propio QR, así que no va en la
 * base compartida. {@code Caja} en el sistema es cada apertura y cierre, no
 * el puesto físico.
 */
public interface AlmacenCajaMercadoPago {

    /** @return el external_id de la caja de esta PC, o vacío si no tiene */
    Optional<String> leer();

    /** @param externalPosId external_id de la caja; null o vacío para quitarla */
    void guardar(String externalPosId);

}
