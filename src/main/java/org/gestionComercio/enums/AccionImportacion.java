package org.gestionComercio.enums;

/** Qué va a pasar con una fila de la planilla al importarla. */
public enum AccionImportacion implements Descriptible {

    CREAR("Nuevo"),
    ACTUALIZAR("Actualiza"),
    SIN_CAMBIOS("Sin cambios"),
    ERROR("Error");

    private final String descripcion;

    AccionImportacion(String descripcion) {
        this.descripcion = descripcion;
    }

    @Override
    public String getDescripcion() {
        return descripcion;
    }

    @Override
    public String toString() {
        return descripcion;
    }

}
