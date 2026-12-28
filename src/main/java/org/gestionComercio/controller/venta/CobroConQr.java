package org.gestionComercio.controller.venta;

import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ErroresInesperados;
import org.gestionComercio.service.CobroQrService;
import org.gestionComercio.service.VentaService;
import org.gestionComercio.service.impl.mercadopago.RecuperacionCobrosQr;
import org.gestionComercio.service.impl.mercadopago.SeguimientoCobroQr;
import org.gestionComercio.util.dialog.Dialogs;
import org.gestionComercio.view.component.TareaEnSegundoPlano;

import java.util.Optional;

/**
 * El cobro con QR de Mercado Pago en el punto de venta: crea el cobro, espera
 * el pago en {@link EsperaCobroQrDialog} y registra la venta recién cuando se
 * acredita, con {@link VentaService#registrarCobroQr}. Recuerda el cobro que
 * quedó sin resolver para no cobrar dos veces la misma venta.
 */
class CobroConQr {

    /** Lo que el cobro le pide a la pantalla de venta. */
    interface Pantalla {

        /** Mercado Pago no creó el cobro: pudo cambiar la caja. */
        void cobroNoCreado();

        /** El cobro terminó sin pago: ninguna forma de pago queda elegida. */
        void quitarFormaPago();

        void elegirFormaPago();

        void enfocarBusqueda();

        /** El pago se acreditó y la venta quedó registrada. */
        void ventaRegistrada(VentaDto guardada);
    }

    private final VentaService ventaService;
    private final CobroQrService cobroQrService;
    private final SeguimientoCobroQr seguimientoCobroQr;
    private final RecuperacionCobrosQr recuperacionCobrosQr;
    private final Pantalla pantalla;

    /**
     * Último cobro con QR de esta venta que no se resolvió: quedó pendiente
     * (no se pudo confirmar el pago ni la cancelación) o se acreditó y no se
     * pudo registrar su venta. Antes de volver a cobrar se avisa y se ofrece retomarlo.
     */
    private CobroQrDto sinResolver;

    CobroConQr(VentaService ventaService, CobroQrService cobroQrService, SeguimientoCobroQr seguimientoCobroQr,
               RecuperacionCobrosQr recuperacionCobrosQr, Pantalla pantalla) {
        this.ventaService = ventaService;
        this.cobroQrService = cobroQrService;
        this.seguimientoCobroQr = seguimientoCobroQr;
        this.recuperacionCobrosQr = recuperacionCobrosQr;
        this.pantalla = pantalla;
    }

    /** El cobro de la venta actual que no se resolvió, si lo hay. */
    Optional<CobroQrDto> sinResolver() {
        return Optional.ofNullable(sinResolver);
    }

    /** La venta actual se descarta: su cobro sin resolver deja de seguirse. */
    void olvidar() {
        sinResolver = null;
    }

    /**
     * Crea el cobro en Mercado Pago (fuera del hilo de la interfaz) y espera
     * el pago. El servicio vuelve a validar la venta, el stock y la caja, y
     * fija los precios: un cambio de precio durante la espera no cambia lo cobrado.
     */
    void iniciar(VentaDto pedido) {

        TareaEnSegundoPlano.ejecutar("Creando el cobro en Mercado Pago…",
                () -> cobroQrService.iniciar(pedido),
                cobroQr -> esperarPago(cobroQr, false),
                error -> {
                    TareaEnSegundoPlano.mostrarError(error);
                    // Si se cerró la caja o se bloqueó por exceso de efectivo, la pantalla lo muestra.
                    pantalla.cobroNoCreado();
                });
    }

    /**
     * Muestra la ventana "Esperando pago". Con el pago acreditado registra la
     * venta; si el cobro queda pendiente, lo recuerda para avisar antes de
     * volver a cobrar.
     *
     * @param retomar true si es un cobro anterior: se consulta su estado apenas se abre
     */
    private void esperarPago(CobroQrDto cobroQr, boolean retomar) {

        EsperaCobroQrDialog.Salida salida =
                new EsperaCobroQrDialog(cobroQrService, seguimientoCobroQr, cobroQr, retomar).mostrar();

        CobroQrDto resultado = salida.cobro();

        switch (salida.resultado()) {

            case ACREDITADO -> registrarVenta(resultado);

            case DESCARTADO -> {
                // Sin pago no se registra nada: la venta sigue cargada (productos, cliente,
                // comprobante y descuento) para cobrarla con otro medio de pago.
                sinResolver = null;
                pantalla.quitarFormaPago();
                Dialogs.informacion("Venta no registrada", VentaFormato.cobroQrSinVenta(resultado));
                pantalla.elegirFormaPago();
            }

            case PENDIENTE -> {
                sinResolver = resultado;
                Dialogs.advertencia("Atención", "El cobro con QR de "
                        + VentaFormato.importe(resultado.getImporte()) + " (referencia "
                        + resultado.getReferencia() + ") quedó pendiente y la venta no se registró.\n\n"
                        + "Antes de volver a cobrar esta venta se le ofrecerá retomarlo. El sistema lo sigue "
                        + "consultando: si el cliente paga, aparece en Cobros con QR sin resolver.");
                pantalla.enfocarBusqueda();
            }
        }

        // El aviso de cobros sin resolver del encabezado, sin esperar a la próxima consulta.
        recuperacionCobrosQr.refrescar();
    }

