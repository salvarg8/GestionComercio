-- =====================================================================
-- V17: caja de los pagos de cuenta corriente (COM58)
--
-- Un pago en efectivo ingresa a una caja (movimiento de caja COBRO). La
-- caja queda en el pago para que, si se anula, el efectivo se devuelva de
-- esa misma caja mientras siga abierta. Sólo un pago en efectivo tiene
-- caja, y puede no tenerla si se registró sin caja abierta porque la
-- configuración no la exige.
--
-- Agregar una columna no modifica filas, así que no choca con el trigger
-- que impide modificar movimientos (V16).
-- =====================================================================

ALTER TABLE movimientos_cuenta_corriente
    ADD COLUMN caja_id bigint;

ALTER TABLE movimientos_cuenta_corriente
    ADD CONSTRAINT fk_movimientos_cc_caja FOREIGN KEY (caja_id) REFERENCES cajas (id);

ALTER TABLE movimientos_cuenta_corriente
    ADD CONSTRAINT ck_movimientos_cc_caja
        CHECK (caja_id IS NULL OR (tipo = 'PAGO' AND forma_pago = 'EFECTIVO'));

CREATE INDEX idx_movimientos_cc_caja ON movimientos_cuenta_corriente (caja_id);
