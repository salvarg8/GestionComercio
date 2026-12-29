package org.gestionComercio.navigation;

import lombok.Getter;
import org.gestionComercio.enums.NavigationType;
import org.gestionComercio.enums.PermisoCodigo;

import java.util.Set;

@Getter
public enum AppView {

    LOGIN(
            "/org/gestionComercio/view/login/LoginView.fxml",
            "Iniciar sesión",
            NavigationType.WINDOW,
            WindowMode.AUTO_SIZE,
            true
    ),

    DASHBOARD(
            "/org/gestionComercio/view/dashboard/DashboardView.fxml",
            "Gestión Comercial",
            NavigationType.WINDOW,
            WindowMode.MAXIMIZED,
            false
    ),

    /**
     * Pantalla por defecto al iniciar sesión, disponible para cualquier usuario
     * con sesión iniciada. Cada indicador se muestra según su permiso.
     */
    INICIO(
            "/org/gestionComercio/view/inicio/Inicio.fxml",
            "Inicio",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false
    ),

    /**
     * Pestañas de administración (ver {@link PestanaConfiguracion}), cada una
     * visible según su permiso: alcanza con poder ver alguna. Acepta como dato
     * la vista de la pestaña que se quiere abrir.
     */
    CONFIGURACION(
            "/org/gestionComercio/view/configuracion/Configuracion.fxml",
            "Configuración",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.EMPRESA_VER,
            PermisoCodigo.CONFIGURACION_VER,
            PermisoCodigo.FACTURACION_CONFIGURAR,
            PermisoCodigo.MERCADO_PAGO_CONFIGURAR,
            PermisoCodigo.CORREO_CONFIGURAR,
            PermisoCodigo.USUARIO_VER,
            PermisoCodigo.ROL_VER,
            PermisoCodigo.BACKUP_CREAR,
            PermisoCodigo.BACKUP_RESTAURAR,
            PermisoCodigo.LICENCIA_ADMINISTRAR
    ),

    ROL_LIST(
            "/org/gestionComercio/view/rol/RolList.fxml",
            "Roles",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.ROL_VER
    ),

    /** Con sólo ROL_VER el rol se abre en modo lectura, para ver sus permisos. */
    ROL_FORM(
            "/org/gestionComercio/view/rol/RolForm.fxml",
            "Rol",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.ROL_VER,
            PermisoCodigo.ROL_CREAR,
            PermisoCodigo.ROL_EDITAR
    ),

    USUARIO_LIST(
            "/org/gestionComercio/view/usuario/UsuarioList.fxml",
            "Usuarios",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.USUARIO_VER
    ),

    USUARIO_FORM(
            "/org/gestionComercio/view/usuario/UsuarioForm.fxml",
            "Usuario",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.USUARIO_CREAR,
            PermisoCodigo.USUARIO_EDITAR
    ),

    CATEGORIA_LIST(
            "/org/gestionComercio/view/categoria/CategoriaList.fxml",
            "Categorías",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.CATEGORIA_VER
    ),

    CATEGORIA_FORM(
            "/org/gestionComercio/view/categoria/CategoriaForm.fxml",
            "Categoría",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.CATEGORIA_CREAR,
            PermisoCodigo.CATEGORIA_EDITAR
    ),

    PRESUPUESTO_LIST(
            "/org/gestionComercio/view/presupuesto/PresupuestoList.fxml",
            "Presupuestos",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.PRESUPUESTO_VER
    ),

    PROMOCION_LIST(
            "/org/gestionComercio/view/promocion/PromocionList.fxml",
            "Promociones",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.PROMOCION_VER
    ),

    PROMOCION_FORM(
            "/org/gestionComercio/view/promocion/PromocionForm.fxml",
            "Promoción",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.PROMOCION_GESTIONAR
    ),

    LISTA_PRECIO_LIST(
            "/org/gestionComercio/view/listaprecio/ListaPrecioList.fxml",
            "Listas de precios",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.LISTA_PRECIO_VER
    ),

    LISTA_PRECIO_FORM(
            "/org/gestionComercio/view/listaprecio/ListaPrecioForm.fxml",
            "Lista de precios",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.LISTA_PRECIO_GESTIONAR
    ),

    MARCA_LIST(
            "/org/gestionComercio/view/marca/MarcaList.fxml",
            "Marcas",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.MARCA_VER
    ),

    MARCA_FORM(
            "/org/gestionComercio/view/marca/MarcaForm.fxml",
            "Marca",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.MARCA_CREAR,
            PermisoCodigo.MARCA_EDITAR
    ),

    PROVEEDOR_LIST(
            "/org/gestionComercio/view/proveedor/ProveedorList.fxml",
            "Proveedores",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.PROVEEDOR_VER
    ),

    PROVEEDOR_FORM(
            "/org/gestionComercio/view/proveedor/ProveedorForm.fxml",
            "Proveedor",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.PROVEEDOR_CREAR,
            PermisoCodigo.PROVEEDOR_EDITAR
    ),

