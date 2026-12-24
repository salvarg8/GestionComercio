package org.gestionComercio.datosprueba;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Corre hacia atrás las fechas de lo que se creó en un bloque de la carga de
 * datos de prueba: sólo las filas con id mayor que el último id que había
 * antes del bloque, así nunca toca datos que ya estaban en la base.
 *
 * <p>Los movimientos de cuenta corriente no se pueden modificar (los protege
 * el trigger {@code tg_movimientos_cc_inmutables}, de V16): para correr su
 * fecha se apaga el trigger dentro de la misma transacción y se vuelve a
 * encender. Requiere que el usuario de la base sea el dueño de la tabla, como
 * en la base de desarrollo (la crea Flyway con ese usuario). Es una
 * herramienta de desarrollo: la aplicación nunca hace esto.
 */
final class Corrimiento {

    private static final String TABLA_CUENTA_CORRIENTE = "movimientos_cuenta_corriente";
    private static final String TRIGGER_CUENTA_CORRIENTE = "tg_movimientos_cc_inmutables";

    /** Tablas con fechas de negocio y sus columnas de fecha. */
    private static final Map<String, List<String>> FECHAS = new LinkedHashMap<>();

    static {
        FECHAS.put("cajas", List.of("fecha_apertura", "fecha_cierre"));
        FECHAS.put("movimientos_caja", List.of("fecha"));
        FECHAS.put("ventas", List.of("fecha", "fecha_anulacion"));
        FECHAS.put("compras", List.of("fecha", "fecha_anulacion"));
        FECHAS.put("movimientos_inventario", List.of("fecha"));
        FECHAS.put(TABLA_CUENTA_CORRIENTE, List.of("fecha"));
    }

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaccion;

    Corrimiento(JdbcTemplate jdbc, TransactionTemplate transaccion) {
        this.jdbc = jdbc;
        this.transaccion = transaccion;
    }

    /** El último id de cada tabla, para saber después qué se creó. */
    Map<String, Long> ultimosIds() {
        Map<String, Long> ids = new LinkedHashMap<>();
        for (String tabla : FECHAS.keySet()) {
            ids.put(tabla, jdbc.queryForObject("SELECT COALESCE(MAX(id), 0) FROM " + tabla, Long.class));
        }
        return ids;
    }

    /** Resta los días a las fechas de las filas creadas después de {@code antes}. */
    void correr(Map<String, Long> antes, int dias) {

        transaccion.executeWithoutResult(estado -> {

            for (Map.Entry<String, List<String>> tabla : FECHAS.entrySet()) {

                boolean protegida = TABLA_CUENTA_CORRIENTE.equals(tabla.getKey());
                if (protegida) {
                    jdbc.execute("ALTER TABLE " + TABLA_CUENTA_CORRIENTE + " DISABLE TRIGGER " + TRIGGER_CUENTA_CORRIENTE);
                }

                StringBuilder set = new StringBuilder();
                for (String columna : tabla.getValue()) {
                    if (!set.isEmpty()) {
                        set.append(", ");
                    }
                    set.append(columna).append(" = ").append(columna).append(" - make_interval(days => ?)");
                }

                Object[] parametros = new Object[tabla.getValue().size() + 1];
                for (int i = 0; i < tabla.getValue().size(); i++) {
                    parametros[i] = dias;
                }
                parametros[parametros.length - 1] = antes.get(tabla.getKey());

                jdbc.update("UPDATE " + tabla.getKey() + " SET " + set + " WHERE id > ?", parametros);

                if (protegida) {
                    jdbc.execute("ALTER TABLE " + TABLA_CUENTA_CORRIENTE + " ENABLE TRIGGER " + TRIGGER_CUENTA_CORRIENTE);
                }
            }
        });
    }
}
