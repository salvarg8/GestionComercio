package org.gestionComercio.report;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.cuentacorriente.MovimientoCuentaCorrienteDto;
import org.gestionComercio.dto.cuentacorriente.ResumenCuentaCorrienteDto;
import org.gestionComercio.dto.empresa.EmpresaDto;
import org.gestionComercio.util.CuitUtils;
import org.gestionComercio.util.CurrencyUtils;
import org.gestionComercio.util.DateUtils;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

import static org.gestionComercio.report.ComprobanteVentaPdf.LEYENDA_NO_FISCAL;
import static org.gestionComercio.report.ComprobanteVentaPdf.ancho;
import static org.gestionComercio.report.ComprobanteVentaPdf.lineasNoVacias;
import static org.gestionComercio.report.ComprobanteVentaPdf.prefijo;
import static org.gestionComercio.report.ComprobanteVentaPdf.recortar;
import static org.gestionComercio.report.ComprobanteVentaPdf.unir;

/**
 * Resumen (estado) de la cuenta corriente de un cliente en un período, para
 * entregarle: datos de la empresa y del cliente, saldo anterior, los
 * movimientos con lo que sumó (Debe) o descontó (Haber) cada uno y el saldo
 * que dejó, los totales del período y el saldo final. En hojas A4; la tabla
 * sigue en las páginas siguientes repitiendo los títulos. No es un
 * comprobante fiscal.
 */
public final class ResumenCuentaPdf {

    public static final String TITULO = "RESUMEN DE CUENTA CORRIENTE";

    private static final float MARGEN = 40;
    private static final float ALTO_FILA = 15;
    private static final float ALTO_PIE = 28;
    private static final float RELLENO = 4;
    private static final float TAMANIO = 8.5f;

    private static final Color GRIS = new Color(110, 110, 110);
    private static final Color GRIS_CLARO = new Color(230, 230, 230);
    private static final Color ROJO = new Color(190, 30, 30);

    private static final String[] TITULOS = {"Fecha", "Tipo", "Descripción", "Debe", "Haber", "Saldo"};
    private static final float[] ANCHOS = {78, 82, 0, 64, 64, 84};
    private static final boolean[] NUMERICA = {false, false, false, true, true, true};

    private final ResumenCuentaCorrienteDto resumen;
    private final EmpresaDto empresa;
    private final LocalDateTime generado;

    private final PDFont normal = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private final PDFont negrita = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

    private final PDRectangle pagina = PDRectangle.A4;
    private final float[] colX = new float[TITULOS.length];
    private final float[] colAncho = new float[TITULOS.length];

    private PDDocument documento;
    private PDPageContentStream contenido;
    private float y;
    private int paginas;

    private ResumenCuentaPdf(ResumenCuentaCorrienteDto resumen, EmpresaDto empresa, LocalDateTime generado) {

        this.resumen = Objects.requireNonNull(resumen, "resumen");
        this.empresa = Objects.requireNonNull(empresa, "empresa");
        this.generado = Objects.requireNonNullElseGet(generado, LocalDateTime::now);

        // La descripción se lleva lo que queda del ancho útil.
        float util = pagina.getWidth() - 2 * MARGEN;
        float fijas = 0;
        for (float a : ANCHOS) {
            fijas += a;
        }

        float x = MARGEN;
        for (int i = 0; i < TITULOS.length; i++) {
            colAncho[i] = ANCHOS[i] == 0 ? util - fijas : ANCHOS[i];
            colX[i] = x;
            x += colAncho[i];
        }
    }

    /**
     * @param resumen  el resumen ya armado (saldos y movimientos)
     * @param empresa  datos de la empresa (Configuración)
     * @param generado cuándo se generó; null = ahora
     * @return el PDF
     */
    public static byte[] generar(ResumenCuentaCorrienteDto resumen, EmpresaDto empresa, LocalDateTime generado) {
        try {
            return new ResumenCuentaPdf(resumen, empresa, generado).generar();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo generar el resumen de cuenta en PDF.", e);
        }
    }