    CLIENTE_LIST(
            "/org/gestionComercio/view/cliente/ClienteList.fxml",
            "Clientes",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.CLIENTE_VER
    ),

    CLIENTE_FORM(
            "/org/gestionComercio/view/cliente/ClienteForm.fxml",
            "Cliente",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.CLIENTE_CREAR,
            PermisoCodigo.CLIENTE_EDITAR
    ),

    /**
     * Saldo y movimientos de la cuenta corriente de un cliente. Registrar y
     * anular pagos se habilitan según CUENTA_CORRIENTE_REGISTRAR_PAGO y
     * CUENTA_CORRIENTE_ANULAR_PAGO. Acepta como dato el cliente (o su ID).
     */
    CUENTA_CORRIENTE(
            "/org/gestionComercio/view/cuentacorriente/CuentaCorriente.fxml",
            "Cuenta corriente",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.CUENTA_CORRIENTE_VER
    ),

    /** Lo que se le debe a un proveedor. Acepta como dato el proveedor (o su ID). */
    CUENTA_PROVEEDOR(
            "/org/gestionComercio/view/cuentaproveedor/CuentaProveedor.fxml",
            "Cuenta de proveedores",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.CUENTA_PROVEEDOR_VER
    ),

    PRODUCTO_LIST(
            "/org/gestionComercio/view/producto/ProductoList.fxml",
            "Productos",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.PRODUCTO_VER
    ),

    PRODUCTO_FORM(
            "/org/gestionComercio/view/producto/ProductoForm.fxml",
            "Producto",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.PRODUCTO_CREAR,
            PermisoCodigo.PRODUCTO_EDITAR
    ),

    STOCK_CONSULTA(
            "/org/gestionComercio/view/inventario/StockConsulta.fxml",
            "Consulta de stock",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.INVENTARIO_VER
    ),

    /** Acepta como dato el ID de un producto, para abrir con su historial filtrado. */
    MOVIMIENTO_HISTORIAL(
            "/org/gestionComercio/view/inventario/MovimientoHistorial.fxml",
            "Historial de movimientos",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.INVENTARIO_VER
    ),

    /**
     * Caja del usuario de la sesión. Abrir, registrar movimientos y cerrar se
     * habilitan según CAJA_ABRIR, CAJA_REGISTRAR_MOVIMIENTO y CAJA_CERRAR.
     */
    CAJA(
            "/org/gestionComercio/view/caja/Caja.fxml",
            "Caja",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.CAJA_VER
    ),

    CAJA_HISTORIAL(
            "/org/gestionComercio/view/caja/CajaHistorial.fxml",
            "Historial de cajas",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.CAJA_VER
    ),

    /** Punto de venta: cargar el carrito y confirmar la venta en la caja abierta del vendedor. */
    PUNTO_VENTA(
            "/org/gestionComercio/view/venta/PuntoVenta.fxml",
            "Punto de venta",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.VENTA_CREAR
    ),

    VENTA_LIST(
            "/org/gestionComercio/view/venta/VentaList.fxml",
            "Ventas",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.VENTA_VER
    ),

    /** Recibir y anular se habilitan según COMPRA_CREAR y COMPRA_ANULAR. */
    COMPRA_LIST(
            "/org/gestionComercio/view/compra/CompraList.fxml",
            "Compras",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.COMPRA_VER
    ),

    COMPRA_FORM(
            "/org/gestionComercio/view/compra/CompraForm.fxml",
            "Nueva compra",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.COMPRA_CREAR
    ),

    /** Cada reporte se ofrece según su permiso REPORTE_* (ver TipoReporte). */
    REPORTES(
            "/org/gestionComercio/view/reporte/Reportes.fxml",
            "Reportes",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.REPORTE_VENTAS,
            PermisoCodigo.REPORTE_INVENTARIO,
            PermisoCodigo.REPORTE_COMPRAS,
            PermisoCodigo.REPORTE_CAJA,
            PermisoCodigo.REPORTE_GANANCIA,
            PermisoCodigo.REPORTE_CUENTA_CORRIENTE,
            PermisoCodigo.REPORTE_CUENTA_PROVEEDOR
    ),

    /** Se ve con EMPRESA_VER; sin EMPRESA_EDITAR el formulario es de sólo lectura. */
    EMPRESA_CONFIG(
            "/org/gestionComercio/view/empresa/EmpresaConfig.fxml",
            "Configuración de la empresa",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.EMPRESA_VER
    ),

    /**
     * Parámetros del sistema, formato de los comprobantes, impresora de esta PC
     * y datos iniciales por rubro. Sin CONFIGURACION_EDITAR es de sólo lectura.
     */
    CONFIGURACION_SISTEMA(
            "/org/gestionComercio/view/configuracion/ConfiguracionSistema.fxml",
            "Configuración del sistema",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.CONFIGURACION_VER
    ),

