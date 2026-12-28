package org.gestionComercio.service.impl;

import org.gestionComercio.dto.reporte.ColumnaReporte;
import org.gestionComercio.entity.Cliente;
import org.gestionComercio.entity.ComprobanteArca;
import org.gestionComercio.entity.IvaComprobanteArca;
import org.gestionComercio.entity.Venta;
import org.gestionComercio.enums.TipoComprobante;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LibroIvaVentasTest {

    private static final LocalDate DIA = LocalDate.of(2026, 12, 1);

    @Test
    @DisplayName("cada comprobante lleva los datos y los importes informados a ARCA")
    void renglon() {
        Cliente cliente = Cliente.builder().nombre("Kiosco Sol").build();
        ComprobanteArca factura = comprobante(TipoComprobante.FACTURA_A, cliente, "121.00", "100.00",
                new IvaComprobanteArca(5, new BigDecimal("100.00"), new BigDecimal("21.00")));
        factura.setDocTipo(80);
        factura.setDocNro(30712345671L);
        factura.setCondicionIvaReceptor(1);

        LibroIvaVentas libro = LibroIvaVentas.de(List.of(factura));

        // En el PDF se puede cortar el nombre, pero no los datos que identifican al comprobante.
        assertThat(libro.columnas()).filteredOn(ColumnaReporte::esAjustable).extracting(ColumnaReporte::titulo)
                .containsExactly("Cliente", "Condición IVA");
        assertThat(libro.filas().get(0)).containsExactly(DIA, "Factura A", "0003-00000123", "Kiosco Sol",
                "CUIT 30712345671", "Responsable inscripto", new BigDecimal("100.00"), new BigDecimal("21.00"),
                BigDecimal.ZERO, new BigDecimal("121.00"));
    }

    @Test
    @DisplayName("la nota de crédito va en negativo y compensa a su factura")
    void notaDeCredito() {
        IvaComprobanteArca iva = new IvaComprobanteArca(5, new BigDecimal("100.00"), new BigDecimal("21.00"));

        LibroIvaVentas libro = LibroIvaVentas.de(List.of(
                comprobante(TipoComprobante.FACTURA_B, null, "121.00", "100.00", iva),
                comprobante(TipoComprobante.NOTA_CREDITO_B, null, "121.00", "100.00", iva)));

        assertThat(libro.filas().get(1).get(9)).isEqualTo(new BigDecimal("-121.00"));
        assertThat(libro.totales().subList(LibroIvaVentas.PRIMER_IMPORTE, 10))
                .allSatisfy(total -> assertThat((BigDecimal) total).isZero());
        assertThat(libro.totales().get(1)).isEqualTo("2 comprobantes");
    }

    @Test
    @DisplayName("las facturas C van en su columna: no discriminan IVA")
    void facturaC() {
        LibroIvaVentas libro = LibroIvaVentas.de(List.of(
                comprobante(TipoComprobante.FACTURA_C, null, "500.00", "500.00")));

        assertThat(libro.columnas()).extracting(ColumnaReporte::titulo)
                .endsWith("Exento", "Sin discriminar (C)", "Total");
        assertThat(libro.filas().get(0).subList(3, 9)).containsExactly("Consumidor final", "", "",
                BigDecimal.ZERO, new BigDecimal("500.00"), new BigDecimal("500.00"));
    }

    @Test
    @DisplayName("sin comprobantes queda vacío, con totales en cero")
    void vacio() {
        LibroIvaVentas libro = LibroIvaVentas.de(List.of());

        assertThat(libro.filas()).isEmpty();
        assertThat(libro.totales()).hasSameSizeAs(libro.columnas());
    }

    private static ComprobanteArca comprobante(TipoComprobante tipo, Cliente cliente, String total, String neto,
                                               IvaComprobanteArca... alicuotas) {
        return ComprobanteArca.builder()
                .venta(Venta.builder().cliente(cliente).build())
                .tipoComprobante(tipo).puntoVenta(3).numero(123L).fecha(DIA)
                .importeTotal(new BigDecimal(total)).importeNeto(new BigDecimal(neto))
                .alicuotas(List.of(alicuotas))
                .build();
    }
}
