package org.gestionComercio.controller.venta;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import lombok.extern.slf4j.Slf4j;
import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.service.CobroQrService;
import org.gestionComercio.service.impl.mercadopago.SeguimientoCobroQr;
import org.gestionComercio.util.dialog.Dialogs;
import org.gestionComercio.view.component.QrImagen;

import java.time.LocalDateTime;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Ventana "Esperando pago" de un cobro con QR: muestra el importe, el QR del
 * cobro para que el cliente lo escanee desde la pantalla, el estado y el
 * tiempo restante. Las orders son híbridas: el cliente también puede pagar
 * con el QR impreso de la caja, que es lo único que se indica si Mercado
 * Pago no informó el QR del cobro (por ejemplo, en un cobro anterior al
 * modo híbrido).
 *
 * <p>El pago se confirma con {@link SeguimientoCobroQr}, que consulta a
 * Mercado Pago cada pocos segundos; las consultas, la cancelación y los
 * reintentos corren fuera del hilo de la interfaz, que no se traba.
 *
 * <p>Cancelar (botón o Esc) vuelve a consultar el cobro antes de cancelarlo
 * y otra vez si Mercado Pago no confirma la cancelación: si el cliente ya
 * pagó, la ventana termina como acreditada. Si no se puede confirmar, el
 * cobro no se descarta: se puede reintentar, consultar o cerrar la ventana
 * dejándolo pendiente.
 */
@Slf4j
class EsperaCobroQrDialog {

    /** Cómo termina la espera. */
    enum Resultado {
        /** El pago se acreditó: hay que registrar la venta. */
        ACREDITADO,
        /** El cobro terminó sin pago (cancelado, vencido, rechazado o con error). */
        DESCARTADO,
        /** No se sabe si se pagará: el cobro quedó pendiente. */
        PENDIENTE
    }

    record Salida(Resultado resultado, CobroQrDto cobro) {
    }

    /** Situación del cobro para la ventana. */
    enum Situacion {
        /** Se está esperando el pago (o la confirmación de que se creó el cobro). */
        ESPERANDO,
        ACREDITADO,
        /** Terminó sin pago. */
        SIN_PAGO,
        /** Sigue pendiente pero ya no se consulta solo: hay que decidir qué hacer. */
        SIN_CONFIRMAR
    }

    private static final ButtonType CANCELAR_COBRO = new ButtonType("Cancelar cobro", ButtonData.CANCEL_CLOSE);
    private static final ButtonType CONSULTAR = new ButtonType("Consultar ahora", ButtonData.OTHER);
    private static final ButtonType CERRAR = new ButtonType("Cerrar", ButtonData.OK_DONE);

    /** Lado del QR en pantalla, en píxeles: grande para escanearlo desde el monitor. */
    private static final int LADO_QR = 260;

    private final CobroQrService cobros;
    private final SeguimientoCobroQr seguimientos;
    private final boolean consultarAlAbrir;

    private final ExecutorService hilo = Executors.newSingleThreadExecutor(tarea -> {
        Thread t = new Thread(tarea, "cobro-qr-punto-de-venta");
        t.setDaemon(true);
        return t;
    });

    private final Label lblImporte = new Label();
    private final Label lblInstruccion = new Label();
    private final ProgressIndicator progreso = new ProgressIndicator();
    private final Label lblEstado = new Label();
    private final Label lblRestante = new Label();
    private final Label lblMensaje = new Label();
    private final Label lblReferencia = new Label();
    private final ImageView imgQr = new ImageView();
    private final StackPane panelQr = new StackPane(imgQr);

    /** Contenido del QR dibujado (se dibuja una sola vez). */
    private String qrDibujado;

    private CobroQrDto cobro;
    private Alert alert;
    private Timeline reloj;
    private SeguimientoCobroQr.Seguimiento seguimiento;

    /** Cambia con cada seguimiento: los avisos de uno ya detenido se ignoran. */
    private int generacion;

    /** Operación en curso (cancelar o consultar); null si no hay ninguna. */
    private String operacion;

    /** Aviso del último problema (no se pudo cancelar, se cortó la consulta…). */
    private String aviso;

    private Salida salida;

