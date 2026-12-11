package org.gestionComercio.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.gestionComercio.dto.mercadopago.NuevaCajaMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.NuevaSucursalMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.SucursalMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.SucursalMercadoPagoDto.CajaMercadoPagoDto;
import org.gestionComercio.dto.mercadopago.SucursalesMercadoPagoDto;
import org.gestionComercio.enums.PermisoCodigo;
import org.gestionComercio.exception.BusinessException;
import org.gestionComercio.mercadopago.CredencialMercadoPago;
import org.gestionComercio.mercadopago.MercadoPagoComunicacionException;
import org.gestionComercio.mercadopago.MercadoPagoException;
import org.gestionComercio.mercadopago.SucursalesMercadoPago;
import org.gestionComercio.mercadopago.SucursalesMercadoPago.NuevaCaja;
import org.gestionComercio.mercadopago.SucursalesMercadoPago.NuevaSucursal;
import org.gestionComercio.mercadopago.SucursalesMercadoPago.Sucursal;
import org.gestionComercio.mercadopago.VerificadorMercadoPago;
import org.gestionComercio.mercadopago.VerificadorMercadoPago.Caja;
import org.gestionComercio.mercadopago.VerificadorMercadoPago.Cuenta;
import org.gestionComercio.security.SesionUsuario;
import org.gestionComercio.service.SucursalesMercadoPagoService;
import org.gestionComercio.service.impl.mercadopago.ConfiguracionMercadoPagoVigente;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Las llamadas a Mercado Pago no están dentro de una transacción: este
 * servicio no escribe en la base.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SucursalesMercadoPagoServiceImpl implements SucursalesMercadoPagoService {

    static final int NOMBRE_SUCURSAL_MAXIMO = 60;
    static final int EXTERNAL_ID_SUCURSAL_MAXIMO = 60;
    static final int NOMBRE_CAJA_MAXIMO = 45;
    static final int EXTERNAL_ID_CAJA_MAXIMO = 40;
    static final String PREFIJO_IDEMPOTENCIA_CAJA = "GC-CAJA-";

    private static final Pattern ALFANUMERICO = Pattern.compile("[A-Za-z0-9]+");

    /** Nombre de caja: letras, números, guiones y espacios internos. */
    private static final Pattern NOMBRE_CAJA = Pattern.compile("[A-Za-z0-9_-]+( [A-Za-z0-9_-]+)*");

    /** "-34.6037, -58.3816" (también separadas por punto y coma o espacios). */
    private static final Pattern COORDENADAS = Pattern.compile(
            "\\s*(-?\\d{1,3}(?:\\.\\d+)?)\\s*[,;\\s]\\s*(-?\\d{1,3}(?:\\.\\d+)?)\\s*");

    private final ConfiguracionMercadoPagoVigente mercadoPago;
    private final VerificadorMercadoPago verificador;
    private final SucursalesMercadoPago api;
    private final SesionUsuario sesionUsuario;

    @Override
    public SucursalesMercadoPagoDto consultar() {

        sesionUsuario.requerirPermiso(PermisoCodigo.MERCADO_PAGO_CONFIGURAR);

        CredencialMercadoPago credencial = mercadoPago.credencialGuardada();
        Cuenta cuenta = verificador.cuenta(credencial);
        List<Sucursal> sucursales = api.sucursales(credencial, cuenta.id());

        List<List<Caja>> cajasPorSucursal = new ArrayList<>();
        for (Sucursal sucursal : sucursales) {
            cajasPorSucursal.add(api.cajas(credencial, sucursal.id()));
        }

        Set<String> externalIdsCajas = cajasPorSucursal.stream()
                .flatMap(List::stream)
                .map(Caja::externalId)
                .filter(id -> id != null)
                .map(SucursalesMercadoPagoServiceImpl::clave)
                .collect(Collectors.toSet());

        List<SucursalMercadoPagoDto> dtos = new ArrayList<>();
        for (int i = 0; i < sucursales.size(); i++) {
            Sucursal sucursal = sucursales.get(i);
            dtos.add(new SucursalMercadoPagoDto(sucursal.id(), sucursal.nombre(), sucursal.externalId(),
                    sucursal.direccion(),
                    cajasPorSucursal.get(i).stream().map(SucursalesMercadoPagoServiceImpl::toDto).toList(),
                    proponerCaja(sucursal.externalId(), externalIdsCajas)));
        }

        return new SucursalesMercadoPagoDto(cuenta.nombre(), dtos, proponerSucursal(
                sucursales.stream().map(Sucursal::externalId).filter(id -> id != null).toList()));
    }

    @Override
    public SucursalMercadoPagoDto crearSucursal(NuevaSucursalMercadoPagoDto dto) {

        sesionUsuario.requerirPermiso(PermisoCodigo.MERCADO_PAGO_CONFIGURAR);

        NuevaSucursal nueva = validar(dto);
        CredencialMercadoPago credencial = mercadoPago.credencialGuardada();
        String userId = verificador.cuenta(credencial).id();

        // La API no acepta clave de idempotencia: se busca antes para no duplicarla al reintentar.
        Optional<Sucursal> existente = api.sucursales(credencial, userId).stream()
                .filter(s -> s.externalId() != null && s.externalId().equalsIgnoreCase(nueva.externalId()))
                .findFirst();

        if (existente.isPresent()) {
            Sucursal sucursal = existente.get();
            if (sucursal.nombre() != null && sucursal.nombre().equalsIgnoreCase(nueva.nombre())) {
                log.info("La sucursal de Mercado Pago {} ya existía: no se vuelve a crear.", nueva.externalId());
                return toDto(sucursal, api.cajas(credencial, sucursal.id()));
            }
            throw new BusinessException("Ya existe la sucursal \"" + sucursal.nombre() + "\" con el external_id "
                    + nueva.externalId() + ". Elija otro.");
        }

        Sucursal creada;

        try {
            creada = api.crearSucursal(credencial, userId, nueva);
        } catch (MercadoPagoComunicacionException e) {
            throw new BusinessException("No se pudo confirmar si Mercado Pago creó la sucursal: " + e.getMessage()
                    + " Vuelva a intentarlo: si ya se creó, no se duplica.", e);
        }

        log.info("Sucursal de Mercado Pago creada: {} ({}).", creada.nombre(), creada.externalId());
        return toDto(creada, List.of());
    }

    @Override
    public CajaMercadoPagoDto crearCaja(NuevaCajaMercadoPagoDto dto) {

        sesionUsuario.requerirPermiso(PermisoCodigo.MERCADO_PAGO_CONFIGURAR);

        NuevaCaja nueva = validar(dto);
        CredencialMercadoPago credencial = mercadoPago.credencialGuardada();

        // Una clave fija por external_id: reintentar la misma caja no crea otra.
        String clave = PREFIJO_IDEMPOTENCIA_CAJA + nueva.externalId();

        try {
            Caja creada = api.crearCaja(credencial, nueva, clave);
            log.info("Caja de Mercado Pago creada: {} ({}).", creada.nombre(), creada.externalId());
            return toDto(creada);

        } catch (MercadoPagoComunicacionException e) {
            throw new BusinessException("No se pudo confirmar si Mercado Pago creó la caja: " + e.getMessage()
                    + " Vuelva a intentarlo con el mismo external_id: si ya se creó, no se duplica.", e);

        } catch (MercadoPagoException e) {

            if (!e.esCodigo("pos_already_exists", "idempotency_key_already_used")) {
                throw e;
            }

            // Ya existe una caja con ese external_id: si es de esta sucursal, es la de un intento anterior.
            Optional<Caja> existente = verificador.caja(credencial, nueva.externalId());

            if (existente.isPresent() && (existente.get().storeId() == null
                    || existente.get().storeId().equals(nueva.sucursalId()))) {
                log.info("La caja de Mercado Pago {} ya existía: no se vuelve a crear.", nueva.externalId());
                return toDto(existente.get());
            }

            throw new BusinessException("Ya existe otra caja con el external_id " + nueva.externalId()
                    + " en la cuenta de Mercado Pago. Elija otro.", e);
        }
    }

    // ------------------------------------------------------------------
    // Validaciones
    // ------------------------------------------------------------------

    private static NuevaSucursal validar(NuevaSucursalMercadoPagoDto dto) {

        if (dto == null) {
            throw new BusinessException("Debe indicar los datos de la sucursal.");
        }

        List<String> errores = new ArrayList<>();

        String nombre = obligatorio(dto.getNombre(), "el nombre", errores);
        String externalId = obligatorio(dto.getExternalId(), "el external_id", errores);
        String calle = obligatorio(dto.getCalle(), "la calle", errores);
        String numero = obligatorio(dto.getNumero(), "el número", errores);
        String ciudad = obligatorio(dto.getCiudad(), "la ciudad", errores);
        String provincia = obligatorio(dto.getProvincia(), "la provincia", errores);
        String coordenadas = obligatorio(dto.getCoordenadas(), "las coordenadas del local", errores);
        String referencia = dto.getReferencia() == null || dto.getReferencia().isBlank()
                ? null : dto.getReferencia().strip();

        if (nombre != null && nombre.length() > NOMBRE_SUCURSAL_MAXIMO) {
            errores.add("El nombre puede tener hasta " + NOMBRE_SUCURSAL_MAXIMO + " caracteres.");
        }

        if (externalId != null && (externalId.length() > EXTERNAL_ID_SUCURSAL_MAXIMO
                || !ALFANUMERICO.matcher(externalId).matches())) {
            errores.add("El external_id de la sucursal sólo puede tener letras y números, hasta "
                    + EXTERNAL_ID_SUCURSAL_MAXIMO + " caracteres.");
        }

        BigDecimal latitud = null;
        BigDecimal longitud = null;

        if (coordenadas != null) {
            Matcher m = COORDENADAS.matcher(coordenadas);
            if (!m.matches()) {
                errores.add("Las coordenadas tienen que ser la latitud y la longitud separadas por una coma, "
                        + "por ejemplo -34.6037, -58.3816.");
            } else {
                latitud = new BigDecimal(m.group(1));
                longitud = new BigDecimal(m.group(2));
                if (!enArgentina(latitud, longitud)) {
                    errores.add("Las coordenadas no corresponden a un lugar de la Argentina. Verifique que primero "
                            + "esté la latitud (por ejemplo -34.6) y después la longitud (por ejemplo -58.4).");
                }
            }
        }

        if (!errores.isEmpty()) {
            throw new BusinessException(String.join("\n", errores));
        }

        return new NuevaSucursal(nombre, externalId, calle, numero, ciudad, provincia, latitud, longitud, referencia);
    }

    private static NuevaCaja validar(NuevaCajaMercadoPagoDto dto) {

        if (dto == null) {
            throw new BusinessException("Debe indicar los datos de la caja.");
        }

        List<String> errores = new ArrayList<>();

        String sucursal = obligatorio(dto.getSucursalId(), "la sucursal", errores);
        String nombre = obligatorio(dto.getNombre(), "el nombre", errores);
        String externalId = obligatorio(dto.getExternalId(), "el external_id", errores);

        if (nombre != null && (nombre.length() > NOMBRE_CAJA_MAXIMO || !NOMBRE_CAJA.matcher(nombre).matches())) {
            errores.add("El nombre de la caja sólo puede tener letras sin acentos, números, guiones y espacios, "
                    + "hasta " + NOMBRE_CAJA_MAXIMO + " caracteres.");
        }

        if (externalId != null && (externalId.length() > EXTERNAL_ID_CAJA_MAXIMO
                || !ALFANUMERICO.matcher(externalId).matches())) {
            errores.add("El external_id de la caja sólo puede tener letras y números, hasta "
                    + EXTERNAL_ID_CAJA_MAXIMO + " caracteres.");
        }

        if (!errores.isEmpty()) {
            throw new BusinessException(String.join("\n", errores));
        }

        return new NuevaCaja(sucursal, nombre, externalId);
    }

    private static String obligatorio(String valor, String campo, List<String> errores) {

        if (valor == null || valor.isBlank()) {
            errores.add((campo.startsWith("las ") || campo.startsWith("los ") ? "Faltan " : "Falta ") + campo + ".");
            return null;
        }

        return valor.strip();
    }

    /** Rectángulo que contiene a la Argentina continental, Tierra del Fuego y las islas. */
    static boolean enArgentina(BigDecimal latitud, BigDecimal longitud) {
        return latitud.compareTo(new BigDecimal("-56")) >= 0 && latitud.compareTo(new BigDecimal("-21")) <= 0
                && longitud.compareTo(new BigDecimal("-74")) >= 0 && longitud.compareTo(new BigDecimal("-53")) <= 0;
    }

    // ------------------------------------------------------------------
    // external_id propuestos
    // ------------------------------------------------------------------

    /** SUC001, SUC002... el primero libre. */
    static String proponerSucursal(Collection<String> existentes) {
        return primeroLibre(existentes, n -> String.format("SUC%03d", n));
    }

    /** {external_id de la sucursal}CAJA1, CAJA2... el primero libre en la cuenta. */
    static String proponerCaja(String externalIdSucursal, Collection<String> existentes) {

        String base = externalIdSucursal != null && ALFANUMERICO.matcher(externalIdSucursal).matches()
                && externalIdSucursal.length() <= EXTERNAL_ID_CAJA_MAXIMO - 8 ? externalIdSucursal : "";

        return primeroLibre(existentes, n -> base + "CAJA" + n);
    }

    private static String primeroLibre(Collection<String> existentes, IntFunction<String> candidato) {

        Set<String> usados = existentes.stream().map(SucursalesMercadoPagoServiceImpl::clave)
                .collect(Collectors.toSet());

        for (int n = 1; ; n++) {
            String propuesto = candidato.apply(n);
            if (!usados.contains(clave(propuesto))) {
                return propuesto;
            }
        }
    }

    private static String clave(String externalId) {
        return externalId.toUpperCase(Locale.ROOT);
    }

    // ------------------------------------------------------------------
    // Conversiones
    // ------------------------------------------------------------------

    private static SucursalMercadoPagoDto toDto(Sucursal sucursal, List<Caja> cajas) {

        List<String> existentes = cajas.stream().map(Caja::externalId).filter(id -> id != null).toList();

        return new SucursalMercadoPagoDto(sucursal.id(), sucursal.nombre(), sucursal.externalId(),
                sucursal.direccion(), cajas.stream().map(SucursalesMercadoPagoServiceImpl::toDto).toList(),
                proponerCaja(sucursal.externalId(), existentes));
    }

    private static CajaMercadoPagoDto toDto(Caja caja) {
        return new CajaMercadoPagoDto(caja.id(), caja.nombre(), caja.externalId(), caja.activa(), caja.qrImprimir());
    }

}
