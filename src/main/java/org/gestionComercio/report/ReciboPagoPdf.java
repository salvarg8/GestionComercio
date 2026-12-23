package org.gestionComercio.report;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.util.Matrix;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.cuentacorriente.MovimientoCuentaCorrienteDto;
import org.gestionComercio.dto.empresa.EmpresaDto;
import org.gestionComercio.util.CuitUtils;
import org.gestionComercio.util.CurrencyUtils;
import org.gestionComercio.util.DateUtils;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.gestionComercio.report.ComprobanteVentaPdf.LEYENDA_NO_FISCAL;
import static org.gestionComercio.report.ComprobanteVentaPdf.ancho;
import static org.gestionComercio.report.ComprobanteVentaPdf.cargarLogo;
import static org.gestionComercio.report.ComprobanteVentaPdf.limpiar;
import static org.gestionComercio.report.ComprobanteVentaPdf.lineasNoVacias;
import static org.gestionComercio.report.ComprobanteVentaPdf.partir;
import static org.gestionComercio.report.ComprobanteVentaPdf.prefijo;
import static org.gestionComercio.report.ComprobanteVentaPdf.recortar;
import static org.gestionComercio.report.ComprobanteVentaPdf.unir;

/**
 * Comprobante de un pago a la cuenta corriente, para entregarle al cliente:
 * datos de la empresa y del cliente, importe, forma de pago y el saldo antes
 * y después del pago. No es un comprobante fiscal.
 *
 * <p>Sale en el formato de los tickets de la configuración: en el rollo de la
 * impresora térmica (el largo que necesite) o en una hoja A4, en una sola
 * columna. Un pago anulado lleva la marca ANULADO, la fecha y el motivo.
 *
 * <p>Primero se arma la lista de renglones y después se dibuja: así se conoce
 * el alto total antes de crear la página del rollo.
 */
public final class ReciboPagoPdf {

    static final String TITULO = "RECIBO DE PAGO";

    static final String ANULADO = "ANULADO";

    private static final float PUNTOS_POR_MM = 72f / 25.4f;

    private static final Color ROJO = new Color(190, 30, 30);

    private enum Alineacion { IZQUIERDA, CENTRO }

    /** Un renglón: texto a la izquierda o centrado, y opcionalmente un importe a la derecha. */
    private record Renglon(String texto, String derecha, PDFont fuente, float tamanio,
                           Alineacion alineacion, Color color, boolean separador) {
    }

    private final MovimientoCuentaCorrienteDto pago;
    private final MovimientoCuentaCorrienteDto anulacion;
    private final ClienteDto cliente;
    private final EmpresaDto empresa;
    private final OpcionesComprobante opciones;

    /** En A4 los tamaños de letra y los márgenes son más grandes que en el rollo. */
    private final boolean a4;
    private final float escala;
    private final float margen;
    private final float ancho;
    private final float util;

    private final PDFont normal = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private final PDFont negrita = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

    private final List<Renglon> renglones = new ArrayList<>();

    private ReciboPagoPdf(MovimientoCuentaCorrienteDto pago, MovimientoCuentaCorrienteDto anulacion,
                          ClienteDto cliente, EmpresaDto empresa, OpcionesComprobante opciones) {

        this.pago = Objects.requireNonNull(pago, "pago");
        this.anulacion = anulacion;
        this.cliente = cliente;
        this.empresa = Objects.requireNonNull(empresa, "empresa");
        this.opciones = Objects.requireNonNullElse(opciones, OpcionesComprobante.porDefecto());

        this.a4 = !this.opciones.formatoTicket().esTermico();
        this.escala = a4 ? 1.5f : 1f;
        this.margen = a4 ? 50 : 6;
        this.ancho = a4 ? PDRectangle.A4.getWidth() : this.opciones.formatoTicket().getMilimetros() * PUNTOS_POR_MM;
        this.util = ancho - 2 * margen;
    }

    /**
     * @param pago      el pago, con el saldo que dejó ({@link MovimientoCuentaCorrienteDto#getSaldo()})
     * @param anulacion el movimiento que lo anuló; null si sigue vigente
     * @param cliente   el cliente que pagó
     * @param empresa   datos de la empresa (Configuración)
     * @param opciones  formato del ticket, logo y texto de pie; null = por defecto
     * @return el PDF
     */
    public static byte[] generar(MovimientoCuentaCorrienteDto pago, MovimientoCuentaCorrienteDto anulacion,
                                 ClienteDto cliente, EmpresaDto empresa, OpcionesComprobante opciones) {
        try {
            return new ReciboPagoPdf(pago, anulacion, cliente, empresa, opciones).generar();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo generar el comprobante del pago en PDF.", e);
        }
    }

    /** "00000012": el número del recibo es el del movimiento. */
    public static String numero(Long pagoId) {
        return String.format("%08d", pagoId == null ? 0 : pagoId);
    }

    /** Importe pagado, en positivo (en el libro, un pago descuenta deuda y se guarda negativo). */
    static BigDecimal importePagado(MovimientoCuentaCorrienteDto pago) {
        return pago.getImporte() == null ? BigDecimal.ZERO : pago.getImporte().abs();
    }