    /**
     * @param consultarAlAbrir true para consultar el estado apenas se abre (al
     *                         retomar un cobro anterior)
     */
    EsperaCobroQrDialog(CobroQrService cobros, SeguimientoCobroQr seguimientos, CobroQrDto cobro,
                        boolean consultarAlAbrir) {
        this.cobros = cobros;
        this.seguimientos = seguimientos;
        this.cobro = cobro;
        this.consultarAlAbrir = consultarAlAbrir;
    }

    /** Muestra la ventana hasta que el cobro se resuelve o se la cierra. */
    Salida mostrar() {

        // Ya resuelto (por ejemplo, al retomar un cobro que se pagó): no hace falta esperar.
        if (!consultarAlAbrir && situacion(cobro, false) == Situacion.ACREDITADO) {
            return new Salida(Resultado.ACREDITADO, cobro);
        }

        alert = Dialogs.crear(Dialogs.Tipo.INFORMACION, "Esperando pago", cuerpo(),
                CANCELAR_COBRO, CONSULTAR, CERRAR);

        boton(CANCELAR_COBRO).addEventFilter(ActionEvent.ACTION, e -> {
            e.consume();
            pedirCancelacion();
        });
        boton(CONSULTAR).addEventFilter(ActionEvent.ACTION, e -> {
            e.consume();
            consultar();
        });
        boton(CERRAR).addEventFilter(ActionEvent.ACTION, e -> {
            e.consume();
            cerrar();
        });

        // La X de la ventana es como cancelar: el cobro no se abandona sin resolverlo.
        alert.setOnCloseRequest(e -> {
            if (salida == null) {
                e.consume();
                Platform.runLater(this::pedirCancelacion);
            }
        });

        reloj = new Timeline(new KeyFrame(Duration.seconds(1), e -> lblRestante.setText(textoRestante())));
        reloj.setCycleCount(Timeline.INDEFINITE);
        reloj.play();

        if (consultarAlAbrir) {
            consultar();
        } else if (situacion(cobro, false) != Situacion.SIN_PAGO) {
            seguir();
        }

        refrescar();

        try {
            alert.showAndWait();
        } finally {
            reloj.stop();
            detenerSeguimiento();
            hilo.shutdownNow();
        }

        return salida != null ? salida : new Salida(Resultado.PENDIENTE, cobro);
    }

    // ------------------------------------------------------------------
    // Estado (sin interfaz, para poder probarlo)
    // ------------------------------------------------------------------

    /**
     * @param consultando true mientras el pago se sigue consultando solo
     */
    static Situacion situacion(CobroQrDto cobro, boolean consultando) {

        EstadoCobroQr estado = cobro.getEstado();

        if (estado == EstadoCobroQr.ACREDITADO) {
            return Situacion.ACREDITADO;
        }

        if (estado == null || estado.pendiente()) {
            return consultando ? Situacion.ESPERANDO : Situacion.SIN_CONFIRMAR;
        }

        // Rechazado, cancelado, vencido, con error o reembolsado: no hay venta que registrar.
        return Situacion.SIN_PAGO;
    }

    /** "04:59", "1:02:03", "Vencido", o "—" sin vencimiento. */
    static String restante(LocalDateTime vencimiento, LocalDateTime ahora) {

        if (vencimiento == null) {
            return "—";
        }

        long segundos = java.time.Duration.between(ahora, vencimiento).getSeconds();

        if (segundos <= 0) {
            return "Vencido";
        }

        long horas = segundos / 3600;
        long minutos = (segundos % 3600) / 60;
        long resto = segundos % 60;

        return horas > 0
                ? String.format("%d:%02d:%02d", horas, minutos, resto)
                : String.format("%02d:%02d", minutos, resto);
    }

    // ------------------------------------------------------------------
    // Acciones
    // ------------------------------------------------------------------

