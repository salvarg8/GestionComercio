package org.gestionComercio.importacion;

import org.apache.poi.EncryptedDocumentException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.FormulaError;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.NumberToTextConverter;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.importacion.PlanillaProductos.Celda;
import org.gestionComercio.importacion.PlanillaProductos.Fila;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Lee la planilla de productos (.xlsx o .xls) y genera la planilla modelo. */
public final class ExcelProductos {

    public static final int FILAS_MAX = 10_000;

    static final String HOJA = "Productos";

    /** Los títulos pueden estar debajo de un encabezado, como en las listas de los proveedores. */
    private static final int FILAS_HASTA_TITULOS = 20;

    /** Las que se dejan preparadas con formato de texto en la planilla modelo. */
    private static final int FILAS_CON_FORMATO = 2_000;

    private static final int ANCHO_CARACTER = 256;

    private ExcelProductos() {
    }

    /** @throws BusinessException con el motivo si no se puede leer o no es una planilla de productos */
    public static PlanillaProductos leer(byte[] archivo) {

        try (Workbook libro = WorkbookFactory.create(new ByteArrayInputStream(archivo))) {
            return leer(libro.getSheet(HOJA) != null ? libro.getSheet(HOJA) : libro.getSheetAt(0));
        } catch (EncryptedDocumentException e) {
            throw new BusinessException("La planilla tiene contraseña. Guárdela sin contraseña e intente de nuevo.");
        } catch (BusinessException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new BusinessException("No se pudo leer el archivo: no parece una planilla de Excel (.xlsx o .xls) "
                    + "o está dañado.");
        }
    }

    private static PlanillaProductos leer(Sheet hoja) {

        Map<Integer, ColumnaProductos> columnas = new TreeMap<>();
        List<String> ignoradas = new ArrayList<>();
        int filaTitulos = buscarTitulos(hoja, columnas, ignoradas);

        List<Fila> filas = new ArrayList<>();

        for (int i = filaTitulos + 1; i <= hoja.getLastRowNum(); i++) {

            Row row = hoja.getRow(i);
            Map<ColumnaProductos, Celda> valores = new EnumMap<>(ColumnaProductos.class);

            if (row != null) {
                columnas.forEach((posicion, columna) -> {
                    Celda celda = celda(row.getCell(posicion));
                    if (celda != null) {
                        valores.put(columna, celda);
                    }
                });
            }

            if (!valores.isEmpty()) {
                filas.add(new Fila(i + 1, valores));
            }

            if (filas.size() > FILAS_MAX) {
                throw new BusinessException("La planilla tiene más de " + FILAS_MAX
                        + " productos. Divídala en varias.");
            }
        }

        if (filas.isEmpty()) {
            throw new BusinessException("La planilla no tiene productos debajo de los títulos.");
        }

        return new PlanillaProductos(List.copyOf(columnas.values()), List.copyOf(ignoradas), List.copyOf(filas));
    }

    /** La primera fila con el código o el código de barras y alguna otra columna conocida. */
    private static int buscarTitulos(Sheet hoja, Map<Integer, ColumnaProductos> columnas, List<String> ignoradas) {

        for (int i = 0; i <= Math.min(hoja.getLastRowNum(), FILAS_HASTA_TITULOS); i++) {

            Row row = hoja.getRow(i);
            columnas.clear();
            ignoradas.clear();

            if (row == null) {
                continue;
            }

            for (Cell cell : row) {

                Celda titulo = celda(cell);

                if (titulo == null) {
                    continue;
                }

                ColumnaProductos columna = ColumnaProductos.deTitulo(titulo.texto()).orElse(null);

                if (columna == null) {
                    ignoradas.add(titulo.texto());
                } else if (columnas.containsValue(columna)) {
                    throw new BusinessException("La columna \"" + columna.getTitulo() + "\" está repetida.");
                } else {
                    columnas.put(cell.getColumnIndex(), columna);
                }
            }

            if (columnas.size() > 1 && (columnas.containsValue(ColumnaProductos.CODIGO)
                    || columnas.containsValue(ColumnaProductos.CODIGO_BARRAS))) {
                return i;
            }
        }

        throw new BusinessException("No se encontraron los títulos de las columnas. La planilla tiene que tener "
                + "\"Código\" o \"Código de barras\" y al menos otra columna de la planilla modelo.");
    }

