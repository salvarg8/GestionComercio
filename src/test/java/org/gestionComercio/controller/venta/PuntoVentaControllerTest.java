package org.gestionComercio.controller.venta;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import org.gestionComercio.controller.facturacion.AutorizacionComprobantes;
import org.gestionComercio.controller.presupuesto.GuardarPresupuestoDialog;
import org.gestionComercio.controller.presupuesto.SalidaPresupuesto;
import org.gestionComercio.controller.venta.EsperaCobroQrDialog.Resultado;
import org.gestionComercio.controller.venta.EsperaCobroQrDialog.Salida;
import org.gestionComercio.dto.cliente.ClienteDto;
import org.gestionComercio.dto.configuracion.ConfiguracionDto;
import org.gestionComercio.dto.mercadopago.CobroQrDto;
import org.gestionComercio.dto.presupuesto.PresupuestoDto;
import org.gestionComercio.dto.presupuesto.PresupuestoParaVender;
import org.gestionComercio.dto.producto.ProductoDto;
import org.gestionComercio.dto.venta.CreditoDevolucion;
import org.gestionComercio.dto.venta.EtiquetaBalanzaDto;
import org.gestionComercio.dto.venta.VentaDto;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.EstadoCobroQr;
import org.gestionComercio.enums.EstadoPresupuesto;
import org.gestionComercio.enums.FormaPago;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.enums.TipoComprobante;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.navigation.AppView;
import org.gestionComercio.navigation.Navigator;
import org.gestionComercio.precio.PreciosLista;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.CobroQrService;
import org.gestionComercio.service.ConfiguracionService;
import org.gestionComercio.service.DevolucionService;
import org.gestionComercio.service.FacturacionElectronicaService;
import org.gestionComercio.service.PresupuestoService;
import org.gestionComercio.service.VentaService;
import org.gestionComercio.service.impl.mercadopago.RecuperacionCobrosQr;
import org.gestionComercio.service.impl.mercadopago.SeguimientoCobroQr;
import org.gestionComercio.util.dialog.Dialogs;
import org.gestionComercio.view.component.TareaEnSegundoPlano;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Carga el punto de venta con su vista y servicios simulados, y lo opera como
 * el cajero: atajos, comprobante, forma de pago y cobro con QR. Los carteles se
 * simulan (no se abre ninguna ventana).
 */
class PuntoVentaControllerTest {

    private static final ClienteDto ANA = ClienteDto.builder().id(7L).nombre("Ana").apellido("Pérez").build();

    private final VentaService ventas = mock(VentaService.class);
    private final Navigator navigator = mock(Navigator.class);
    private final FacturacionElectronicaService facturacion = mock(FacturacionElectronicaService.class);
    private final AutorizacionComprobantes autorizacion = mock(AutorizacionComprobantes.class);
    private final ConfiguracionService configuracion = mock(ConfiguracionService.class);
    private final CobroQrService cobros = mock(CobroQrService.class);
    private final RecuperacionCobrosQr recuperacion = mock(RecuperacionCobrosQr.class);

    private final PresupuestoService presupuestos = mock(PresupuestoService.class);
    private final SesionUsuario sesion = new SesionUsuario();

    private MockedStatic<Dialogs> dialogos;
    private MockedStatic<TareaEnSegundoPlano> tareas;
    private Map<String, Object> vista;
    private Parent raiz;
    private PuntoVentaController controlador;