    /** Cancelar, Esc o la X. */
    private void pedirCancelacion() {

        if (salida != null || operacion != null) {
            return;
        }

        switch (situacionActual()) {
            case ACREDITADO -> {
                terminar(Resultado.ACREDITADO);
                return;
            }
            case SIN_PAGO -> {
                terminar(Resultado.DESCARTADO);
                return;
            }
            default -> {
            }
        }

        if (!confirmarCancelacion()) {
            return;
        }

        Long id = cobro.getId();
        aviso = null;
        detenerSeguimiento();

        ejecutar("Cancelando el cobro en Mercado Pago…", () -> cancelarYConfirmar(id), actualizado -> {

            cobro = actualizado;

            switch (situacion(actualizado, false)) {
                case ACREDITADO -> terminar(Resultado.ACREDITADO);
                case SIN_PAGO -> terminar(Resultado.DESCARTADO);
                default -> aviso = "No se pudo confirmar la cancelación del cobro"
                        + (actualizado.getMensaje() == null ? "." : ": " + actualizado.getMensaje())
                        + " Si el cliente paga, el dinero ingresa igual. Vuelva a intentarlo o consulte el estado.";
            }
        });
    }

    /** "Seguir esperando" es la opción por defecto: un Esc o un Enter de más no cancela el cobro. */
    private boolean confirmarCancelacion() {

        ButtonType seguirEsperando = new ButtonType("Seguir esperando", ButtonData.CANCEL_CLOSE);
        ButtonType cancelar = new ButtonType("Cancelar cobro", ButtonData.OK_DONE);

        Label texto = new Label("¿Cancelar el cobro de " + VentaFormato.importe(cobro.getImporte())
                + " en Mercado Pago?\n\nSi el cliente ya pagó, la venta se registra igual.");
        texto.setWrapText(true);
        texto.setMaxWidth(380);

        Alert confirmacion = Dialogs.crear(Dialogs.Tipo.PELIGRO, "Cancelar cobro", texto, seguirEsperando, cancelar);

        Button botonCancelar = (Button) confirmacion.getDialogPane().lookupButton(cancelar);
        botonCancelar.getStyleClass().removeAll("btn-primary", "btn-secondary");
        botonCancelar.getStyleClass().add("btn-danger");
        botonCancelar.setDefaultButton(false);
        ((Button) confirmacion.getDialogPane().lookupButton(seguirEsperando)).setDefaultButton(true);

        return confirmacion.showAndWait().filter(cancelar::equals).isPresent();
    }

    /**
     * Antes de cancelar vuelve a consultar el cobro (pudo pagarse, o todavía
     * no se sabía si Mercado Pago lo había creado) y, si la cancelación no se
     * confirma, lo consulta otra vez antes de darlo por perdido.
     */
    private CobroQrDto cancelarYConfirmar(Long id) {

        CobroQrDto actual = cobros.actualizar(id);

        if (actual.getEstado() != EstadoCobroQr.ESPERANDO_PAGO) {
            return actual;
        }

        CobroQrDto cancelado = cobros.cancelar(id);

        return cancelado.getEstado() != null && cancelado.getEstado().pendiente()
                ? cobros.actualizar(id)
                : cancelado;
    }

    private void consultar() {

        if (salida != null || operacion != null) {
            return;
        }

        Long id = cobro.getId();
        aviso = null;
        detenerSeguimiento();

        ejecutar("Consultando el cobro en Mercado Pago…", () -> cobros.actualizar(id), actualizado -> {

            cobro = actualizado;

            switch (situacion(actualizado, false)) {
                case ACREDITADO -> terminar(Resultado.ACREDITADO);
                case SIN_PAGO -> { }
                default -> seguir();
            }
        });
    }

    private void cerrar() {

        if (salida != null || operacion != null) {
            return;
        }

        switch (situacionActual()) {
            case ACREDITADO -> terminar(Resultado.ACREDITADO);
            case SIN_PAGO -> terminar(Resultado.DESCARTADO);
            default -> {
                if (Dialogs.confirmar("Dejar el cobro pendiente",
                        "El cobro de " + VentaFormato.importe(cobro.getImporte()) + " queda pendiente: si el "
                                + "cliente lo paga, la venta no se registra sola.\n\nAntes de volver a cobrar "
                                + "esta venta se le avisará para retomarlo.", "Dejar pendiente", true)) {
                    terminar(Resultado.PENDIENTE);
                }
            }
        }
    }

    private void terminar(Resultado resultado) {

        salida = new Salida(resultado, cobro);
        detenerSeguimiento();
        alert.setResult(CERRAR);
        alert.close();
    }

