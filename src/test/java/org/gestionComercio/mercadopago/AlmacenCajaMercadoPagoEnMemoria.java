package org.gestionComercio.mercadopago;

import java.util.Optional;

/** Caja de Mercado Pago de "esta PC" para los tests: no escribe en el registro de Windows. */
public class AlmacenCajaMercadoPagoEnMemoria implements AlmacenCajaMercadoPago {

    private volatile String externalPosId;

    @Override
    public Optional<String> leer() {
        return Optional.ofNullable(externalPosId);
    }

    @Override
    public void guardar(String externalPosId) {
        this.externalPosId = externalPosId == null || externalPosId.isBlank() ? null : externalPosId.strip();
    }

}