    /** @return null si está vacía */
    private static Celda celda(Cell cell) {

        if (cell == null) {
            return null;
        }

        // De una fórmula interesa el resultado que calculó Excel.
        CellType tipo = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();

        return switch (tipo) {
            case STRING -> texto(cell.getStringCellValue());
            case BOOLEAN -> texto(cell.getBooleanCellValue() ? "Sí" : "No");
            case ERROR -> texto(FormulaError.forInt(cell.getErrorCellValue()).getString());
            case NUMERIC -> numero(cell);
            default -> null;
        };
    }

    private static Celda texto(String valor) {
        String limpio = valor.replace('\u00A0', ' ').strip();
        return limpio.isEmpty() ? null : new Celda(limpio, null);
    }

    private static Celda numero(Cell cell) {

        CellStyle estilo = cell.getCellStyle();

        if (DateUtil.isCellDateFormatted(cell)) {
            return texto(new DataFormatter(Locale.of("es", "AR")).formatCellValue(cell));
        }

        BigDecimal valor = new BigDecimal(NumberToTextConverter.toText(cell.getNumericCellValue()));
        String formato = estilo.getDataFormatString();

        // Un código guardado como número con formato "0000000000000" muestra los ceros de adelante.
        String texto = formato != null && formato.matches("0{2,}") && valor.signum() >= 0
                && valor.stripTrailingZeros().scale() <= 0
                ? String.format("%0" + formato.length() + "d", valor.toBigIntegerExact())
                : (valor.signum() == 0 ? BigDecimal.ZERO : valor.stripTrailingZeros()).toPlainString();

        return new Celda(texto, valor);
    }

    // ------------------------------------------------------------------
    // Planilla modelo
    // ------------------------------------------------------------------

    /** Una planilla vacía con los títulos, y otra hoja que explica cada columna. */
    public static byte[] modelo() {

        try (XSSFWorkbook libro = new XSSFWorkbook()) {

            CellStyle titulo = libro.createCellStyle();
            Font negrita = libro.createFont();
            negrita.setBold(true);
            titulo.setFont(negrita);
            titulo.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            titulo.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            CellStyle texto = libro.createCellStyle();
            texto.setDataFormat(libro.createDataFormat().getFormat("@"));

            Sheet hoja = libro.createSheet(HOJA);
            Sheet ayuda = libro.createSheet("Instrucciones");
            Row titulos = hoja.createRow(0);
            hoja.createFreezePane(0, 1);

            int fila = 0;
            fila = instruccion(ayuda, fila, "Complete la hoja \"" + HOJA + "\", una fila por producto. "
                    + "Puede borrar las columnas que no use.");
            fila = instruccion(ayuda, fila, "Si el código o el código de barras ya existe, se actualiza ese producto: "
                    + "las celdas vacías no cambian nada.");
            fila++;

            for (ColumnaProductos columna : ColumnaProductos.values()) {

                int posicion = columna.ordinal();
                Cell celda = titulos.createCell(posicion);
                celda.setCellValue(columna.getTitulo());
                celda.setCellStyle(titulo);
                hoja.setColumnWidth(posicion, (columna.getTitulo().length() + 6) * ANCHO_CARACTER);

                Row explicacion = ayuda.createRow(fila++);
                explicacion.createCell(0).setCellValue(columna.getTitulo());
                explicacion.getCell(0).setCellStyle(titulo);
                explicacion.createCell(1).setCellValue(columna.getAyuda());
            }

            // Con formato de texto, Excel no convierte los códigos a número ni les saca los ceros.
            for (ColumnaProductos codigo : List.of(ColumnaProductos.CODIGO, ColumnaProductos.CODIGO_BARRAS)) {
                hoja.setDefaultColumnStyle(codigo.ordinal(), texto);
                for (int i = 1; i <= FILAS_CON_FORMATO; i++) {
                    Row row = hoja.getRow(i) == null ? hoja.createRow(i) : hoja.getRow(i);
                    row.createCell(codigo.ordinal()).setCellStyle(texto);
                }
            }

            hoja.setColumnWidth(ColumnaProductos.NOMBRE.ordinal(), 40 * ANCHO_CARACTER);
            ayuda.setColumnWidth(0, 24 * ANCHO_CARACTER);
            ayuda.setColumnWidth(1, 100 * ANCHO_CARACTER);

            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            libro.write(salida);
            return salida.toByteArray();

        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo generar la planilla modelo.", e);
        }
    }

    private static int instruccion(Sheet hoja, int fila, String texto) {
        hoja.createRow(fila).createCell(0).setCellValue(texto);
        return fila + 1;
    }

}