    /** Saldo antes del pago: el que dejó, menos el pago. */
    static BigDecimal saldoAnterior(MovimientoCuentaCorrienteDto pago) {
        BigDecimal despues = Objects.requireNonNullElse(pago.getSaldo(), BigDecimal.ZERO);
        return despues.subtract(Objects.requireNonNullElse(pago.getImporte(), BigDecimal.ZERO));
    }

    /** "$ 1.500,00", "$ 200,00 a favor" o "$ 0,00". */
    static String textoSaldo(BigDecimal saldo) {
        BigDecimal valor = Objects.requireNonNullElse(saldo, BigDecimal.ZERO);
        return valor.signum() < 0
                ? CurrencyUtils.format(valor.negate()) + " a favor"
                : CurrencyUtils.format(valor);
    }

    private byte[] generar() throws IOException {

        try (PDDocument documento = new PDDocument()) {

            documento.getDocumentInformation().setTitle("Recibo de pago N° " + numero(pago.getId()));
            documento.getDocumentInformation().setAuthor(empresa.getRazonSocial());

            PDImageXObject logo = opciones.imprimirLogo() ? cargarLogo(empresa.getLogo(), documento) : null;
            float[] tamanioLogo = logo == null ? new float[]{0, 0} : tamanioLogo(logo);

            armar();

            float contenido = tamanioLogo[1] + (logo == null ? 0 : 6 * escala)
                    + (float) renglones.stream().mapToDouble(this::alto).sum();

            float alto = a4 ? PDRectangle.A4.getHeight() : 2 * margen + contenido;

            PDPage pagina = new PDPage(new PDRectangle(ancho, alto));
            documento.addPage(pagina);

            try (PDPageContentStream cs = new PDPageContentStream(documento, pagina)) {

                float y = alto - margen;

                if (logo != null) {
                    cs.drawImage(logo, (ancho - tamanioLogo[0]) / 2, y - tamanioLogo[1],
                            tamanioLogo[0], tamanioLogo[1]);
                    y -= tamanioLogo[1] + 6 * escala;
                }

                for (Renglon renglon : renglones) {
                    dibujar(cs, renglon, y);
                    y -= alto(renglon);
                }

                if (anulacion != null) {
                    marcaDeAgua(cs, alto - margen - contenido, alto);
                }
            }

            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            documento.save(salida);
            return salida.toByteArray();
        }
    }

    // ------------------------------------------------------------------
    // Contenido
    // ------------------------------------------------------------------

    private void armar() throws IOException {

        // Comercio
        centrado(negrita, 10, empresa.getRazonSocial());

        for (String linea : lineasNoVacias(
                empresa.getNombreFantasia(),
                empresa.getDireccion(),
                unir(" · ", prefijo("Tel. ", empresa.getTelefono()), empresa.getEmail()),
                prefijo("CUIT: ", CuitUtils.formatear(empresa.getCuit())),
                prefijo("IVA: ", empresa.getCondicionIva() == null ? null : empresa.getCondicionIva().getDescripcion()))) {
            centrado(normal, 7, linea);
        }

        separador();

        // Comprobante
        centrado(negrita, 11, TITULO);
        centrado(negrita, 9, "N° " + numero(pago.getId()));
        centrado(normal, 8, "Fecha: " + DateUtils.format(pago.getFecha()));

        separador();

        // Cliente
        izquierda(normal, 8, "Cliente: " + (cliente == null ? "" : cliente.getNombreCompleto()));

        if (cliente != null && cliente.getNumeroDocumento() != null) {
            izquierda(normal, 8, unir(" ", Objects.toString(cliente.getTipoDocumento(), ""),
                    cliente.getDocumentoFormateado()));
        }

        izquierda(normal, 8, "Forma de pago: " + Objects.toString(pago.getFormaPago(), ""));
        izquierda(normal, 8, "Detalle: " + Objects.toString(pago.getDescripcion(), ""));
        izquierda(normal, 8, "Recibió: " + Objects.toString(pago.getUsuarioNombreCompleto(), ""));

        if (anulacion != null) {
            separador();
            agregar(new Renglon("*** " + ANULADO + " ***", null, negrita, 11, Alineacion.CENTRO, ROJO, false));
            centrado(normal, 7, DateUtils.format(anulacion.getFecha())
                    + Objects.toString(prefijo(" por ", anulacion.getUsuarioNombreCompleto()), ""));
            izquierda(normal, 7, Objects.toString(anulacion.getDescripcion(), ""));
        }

        separador();

        importe(normal, 8, "Saldo anterior", textoSaldo(saldoAnterior(pago)));
        importe(negrita, 11, "PAGÓ", CurrencyUtils.format(importePagado(pago)));
        importe(normal, 8, "Saldo después del pago", textoSaldo(pago.getSaldo()));

        separador();

        centrado(normal, 7, LEYENDA_NO_FISCAL);

        // Texto de pie de la configuración: horario, redes, políticas de cambio.
        if (!opciones.lineasPie().isEmpty()) {

            separador();

            for (String linea : opciones.lineasPie()) {
                centrado(normal, 7, linea);
            }
        }
    }

