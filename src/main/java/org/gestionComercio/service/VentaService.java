package org.gestionComercio.service;

import org.gestionComercio.dto.caja.EstadoEfectivoCaja;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.producto.ProductoDto;
import org.gestionComercio.dto.venta.AutorizacionCredito;
import org.gestionComercio.dto.venta.DetalleVentaDto;
import org.gestionComercio.dto.venta.EtiquetaBalanzaDto;
import org.gestionComercio.dto.venta.ResumenVentas;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.dto.venta.VentasPorCaja;
import org.gestionComercio.enums.EstadoVenta;
import org.gestionComercio.precio.PreciosLista;
import org.gestionComercio.promocion.ReglaPromocion;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Registro y consulta de ventas.
 *
 * <p>Registrar una venta guarda, en una sola transacción, la venta con sus
 * renglones, la salida de stock de cada producto y, si se cobra en efectivo,
 * el ingreso en la caja abierta del vendedor. Si cualquiera de las tres
 * partes falla no se guarda nada.
 */
public interface VentaService {

    /**
     * Registra una venta del usuario de la sesión en su caja abierta. Si no
     * tiene y la configuración no exige caja abierta, la venta queda sin caja.
     * Requiere VENTA_CREAR.
     *
     * <p>De cada renglón se usan sólo el producto y la cantidad: el precio
     * unitario es el precio de venta actual del producto y queda guardado en
     * el renglón. Subtotal = suma de renglones; total = subtotal − descuento,
     * redondeado hacia abajo según la configuración (la diferencia se suma al
     * descuento). Sin cliente, la venta es a consumidor final.
     *
     * <p>Una venta en cuenta corriente exige cliente y no mueve caja: suma su
     * total a la cuenta corriente del cliente y queda PENDIENTE, o PAGADA si el
     * saldo a favor del cliente la cubre (o si su total es cero). El resto
     * queda PAGADA. Sólo las ventas en efectivo con caja generan un movimiento
     * de caja (tipo VENTA). La factura se emite igual con cualquier forma de
     * pago: en cuenta corriente también se pide el CAE al vender.
     *
     * @return la venta guardada, con sus renglones
     * @throws org.gestionComercio.exception.BusinessException si el usuario no tiene caja abierta
     *         y la configuración la exige
     * @throws org.gestionComercio.exception.ValidationException si los datos no son válidos
     * @throws org.gestionComercio.exception.BusinessException si algún producto no tiene stock
     *         suficiente (se informan todos los faltantes juntos)
     * @throws org.gestionComercio.exception.LimiteCreditoExcedidoException si es en cuenta corriente
     *         y supera el límite de crédito del cliente (ver {@link #registrar(VentaDto, AutorizacionCredito)})
     */
    VentaDto registrar(VentaDto venta);

    /**
     * Como {@link #registrar(VentaDto)}, con la autorización para superar el
     * límite de crédito del cliente si hace falta.
     *
     * <p>Una venta en cuenta corriente se controla con el cliente bloqueado (dos
     * ventas simultáneas no pasan juntas el límite): si su saldo más el total de
     * la venta supera su límite de crédito, hace falta la autorización de un
     * usuario con CUENTA_CORRIENTE_AUTORIZAR_LIMITE, que queda guardado en la
     * venta. Un cliente sin límite compra sin tope; con límite cero, cualquier
     * venta en cuenta corriente necesita autorización. La autorización se
     * ignora si no hace falta.
     *
     * @param autorizacion null si no se autoriza superar el límite
     * @throws org.gestionComercio.exception.LimiteCreditoExcedidoException si supera el límite
     *         y no hay autorización
     * @throws org.gestionComercio.exception.AuthorizationException si quien autoriza no tiene el permiso
     * @throws org.gestionComercio.exception.AuthenticationException si las credenciales del encargado
     *         no son válidas
     */
    VentaDto registrar(VentaDto venta, AutorizacionCredito autorizacion);