    @BeforeAll
    static void iniciarJavaFx() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException ex) {
            // Ya iniciado por otro test.
        }
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void simular() throws Exception {

        when(configuracion.vigente()).thenReturn(ConfiguracionDto.porDefecto());
        when(ventas.tieneCajaAbierta()).thenReturn(true);
        when(ventas.estadoEfectivoCaja()).thenReturn(Optional.empty());
        when(ventas.listarClientes()).thenReturn(List.of(ANA));
        when(ventas.preciosDelCliente(any())).thenReturn(PreciosLista.SIN_LISTA);
        when(ventas.verificarStock(any())).thenReturn(List.of());
        when(ventas.buscarProductoPorCodigo("P1")).thenReturn(Optional.of(ProductoDto.builder()
                .id(1L).codigo("P1").nombre("Yerba").unidadMedida(UnidadMedida.UNIDAD).manejaStock(true)
                .stock(new BigDecimal("50")).precioVenta(new BigDecimal("100")).build()));
        when(ventas.registrar(any())).thenReturn(VentaDto.builder().id(1L).numeroComprobante(9L)
                .tipoComprobante(TipoComprobante.TICKET).total(new BigDecimal("100")).build());

        // Las simulaciones de métodos estáticos valen sólo en el hilo que las crea.
        enFx(() -> {
            dialogos = mockStatic(Dialogs.class);
            tareas = mockStatic(TareaEnSegundoPlano.class);
            tareas.when(() -> TareaEnSegundoPlano.ejecutar(anyString(), any(), any(), any())).thenAnswer(i -> {
                Object resultado;
                try {
                    resultado = ((Callable<Object>) i.getArgument(1)).call();
                } catch (Exception e) {
                    ((Consumer<Throwable>) i.getArgument(3)).accept(e);
                    return null;
                }
                ((Consumer<Object>) i.getArgument(2)).accept(resultado);
                return null;
            });
        });
    }

    @AfterEach
    void cerrar() throws Exception {
        enFx(() -> {
            tareas.close();
            dialogos.close();
        });
    }

    // ------------------------------------------------------------------
    // Inicio y atajos
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Al abrir queda en efectivo, con ticket, consumidor final y sin poder confirmar")
    void inicio() throws Exception {
        abrir();

        enFx(() -> {
            assertThat(formaPago().getValue().formaPago()).isEqualTo(FormaPago.EFECTIVO);
            assertThat(comprobante().getValue()).isEqualTo(TipoComprobante.TICKET);
            assertThat(cliente().getValue().getNombre()).isEqualTo(VentaDto.CONSUMIDOR_FINAL);
            assertThat(confirmar().getText()).isEqualTo("Registrar venta en efectivo  (F12)");
            assertThat(confirmar().isDisabled()).isTrue();
        });
    }

    @Test
    @DisplayName("Escanear una etiqueta de balanza agrega el producto con su cantidad, sin preguntar nada")
    void etiquetaDeBalanza() throws Exception {
        ProductoDto queso = ProductoDto.builder().id(2L).codigo("Q").nombre("Queso")
                .unidadMedida(UnidadMedida.KILOGRAMO).manejaStock(false).precioVenta(new BigDecimal("8990")).build();
        when(ventas.leerEtiquetaBalanza("2100125012504")).thenReturn(Optional.of(
                new EtiquetaBalanzaDto(queso, new BigDecimal("0.137"), new BigDecimal("1234"))));
        abrir();

        enFx(() -> {
            texto("txtBuscar").setText("2100125012504");
            texto("txtBuscar").fireEvent(new ActionEvent());
            assertThat(carrito().getItems()).hasSize(1);
            assertThat(etiqueta("lblTotal").getText()).contains("1.234,00");
            assertThat(texto("txtBuscar").getText()).isEmpty();
        });
        verify(ventas, never()).buscarProductos(anyString());
    }

    @Test
    @DisplayName("Una etiqueta de balanza que no sirve muestra el aviso y no agrega nada")
    void etiquetaDeBalanzaInvalida() throws Exception {
        when(ventas.leerEtiquetaBalanza("2100125012504")).thenThrow(new BusinessException("No es de ningún producto."));
        abrir();

        enFx(() -> {
            texto("txtBuscar").setText("2100125012504");
            texto("txtBuscar").fireEvent(new ActionEvent());
            assertThat(carrito().getItems()).isEmpty();
        });
        verify(ventas, never()).buscarProductos(anyString());
    }

    @Test
    @DisplayName("Los atajos llevan a cada parte de la venta")
    void atajos() throws Exception {
        abrir();

        tecla(KeyCode.F6);
        enFx(() -> assertThat(conFoco()).isSameAs(texto("txtDescuento")));

        tecla(KeyCode.F7);
        enFx(() -> assertThat(conFoco()).isSameAs(texto("txtPagaCon")));

        tecla(KeyCode.F2);
        enFx(() -> assertThat(conFoco()).isSameAs(texto("txtBuscar")));

        tecla(KeyCode.F5);
        enFx(() -> {
            assertThat(conFoco()).isSameAs(formaPago());
            assertThat(formaPago().isShowing()).isTrue();
        });

        tecla(KeyCode.F9);
        enFx(() -> {
            assertThat(conFoco()).isSameAs(comprobante());
            assertThat(comprobante().isShowing()).isTrue();
        });
    }

    @Test
    @DisplayName("F4 lleva al buscador de clientes")
    void atajoCliente() throws Exception {
        abrir();
        enFx(() -> raiz.applyCss());

        tecla(KeyCode.F4);
        enFx(() -> assertThat(conFoco()).isIn(cliente(), cliente().getEditor()));
    }

    @Test
    @DisplayName("F3 edita la cantidad del último producto y F8 vacía la venta si se confirma")
    void cantidadYVaciar() throws Exception {
        abrir();
        agregarProducto();

        tecla(KeyCode.F3);
        enFx(() -> assertThat(carrito().getEditingCell()).isNotNull());

        tecla(KeyCode.F8);
        enFx(() -> assertThat(carrito().getItems()).hasSize(1));

        enFx(() -> dialogos.when(() -> Dialogs.confirmar(eq("Vaciar venta"), anyString())).thenReturn(true));
        tecla(KeyCode.F8);
        enFx(() -> assertThat(carrito().getItems()).isEmpty());
    }

    // ------------------------------------------------------------------
    // Comprobante y cliente
    // ------------------------------------------------------------------

    @Test
    @DisplayName("La letra de la factura sigue al cliente, y la venta siguiente vuelve al comprobante por defecto")
    void facturaSegunCliente() throws Exception {
        when(facturacion.estaHabilitada()).thenReturn(true);
        when(facturacion.tipoFactura(null)).thenReturn(TipoComprobante.FACTURA_B);
        when(facturacion.tipoFactura(7L)).thenReturn(TipoComprobante.FACTURA_A);
        abrir();

        enFx(() -> {
            assertThat(comprobante().getValue()).isEqualTo(TipoComprobante.FACTURA_B);
            cliente().setValue(ANA);
            assertThat(comprobante().getValue()).isEqualTo(TipoComprobante.FACTURA_A);
            assertThat(etiqueta("lblFactura").getText()).contains("al confirmar se pide el CAE");
            comprobante().setValue(TipoComprobante.REMITO);
            assertThat(etiqueta("lblFactura").isVisible()).isFalse();
        });

        tecla(KeyCode.F8);
        enFx(() -> {
            assertThat(cliente().getValue().getNombre()).isEqualTo(VentaDto.CONSUMIDOR_FINAL);
            assertThat(comprobante().getValue()).isEqualTo(TipoComprobante.FACTURA_B);
        });
    }

    @Test
    @DisplayName("Si no se puede facturar al cliente, lo dice y pasa a ticket")
    void clienteSinFactura() throws Exception {
        when(facturacion.estaHabilitada()).thenReturn(true);
        when(facturacion.tipoFactura(null)).thenReturn(TipoComprobante.FACTURA_B);
        when(facturacion.tipoFactura(7L)).thenThrow(new BusinessException("falta el CUIT."));
        abrir();

        enFx(() -> {
            cliente().setValue(ANA);
            assertThat(comprobante().getValue()).isEqualTo(TipoComprobante.TICKET);
            assertThat(etiqueta("lblFactura").getText()).isEqualTo("No se puede emitir factura: falta el CUIT.");
            assertThat(etiqueta("lblFactura").isVisible()).isTrue();
        });
    }

    // ------------------------------------------------------------------
    // Forma de pago y confirmación
    // ------------------------------------------------------------------

    @Test
    @DisplayName("En efectivo descuenta, calcula el vuelto y registra la venta con lo elegido")
    void ventaEnEfectivo() throws Exception {
        abrir();
        agregarProducto();

        enFx(() -> {
            cliente().setValue(ANA);
            texto("txtDescuento").setText("10");
            texto("txtPagaCon").setText("200");
            assertThat(etiqueta("lblTotal").getText()).isEqualTo(VentaFormato.importe(new BigDecimal("90")));
            assertThat(etiqueta("lblVuelto").getText()).isEqualTo(VentaFormato.importe(new BigDecimal("110")));
            aceptar("Confirmar venta");
        });

        tecla(KeyCode.F12);

        ArgumentCaptor<VentaDto> pedido = ArgumentCaptor.forClass(VentaDto.class);
        verify(ventas).registrar(pedido.capture());
        assertThat(pedido.getValue().getFormaPago()).isEqualTo(FormaPago.EFECTIVO);
        assertThat(pedido.getValue().getClienteId()).isEqualTo(7L);
        assertThat(pedido.getValue().getTipoComprobante()).isEqualTo(TipoComprobante.TICKET);
        assertThat(pedido.getValue().getDescuento()).isEqualByComparingTo("10");
        assertThat(pedido.getValue().getDetalles()).hasSize(1);

        enFx(() -> {
            dialogos.verify(() -> Dialogs.confirmar(eq("Confirmar venta"),
                    contains("Forma de pago: Efectivo\nProductos: 1\nDescuento: "),
                    eq("Registrar venta en efectivo"), eq(false)));
            dialogos.verify(() -> Dialogs.confirmar(eq("Venta registrada"), contains("Vuelto: "),
                    eq("Imprimir"), eq(false)));
            assertThat(carrito().getItems()).isEmpty();
            assertThat(texto("txtDescuento").getText()).isEmpty();
            assertThat(cliente().getValue().getNombre()).isEqualTo(VentaDto.CONSUMIDOR_FINAL);
        });
    }

    @Test
    @DisplayName("Al elegir un cliente con lista de precios se recalcula el carrito y se muestra la lista")
    void clienteConLista() throws Exception {
        when(ventas.preciosDelCliente(7L)).thenReturn(
                new PreciosLista("Mayorista", new BigDecimal("-20"), null, Map.of()));
        abrir();
        agregarProducto();

        enFx(() -> {
            assertThat(etiqueta("lblListaPrecios").isVisible()).isFalse();

            cliente().setValue(ANA);
            assertThat(etiqueta("lblTotal").getText()).isEqualTo(VentaFormato.importe(new BigDecimal("80")));
            assertThat(etiqueta("lblListaPrecios").getText()).isEqualTo("Lista de precios: Mayorista");
            assertThat(etiqueta("lblListaPrecios").isVisible()).isTrue();

            cliente().setValue(cliente().getItems().get(0));
            assertThat(etiqueta("lblTotal").getText()).isEqualTo(VentaFormato.importe(new BigDecimal("100")));
            assertThat(etiqueta("lblListaPrecios").isVisible()).isFalse();
        });
    }

    private PresupuestoDto presupuesto(EstadoPresupuesto estado) {
        return new PresupuestoDto(12L, LocalDateTime.now(), LocalDate.now(), 7L, "Pérez, Ana", null, "Ana",
                new BigDecimal("160"), new BigDecimal("10"), new BigDecimal("150"), null, estado, null, null,
                null, null, null, List.of());
    }

    private void prepararPresupuesto(EstadoPresupuesto estado, PreciosLista precios) {
        ProductoDto yerba = ventas.buscarProductoPorCodigo("P1").orElseThrow();
        when(presupuestos.paraVender(12L)).thenReturn(new PresupuestoParaVender(presupuesto(estado),
                List.of(new PresupuestoParaVender.Renglon(yerba, new BigDecimal("2"))), List.of()));
        when(ventas.preciosDelPresupuesto(7L, 12L)).thenReturn(precios);
    }

    @Test
    @DisplayName("Convertir un presupuesto vigente carga su cliente, precios y descuento, y la venta queda con él")
    void convertirPresupuesto() throws Exception {
        prepararPresupuesto(EstadoPresupuesto.PENDIENTE, PreciosLista.SIN_LISTA.conPresupuesto(Map.of(1L,
                new PreciosLista.Presupuestado(new BigDecimal("2"), new BigDecimal("80"), new BigDecimal("160"),
                        BigDecimal.ZERO, null))));
        abrir();
        enFx(() -> {
            aceptar("Confirmar venta");
            controlador.setData(AperturaPuntoVenta.convertir(12L));

            assertThat(cliente().getValue()).isEqualTo(ANA);
            assertThat(etiqueta("lblTotal").getText()).isEqualTo(VentaFormato.importe(new BigDecimal("150")));
            assertThat(etiqueta("lblPresupuesto").getText()).contains("00000012", "se respetan sus precios");

            presionar(KeyCode.F12);

            ArgumentCaptor<VentaDto> pedido = ArgumentCaptor.forClass(VentaDto.class);
            verify(ventas).registrar(pedido.capture());
            assertThat(pedido.getValue().getPresupuestoId()).isEqualTo(12L);
            assertThat(pedido.getValue().getDetalles().get(0).getPrecioUnitario()).isEqualByComparingTo("80");
            assertThat(etiqueta("lblPresupuesto").isVisible()).isFalse();
        });

        // La venta siguiente no hereda los precios del presupuesto.
        agregarProducto();
        enFx(() -> assertThat(etiqueta("lblTotal").getText())
                .isEqualTo(VentaFormato.importe(new BigDecimal("100"))));
    }

    @Test
    @DisplayName("Un presupuesto vencido avisa y se carga con los precios actuales, sin su descuento")
    void convertirVencido() throws Exception {
        prepararPresupuesto(EstadoPresupuesto.VENCIDO, PreciosLista.SIN_LISTA);
        abrir();
        enFx(() -> {
            controlador.setData(AperturaPuntoVenta.convertir(12L));

            assertThat(etiqueta("lblTotal").getText()).isEqualTo(VentaFormato.importe(new BigDecimal("200")));
            assertThat(etiqueta("lblPresupuesto").getText()).contains("vencido");
            dialogos.verify(() -> Dialogs.lista(eq(Dialogs.Tipo.ADVERTENCIA), anyString(), anyString(), any()));
        });
    }

    @Test
    @DisplayName("Sin caja abierta se puede armar y guardar un presupuesto, pero no vender")
    void presupuestoSinCaja() throws Exception {
        when(ventas.tieneCajaAbierta()).thenReturn(false);
        sesion.iniciarSesion(new Usuario(), EnumSet.of(PermisoCodigo.PRESUPUESTO_CREAR));
        abrir();
        enFx(() -> {
            assertThat(((Node) vista.get("panelVenta")).isVisible()).isFalse();
            controlador.setData(AperturaPuntoVenta.nuevoPresupuesto());
            assertThat(((Node) vista.get("panelVenta")).isVisible()).isTrue();
        });
        agregarProducto();
        enFx(() -> {
            assertThat(confirmar().isDisabled()).isTrue();
            presionar(KeyCode.F12);

            try (MockedConstruction<GuardarPresupuestoDialog> ventana = mockConstruction(
                    GuardarPresupuestoDialog.class, (dialogo, contexto) -> when(dialogo.mostrar())
                            .thenReturn(Optional.of(presupuesto(EstadoPresupuesto.PENDIENTE))))) {
                presionar(KeyCode.F11);
                assertThat(ventana.constructed()).hasSize(1);
            }

            assertThat(carrito().getItems()).isEmpty();
        });
        verify(ventas, never()).registrar(any());
    }

    @Test
    @DisplayName("Con otra forma de pago se oculta el efectivo; un descuento inválido impide confirmar")
    void sinEfectivo() throws Exception {
        abrir();
        agregarProducto();

        enFx(() -> {
            elegir(FormaPago.TRANSFERENCIA);
            assertThat(((GridPane) vista.get("panelEfectivo")).isVisible()).isFalse();
            assertThat(confirmar().isDisabled()).isFalse();

            texto("txtDescuento").setText("500");
            assertThat(etiqueta("lblError").getText()).isNotEmpty();
            assertThat(confirmar().isDisabled()).isTrue();
        });
    }

    @Test
    @DisplayName("Cuenta corriente exige cliente: avisa y lleva a elegirlo")
    void cuentaCorriente() throws Exception {
        abrir();
        agregarProducto();

        enFx(() -> {
            raiz.applyCss();
            elegir(FormaPago.CUENTA_CORRIENTE);
            assertThat(etiqueta("lblError").getText()).contains("elija el cliente (F4)");
            assertThat(confirmar().isDisabled()).isTrue();
        });

        tecla(KeyCode.F12);
        enFx(() -> {
            assertThat(conFoco()).isIn(cliente(), cliente().getEditor());
            cliente().setValue(ANA);
            assertThat(etiqueta("lblError").getText()).isEmpty();
            assertThat(confirmar().getText()).isEqualTo("Cargar a cuenta corriente  (F12)");
            assertThat(confirmar().isDisabled()).isFalse();
        });
        verify(ventas, never()).registrar(any());
    }

    @Test
    @DisplayName("F10 combina formas de pago: registra los pagos cargados y cancelar no registra nada")
    void pagoCombinado() throws Exception {
        abrir();
        agregarProducto();

        PagosCombinados pagos = new PagosCombinados(new BigDecimal("100"));
        pagos.agregar(FormaPago.EFECTIVO, "40");
        pagos.agregar(FormaPago.TRANSFERENCIA, "");
        pagos.recibir("50");

        combinar(Optional.empty());
        verify(ventas, never()).registrar(any());
        enFx(() -> assertThat(carrito().getItems()).hasSize(1));

        combinar(Optional.of(pagos));

        ArgumentCaptor<VentaDto> pedido = ArgumentCaptor.forClass(VentaDto.class);
        verify(ventas).registrar(pedido.capture());
        assertThat(pedido.getValue().getFormaPago()).isNull();
        assertThat(pedido.getValue().getPagos()).isEqualTo(pagos.pagos());
        enFx(() -> {
            assertThat(carrito().getItems()).isEmpty();
            dialogos.verify(() -> Dialogs.confirmar(eq("Venta registrada"),
                    contains("Vuelto: " + VentaFormato.importe(BigDecimal.TEN)), eq("Imprimir"), eq(false)));
        });
    }

    @Test
    @DisplayName("Con el crédito de un cambio, confirmar abre los pagos con ese crédito; después de vender se olvida")
    void cambio() throws Exception {

        CreditoDevolucion credito = new CreditoDevolucion(7L, new BigDecimal("100.00"), "Consumidor final");
        PagosCombinados pagos = new PagosCombinados(new BigDecimal("100.00"));
        pagos.usarCredito(credito);

        abrir();
        enFx(() -> {
            controlador.setData(AperturaPuntoVenta.conCredito(credito));
            assertThat(etiqueta("lblCredito").isVisible()).isTrue();
            assertThat(etiqueta("lblCredito").getText()).contains("devolución N° 7");
        });
        agregarProducto();

        enFx(() -> {
            try (MockedConstruction<PagoCombinadoDialog> ventana = mockConstruction(PagoCombinadoDialog.class,
                    (dialogo, contexto) -> {
                        assertThat(contexto.arguments().get(2)).isEqualTo(credito);
                        when(dialogo.mostrar()).thenReturn(Optional.of(pagos));
                    })) {
                presionar(KeyCode.F12);
                assertThat(ventana.constructed()).hasSize(1);
            }
        });

        ArgumentCaptor<VentaDto> pedido = ArgumentCaptor.forClass(VentaDto.class);
        verify(ventas).registrar(pedido.capture());
        assertThat(pedido.getValue().getPagos()).isEqualTo(pagos.pagos());
        enFx(() -> assertThat(etiqueta("lblCredito").isVisible()).isFalse());
    }

    private void combinar(Optional<PagosCombinados> pagos) throws Exception {
        enFx(() -> {
            try (MockedConstruction<PagoCombinadoDialog> ventana = mockConstruction(PagoCombinadoDialog.class,
                    (dialogo, contexto) -> when(dialogo.mostrar()).thenReturn(pagos))) {
                presionar(KeyCode.F10);
                assertThat(ventana.constructed()).hasSize(1);
            }
        });
    }

    // ------------------------------------------------------------------
    // Cobro con QR
    // ------------------------------------------------------------------

    @Test
    @DisplayName("QR acreditado: registra la venta del cobro y queda lista la siguiente")
    void qrAcreditado() throws Exception {
        CobroQrDto cobro = abrirConQr(EstadoCobroQr.ACREDITADO);
        when(ventas.registrarCobroQr(5L)).thenReturn(VentaDto.builder().id(1L).numeroComprobante(9L)
                .tipoComprobante(TipoComprobante.TICKET).total(new BigDecimal("100")).build());

        cobrarConQr(Resultado.ACREDITADO, cobro);

        verify(ventas).registrarCobroQr(5L);
        verify(ventas, never()).registrar(any());
        enFx(() -> {
            assertThat(carrito().getItems()).isEmpty();
            dialogos.verify(() -> Dialogs.confirmar(eq("Venta registrada"),
                    contains("Mercado Pago acreditó el pago."), eq("Imprimir"), eq(false)));
        });
    }

    @Test
    @DisplayName("QR sin pago: no registra, conserva los productos y pide elegir otra forma de pago")
    void qrDescartado() throws Exception {
        CobroQrDto cobro = abrirConQr(EstadoCobroQr.CANCELADO);

        cobrarConQr(Resultado.DESCARTADO, cobro);

        verify(ventas, never()).registrarCobroQr(any());
        enFx(() -> {
            assertThat(carrito().getItems()).hasSize(1);
            assertThat(formaPago().getValue()).isNull();
            assertThat(formaPago().isShowing()).isTrue();
            assertThat(confirmar().getText()).isEqualTo("Elija la forma de pago  (F5)");
            assertThat(etiqueta("lblError").getText()).contains("Elija la forma de pago (F5)");
        });
    }

    @Test
    @DisplayName("QR pendiente: al confirmar de nuevo ofrece retomarlo, y cancelar no cobra otra vez")
    void qrPendiente() throws Exception {
        CobroQrDto cobro = abrirConQr(EstadoCobroQr.ESPERANDO_PAGO);
        when(cobros.obtener(5L)).thenReturn(cobro);
        cobrarConQr(Resultado.PENDIENTE, cobro);

        Alert aviso = mock(Alert.class);
        when(aviso.showAndWait()).thenReturn(Optional.empty());
        enFx(() -> dialogos.when(() -> Dialogs.crear(any(), eq("Cobro con QR sin resolver"), any(), any(), any(),
                any())).thenReturn(aviso));
        tecla(KeyCode.F12);

        verify(aviso).showAndWait();
        verify(cobros).iniciar(any());

        tecla(KeyCode.F8);
        enFx(() -> dialogos.verify(() -> Dialogs.confirmar(eq("Vaciar venta"),
                contains("(referencia REF5) sigue sin resolver"))));
    }

    @Test
    @DisplayName("QR pendiente que ya se registró desde otra PC: lo informa y no vuelve a cobrar")
    void qrResueltoEnOtraPc() throws Exception {
        CobroQrDto cobro = abrirConQr(EstadoCobroQr.ESPERANDO_PAGO);
        cobrarConQr(Resultado.PENDIENTE, cobro);
        when(cobros.obtener(5L)).thenReturn(CobroQrDto.builder().id(5L).referencia("REF5").ventaId(33L)
                .estado(EstadoCobroQr.ACREDITADO).importe(new BigDecimal("100")).build());

        tecla(KeyCode.F12);

        verify(cobros).iniciar(any());
        enFx(() -> dialogos.verify(() -> Dialogs.informacion(anyString(), contains("ya se registró"))));
    }

    @Test
    @DisplayName("QR acreditado cuya venta no se pudo registrar: avisa que no se cobre de nuevo y conserva la venta")
    void qrAcreditadoSinVenta() throws Exception {
        CobroQrDto cobro = abrirConQr(EstadoCobroQr.ACREDITADO);
        when(ventas.registrarCobroQr(5L)).thenThrow(new BusinessException("la caja está cerrada."));

        cobrarConQr(Resultado.ACREDITADO, cobro);

        enFx(() -> {
            assertThat(carrito().getItems()).hasSize(1);
            dialogos.verify(() -> Dialogs.error(eq("Pago acreditado sin venta"),
                    contains("No vuelva a cobrarle al cliente")));
        });
    }

    @Test
    @DisplayName("Si no se puede crear el cobro con QR, vuelve a mirar la caja y conserva la venta")
    void qrNoSeCrea() throws Exception {
        abrirConQr(EstadoCobroQr.ERROR);
        when(cobros.iniciar(any())).thenThrow(new BusinessException("Mercado Pago no responde."));
        enFx(() -> aceptar("Cobrar con QR"));

        tecla(KeyCode.F12);

        verify(ventas, times(2)).tieneCajaAbierta();
        enFx(() -> {
            tareas.verify(() -> TareaEnSegundoPlano.mostrarError(any(BusinessException.class)));
            assertThat(carrito().getItems()).hasSize(1);
        });
    }

    /** Abre la pantalla con cobro con QR elegido, un producto cargado y el cobro que va a crear el servicio. */
    private CobroQrDto abrirConQr(EstadoCobroQr estado) throws Exception {
        CobroQrDto cobro = CobroQrDto.builder().id(5L).referencia("REF5").estado(estado)
                .importe(new BigDecimal("100")).build();
        when(cobros.disponible()).thenReturn(true);
        when(cobros.iniciar(any())).thenReturn(cobro);
        abrir();
        agregarProducto();
        enFx(() -> {
            elegir(FormaPago.MERCADO_PAGO);
            assertThat(confirmar().getText()).isEqualTo("Cobrar con QR  (F12)");
        });
        return cobro;
    }

    private void cobrarConQr(Resultado resultado, CobroQrDto cobro) throws Exception {
        enFx(() -> {
            aceptar("Cobrar con QR");
            try (MockedConstruction<EsperaCobroQrDialog> espera = mockConstruction(EsperaCobroQrDialog.class,
                    (dialogo, contexto) -> when(dialogo.mostrar()).thenReturn(new Salida(resultado, cobro)))) {
                presionar(KeyCode.F12);
                assertThat(espera.constructed()).hasSize(1);
            }
        });
        verify(recuperacion, atLeastOnce()).refrescar();
    }

    // ------------------------------------------------------------------
    // Ayudas
    // ------------------------------------------------------------------

    private void abrir() throws Exception {
        enFx(() -> {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(AppView.PUNTO_VENTA.getFxml()));
            loader.setControllerFactory(tipo -> new PuntoVentaController(ventas, navigator,
                    mock(ImpresionComprobante.class), facturacion, autorizacion, configuracion, cobros,
                    mock(SeguimientoCobroQr.class), recuperacion, sesion,
                    mock(DevolucionService.class), presupuestos, mock(SalidaPresupuesto.class)));
            raiz = loader.load();
            controlador = loader.getController();
            new Scene(raiz);
            vista = loader.getNamespace();
        });
        // Lo que la pantalla dejó para después (el foco en la búsqueda).
        enFx(() -> { });
    }

    private void agregarProducto() throws Exception {
        enFx(() -> {
            texto("txtBuscar").setText("P1");
            texto("txtBuscar").fireEvent(new ActionEvent());
            assertThat(carrito().getItems()).hasSize(1);
        });
    }

    private void aceptar(String titulo) {
        dialogos.when(() -> Dialogs.confirmar(eq(titulo), anyString(), anyString(), anyBoolean())).thenReturn(true);
    }

    private void elegir(FormaPago forma) {
        formaPago().setValue(formaPago().getItems().stream()
                .filter(o -> o.formaPago() == forma).findFirst().orElseThrow());
    }

    private void tecla(KeyCode codigo) throws Exception {
        enFx(() -> presionar(codigo));
    }

    private void presionar(KeyCode codigo) {
        raiz.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", codigo, false, false, false, false));
    }

    @SuppressWarnings("unchecked")
    private ComboBox<OpcionPago> formaPago() {
        return (ComboBox<OpcionPago>) vista.get("cmbFormaPago");
    }

    @SuppressWarnings("unchecked")
    private ComboBox<TipoComprobante> comprobante() {
        return (ComboBox<TipoComprobante>) vista.get("cmbTipoComprobante");
    }

    @SuppressWarnings("unchecked")
    private ComboBox<ClienteDto> cliente() {
        return (ComboBox<ClienteDto>) vista.get("cmbCliente");
    }

    /** El control que recibiría el teclado: sin ventana abierta, isFocused() es siempre falso. */
    private Node conFoco() {
        return raiz.getScene().getFocusOwner();
    }

    private TableView<?> carrito() {
        return (TableView<?>) vista.get("tblCarrito");
    }

    private TextField texto(String id) {
        return (TextField) vista.get(id);
    }

    private Label etiqueta(String id) {
        return (Label) vista.get(id);
    }

    private Button confirmar() {
        return (Button) vista.get("btnConfirmar");
    }

    @FunctionalInterface
    private interface Accion {
        void ejecutar() throws Exception;
    }

    /** Ejecuta en el hilo de la interfaz y espera; lo que falle ahí hace fallar el test. */
    private static void enFx(Accion accion) throws Exception {

        CompletableFuture<Void> fin = new CompletableFuture<>();

        Platform.runLater(() -> {
            try {
                accion.ejecutar();
                fin.complete(null);
            } catch (Throwable e) {
                fin.completeExceptionally(e);
            }
        });

        fin.get(30, TimeUnit.SECONDS);
    }
}
