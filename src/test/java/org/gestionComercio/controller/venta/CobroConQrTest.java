package org.gestionComercio.controller.venta;

import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import org.gestionComercio.controller.venta.EsperaCobroQrDialog.Resultado;
import org.gestionComercio.controller.venta.EsperaCobroQrDialog.Salida;
import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.service.CobroQrService;
import org.gestionComercio.service.VentaService;
import org.gestionComercio.service.impl.mercadopago.RecuperacionCobrosQr;
import org.gestionComercio.service.impl.mercadopago.SeguimientoCobroQr;
import org.gestionComercio.util.dialog.Dialogs;
import org.gestionComercio.view.component.TareaEnSegundoPlano;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Qué pasa con un cobro con QR que quedó sin resolver cuando se quiere volver a cobrar. */
class CobroConQrTest {

    private final VentaService ventas = mock(VentaService.class);
    private final CobroQrService cobros = mock(CobroQrService.class);
    private final CobroConQr.Pantalla pantalla = mock(CobroConQr.Pantalla.class);
    private final VentaDto guardada = VentaDto.builder().id(1L).build();

    private final CobroConQr cobro = new CobroConQr(ventas, cobros, mock(SeguimientoCobroQr.class),
            mock(RecuperacionCobrosQr.class), pantalla);

    @BeforeAll
    static void iniciarJavaFx() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException ex) {
            // Ya iniciado por otro test.
        }
    }

    private static CobroQrDto dto(EstadoCobroQr estado) {
        return CobroQrDto.builder().id(5L).referencia("REF5").estado(estado).importe(BigDecimal.TEN).build();
    }

    @Test
    @DisplayName("Sin un cobro anterior se cobra directamente")
    void sinAnterior() {
        assertThat(cobro.resolverAnterior()).isTrue();
        assertThat(cobro.sinResolver()).isEmpty();
    }

    @Test
    @DisplayName("Retomar un cobro pendiente que se pagó registra su venta y no cobra de nuevo")
    void retomar() throws Exception {
        when(cobros.obtener(5L)).thenReturn(dto(EstadoCobroQr.ESPERANDO_PAGO));
        when(ventas.registrarCobroQr(5L)).thenReturn(guardada);

        enFx(() -> {
            cobrar(Resultado.PENDIENTE, dto(EstadoCobroQr.ESPERANDO_PAGO));
            assertThat(cobro.sinResolver()).isPresent();

            responder("Retomar cobro");
            try (MockedConstruction<EsperaCobroQrDialog> espera = espera(Resultado.ACREDITADO,
                    dto(EstadoCobroQr.ACREDITADO))) {
                assertThat(cobro.resolverAnterior()).isFalse();
                assertThat(espera.constructed()).hasSize(1);
            }
        });

        verify(pantalla).ventaRegistrada(guardada);
        assertThat(cobro.sinResolver()).isEmpty();
    }

    @Test
    @DisplayName("Un cobro acreditado sin venta ofrece registrarla, sin esperar otro pago")
    void registrarSuVenta() throws Exception {
        when(cobros.obtener(5L)).thenReturn(dto(EstadoCobroQr.ACREDITADO));
        when(ventas.registrarCobroQr(5L)).thenThrow(new BusinessException("sin stock.")).thenReturn(guardada);

        enFx(() -> {
            cobrar(Resultado.ACREDITADO, dto(EstadoCobroQr.ACREDITADO));
            verify(pantalla, never()).ventaRegistrada(any());
            assertThat(cobro.sinResolver()).isPresent();

            responder("Registrar su venta");
            assertThat(cobro.resolverAnterior()).isFalse();
        });

        verify(pantalla).ventaRegistrada(guardada);
        assertThat(cobro.sinResolver()).isEmpty();
    }

    @Test
    @DisplayName("Cobrar de nuevo igual deja de lado el anterior; cancelar lo conserva")
    void cobrarIgual() throws Exception {
        when(cobros.obtener(5L)).thenReturn(dto(EstadoCobroQr.ESPERANDO_PAGO));

        enFx(() -> {
            cobrar(Resultado.PENDIENTE, dto(EstadoCobroQr.ESPERANDO_PAGO));

            responder("Cancelar");
            assertThat(cobro.resolverAnterior()).isFalse();
            assertThat(cobro.sinResolver()).isPresent();

            responder("Cobrar de nuevo igual");
            assertThat(cobro.resolverAnterior()).isTrue();
            assertThat(cobro.sinResolver()).isEmpty();
        });
    }

    @Test
    @DisplayName("Si no se puede consultar el cobro anterior, se decide con lo último que se supo")
    void sinConexion() throws Exception {
        when(cobros.obtener(5L)).thenThrow(new IllegalStateException("sin conexión"));

        enFx(() -> {
            cobrar(Resultado.PENDIENTE, dto(EstadoCobroQr.ESPERANDO_PAGO));

            responder("Cancelar");
            assertThat(cobro.resolverAnterior()).isFalse();
            assertThat(cobro.sinResolver()).isPresent();
        });
    }

    // ------------------------------------------------------------------
    // Ayudas
    // ------------------------------------------------------------------

    private MockedStatic<Dialogs> dialogos;

    private void cobrar(Resultado resultado, CobroQrDto dto) {
        when(cobros.iniciar(any())).thenReturn(dto);
        try (MockedConstruction<EsperaCobroQrDialog> espera = espera(resultado, dto)) {
            cobro.iniciar(VentaDto.builder().build());
            assertThat(espera.constructed()).hasSize(1);
        }
    }

    private static MockedConstruction<EsperaCobroQrDialog> espera(Resultado resultado, CobroQrDto dto) {
        return mockConstruction(EsperaCobroQrDialog.class,
                (dialogo, contexto) -> when(dialogo.mostrar()).thenReturn(new Salida(resultado, dto)));
    }

    /** El usuario elige el botón con ese texto en el aviso de cobro sin resolver. */
    private void responder(String boton) {
        dialogos.when(() -> Dialogs.crear(any(), eq("Cobro con QR sin resolver"), any(), any(), any(), any()))
                .thenAnswer(i -> {
                    Alert aviso = mock(Alert.class);
                    for (int n = 3; n < i.getArguments().length; n++) {
                        ButtonType tipo = i.getArgument(n);
                        if (tipo.getText().equals(boton)) {
                            when(aviso.showAndWait()).thenReturn(Optional.of(tipo));
                            return aviso;
                        }
                    }
                    throw new AssertionError("El aviso no tiene el botón " + boton);
                });
    }

    @FunctionalInterface
    private interface Accion {
        void ejecutar() throws Exception;
    }

    /** Ejecuta en el hilo de la interfaz, con los carteles simulados y las tareas en el momento. */
    @SuppressWarnings("unchecked")
    private void enFx(Accion accion) throws Exception {

        CompletableFuture<Void> fin = new CompletableFuture<>();

        Platform.runLater(() -> {
            try (MockedStatic<Dialogs> simulados = mockStatic(Dialogs.class);
                 MockedStatic<TareaEnSegundoPlano> tareas = mockStatic(TareaEnSegundoPlano.class)) {
                dialogos = simulados;
                tareas.when(() -> TareaEnSegundoPlano.ejecutar(anyString(), any(), any(), any()))
                        .thenAnswer(i -> {
                            ((Consumer<Object>) i.getArgument(2)).accept(((Callable<Object>) i.getArgument(1)).call());
                            return null;
                        });
                accion.ejecutar();
                fin.complete(null);
            } catch (Throwable e) {
                fin.completeExceptionally(e);
            }
        });

        fin.get(30, TimeUnit.SECONDS);
    }
}
