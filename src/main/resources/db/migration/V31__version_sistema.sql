-- =====================================================================
-- V31: versión más nueva del sistema que usó esta base (COM86)
--
-- Una única fila. Cada PC la sube al iniciar si la suya es mayor; las que
-- tienen una anterior avisan que hay que actualizarlas. No alcanza con mirar
-- las migraciones: una versión nueva puede no traer ninguna.
-- =====================================================================

CREATE TABLE version_sistema (
    id      smallint     PRIMARY KEY,
    version varchar(50)  NOT NULL,
    fecha   timestamp(6) NOT NULL,
    CONSTRAINT ck_version_sistema_unica CHECK (id = 1)
);

INSERT INTO version_sistema (id, version, fecha) VALUES (1, '0', now());
