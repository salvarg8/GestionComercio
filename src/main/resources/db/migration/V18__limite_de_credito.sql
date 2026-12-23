-- =====================================================================
-- V18: límite de crédito de los clientes (COM61)
--
-- El límite ya existe desde V16 (clientes.limite_credito: null es sin
-- límite; 0, sin crédito). Una venta en cuenta corriente que lo supera la
-- tiene que autorizar un usuario con CUENTA_CORRIENTE_AUTORIZAR_LIMITE:
--
-- ventas.usuario_autorizacion_credito_id  quién autorizó superar el
--                                         límite; null si no hizo falta
--
-- El permiso lo crea DataInitializer a partir de PermisoCodigo y lo asigna
-- al rol ADMIN.
-- =====================================================================

ALTER TABLE ventas
    ADD COLUMN usuario_autorizacion_credito_id bigint;

ALTER TABLE ventas
    ADD CONSTRAINT fk_ventas_usuario_autorizacion_credito
        FOREIGN KEY (usuario_autorizacion_credito_id) REFERENCES usuarios (id);

ALTER TABLE ventas
    ADD CONSTRAINT ck_ventas_autorizacion_credito
        CHECK (usuario_autorizacion_credito_id IS NULL OR forma_pago = 'CUENTA_CORRIENTE');