    /**
     * Registra la venta del cobro acreditado con lo cobrado. Si no se puede,
     * el cobro queda acreditado sin venta y se ofrece registrarla de nuevo
     * antes del próximo cobro.
     */
    private void registrarVenta(CobroQrDto cobroQr) {

        VentaDto guardada;

        try {
            guardada = ventaService.registrarCobroQr(cobroQr.getId());
        } catch (BusinessException e) {
            noSeRegistroLaVenta(cobroQr, e.getMessage());
            return;
        } catch (RuntimeException e) {
            ErroresInesperados.registrar("registrar la venta del cobro con QR acreditado " + cobroQr.getReferencia(), e);
            noSeRegistroLaVenta(cobroQr, "ocurrió un error inesperado. Si el problema persiste, comuníquese "
                    + "con soporte.");
            return;
        }

        sinResolver = null;
        recuperacionCobrosQr.refrescar();

        pantalla.ventaRegistrada(guardada);
    }

    private void noSeRegistroLaVenta(CobroQrDto cobroQr, String motivo) {

        sinResolver = cobroQr;

        Dialogs.error("Pago acreditado sin venta", "Mercado Pago acreditó el pago de "
                + VentaFormato.importe(cobroQr.getImporte()) + " (referencia " + cobroQr.getReferencia()
                + "), pero no se pudo registrar la venta: " + motivo
                + "\n\nNo vuelva a cobrarle al cliente. Al confirmar de nuevo se le ofrecerá registrar la "
                + "venta de este cobro. También puede resolverlo un encargado desde Ventas > Cobros con QR "
                + "sin resolver (por ejemplo, si su caja ya se cerró o falta stock).");
    }

    /**
     * Avisa que hay un cobro con QR anterior sin resolver y ofrece retomarlo
     * (o registrar su venta, si ya se acreditó).
     *
     * @return true si no hay ninguno o se decide cobrar de nuevo igual
     */
    boolean resolverAnterior() {

        if (sinResolver == null) {
            return true;
        }

        CobroQrDto anterior = estadoActual(sinResolver);

        // Mientras tanto lo resolvió otra PC (Cobros con QR sin resolver) o la recuperación.
        if (anterior.getVentaId() != null
                || (anterior.getEstado() != EstadoCobroQr.ACREDITADO && !anterior.getEstado().pendiente())) {

            sinResolver = null;
            Dialogs.informacion("Información", anterior.getVentaId() != null
                    ? "La venta del cobro con QR anterior (referencia " + anterior.getReferencia() + ") ya se "
                    + "registró. Si es esta misma venta, no la cobre de nuevo: vacíe la pantalla."
                    : "El cobro con QR anterior (referencia " + anterior.getReferencia() + ") quedó "
                    + anterior.getEstado().getDescripcion().toLowerCase() + ". Confirme de nuevo para cobrar.");
            return false;
        }

        sinResolver = anterior;
        boolean acreditado = anterior.getEstado() == EstadoCobroQr.ACREDITADO;
        String importe = VentaFormato.importe(anterior.getImporte());

        ButtonType retomar = new ButtonType(acreditado ? "Registrar su venta" : "Retomar cobro",
                ButtonBar.ButtonData.OK_DONE);
        ButtonType cobrarIgual = new ButtonType("Cobrar de nuevo igual", ButtonBar.ButtonData.OTHER);

        Label texto = new Label(acreditado
                ? "Mercado Pago acreditó un cobro con QR de " + importe + " (referencia " + anterior.getReferencia()
                        + ") y su venta no se registró.\n\nRegístrela antes de volver a cobrar: se registra con "
                        + "los productos y precios cobrados, y la pantalla queda lista para otra venta."
                : "Hay un cobro con QR de " + importe + " (referencia " + anterior.getReferencia()
                        + ") que no se resolvió. Si el cliente lo paga, el dinero ingresa aunque se le cobre "
                        + "de nuevo.\n\nRetómelo para ver si se pagó o para cancelarlo. Si se pagó, se registra "
                        + "la venta con los productos y precios de ese cobro.");
        texto.setWrapText(true);
        texto.setMaxWidth(380);

        Optional<ButtonType> respuesta = Dialogs.crear(Dialogs.Tipo.ADVERTENCIA, "Cobro con QR sin resolver",
                texto, Dialogs.CANCELAR, cobrarIgual, retomar).showAndWait();

        if (respuesta.isEmpty() || respuesta.get() == Dialogs.CANCELAR) {
            return false;
        }

        if (respuesta.get() == retomar) {
            if (acreditado) {
                registrarVenta(anterior);
            } else {
                esperarPago(anterior, true);
            }
            return false;
        }

        // Advertido: el cobro anterior se deja de lado (queda registrado en la base).
        sinResolver = null;
        return true;
    }

    /** El cobro como está guardado ahora (sin consultar a Mercado Pago); si no se puede leer, el que se tenía. */
    private CobroQrDto estadoActual(CobroQrDto cobro) {
        try {
            return cobroQrService.obtener(cobro.getId());
        } catch (RuntimeException e) {
            ErroresInesperados.registrar("consultar el cobro con QR " + cobro.getReferencia(), e);
            return cobro;
        }
    }
}