    /** "Del 01/12/2026 al 23/12/2026" o, sin fecha desde, "Hasta el 23/12/2026". */
    static String periodo(ResumenCuentaCorrienteDto resumen) {
        return resumen.desde() == null
                ? "Hasta el " + DateUtils.format(resumen.hasta())
                : "Del " + DateUtils.format(resumen.desde()) + " al " + DateUtils.format(resumen.hasta());
    }

    /** "$ 1.500,00", "$ 200,00 a favor" o "$ 0,00". */
    static String textoSaldo(BigDecimal saldo) {
        return ReciboPagoPdf.textoSaldo(saldo);
    }

    private byte[] generar() throws IOException {

        try (PDDocument doc = new PDDocument()) {

            documento = doc;
            documento.getDocumentInformation().setTitle("Resumen de cuenta de " + resumen.cliente().getNombreCompleto());
            documento.getDocumentInformation().setAuthor(empresa.getRazonSocial());

            nuevaPagina();
            encabezado();
            titulosTabla();

            if (resumen.desde() != null) {
                fila(new String[]{DateUtils.format(resumen.desde()), "", "Saldo anterior", "", "",
                        textoSaldo(resumen.saldoAnterior())}, negrita, Color.BLACK);
            }

            for (MovimientoCuentaCorrienteDto m : resumen.movimientos()) {
                BigDecimal importe = Objects.requireNonNullElse(m.getImporte(), BigDecimal.ZERO);
                String descripcion = m.isAnulado() ? m.getDescripcion() + " (anulado)" : m.getDescripcion();
                fila(new String[]{
                        DateUtils.format(m.getFecha()),
                        m.getTipo() == null ? "" : m.getTipo().getDescripcion(),
                        descripcion,
                        importe.signum() > 0 ? CurrencyUtils.format(importe) : "",
                        importe.signum() < 0 ? CurrencyUtils.format(importe.negate()) : "",
                        textoSaldo(m.getSaldo())}, normal, m.isAnulado() ? GRIS : Color.BLACK);
            }

            if (resumen.movimientos().isEmpty()) {
                fila(new String[]{"", "", "Sin movimientos en el período.", "", "", ""}, normal, GRIS);
            }

            totales();
            pie();
            contenido.close();

            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            documento.save(salida);
            return salida.toByteArray();
        }
    }

    private void nuevaPagina() throws IOException {

        if (contenido != null) {
            pie();
            contenido.close();
        }

        PDPage page = new PDPage(pagina);
        documento.addPage(page);
        contenido = new PDPageContentStream(documento, page);
        paginas++;
        y = pagina.getHeight() - MARGEN;
    }

    private void encabezado() throws IOException {

        escribir(empresa.getRazonSocial(), MARGEN, y - 12, negrita, 12, Color.BLACK);
        y -= 16;

        for (String linea : lineasNoVacias(
                empresa.getNombreFantasia(),
                empresa.getDireccion(),
                unir(" · ", prefijo("Tel. ", empresa.getTelefono()), empresa.getEmail()),
                prefijo("CUIT: ", CuitUtils.formatear(empresa.getCuit())))) {
            escribir(linea, MARGEN, y - 9, normal, 9, GRIS);
            y -= 12;
        }

        y -= 10;
        escribir(TITULO, MARGEN, y - 15, negrita, 15, Color.BLACK);
        escribir("Generado el " + DateUtils.format(generado), derecha("Generado el " + DateUtils.format(generado),
                normal, 9), y - 15, normal, 9, GRIS);
        y -= 22;
        escribir(periodo(resumen), MARGEN, y - 10, normal, 10, Color.BLACK);
        y -= 20;

        ClienteDto cliente = resumen.cliente();

        escribir("Cliente: " + cliente.getNombreCompleto(), MARGEN, y - 10, negrita, 10, Color.BLACK);
        y -= 14;

        for (String linea : lineasNoVacias(
                unir(" · ", documento(cliente), cliente.getCondicionIva() == null ? null
                        : cliente.getCondicionIva().getDescripcion()),
                cliente.getDireccion(),
                unir(" · ", prefijo("Tel. ", cliente.getTelefono()), cliente.getEmail()))) {
            escribir(linea, MARGEN, y - 9, normal, 9, Color.BLACK);
            y -= 12;
        }

        y -= 10;
    }

