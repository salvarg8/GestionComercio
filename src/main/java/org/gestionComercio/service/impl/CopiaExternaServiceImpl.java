package org.gestionComercio.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.gestionComercio.backup.BackupProperties;
import org.gestionComercio.backup.BloqueoRestauracion;
import org.gestionComercio.backup.CarpetaExterna;
import org.gestionComercio.dto.backup.EstadoCopiaExterna;
import org.gestionComercio.entity.CopiaExterna;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.repository.CopiaExternaRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.CopiaExternaService;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Los métodos que copian no abren una transacción: una copia a la red puede
 * tardar minutos. Están sincronizados para que la revisión automática y la
 * pantalla no copien a la vez.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CopiaExternaServiceImpl implements CopiaExternaService {

    static final int RETENCION_MAXIMA = 365;

    private static final int LARGO_MAXIMO = 500;

    private final CopiaExternaRepository repository;
    private final BackupProperties properties;
    private final BloqueoRestauracion bloqueo;
    private final SesionUsuario sesionUsuario;

    @Override
    public EstadoCopiaExterna obtener() {
        return repository.findFirstByOrderByIdAsc()
                .map(c -> new EstadoCopiaExterna(c.getCarpeta(), c.getRetencion(), c.getDesde(), c.getUltimaCopia(),
                        c.getError(), c.getErrorDesde()))
                .orElseGet(EstadoCopiaExterna::sinConfigurar);
    }

    @Override
    public synchronized EstadoCopiaExterna guardar(String carpeta, int retencion) {

        sesionUsuario.requerirPermiso(PermisoCodigo.BACKUP_CREAR);

        if (!properties.automatico()) {
            throw new BusinessException("La copia fuera de la PC se configura en la PC servidor, "
                    + "que es la que hace las copias automáticas.");
        }
        if (retencion < 1 || retencion > RETENCION_MAXIMA) {
            throw new BusinessException("La cantidad de copias a conservar tiene que estar entre 1 y "
                    + RETENCION_MAXIMA + ".");
        }

        String nueva = carpeta == null || carpeta.isBlank() ? null : validarCarpeta(carpeta.strip());

        CopiaExterna copia = repository.findFirstByOrderByIdAsc().orElseGet(CopiaExterna::new);

        if (!Objects.equals(copia.getCarpeta(), nueva)) {
            // Lo registrado era de la otra carpeta.
            copia.setCarpeta(nueva);
            copia.setDesde(nueva == null ? null : LocalDateTime.now());
            copia.setUltimaCopia(null);
            copia.setError(null);
            copia.setErrorDesde(null);
        }

        copia.setRetencion(retencion);
        repository.saveAndFlush(copia);

        sincronizar();

        return obtener();
    }

    private String validarCarpeta(String carpeta) {

        if (carpeta.length() > LARGO_MAXIMO) {
            throw new BusinessException("La ruta de la carpeta es demasiado larga.");
        }

        try {
            Path externa = Path.of(carpeta);

            if (!externa.isAbsolute() || !Files.isDirectory(externa)) {
                throw new BusinessException("La carpeta " + carpeta + " no existe o no está disponible.");
            }

            Path local = properties.carpetaAutomatica();

            if (Files.isDirectory(local) && Files.isSameFile(local, externa)) {
                throw new BusinessException("Esa es la carpeta de las copias automáticas de esta PC. "
                        + "Elija otra, fuera de esta PC.");
            }

            return externa.toString();

        } catch (InvalidPathException | IOException ex) {
            throw new BusinessException("No se puede usar la carpeta " + carpeta + ": " + ex.getMessage(), ex);
        }
    }

    @Override
    public synchronized void sincronizar() {

        if (!properties.automatico() || bloqueo.isRestaurandoAqui() || bloqueo.restauracionEnCurso()) {
            return;
        }

        CopiaExterna copia = repository.findFirstByOrderByIdAsc().orElse(null);

        if (copia == null || copia.getCarpeta() == null) {
            return;
        }

        try {
            List<Path> borradas = CarpetaExterna.sincronizar(properties.carpetaAutomatica(),
                    Path.of(copia.getCarpeta()), copia.getRetencion(), fecha -> registrarCopia(copia, fecha));

            borradas.forEach(borrada -> log.info("Copia externa vieja borrada: {}", borrada));

            if (copia.getError() != null) {
                repository.registrarError(copia.getId(), null, null);
                log.info("La copia fuera de la PC volvió a funcionar: {}", copia.getCarpeta());
            }

        } catch (IOException | UncheckedIOException | InvalidPathException ex) {
            registrarError(copia, ex);
        }
    }

    private void registrarCopia(CopiaExterna copia, LocalDateTime fecha) {
        if (!fecha.equals(copia.getUltimaCopia())) {
            repository.registrarCopia(copia.getId(), fecha);
            log.info("Copia fuera de la PC al día en {} (copia del {})", copia.getCarpeta(), fecha);
        }
    }

    /** Se reintenta cada pocos minutos: sólo se registra cuando el motivo cambia. */
    private void registrarError(CopiaExterna copia, Exception ex) {

        String detalle = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
        String error = detalle.length() > LARGO_MAXIMO ? detalle.substring(0, LARGO_MAXIMO) : detalle;

        if (error.equals(copia.getError())) {
            return;
        }

        LocalDateTime desde = copia.getErrorDesde() != null ? copia.getErrorDesde() : LocalDateTime.now();
        repository.registrarError(copia.getId(), error, desde);
        log.warn("No se pudo copiar fuera de la PC, en {}", copia.getCarpeta(), ex);
    }
}