    /**
     * Registra la venta de un cobro con QR de Mercado Pago ya acreditado.
     * Requiere VENTA_CREAR o COBRO_QR_RESOLVER.
     *
     * <p>La venta es la que se cobró: los renglones con su precio, el
     * descuento y el total guardados en el cobro (aunque los precios hayan
     * cambiado durante la espera), con el cliente, el comprobante y el
     * vendedor del cobro. Queda PAGADA con forma de pago Mercado Pago,
     * descuenta el stock y, si es factura, la deja lista para pedir el CAE.
     * No genera movimiento de caja: el dinero no es efectivo.
     *
     * <p>Va a la caja del cobro; si ya se cerró, a la caja abierta de quien
     * la registra (o sin caja, si la configuración no la exige). Si falta
     * stock no se registra: se corrige el stock (la mercadería ya se entregó)
     * o se reembolsa el cobro.
     *
     * <p>Un cobro genera una sola venta: si dos intentos la registran a la vez,
     * el segundo falla y no guarda nada. Tampoco se registra mientras se
     * reembolsa.
     *
     * @return la venta guardada, con sus renglones
     * @throws org.gestionComercio.exception.BusinessException si el cobro no está acreditado, ya
     *         tiene venta, su caja se cerró y quien la registra no tiene caja abierta (si se
     *         exige), o algún producto no tiene stock suficiente
     */
    VentaDto registrarCobroQr(Long cobroId);

    /**
     * Anula una venta pagada o pendiente. Requiere VENTA_ANULAR.
     *
     * <p>En una sola transacción: devuelve al stock lo que la venta descontó
     * (revirtiendo sus movimientos de inventario), y si se cobró en efectivo
     * registra un egreso de caja (tipo ANULACION_VENTA) por el total. El
     * egreso va a la caja de la venta si sigue abierta; si ya se cerró, a la
     * caja abierta del usuario de la sesión. Una venta registrada sin caja no
     * registra egreso (su efectivo no entró a ninguna). La venta queda ANULADA con la
     * fecha, el usuario y el motivo, y sigue apareciendo en el listado.
     *
     * <p>Si es en cuenta corriente, descuenta su total de la cuenta del cliente
     * (movimiento de anulación de venta) y vuelve a imputar los pagos: lo que
     * ya se había pagado de la venta cubre las deudas siguientes o queda como
     * saldo a favor del cliente. No se devuelve dinero.
     *
     * <p>Si se cobró con QR, como último paso deja pedido el reembolso total del
     * cobro (reembolso en proceso, con su clave de idempotencia), sin llamar a
     * Mercado Pago: si algo de la anulación falla (por ejemplo, la factura se
     * envió a ARCA y no se sabe si se autorizó), no se pide nada. El pedido se
     * envía después con {@link CobroQrService#reembolsar}; mientras tanto, y si
     * Mercado Pago lo rechaza, el cobro sigue sin resolver. Las ventas cobradas
     * con Mercado Pago sin verificar (manual) se anulan sin reembolso: el dinero
     * se devuelve por fuera del sistema.
     *
     * @param motivo obligatorio, hasta 255 caracteres
     * @return la venta anulada, con sus renglones y, si se cobró con QR, su cobro
     * @throws org.gestionComercio.exception.BusinessException si falta el motivo,
     *         la venta ya está anulada, o es en efectivo y no hay caja abierta donde
     *         registrar el egreso o el efectivo de esa caja no alcanza
     */
    VentaDto anular(Long ventaId, String motivo);

    /** Una venta con sus renglones y, si se cobró con QR, su cobro (con el estado del reembolso). Requiere VENTA_VER. */
    VentaDto obtener(Long id);

    /**
     * Ventas de todos los usuarios, de la más reciente a la más antigua, sin
     * sus renglones. Requiere VENTA_VER.
     *
     * @param desde  fecha mínima (incluida); null para no limitar
     * @param hasta  fecha máxima (incluida); null para no limitar
     * @param estado estado de la venta; null para todos
     * @throws org.gestionComercio.exception.BusinessException si desde es posterior a hasta
     */
    List<VentaDto> listar(LocalDate desde, LocalDate hasta, EstadoVenta estado);