    // ------------------------------------------------------------------
    // Seguimiento
    // ------------------------------------------------------------------

    private void seguir() {

        detenerSeguimiento();

        int esta = ++generacion;

        seguimiento = seguimientos.seguir(cobro.getId(),
                c -> Platform.runLater(() -> {
                    if (esta == generacion) {
                        alActualizar(c);
                    }
                }),
                c -> Platform.runLater(() -> {
                    if (esta == generacion) {
                        alTerminarSeguimiento(c);
                    }
                }),
                e -> Platform.runLater(() -> {
                    if (esta == generacion) {
                        seguimiento = null;
                        aviso = "Se dejó de consultar el cobro: " + mensajeDe(e);
                        refrescar();
                    }
                }));
    }

    private void detenerSeguimiento() {

        generacion++;

        if (seguimiento != null) {
            seguimiento.detener();
            seguimiento = null;
        }
    }

    private void alActualizar(CobroQrDto actualizado) {

        if (salida != null) {
            return;
        }

        cobro = actualizado;

        if (actualizado.getEstado() == EstadoCobroQr.ACREDITADO) {
            terminar(Resultado.ACREDITADO);
            return;
        }

        refrescar();
    }

    private void alTerminarSeguimiento(CobroQrDto ultimo) {

        if (salida != null) {
            return;
        }

        seguimiento = null;
        cobro = ultimo;

        if (situacion(ultimo, false) == Situacion.SIN_CONFIRMAR) {
            aviso = "Pasó el vencimiento y Mercado Pago todavía no confirmó el estado del cobro.";
        }

        alActualizar(ultimo);
    }

    // ------------------------------------------------------------------
    // Interfaz
    // ------------------------------------------------------------------

    private VBox cuerpo() {

        lblImporte.setStyle("-fx-font-size: 26px; -fx-font-weight: bold;");

        lblInstruccion.setWrapText(true);
        lblInstruccion.setMaxWidth(380);

        imgQr.setSmooth(false);
        panelQr.setAlignment(Pos.CENTER);
        panelQr.setStyle("-fx-background-color: white; -fx-padding: 6;");

        progreso.setPrefSize(18, 18);
        progreso.setMaxSize(18, 18);

        HBox estado = new HBox(8, progreso, lblEstado);
        estado.setAlignment(Pos.CENTER_LEFT);

        lblMensaje.setWrapText(true);
        lblMensaje.setMaxWidth(380);
        lblMensaje.getStyleClass().add("form-warning");

        lblReferencia.getStyleClass().add("text-muted");

        return new VBox(10, lblImporte, panelQr, lblInstruccion, estado, lblRestante, lblMensaje, lblReferencia);
    }

    private Situacion situacionActual() {
        return situacion(cobro, seguimiento != null);
    }

    private void refrescar() {

        if (alert == null) {
            return;
        }

        Situacion situacion = situacionActual();
        boolean ocupado = operacion != null;

        lblImporte.setText(VentaFormato.importe(cobro.getImporte()));
        lblReferencia.setText("Referencia: " + cobro.getReferencia());
        lblRestante.setText(textoRestante());

        lblEstado.setText(ocupado ? operacion : textoEstado(situacion));
        lblEstado.getStyleClass().setAll("label", "estado-badge", switch (situacion) {
            case ACREDITADO -> "estado-activo";
            case SIN_PAGO -> "estado-inactivo";
            default -> "factura-pendiente";
        });

        progreso.setVisible(ocupado || situacion == Situacion.ESPERANDO);

        boolean conQr = situacion != Situacion.SIN_PAGO && situacion != Situacion.ACREDITADO && dibujarQr();
        panelQr.setVisible(conQr);
        panelQr.setManaged(conQr);
        lblInstruccion.setVisible(situacion != Situacion.SIN_PAGO);
        lblInstruccion.setManaged(situacion != Situacion.SIN_PAGO);
        lblInstruccion.setText(instruccion(conQr, cobro.getExternalPosId()));

        String mensaje = aviso != null ? aviso : cobro.getMensaje();
        lblMensaje.setText(mensaje == null ? "" : mensaje);
        lblMensaje.setVisible(mensaje != null);
        lblMensaje.setManaged(mensaje != null);

        boolean sinPago = situacion == Situacion.SIN_PAGO;

        mostrar(CANCELAR_COBRO, !sinPago, ocupado);
        mostrar(CONSULTAR, !sinPago, ocupado);
        mostrar(CERRAR, sinPago || situacion == Situacion.SIN_CONFIRMAR, ocupado);

        boton(CONSULTAR).setText(situacion == Situacion.SIN_CONFIRMAR ? "Consultar de nuevo" : "Consultar ahora");
        boton(CERRAR).setText(sinPago ? "Cerrar" : "Dejar pendiente");
        boton(CERRAR).setDefaultButton(sinPago);
    }

