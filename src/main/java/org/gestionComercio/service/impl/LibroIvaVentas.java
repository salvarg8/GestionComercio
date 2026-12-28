package org.gestionComercio.service.impl;

import org.gestionComercio.dto.reporte.ColumnaReporte;
import org.gestionComercio.dto.reporte.FormatoDato;
import org.gestionComercio.entity.Cliente;
import org.gestionComercio.entity.ComprobanteArca;
import org.gestionComercio.entity.IvaComprobanteArca;
import org.gestionComercio.enums.AlicuotaIVA;
import org.gestionComercio.enums.CondicionIVA;
import org.gestionComercio.enums.TipoComprobante;
import org.gestionComercio.enums.TipoDocumento;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;

/**
 * Libro IVA ventas: un renglón por comprobante autorizado, con los importes
 * que se informaron a ARCA, sin volver a calcularlos. Las notas de crédito van
 * en negativo. Sólo aparecen las columnas de las alícuotas usadas en el período.
 */
record LibroIvaVentas(List<ColumnaReporte> columnas, List<List<Object>> filas, List<Object> totales) {

    /** Columnas de texto antes de los importes: fecha, comprobante, número, cliente, documento y condición. */
    static final int PRIMER_IMPORTE = 6;

    static LibroIvaVentas de(List<ComprobanteArca> comprobantes) {

        TreeSet<Integer> alicuotas = new TreeSet<>();
        comprobantes.forEach(c -> c.getAlicuotas().forEach(iva -> alicuotas.add(iva.getAlicuotaArca())));

        // Las facturas C no discriminan IVA: su importe va aparte, para no mezclarlo con el neto gravado.
        boolean hayC = comprobantes.stream().anyMatch(LibroIvaVentas::noDiscrimina);

        List<ColumnaReporte> columnas = new ArrayList<>(List.of(
                ColumnaReporte.de("Fecha", FormatoDato.FECHA),
                ColumnaReporte.textoCompleto("Comprobante"),
                ColumnaReporte.textoCompleto("Número"),
                ColumnaReporte.texto("Cliente"),
                ColumnaReporte.textoCompleto("Documento"),
                ColumnaReporte.texto("Condición IVA")));

        for (int alicuota : alicuotas) {
            columnas.add(importe("Neto " + descripcion(alicuota)));
            columnas.add(importe("IVA " + descripcion(alicuota)));
        }
        columnas.add(importe("Exento"));
        if (hayC) {
            columnas.add(importe("Sin discriminar (C)"));
        }
        columnas.add(importe("Total"));

        BigDecimal[] sumas = new BigDecimal[columnas.size() - PRIMER_IMPORTE];
        Arrays.fill(sumas, BigDecimal.ZERO);
        List<List<Object>> filas = new ArrayList<>();

        for (ComprobanteArca comprobante : comprobantes) {

            List<BigDecimal> importes = importes(comprobante, alicuotas, hayC);

            for (int i = 0; i < sumas.length; i++) {
                sumas[i] = sumas[i].add(importes.get(i));
            }

            List<Object> fila = new ArrayList<>(datos(comprobante));
            fila.addAll(importes);
            filas.add(Collections.unmodifiableList(fila));
        }

        List<Object> totales = new ArrayList<>(Collections.nCopies(PRIMER_IMPORTE, null));
        totales.set(0, ReporteServiceImpl.TOTAL);
        totales.set(1, comprobantes.size() + (comprobantes.size() == 1 ? " comprobante" : " comprobantes"));
        totales.addAll(List.of(sumas));

        return new LibroIvaVentas(columnas, filas, Collections.unmodifiableList(totales));
    }

    private static List<BigDecimal> importes(ComprobanteArca comprobante, TreeSet<Integer> alicuotas, boolean hayC) {

        List<BigDecimal> importes = new ArrayList<>();

        for (int alicuota : alicuotas) {
            BigDecimal neto = BigDecimal.ZERO;
            BigDecimal impuesto = BigDecimal.ZERO;
            for (IvaComprobanteArca iva : comprobante.getAlicuotas()) {
                if (iva.getAlicuotaArca() == alicuota) {
                    neto = neto.add(iva.getBaseImponible());
                    impuesto = impuesto.add(iva.getImporte());
                }
            }
            importes.add(neto);
            importes.add(impuesto);
        }

        importes.add(oCero(comprobante.getImporteExento()));
        if (hayC) {
            importes.add(noDiscrimina(comprobante) ? oCero(comprobante.getImporteNeto()) : BigDecimal.ZERO);
        }
        importes.add(oCero(comprobante.getImporteTotal()));

        return comprobante.getTipoComprobante().esNotaCredito()
                ? importes.stream().map(BigDecimal::negate).toList()
                : importes;
    }

    private static List<Object> datos(ComprobanteArca comprobante) {

        Cliente cliente = comprobante.getVenta().getCliente();

        return Arrays.asList(
                comprobante.getFecha(),
                comprobante.getTipoComprobante().getDescripcion(),
                String.format("%0" + TipoComprobante.DIGITOS_PUNTO_VENTA + "d-%0" + TipoComprobante.DIGITOS_NUMERO + "d",
                        comprobante.getPuntoVenta(), comprobante.getNumero()),
                nombre(cliente),
                documento(comprobante),
                condicion(comprobante.getCondicionIvaReceptor()));
    }

    private static String nombre(Cliente cliente) {
        if (cliente == null) {
            return "Consumidor final";
        }
        return cliente.getApellido() == null ? cliente.getNombre() : cliente.getNombre() + " " + cliente.getApellido();
    }

    /** El documento informado a ARCA, que puede no ser el que hoy tiene el cliente. */
    private static String documento(ComprobanteArca comprobante) {

        if (comprobante.getDocNro() == null || comprobante.getDocNro() == 0) {
            return "";
        }

        return Arrays.stream(TipoDocumento.values())
                .filter(tipo -> Integer.valueOf(tipo.getCodigoArca()).equals(comprobante.getDocTipo()))
                .findFirst()
                .map(tipo -> tipo + " ")
                .orElse("") + comprobante.getDocNro();
    }

    private static String condicion(Integer codigo) {
        return Arrays.stream(CondicionIVA.values())
                .filter(condicion -> codigo != null && condicion.getCodigoArca() == codigo)
                .findFirst()
                .map(CondicionIVA::getDescripcion)
                .orElse("");
    }

    private static boolean noDiscrimina(ComprobanteArca comprobante) {
        return comprobante.getTipoComprobante().getLetra() == 'C';
    }

    private static String descripcion(int codigoArca) {
        AlicuotaIVA alicuota = AlicuotaIVA.deCodigoArca(codigoArca);
        return alicuota == null ? "(alícuota " + codigoArca + ")" : alicuota.getDescripcion();
    }

    private static ColumnaReporte importe(String titulo) {
        return ColumnaReporte.de(titulo, FormatoDato.IMPORTE);
    }

    private static BigDecimal oCero(BigDecimal valor) {
        return valor == null ? BigDecimal.ZERO : valor;
    }
}
