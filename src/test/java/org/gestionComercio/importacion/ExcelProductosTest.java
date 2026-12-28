package org.gestionComercio.importacion;

import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.importacion.PlanillaProductos.Celda;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExcelProductosTest {

    static byte[] libro(Workbook libro, Object[]... filas) {
        try (libro; ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Sheet hoja = libro.createSheet();
            for (int i = 0; i < filas.length; i++) {
                Row row = hoja.createRow(i);
                for (int j = 0; j < filas[i].length; j++) {
                    if (filas[i][j] instanceof Number n) {
                        row.createCell(j).setCellValue(n.doubleValue());
                    } else if (filas[i][j] != null) {
                        row.createCell(j).setCellValue(filas[i][j].toString());
                    }
                }
            }
            libro.write(salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] xlsx(Object[]... filas) {
        return libro(new XSSFWorkbook(), filas);
    }

    private static Object[] fila(Object... valores) {
        return valores;
    }

    @Test
    @DisplayName("La planilla modelo completada se lee: títulos y códigos con sus ceros")
    void modeloCompletado() throws IOException {

        byte[] completada;

        try (Workbook libro = new XSSFWorkbook(new ByteArrayInputStream(ExcelProductos.modelo()));
             ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Row row = libro.getSheet(ExcelProductos.HOJA).getRow(1);
            Cell barras = row.getCell(ColumnaProductos.CODIGO_BARRAS.ordinal());
            assertThat(barras.getCellStyle().getDataFormatString()).isEqualTo("@");
            row.getCell(ColumnaProductos.CODIGO.ordinal()).setCellValue("007");
            barras.setCellValue("0012345678905");
            libro.write(salida);
            completada = salida.toByteArray();
        }

        PlanillaProductos planilla = ExcelProductos.leer(completada);

        assertThat(planilla.columnas()).containsExactly(ColumnaProductos.values());
        assertThat(planilla.columnasIgnoradas()).isEmpty();
        assertThat(planilla.filas()).singleElement().satisfies(fila -> {
            assertThat(fila.numero()).isEqualTo(2);
            assertThat(fila.valores().get(ColumnaProductos.CODIGO)).isEqualTo(new Celda("007", null));
            assertThat(fila.valores().get(ColumnaProductos.CODIGO_BARRAS).texto()).isEqualTo("0012345678905");
        });
    }

    @Test
    @DisplayName("La planilla modelo sin completar avisa que no tiene productos")
    void modeloVacio() {
        byte[] modelo = ExcelProductos.modelo();
        assertThatThrownBy(() -> ExcelProductos.leer(modelo))
                .isInstanceOf(BusinessException.class).hasMessageContaining("no tiene productos");
    }

    @Test
    @DisplayName("Reconoce los títulos en cualquier orden, sin acentos, y debajo de un encabezado; y lee .xls")
    void titulosFlexibles() {

        byte[] archivo = libro(new HSSFWorkbook(),
                fila("Lista de precios de mayo"),
                fila(),
                fila("PRECIO", "codigo *", "Observaciones"),
                fila(1500.5, "A1", "x"),
                fila(),
                fila(null, 7790001000019d));

        PlanillaProductos planilla = ExcelProductos.leer(archivo);

        assertThat(planilla.columnas())
                .containsExactly(ColumnaProductos.PRECIO_VENTA, ColumnaProductos.CODIGO);
        assertThat(planilla.columnasIgnoradas()).containsExactly("Observaciones");
        assertThat(planilla.filas()).extracting(PlanillaProductos.Fila::numero).containsExactly(4, 6);
        assertThat(planilla.filas().get(0).valores().get(ColumnaProductos.PRECIO_VENTA).numero())
                .isEqualByComparingTo(new BigDecimal("1500.5"));
        // Un número largo no pasa a notación científica.
        assertThat(planilla.filas().get(1).valores().get(ColumnaProductos.CODIGO).texto())
                .isEqualTo("7790001000019");
    }

    @Test
    @DisplayName("Un código numérico con formato de ceros se lee como se ve en Excel")
    void formatoConCeros() throws IOException {

        byte[] archivo;

        try (Workbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Sheet hoja = libro.createSheet();
            CellStyle ceros = libro.createCellStyle();
            ceros.setDataFormat(libro.createDataFormat().getFormat("0000000000000"));
            hoja.createRow(0).createCell(0).setCellValue("Código de barras");
            hoja.getRow(0).createCell(1).setCellValue("Nombre");
            Cell celda = hoja.createRow(1).createCell(0);
            celda.setCellValue(12345678905d);
            celda.setCellStyle(ceros);
            libro.write(salida);
            archivo = salida.toByteArray();
        }

        assertThat(ExcelProductos.leer(archivo).filas().get(0).valores().get(ColumnaProductos.CODIGO_BARRAS).texto())
                .isEqualTo("0012345678905");
    }

    @Test
    @DisplayName("Rechaza lo que no es una planilla de productos, con el motivo")
    void rechazos() {

        for (List<Object> caso : List.<List<Object>>of(
                List.of("hola".getBytes(), "no parece una planilla"),
                List.of(new byte[0], "no parece una planilla"),
                List.of(xlsx(fila("Cliente", "Saldo"), fila("Ana", 1)), "No se encontraron los títulos"),
                List.of(xlsx(fila("Código", "Nombre", "Codigo"), fila("1", "a", "2")), "repetida"))) {

            assertThatThrownBy(() -> ExcelProductos.leer((byte[]) caso.get(0)))
                    .isInstanceOf(BusinessException.class).hasMessageContaining((String) caso.get(1));
        }
    }

}
