-- =====================================================================
-- V20: cambio de contraseña obligatorio (COM69)
--
-- usuarios.debe_cambiar_password  true si la contraseña no la eligió el
--     propio usuario (la inicial del sistema o la que le asignó un
--     administrador): se le pide una nueva al ingresar.
--
-- Los usuarios existentes quedan sin la marca. A quien siga usando la
-- contraseña inicial se lo reconoce al ingresar: está cifrada con BCrypt y
-- no se puede comparar por SQL.
-- =====================================================================

ALTER TABLE usuarios
    ADD COLUMN debe_cambiar_password boolean NOT NULL DEFAULT false;