    /**
     * Lo vendido hoy en cada caja, de todos los usuarios, sin contar las
     * ventas anuladas ni las canceladas. Aparecen todas las cajas abiertas
     * (con cero si hoy no vendieron) y las ya cerradas que vendieron hoy,
     * ordenadas por apertura; al final, lo vendido sin caja por cada vendedor
     * (con la caja en null). Requiere VENTA_VER.
     */
    List<VentasPorCaja> ventasDelDiaPorCaja();

    /**
     * Cantidad e importe de lo vendido hoy en las cajas del usuario de la
     * sesión (y sin caja), sin contar las ventas anuladas ni las canceladas. Requiere
     * VENTA_CREAR: es lo que un vendedor puede ver de sus propias ventas.
     */
    ResumenVentas ventasDelDiaPropias();

    // ------------------------------------------------------------------
    // Consultas del punto de venta
    //
    // Requieren VENTA_CREAR y no los permisos de productos, clientes o caja:
    // un vendedor tiene que poder buscar lo que vende sin administrarlo.
    // ------------------------------------------------------------------

    /** @return true si el usuario de la sesión tiene una caja abierta donde registrar ventas. */
    boolean tieneCajaAbierta();

    /**
     * Situación del efectivo de la caja abierta del usuario de la sesión frente
     * al monto máximo de la empresa (aviso de retiro y bloqueo de ventas).
     *
     * @return vacío si no tiene caja abierta o la empresa no configuró un monto máximo
     */
    Optional<EstadoEfectivoCaja> estadoEfectivoCaja();

    /**
     * Productos activos por nombre, código interno o código de barras (texto
     * vacío = todos), con su precio de venta y stock actuales.
     */
    List<ProductoDto> buscarProductos(String texto);

    /**
     * Sugerencias mientras se escribe en el buscador del punto de venta: los
     * primeros {@code maximo} productos activos que coinciden con el texto,
     * primero los que empiezan con él.
     *
     * @return vacío si el texto está en blanco
     */
    List<ProductoDto> sugerirProductos(String texto, int maximo);

    /**
     * Producto activo cuyo código de barras o código interno es exactamente el
     * indicado (el código interno sin distinguir mayúsculas). Pensado para el
     * lector de código de barras.
     */
    Optional<ProductoDto> buscarProductoPorCodigo(String codigo);

    /**
     * Interpreta un código impreso por la balanza, según el formato de la
     * configuración.
     *
     * @return vacío si no es una etiqueta de balanza (o no se usan)
     * @throws org.gestionComercio.exception.BusinessException si es una etiqueta pero está mal leída, su código
     *         no es de ningún producto activo o su valor no sirve para ese producto
     */
    Optional<EtiquetaBalanzaDto> leerEtiquetaBalanza(String codigo);

    /** Clientes activos, ordenados por apellido y nombre. */
    List<ClienteDto> listarClientes();

    /** Las promociones que valen hoy, para mostrarlas mientras se carga la venta. */
    List<ReglaPromocion> promocionesVigentes();

    /**
     * Los precios que le corresponden al cliente: los de su lista o, si no
     * tiene (o con null, consumidor final), el precio de venta. Requiere VENTA_CREAR.
     */
    PreciosLista preciosDelCliente(Long clienteId);

    /**
     * Los precios para vender un presupuesto: los que se ofrecieron en él, si no
     * venció, y los del cliente para lo demás. Requiere VENTA_CREAR.
     *
     * @param clienteId null para consumidor final
     */
    PreciosLista preciosDelPresupuesto(Long clienteId, Long presupuestoId);

    /**
     * Controla el stock actual de los renglones sin registrar nada (los
     * renglones del mismo producto se suman). Los productos que no manejan
     * stock o permiten stock negativo nunca faltan.
     *
     * @return un mensaje por producto sin stock suficiente; vacío si alcanza para todos
     */
    List<String> verificarStock(List<DetalleVentaDto> detalles);

}
