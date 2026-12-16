package org.gestionComercio.controller.mercadopago;

import org.gestionComercio.enums.AmbienteMercadoPago;

/**
 * Textos de la guía para configurar los cobros con QR de Mercado Pago.
 * Escritos para alguien sin conocimientos técnicos: dónde ir, qué copiar y
 * qué pedirle al integrador cuando hace falta.
 */
final class GuiaMercadoPago {

    /** Panel de aplicaciones de Mercado Pago Developers ("Tus integraciones"). */
    static final String URL_TUS_INTEGRACIONES = "https://www.mercadopago.com.ar/developers/panel/app";


    private GuiaMercadoPago() {
    }

    static String introduccion() {
        return "Con el cobro con QR el cliente paga escaneando con la app de Mercado Pago el QR que muestra la "
                + "pantalla o el impreso de la caja, y el sistema registra la venta recién cuando Mercado Pago "
                + "confirma el pago. Cada comercio usa su propia cuenta de Mercado Pago. Siga los pasos en orden.";
    }

    static String clave() {
        return "El Access Token se guarda cifrado en la base de datos con una clave que no queda en la base: se "
                + "guarda en cada PC. Así, quien tenga una copia de la base no puede cobrar ni reembolsar a nombre "
                + "del comercio. Es la misma clave en todas las PC: se elige en la primera y se escribe una vez en "
                + "cada PC que vaya a cobrar con QR. No es la clave del certificado de ARCA.";
    }

    static String clavePrimeraVez() {
        return "Elija una clave de al menos 8 caracteres y anótela en un lugar seguro: la va a necesitar en cada PC "
                + "nueva. Si se pierde, hay que volver a cargar el Access Token.";
    }

    static String claveOtraPc() {
        return "Ya hay un Access Token guardado: escriba la misma clave que se eligió en la primera PC.";
    }

    static String credenciales() {
        return "1. Ingrese a Mercado Pago Developers con la cuenta de Mercado Pago del comercio y abra \"Tus "
                + "integraciones\".\n"
                + "2. Cree una aplicación (si todavía no tiene una) para pagos presenciales con código QR.\n"
                + "3. En la aplicación, abra \"Credenciales de prueba\" o \"Credenciales de producción\" y copie el "
                + "Access Token.\n"
                + "4. Elija el ambiente que corresponde a ese token, péguelo aquí abajo y guárdelo.\n"
                + "El Access Token permite cobrar y devolver dinero con la cuenta del comercio: no lo comparta. Una "
                + "vez guardado no se vuelve a mostrar.";
    }

    static String ambiente(AmbienteMercadoPago ambiente) {
        return ambiente == AmbienteMercadoPago.PRODUCCION
                ? "Producción: los cobros son reales y el dinero se acredita en la cuenta del comercio."
                : "Prueba: los cobros no mueven dinero real. Conviene probar todo primero en este ambiente y "
                + "después pasar a producción con el Access Token de producción.";
    }

    static String sucursalYCaja() {
        return "Mercado Pago necesita una sucursal (el local) y, dentro de ella, una caja por cada puesto donde se "
                + "cobra. Cada caja tiene su propio QR para imprimir y pegar en el mostrador, y un identificador "
                + "(external_id) de letras y números, por ejemplo SUC001CAJA1.\n"
                + "Mercado Pago no permite crearlas desde su sitio: se crean desde aquí, en la cuenta del Access "
                + "Token guardado (de prueba o de producción). Consulte las que ya tiene o cree una nueva.";
    }

    static String nuevaSucursal() {
        return "Mercado Pago pide la ubicación real del local. Para las coordenadas, busque el local en Google Maps, "
                + "haga clic derecho sobre él y elija los números que aparecen arriba (se copian): péguelos aquí. "
                + "El external_id identifica a la sucursal en la cuenta; puede dejar el propuesto.";
    }

    static String nuevaCaja(String sucursal) {
        return "Caja de la sucursal " + sucursal + ". El nombre sólo puede tener letras sin acentos, números, "
                + "guiones y espacios. El external_id es el que se indica en la PC que cobra con esta caja; puede "
                + "dejar el propuesto.";
    }

    static String cajaEstaPc() {
        return "Indique el external_id de la caja de Mercado Pago que corresponde a esta PC, o elíjala en el paso 3 "
                + "con \"Usar en esta PC\". Cada PC puede usar "
                + "una caja distinta y se guarda sólo en esta PC (como la impresora). Una PC sin caja no ofrece el "
                + "cobro con QR.";
    }

    static String probarConexion() {
        return "Verifica con Mercado Pago que el Access Token sea válido, que corresponda al ambiente elegido y que "
                + "exista la caja de esta PC. Prueba lo que está escrito en pantalla, aunque todavía no lo haya "
                + "guardado. Si encuentra la caja, puede abrir su QR para imprimirlo.";
    }

    static String habilitar() {
        return "Con los cobros con QR habilitados, el punto de venta de cada PC con caja ofrece cobrar con QR de "
                + "Mercado Pago. Deshabilitarlos no afecta los cobros ya hechos.";
    }

}
