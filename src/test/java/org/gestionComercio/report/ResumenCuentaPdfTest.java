package org.gestionComercio.report;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.cuentacorriente.MovimientoCuentaCorrienteDto;
import org.gestionComercio.dto.cuentacorriente.ResumenCuentaCorrienteDto;
import org.gestionComercio.dto.empresa.EmpresaDto;
import org.gestionComercio.enums.CondicionIVA;
import org.gestionComercio.enums.TipoDocumento;
import org.gestionComercio.enums.TipoMovimientoCuentaCorriente;
import org.gestionComercio.util.CurrencyUtils;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ResumenCuentaPdfTest {

    private static final LocalDate DESDE = LocalDate.of(2026, 12, 1);
    private static final LocalDate HASTA = LocalDate.of(2026, 12, 23);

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
                .telefono("351 555-1234")
                .build();
    }

    private static MovimientoCuentaCorrienteDto movimiento(TipoMovimientoCuentaCorriente tipo, int dia,
                                                           String importe, String descripcion, String saldo) {
        return MovimientoCuentaCorrienteDto.builder()
                .tipo(tipo)
                .fecha(LocalDateTime.of(2026, 12, dia, 10, 0))
                .importe(new BigDecimal(importe))
                .descripcion(descripcion)
                .saldo(new BigDecimal(saldo))
                .build();
    }

    private static String texto(byte[] pdf) throws IOException {
        try (PDDocument documento = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(documento);
        }
    }

    private static int paginas(byte[] pdf) throws IOException {
        try (PDDocument documento = Loader.loadPDF(pdf)) {
            return documento.getNumberOfPages();
        }
    }

    @Test
    @DisplayName("El resumen muestra la empresa, el cliente, el período, el saldo anterior, los movimientos, "
            + "los totales y el saldo final")
    void contenido() throws IOException {

        // Debía $ 1.000; compró $ 2.500, pagó $ 3.000 y otro pago de $ 500 se anuló.
        MovimientoCuentaCorrienteDto anulado = movimiento(TipoMovimientoCuentaCorriente.PAGO, 10, "-500.00",
                "Pago (Transferencia)", "-2000.00");
        anulado.setAnulado(true);

        ResumenCuentaCorrienteDto resumen = new ResumenCuentaCorrienteDto(cliente(), DESDE, HASTA,
                new BigDecimal("1000.00"),
                List.of(movimiento(TipoMovimientoCuentaCorriente.VENTA, 5, "2500.00", "Ticket N° 00000009", "3500.00"),
                        movimiento(TipoMovimientoCuentaCorriente.PAGO, 8, "-3000.00", "Pago (Efectivo)", "500.00"),
                        anulado,
                        movimiento(TipoMovimientoCuentaCorriente.ANULACION_PAGO, 11, "500.00",
                                "Anulación de pago: error", "500.00")),
                new BigDecimal("500.00"));

        String texto = texto(ResumenCuentaPdf.generar(resumen, empresa(), LocalDateTime.of(2026, 12, 23, 18, 0)));

        assertThat(texto)
                .contains("Almacén Don Pepe")
                .contains(ResumenCuentaPdf.TITULO)
                .contains("Del 01/12/2026 al 23/12/2026")
                .contains("Cliente: Gómez, Juan")
                .contains("DNI 30123456")
                .contains("Saldo anterior")
                .contains("Ticket N° 00000009")
                .contains("Pago (Transferencia) (anulado)")
                .contains("Anulación de pago")
                .contains("Totales del período")
                .contains(CurrencyUtils.format(new BigDecimal("3000.00")))
                .contains(CurrencyUtils.format(new BigDecimal("3500.00")))
                .contains("Saldo a pagar al 23/12/2026: " + CurrencyUtils.format(new BigDecimal("500.00")))
                .contains(ComprobanteVentaPdf.LEYENDA_NO_FISCAL)
                .contains("Página 1");

        assertThat(resumen.totalDebe()).isEqualByComparingTo("3000.00");
        assertThat(resumen.totalHaber()).isEqualByComparingTo("3500.00");
    }

    @Test
    @DisplayName("Sin fecha desde no hay saldo anterior; con saldo a favor no dice \"a pagar\"")
    void desdeElPrincipioYSaldoAFavor() throws IOException {

        ResumenCuentaCorrienteDto resumen = new ResumenCuentaCorrienteDto(cliente(), null, HASTA, null,
                List.of(movimiento(TipoMovimientoCuentaCorriente.PAGO, 3, "-200.00", "Pago (Efectivo)", "-200.00")),
                new BigDecimal("-200.00"));

        String texto = texto(ResumenCuentaPdf.generar(resumen, empresa(), null));

        assertThat(texto)
                .contains("Hasta el 23/12/2026")
                .doesNotContain("Saldo anterior")
                .contains("Saldo al 23/12/2026: " + CurrencyUtils.format(new BigDecimal("200.00")) + " a favor");
    }

    @Test
    @DisplayName("Un período sin movimientos lo dice, y el saldo final es el anterior")
    void sinMovimientos() throws IOException {

        ResumenCuentaCorrienteDto resumen = new ResumenCuentaCorrienteDto(cliente(), DESDE, HASTA,
                new BigDecimal("750.00"), List.of(), null);

        assertThat(resumen.saldoFinal()).isEqualByComparingTo("750.00");
        assertThat(texto(ResumenCuentaPdf.generar(resumen, empresa(), null)))
                .contains("Sin movimientos en el período.")
                .contains("Saldo a pagar al 23/12/2026: " + CurrencyUtils.format(new BigDecimal("750.00")));
    }

    @Test
    @DisplayName("Muchos movimientos siguen en otras páginas, todos presentes")
    void variasPaginas() throws IOException {

        List<MovimientoCuentaCorrienteDto> movimientos = new ArrayList<>();
        BigDecimal saldo = BigDecimal.ZERO;
        for (int i = 1; i <= 120; i++) {
            saldo = saldo.add(BigDecimal.TEN);
            movimientos.add(movimiento(TipoMovimientoCuentaCorriente.VENTA, 1 + i % 20, "10.00",
                    "Ticket N° " + String.format("%08d", i), saldo.toPlainString()));
        }

        byte[] pdf = ResumenCuentaPdf.generar(
                new ResumenCuentaCorrienteDto(cliente(), DESDE, HASTA, BigDecimal.ZERO, movimientos, saldo),
                empresa(), null);

        assertThat(paginas(pdf)).isGreaterThan(1);
        String texto = texto(pdf);
        assertThat(texto).contains("Ticket N° 00000001").contains("Ticket N° 00000120").contains("Página 2");
    }
}
