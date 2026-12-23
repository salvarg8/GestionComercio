package org.gestionComercio.service;

import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.cuentacorriente.MovimientoCuentaCorrienteDto;
import org.gestionComercio.dto.cuentacorriente.PagoCuentaCorrienteDto;
import org.gestionComercio.dto.cuentacorriente.RecargoCuentaCorrienteDto;
import org.gestionComercio.dto.cuentacorriente.ResumenCuentaCorrienteDto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Cuenta corriente de los clientes: saldo, historial, pagos y anulación de
 * pagos.
 *
 * <p>Cada cliente tiene un libro de movimientos; el saldo es la suma de sus
 * importes (positivo: el cliente debe; negativo: tiene saldo a favor). Los
 * pagos se hacen contra el saldo total y se imputan a las deudas de la más
 * vieja a la más nueva: una venta en cuenta corriente pasa a PAGADA cuando
 * queda cubierta por completo, y vuelve a PENDIENTE si se anula un pago y ya
 * no lo está. Lo que sobra queda como saldo a favor para las próximas deudas.
 *
 * <p>Las operaciones de un mismo cliente se hacen de a una (se bloquea el
 * cliente), y cada una se confirma o se descarta entera: pago, caja y estado
 * de las ventas juntos.
 */
public interface CuentaCorrienteService {

    /**
     * Saldo del cliente: positivo si debe, negativo si tiene saldo a favor,
     * cero si no tiene movimientos. Requiere CUENTA_CORRIENTE_VER.
     *
     * @throws org.gestionComercio.exception.EntityNotFoundException si el cliente no existe
     */
    BigDecimal saldo(Long clienteId);

    /**
     * Movimientos del cliente, del más antiguo al más reciente, cada uno con
     * el saldo que dejó, si fue anulado y, si es de una venta, el estado de
     * la venta. Requiere CUENTA_CORRIENTE_VER.
     *
     * @throws org.gestionComercio.exception.EntityNotFoundException si el cliente no existe
     */
    List<MovimientoCuentaCorrienteDto> historial(Long clienteId);

    /**
     * Saldo de cada cliente que tiene movimientos, por ID de cliente (los que
     * no aparecen tienen saldo cero). Requiere CUENTA_CORRIENTE_VER.
     */
    Map<Long, BigDecimal> saldos();

    /**
     * Todos los clientes, activos y dados de baja (uno dado de baja puede
     * seguir debiendo), ordenados por apellido y nombre, para elegir de quién
     * ver la cuenta. Requiere CUENTA_CORRIENTE_VER.
     */
    List<ClienteDto> listarClientes();

    /**
     * Comprobante de un pago, para entregarle al cliente: importe, forma de
     * pago, saldo antes y después del pago, y la marca de ANULADO si se anuló.
     * Sale en el formato de los tickets de la configuración del sistema
     * (rollo térmico o A4). No es un comprobante fiscal.
     * Requiere CUENTA_CORRIENTE_VER o CUENTA_CORRIENTE_REGISTRAR_PAGO.
     *
     * @return el PDF
     * @throws org.gestionComercio.exception.BusinessException si el movimiento no es un pago
     * @throws org.gestionComercio.exception.EntityNotFoundException si el movimiento no existe
     *         o no hay datos de la empresa cargados
     */
    byte[] generarComprobantePago(Long pagoId);

    /**
     * Resumen de la cuenta del cliente en un período: saldo al empezar, los
     * movimientos del período con el saldo que dejó cada uno, y saldo al
     * terminar (si el período llega a hoy, es el saldo actual de la cuenta).
     * Requiere CUENTA_CORRIENTE_VER.
     *
     * @param desde primer día; null = desde el primer movimiento
     * @param hasta último día, incluido; null = hoy
     * @throws org.gestionComercio.exception.BusinessException si desde es posterior a hasta
     * @throws org.gestionComercio.exception.EntityNotFoundException si el cliente no existe
     */
    ResumenCuentaCorrienteDto resumen(Long clienteId, LocalDate desde, LocalDate hasta);

