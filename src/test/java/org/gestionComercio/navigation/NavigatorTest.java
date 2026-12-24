package org.gestionComercio.navigation;

import javafx.scene.layout.StackPane;
import org.gestionComercio.entity.Usuario;
import org.gestionComercio.enums.NavigationType;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.exception.AuthorizationException;
import org.gestionComercio.exception.ErrorHandler;
import org.gestionComercio.security.SesionUsuario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NavigatorTest {

    @Mock
    private StageManager stageManager;

    @Mock
    private ViewLoader viewLoader;

    @Mock
    private ErrorHandler errorHandler;

    private SesionUsuario sesionUsuario;

    private Navigator navigator;

    @BeforeEach
    void setUp() {
        sesionUsuario = new SesionUsuario();
        navigator = new Navigator(stageManager, viewLoader, sesionUsuario, errorHandler);
    }

    private void loguearCon(PermisoCodigo... permisos) {
        sesionUsuario.iniciarSesion(new Usuario(), Set.of(permisos));
    }

    private LoadedView vista(AppView view) {
        return new LoadedView(view, null, null);
    }

    @Test
    @DisplayName("✓ sin sesión, una vista protegida redirige al login")
    void sinSesionRedirigeAlLogin() {
        LoadedView login = vista(AppView.LOGIN);
        when(viewLoader.load(AppView.LOGIN)).thenReturn(login);

        navigator.navigate(AppView.DASHBOARD);

        verify(viewLoader, never()).load(AppView.DASHBOARD);
        verify(stageManager).showWindow(login);
    }

    @Test
    @DisplayName("✓ el login es accesible sin sesión")
    void loginEsPublico() {
        LoadedView login = vista(AppView.LOGIN);
        when(viewLoader.load(AppView.LOGIN)).thenReturn(login);

        navigator.navigate(AppView.LOGIN);

        verify(stageManager).showWindow(login);
        verify(errorHandler, never()).handle(any());
    }

    @Test
    @DisplayName("✓ con sesión y sin permisos se puede abrir el dashboard")
    void dashboardSoloRequiereSesion() {
        loguearCon();
        LoadedView dashboard = vista(AppView.DASHBOARD);
        when(viewLoader.load(AppView.DASHBOARD)).thenReturn(dashboard);

        navigator.navigate(AppView.DASHBOARD);

        verify(stageManager).showWindow(dashboard);
    }

    @Test
    @DisplayName("✓ sin el permiso requerido no se carga la vista y se informa el error")
    void sinPermisoNoNavega() {
        loguearCon(PermisoCodigo.ROL_VER);

        navigator.navigate(AppView.CATEGORIA_LIST);

        verify(viewLoader, never()).load(any());
        verify(errorHandler).handle(any(AuthorizationException.class));
    }

    @Test
    @DisplayName("✓ con el permiso requerido se muestra la vista")
    void conPermisoNavega() {
        loguearCon(PermisoCodigo.CATEGORIA_VER);
        LoadedView categorias = vista(AppView.CATEGORIA_LIST);
        when(viewLoader.load(AppView.CATEGORIA_LIST)).thenReturn(categorias);
        StackPane contentPane = mock(StackPane.class);
        navigator.setContentPane(contentPane);

        navigator.navigate(AppView.CATEGORIA_LIST);

        verify(stageManager).showContent(categorias, contentPane);
        verify(errorHandler, never()).handle(any());
    }

    @Test
    @DisplayName("✓ una vista de administración se abre dentro de Configuración, en su pestaña")
    @SuppressWarnings("unchecked")
    void vistaDeAdministracionAbreConfiguracion() {
        loguearCon(PermisoCodigo.ROL_VER);
        DataReceiver<AppView> configuracion = mock(DataReceiver.class);
        LoadedView vista = new LoadedView(AppView.CONFIGURACION, null, configuracion);
        when(viewLoader.load(AppView.CONFIGURACION)).thenReturn(vista);
        StackPane contentPane = mock(StackPane.class);
        navigator.setContentPane(contentPane);

        navigator.navigate(AppView.ROL_LIST);

        verify(viewLoader, never()).load(AppView.ROL_LIST);
        verify(configuracion).setData(AppView.ROL_LIST);
        verify(stageManager).showContent(vista, contentPane);
    }

    @Test
    @DisplayName("✓ sin permiso para la vista de administración no se abre Configuración")
    void vistaDeAdministracionSinPermiso() {
        loguearCon(PermisoCodigo.ROL_VER);

        navigator.navigate(AppView.LICENCIA);

        verify(viewLoader, never()).load(any());
        verify(errorHandler).handle(any(AuthorizationException.class));
    }

    @Test
    @DisplayName("✓ Configuración se ve con el permiso de cualquiera de sus pestañas, y sólo así")
    void configuracionRequiereAlgunaPestana() {
        Set<PermisoCodigo> deLasPestanas = Arrays.stream(PestanaConfiguracion.values())
                .flatMap(pestana -> pestana.getVistas().stream())
                .flatMap(vista -> vista.getPermisosRequeridos().stream())
                .collect(Collectors.toSet());

        assertEquals(deLasPestanas, AppView.CONFIGURACION.getPermisosRequeridos());

        loguearCon(PermisoCodigo.CATEGORIA_VER, PermisoCodigo.FACTURACION_REINTENTAR);
        assertFalse(navigator.puedeAcceder(AppView.CONFIGURACION));
    }

    @Test
    @DisplayName("✓ quien sólo puede reintentar facturas sigue llegando a los pendientes de CAE")
    void pendientesDeCaeFueraDeConfiguracion() {
        assertTrue(PestanaConfiguracion.de(AppView.FACTURACION_PENDIENTES).isEmpty());

        loguearCon(PermisoCodigo.FACTURACION_REINTENTAR);
        assertTrue(navigator.puedeAcceder(AppView.FACTURACION_PENDIENTES));
    }

    @Test
    @DisplayName("✓ abrirModal configura el controlador y muestra la vista en una ventana modal")
    void abrirModalConPermiso() {
        loguearCon(PermisoCodigo.PRODUCTO_CREAR);
        Object controlador = new Object();
        LoadedView form = new LoadedView(AppView.PRODUCTO_FORM, null, controlador);
        when(viewLoader.load(AppView.PRODUCTO_FORM)).thenReturn(form);
        List<Object> configurados = new ArrayList<>();

        navigator.abrirModal(AppView.PRODUCTO_FORM, configurados::add);

        assertEquals(List.of(controlador), configurados);
        verify(stageManager).showModal(form);
    }

    @Test
    @DisplayName("✓ abrirModal sin permiso no carga la vista e informa el error")
    void abrirModalSinPermiso() {
        loguearCon(PermisoCodigo.PRODUCTO_VER);

        navigator.abrirModal(AppView.PRODUCTO_FORM, c -> { });

        verify(viewLoader, never()).load(AppView.PRODUCTO_FORM);
        verify(errorHandler).handle(any(AuthorizationException.class));
    }

    @Test
    @DisplayName("✓ el formulario de roles admite crear, editar o sólo ver (modo lectura)")
    void formularioRolAceptaCualquieraDeSusPermisos() {
        loguearCon(PermisoCodigo.ROL_EDITAR);
        assertTrue(navigator.puedeAcceder(AppView.ROL_FORM));

        loguearCon(PermisoCodigo.ROL_CREAR);
        assertTrue(navigator.puedeAcceder(AppView.ROL_FORM));

        loguearCon(PermisoCodigo.ROL_VER);
        assertTrue(navigator.puedeAcceder(AppView.ROL_FORM));

        loguearCon(PermisoCodigo.USUARIO_VER);
        assertFalse(navigator.puedeAcceder(AppView.ROL_FORM));
    }

    @Test
    @DisplayName("✓ después de cerrar sesión no se puede acceder a vistas protegidas")
    void cerrarSesionQuitaAcceso() {
        loguearCon(PermisoCodigo.ROL_VER);
        sesionUsuario.cerrarSesion();

        assertFalse(navigator.puedeAcceder(AppView.ROL_LIST));
        assertFalse(navigator.puedeAcceder(AppView.DASHBOARD));
        assertTrue(navigator.puedeAcceder(AppView.LOGIN));
    }

    @Test
    @DisplayName("✓ todas las vistas de contenido declaran un permiso (salvo las de uso personal)")
    void vistasDeContenidoDeclaranPermiso() {
        // Vistas que cualquier usuario autenticado puede abrir a propósito.
        // INICIO filtra sus indicadores por permiso.
        Set<AppView> soloRequierenSesion = Set.of(AppView.CAMBIAR_PASSWORD, AppView.MI_PERFIL, AppView.INICIO);

        for (AppView view : AppView.values()) {
            if (view.getNavigationType() == NavigationType.CONTENT
                    && !soloRequierenSesion.contains(view)) {
                assertFalse(view.getPermisosRequeridos().isEmpty(),
                        view + " no declara permisos requeridos");
            }
        }
    }
}
