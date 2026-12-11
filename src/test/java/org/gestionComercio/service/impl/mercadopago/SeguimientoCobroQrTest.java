package org.gestionComercio.service.impl.mercadopago;

import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.exception.AuthorizationException;
import org.gestionComercio.service.CobroQrService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/** Consulta periódica del cobro hasta que Mercado Pago confirma el resultado. */
class SeguimientoCobroQrTest {

    private static final Duration INTERVALO = Duration.ofMillis(30);

    private final AtomicInteger consultas = new AtomicInteger();
    private final ConcurrentLinkedQueue<Supplier<CobroQrDto>> respuestas = new ConcurrentLinkedQueue<>();
    private volatile Supplier<CobroQrDto> porDefecto = () -> cobro(EstadoCobroQr.ESPERANDO_PAGO, 10);

    private final CobroQrService cobros = new CobroQrService() {
        @Override
        public CobroQrDto actualizar(Long cobroId) {
            consultas.incrementAndGet();
            Supplier<CobroQrDto> respuesta = respuestas.poll();
            return (respuesta == null ? porDefecto : respuesta).get();
        }

        @Override
        public boolean disponible() {
            return true;
        }

        @Override
        public CobroQrDto iniciar(VentaDto venta) {
            throw new UnsupportedOperationException();
        }

        @Override
        public CobroQrDto cancelar(Long cobroId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public CobroQrDto obtener(Long cobroId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void vincularVenta(Long cobroId, Long ventaId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<CobroQrDto> listarSinResolver() {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<CobroQrDto> actualizarPendientes(Collection<Long> excluidos) {
            throw new UnsupportedOperationException();
        }

        @Override
        public CobroQrDto reembolsar(Long cobroId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public CobroQrDto descartar(Long cobroId) {
            throw new UnsupportedOperationException();
        }
    };

    private final SeguimientoCobroQr seguimiento = new SeguimientoCobroQr(cobros, INTERVALO);

    @AfterEach
    void tearDown() {
        seguimiento.cerrar();
    }

    private static CobroQrDto cobro(EstadoCobroQr estado, long minutosParaVencer) {
        return CobroQrDto.builder()
                .id(1L)
                .referencia("GC-1")
                .estado(estado)
                .vencimiento(LocalDateTime.now().plusMinutes(minutosParaVencer))
                .build();
    }

    @Test
    @DisplayName("consulta hasta que el pago se acredita, avisa cada estado y termina")
    void hastaAcreditar() throws InterruptedException {

        respuestas.add(() -> cobro(EstadoCobroQr.ESPERANDO_PAGO, 10));
        respuestas.add(() -> cobro(EstadoCobroQr.ESPERANDO_PAGO, 10));
        respuestas.add(() -> cobro(EstadoCobroQr.ACREDITADO, 10));

        List<EstadoCobroQr> avisados = new CopyOnWriteArrayList<>();
        AtomicReference<CobroQrDto> ultimo = new AtomicReference<>();
        CountDownLatch termino = new CountDownLatch(1);

        SeguimientoCobroQr.Seguimiento s = seguimiento.seguir(1L, c -> avisados.add(c.getEstado()),
                c -> {
                    ultimo.set(c);
                    termino.countDown();
                }, e -> { });

        assertThat(termino.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(avisados).containsExactly(EstadoCobroQr.ESPERANDO_PAGO, EstadoCobroQr.ESPERANDO_PAGO,
                EstadoCobroQr.ACREDITADO);
        assertThat(ultimo.get().getEstado()).isEqualTo(EstadoCobroQr.ACREDITADO);
        assertThat(s.activo()).isFalse();

        Thread.sleep(INTERVALO.toMillis() * 5);
        assertThat(consultas).hasValue(3);
    }

    @Test
    @DisplayName("informa los cobros que sigue esta PC hasta que termina o se detiene el seguimiento")
    void cobrosEnSeguimiento() throws InterruptedException {

        porDefecto = () -> cobro(EstadoCobroQr.ACREDITADO, 10);
        CountDownLatch termino = new CountDownLatch(1);
        seguimiento.seguir(1L, c -> { }, c -> termino.countDown(), e -> { });

        assertThat(termino.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(seguimiento.cobrosEnSeguimiento()).isEmpty();

        porDefecto = () -> cobro(EstadoCobroQr.ESPERANDO_PAGO, 10);
        SeguimientoCobroQr.Seguimiento esperando = seguimiento.seguir(7L, c -> { }, c -> { }, e -> { });

        assertThat(seguimiento.cobrosEnSeguimiento()).containsExactly(7L);

        esperando.detener();
        assertThat(seguimiento.cobrosEnSeguimiento()).isEmpty();
    }

    @Test
    @DisplayName("termina también si el cobro vence, se cancela o lo rechaza Mercado Pago")
    void estadosFinales() throws InterruptedException {

        for (EstadoCobroQr estado : List.of(EstadoCobroQr.VENCIDO, EstadoCobroQr.CANCELADO, EstadoCobroQr.ERROR,
                EstadoCobroQr.RECHAZADO)) {

            porDefecto = () -> cobro(estado, 10);
            CountDownLatch termino = new CountDownLatch(1);
            AtomicReference<EstadoCobroQr> final_ = new AtomicReference<>();

            seguimiento.seguir(1L, c -> { }, c -> {
                final_.set(c.getEstado());
                termino.countDown();
            }, e -> { });

            assertThat(termino.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(final_.get()).isEqualTo(estado);
        }
    }

    @Test
    @DisplayName("sigue consultando mientras no se sabe si la order se creó (errores de Mercado Pago en el mensaje)")
    void resultadoDesconocido() throws InterruptedException {

        respuestas.add(() -> cobro(EstadoCobroQr.RESULTADO_DESCONOCIDO, 10));
        respuestas.add(() -> cobro(EstadoCobroQr.RESULTADO_DESCONOCIDO, 10));
        porDefecto = () -> cobro(EstadoCobroQr.ACREDITADO, 10);

        CountDownLatch termino = new CountDownLatch(1);
        seguimiento.seguir(1L, null, c -> termino.countDown(), null);

        assertThat(termino.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(consultas).hasValue(3);
    }

    @Test
    @DisplayName("detenerlo deja de consultar sin avisar el final")
    void detener() throws InterruptedException {

        CountDownLatch primera = new CountDownLatch(1);
        AtomicInteger terminados = new AtomicInteger();

        SeguimientoCobroQr.Seguimiento s = seguimiento.seguir(1L, c -> primera.countDown(),
                c -> terminados.incrementAndGet(), null);

        assertThat(primera.await(5, TimeUnit.SECONDS)).isTrue();
        s.detener();
        int hechas = consultas.get();

        Thread.sleep(INTERVALO.toMillis() * 5);

        assertThat(s.activo()).isFalse();
        assertThat(consultas.get()).isLessThanOrEqualTo(hechas + 1);
        assertThat(terminados).hasValue(0);
    }

    @Test
    @DisplayName("pasado el vencimiento más el margen deja de consultar y avisa el cobro todavía pendiente")
    void vencidoSinConfirmar() throws InterruptedException {

        porDefecto = () -> cobro(EstadoCobroQr.ESPERANDO_PAGO, -10);

        AtomicReference<CobroQrDto> ultimo = new AtomicReference<>();
        CountDownLatch termino = new CountDownLatch(1);
        seguimiento.seguir(1L, null, c -> {
            ultimo.set(c);
            termino.countDown();
        }, null);

        assertThat(termino.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(ultimo.get().getEstado()).isEqualTo(EstadoCobroQr.ESPERANDO_PAGO);
        assertThat(consultas).hasValue(1);
    }

    @Test
    @DisplayName("un error que no es de Mercado Pago (por ejemplo, sin permiso) detiene el seguimiento y se avisa")
    void falla() throws InterruptedException {

        porDefecto = () -> {
            throw new AuthorizationException("No tiene permiso para realizar esta acción.");
        };

        AtomicReference<RuntimeException> error = new AtomicReference<>();
        CountDownLatch fallo = new CountDownLatch(1);
        SeguimientoCobroQr.Seguimiento s = seguimiento.seguir(1L, null, null, e -> {
            error.set(e);
            fallo.countDown();
        });

        assertThat(fallo.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(error.get()).isInstanceOf(AuthorizationException.class);
        assertThat(s.activo()).isFalse();

        Thread.sleep(INTERVALO.toMillis() * 5);
        assertThat(consultas).hasValue(1);
    }

    @Test
    @DisplayName("un error en quien recibe el aviso no corta el seguimiento")
    void avisoConError() throws InterruptedException {

        respuestas.add(() -> cobro(EstadoCobroQr.ESPERANDO_PAGO, 10));
        porDefecto = () -> cobro(EstadoCobroQr.ACREDITADO, 10);

        CountDownLatch termino = new CountDownLatch(1);
        seguimiento.seguir(1L, c -> {
            throw new IllegalStateException("falla de la pantalla");
        }, c -> termino.countDown(), null);

        assertThat(termino.await(5, TimeUnit.SECONDS)).isTrue();
    }

}
