package org.gestionComercio.service.impl;

import lombok.RequiredArgsConstructor;
import org.gestionComercio.dto.etiqueta.FormatoEtiquetaDto;
import org.gestionComercio.entity.FormatoEtiqueta;
import org.gestionComercio.enums.EstadoRegistro;
import org.gestionComercio.enums.FiltroEstado;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.TipoEtiqueta;
import org.gestionComercio.exception.EntityNotFoundException;
import org.gestionComercio.exception.ValidationException;
import org.gestionComercio.mapper.FormatoEtiquetaMapper;
import org.gestionComercio.repository.FormatoEtiquetaRepository;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.FormatoEtiquetaService;
import org.gestionComercio.validation.FormatoEtiquetaValidator;
import org.gestionComercio.validation.ValidationResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional
public class FormatoEtiquetaServiceImpl implements FormatoEtiquetaService {

    private final FormatoEtiquetaRepository repository;
    private final FormatoEtiquetaMapper mapper;
    private final FormatoEtiquetaValidator validator;
    private final SesionUsuario sesionUsuario;

    @Override
    public FormatoEtiquetaDto save(FormatoEtiquetaDto dto) {

        sesionUsuario.requerirPermiso(PermisoCodigo.CONFIGURACION_EDITAR);

        dto.setId(null);
        normalizar(dto);
        validar(dto);

        FormatoEtiqueta formato = mapper.toEntity(dto);
        formato.setId(null);
        formato.setEstadoRegistro(EstadoRegistro.ACTIVO);
        formato.setPredeterminado(false);

        return mapper.toDto(repository.save(formato));
    }

    @Override
    public FormatoEtiquetaDto update(FormatoEtiquetaDto dto) {

        sesionUsuario.requerirPermiso(PermisoCodigo.CONFIGURACION_EDITAR);

        normalizar(dto);
        validar(dto);

        FormatoEtiqueta formato = buscar(dto.getId(), EstadoRegistro.ACTIVO);

        mapper.updateEntity(dto, formato);

        return mapper.toDto(repository.save(formato));
    }

    @Override
    public void darDeBaja(Long id) {

        sesionUsuario.requerirPermiso(PermisoCodigo.CONFIGURACION_EDITAR);

        FormatoEtiqueta formato = buscar(id, EstadoRegistro.ACTIVO);
        formato.setEstadoRegistro(EstadoRegistro.INACTIVO);
        // Un formato dado de baja no puede venir elegido al imprimir.
        formato.setPredeterminado(false);
        repository.save(formato);
    }

    @Override
    public void marcarPredeterminado(Long id) {

        sesionUsuario.requerirPermiso(PermisoCodigo.CONFIGURACION_EDITAR);

        FormatoEtiqueta formato = buscar(id, EstadoRegistro.ACTIVO);

        repository.findFirstByPredeterminadoTrue()
                .filter(anterior -> !anterior.getId().equals(formato.getId()))
                .ifPresent(anterior -> {
                    anterior.setPredeterminado(false);
                    // Primero se desmarca el anterior: el índice único admite un solo predeterminado.
                    repository.saveAndFlush(anterior);
                });

        formato.setPredeterminado(true);
        repository.save(formato);
    }

    @Transactional(readOnly = true)
    @Override
    public Optional<FormatoEtiquetaDto> predeterminado() {

        requerirVer();

        return repository.findFirstByPredeterminadoTrue().map(mapper::toDto);
    }

    /** Vuelve a validar el formato: mientras estuvo dado de baja, otro pudo tomar su nombre. */
    @Override
    public void habilitar(Long id) {

        sesionUsuario.requerirPermiso(PermisoCodigo.CONFIGURACION_EDITAR);

        FormatoEtiqueta formato = buscar(id, EstadoRegistro.INACTIVO);

        validar(mapper.toDto(formato));

        formato.setEstadoRegistro(EstadoRegistro.ACTIVO);
        repository.save(formato);
    }

    @Override
    public void delete(Long id) {
        darDeBaja(id);
    }

    @Transactional(readOnly = true)
    @Override
    public Optional<FormatoEtiquetaDto> findById(Long id) {

        requerirVer();

        return repository.findById(id).map(mapper::toDto);
    }

    /** Formatos activos, ordenados por nombre. */
    @Transactional(readOnly = true)
    @Override
    public List<FormatoEtiquetaDto> findAll() {
        return buscar(FiltroEstado.ACTIVOS);
    }

    /** Formatos activos cuyo nombre contiene el texto. */
    @Transactional(readOnly = true)
    @Override
    public List<FormatoEtiquetaDto> search(String texto) {

        String buscado = texto == null ? "" : texto.strip().toLowerCase();

        return buscar(FiltroEstado.ACTIVOS).stream()
                .filter(f -> f.getNombre().toLowerCase().contains(buscado))
                .toList();
    }

    @Transactional(readOnly = true)
    @Override
    public List<FormatoEtiquetaDto> buscar(FiltroEstado filtro) {

        requerirVer();

        List<FormatoEtiqueta> formatos = switch (filtro == null ? FiltroEstado.ACTIVOS : filtro) {
            case ACTIVOS -> repository.findByEstadoRegistroOrderByNombreAsc(EstadoRegistro.ACTIVO);
            case DADOS_DE_BAJA -> repository.findByEstadoRegistroOrderByNombreAsc(EstadoRegistro.INACTIVO);
            case TODOS -> repository.findAllByOrderByNombreAsc();
        };

        return mapper.toDtoList(formatos);
    }

    @Transactional(readOnly = true)
    @Override
    public long count() {
        return buscar(FiltroEstado.ACTIVOS).size();
    }

    private void requerirVer() {
        sesionUsuario.requerirAlgunPermiso(PermisoCodigo.CONFIGURACION_VER, PermisoCodigo.ETIQUETA_GENERAR);
    }

    private void validar(FormatoEtiquetaDto dto) {

        ValidationResult result = validator.validate(dto);

        if (result.hasErrors()) {
            throw new ValidationException(result);
        }
    }

    /**
     * Recorta el nombre. En rollo térmico se imprime una etiqueta por página:
     * una fila, una columna y sin márgenes ni separaciones.
     */
    private void normalizar(FormatoEtiquetaDto dto) {

        dto.setNombre(dto.getNombre() == null ? null : dto.getNombre().strip());

        if (dto.getTipo() == TipoEtiqueta.ROLLO_TERMICO) {
            dto.setFilas(1);
            dto.setColumnas(1);
            dto.setMargenSuperior(BigDecimal.ZERO);
            dto.setMargenIzquierdo(BigDecimal.ZERO);
            dto.setSeparacionHorizontal(BigDecimal.ZERO);
            dto.setSeparacionVertical(BigDecimal.ZERO);
        }
    }

    private FormatoEtiqueta buscar(Long id, EstadoRegistro estado) {

        return repository.findByIdAndEstadoRegistro(id, estado)
                .orElseThrow(() -> new EntityNotFoundException(estado == EstadoRegistro.ACTIVO
                        ? "No existe un formato de etiqueta activo con ID: " + id
                        : "No existe un formato de etiqueta dado de baja con ID: " + id));
    }
}