    /**
     * El {@link #resumen(Long, LocalDate, LocalDate) resumen de cuenta} en PDF
     * (A4), para entregarle al cliente. No es un comprobante fiscal.
     * Requiere CUENTA_CORRIENTE_VER.
     *
     * @throws org.gestionComercio.exception.EntityNotFoundException si no hay datos de la empresa cargados
     */
    byte[] generarResumenPdf(Long clienteId, LocalDate desde, LocalDate hasta);

    /**
     * Cuánto sería un recargo de {@code porcentaje} sobre lo que el cliente
     * debe hoy, sin registrar nada. Requiere CUENTA_CORRIENTE_RECARGO.
     *
     * @throws org.gestionComercio.exception.BusinessException si el porcentaje no es válido
     *         (mayor que cero, hasta 100, con hasta 2 decimales) o el cliente no debe nada
     */
    RecargoCuentaCorrienteDto previsualizarRecargo(Long clienteId, BigDecimal porcentaje);

    /**
     * Actualiza la deuda del cliente con un recargo de {@code porcentaje} sobre
     * lo que debe hoy (calculado con el cliente bloqueado, así coincide con el
     * libro). Queda como un movimiento RECARGO que suma deuda, a nombre del
     * usuario de la sesión; no mueve la caja ni emite comprobante fiscal. No
     * se puede anular. Requiere CUENTA_CORRIENTE_RECARGO.
     *
     * @param observacion opcional (ej.: "Actualización de diciembre")
     * @return el movimiento del recargo
     * @throws org.gestionComercio.exception.BusinessException si el porcentaje no es válido o el
     *         cliente no debe nada
     */
    MovimientoCuentaCorrienteDto aplicarRecargo(Long clienteId, BigDecimal porcentaje, String observacion);

    /**
     * Registra un pago del usuario de la sesión, que descuenta deuda o deja
     * saldo a favor. Requiere CUENTA_CORRIENTE_REGISTRAR_PAGO.
     *
     * <p>Se acepta cualquier forma de pago menos cuenta corriente; Mercado Pago
     * se registra a mano (sin cobro con QR). Sólo el efectivo mueve caja: un
     * ingreso (tipo COBRO) en la caja abierta del usuario. Sin caja abierta,
     * el pago en efectivo se rechaza si la configuración exige caja; si no la
     * exige, se registra sin ingreso en caja, igual que una venta.
     *
     * @return el pago registrado
     * @throws org.gestionComercio.exception.BusinessException si faltan datos, el importe no es
     *         mayor que cero o tiene más de dos decimales, la forma de pago es cuenta corriente, o
     *         es en efectivo sin caja abierta y la configuración la exige
     * @throws org.gestionComercio.exception.EntityNotFoundException si el cliente no existe
     */
    MovimientoCuentaCorrienteDto registrarPago(PagoCuentaCorrienteDto pago);

    /**
     * Anula un pago con un movimiento opuesto (el pago no se borra), que
     * vuelve a sumar la deuda. Requiere CUENTA_CORRIENTE_ANULAR_PAGO.
     *
     * <p>Si el pago ingresó efectivo a una caja, se devuelve con un egreso
     * (tipo ANULACION_COBRO): de esa caja si sigue abierta, si no de la caja
     * abierta del usuario de la sesión. Las ventas que el pago cubría y ya no
     * quedan cubiertas vuelven a PENDIENTE.
     *
     * @param motivo obligatorio, hasta 255 caracteres
     * @return el movimiento de anulación
     * @throws org.gestionComercio.exception.BusinessException si falta el motivo, el movimiento
     *         no es un pago o ya está anulado, o hay que devolver efectivo y no hay caja abierta
     *         donde hacerlo o su efectivo no alcanza
     * @throws org.gestionComercio.exception.EntityNotFoundException si el movimiento no existe
     */
    MovimientoCuentaCorrienteDto anularPago(Long movimientoId, String motivo);

}
