package org.gestionComercio.controller.venta;

import org.gestionComercio.controller.facturacion.AutorizacionComprobantes;
import org.gestionComercio.controller.facturacion.FacturaElectronicaFormato;
import org.gestionComercio.dto.venta.CreditoDevolucion;
import org.gestionComercio.dto.venta.DevolucionDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.service.DevolucionService;
import org.gestionComercio.view.component.TareaEnSegundoPlano;
import org.gestionComercio.util.dialog.Dialogs;

import java.math.BigDecimal;
import java.util.function.Consumer;

/**
 * Registra una devolución y sigue con lo que va fuera de su transacción, de a
 * uno: el reembolso por Mercado Pago, el CAE de la nota de crédito, el aviso
 * de cómo quedó y, si es un cambio, la venta nueva.
 */
class FlujoDevolucion {

    private final DevolucionService devolucionService;
    private final AutorizacionComprobantes autorizacion;

    /** Después de registrarla, para actualizar la pantalla. */
    private final Runnable alRegistrar;

    /** Abre el punto de venta con el crédito de un cambio. */
    private final Consumer<CreditoDevolucion> alCambiar;

    FlujoDevolucion(DevolucionService devolucionService, AutorizacionComprobantes autorizacion,
                    Runnable alRegistrar, Consumer<CreditoDevolucion> alCambiar) {
        this.devolucionService = devolucionService;
        this.autorizacion = autorizacion;
        this.alRegistrar = alRegistrar;
        this.alCambiar = alCambiar;
    }

    /** @param puedeVender si el usuario puede usar el punto de venta, para ofrecer el cambio */
    void iniciar(VentaDto venta, boolean puedeVender) {
        new DevolucionDialog(devolucionService, venta, puedeVender).mostrar().ifPresent(d -> seguir(venta, d));
    }

    void seguir(VentaDto venta, DevolucionDto devolucion) {

        String mensaje = "Se registró la devolución N° " + devolucion.id() + " de " + venta.getComprobante()
                + " por " + VentaFormato.importe(devolucion.importe()) + ".";

        if (!devolucion.faltaReembolsar()) {
            autorizarNota(venta, devolucion, mensaje, true);
            return;
        }

        TareaEnSegundoPlano.ejecutar("Pidiendo el reembolso a Mercado Pago…",
                () -> devolucionService.reembolsar(devolucion.id()),
                actual -> autorizarNota(venta, devolucion, mensaje + "\n\n" + VentaFormato.reembolso(actual),
                        !actual.faltaReembolsar()),
                error -> autorizarNota(venta, devolucion, mensaje + "\n\nNo se pudo pedir el reembolso a Mercado "
                        + "Pago: " + (error instanceof BusinessException ? error.getMessage()
                                : "ocurrió un error inesperado.")
                        + " Vuelva a pedirlo desde el detalle de la venta.", false));
    }

    private void autorizarNota(VentaDto venta, DevolucionDto devolucion, String mensaje, boolean todoBien) {

        if (!FacturaElectronicaFormato.faltaAutorizar(devolucion.notaCredito())) {
            terminar(venta, devolucion, new FacturaElectronicaFormato.Resultado(
                    todoBien ? Dialogs.Tipo.EXITO : Dialogs.Tipo.ADVERTENCIA,
                    "Devolución registrada", mensaje, todoBien));
            return;
        }

        autorizacion.autorizar(venta.getId(), (comprobantes, resultado) -> {
            Dialogs.Tipo tipo = todoBien || resultado.tipo() == Dialogs.Tipo.ERROR
                    ? resultado.tipo() : Dialogs.Tipo.ADVERTENCIA;
            terminar(venta, devolucion, new FacturaElectronicaFormato.Resultado(
                    tipo, "Devolución registrada", mensaje + "\n\n" + resultado.mensaje(), false));
        });
    }

    private void terminar(VentaDto venta, DevolucionDto devolucion, FacturaElectronicaFormato.Resultado resultado) {

        alRegistrar.run();

        BigDecimal credito = devolucion.reintegradoCon(FormaPago.CREDITO_DEVOLUCION);

        if (credito.signum() == 0) {
            AutorizacionComprobantes.mostrar(resultado);
            return;
        }

        String aFavor = resultado.mensaje() + "\n\nQuedan " + VentaFormato.importe(credito) + " a favor del cliente. "
                + "Si no los usa ahora, anote el número de la devolución (" + devolucion.id() + "): se pide para "
                + "usarlos en otra venta.";

        if (Dialogs.ofrecer(resultado.tipo(), resultado.titulo(), aFavor, "Más tarde", "Hacer la venta nueva")) {
            alCambiar.accept(new CreditoDevolucion(devolucion.id(), credito, venta.getClienteNombre()));
        }
    }

}
