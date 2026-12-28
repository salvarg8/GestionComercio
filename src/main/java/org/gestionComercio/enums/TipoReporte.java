package org.gestionComercio.enums;

import lombok.Getter;

import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

/**
 * Reportes de gestión disponibles, con el permiso que exige cada uno y si se
 * filtran por rango de fechas. Los de inventario muestran la situación actual.
 */
@Getter
public enum TipoReporte implements Descriptible {

    VENTAS_POR_PERIODO(
            "Ventas por período",
            "Ventas de cada día del período. Las devoluciones se restan el día en que se hicieron. "
                    + "No incluye las ventas anuladas ni las canceladas.",
            PermisoCodigo.REPORTE_VENTAS, true),

    VENTAS_POR_FORMA_PAGO(
            "Ventas por forma de pago",
            "Lo cobrado en el período con cada forma de pago. Una venta con pago combinado cuenta en cada forma "
                    + "de pago que usó, por la parte que le corresponde; en el total de ventas se cuenta una sola "
                    + "vez. Lo devuelto en el período se resta de la forma de pago con que se devolvió. No incluye "
                    + "las anuladas ni las canceladas.",
            PermisoCodigo.REPORTE_VENTAS, true),

    VENTAS_POR_USUARIO(
            "Ventas por usuario",
            "Ventas del período agrupadas por vendedor. Lo devuelto en el período se le resta a quien hizo "
                    + "la venta. No incluye las anuladas ni las canceladas.",
            PermisoCodigo.REPORTE_VENTAS, true),

    DEVOLUCIONES(
            "Devoluciones y cambios",
            "Productos devueltos en el período, con el motivo, quién registró la devolución y cómo se le devolvió "
                    + "el importe al cliente.",
            PermisoCodigo.REPORTE_VENTAS, true),

    PRODUCTOS_MAS_VENDIDOS(
            "Productos más vendidos",
            "Cantidad vendida de cada producto en el período, de mayor a menor. El importe es la suma de "
                    + "los renglones, antes del descuento general de cada venta. Se resta lo devuelto en el "
                    + "período. No incluye ventas anuladas "
                    + "ni canceladas.",
            PermisoCodigo.REPORTE_VENTAS, true),

    GANANCIA_POR_PRODUCTO(
            "Ganancia por producto",
            Textos.GANANCIA,
            PermisoCodigo.REPORTE_GANANCIA, true),

    GANANCIA_POR_CATEGORIA(
            "Ganancia por categoría",
            Textos.GANANCIA,
            PermisoCodigo.REPORTE_GANANCIA, true),

    LIBRO_IVA_VENTAS(
            "Libro IVA ventas",
            "Facturas y notas de crédito electrónicas autorizadas por ARCA en el período, según la fecha del "
                    + "comprobante y con los importes informados a ARCA. Las notas de crédito restan. No incluye "
                    + "tickets, remitos, comprobantes sin CAE ni los de prueba (homologación).",
            PermisoCodigo.REPORTE_LIBRO_IVA, true),

    VALORIZACION_INVENTARIO(
            "Valorización del inventario",
            "Stock actual de los productos activos que manejan stock, multiplicado por su precio de compra. "
                    + "Los productos sin stock no suman.",
            PermisoCodigo.REPORTE_INVENTARIO, false),

    STOCK_BAJO(
            "Productos con stock bajo y sin stock",
            "Productos activos que manejan stock y están en su stock mínimo, por debajo o sin stock.",
            PermisoCodigo.REPORTE_INVENTARIO, false),

    COMPRAS_POR_PROVEEDOR(
            "Compras por proveedor",
            "Compras del período agrupadas por proveedor. No incluye las anuladas ni las canceladas.",
            PermisoCodigo.REPORTE_COMPRAS, true),

    MOVIMIENTOS_CAJA(
            "Movimientos de caja",
            "Ingresos y egresos de efectivo de todas las cajas en el período (sin el saldo de apertura).",
            PermisoCodigo.REPORTE_CAJA, true),

    DEUDORES_CUENTA_CORRIENTE(
            "Deudores de cuenta corriente",
            "Clientes que deben en cuenta corriente, de la deuda más vieja a la más nueva. La antigüedad "
                    + "se cuenta desde la venta más vieja que el cliente todavía no terminó de pagar. Los "
                    + "clientes al día o con saldo a favor no aparecen.",
            PermisoCodigo.REPORTE_CUENTA_CORRIENTE, false),

    DEUDA_PROVEEDORES(
            "Deuda con proveedores",
            "Lo que falta pagar de cada compra en cuenta corriente y de cada deuda anterior: primero lo vencido y "
                    + "después lo que vence antes. Los pagos cubren primero la deuda que vence antes. Los "
                    + "proveedores al día o con saldo a favor no aparecen.",
            PermisoCodigo.REPORTE_CUENTA_PROVEEDOR, false);

    /** Aparte, porque un enum no puede usar sus propias constantes al crear los valores. */
    private static final class Textos {

        private static final String GANANCIA = "Lo cobrado menos el costo de cada producto al momento de venderlo. "
                + "El descuento general de cada venta se reparte entre sus productos. Lo devuelto en el período se "
                + "resta; su costo, sólo si el producto volvió al stock. El IVA no se separa: el "
                + "precio de venta y el de compra se comparan como están cargados, así que conviene cargar los "
                + "dos con IVA o los dos sin IVA. Lo vendido sin costo registrado se informa en su columna y no "
                + "suma ganancia. No incluye ventas anuladas ni canceladas.";

        private Textos() {
        }
    }

    private final String descripcion;

    /** Qué muestra el reporte y qué deja afuera. */
    private final String detalle;

    private final PermisoCodigo permiso;

    /** true si se filtra por rango de fechas; false si muestra la situación actual. */
    private final boolean usaFechas;

    TipoReporte(String descripcion, String detalle, PermisoCodigo permiso, boolean usaFechas) {
        this.descripcion = descripcion;
        this.detalle = detalle;
        this.permiso = permiso;
        this.usaFechas = usaFechas;
    }

    /** Reportes cuyo permiso cumple la condición, en el orden del enum. */
    public static List<TipoReporte> permitidos(Predicate<PermisoCodigo> tienePermiso) {
        return Arrays.stream(values())
                .filter(tipo -> tienePermiso.test(tipo.permiso))
                .toList();
    }

    @Override
    public String toString() {
        return descripcion;
    }
}
