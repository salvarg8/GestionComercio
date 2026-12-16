package org.gestionComercio.mapper;

import org.gestionComercio.dto.etiqueta.FormatoEtiquetaDto;
import org.gestionComercio.entity.FormatoEtiqueta;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

@Mapper(
        componentModel = "spring",
        unmappedTargetPolicy = ReportingPolicy.IGNORE
)
public interface FormatoEtiquetaMapper extends BaseMapper<FormatoEtiquetaDto, FormatoEtiqueta> {

    @Override
    FormatoEtiquetaDto toDto(FormatoEtiqueta entity);

    /* El estado y el predeterminado tienen sus propias operaciones: nunca se cambian al guardar. */

    @Override
    @Mapping(target = "estadoRegistro", ignore = true)
    @Mapping(target = "predeterminado", ignore = true)
    FormatoEtiqueta toEntity(FormatoEtiquetaDto dto);

    @Override
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "estadoRegistro", ignore = true)
    @Mapping(target = "predeterminado", ignore = true)
    void updateEntity(FormatoEtiquetaDto dto, @MappingTarget FormatoEtiqueta entity);
}
