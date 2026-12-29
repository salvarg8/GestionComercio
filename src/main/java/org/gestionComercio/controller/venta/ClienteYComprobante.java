package org.gestionComercio.controller.venta;

import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.enums.ComprobantePorDefecto;
import org.gestionComercio.enums.TipoComprobante;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.exception.ErroresInesperados;
import org.gestionComercio.service.FacturacionElectronicaService;
import org.gestionComercio.view.component.ComboBoxBusqueda;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * El cliente y el comprobante de la venta en el punto de venta. Van juntos
 * porque la letra de la factura depende del cliente elegido.
 */
class ClienteYComprobante {

    /** Opción fija del combo de clientes: la venta queda sin cliente. */
    private static final ClienteDto CONSUMIDOR_FINAL = ClienteDto.builder().nombre(VentaDto.CONSUMIDOR_FINAL).build();

    private final ComboBox<ClienteDto> cmbCliente;
    private final ComboBox<TipoComprobante> cmbTipoComprobante;
    private final Label lblFactura;
    private final FacturacionElectronicaService facturacion;

    /** Si se ofrecen facturas electrónicas. */
    private boolean facturacionHabilitada;

    private List<ClienteDto> clientes = List.of();

    private ComprobantePorDefecto preferido = ComprobantePorDefecto.FACTURA;

    ClienteYComprobante(ComboBox<ClienteDto> cmbCliente, ComboBox<TipoComprobante> cmbTipoComprobante,
                        Label lblFactura, FacturacionElectronicaService facturacion) {
        this.cmbCliente = cmbCliente;
        this.cmbTipoComprobante = cmbTipoComprobante;
        this.lblFactura = lblFactura;
        this.facturacion = facturacion;
    }

    /** Combo con búsqueda por nombre o documento; "Consumidor final" queda siempre visible. */
    void configurarClientes(List<ClienteDto> clientes) {

        this.clientes = List.copyOf(clientes);

        List<ClienteDto> lista = new ArrayList<>();
        lista.add(CONSUMIDOR_FINAL);
        lista.addAll(clientes);

        ComboBoxBusqueda.configurar(cmbCliente,
                c -> c == CONSUMIDOR_FINAL
                        ? VentaDto.CONSUMIDOR_FINAL
                        : c.getNombreCompleto() + " — " + c.getDocumentoFormateado(),
                c -> c == CONSUMIDOR_FINAL
                        ? null
                        : c.getNombreCompleto() + " " + Objects.toString(c.getNumeroDocumento(), ""))
                .setAll(lista);

        cmbCliente.setValue(CONSUMIDOR_FINAL);
        cmbCliente.setVisibleRowCount(12);
        cmbCliente.setPromptText("Buscar cliente por nombre o documento...");
    }

    /**
     * Con la facturación electrónica habilitada se ofrece primero la factura
     * que corresponde al cliente (A, B o C) y es la opción por defecto; si
     * no, ticket y remito.
     *
     * @param porDefecto el de la configuración; null = factura
     */
    void configurarComprobantes(boolean facturacionHabilitada, ComprobantePorDefecto porDefecto) {

        this.facturacionHabilitada = facturacionHabilitada;
        this.preferido = Objects.requireNonNullElse(porDefecto, ComprobantePorDefecto.FACTURA);

        actualizarFactura();
        cmbTipoComprobante.setValue(comprobantePorDefecto());
    }

    /** @param alCambiarCliente se llama al elegir otro cliente, con la factura ya actualizada */
    void escuchar(Runnable alCambiarCliente) {

        cmbCliente.valueProperty().addListener((obs, o, n) -> {
            actualizarFactura();
            alCambiarCliente.run();
        });
        cmbTipoComprobante.valueProperty().addListener((obs, o, n) -> mostrarAvisoFactura());
    }

    /** @return null si es consumidor final */
    Long clienteId() {
        ClienteDto cliente = cmbCliente.getValue();
        return cliente == null || cliente == CONSUMIDOR_FINAL ? null : cliente.getId();
    }

    /**
     * @param clienteId null para consumidor final
     * @return false si no está en la lista (no cambia nada)
     */
    boolean elegir(Long clienteId) {

        ClienteDto cliente = clienteId == null ? CONSUMIDOR_FINAL : clientes.stream()
                .filter(c -> clienteId.equals(c.getId()))
                .findFirst()
                .orElse(null);

        if (cliente == null) {
            return false;
        }

        cmbCliente.setValue(cliente);
        return true;
    }

    String nombreCliente() {
        ClienteDto cliente = cmbCliente.getValue();
        return cliente == null || cliente == CONSUMIDOR_FINAL
                ? VentaDto.CONSUMIDOR_FINAL
                : cliente.getNombreCompleto();
    }

    TipoComprobante comprobante() {
        return cmbTipoComprobante.getValue();
    }

    /** Para la venta siguiente: consumidor final y el comprobante por defecto. */
    void reiniciar() {
        cmbCliente.setValue(CONSUMIDOR_FINAL);
        cmbTipoComprobante.setValue(comprobantePorDefecto());
    }

    void elegirCliente() {
        cmbCliente.getEditor().requestFocus();
    }

    void elegirComprobante() {
        cmbTipoComprobante.requestFocus();
        cmbTipoComprobante.show();
    }

    /** Recalcula la letra de la factura según el cliente elegido, conservando la elección de factura. */
    private void actualizarFactura() {

        TipoComprobante elegido = cmbTipoComprobante.getValue();

        List<TipoComprobante> tipos = new ArrayList<>();
        String problema = null;

        if (facturacionHabilitada) {
            try {
                tipos.add(facturacion.tipoFactura(clienteId()));
            } catch (BusinessException e) {
                problema = "No se puede emitir factura: " + e.getMessage();
            } catch (RuntimeException e) {
                ErroresInesperados.registrar("determinar la factura del cliente", e);
                problema = "No se pudo determinar la factura que corresponde al cliente.";
            }
        }

        tipos.addAll(List.of(TipoComprobante.delPuntoDeVenta()));
        cmbTipoComprobante.getItems().setAll(tipos);

        if (elegido != null && elegido.esFactura()) {
            elegido = tipos.get(0).esFactura() ? tipos.get(0) : TipoComprobante.TICKET;
        }

        cmbTipoComprobante.setValue(elegido);

        mostrarAvisoFactura();

        if (problema != null) {
            lblFactura.setText(problema);
            mostrar(true);
        }
    }

    /**
     * El de la configuración: la factura que corresponde al cliente (o ticket
     * si no se puede facturar), ticket o remito.
     */
    private TipoComprobante comprobantePorDefecto() {

        return switch (preferido) {
            case TICKET -> TipoComprobante.TICKET;
            case REMITO -> TipoComprobante.REMITO;
            case FACTURA -> cmbTipoComprobante.getItems().isEmpty() || !cmbTipoComprobante.getItems().get(0).esFactura()
                    ? TipoComprobante.TICKET
                    : cmbTipoComprobante.getItems().get(0);
        };
    }

    private void mostrarAvisoFactura() {

        TipoComprobante tipo = cmbTipoComprobante.getValue();
        boolean factura = tipo != null && tipo.esFactura();

        lblFactura.setText(factura ? tipo.getDescripcion() + ": al confirmar se pide el CAE a ARCA." : "");
        mostrar(factura);
    }

    private void mostrar(boolean visible) {
        lblFactura.setVisible(visible);
        lblFactura.setManaged(visible);
    }
}