    /**
     * Dibuja el QR del cobro si Mercado Pago lo informó.
     *
     * @return true si hay QR para mostrar
     */
    private boolean dibujarQr() {

        String qrData = cobro.getQrData();

        if (qrData == null) {
            return false;
        }

        if (!qrData.equals(qrDibujado)) {
            try {
                imgQr.setImage(QrImagen.crear(qrData, LADO_QR));
                qrDibujado = qrData;
            } catch (IllegalArgumentException e) {
                // Queda el QR impreso de la caja.
                log.warn("No se pudo dibujar el QR del cobro {}: {}", cobro.getReferencia(), e.getMessage());
                return false;
            }
        }

        return true;
    }

    static String instruccion(boolean conQr, String externalPosId) {
        return conQr
                ? "Pida al cliente que escanee este QR (o el QR impreso de la caja " + externalPosId
                        + ") con la app de Mercado Pago y pague el importe."
                : "Pida al cliente que escanee con la app de Mercado Pago el QR impreso de la caja "
                        + externalPosId + " y pague el importe.";
    }

    private String textoEstado(Situacion situacion) {

        return switch (situacion) {
            case ESPERANDO -> cobro.getEstado() != null && cobro.getEstado().sinOrderConfirmada()
                    ? "Confirmando el cobro con Mercado Pago…"
                    : "Esperando el pago";
            case ACREDITADO -> "Pago acreditado";
            case SIN_PAGO -> cobro.getEstado().getDescripcion() + ": la venta no se registró";
            case SIN_CONFIRMAR -> "Sin confirmar (" + cobro.getEstado().getDescripcion().toLowerCase() + ")";
        };
    }

    private String textoRestante() {
        return "Tiempo restante: " + restante(cobro.getVencimiento(), LocalDateTime.now());
    }

    private Button boton(ButtonType tipo) {
        return (Button) alert.getDialogPane().lookupButton(tipo);
    }

    private void mostrar(ButtonType tipo, boolean visible, boolean deshabilitado) {
        Button boton = boton(tipo);
        boton.setVisible(visible);
        boton.setManaged(visible);
        boton.setDisable(deshabilitado);
    }

    /**
     * Ejecuta la llamada a Mercado Pago en el hilo propio de la ventana y
     * entrega el resultado en el hilo de la interfaz. Un error queda como aviso.
     */
    private void ejecutar(String descripcion, Callable<CobroQrDto> llamada, Consumer<CobroQrDto> alTerminar) {

        operacion = descripcion;
        refrescar();

        CompletableFuture
                .supplyAsync(() -> {
                    try {
                        return llamada.call();
                    } catch (RuntimeException e) {
                        throw e;
                    } catch (Exception e) {
                        throw new CompletionException(e);
                    }
                }, hilo)
                .whenComplete((resultado, error) -> Platform.runLater(() -> {

                    operacion = null;

                    if (salida != null) {
                        return;
                    }

                    if (error != null) {
                        aviso = mensajeDe(error);
                    } else {
                        alTerminar.accept(resultado);
                    }

                    if (salida == null) {
                        refrescar();
                    }
                }));
    }

    private static String mensajeDe(Throwable error) {

        Throwable causa = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;

        if (causa instanceof BusinessException) {
            return causa.getMessage();
        }

        log.error("Error al consultar o cancelar un cobro con QR", causa);
        return "Ocurrió un error inesperado. Si el problema persiste, comuníquese con soporte.";
    }

}