    /** Alta y actualización de productos desde una planilla de Excel, con vista previa. */
    IMPORTACION_PRODUCTOS(
            "/org/gestionComercio/view/producto/ImportacionProductos.fxml",
            "Importar productos",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.PRODUCTO_IMPORTAR
    ),

    /** Actualización masiva de precios por porcentaje, con vista previa e historial. */
    ACTUALIZACION_PRECIOS(
            "/org/gestionComercio/view/producto/ActualizacionPrecios.fxml",
            "Actualizar precios",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.PRODUCTO_ACTUALIZAR_PRECIOS
    ),

    /** Elegir productos y cantidades e imprimir sus etiquetas con código de barras. */
    ETIQUETAS(
            "/org/gestionComercio/view/etiqueta/Etiquetas.fxml",
            "Etiquetas",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.ETIQUETA_GENERAR
    ),

    /**
     * Formatos de etiqueta (compartidos) e impresora de etiquetas de esta PC.
     * Sin CONFIGURACION_EDITAR es de sólo lectura.
     */
    ETIQUETAS_CONFIG(
            "/org/gestionComercio/view/etiqueta/EtiquetasConfig.fxml",
            "Etiquetas",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.CONFIGURACION_VER
    ),

    /** Certificado de ARCA, ambiente, punto de venta y guía para configurar la facturación electrónica. */
    FACTURACION_CONFIG(
            "/org/gestionComercio/view/facturacion/FacturacionConfig.fxml",
            "Facturación electrónica",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.FACTURACION_CONFIGURAR
    ),

    /** Cobros con QR de Mercado Pago: habilitación, ambiente, Access Token, caja de esta PC y guía. */
    CORREO_CONFIG(
            "/org/gestionComercio/view/correo/CorreoConfig.fxml",
            "Correo",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.CORREO_CONFIGURAR
    ),

    MERCADO_PAGO_CONFIG(
            "/org/gestionComercio/view/mercadopago/MercadoPagoConfig.fxml",
            "Mercado Pago",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.MERCADO_PAGO_CONFIGURAR
    ),

    /**
     * Cobros con QR sin resolver (pendientes o pagados sin venta): consultarlos,
     * cancelarlos, registrar su venta, reembolsarlos o descartarlos.
     */
    COBROS_QR(
            "/org/gestionComercio/view/mercadopago/CobrosQr.fxml",
            "Cobros con QR sin resolver",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.COBRO_QR_RESOLVER
    ),

    /** Comprobantes electrónicos sin CAE (pendientes, sin respuesta o rechazados) y su reintento. */
    FACTURACION_PENDIENTES(
            "/org/gestionComercio/view/facturacion/ComprobantesPendientes.fxml",
            "Comprobantes pendientes de CAE",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.FACTURACION_REINTENTAR
    ),

    /** Estado de la licencia, código de esta PC y activación de una licencia nueva. */
    LICENCIA(
            "/org/gestionComercio/view/licencia/Licencia.fxml",
            "Licencia",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.LICENCIA_ADMINISTRAR
    ),

    /** Crear y restaurar se habilitan según BACKUP_CREAR y BACKUP_RESTAURAR. */
    BACKUP(
            "/org/gestionComercio/view/backup/Backup.fxml",
            "Copias de seguridad",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false,
            PermisoCodigo.BACKUP_CREAR,
            PermisoCodigo.BACKUP_RESTAURAR
    ),

    /** Datos propios: cada usuario cambia su teléfono y su email. Disponible para cualquier usuario con sesión iniciada. */
    MI_PERFIL(
            "/org/gestionComercio/view/perfil/MiPerfil.fxml",
            "Mi perfil",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false
    ),

    /** Disponible para cualquier usuario con sesión iniciada. */
    CAMBIAR_PASSWORD(
            "/org/gestionComercio/view/perfil/CambiarPassword.fxml",
            "Cambiar contraseña",
            NavigationType.CONTENT,
            WindowMode.MAXIMIZED,
            false
    );

    private final String fxml;

    private final String titulo;

    private final NavigationType navigationType;

    private final WindowMode windowMode;

    /**
     * Indica si la vista puede mostrarse sin una sesión iniciada.
     */
    private final boolean publica;

    /**
     * Permisos que habilitan el acceso a la vista: alcanza con tener
     * cualquiera de ellos. Vacío significa que basta con estar autenticado.
     */
    private final Set<PermisoCodigo> permisosRequeridos;

    AppView(String fxml,
            String titulo,
            NavigationType navigationType,
            WindowMode windowMode,
            boolean publica,
            PermisoCodigo... permisosRequeridos) {

        this.fxml = fxml;
        this.titulo = titulo;
        this.navigationType = navigationType;
        this.windowMode = windowMode;
        this.publica = publica;
        this.permisosRequeridos = Set.of(permisosRequeridos);
    }
}
