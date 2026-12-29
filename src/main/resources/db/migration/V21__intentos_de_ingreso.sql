-- =====================================================================
-- V21: límite de intentos fallidos de ingreso (COM70)
--
-- Un contador por nombre de usuario ingresado, compartido por todas las PC.
-- Cuenta también los que no existen: si no, el bloqueo revelaría cuáles sí.
--
-- clave            SHA-256 del nombre en minúsculas. No se guarda el texto:
--                  por error se puede escribir ahí la contraseña.
-- fallidos         intentos fallidos seguidos; un ingreso correcto lo vuelve a 0
-- bloqueado_hasta  fin del bloqueo; vence solo. Se compara con la hora del
--                  servidor, no con la de cada PC.
-- =====================================================================

CREATE TABLE intentos_ingreso (
    clave           varchar(64) NOT NULL,
    fallidos        integer     NOT NULL,
    bloqueado_hasta timestamp with time zone,
    CONSTRAINT pk_intentos_ingreso PRIMARY KEY (clave),
    CONSTRAINT ck_intentos_ingreso_fallidos CHECK (fallidos >= 0)
);
