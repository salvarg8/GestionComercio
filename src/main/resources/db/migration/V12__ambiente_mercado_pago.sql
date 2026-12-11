-- =====================================================================
-- V12: ambiente de Mercado Pago (COM47.2)
--
-- Con qué credenciales se configuró la cuenta: de prueba (no mueven dinero
-- real) o de producción. La API es la misma en los dos casos; el ambiente
-- sirve para avisar al usuario y para controlar, al probar la conexión,
-- que el Access Token corresponda.
--
-- Una configuración existente queda en prueba: hasta esta versión no se
-- podía cobrar con QR.
-- =====================================================================

ALTER TABLE configuracion_mercado_pago
    ADD COLUMN ambiente varchar(20) NOT NULL DEFAULT 'PRUEBA',
    ADD CONSTRAINT ck_configuracion_mercado_pago_ambiente
        CHECK (ambiente IN ('PRUEBA', 'PRODUCCION'));
