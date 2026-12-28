package org.gestionComercio.controller.venta;

import javafx.application.Platform;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.enums.ComprobantePorDefecto;
import org.gestionComercio.enums.TipoComprobante;
import org.gestionComercio.service.FacturacionElectronicaService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ClienteYComprobanteTest {

    private static final ClienteDto ANA = ClienteDto.builder().id(7L).nombre("Ana").apellido("Pérez").build();

    private final FacturacionElectronicaService facturacion = mock(FacturacionElectronicaService.class);

    private ComboBox<ClienteDto> cmbCliente;
    private ComboBox<TipoComprobante> cmbComprobante;
    private Label aviso;
    private ClienteYComprobante eleccion;

    @BeforeAll
    static void iniciarJavaFx() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException ex) {
            // Ya iniciado por otro test.
        }
    }

    @BeforeEach
    void crear() {
        when(facturacion.tipoFactura(null)).thenReturn(TipoComprobante.FACTURA_B);
        when(facturacion.tipoFactura(7L)).thenReturn(TipoComprobante.FACTURA_A);
        cmbCliente = new ComboBox<>();
        cmbComprobante = new ComboBox<>();
        aviso = new Label();
        eleccion = new ClienteYComprobante(cmbCliente, cmbComprobante, aviso, facturacion);
        eleccion.configurarClientes(List.of(ANA));
    }

    @Test
    @DisplayName("Empieza y se reinicia en consumidor final, que no es un cliente")
    void consumidorFinal() {
        eleccion.configurarComprobantes(false, null);

        assertThat(eleccion.clienteId()).isNull();
        assertThat(eleccion.nombreCliente()).isEqualTo(VentaDto.CONSUMIDOR_FINAL);

        cmbCliente.setValue(ANA);
        assertThat(eleccion.clienteId()).isEqualTo(7L);
        assertThat(eleccion.nombreCliente()).isEqualTo(ANA.getNombreCompleto());

        eleccion.reiniciar();
        assertThat(eleccion.clienteId()).isNull();
    }

    @Test
    @DisplayName("Sin facturación electrónica no se ofrecen facturas ni se consulta la letra")
    void sinFacturacion() {
        eleccion.configurarComprobantes(false, ComprobantePorDefecto.FACTURA);

        assertThat(eleccion.comprobante()).isEqualTo(TipoComprobante.TICKET);
        assertThat(cmbComprobante.getItems()).noneMatch(TipoComprobante::esFactura);
        verify(facturacion, never()).tipoFactura(any());
    }

    @Test
    @DisplayName("Al cambiar de cliente avisa con la letra de la factura ya actualizada")
    void letraSegunCliente() {
        eleccion.configurarComprobantes(true, null);
        TipoComprobante[] alAvisar = {null};
        eleccion.escuchar(() -> alAvisar[0] = eleccion.comprobante());

        assertThat(eleccion.comprobante()).isEqualTo(TipoComprobante.FACTURA_B);
        cmbCliente.setValue(ANA);

        assertThat(alAvisar[0]).isEqualTo(TipoComprobante.FACTURA_A);
        assertThat(aviso.isVisible()).isTrue();
    }

    @Test
    @DisplayName("Un remito elegido a mano se conserva al cambiar de cliente")
    void conservaLoElegido() {
        eleccion.configurarComprobantes(true, ComprobantePorDefecto.REMITO);
        eleccion.escuchar(() -> { });

        cmbCliente.setValue(ANA);

        assertThat(eleccion.comprobante()).isEqualTo(TipoComprobante.REMITO);
        assertThat(aviso.isVisible()).isFalse();
    }

    @Test
    @DisplayName("Si falla la consulta de la letra, lo informa y ofrece ticket")
    void errorInesperado() {
        eleccion.configurarComprobantes(true, null);
        eleccion.escuchar(() -> { });
        when(facturacion.tipoFactura(7L)).thenThrow(new IllegalStateException("falla"));

        cmbCliente.setValue(ANA);

        assertThat(eleccion.comprobante()).isEqualTo(TipoComprobante.TICKET);
        assertThat(aviso.getText()).startsWith("No se pudo determinar la factura");
    }
}
