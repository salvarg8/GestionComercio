-- =====================================================================
-- V14: recuperación de cobros con QR pendientes o sin venta (COM50)
--
-- Reembolso de un cobro pagado sin venta:
-- - clave_reembolso: clave de idempotencia del reembolso. Se fija al marcar
--   el cobro como reembolso en proceso (antes de llamar a Mercado Pago) y se
--   reutiliza en cada reintento, así un corte o dos PC a la vez no piden dos
--   reembolsos distintos.
-- - fecha_pedido_reembolso: cuándo se pidió. Mientras el pedido puede estar
--   en camino, una consulta que todavía no muestra el reembolso no devuelve
--   el cobro a acreditado (lo que permitiría registrar su venta).
--
-- Índice de los cobros pagados sin venta, que se listan y se avisan hasta
-- registrar la venta o reembolsarlos.
--
-- El permiso COBRO_QR_RESOLVER lo crea DataInitializer a partir de
-- PermisoCodigo y lo asigna al rol ADMIN.
-- =====================================================================

ALTER TABLE cobros_qr ADD COLUMN clave_reembolso varchar(64);
ALTER TABLE cobros_qr ADD COLUMN fecha_pedido_reembolso timestamp(6);

CREATE INDEX idx_cobros_qr_sin_venta
    ON cobros_qr (fecha_creacion)
    WHERE estado = 'ACREDITADO' AND venta_id IS NULL;
