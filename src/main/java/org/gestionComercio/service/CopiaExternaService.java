package org.gestionComercio.service;

import org.gestionComercio.dto.backup.EstadoCopiaExterna;

/**
 * Copias automáticas en una segunda carpeta, fuera de la PC servidor (una
 * sincronizada con la nube, una de red o un disco externo).
 */
public interface CopiaExternaService {

    /** Configuración y estado, desde cualquier PC. */
    EstadoCopiaExterna obtener();

    /**
     * Cambia la carpeta externa y copia en el momento lo que falte. Sólo desde
     * la PC servidor. Requiere BACKUP_CREAR.
     *
     * @param carpeta null o vacía para dejar de copiar afuera (no borra las copias que ya están)
     * @return cómo quedó, incluido el error si no se pudo copiar
     */
    EstadoCopiaExterna guardar(String carpeta, int retencion);

    /**
     * Lleva a la carpeta externa las copias automáticas que falten y borra las
     * más viejas. No lanza excepción si la carpeta no está disponible: lo deja
     * registrado y se reintenta la próxima vez.
     */
    void sincronizar();
}
