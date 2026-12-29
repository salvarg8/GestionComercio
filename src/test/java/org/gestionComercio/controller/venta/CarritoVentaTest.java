package org.gestionComercio.controller.venta;

import org.gestionComercio.controller.venta.CarritoVenta.Cobro;
import org.gestionComercio.controller.venta.CarritoVenta.Renglon;
import org.gestionComercio.dto.producto.ProductoDto;
import org.gestionComercio.dto.venta.DetalleVentaDto;
import org.gestionComercio.dto.venta.EtiquetaBalanzaDto;
import org.gestionComercio.enums.Redondeo;
import org.gestionComercio.enums.TipoPromocion;
import org.gestionComercio.enums.UnidadMedida;
import org.gestionComercio.precio.PreciosLista;
import org.gestionComercio.promocion.ReglaPromocion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CarritoVentaTest {

    private final CarritoVenta carrito = new CarritoVenta();

    private static ProductoDto producto(Long id, String precio, String stock, UnidadMedida unidad) {
        return ProductoDto.builder()
                .id(id).codigo("P" + id).nombre("Producto " + id)
                .precioVenta(new BigDecimal(precio))
                .stock(new BigDecimal(stock))
                .manejaStock(true)
                .permiteStockNegativo(false)
                .unidadMedida(unidad)
                .build();
    }

    private static BigDecimal bd(String valor) {
        return new BigDecimal(valor);
    }

    // ------------------------------------------------------------------
    // Renglones
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Agregar el mismo producto suma la cantidad a su renglón")
    void agregarMismoProductoSuma() {
        ProductoDto gaseosa = producto(1L, "1500", "10", UnidadMedida.UNIDAD);

        Renglon primero = carrito.agregar(gaseosa, bd("2"));
        Renglon segundo = carrito.agregar(gaseosa, bd("3"));

        assertThat(segundo).isSameAs(primero);
        assertThat(carrito.getRenglones()).hasSize(1);
        assertThat(primero.getCantidad()).isEqualByComparingTo("5");
        assertThat(primero.getSubtotal()).isEqualByComparingTo("7500");
    }

    @Test
    @DisplayName("La promoción se aplica y se quita sola al cambiar la cantidad")
    void promocionSegunCantidad() {
        carrito.setPromociones(List.of(new ReglaPromocion(1L, "3x2", TipoPromocion.LLEVA_PAGA, null, 3, 2,
                1L, null, null)));
        Renglon renglon = carrito.agregar(producto(1L, "1000", "10", UnidadMedida.UNIDAD), bd("2"));
        assertThat(renglon.importe().promocion()).isNull();

        carrito.sumar(renglon, BigDecimal.ONE);
        assertThat(renglon.importe().promocion()).isEqualTo("3x2");
        assertThat(carrito.subtotal()).isEqualByComparingTo("2000");
        assertThat(carrito.ahorro()).isEqualByComparingTo("1000");
        assertThat(carrito.toDetalles().get(0).getDescuentoPromocion()).isEqualByComparingTo("1000");

        carrito.sumar(renglon, BigDecimal.ONE.negate());
        assertThat(carrito.subtotal()).isEqualByComparingTo("2000");
        assertThat(carrito.ahorro()).isZero();
    }

    @Test
    @DisplayName("Al cambiar de cliente se recalculan los precios ya cargados, y al volver quedan como estaban")
    void listaDelCliente() {
        ProductoDto gaseosa = producto(1L, "1000", "10", UnidadMedida.UNIDAD);
        ProductoDto queso = producto(2L, "8000", "10", UnidadMedida.KILOGRAMO);
        carrito.agregar(gaseosa, bd("2"));
        carrito.agregar(new EtiquetaBalanzaDto(queso, bd("0.500"), bd("4001")));

        carrito.setPrecios(new PreciosLista("Mayorista", bd("-10"), Redondeo.SIN_REDONDEO, Map.of(1L, bd("700"))));
        assertThat(carrito.subtotal()).isEqualByComparingTo("5000");
        assertThat(carrito.precioDe(gaseosa)).isEqualByComparingTo("700");
        assertThat(carrito.toDetalles()).extracting(DetalleVentaDto::getPrecioUnitario)
                .usingElementComparator(BigDecimal::compareTo).containsExactly(bd("700"), bd("7200"));

        carrito.setPrecios(PreciosLista.SIN_LISTA);
        assertThat(carrito.subtotal()).isEqualByComparingTo("6001");
    }

    @Test
    @DisplayName("Una etiqueta con peso suma al renglón; cada una con importe es un renglón que vale ese importe")
    void etiquetasDeBalanza() {
        ProductoDto queso = producto(2L, "8990", "0.5", UnidadMedida.KILOGRAMO);

        carrito.agregar(new EtiquetaBalanzaDto(queso, bd("0.200"), null));
        carrito.agregar(new EtiquetaBalanzaDto(queso, bd("0.100"), null));
        assertThat(carrito.getRenglones()).hasSize(1);

        Renglon etiqueta = carrito.agregar(new EtiquetaBalanzaDto(queso, bd("0.137"), bd("1234")));
        carrito.agregar(new EtiquetaBalanzaDto(queso, bd("0.137"), bd("1234")));

        assertThat(carrito.getRenglones()).hasSize(3);
        assertThat(etiqueta.getSubtotal()).isEqualByComparingTo("1234");
        assertThat(carrito.toDetalles().get(0).getImporteEtiqueta()).isNull();
        assertThat(carrito.toDetalles().get(1).getImporteEtiqueta()).isEqualByComparingTo("1234");

        // Entre los tres suman 0,574 kg: el aviso de stock es uno solo.
        assertThat(etiqueta.superaStock()).isTrue();
        assertThat(etiqueta.cantidadEnVenta()).isEqualByComparingTo("0.574");
        assertThat(carrito.sinStockSuficiente()).hasSize(1);

        // Agregar a mano no toca los renglones de las etiquetas.
        carrito.agregar(queso, bd("0.1"));
        assertThat(carrito.getRenglones().get(0).getCantidad()).isEqualByComparingTo("0.4");

        // Al corregir la cantidad vale cantidad × precio; si no cambia, sigue el importe.
        carrito.cambiarCantidad(etiqueta, bd("0.1370"));
        assertThat(etiqueta.getSubtotal()).isEqualByComparingTo("1234");
        carrito.cambiarCantidad(etiqueta, bd("0.2"));
        assertThat(etiqueta.getSubtotal()).isEqualByComparingTo("1798");
    }

    @Test
    @DisplayName("El subtotal del renglón se redondea a dos decimales como en el servicio")
    void subtotalRedondeado() {
        ProductoDto queso = producto(2L, "7999.99", "10", UnidadMedida.KILOGRAMO);

        Renglon renglon = carrito.agregar(queso, bd("0.333"));

        // 0,333 × 7999,99 = 2663,99667 → 2664,00
        assertThat(renglon.getSubtotal()).isEqualByComparingTo("2664.00");
    }

    @Test
    @DisplayName("Rechaza cantidades inválidas sin modificar el carrito")
    void cantidadesInvalidas() {
        ProductoDto gaseosa = producto(1L, "1500", "10", UnidadMedida.UNIDAD);
        ProductoDto queso = producto(2L, "8000", "10", UnidadMedida.KILOGRAMO);

        assertThatThrownBy(() -> carrito.agregar(gaseosa, bd("0"))).hasMessageContaining("mayor que cero");
        assertThatThrownBy(() -> carrito.agregar(gaseosa, bd("1.5"))).hasMessageContaining("número entero");
        assertThatThrownBy(() -> carrito.agregar(queso, bd("0.1234"))).hasMessageContaining("decimales");
        assertThatThrownBy(() -> carrito.agregar(gaseosa, null)).hasMessageContaining("cantidad");

        assertThat(carrito.estaVacio()).isTrue();
    }

    @Test
    @DisplayName("cambiarCantidad() valida y reemplaza; sumar() no baja de uno")
    void cambiarYSumar() {
        Renglon renglon = carrito.agregar(producto(1L, "100", "10", UnidadMedida.UNIDAD), bd("1"));

        carrito.cambiarCantidad(renglon, bd("4"));
        assertThat(renglon.getCantidad()).isEqualByComparingTo("4");

        assertThatThrownBy(() -> carrito.cambiarCantidad(renglon, bd("-1"))).isInstanceOf(IllegalArgumentException.class);
        assertThat(renglon.getCantidad()).isEqualByComparingTo("4");

        assertThat(carrito.sumar(renglon, bd("1"))).isTrue();
        assertThat(renglon.getCantidad()).isEqualByComparingTo("5");

        carrito.cambiarCantidad(renglon, bd("1"));
        assertThat(carrito.sumar(renglon, bd("-1"))).isFalse();
        assertThat(renglon.getCantidad()).isEqualByComparingTo("1");
    }

    @Test
    @DisplayName("Quitar y vaciar")
    void quitarYVaciar() {
        Renglon a = carrito.agregar(producto(1L, "100", "10", UnidadMedida.UNIDAD), bd("1"));
        carrito.agregar(producto(2L, "200", "10", UnidadMedida.UNIDAD), bd("1"));

        carrito.quitar(a);
        assertThat(carrito.getRenglones()).extracting(r -> r.getProducto().getId()).containsExactly(2L);

        carrito.vaciar();
        assertThat(carrito.estaVacio()).isTrue();
        assertThat(carrito.subtotal()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Marca los renglones que superan el stock, salvo sin control o con negativo permitido")
    void sinStockSuficiente() {
        ProductoDto conStock = producto(1L, "100", "2", UnidadMedida.UNIDAD);
        ProductoDto sinControl = producto(2L, "100", "0", UnidadMedida.UNIDAD);
        sinControl.setManejaStock(false);
        ProductoDto negativoPermitido = producto(3L, "100", "0", UnidadMedida.UNIDAD);
        negativoPermitido.setPermiteStockNegativo(true);

        Renglon justo = carrito.agregar(conStock, bd("2"));
        carrito.agregar(sinControl, bd("5"));
        carrito.agregar(negativoPermitido, bd("5"));

        assertThat(carrito.sinStockSuficiente()).isEmpty();

        carrito.sumar(justo, BigDecimal.ONE);

        assertThat(carrito.sinStockSuficiente()).containsExactly(justo);
    }

    @Test
    @DisplayName("toDetalles() envía producto, cantidad y el precio que se mostró")
    void toDetalles() {
        carrito.agregar(producto(1L, "100", "10", UnidadMedida.UNIDAD), bd("2"));
        carrito.agregar(producto(2L, "8000", "10", UnidadMedida.KILOGRAMO), bd("0.5"));

        assertThat(carrito.toDetalles())
                .extracting(DetalleVentaDto::getProductoId, d -> d.getCantidad().stripTrailingZeros().toPlainString(),
                        d -> d.getPrecioUnitario().toPlainString())
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(1L, "2", "100"),
                        org.assertj.core.groups.Tuple.tuple(2L, "0.5", "8000"));
    }

    // ------------------------------------------------------------------
    // Cobro
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Sin descuento ni paga con: total igual al subtotal y sin vuelto")
    void cobroSimple() {
        Cobro cobro = CarritoVenta.cobrar(bd("3000.00"), "", true, "");

        assertThat(cobro.valido()).isTrue();
        assertThat(cobro.descuento()).isEqualByComparingTo("0");
        assertThat(cobro.total()).isEqualByComparingTo("3000");
        assertThat(cobro.vuelto()).isNull();
    }

    @Test
    @DisplayName("Calcula el vuelto en efectivo con descuento en formato argentino")
    void cobroConVuelto() {
        Cobro cobro = CarritoVenta.cobrar(bd("3000.00"), "250,50", true, "$ 5.000,00");

        assertThat(cobro.valido()).isTrue();
        assertThat(cobro.total()).isEqualByComparingTo("2749.50");
        assertThat(cobro.vuelto()).isEqualByComparingTo("2250.50");
    }

    @Test
    @DisplayName("Paga con menor que el total es un error")
    void pagaConInsuficiente() {
        Cobro cobro = CarritoVenta.cobrar(bd("3000.00"), "", true, "2000");

        assertThat(cobro.valido()).isFalse();
        assertThat(cobro.error()).contains("faltan").contains("1.000");
    }

    @Test
    @DisplayName("Con otra forma de pago se ignora el paga con")
    void otraFormaDePago() {
        Cobro cobro = CarritoVenta.cobrar(bd("3000.00"), "", false, "abc");

        assertThat(cobro.valido()).isTrue();
        assertThat(cobro.vuelto()).isNull();
        assertThat(cobro.pagaCon()).isNull();
    }

    @Test
    @DisplayName("Descuento inválido o mayor que el subtotal es un error")
    void descuentoInvalido() {
        assertThat(CarritoVenta.cobrar(bd("100"), "abc", true, "").error()).contains("importe válido");
        assertThat(CarritoVenta.cobrar(bd("100"), "-5", true, "").error()).contains("negativo");
        assertThat(CarritoVenta.cobrar(bd("100"), "1,234", true, "").error()).contains("dos decimales");
        assertThat(CarritoVenta.cobrar(bd("100"), "100,01", true, "").error()).contains("no puede superar");
        assertThat(CarritoVenta.cobrar(bd("100"), "100", true, "").valido()).isTrue();
    }

    @Test
    @DisplayName("Con redondeo, el total baja al múltiplo y el vuelto se calcula sobre el total redondeado")
    void cobroConRedondeo() {
        Cobro cobro = CarritoVenta.cobrar(bd("1234.56"), "10", true, "2000", Redondeo.UN_PESO);

        assertThat(cobro.valido()).isTrue();
        assertThat(cobro.descuento()).isEqualByComparingTo("10");
        assertThat(cobro.redondeo()).isEqualByComparingTo("0.56");
        assertThat(cobro.total()).isEqualByComparingTo("1224");
        assertThat(cobro.vuelto()).isEqualByComparingTo("776");

        // Un total menor que el múltiplo no se redondea a cero.
        Cobro chico = CarritoVenta.cobrar(bd("50"), "", false, "", Redondeo.CIEN_PESOS);
        assertThat(chico.total()).isEqualByComparingTo("50");
        assertThat(chico.redondeo()).isEqualByComparingTo("0");
    }

    // ------------------------------------------------------------------
    // Productos por peso, volumen o largo
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Sólo se pide la cantidad de los productos por kilo, litro o metro")
    void pideCantidad() {
        assertThat(CarritoVenta.pideCantidad(producto(1L, "100", "10", UnidadMedida.KILOGRAMO))).isTrue();
        assertThat(CarritoVenta.pideCantidad(producto(2L, "100", "10", UnidadMedida.LITRO))).isTrue();
        assertThat(CarritoVenta.pideCantidad(producto(3L, "100", "10", UnidadMedida.METRO))).isTrue();
        assertThat(CarritoVenta.pideCantidad(producto(4L, "100", "10", UnidadMedida.UNIDAD))).isFalse();
        assertThat(CarritoVenta.pideCantidad(producto(5L, "100", "10", UnidadMedida.GRAMO))).isFalse();
        assertThat(CarritoVenta.pideCantidad(producto(6L, "100", "10", null))).isFalse();
    }

    @Test
    @DisplayName("La cantidad escrita en gramos se pasa a kilos y calcula el subtotal")
    void leerCantidadEnGramos() {
        ProductoDto queso = producto(1L, "12000", "10", UnidadMedida.KILOGRAMO);

        CarritoVenta.CantidadLeida leida = CarritoVenta.leerCantidad(queso, "250 g");

        assertThat(leida.valida()).isTrue();
        assertThat(leida.cantidad()).isEqualByComparingTo("0.25");
        assertThat(leida.subtotal()).isEqualByComparingTo("3000");
    }

    @Test
    @DisplayName("Leer la cantidad informa el motivo si no es válida")
    void leerCantidadInvalida() {
        ProductoDto queso = producto(1L, "12000", "10", UnidadMedida.KILOGRAMO);
        ProductoDto gaseosa = producto(2L, "1500", "10", UnidadMedida.UNIDAD);

        assertThat(CarritoVenta.leerCantidad(queso, "").error()).isEqualTo("Ingrese la cantidad.");
        assertThat(CarritoVenta.leerCantidad(queso, "0").error()).contains("mayor que cero");
        assertThat(CarritoVenta.leerCantidad(queso, "0,5 g").error()).contains("3 decimales");
        assertThat(CarritoVenta.leerCantidad(queso, "1 l").error()).contains("no se puede indicar la cantidad en l");
        assertThat(CarritoVenta.leerCantidad(gaseosa, "1,5").error()).contains("número entero");
        assertThat(CarritoVenta.leerCantidad(gaseosa, "1,5").cantidad()).isNull();
    }

    @Test
    @DisplayName("Cambiar la cantidad desde la tabla acepta la unidad escrita")
    void cambiarCantidadConUnidad() {
        ProductoDto queso = producto(1L, "12000", "10", UnidadMedida.KILOGRAMO);
        Renglon renglon = carrito.agregar(queso, bd("1"));

        carrito.cambiarCantidad(renglon, "0,3 kg");
        assertThat(renglon.getCantidad()).isEqualByComparingTo("0.3");

        carrito.cambiarCantidad(renglon, "450g");
        assertThat(renglon.getCantidad()).isEqualByComparingTo("0.45");

        assertThatThrownBy(() -> carrito.cambiarCantidad(renglon, "abc"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(renglon.getCantidad()).isEqualByComparingTo("0.45");
    }

}
