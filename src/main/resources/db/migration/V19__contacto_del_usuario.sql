-- =====================================================================
-- V19: datos de contacto del usuario (COM66)
--
-- usuarios.telefono  opcional; lo carga cada usuario desde Mi perfil o
--                    un administrador desde el formulario de usuarios
-- usuarios.email     opcional, mismo formato que el email de clientes
-- =====================================================================

ALTER TABLE usuarios
    ADD COLUMN telefono varchar(50);

ALTER TABLE usuarios
    ADD COLUMN email varchar(100);
