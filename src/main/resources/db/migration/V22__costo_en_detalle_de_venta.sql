-- =====================================================================
-- V22: costo del producto en cada venta (COM73)
--
-- detalle_ventas.costo_unitario  precio de compra del producto al registrar
--     la venta; no cambia después. NULL si no se conoce: el producto no tenía
--     precio de compra cargado (0) o la venta es anterior a esta versión. A
--     las ventas anteriores no se les inventa el dato.
-- =====================================================================

ALTER TABLE detalle_ventas
    ADD COLUMN costo_unitario numeric(12, 2);

ALTER TABLE detalle_ventas
    ADD CONSTRAINT ck_detalle_ventas_costo_unitario CHECK (costo_unitario > 0);
