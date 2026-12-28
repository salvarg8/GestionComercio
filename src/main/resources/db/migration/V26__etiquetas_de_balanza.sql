-- =====================================================================
-- V26: etiquetas de balanza en el punto de venta (COM80)
--
-- productos.codigo_balanza  código (PLU) del producto en la balanza. Como el
--     código interno, es único sólo entre los productos activos.
-- configuracion.balanza_*   formato del EAN-13 que imprime la balanza:
--     prefijo          21 a 29; NULL = no se leen etiquetas de balanza
--     codigo_posicion  en qué dígito empieza el código (el primero es el 1)
--     codigo_digitos   cuántos dígitos tiene
--     valor_digitos    dígitos del peso o importe, que termina justo antes
--                      del dígito verificador
--     contenido        qué es ese valor: PESO (en gramos), IMPORTE (en pesos)
--                      o IMPORTE_CON_CENTAVOS
-- =====================================================================

ALTER TABLE productos
    ADD COLUMN codigo_balanza integer,
    ADD CONSTRAINT ck_productos_codigo_balanza CHECK (codigo_balanza BETWEEN 1 AND 999999);

CREATE UNIQUE INDEX uk_productos_codigo_balanza_activo
    ON productos (codigo_balanza) WHERE estado_registro = 'ACTIVO';

ALTER TABLE configuracion
    ADD COLUMN balanza_prefijo         integer,
    ADD COLUMN balanza_codigo_posicion integer     NOT NULL DEFAULT 3,
    ADD COLUMN balanza_codigo_digitos  integer     NOT NULL DEFAULT 5,
    ADD COLUMN balanza_valor_digitos   integer     NOT NULL DEFAULT 5,
    ADD COLUMN balanza_contenido       varchar(30) NOT NULL DEFAULT 'PESO',
    ADD CONSTRAINT ck_configuracion_balanza_prefijo CHECK (balanza_prefijo BETWEEN 21 AND 29),
    ADD CONSTRAINT ck_configuracion_balanza_formato CHECK (
        balanza_codigo_posicion >= 3
        AND balanza_codigo_digitos BETWEEN 3 AND 6
        AND balanza_valor_digitos BETWEEN 4 AND 6
        AND balanza_codigo_posicion + balanza_codigo_digitos + balanza_valor_digitos <= 13);
