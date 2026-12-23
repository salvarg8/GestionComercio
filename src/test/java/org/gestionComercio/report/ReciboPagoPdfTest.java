package org.gestionComercio.report;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.cuentacorriente.MovimientoCuentaCorrienteDto;
import org.gestionComercio.dto.empresa.EmpresaDto;
import org.gestionComercio.enums.CondicionIVA;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.FormatoTicket;
import org.gestionComercio.enums.TipoDocumento;
import org.gestionComercio.enums.TipoMovimientoCuentaCorriente;
import org.gestionComercio.util.CurrencyUtils;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class ReciboPagoPdfTest {

    private static EmpresaDto empresa() {
        return EmpresaDto.builder()
                .razonSocial("Almacén Don Pepe")
                .cuit("30712345679")
                .condicionIva(CondicionIVA.RESPONSABLE_INSCRIPTO)
                .direccion("San Martín 123")
                .build();
    }

    private static ClienteDto cliente() {
        return ClienteDto.builder()
                .nombre("Juan").apellido("Gómez")
                .tipoDocumento(TipoDocumento.DNI).numeroDocumento("30123456")
                .build();
    }

    /** Pago de $ 1.200 que dejó al cliente debiendo $ 300 (debía $ 1.500). */
    private static MovimientoCuentaCorrienteDto pago() {
        return MovimientoCuentaCorrienteDto.builder()
                .id(12L)
                .tipo(TipoMovimientoCuentaCorriente.PAGO)
                .fecha(LocalDateTime.of(2026, 12, 18, 10, 30))
                .importe(new BigDecimal("-1200.00"))
                .descripcion("Pago (Efectivo)")
                .formaPago(FormaPago.EFECTIVO)
                .usuarioNombreCompleto("Ana Pérez")
                .saldo(new BigDecimal("300.00"))
                .build();
    }

    private static OpcionesComprobante formato(FormatoTicket formato) {
        return new OpcionesComprobante(formato, false, "Gracias por su pago");
    }

    private static String texto(byte[] pdf) throws IOException {
        try (PDDocument documento = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(documento);
        }
    }

    @Test
    @DisplayName("El recibo muestra la empresa, el cliente, el importe pagado y el saldo antes y después")
    void contenido() throws IOException {

        String texto = texto(ReciboPagoPdf.generar(pago(), null, cliente(), empresa(),
                formato(FormatoTicket.TERMICO_80)));

        assertThat(texto)
                .contains("Almacén Don Pepe")
                .contains(ReciboPagoPdf.TITULO)
                .contains("N° 00000012")
                .contains("Gómez")
                .contains("Forma de pago: Efectivo")
                .contains("Recibió: Ana Pérez")
                .contains("Saldo anterior " + CurrencyUtils.format(new BigDecimal("1500")))
                .contains(CurrencyUtils.format(new BigDecimal("1200")))
                .contains("Saldo después del pago " + CurrencyUtils.format(new BigDecimal("300")))
                .contains("Documento no válido como factura.")
                .contains("Gracias por su pago")
                .doesNotContain(ReciboPagoPdf.ANULADO);
    }

    @Test
    @DisplayName("Un pago que deja saldo a favor lo informa como \"a favor\"")
    void saldoAFavor() throws IOException {

        MovimientoCuentaCorrienteDto pago = pago();
        pago.setSaldo(new BigDecimal("-200.00"));

        assertThat(texto(ReciboPagoPdf.generar(pago, null, cliente(), empresa(), formato(FormatoTicket.TERMICO_58))))
                .contains("Saldo anterior " + CurrencyUtils.format(new BigDecimal("1000")))
                .contains(CurrencyUtils.format(new BigDecimal("200")) + " a favor");
    }

    @Test
    @DisplayName("Un pago anulado sale marcado como ANULADO, con el motivo")
    void anulado() throws IOException {

        MovimientoCuentaCorrienteDto anulacion = MovimientoCuentaCorrienteDto.builder()
                .tipo(TipoMovimientoCuentaCorriente.ANULACION_PAGO)
                .fecha(LocalDateTime.of(2026, 12, 18, 11, 0))
                .descripcion("Anulación de Pago (Efectivo): se cargó dos veces")
                .usuarioNombreCompleto("Ana Pérez")
                .build();

        assertThat(texto(ReciboPagoPdf.generar(pago(), anulacion, cliente(), empresa(),
                formato(FormatoTicket.TERMICO_80))))
                .contains("*** " + ReciboPagoPdf.ANULADO + " ***")
                .contains("se cargó dos veces");
    }

    @Test
    @DisplayName("Sale en el rollo configurado (ancho del rollo y alto del contenido) o en una hoja A4")
    void formato() throws IOException {

        try (PDDocument rollo = Loader.loadPDF(ReciboPagoPdf.generar(pago(), null, cliente(), empresa(),
                formato(FormatoTicket.TERMICO_58)))) {
            PDRectangle pagina = rollo.getPage(0).getMediaBox();
            assertThat(pagina.getWidth()).isCloseTo(58 * 72f / 25.4f, within(0.5f));
            assertThat(pagina.getHeight()).isLessThan(PDRectangle.A4.getHeight());
        }

        try (PDDocument hoja = Loader.loadPDF(ReciboPagoPdf.generar(pago(), null, cliente(), empresa(),
                formato(FormatoTicket.A4)))) {
            assertThat(hoja.getNumberOfPages()).isEqualTo(1);
            assertThat(hoja.getPage(0).getMediaBox().getWidth()).isEqualTo(PDRectangle.A4.getWidth());
            assertThat(hoja.getPage(0).getMediaBox().getHeight()).isEqualTo(PDRectangle.A4.getHeight());
        }
    }

    @Test
    @DisplayName("El número del recibo es el del movimiento, con ocho dígitos")
    void numero() {
        assertThat(ReciboPagoPdf.numero(12L)).isEqualTo("00000012");
        assertThat(ReciboPagoPdf.importePagado(pago())).isEqualByComparingTo("1200");
        assertThat(ReciboPagoPdf.saldoAnterior(pago())).isEqualByComparingTo("1500");
    }
}
