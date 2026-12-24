package org.gestionComercio.datosprueba;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatosDePruebaTest {

    private static <T> void sinRepetidos(List<T> datos, Function<T, String> clave, String que) {
        Set<String> vistos = new HashSet<>();
        for (T dato : datos) {
            assertTrue(vistos.add(clave.apply(dato)), que + " repetido: " + clave.apply(dato));
        }
    }

    @Test
    @DisplayName("códigos, códigos de barras, documentos, CUIT y usuarios de prueba no se repiten")
    void sinRepetidos() {
        sinRepetidos(DatosDePrueba.PRODUCTOS, DatosDePrueba.Producto::codigo, "código");
        sinRepetidos(DatosDePrueba.PRODUCTOS, DatosDePrueba.Producto::ean, "código de barras");
        sinRepetidos(DatosDePrueba.CLIENTES, DatosDePrueba.Cliente::documento, "documento");
        sinRepetidos(DatosDePrueba.PROVEEDORES, DatosDePrueba.Proveedor::cuit, "CUIT");
        sinRepetidos(DatosDePrueba.USUARIOS, DatosDePrueba.UsuarioPrueba::usuario, "usuario");
        sinRepetidos(DatosDePrueba.USUARIOS, DatosDePrueba.UsuarioPrueba::documento, "documento de usuario");
    }

    @Test
    @DisplayName("los productos de prueba empiezan con PRB- (el primero marca que ya se cargaron)")
    void prefijo() {
        assertEquals("PRB-001", DatosDePrueba.PRODUCTOS.get(0).codigo());
        DatosDePrueba.PRODUCTOS.forEach(p -> assertTrue(p.codigo().startsWith("PRB-"), p.codigo()));
    }

    @Test
    @DisplayName("EAN-13 y CUIT con dígito verificador válido")
    void verificadores() {
        assertEquals("7790895000997", DatosDePrueba.ean13("779089500099"));
        // 20-12345678-6 es un CUIT válido conocido.
        assertEquals("20-12345678-6", DatosDePrueba.cuitValido(2012345678L));
        DatosDePrueba.PROVEEDORES.forEach(p -> assertTrue(p.cuit().matches("\\d{2}-\\d{8}-\\d"), p.cuit()));
    }
}