    private void centrado(PDFont fuente, float tamanio, String texto) throws IOException {
        for (String linea : partir(fuente, tamanio * escala, Objects.toString(texto, ""), util)) {
            agregar(new Renglon(linea, null, fuente, tamanio, Alineacion.CENTRO, Color.BLACK, false));
        }
    }

    private void izquierda(PDFont fuente, float tamanio, String texto) throws IOException {
        for (String linea : partir(fuente, tamanio * escala, Objects.toString(texto, ""), util)) {
            agregar(new Renglon(linea, null, fuente, tamanio, Alineacion.IZQUIERDA, Color.BLACK, false));
        }
    }

    private void importe(PDFont fuente, float tamanio, String etiqueta, String valor) {
        agregar(new Renglon(etiqueta, valor, fuente, tamanio, Alineacion.IZQUIERDA, Color.BLACK, false));
    }

    private void separador() {
        agregar(new Renglon(null, null, normal, 8, Alineacion.IZQUIERDA, Color.BLACK, true));
    }

    private void agregar(Renglon renglon) {
        renglones.add(renglon);
    }

    // ------------------------------------------------------------------
    // Dibujo
    // ------------------------------------------------------------------

    private float alto(Renglon r) {
        return (r.separador() ? 8 : r.tamanio() + 3) * escala;
    }

    /** y es el borde superior del renglón. */
    private void dibujar(PDPageContentStream cs, Renglon r, float y) throws IOException {

        if (r.separador()) {
            float yLinea = y - alto(r) / 2;
            cs.setLineDashPattern(new float[]{2, 2}, 0);
            cs.setLineWidth(0.5f);
            cs.moveTo(margen, yLinea);
            cs.lineTo(ancho - margen, yLinea);
            cs.stroke();
            cs.setLineDashPattern(new float[]{}, 0);
            return;
        }

        float tamanio = r.tamanio() * escala;
        float base = y - tamanio;
        cs.setNonStrokingColor(r.color());

        String derecha = r.derecha() == null ? null : limpiar(r.fuente(), r.derecha());
        float anchoDerecha = derecha == null ? 0 : ancho(r.fuente(), tamanio, derecha);

        // El texto de la izquierda no pisa el importe de la derecha.
        String izquierda = recortar(r.fuente(), tamanio, r.texto(),
                util - (anchoDerecha == 0 ? 0 : anchoDerecha + 6));

        float x = r.alineacion() == Alineacion.CENTRO
                ? (ancho - ancho(r.fuente(), tamanio, izquierda)) / 2
                : margen;

        // Primero la etiqueta y después el importe: así se lee en orden al copiar el texto del PDF.
        texto(cs, r.fuente(), tamanio, x, base, izquierda);

        if (derecha != null) {
            texto(cs, r.fuente(), tamanio, ancho - margen - anchoDerecha, base, derecha);
        }

        cs.setNonStrokingColor(Color.BLACK);
    }

    private static void texto(PDPageContentStream cs, PDFont fuente, float tamanio, float x, float y, String valor)
            throws IOException {
        cs.beginText();
        cs.setFont(fuente, tamanio);
        cs.newLineAtOffset(x, y);
        cs.showText(valor);
        cs.endText();
    }

    private float[] tamanioLogo(PDImageXObject logo) {
        float anchoMax = Math.min(110 * escala, util);
        float altoMax = 45 * escala;
        float factor = Math.min(anchoMax / logo.getWidth(), altoMax / logo.getHeight());
        return new float[]{logo.getWidth() * factor, logo.getHeight() * factor};
    }

    /** "ANULADO" en diagonal sobre lo impreso, repetido a lo largo del recibo. */
    private void marcaDeAgua(PDPageContentStream cs, float desde, float hasta) throws IOException {

        PDExtendedGraphicsState transparente = new PDExtendedGraphicsState();
        transparente.setNonStrokingAlphaConstant(0.18f);

        float tamanio = Math.min(ancho, 230 * escala) / 6;
        float largo = ancho(negrita, tamanio, ANULADO);
        double angulo = Math.toRadians(35);
        float paso = 200 * escala;
        float alto = hasta - desde;

        cs.saveGraphicsState();
        cs.setGraphicsStateParameters(transparente);
        cs.setNonStrokingColor(ROJO);

        for (float cy = desde + Math.min(alto / 2, paso / 2); cy < hasta; cy += paso) {
            float x = (float) (ancho / 2 - Math.cos(angulo) * largo / 2);
            float y = (float) (cy - Math.sin(angulo) * largo / 2);
            cs.beginText();
            cs.setFont(negrita, tamanio);
            cs.setTextMatrix(Matrix.getRotateInstance(angulo, x, y));
            cs.showText(ANULADO);
            cs.endText();
        }

        cs.restoreGraphicsState();
    }
}
