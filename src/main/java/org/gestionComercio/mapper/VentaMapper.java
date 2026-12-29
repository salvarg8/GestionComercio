package org.gestionComercio.mapper;

import org.gestionComercio.dto.venta.PagoVentaDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.entity.Cliente;
import org.gestionComercio.entity.PagoVenta;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.entity.Venta;
import org.mapstruct.IterableMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import org.mapstruct.ReportingPolicy;

import java.util.List;

/**
 * Sólo convierte de entidad a DTO: las ventas las crea {@code VentaService}.
 *
 * <p>{@link #toDto} incluye los renglones; {@link #toResumen} no los toca,
 * para listar ventas sin cargar sus detalles.
 */
@Mapper(
        componentModel = "spring",
        unmappedTargetPolicy = ReportingPolicy.IGNORE,
        uses = {DetalleVentaMapper.class, ComprobanteArcaMapper.class}
)
public interface VentaMapper {

    @Mapping(target = "factura", source = "facturaArca")
    @Mapping(target = "notaCredito", source = "notaCreditoArca")
    @Mapping(target = "clienteId", source = "cliente.id")
    @Mapping(target = "clienteNombre", expression = "java(nombreCliente(entity.getCliente()))")
    @Mapping(target = "cajaId", source = "caja.id")
    @Mapping(target = "usuarioId", source = "usuario.id")
    @Mapping(target = "usuarioNombre", source = "usuario.usuario")
    @Mapping(target = "usuarioNombreCompleto", expression = "java(nombreCompleto(entity.getUsuario()))")
    @Mapping(target = "usuarioAnulacionNombreCompleto",
            expression = "java(nombreCompleto(entity.getUsuarioAnulacion()))")
    @Mapping(target = "usuarioAutorizacionCreditoNombreCompleto",
            expression = "java(nombreCompleto(entity.getUsuarioAutorizacionCredito()))")
    VentaDto toDto(Venta entity);

    @Named("resumen")
    @Mapping(target = "detalles", ignore = true)
    @Mapping(target = "factura", source = "facturaArca")
    @Mapping(target = "notaCredito", source = "notaCreditoArca")
    @Mapping(target = "clienteId", source = "cliente.id")
    @Mapping(target = "clienteNombre", expression = "java(nombreCliente(entity.getCliente()))")
    @Mapping(target = "cajaId", source = "caja.id")
    @Mapping(target = "usuarioId", source = "usuario.id")
    @Mapping(target = "usuarioNombre", source = "usuario.usuario")
    @Mapping(target = "usuarioNombreCompleto", expression = "java(nombreCompleto(entity.getUsuario()))")
    @Mapping(target = "usuarioAnulacionNombreCompleto",
            expression = "java(nombreCompleto(entity.getUsuarioAnulacion()))")
    @Mapping(target = "usuarioAutorizacionCreditoNombreCompleto", ignore = true)
    VentaDto toResumen(Venta entity);

    @IterableMapping(qualifiedByName = "resumen")
    List<VentaDto> toResumenList(List<Venta> entities);

    default PagoVentaDto toPagoDto(PagoVenta entity) {
        return entity == null ? null : new PagoVentaDto(entity.getFormaPago(), entity.getImporte(),
                entity.getDevolucion() == null ? null : entity.getDevolucion().getId());
    }

    /** "Apellido, Nombre", sólo el nombre (razón social) si no tiene apellido, o consumidor final. */
    default String nombreCliente(Cliente cliente) {

        if (cliente == null) {
            return VentaDto.CONSUMIDOR_FINAL;
        }

        return cliente.getApellido() == null || cliente.getApellido().isBlank()
                ? cliente.getNombre()
                : cliente.getApellido() + ", " + cliente.getNombre();
    }

    /** "Nombre Apellido" del usuario, o null si no hay usuario. */
    default String nombreCompleto(Usuario usuario) {
        return usuario == null ? null : usuario.getNombre() + " " + usuario.getApellido();
    }

}
