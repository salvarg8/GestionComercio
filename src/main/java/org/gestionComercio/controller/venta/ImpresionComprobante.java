package org.gestionComercio.controller.venta;

import lombok.RequiredArgsConstructor;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.impresion.ImpresoraLocal;
import org.gestionComercio.impresion.SalidaPdf;
import org.gestionComercio.service.ComprobanteVentaService;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Genera el comprobante de una venta y lo manda a la impresora de
 * comprobantes elegida en esta PC (Configuración del sistema). Sin impresora
 * elegida, lo abre con el visor de PDF del sistema (ver {@link SalidaPdf}).
 */
@Component
@RequiredArgsConstructor
public class ImpresionComprobante {

    private static final String CARPETA = "comprobantes";

    private final ComprobanteVentaService comprobanteVentaService;
    private final ImpresoraLocal impresoraLocal;
    private final SalidaPdf salidaPdf;

    /**
     * @throws BusinessException si no se puede guardar el PDF o falla la impresión
     */
    public void imprimir(VentaDto venta) {

        byte[] pdf = comprobanteVentaService.generarPdf(venta.getId());

        enviar(pdf, nombreArchivo(venta), impresoraLocal.leer());
    }

    /**
     * Envía el PDF a la impresora indicada, o lo abre en el visor si no hay.
     *
     * @param nombre nombre del archivo (sin extensión) y del trabajo de impresión
     */
    public void enviar(byte[] pdf, String nombre, Optional<String> impresora) {
        salidaPdf.enviar(pdf, CARPETA, nombre, impresora);
    }

    /** "Ticket-00000012" a partir de "Ticket N° 00000012"; "Venta-ID" si no tiene comprobante. */
    static String nombreArchivo(VentaDto venta) {

        String comprobante = venta.getComprobante();

        String base = comprobante == null || comprobante.isBlank()
                ? "Venta-" + venta.getId()
                : comprobante.replace("N°", "");

        return base.trim().replaceAll("[^\\p{L}\\p{N}]+", "-");
    }
}
