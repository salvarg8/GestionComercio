package org.gestionComercio.service.impl.mercadopago;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.mercadopago.MercadoPagoProperties;
import org.gestionComercio.service.CobroQrService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Confirma el pago de un cobro con QR consultando a Mercado Pago cada pocos
 * segundos ({@code mercadopago.intervalo-consulta}). La aplicación es de
 * escritorio y no tiene una dirección pública para recibir webhooks.
 *
 * <p>Cada consulta es {@link CobroQrService#actualizar(Long)}: si todavía no
 * se sabe si la order se creó, la vuelve a enviar con la misma clave de
 * idempotencia. Los errores de Mercado Pago (sin conexión, credenciales) no
 * cortan el seguimiento: quedan en el mensaje del cobro y se vuelve a
 * consultar.
 *
 * <p>El seguimiento termina cuando el cobro deja de estar pendiente, cuando se
 * lo detiene, cuando falla por otro motivo (por ejemplo, falta de permiso) o
 * cuando pasa el vencimiento más un margen sin que Mercado Pago lo confirme;
 * en ese caso el cobro queda pendiente y se puede volver a consultar después.
 *
 * <p>Los avisos llegan en un hilo propio, no en el de JavaFX.
 */
@Slf4j
@Component
public class SeguimientoCobroQr {

    /** Tiempo que se sigue consultando después del vencimiento, hasta que Mercado Pago lo informe. */
    public static final Duration MARGEN_VENCIMIENTO = Duration.ofMinutes(2);

    private final CobroQrService cobros;
    private final Duration intervalo;
    private final ScheduledExecutorService executor;

    /** Seguimientos activos en esta PC. */
    private final Set<Seguimiento> activos = ConcurrentHashMap.newKeySet();

    @Autowired
    public SeguimientoCobroQr(CobroQrService cobros, MercadoPagoProperties properties) {
        this(cobros, properties.intervaloConsulta());
    }

    /** Para los tests, con un intervalo cualquiera. */
    SeguimientoCobroQr(CobroQrService cobros, Duration intervalo) {
        this.cobros = cobros;
        this.intervalo = intervalo;
        this.executor = Executors.newScheduledThreadPool(1, tarea -> {
            Thread hilo = new Thread(tarea, "seguimiento-cobro-qr");
            hilo.setDaemon(true);
            return hilo;
        });
    }

    /**
     * Empieza a consultar el cobro cada {@code intervalo}. La primera consulta
     * es después del primer intervalo: el cobro se acaba de iniciar.
     *
     * @param cobroId      cobro a seguir
     * @param alActualizar recibe el cobro después de cada consulta
     * @param alTerminar   recibe el último estado conocido cuando termina el seguimiento
     *                     (no se llama si se lo detiene ni si falla)
     * @param alFallar     recibe el error si una consulta falla por algo que no es de Mercado Pago
     * @return el seguimiento, para detenerlo
     */
    public Seguimiento seguir(Long cobroId,
                              Consumer<CobroQrDto> alActualizar,
                              Consumer<CobroQrDto> alTerminar,
                              Consumer<RuntimeException> alFallar) {

        if (cobroId == null) {
            throw new IllegalArgumentException("Debe indicar el cobro.");
        }

        Seguimiento seguimiento = new Seguimiento(cobroId, nulo(alActualizar), nulo(alTerminar), nulo(alFallar));
        activos.add(seguimiento);
        seguimiento.tarea = executor.scheduleWithFixedDelay(seguimiento::consultar,
                intervalo.toMillis(), intervalo.toMillis(), TimeUnit.MILLISECONDS);
        return seguimiento;
    }

    /**
     * Cobros que esta PC está siguiendo ahora (por ejemplo, la ventana
     * "Esperando pago"): la recuperación no los consulta, para no duplicar
     * las consultas ni pisarse al guardar.
     */
    public Set<Long> cobrosEnSeguimiento() {
        return activos.stream().map(Seguimiento::getCobroId).collect(Collectors.toUnmodifiableSet());
    }

    @PreDestroy
    public void cerrar() {
        executor.shutdownNow();
    }

    private static <T> Consumer<T> nulo(Consumer<T> consumer) {
        return consumer == null ? x -> { } : consumer;
    }

    /** Un seguimiento en curso. */
    public final class Seguimiento {

        private final Long cobroId;
        private final Consumer<CobroQrDto> alActualizar;
        private final Consumer<CobroQrDto> alTerminar;
        private final Consumer<RuntimeException> alFallar;
        private final AtomicBoolean activo = new AtomicBoolean(true);
        private volatile ScheduledFuture<?> tarea;

        private Seguimiento(Long cobroId, Consumer<CobroQrDto> alActualizar, Consumer<CobroQrDto> alTerminar,
                            Consumer<RuntimeException> alFallar) {
            this.cobroId = cobroId;
            this.alActualizar = alActualizar;
            this.alTerminar = alTerminar;
            this.alFallar = alFallar;
        }

        public Long getCobroId() {
            return cobroId;
        }

        /** @return true mientras se sigue consultando. */
        public boolean activo() {
            return activo.get();
        }

        /** Deja de consultar. No cambia el cobro: para cancelarlo, {@link CobroQrService#cancelar(Long)}. */
        public void detener() {
            if (activo.compareAndSet(true, false)) {
                activos.remove(this);
                if (tarea != null) {
                    tarea.cancel(false);
                }
            }
        }

        private void consultar() {

            if (!activo.get()) {
                return;
            }

            CobroQrDto cobro;

            try {
                cobro = cobros.actualizar(cobroId);
            } catch (RuntimeException e) {
                log.warn("Se detiene el seguimiento del cobro con QR {}: {}", cobroId, e.getMessage());
                detener();
                avisar(alFallar, e);
                return;
            }

            if (!activo.get()) {
                return;
            }

            avisar(alActualizar, cobro);

            boolean pendiente = cobro.getEstado() != null && cobro.getEstado().pendiente();
            boolean vencido = cobro.getVencimiento() != null
                    && LocalDateTime.now().isAfter(cobro.getVencimiento().plus(MARGEN_VENCIMIENTO));

            if (!pendiente || vencido) {
                if (pendiente) {
                    log.warn("El cobro con QR {} venció y Mercado Pago no confirmó su estado ({}).",
                            cobro.getReferencia(), cobro.getEstado());
                }
                if (activo.compareAndSet(true, false)) {
                    activos.remove(this);
                    if (tarea != null) {
                        tarea.cancel(false);
                    }
                    avisar(alTerminar, cobro);
                }
            }
        }

        private <T> void avisar(Consumer<T> consumer, T valor) {
            try {
                consumer.accept(valor);
            } catch (RuntimeException e) {
                log.error("Error al avisar el estado del cobro con QR {}", cobroId, e);
            }
        }
    }

}
