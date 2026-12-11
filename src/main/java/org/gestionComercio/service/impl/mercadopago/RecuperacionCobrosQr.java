package org.gestionComercio.service.impl.mercadopago;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.mercadopago.MercadoPagoProperties;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.CobroQrService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Recupera los cobros con QR que quedaron sin resolver (se cortó la luz o
 * internet, se cerró la aplicación, falló el registro de la venta o el
 * cliente pagó después de cancelar): al iniciar sesión y después cada
 * {@code mercadopago.intervalo-recuperacion} vuelve a consultarlos en
 * Mercado Pago ({@link CobroQrService#actualizarPendientes}) y avisa cuántos
 * hay pagados sin venta.
 *
 * <p>Consulta los cobros de todas las PC, salvo los que esta PC ya sigue
 * (la ventana "Esperando pago"). Corre en un hilo propio: los avisos no
 * llegan en el de JavaFX.
 */
@Slf4j
@Component
public class RecuperacionCobrosQr {

    /**
     * Un cobro acreditado hace menos que esto probablemente lo está
     * registrando su punto de venta: todavía no se avisa como pagado sin venta.
     */
    static final Duration MARGEN_REGISTRO = Duration.ofMinutes(1);

    private static final List<PermisoCodigo> PERMISOS = List.of(PermisoCodigo.VENTA_CREAR,
            PermisoCodigo.COBRO_QR_RESOLVER);

    private final CobroQrService cobros;
    private final SeguimientoCobroQr seguimiento;
    private final ConfiguracionMercadoPagoVigente mercadoPago;
    private final SesionUsuario sesionUsuario;
    private final Duration intervalo;
    private final ScheduledExecutorService executor;

    private ScheduledFuture<?> tarea;
    private volatile Consumer<Resumen> alActualizar = resumen -> { };
    private volatile Resumen ultimo = Resumen.VACIO;

    @Autowired
    public RecuperacionCobrosQr(CobroQrService cobros, SeguimientoCobroQr seguimiento,
                                ConfiguracionMercadoPagoVigente mercadoPago, SesionUsuario sesionUsuario,
                                MercadoPagoProperties properties) {
        this(cobros, seguimiento, mercadoPago, sesionUsuario, properties.intervaloRecuperacion());
    }

    /** Para los tests, con un intervalo cualquiera. */
    RecuperacionCobrosQr(CobroQrService cobros, SeguimientoCobroQr seguimiento,
                         ConfiguracionMercadoPagoVigente mercadoPago, SesionUsuario sesionUsuario,
                         Duration intervalo) {
        this.cobros = cobros;
        this.seguimiento = seguimiento;
        this.mercadoPago = mercadoPago;
        this.sesionUsuario = sesionUsuario;
        this.intervalo = intervalo;
        this.executor = Executors.newSingleThreadScheduledExecutor(t -> {
            Thread hilo = new Thread(t, "recuperacion-cobros-qr");
            hilo.setDaemon(true);
            return hilo;
        });
    }

    /**
     * Empieza la recuperación de la sesión: la primera consulta es enseguida.
     * Si ya estaba en marcha (otra sesión), la reinicia con el nuevo aviso.
     *
     * @param alActualizar recibe el resumen después de cada consulta (en un hilo propio)
     */
    public synchronized void iniciar(Consumer<Resumen> alActualizar) {

        detener();

        this.alActualizar = alActualizar == null ? resumen -> { } : alActualizar;
        this.ultimo = Resumen.VACIO;
        tarea = executor.scheduleWithFixedDelay(this::recuperar, 0, intervalo.toMillis(), TimeUnit.MILLISECONDS);
    }

    /** Deja de consultar (al cerrar la sesión). */
    public synchronized void detener() {

        if (tarea != null) {
            tarea.cancel(false);
            tarea = null;
        }

        alActualizar = resumen -> { };
    }

    /**
     * Consulta ya, fuera de turno: después de resolver un cobro, para que el
     * aviso no espere al próximo intervalo. Sin recuperación en marcha no hace nada.
     */
    public synchronized void refrescar() {
        if (tarea != null) {
            executor.execute(this::recuperar);
        }
    }

    /** El último resumen conocido (vacío hasta la primera consulta). */
    public Resumen ultimo() {
        return ultimo;
    }

    @PreDestroy
    public void cerrar() {
        executor.shutdownNow();
    }

    /** Una vuelta: consulta los pendientes y avisa. Ningún error corta la recuperación. */
    void recuperar() {

        Consumer<Resumen> aviso = alActualizar;
        Resumen resumen;

        try {
            if (!sesionUsuario.estaAutenticado() || !sesionUsuario.tieneAlgunPermiso(PERMISOS)
                    || !mercadoPago.moduloHabilitado()) {
                resumen = Resumen.VACIO;
            } else {
                Set<Long> siguiendo = seguimiento.cobrosEnSeguimiento();
                List<CobroQrDto> sinResolver = cobros.actualizarPendientes(siguiendo);
                resumen = Resumen.de(sinResolver, seguimiento.cobrosEnSeguimiento(), LocalDateTime.now());
            }
        } catch (RuntimeException e) {
            log.warn("No se pudieron recuperar los cobros con QR pendientes: {}", e.getMessage());
            return;
        }

        ultimo = resumen;

        try {
            aviso.accept(resumen);
        } catch (RuntimeException e) {
            log.error("Error al avisar los cobros con QR sin resolver", e);
        }
    }

    /**
     * Cobros sin resolver que conviene avisar.
     *
     * @param pagadosSinVenta acreditados sin venta (sin contar los que se acaban de acreditar o
     *                        sigue esta PC: los está registrando el punto de venta)
     * @param sinConfirmar    los que vencieron (más el margen del seguimiento) sin que Mercado
     *                        Pago confirme si se pagaron: esperando el pago o sin saber si se
     *                        crearon. Los que todavía están en plazo (alguien está cobrando) y
     *                        los reembolsos en proceso no se avisan.
     * @param importePagado   suma de los pagados sin venta
     * @param reembolsosPendientes acreditados con la venta anulada: el reembolso falló o no
     *                        se llegó a pedir y el dinero sigue sin devolver
     */
    public record Resumen(int pagadosSinVenta, int sinConfirmar, BigDecimal importePagado,
                          int reembolsosPendientes) {

        public static final Resumen VACIO = new Resumen(0, 0, BigDecimal.ZERO, 0);

        public Resumen(int pagadosSinVenta, int sinConfirmar, BigDecimal importePagado) {
            this(pagadosSinVenta, sinConfirmar, importePagado, 0);
        }

        static Resumen de(List<CobroQrDto> sinResolver, Set<Long> siguiendo, LocalDateTime ahora) {

            int pagados = 0;
            int otros = 0;
            int reembolsos = 0;
            BigDecimal importe = BigDecimal.ZERO;

            for (CobroQrDto cobro : sinResolver) {

                if (siguiendo.contains(cobro.getId())) {
                    continue;
                }

                if (cobro.getEstado() == EstadoCobroQr.ACREDITADO && cobro.isVentaAnulada()) {
                    reembolsos++;
                } else if (cobro.getEstado() == EstadoCobroQr.ACREDITADO && cobro.getVentaId() == null) {
                    if (cobro.getFechaAcreditacion() == null
                            || cobro.getFechaAcreditacion().plus(MARGEN_REGISTRO).isBefore(ahora)) {
                        pagados++;
                        importe = importe.add(cobro.getImporte());
                    }
                } else if (cobro.getEstado() != EstadoCobroQr.REEMBOLSO_EN_PROCESO
                        && cobro.getVencimiento() != null
                        && cobro.getVencimiento().plus(SeguimientoCobroQr.MARGEN_VENCIMIENTO).isBefore(ahora)) {
                    otros++;
                }
            }

            return new Resumen(pagados, otros, importe, reembolsos);
        }

        /** @return true si hay algo que avisar. */
        public boolean hayAvisos() {
            return pagadosSinVenta > 0 || sinConfirmar > 0 || reembolsosPendientes > 0;
        }
    }

}