    private static String documento(ClienteDto cliente) {
        return cliente.getTipoDocumento() == null || cliente.getNumeroDocumento() == null ? null
                : cliente.getTipoDocumento().name() + " " + cliente.getDocumentoFormateado();
    }

    private void titulosTabla() throws IOException {

        contenido.setNonStrokingColor(GRIS_CLARO);
        contenido.addRect(MARGEN, y - ALTO_FILA, pagina.getWidth() - 2 * MARGEN, ALTO_FILA);
        contenido.fill();

        celdas(TITULOS, negrita, Color.BLACK);
        y -= ALTO_FILA;
    }

    private void fila(String[] valores, PDFont fuente, Color color) throws IOException {

        if (y - ALTO_FILA < MARGEN + ALTO_PIE + 2 * ALTO_FILA) {
            nuevaPagina();
            titulosTabla();
        }

        celdas(valores, fuente, color);
        y -= ALTO_FILA;

        contenido.setStrokingColor(GRIS_CLARO);
        contenido.setLineWidth(0.5f);
        contenido.moveTo(MARGEN, y);
        contenido.lineTo(pagina.getWidth() - MARGEN, y);
        contenido.stroke();
    }

    private void celdas(String[] valores, PDFont fuente, Color color) throws IOException {

        for (int i = 0; i < valores.length; i++) {

            String texto = recortar(fuente, TAMANIO, Objects.toString(valores[i], ""), colAncho[i] - 2 * RELLENO);
            float x = NUMERICA[i]
                    ? colX[i] + colAncho[i] - RELLENO - ancho(fuente, TAMANIO, texto)
                    : colX[i] + RELLENO;

            escribir(texto, x, y - ALTO_FILA + 4.5f, fuente, TAMANIO, color);
        }
    }

    private void totales() throws IOException {

        fila(new String[]{"", "", "Totales del período", CurrencyUtils.format(resumen.totalDebe()),
                CurrencyUtils.format(resumen.totalHaber()), ""}, negrita, Color.BLACK);

        y -= 14;

        BigDecimal saldo = resumen.saldoFinal();
        String etiqueta = (saldo.signum() > 0 ? "Saldo a pagar al " : "Saldo al ") + DateUtils.format(resumen.hasta())
                + ": ";
        String valor = textoSaldo(saldo);

        float xValor = pagina.getWidth() - MARGEN - ancho(negrita, 12, valor);
        escribir(etiqueta, xValor - ancho(negrita, 12, etiqueta), y - 12, negrita, 12, Color.BLACK);
        escribir(valor, xValor, y - 12, negrita, 12, saldo.signum() > 0 ? ROJO : Color.BLACK);
        y -= 20;
    }

    private void pie() throws IOException {
        escribir(LEYENDA_NO_FISCAL, MARGEN, MARGEN, normal, 8, GRIS);
        String numero = "Página " + paginas;
        escribir(numero, pagina.getWidth() - MARGEN - ancho(normal, 8, numero), MARGEN, normal, 8, GRIS);
    }

    private float derecha(String texto, PDFont fuente, float tamanio) throws IOException {
        return pagina.getWidth() - MARGEN - ancho(fuente, tamanio, texto);
    }

    private void escribir(String texto, float x, float yBase, PDFont fuente, float tamanio, Color color)
            throws IOException {
        contenido.beginText();
        contenido.setNonStrokingColor(color);
        contenido.setFont(fuente, tamanio);
        contenido.newLineAtOffset(x, yBase);
        contenido.showText(ComprobanteVentaPdf.limpiar(fuente, Objects.toString(texto, "")));
        contenido.endText();
    }
}
