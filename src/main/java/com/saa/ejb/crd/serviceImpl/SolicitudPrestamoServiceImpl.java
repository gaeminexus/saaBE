package com.saa.ejb.crd.serviceImpl;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.saa.basico.ejb.UsuarioValidacionService;
import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.DetallePrestamoDaoService;
import com.saa.ejb.crd.dao.EntidadDaoService;
import com.saa.ejb.crd.dao.ParticipeDaoService;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.ejb.crd.dao.ProductoDaoService;
import com.saa.ejb.crd.dao.SolicitudDetalleDaoService;
import com.saa.ejb.crd.dao.SolicitudEventoDaoService;
import com.saa.ejb.crd.dao.SolicitudPrestamoDaoService;
import com.saa.ejb.crd.service.EvaluacionOtorgamientoService;
import com.saa.ejb.crd.service.NivelAprobacionService;
import com.saa.ejb.crd.service.PrestamoService;
import com.saa.ejb.crd.service.ReglaAvaluoHipotecario;
import com.saa.ejb.crd.service.ReglaComportamientoPago;
import com.saa.ejb.crd.service.ReglaOtorgamiento;
import com.saa.ejb.crd.service.ReglaSesionComite;
import com.saa.ejb.crd.service.ReglaSolicitud;
import com.saa.model.crd.SesionComiteSolicitud;
import com.saa.ejb.crd.service.SaldoAporteService;
import com.saa.ejb.crd.service.SolicitudPrestamoService;
import com.saa.ejb.crd.service.SustitucionPrestamoService;
import com.saa.ejb.crd.service.dto.CuotaProyectada;
import com.saa.ejb.crd.service.dto.EstadoAprobacionPrestamo;
import com.saa.ejb.crd.service.dto.ContextoReglas;
import com.saa.ejb.crd.service.dto.EvaluacionOtorgamiento;
import com.saa.ejb.crd.service.dto.ReglasSolicitud;
import com.saa.ejb.crd.service.dto.ResultadoAprobacionPrestamo;
import com.saa.ejb.crd.service.dto.ResultadoNivelAprobacion;
import com.saa.ejb.crd.service.dto.SaldoPrestamoResumen;
import com.saa.ejb.crd.service.dto.SaldoTipoAporte;
import com.saa.ejb.crd.service.dto.SolicitudDtos;
import com.saa.ejb.crd.service.dto.SolicitudDtos.Alerta;
import com.saa.ejb.crd.service.dto.SolicitudDtos.AnteriorResumen;
import com.saa.ejb.crd.service.dto.SolicitudDtos.AporteResumen;
import com.saa.ejb.crd.service.dto.SolicitudDtos.CifraEstado;
import com.saa.ejb.crd.service.dto.SolicitudDtos.ComportamientoPago;
import com.saa.ejb.crd.service.dto.SolicitudDtos.ComiteSolicitud;
import com.saa.ejb.crd.service.dto.SolicitudDtos.EvaluacionGarante;
import com.saa.ejb.crd.service.dto.SolicitudDtos.EvaluacionSolicitud;
import com.saa.ejb.crd.service.dto.SolicitudDtos.GaranteComite;
import com.saa.ejb.crd.service.dto.SolicitudDtos.GarantiaReal;
import com.saa.ejb.crd.service.dto.SolicitudDtos.LineaTiempo;
import com.saa.ejb.crd.service.dto.SolicitudDtos.OperacionQueSeCancela;
import com.saa.ejb.crd.service.dto.SolicitudDtos.ParticipeComite;
import com.saa.ejb.crd.service.dto.SolicitudDtos.Pendiente;
import com.saa.ejb.crd.service.dto.SolicitudDtos.PrestamoResumen;
import com.saa.ejb.crd.service.dto.SolicitudDtos.RequisitoComite;
import com.saa.ejb.crd.service.dto.SolicitudDtos.ResultadoAprobacionSolicitud;
import com.saa.ejb.crd.service.dto.SolicitudDtos.ResumenSolicitudes;
import com.saa.ejb.crd.service.dto.SolicitudDtos.SimulacionSolicitud;
import com.saa.ejb.crd.service.dto.SolicitudDtos.TiempoPromedio;
import com.saa.ejb.crd.service.dto.SustituiblePrestamo;
import com.saa.model.crd.Adjunto;
import com.saa.model.crd.AprobacionPrestamo;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.Filial;
import com.saa.model.crd.GarantePrestamo;
import com.saa.model.crd.MotivoPrestamo;
import com.saa.model.crd.NombreEntidadesCredito;
import com.saa.model.crd.Participe;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.Producto;
import com.saa.model.crd.RequisitosPrestamo;
import com.saa.model.crd.SolicitudDetalle;
import com.saa.model.crd.SolicitudEvento;
import com.saa.model.crd.SolicitudPrestamo;
import com.saa.rubros.Estado;
import com.saa.rubros.EstadoPrestamo;
import com.saa.rubros.EstadoSolicitud;
import com.saa.rubros.ParametroOtorgamiento;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Implementación de {@link SolicitudPrestamoService}. Reglas puras en {@link ReglaSolicitud}; aquí la orquestación. Toda
 * operación pública exige {@code saa.crd.solicitudesSeparadas} encendida.
 */
@Stateless
public class SolicitudPrestamoServiceImpl implements SolicitudPrestamoService {

    private static final ObjectMapper JSON = new ObjectMapper();

    @PersistenceContext
    private EntityManager em;

    @EJB
    private com.saa.ejb.crd.service.CalificacionRiesgoService calificacionRiesgoService;

    @EJB
    private com.saa.ejb.crd.service.DocumentoImpresoService documentoImpresoService;

    @EJB
    private SolicitudPrestamoDaoService solicitudDao;

    @EJB
    private SolicitudDetalleDaoService detalleDao;

    @EJB
    private SolicitudEventoDaoService eventoDao;

    @EJB
    private PrestamoService prestamoService;

    @EJB
    private PrestamoDaoService prestamoDaoService;

    @EJB
    private DetallePrestamoDaoService detallePrestamoDaoService;

    @EJB
    private com.saa.ejb.crd.dao.PagoPrestamoDaoService pagoPrestamoDaoService;

    @EJB
    private EntidadDaoService entidadDaoService;

    @EJB
    private ProductoDaoService productoDaoService;

    @EJB
    private ParticipeDaoService participeDaoService;

    @EJB
    private SaldoAporteService saldoAporteService;

    @EJB
    private EvaluacionOtorgamientoService evaluacionOtorgamientoService;

    @EJB
    private com.saa.ejb.crd.dao.TipoAdjuntoDaoService tipoAdjuntoDaoService;

    @EJB
    private SustitucionPrestamoService sustitucionPrestamoService;

    @EJB
    private NivelAprobacionService nivelAprobacionService;

    @EJB
    private UsuarioValidacionService usuarioValidacionService;

    @EJB
    private com.saa.ejb.crd.service.SesionComiteService sesionComiteService;

    // ------------------------------------------------------------------ EntityService

    @Override
    public SolicitudPrestamo selectById(Long id) throws Throwable {
        exigeActiva();
        return cargar(id);
    }

    @Override
    public void remove(List<Long> id) throws Throwable {
        throw new IncomeException("La solicitud no se borra: se desiste (POST /rest/slpr/desistir/{id}).");
    }

    @Override
    public void save(List<SolicitudPrestamo> lista) throws Throwable {
        throw new IncomeException("Use ingresar: la solicitud se guarda por POST/PUT /rest/slpr.");
    }

    @Override
    public SolicitudPrestamo saveSingle(SolicitudPrestamo object) throws Throwable {
        return ingresar(object, object != null ? object.getUsuarioRegistro() : null, ReglaSolicitud.CANAL_CREDITO);
    }

    @Override
    public List<SolicitudPrestamo> selectAll() throws Throwable {
        exigeActiva();
        return solicitudDao.selectAll(NombreEntidadesCredito.SOLICITUD_PRESTAMO);
    }

    @Override
    public List<SolicitudPrestamo> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
        exigeActiva();
        return solicitudDao.selectByCriteria(datos, NombreEntidadesCredito.SOLICITUD_PRESTAMO);
    }

    // ------------------------------------------------------------------ ingreso

    @Override
    public SolicitudPrestamo ingresar(SolicitudPrestamo datos, String usuario, int canal) throws Throwable {
        exigeActiva();
        System.out.println("SolicitudPrestamoService.ingresar - solicitud: " + (datos != null ? datos.getCodigo() : null));
        if (datos == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: faltan los datos de la solicitud");
        }
        usuario = usuarioValidacionService.validar(usuario);
        boolean nueva = datos.getCodigo() == null;
        SolicitudPrestamo s;
        if (nueva) {
            s = new SolicitudPrestamo();
            s.setCanal(Long.valueOf(canal == ReglaSolicitud.CANAL_APP ? ReglaSolicitud.CANAL_APP : ReglaSolicitud.CANAL_CREDITO));
            s.setEstado(Long.valueOf(EstadoSolicitud.INGRESADA));
            s.setFechaEstado(LocalDateTime.now());
            s.setUsuarioRegistro(usuario);
            s.setFechaRegistro(LocalDateTime.now());
        } else {
            s = cargar(datos.getCodigo());
            if (!ReglaSolicitud.editable(s.getEstado())) {
                throw new IncomeException(ReglaSolicitud.CODIGO_TRANSICION + ": la solicitud " + s.getCodigo() + " está en "
                    + ReglaSolicitud.nombreEstado(s.getEstado()) + " y no se puede modificar.");
            }
        }
        boolean cambiaLoQueSeAprueba = nueva || cambia(s, datos);
        SesionComiteSolicitud condicionAbierta = nueva ? null : sesionComiteService.condicionAbierta(s.getCodigo());
        if (condicionAbierta != null) {
            // El monto ajustado nunca pasa del que resolvio el comite ni del maximo de la condicion; la cuota se valida al reenviar (ya simulada).
            exige(ReglaSesionComite.errorDeAjuste(condicionAbierta.getMontoOriginal(), condicionAbierta.getMontoMaximo(), null, datos.getMontoSolicitado(), null));
        }

        // Solo estos campos los decide el cliente; el estado, el canal, las fotos, la excepcion, las marcas y el prestamo, no.
        s.setIdEntidad(datos.getIdEntidad());
        s.setIdProducto(datos.getIdProducto());
        s.setIdFilial(datos.getIdFilial());
        s.setIdMotivo(datos.getIdMotivo());
        s.setTipoAmortizacion(datos.getTipoAmortizacion() != null ? datos.getTipoAmortizacion() : Long.valueOf(1L));
        s.setMontoSolicitado(datos.getMontoSolicitado());
        s.setPlazo(datos.getPlazo());
        s.setTasa(datos.getTasa());
        s.setCuotaCero(datos.getCuotaCero() != null ? datos.getCuotaCero() : Long.valueOf(0L));
        s.setFechaInicio(datos.getFechaInicio());
        s.setValorAsegurado(datos.getValorAsegurado());
        // K02: con saa.prestamo.avaluoHipotecarioObligatorio un guardado sin avaluo no borra el ya guardado.
        s.setValorGarantia(nueva ? datos.getValorGarantia()
            : ReglaAvaluoHipotecario.aGuardar(datos.getValorGarantia(), s.getValorGarantia(), ReglaAvaluoHipotecario.activa()));
        s.setObservacion(datos.getObservacion());
        s.setIdPrestamoOriginal(datos.getIdPrestamoOriginal());

        if (s.getIdEntidad() == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: el partícipe (idEntidad) es obligatorio");
        }
        if (s.getIdProducto() == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: el producto (idProducto) es obligatorio");
        }
        if (s.getMontoSolicitado() == null || s.getMontoSolicitado() <= 0.0) {
            throw new IncomeException("PARAMETRO_INVALIDO: el monto solicitado debe ser mayor que cero");
        }
        if (s.getPlazo() == null || s.getPlazo() <= 0) {
            throw new IncomeException("PARAMETRO_INVALIDO: el plazo debe ser mayor que cero");
        }
        if (s.getFechaInicio() == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: la fecha de inicio es obligatoria");
        }

        Prestamo comoPrestamo = comoPrestamo(s);
        long operacion = operacionDe(s, comoPrestamo);
        s.setOperacion(operacion);

        // validarAlGuardar (B5/B2): la tasa de los creditos es 9 % y el cupo bloquea. No aplica a la reestructuracion.
        if (operacion != ReglaSolicitud.OPERACION_REESTRUCTURACION) {
            Double tasa = s.getTasa();
            if (tasa == null || tasa <= 0.0) {
                s.setTasa(ParametroOtorgamiento.TASA_OTORGAMIENTO);
            } else if (Math.abs(tasa - ParametroOtorgamiento.TASA_OTORGAMIENTO) > 0.0001) {
                throw new IncomeException(EvaluacionOtorgamientoService.MSG_TASA);
            }
            EvaluacionOtorgamiento cupo = evaluacionOtorgamientoService.evaluar(s.getIdEntidad(), s.getMontoSolicitado(), null,
                null, s.getIdPrestamoOriginal(), codigoPetroDe(comoPrestamo));
            if (Boolean.FALSE.equals(cupo.getCupoOk())) {
                throw new IncomeException(String.join(" ", cupo.getMensajes()));
            }
        } else if (s.getTasa() == null || s.getTasa() <= 0.0) {
            throw new IncomeException("PARAMETRO_INVALIDO: la tasa de la reestructuración es obligatoria");
        }
        if (s.getIdPrestamoOriginal() != null) {
            // El original es del mismo partícipe, está vivo, cumple las reglas y el monto cumple RN7/RN8; una solicitud en curso
            // que ya lo cancela también lo impide (con esta solicitud excluida).
            sustitucionPrestamoService.validarAlGuardarSolicitud(comoPrestamo, s.getCodigo());
        }

        LocalDateTime ahora = LocalDateTime.now();
        if (!nueva) {
            s.setUsuarioModificacion(usuario);
            s.setFechaModificacion(ahora);
        }
        s = solicitudDao.save(s, s.getCodigo());
        if (!nueva && cambiaLoQueSeAprueba) {
            // Como B4 en PRST: si cambia lo que se aprueba, la aprobacion vuelve a empezar y la tabla y la foto ya no valen.
            // Con una condicion del comite abierta (sql/442) el ajuste NO reinicia los niveles anteriores: la solicitud vuelve al comite (el monto ya se valido arriba).
            if (condicionAbierta == null) {
                nivelAprobacionService.invalidarAprobacionesSolicitud(s.getCodigo(), "CAMBIO_SOLICITUD");
            }
            detalleDao.deleteBySolicitud(s.getCodigo());
            s.setValorCuota(null);
            s.setFechaFin(null);
            s.setTotalCapital(null);
            s.setTotalInteres(null);
            s.setTotalPrestamo(null);
            s.setFotoDeudor(null);
            s.setFotoGarantes(null);
            s.setFechaFoto(null);
            s.setExcepcionUsuario(null);
            s.setExcepcionFecha(null);
            s.setExcepcionMotivo(null);
            solicitudDao.save(s, s.getCodigo());
        }
        if (nueva) {
            evento(s, usuario, "INGRESO", null, s.getEstado(), null, null, "Canal " + s.getCanal());
        } else {
            evento(s, usuario, "MODIFICACION", null, null, null, null, cambiaLoQueSeAprueba ? "Cambió lo que se aprueba: se invalidó la tabla y las aprobaciones" : null);
        }
        return s;
    }

    /** Si el cuerpo cambia algo de lo que se evalua o se aprueba (monto, plazo, tasa, producto, fecha, partícipe, original, tipo). */
    private boolean cambia(SolicitudPrestamo actual, SolicitudPrestamo nuevo) {
        return !java.util.Objects.equals(actual.getMontoSolicitado(), nuevo.getMontoSolicitado())
            || !java.util.Objects.equals(actual.getPlazo(), nuevo.getPlazo())
            || !java.util.Objects.equals(actual.getTasa(), nuevo.getTasa())
            || !java.util.Objects.equals(actual.getIdProducto(), nuevo.getIdProducto())
            || !java.util.Objects.equals(actual.getFechaInicio(), nuevo.getFechaInicio())
            || !java.util.Objects.equals(actual.getIdEntidad(), nuevo.getIdEntidad())
            || !java.util.Objects.equals(actual.getIdPrestamoOriginal(), nuevo.getIdPrestamoOriginal())
            || !java.util.Objects.equals(actual.getTipoAmortizacion(), nuevo.getTipoAmortizacion() != null ? nuevo.getTipoAmortizacion() : Long.valueOf(1L))
            || !java.util.Objects.equals(actual.getCuotaCero(), nuevo.getCuotaCero() != null ? nuevo.getCuotaCero() : Long.valueOf(0L));
    }

    // ------------------------------------------------------------------ simulacion

    @Override
    public SimulacionSolicitud simular(Long idSolicitud, String usuario) throws Throwable {
        exigeActiva();
        System.out.println("SolicitudPrestamoService.simular - solicitud: " + idSolicitud);
        usuarioValidacionService.validar(usuario);
        SolicitudPrestamo s = cargar(idSolicitud);
        if (!ReglaSolicitud.editable(s.getEstado())) {
            throw new IncomeException(ReglaSolicitud.CODIGO_TRANSICION + ": la tabla solo se simula con la solicitud INGRESADA o DEVUELTA.");
        }
        Prestamo comoPrestamo = comoPrestamo(s);
        List<CuotaProyectada> tabla = prestamoService.simularTabla(comoPrestamo, s.getCuotaCero());
        detalleDao.deleteBySolicitud(s.getCodigo());
        double capital = 0.0;
        double interes = 0.0;
        LocalDateTime ultima = null;
        Double cuotaUno = null;
        Double cuotaDos = null;
        for (CuotaProyectada c : tabla) {
            SolicitudDetalle d = new SolicitudDetalle();
            d.setIdSolicitud(s.getCodigo());
            d.setNumeroCuota(c.getNumeroCuota());
            d.setFechaVencimiento(c.getFechaVencimiento());
            d.setCapital(c.getCapital());
            d.setInteres(c.getInteres());
            d.setDesgravamen(c.getDesgravamen());
            d.setOtros(c.getSeguroIncendio());
            d.setCuota(c.getCuota());
            d.setTotal(c.getTotal());
            d.setSaldoCapital(c.getSaldoCapital());
            detalleDao.save(d, null);
            capital += nvl(c.getCapital());
            interes += nvl(c.getInteres());
            if (c.getFechaVencimiento() != null) {
                ultima = c.getFechaVencimiento();
            }
            if (c.getNumeroCuota() != null && c.getNumeroCuota() == 1.0) {
                cuotaUno = c.getCuota();
            } else if (c.getNumeroCuota() != null && c.getNumeroCuota() == 2.0) {
                cuotaDos = c.getCuota();
            }
        }
        // El mismo criterio de PRSTVLCT: francesa, la cuota 2; alemana, la primera regular.
        double representativa = (s.getTipoAmortizacion() != null && s.getTipoAmortizacion() == 1L && cuotaDos != null)
            ? cuotaDos : (cuotaUno != null ? cuotaUno : 0.0);
        s.setValorCuota(redondear(representativa));
        s.setFechaFin(ultima);
        s.setTotalCapital(redondear(capital));
        s.setTotalInteres(redondear(interes));
        s.setTotalPrestamo(redondear(capital + interes));
        // La tabla cambio: la foto de la evaluacion y las aprobaciones ya no valen.
        s.setFotoDeudor(null);
        s.setFotoGarantes(null);
        s.setFechaFoto(null);
        nivelAprobacionService.invalidarAprobacionesSolicitud(s.getCodigo(), "TABLA_SIMULADA");
        s = solicitudDao.save(s, s.getCodigo());
        SimulacionSolicitud r = new SimulacionSolicitud();
        r.solicitud = s;
        r.cuotas = detalleDao.selectBySolicitud(s.getCodigo());
        r.valorCuota = s.getValorCuota();
        r.totalInteres = s.getTotalInteres();
        r.totalPrestamo = s.getTotalPrestamo();
        r.fechaUltimaCuota = s.getFechaFin();
        return r;
    }

    // ------------------------------------------------------------------ evaluacion

    @Override
    public EvaluacionSolicitud evaluar(Long idSolicitud, String usuario) throws Throwable {
        exigeActiva();
        System.out.println("SolicitudPrestamoService.evaluar - solicitud: " + idSolicitud);
        usuario = usuarioValidacionService.validar(usuario);
        SolicitudPrestamo s = cargar(idSolicitud);
        if (s.getEstado() != null && (s.getEstado() == EstadoSolicitud.APROBADA || s.getEstado() == EstadoSolicitud.RECHAZADA
                || s.getEstado() == EstadoSolicitud.DESISTIDA)) {
            throw new IncomeException(ReglaSolicitud.CODIGO_TRANSICION + ": la solicitud está en "
                + ReglaSolicitud.nombreEstado(s.getEstado()) + "; su evaluación ya no cambia.");
        }
        EvaluacionSolicitud ev = evaluarYGuardar(s);
        evento(s, usuario, "FOTO_EVALUACION", null, null, null, null, ev.pasa ? "Pasa" : "No pasa: " + ev.impedimento);
        return ev;
    }

    /** Evalua al deudor y a cada garante, guarda la foto en la solicitud y dice si puede avanzar. */
    private EvaluacionSolicitud evaluarYGuardar(SolicitudPrestamo s) throws Throwable {
        Prestamo comoPrestamo = comoPrestamo(s);
        List<SolicitudDetalle> tabla = detalleDao.selectBySolicitud(s.getCodigo());
        Double cuotaUno = null;
        for (SolicitudDetalle d : tabla) {
            if (d.getNumeroCuota() != null && d.getNumeroCuota() == 1.0) {
                cuotaUno = d.getTotal() != null ? d.getTotal() : nvl(d.getCapital()) + nvl(d.getInteres()) + nvl(d.getDesgravamen()) + nvl(d.getOtros());
            }
        }
        EvaluacionSolicitud r = new EvaluacionSolicitud();
        r.idSolicitud = s.getCodigo();
        r.fecha = LocalDateTime.now();
        r.deudor = evaluacionOtorgamientoService.evaluar(s.getIdEntidad(), s.getMontoSolicitado(), cuotaUno, null,
            s.getIdPrestamoOriginal(), codigoPetroDe(comoPrestamo), new ContextoReglas((int) operacionDe(s, comoPrestamo), s.getCodigo(), s.getPlazo()));
        // Literal g de la politica: la capacidad del garante se evalua solo cuando la solicitud tiene garante.
        for (GarantePrestamo g : garantesActivos(s.getCodigo())) {
            EvaluacionGarante eg = new EvaluacionGarante();
            eg.idGarante = g.getCodigo();
            eg.idEntidad = g.getIdEntidad();
            eg.nombre = g.getNombre();
            if (g.getIdEntidad() != null) {
                eg.evaluacion = evaluacionOtorgamientoService.evaluar(g.getIdEntidad(), null, null, null, null, null);
            }
            r.garantes.add(eg);
        }
        boolean sinRemuneracion = r.deudor.getRemuneracion() == null || r.deudor.getRemuneracion() <= 0.0;
        r.hayExcepcion = s.getExcepcionUsuario() != null;
        r.impedimento = ReglaSolicitud.errorDeCapacidad(r.deudor.getMensajes(), sinRemuneracion, r.hayExcepcion, Boolean.TRUE.equals(r.deudor.getExcedeTopeExcepcion()));
        r.pasa = r.deudor.getMensajes().isEmpty() && !sinRemuneracion;
        s.setFotoDeudor(aJson(r.deudor));
        s.setFotoGarantes(aJson(r.garantes));
        s.setFechaFoto(r.fecha);
        solicitudDao.save(s, s.getCodigo());
        return r;
    }

    // ------------------------------------------------------------------ ciclo

    @Override
    public SolicitudPrestamo enviar(Long idSolicitud, String usuario) throws Throwable {
        exigeActiva();
        System.out.println("SolicitudPrestamoService.enviar - solicitud: " + idSolicitud);
        usuario = usuarioValidacionService.validar(usuario);
        Long idUsuario = usuarioValidacionService.idPorNombre(usuario);
        SolicitudPrestamo s = cargar(idSolicitud);
        exige(ReglaSolicitud.errorDeTransicion(s.getEstado(), EstadoSolicitud.EN_APROBACION));
        validarParaAvanzar(s, idUsuario);
        // saa.crd.comitePorMarca: los requisitos y adjuntos solo se editan INGRESADA o DEVUELTA (con aprobaciones aun vigentes si vino devuelta), asi que el
        // reenvio es el momento de volver a rutear. Con una condicion del comite abierta no se re-rutea: el reenvio solo vuelve al comite.
        int reiniciadas = sesionComiteService.condicionAbierta(s.getCodigo()) == null
            ? nivelAprobacionService.reenrutarPorComite(s, tipoPrestamoId(productoDe(s))) : 0;
        exigeSoloComiteSiHayCondicion(s);
        Long anterior = s.getEstado();
        s.setEstado(Long.valueOf(EstadoSolicitud.EN_APROBACION));
        s.setFechaEstado(LocalDateTime.now());
        s.setUsuarioEnvio(usuario);
        s.setFechaEnvio(LocalDateTime.now());
        s.setMotivoDecision(null);
        s = solicitudDao.save(s, s.getCodigo());
        evento(s, usuario, "ENVIO", anterior, s.getEstado(), null, null,
            reiniciadas > 0 ? "Pasa a la regla de comite; se reiniciaron " + reiniciadas + " aprobaciones" : null);
        return s;
    }

    /** Completitud, regla de niveles resuelta, reestructuracion sin interes ni mora y evaluacion (o excepcion). Lanza con el motivo. */
    private void validarParaAvanzar(SolicitudPrestamo s, Long idUsuario) throws Throwable {
        Prestamo comoPrestamo = comoPrestamo(s);
        long operacion = operacionDe(s, comoPrestamo);
        // Las reglas del guardado se vuelven a correr: el original pudo cambiar (pagos, otra sustitucion, interes o mora).
        if (s.getIdPrestamoOriginal() != null) {
            sustitucionPrestamoService.validarAlGuardarSolicitud(comoPrestamo, s.getCodigo());
        }
        Producto producto = productoDe(s);
        String tipo = tipoPrestamoNombre(producto);
        boolean garantiaReal = "PRENDARIO".equals(tipo) || "HIPOTECARIO".equals(tipo);
        List<String> requisitos = new ArrayList<String>();
        for (RequisitosPrestamo r : solicitudDao.selectRequisitos(s.getCodigo())) {
            if (r.getValidado() != null && r.getValidado() == 1L && r.getTipoRequisito() != null
                    && (r.getEstado() == null || r.getEstado() == Estado.ACTIVO)) {
                requisitos.add(r.getTipoRequisito().getNombre());
            }
        }
        boolean hayInforme = false;
        for (Adjunto a : solicitudDao.selectAdjuntos(s.getCodigo())) {
            if (a.getTipoAdjunto() != null && ReglaSolicitud.normalizar(a.getTipoAdjunto().getNombre())
                    .equals(ReglaSolicitud.normalizar(ReglaSolicitud.ADJUNTO_INFORME_LEGAL))
                    && (a.getEstado() == null || a.getEstado() == Estado.ACTIVO)) {
                hayInforme = true;
            }
        }
        List<String> faltan = ReglaSolicitud.faltantes((int) operacion, !detalleDao.selectBySolicitud(s.getCodigo()).isEmpty(),
            garantiaReal, s.getValorAsegurado(), requisitos, garantiaReal, hayInforme, s.getInformeLegalVigente(),
            s.getInformeLegalCubre());
        faltan = conDocumentosObligatorios(faltan, s, operacion);
        exige(ReglaSolicitud.errorDeCompletitud(faltan));

        // Opcion A (saa.crd.reestructuracionSoloCapital): el monto no pasa del capital pendiente.
        if (operacion == ReglaSolicitud.OPERACION_REESTRUCTURACION && ReglaSolicitud.soloCapitalActiva()) {
            SustituiblePrestamo original = sustitucionPrestamoService.evaluarOriginal(s.getIdPrestamoOriginal(),
                SustitucionPrestamoService.TIPO_REESTRUCTURACION, s.getCodigo());
            if (original.getDesglose() != null) {
                exige(ReglaSolicitud.errorDeMontoReestructuracion((int) operacion, s.getMontoSolicitado(), original.getDesglose().getCapital()));
            }
        }

        // La regla de niveles tiene que resolverse (o no haber reglas): si no, se rechaza ahora y no al final.
        EstadoAprobacionPrestamo estado = nivelAprobacionService.estadoAprobacionSolicitud(s, tipoPrestamoId(producto), idUsuario);
        if (!estado.isSinNiveles() && estado.getRegla() == null && estado.getMensaje() != null) {
            throw new IncomeException(estado.getMensaje());
        }
        if (estado.getRegla() != null && estado.getMensaje() != null && estado.getNiveles().isEmpty()) {
            throw new IncomeException(estado.getMensaje());
        }

        // La evaluacion (foto) y la excepcion.
        EvaluacionSolicitud ev = evaluarYGuardar(s);
        exige(ev.impedimento);
    }

    @Override
    public ResultadoAprobacionSolicitud aprobar(Long idSolicitud, String usuario, String observacion, String numeroActa,
            LocalDate fechaActa, Long idEmpresa, LocalDate fechaContable) throws Throwable {
        return aprobarSolicitud(idSolicitud, usuario, observacion, numeroActa, fechaActa, idEmpresa, fechaContable, false);
    }

    @Override
    public ResultadoAprobacionSolicitud confirmarCondicion(Long idSolicitud, String usuario, String observacion, String numeroActa,
            LocalDate fechaActa, Long idEmpresa, LocalDate fechaContable) throws Throwable {
        return aprobarSolicitud(idSolicitud, usuario, observacion, numeroActa, fechaActa, idEmpresa, fechaContable, true);
    }

    private ResultadoAprobacionSolicitud aprobarSolicitud(Long idSolicitud, String usuario, String observacion, String numeroActa,
            LocalDate fechaActa, Long idEmpresa, LocalDate fechaContable, boolean confirmando) throws Throwable {
        exigeActiva();
        System.out.println("SolicitudPrestamoService.aprobar - solicitud: " + idSolicitud + " - usuario: " + usuario);
        usuario = usuarioValidacionService.validar(usuario);
        Long idUsuario = usuarioValidacionService.idPorNombre(usuario);
        SolicitudPrestamo s = cargar(idSolicitud);
        // sql/442: con una condicion del comite abierta la solicitud solo se aprueba CONFIRMANDOLA desde su sesion.
        SesionComiteSolicitud abierta = sesionComiteService.condicionAbierta(idSolicitud);
        exige(ReglaSesionComite.errorDeAprobacion(idSolicitud, abierta != null, confirmando, abierta != null ? abierta.getIdSesion() : null));
        if (confirmando) {
            exige(ReglaSesionComite.errorDeAjuste(abierta.getMontoOriginal(), abierta.getMontoMaximo(), abierta.getCuotaMaxima(), s.getMontoSolicitado(), s.getValorCuota()));
        }
        exige(ReglaSolicitud.errorDeTransicion(s.getEstado(), EstadoSolicitud.APROBADA));
        exige(ReglaSolicitud.errorDeActa(numeroActa, fechaActa, LocalDate.now()));
        validarParaAvanzar(s, idUsuario);
        Producto producto = productoDe(s);

        ResultadoNivelAprobacion nivel = nivelAprobacionService.registrarAprobacionSolicitud(s, tipoPrestamoId(producto), idUsuario,
            usuario, observacion, numeroActa, fechaActa);
        ResultadoAprobacionSolicitud r = new ResultadoAprobacionSolicitud();
        r.solicitud = s;
        if (nivel.isConNiveles()) {
            evento(s, usuario, "DECISION_NIVEL", null, null, nivel.getOrdenAprobado(), nivel.getNombreNivel(),
                "Aprobó el nivel con el acta " + numeroActa.trim() + " del " + fechaActa);
            if (!nivel.isEsUltimo()) {
                r.aprobacionCompleta = false;
                r.nivelAprobado = nivel.getOrdenAprobado();
                r.totalNiveles = nivel.getTotalNiveles();
                r.siguienteNivel = nivel.getSiguienteNivel();
                r.mensaje = "Nivel " + nivel.getOrdenAprobado() + " de " + nivel.getTotalNiveles() + " aprobado; falta: " + nivel.getSiguienteNivel();
                return r;
            }
            r.nivelAprobado = nivel.getOrdenAprobado();
            r.totalNiveles = nivel.getTotalNiveles();
        } else {
            evento(s, usuario, "DECISION_NIVEL", null, null, null, null,
                "Aprobación en un paso (sin niveles configurados) con el acta " + numeroActa.trim() + " del " + fechaActa);
        }

        // El ultimo nivel: el prestamo nace en la MISMA transaccion. Si algo falla, la decision del nivel se revierte con todo.
        Prestamo nuevo = comoPrestamoPersistible(s);
        Prestamo creado = prestamoService.crearDesdeSolicitud(nuevo, s.getCuotaCero());
        String diferencia = ReglaSolicitud.diferenciaDeTablas(cuotasSimuladas(s.getCodigo()), cuotasReales(creado.getCodigo()));
        exige(ReglaSolicitud.errorDeTablaDifiere(diferencia));

        // Enlazar ANTES de aprobar: la solicitud ya no cuenta como «sustitucion en curso» de su propio original.
        s.setIdPrestamo(creado.getCodigo());
        solicitudDao.save(s, s.getCodigo());
        solicitudDao.vincularPrestamo(s.getCodigo(), creado);
        em.flush();

        ResultadoAprobacionPrestamo aprobado = prestamoService.aprobarDesdeSolicitud(creado.getCodigo(), usuario, observacion,
            idEmpresa, fechaContable);
        Prestamo prestamo = aprobado.getPrestamo();

        Long anterior = s.getEstado();
        s.setEstado(Long.valueOf(EstadoSolicitud.APROBADA));
        s.setFechaEstado(LocalDateTime.now());
        s.setUsuarioDecision(usuario);
        s.setFechaDecision(LocalDateTime.now());
        s = solicitudDao.save(s, s.getCodigo());
        evento(s, usuario, "APROBACION", anterior, s.getEstado(), null, null,
            "Préstamo " + prestamo.getCodigo() + (prestamo.getIdAsoprep() != null ? ", operación " + prestamo.getIdAsoprep() : ""));
        r.solicitud = s;
        r.aprobacionCompleta = true;
        r.idPrestamo = prestamo.getCodigo();
        r.idAsoprep = prestamo.getIdAsoprep();
        r.estadoPrestamo = prestamo.getIdEstado();
        r.mensaje = aprobado.getMensaje();
        return r;
    }

    @Override
    public SolicitudPrestamo rechazar(Long idSolicitud, String usuario, String motivo, String numeroActa, LocalDate fechaActa)
            throws Throwable {
        exigeActiva();
        System.out.println("SolicitudPrestamoService.rechazar - solicitud: " + idSolicitud);
        usuario = usuarioValidacionService.validar(usuario);
        Long idUsuario = usuarioValidacionService.idPorNombre(usuario);
        SolicitudPrestamo s = cargar(idSolicitud);
        exige(ReglaSolicitud.errorDeTransicion(s.getEstado(), EstadoSolicitud.RECHAZADA));
        exige(ReglaSolicitud.errorDeMotivo(EstadoSolicitud.RECHAZADA, motivo));
        exige(ReglaSolicitud.errorDeActa(numeroActa, fechaActa, LocalDate.now()));
        nivelAprobacionService.registrarRechazoSolicitud(s, tipoPrestamoId(productoDe(s)), idUsuario, usuario, motivo, numeroActa, fechaActa);
        return cerrar(s, usuario, EstadoSolicitud.RECHAZADA, "RECHAZO", motivo + " (acta " + numeroActa.trim() + " del " + fechaActa + ")", motivo);
    }

    @Override
    public SolicitudPrestamo devolver(Long idSolicitud, String usuario, String motivo, String numeroActa, LocalDate fechaActa)
            throws Throwable {
        exigeActiva();
        System.out.println("SolicitudPrestamoService.devolver - solicitud: " + idSolicitud);
        usuario = usuarioValidacionService.validar(usuario);
        Long idUsuario = usuarioValidacionService.idPorNombre(usuario);
        SolicitudPrestamo s = cargar(idSolicitud);
        exige(ReglaSolicitud.errorDeTransicion(s.getEstado(), EstadoSolicitud.DEVUELTA));
        exige(ReglaSolicitud.errorDeMotivo(EstadoSolicitud.DEVUELTA, motivo));
        if (numeroActa != null && !numeroActa.trim().isEmpty() || fechaActa != null) {
            exige(ReglaSolicitud.errorDeActa(numeroActa, fechaActa, LocalDate.now()));
        }
        if (!nivelAprobacionService.usuarioEsDeAlgunNivel(s, tipoPrestamoId(productoDe(s)), idUsuario)) {
            throw new IncomeException("El usuario " + usuario + " no pertenece a ningún nivel de aprobación; no puede devolver esta solicitud");
        }
        // Se invalidan las aprobaciones de nivel (como hoy al cambiar el monto).
        nivelAprobacionService.invalidarAprobacionesSolicitud(s.getCodigo(), "DEVUELTA");
        String nota = motivo + (numeroActa != null && !numeroActa.trim().isEmpty() ? " (acta " + numeroActa.trim() + " del " + fechaActa + ")" : "");
        Long anterior = s.getEstado();
        s.setEstado(Long.valueOf(EstadoSolicitud.DEVUELTA));
        s.setFechaEstado(LocalDateTime.now());
        s.setMotivoDecision(truncar(motivo, 1000));
        s = solicitudDao.save(s, s.getCodigo());
        evento(s, usuario, "DEVOLUCION", anterior, s.getEstado(), null, null, nota);
        return s;
    }

    @Override
    public SolicitudPrestamo devolverPorCondiciones(Long idSolicitud, String usuario, String condicion, String numeroActa, LocalDate fechaActa) throws Throwable {
        exigeActiva();
        System.out.println("SolicitudPrestamoService.devolverPorCondiciones - solicitud: " + idSolicitud);
        usuario = usuarioValidacionService.validar(usuario);
        Long idUsuario = usuarioValidacionService.idPorNombre(usuario);
        SolicitudPrestamo s = cargar(idSolicitud);
        exige(ReglaSolicitud.errorDeTransicion(s.getEstado(), EstadoSolicitud.DEVUELTA));
        exige(ReglaSolicitud.errorDeMotivo(EstadoSolicitud.DEVUELTA, condicion));
        exige(ReglaSolicitud.errorDeActa(numeroActa, fechaActa, LocalDate.now()));
        if (!nivelAprobacionService.usuarioEsDeNivelComite(s, tipoPrestamoId(productoDe(s)), idUsuario)) {
            throw new IncomeException("El usuario " + usuario + " no pertenece a un nivel de comite; no puede devolver esta solicitud con condiciones");
        }
        // A diferencia de devolver(): NO invalida las aprobaciones de los niveles anteriores; al reenviarla vuelve al comite.
        Long anterior = s.getEstado();
        s.setEstado(Long.valueOf(EstadoSolicitud.DEVUELTA));
        s.setFechaEstado(LocalDateTime.now());
        s.setMotivoDecision(truncar(condicion, 1000));
        s = solicitudDao.save(s, s.getCodigo());
        evento(s, usuario, "DEVOLUCION_CONDICIONES", anterior, s.getEstado(), null, null,
            condicion + " (acta " + numeroActa.trim() + " del " + fechaActa + ")");
        return s;
    }

    /** Con una condicion del comite abierta, el reenvio solo puede volver al nivel de comite y la solicitud ajustada cumple los maximos. */
    private void exigeSoloComiteSiHayCondicion(SolicitudPrestamo s) throws Throwable {
        SesionComiteSolicitud abierta = sesionComiteService.condicionAbierta(s.getCodigo());
        if (abierta == null) {
            return;
        }
        exige(ReglaSesionComite.errorDeAjuste(abierta.getMontoOriginal(), abierta.getMontoMaximo(), abierta.getCuotaMaxima(), s.getMontoSolicitado(), s.getValorCuota()));
        EstadoAprobacionPrestamo e = nivelAprobacionService.estadoAprobacionSolicitud(s, tipoPrestamoId(productoDe(s)), null);
        boolean enComite = false;
        if (e != null && e.getNivelPendiente() != null) {
            for (EstadoAprobacionPrestamo.NivelEstado n : e.getNiveles()) {
                if (e.getNivelPendiente().equals(n.getOrden())) {
                    enComite = n.isEsComite();
                }
            }
        }
        exige(ReglaSesionComite.errorDeReenvio(s.getCodigo(), true, enComite));
    }

    @Override
    public SolicitudPrestamo desistir(Long idSolicitud, String usuario, String motivo) throws Throwable {
        exigeActiva();
        System.out.println("SolicitudPrestamoService.desistir - solicitud: " + idSolicitud);
        usuario = usuarioValidacionService.validar(usuario);
        SolicitudPrestamo s = cargar(idSolicitud);
        exige(ReglaSolicitud.errorDeTransicion(s.getEstado(), EstadoSolicitud.DESISTIDA));
        exige(ReglaSolicitud.errorDeMotivo(EstadoSolicitud.DESISTIDA, motivo));
        return cerrar(s, usuario, EstadoSolicitud.DESISTIDA, "DESISTIMIENTO", motivo, motivo);
    }

    private SolicitudPrestamo cerrar(SolicitudPrestamo s, String usuario, int estadoFinal, String evento, String nota, String motivo)
            throws Throwable {
        Long anterior = s.getEstado();
        s.setEstado(Long.valueOf(estadoFinal));
        s.setFechaEstado(LocalDateTime.now());
        s.setUsuarioDecision(usuario);
        s.setFechaDecision(LocalDateTime.now());
        s.setMotivoDecision(truncar(motivo, 1000));
        s = solicitudDao.save(s, s.getCodigo());
        evento(s, usuario, evento, anterior, s.getEstado(), null, null, nota);
        return s;
    }

    @Override
    public SolicitudPrestamo registrarExcepcion(Long idSolicitud, String usuario, String motivo) throws Throwable {
        exigeActiva();
        System.out.println("SolicitudPrestamoService.registrarExcepcion - solicitud: " + idSolicitud);
        usuario = usuarioValidacionService.validar(usuario);
        Long idUsuario = usuarioValidacionService.idPorNombre(usuario);
        SolicitudPrestamo s = cargar(idSolicitud);
        if (s.getEstado() == null || s.getEstado() == EstadoSolicitud.APROBADA || s.getEstado() == EstadoSolicitud.RECHAZADA
                || s.getEstado() == EstadoSolicitud.DESISTIDA) {
            throw new IncomeException(ReglaSolicitud.CODIGO_TRANSICION + ": la solicitud está en "
                + ReglaSolicitud.nombreEstado(s.getEstado()) + "; ya no admite excepción.");
        }
        boolean esComite = nivelAprobacionService.usuarioEsDeNivelComite(s, tipoPrestamoId(productoDe(s)), idUsuario);
        exige(ReglaSolicitud.errorDeExcepcion(esComite, motivo));
        if (ReglaOtorgamiento.activa()) {
            EvaluacionOtorgamiento foto = desdeJson(s.getFotoDeudor(), EvaluacionOtorgamiento.class);
            exige(ReglaSolicitud.errorDeExcepcionTope(foto != null && Boolean.TRUE.equals(foto.getExcedeTopeExcepcion())));
        }
        s.setExcepcionUsuario(usuario);
        s.setExcepcionFecha(LocalDateTime.now());
        s.setExcepcionMotivo(truncar(motivo, 1000));
        s = solicitudDao.save(s, s.getCodigo());
        // saa.crd.comitePorMarca: la excepcion de capacidad manda a comite; si ya habia aprobaciones de otra regla, arranca la regla de comite.
        int reiniciadas = nivelAprobacionService.reenrutarPorComite(s, tipoPrestamoId(productoDe(s)));
        evento(s, usuario, "EXCEPCION", null, null, null, null, motivo + (reiniciadas > 0 ? " (pasa a la regla de comite; se reiniciaron " + reiniciadas + " aprobaciones)" : ""));
        return s;
    }

    @Override
    public SolicitudPrestamo marcarInformeLegal(Long idSolicitud, String usuario, boolean vigente, boolean cubreMonto) throws Throwable {
        exigeActiva();
        System.out.println("SolicitudPrestamoService.marcarInformeLegal - solicitud: " + idSolicitud);
        usuario = usuarioValidacionService.validar(usuario);
        SolicitudPrestamo s = cargar(idSolicitud);
        if (s.getEstado() == null || s.getEstado() == EstadoSolicitud.APROBADA || s.getEstado() == EstadoSolicitud.RECHAZADA
                || s.getEstado() == EstadoSolicitud.DESISTIDA) {
            throw new IncomeException(ReglaSolicitud.CODIGO_TRANSICION + ": la solicitud está en "
                + ReglaSolicitud.nombreEstado(s.getEstado()) + "; el informe legal ya no cambia.");
        }
        s.setInformeLegalVigente(vigente ? 1L : 0L);
        s.setInformeLegalCubre(cubreMonto ? 1L : 0L);
        s.setInformeLegalUsuario(usuario);
        s.setInformeLegalFecha(LocalDateTime.now());
        s = solicitudDao.save(s, s.getCodigo());
        evento(s, usuario, "INFORME_LEGAL", null, null, null, null, "Vigente: " + (vigente ? "sí" : "no") + "; cubre el monto: " + (cubreMonto ? "sí" : "no"));
        return s;
    }

    // ------------------------------------------------------------------ garante

    @Override
    public GarantePrestamo guardarGarante(Long idSolicitud, GarantePrestamo garante, String usuario) throws Throwable {
        exigeActiva();
        System.out.println("SolicitudPrestamoService.guardarGarante - solicitud: " + idSolicitud);
        usuario = usuarioValidacionService.validar(usuario);
        SolicitudPrestamo s = cargar(idSolicitud);
        if (!ReglaSolicitud.editable(s.getEstado())) {
            throw new IncomeException("El garante solo se agrega o cambia con la solicitud INGRESADA o DEVUELTA; está en "
                + ReglaSolicitud.nombreEstado(s.getEstado()));
        }
        if (garante == null || garante.getIdEntidad() == null) {
            throw new IncomeException("El garante debe ser partícipe del fondo: indique el partícipe (idEntidad)");
        }
        if (garante.getIdEntidad().equals(s.getIdEntidad())) {
            throw new IncomeException("El garante no puede ser el mismo deudor de la solicitud");
        }
        Entidad entidad = entidadDaoService.find(new Entidad(), garante.getIdEntidad());
        if (entidad == null) {
            throw new IncomeException("No existe el partícipe " + garante.getIdEntidad() + " indicado como garante");
        }
        garante.setNombre(entidad.getRazonSocial());
        garante.setCedula(entidad.getNumeroIdentificacion());
        Entidad deudor = entidadDaoService.find(new Entidad(), s.getIdEntidad());
        if (deudor != null && deudor.getNumeroIdentificacion() != null && deudor.getNumeroIdentificacion().trim().equals(garante.getCedula().trim())) {
            throw new IncomeException("El garante no puede ser el mismo deudor de la solicitud");
        }
        List<GarantePrestamo> activos = garantesActivos(s.getCodigo());
        garante.setIdSolicitud(s.getCodigo());
        garante.setIdPrestamo(null);
        if (garante.getCodigo() == null) {
            if (!activos.isEmpty()) {
                throw new IncomeException("La solicitud " + s.getCodigo() + " ya tiene un garante activo (" + activos.get(0).getNombre()
                    + "); edítelo o anúlelo antes de agregar otro");
            }
            garante.setEstado(Long.valueOf(Estado.ACTIVO));
            garante.setUsuarioRegistro(usuario);
            garante.setFechaRegistro(LocalDateTime.now());
        } else {
            GarantePrestamo existente = em.find(GarantePrestamo.class, garante.getCodigo());
            if (existente == null || !s.getCodigo().equals(existente.getIdSolicitud())) {
                throw new IncomeException("El garante " + garante.getCodigo() + " no es de la solicitud " + s.getCodigo());
            }
            if (existente.getEstado() == null || existente.getEstado() != Estado.ACTIVO) {
                throw new IncomeException("El garante " + garante.getCodigo() + " está anulado; agregue uno nuevo");
            }
            garante.setEstado(existente.getEstado());
            garante.setUsuarioRegistro(existente.getUsuarioRegistro());
            garante.setFechaRegistro(existente.getFechaRegistro());
            garante.setUsuarioModificacion(usuario);
            garante.setFechaModificacion(LocalDateTime.now());
        }
        GarantePrestamo guardado = em.merge(garante);
        em.flush();
        // Cambia el garante: la foto de la evaluacion ya no vale.
        s.setFotoGarantes(null);
        s.setFechaFoto(null);
        solicitudDao.save(s, s.getCodigo());
        return guardado;
    }

    @Override
    public GarantePrestamo anularGarante(Long idSolicitud, Long idGarante, String usuario) throws Throwable {
        exigeActiva();
        System.out.println("SolicitudPrestamoService.anularGarante - solicitud: " + idSolicitud + " - garante: " + idGarante);
        usuario = usuarioValidacionService.validar(usuario);
        SolicitudPrestamo s = cargar(idSolicitud);
        if (!ReglaSolicitud.editable(s.getEstado())) {
            throw new IncomeException("El garante solo se anula con la solicitud INGRESADA o DEVUELTA; está en "
                + ReglaSolicitud.nombreEstado(s.getEstado()));
        }
        GarantePrestamo g = idGarante != null ? em.find(GarantePrestamo.class, idGarante) : null;
        if (g == null || !s.getCodigo().equals(g.getIdSolicitud())) {
            throw new IncomeException("El garante " + idGarante + " no es de la solicitud " + idSolicitud);
        }
        g.setEstado(Long.valueOf(Estado.INACTIVO));
        g.setUsuarioModificacion(usuario);
        g.setFechaModificacion(LocalDateTime.now());
        s.setFotoGarantes(null);
        s.setFechaFoto(null);
        solicitudDao.save(s, s.getCodigo());
        return em.merge(g);
    }

    private List<GarantePrestamo> garantesActivos(Long idSolicitud) throws Throwable {
        List<GarantePrestamo> activos = new ArrayList<GarantePrestamo>();
        for (GarantePrestamo g : solicitudDao.selectGarantes(idSolicitud)) {
            if (g.getEstado() != null && g.getEstado() == Estado.ACTIVO) {
                activos.add(g);
            }
        }
        return activos;
    }

    // ------------------------------------------------------------------ consultas

    @Override
    public List<SolicitudPrestamo> porEntidad(Long idEntidad) throws Throwable {
        exigeActiva();
        return solicitudDao.selectByEntidad(idEntidad);
    }

    @Override
    public List<SolicitudPrestamo> porEstados(List<Long> estados) throws Throwable {
        exigeActiva();
        if (estados == null || estados.isEmpty()) {
            estados = new ArrayList<Long>();
            estados.add(Long.valueOf(EstadoSolicitud.EN_APROBACION));
        }
        return solicitudDao.selectByEstados(estados);
    }

    /** El comité no ve filas anuladas o invalidadas (estado distinto de 1); el historial completo está en el seguimiento. */
    private static <T> List<T> soloVigentes(List<T> filas, java.util.function.Function<T, Long> estado) {
        List<T> vigentes = new ArrayList<T>();
        for (T f : filas) {
            Long e = estado.apply(f);
            if (e != null && e == 1L) {
                vigentes.add(f);
            }
        }
        return vigentes;
    }

    @Override
    public void exigeEditable(Long idSolicitud) throws Throwable {
        if (idSolicitud == null || !ReglaSolicitud.activa()) {
            return;
        }
        SolicitudPrestamo s = solicitudDao.find(new SolicitudPrestamo(), idSolicitud);
        if (s == null) {
            throw new IncomeException(CODIGO_NO_ENCONTRADA + ": no existe la solicitud " + idSolicitud);
        }
        String error = ReglaSolicitud.errorDeEdicion(s.getEstado());
        if (error != null) {
            throw new IncomeException(error);
        }
    }

    @Override
    public void exigeEditableParaAdjunto(Long idSolicitud, Long idTipoAdjunto) throws Throwable {
        if (idSolicitud == null || !ReglaSolicitud.activa()) {
            return;
        }
        SolicitudPrestamo s = solicitudDao.find(new SolicitudPrestamo(), idSolicitud);
        if (s == null) {
            throw new IncomeException(CODIGO_NO_ENCONTRADA + ": no existe la solicitud " + idSolicitud);
        }
        // Solo con la solicitud en aprobación hace falta saber si el tipo es el firmado exigido: se evita la consulta en los demás estados.
        boolean firmadoExigido = s.getEstado() != null && s.getEstado() == 2L && documentoImpresoService.esFirmadoExigidoDeSolicitud(idTipoAdjunto);
        String error = ReglaSolicitud.errorDeEdicionAdjunto(s.getEstado(), firmadoExigido);
        if (error != null) {
            throw new IncomeException(error);
        }
    }

    @Override
    public List<SolicitudPrestamo> bandeja(List<Long> estados, Long idUsuario, Long nivel) throws Throwable {
        List<SolicitudPrestamo> lista = porEstados(estados);
        List<SolicitudPrestamo> salida = new ArrayList<SolicitudPrestamo>();
        for (SolicitudPrestamo s : lista) {
            if (s.getEstado() != null && s.getEstado() == EstadoSolicitud.EN_APROBACION) {
                EstadoAprobacionPrestamo e = nivelAprobacionService.estadoAprobacionSolicitud(s, tipoPrestamoId(productoDe(s)), idUsuario);
                if (e != null && e.getNivelPendiente() != null) {
                    s.setNivelPendiente(e.getNivelPendiente());
                    for (EstadoAprobacionPrestamo.NivelEstado ne : e.getNiveles()) {
                        if (e.getNivelPendiente().equals(ne.getOrden())) {
                            s.setNombreNivelPendiente(ne.getNombre());
                            s.setNivelPendienteEsComite(Boolean.valueOf(ne.isEsComite()));
                        }
                    }
                }
            }
            if (ReglaSolicitud.cumpleNivel(nivel, s.getNivelPendiente())) {
                salida.add(s);
            }
        }
        return salida;
    }

    @Override
    public List<SolicitudDetalle> tablaSimulada(Long idSolicitud) throws Throwable {
        exigeActiva();
        cargar(idSolicitud);
        return detalleDao.selectBySolicitud(idSolicitud);
    }

    @Override
    public List<SolicitudEvento> seguimiento(Long idSolicitud) throws Throwable {
        exigeActiva();
        cargar(idSolicitud);
        return eventoDao.selectBySolicitud(idSolicitud);
    }

    @Override
    public List<com.saa.ejb.crd.service.ZipAdjuntos.Item> adjuntosParaZip(Long idSolicitud) throws Throwable {
        exigeActiva();
        cargar(idSolicitud);
        List<com.saa.ejb.crd.service.ZipAdjuntos.Item> items = new ArrayList<com.saa.ejb.crd.service.ZipAdjuntos.Item>();
        for (Adjunto a : solicitudDao.selectAdjuntos(idSolicitud)) {
            if (a.getEstado() == null || a.getEstado() == Estado.ACTIVO) {
                items.add(new com.saa.ejb.crd.service.ZipAdjuntos.Item(a.getTipoAdjunto() != null ? a.getTipoAdjunto().getNombre() : null,
                    a.getNombreArchivo(), a.getUrlArchivo()));
            }
        }
        if (items.isEmpty()) {
            throw new IncomeException("ADJUNTOS_NO_ENCONTRADOS: la solicitud " + idSolicitud + " no tiene adjuntos para descargar");
        }
        return items;
    }

    @Override
    public EstadoAprobacionPrestamo estadoAprobacion(Long idSolicitud, Long idUsuario) throws Throwable {
        exigeActiva();
        SolicitudPrestamo s = cargar(idSolicitud);
        EstadoAprobacionPrestamo e = nivelAprobacionService.estadoAprobacionSolicitud(s, tipoPrestamoId(productoDe(s)), idUsuario);
        // El botón de la excepción: el usuario es del Comité, la evaluación guardada no pasa y no hay ya una excepción.
        Boolean pasa = null;
        EvaluacionOtorgamiento foto = desdeJson(s.getFotoDeudor(), EvaluacionOtorgamiento.class);
        if (foto != null) {
            pasa = foto.getMensajes().isEmpty() && foto.getRemuneracion() != null && foto.getRemuneracion() > 0.0;
        }
        boolean esComite = idUsuario != null && nivelAprobacionService.usuarioEsDeNivelComite(s, tipoPrestamoId(productoDe(s)), idUsuario);
        e.setPuedeExcepcion(ReglaSolicitud.puedeExcepcion(esComite, s.getEstado(), pasa, s.getExcepcionUsuario() != null,
            foto != null && Boolean.TRUE.equals(foto.getExcedeTopeExcepcion())));
        return e;
    }

    @Override
    public ResumenSolicitudes resumen(LocalDate desde, LocalDate hasta, Long idFilial, Long idProducto) throws Throwable {
        exigeActiva();
        System.out.println("SolicitudPrestamoService.resumen - " + desde + " a " + hasta);
        LocalDate hoy = LocalDate.now();
        LocalDate h = hasta != null ? hasta : hoy;
        LocalDate d = desde != null ? desde : h.withDayOfMonth(1);
        if (d.isAfter(h)) {
            throw new IncomeException("PARAMETRO_INVALIDO: la fecha desde es posterior a la fecha hasta");
        }
        ResumenSolicitudes r = new ResumenSolicitudes();
        r.desde = d;
        r.hasta = h;
        List<SolicitudPrestamo> lista = solicitudDao.selectParaResumen(d.atStartOfDay(), h.plusDays(1).atStartOfDay(), idFilial, idProducto);
        r.total = lista.size();
        Map<Long, CifraEstado> porEstado = new LinkedHashMap<Long, CifraEstado>();
        for (long e = EstadoSolicitud.INGRESADA; e <= EstadoSolicitud.DESISTIDA; e++) {
            CifraEstado c = new CifraEstado();
            c.estado = e;
            c.nombre = ReglaSolicitud.nombreEstado(e);
            porEstado.put(e, c);
        }
        List<Long> ids = new ArrayList<Long>();
        Map<Long, SolicitudPrestamo> porId = new LinkedHashMap<Long, SolicitudPrestamo>();
        for (SolicitudPrestamo s : lista) {
            ids.add(s.getCodigo());
            porId.put(s.getCodigo(), s);
            CifraEstado c = porEstado.get(s.getEstado());
            if (c != null) {
                c.cantidad++;
                c.monto += nvl(s.getMontoSolicitado());
            }
            r.montoSolicitado += nvl(s.getMontoSolicitado());
            if (s.getEstado() != null && s.getEstado() == EstadoSolicitud.APROBADA) {
                r.montoAprobado += nvl(s.getMontoSolicitado());
            }
            String op = nombreOperacion(s.getOperacion());
            r.porOperacion.merge(op, 1L, Long::sum);
            r.porCanal.merge(s.getCanal() != null && s.getCanal() == ReglaSolicitud.CANAL_APP ? "APP" : "CREDITO", 1L, Long::sum);
        }
        r.porEstado.addAll(porEstado.values());
        r.montoSolicitado = redondear(r.montoSolicitado);
        r.montoAprobado = redondear(r.montoAprobado);

        // Tiempos desde SLEV: dias en cada estado y dias por nivel.
        List<SolicitudEvento> eventos = eventoDao.selectBySolicitudes(ids);
        Map<Long, List<SolicitudEvento>> porSolicitud = new LinkedHashMap<Long, List<SolicitudEvento>>();
        for (SolicitudEvento e : eventos) {
            porSolicitud.computeIfAbsent(e.getIdSolicitud(), k -> new ArrayList<SolicitudEvento>()).add(e);
        }
        Map<String, double[]> tEstado = new LinkedHashMap<String, double[]>();
        Map<String, double[]> tNivel = new LinkedHashMap<String, double[]>();
        LocalDateTime ahora = LocalDateTime.now();
        for (Map.Entry<Long, List<SolicitudEvento>> entry : porSolicitud.entrySet()) {
            List<SolicitudEvento> evs = entry.getValue();
            List<SolicitudEvento> cambios = new ArrayList<SolicitudEvento>();
            for (SolicitudEvento e : evs) {
                if (e.getEstadoNuevo() != null) {
                    cambios.add(e);
                }
            }
            for (int i = 0; i < cambios.size(); i++) {
                SolicitudEvento a = cambios.get(i);
                boolean final_ = a.getEstadoNuevo() == EstadoSolicitud.APROBADA || a.getEstadoNuevo() == EstadoSolicitud.RECHAZADA
                    || a.getEstadoNuevo() == EstadoSolicitud.DESISTIDA;
                if (final_ || a.getFecha() == null) {
                    continue;
                }
                LocalDateTime fin = i + 1 < cambios.size() ? cambios.get(i + 1).getFecha() : ahora;
                acumula(tEstado, ReglaSolicitud.nombreEstado(a.getEstadoNuevo()), dias(a.getFecha(), fin));
            }
            LocalDateTime inicioNivel = null;
            for (SolicitudEvento e : evs) {
                if ("ENVIO".equals(e.getEvento())) {
                    inicioNivel = e.getFecha();
                } else if ("DECISION_NIVEL".equals(e.getEvento()) && e.getOrden() != null && inicioNivel != null && e.getFecha() != null) {
                    acumula(tNivel, "Nivel " + e.getOrden() + (e.getNombreNivel() != null ? " - " + e.getNombreNivel() : ""), dias(inicioNivel, e.getFecha()));
                    inicioNivel = e.getFecha();
                }
            }
        }
        r.tiempoPorEstado = aTiempos(tEstado);
        r.tiempoPorNivel = aTiempos(tNivel);

        // Las pendientes mas viejas: en aprobacion, por fecha de envio.
        List<SolicitudPrestamo> enAprobacion = new ArrayList<SolicitudPrestamo>(solicitudDao.selectByEstados(
            java.util.Arrays.asList(Long.valueOf(EstadoSolicitud.EN_APROBACION))));
        Collections.sort(enAprobacion, new Comparator<SolicitudPrestamo>() {
            @Override
            public int compare(SolicitudPrestamo x, SolicitudPrestamo y) {
                LocalDateTime fx = x.getFechaEnvio() != null ? x.getFechaEnvio() : LocalDateTime.MAX;
                LocalDateTime fy = y.getFechaEnvio() != null ? y.getFechaEnvio() : LocalDateTime.MAX;
                return fx.compareTo(fy);
            }
        });
        for (int i = 0; i < Math.min(10, enAprobacion.size()); i++) {
            SolicitudPrestamo s = enAprobacion.get(i);
            Pendiente p = new Pendiente();
            p.idSolicitud = s.getCodigo();
            p.idEntidad = s.getIdEntidad();
            p.usuarioRegistro = s.getUsuarioRegistro();
            p.monto = s.getMontoSolicitado();
            p.fechaEnvio = s.getFechaEnvio();
            p.dias = s.getFechaEnvio() != null ? Duration.between(s.getFechaEnvio(), ahora).toDays() : 0L;
            r.pendientesMasViejas.add(p);
        }
        return r;
    }

    // ------------------------------------------------------------------ comite

    @Override
    public boolean pendienteEnComite(Long idSolicitud) throws Throwable {
        SolicitudPrestamo s = cargar(idSolicitud);
        if (s.getEstado() == null || s.getEstado().longValue() != EstadoSolicitud.EN_APROBACION) {
            return false;
        }
        EstadoAprobacionPrestamo e = nivelAprobacionService.estadoAprobacionSolicitud(s, tipoPrestamoId(productoDe(s)), null);
        if (e == null || e.getNivelPendiente() == null) {
            return false;
        }
        for (EstadoAprobacionPrestamo.NivelEstado n : e.getNiveles()) {
            if (e.getNivelPendiente().equals(n.getOrden())) {
                return n.isEsComite();
            }
        }
        return false;
    }

    @Override
    public ComiteSolicitud comite(Long idSolicitud, Long idUsuario) throws Throwable {
        exigeActiva();
        System.out.println("SolicitudPrestamoService.comite - solicitud: " + idSolicitud);
        SolicitudPrestamo s = cargar(idSolicitud);
        Producto producto = productoDe(s);
        ComiteSolicitud c = new ComiteSolicitud();
        c.solicitud = s;
        c.operacionNombre = nombreOperacion(s.getOperacion());
        c.producto = producto != null ? producto.getNombre() : null;
        LocalDateTime inicio = s.getFechaEnvio() != null ? s.getFechaEnvio() : s.getFechaRegistro();
        c.diasEnTramite = inicio != null ? Duration.between(inicio, s.getFechaDecision() != null ? s.getFechaDecision() : LocalDateTime.now()).toDays() : 0L;

        // Seguimiento y decisiones.
        c.seguimiento = eventoDao.selectBySolicitud(s.getCodigo());
        c.decisiones = soloVigentes(solicitudDao.selectDecisiones(s.getCodigo()), AprobacionPrestamo::getEstado);
        for (SolicitudEvento e : c.seguimiento) {
            LineaTiempo l = new LineaTiempo();
            l.fecha = e.getFecha();
            l.evento = e.getEvento();
            l.usuario = e.getUsuario();
            l.detalle = e.getNota();
            l.estadoNuevo = e.getEstadoNuevo();
            l.nivel = e.getNombreNivel();
            for (AprobacionPrestamo a : c.decisiones) {
                if ("DECISION_NIVEL".equals(e.getEvento()) && a.getOrden() != null && a.getOrden().equals(e.getOrden())
                        && a.getNumeroActa() != null) {
                    l.acta = a.getNumeroActa() + (a.getFechaActa() != null ? " del " + a.getFechaActa() : "");
                }
            }
            c.lineaDeTiempo.add(l);
        }

        // Aprobacion: nivel actual.
        c.estadoAprobacion = nivelAprobacionService.estadoAprobacionSolicitud(s, tipoPrestamoId(producto), idUsuario);
        if (c.estadoAprobacion.getNivelPendiente() != null) {
            for (EstadoAprobacionPrestamo.NivelEstado n : c.estadoAprobacion.getNiveles()) {
                if (c.estadoAprobacion.getNivelPendiente().equals(n.getOrden())) {
                    c.nivelActual = n.getNombre();
                }
            }
        }

        // Partícipe.
        c.participe = participe(s);

        // Sesion(es) de comite en que esta o se resolvio, con la resolucion y la razon.
        c.sesionesComite = sesionComiteService.sesionesDeSolicitud(s.getCodigo());

        // Capacidad: la foto guardada.
        EvaluacionOtorgamiento fotoDeudor = desdeJson(s.getFotoDeudor(), EvaluacionOtorgamiento.class);
        c.capacidadDeudor = fotoDeudor;
        c.fechaFoto = s.getFechaFoto();
        List<EvaluacionGarante> fotoGarantes = desdeJsonLista(s.getFotoGarantes());

        // Operación que se cancela.
        if (s.getIdPrestamoOriginal() != null) {
            SustituiblePrestamo o = sustitucionPrestamoService.evaluarOriginal(s.getIdPrestamoOriginal(),
                s.getOperacion() != null && s.getOperacion() == ReglaSolicitud.OPERACION_REESTRUCTURACION
                    ? SustitucionPrestamoService.TIPO_REESTRUCTURACION : SustitucionPrestamoService.TIPO_NOVACION, s.getCodigo());
            OperacionQueSeCancela q = new OperacionQueSeCancela();
            q.idPrestamo = o.getIdPrestamo();
            q.idAsoprep = o.getIdAsoprep();
            if (o.getDesglose() != null) {
                q.capital = o.getDesglose().getCapital();
                q.interes = o.getDesglose().getInteres();
                q.mora = o.getDesglose().getMora();
                q.seguros = o.getDesglose().getSeguros();
            }
            q.valorSustitucion = o.getValorSustitucion();
            q.puede = o.isPuede();
            q.motivo = o.getMotivo();
            c.operacionQueSeCancela = q;
        }

        // Garantes.
        for (GarantePrestamo g : garantesActivos(s.getCodigo())) {
            GaranteComite gc = new GaranteComite();
            gc.garante = g;
            for (EvaluacionGarante eg : fotoGarantes) {
                if (eg.idGarante != null && eg.idGarante.equals(g.getCodigo())) {
                    gc.evaluacion = eg.evaluacion;
                }
            }
            if (g.getIdEntidad() != null) {
                gc.prestamosVigentes = prestamosDe(g.getIdEntidad(), true);
                gc.garantiasVigentes = contarGarantiasVigentes(g.getIdEntidad());
            }
            c.garantes.add(gc);
        }

        // Garantía real.
        String tipo = tipoPrestamoNombre(producto);
        GarantiaReal gr = new GarantiaReal();
        gr.aplica = "PRENDARIO".equals(tipo) || "HIPOTECARIO".equals(tipo);
        gr.tipo = tipo;
        gr.valorAsegurado = s.getValorAsegurado();
        gr.avaluo = s.getValorGarantia();
        if (gr.aplica && s.getMontoSolicitado() != null && s.getMontoSolicitado() > 0.0 && gr.avaluo != null) {
            gr.cobertura = redondear(gr.avaluo / s.getMontoSolicitado());
        }
        gr.vigente = s.getInformeLegalVigente();
        gr.cubreMonto = s.getInformeLegalCubre();
        gr.usuarioLegal = s.getInformeLegalUsuario();
        gr.fechaMarcas = s.getInformeLegalFecha();
        c.adjuntos = soloVigentes(solicitudDao.selectAdjuntos(s.getCodigo()), Adjunto::getEstado);
        for (Adjunto a : c.adjuntos) {
            if (a.getTipoAdjunto() != null && ReglaSolicitud.normalizar(a.getTipoAdjunto().getNombre())
                    .equals(ReglaSolicitud.normalizar(ReglaSolicitud.ADJUNTO_INFORME_LEGAL))) {
                gr.hayInformeLegal = true;
            }
        }
        c.garantiaReal = gr;

        // Tabla simulada.
        SimulacionSolicitud t = new SimulacionSolicitud();
        t.solicitud = s;
        t.cuotas = detalleDao.selectBySolicitud(s.getCodigo());
        t.valorCuota = s.getValorCuota();
        t.totalInteres = s.getTotalInteres();
        t.totalPrestamo = s.getTotalPrestamo();
        t.fechaUltimaCuota = s.getFechaFin();
        c.tablaSimulada = t;

        // Requisitos y perfil.
        c.requisitosFilas = soloVigentes(solicitudDao.selectRequisitos(s.getCodigo()), RequisitosPrestamo::getEstado);
        List<String> cumplidos = new ArrayList<String>();
        for (RequisitosPrestamo rq : c.requisitosFilas) {
            RequisitoComite rc = new RequisitoComite();
            rc.requisito = rq.getTipoRequisito() != null ? rq.getTipoRequisito().getNombre() : null;
            rc.cumplido = rq.getValidado() != null && rq.getValidado() == 1L;
            rc.observacion = rq.getObservacion();
            c.requisitos.add(rc);
            if (rc.cumplido) {
                cumplidos.add(rc.requisito);
            }
        }
        c.perfilEconomico = soloVigentes(solicitudDao.selectPerfiles(s.getCodigo()), com.saa.model.crd.PerfilEconomico::getEstado);
        c.comentarios = soloVigentes(solicitudDao.selectComentarios(s.getCodigo()), com.saa.model.crd.Comentario::getEstado);

        // Semáforo.
        long operacion = s.getOperacion() != null ? s.getOperacion() : ReglaSolicitud.OPERACION_NUEVO;
        List<String> faltan = ReglaSolicitud.faltantes((int) operacion, !t.cuotas.isEmpty(), gr.aplica, s.getValorAsegurado(), cumplidos,
            gr.aplica, gr.hayInformeLegal, s.getInformeLegalVigente(), s.getInformeLegalCubre());
        faltan = conDocumentosObligatorios(faltan, s, operacion);
        if (faltan.isEmpty()) {
            c.alertas.add(new Alerta("COMPLETITUD", "VERDE", "La solicitud está completa."));
        } else {
            c.alertas.add(new Alerta("COMPLETITUD", "ROJO", "Falta " + String.join(", ", faltan) + "."));
        }
        if (fotoDeudor == null) {
            c.alertas.add(new Alerta("CAPACIDAD", "AMBAR", "Todavía no se evalúa la capacidad de pago."));
        } else {
            boolean sinRem = fotoDeudor.getRemuneracion() == null || fotoDeudor.getRemuneracion() <= 0.0;
            boolean pasa = fotoDeudor.getMensajes().isEmpty() && !sinRem;
            if (pasa) {
                c.alertas.add(new Alerta("CAPACIDAD", "VERDE", "La capacidad de pago y el cupo alcanzan."));
            } else if (s.getExcepcionUsuario() != null) {
                c.alertas.add(new Alerta("CAPACIDAD", "AMBAR", "La capacidad no alcanza; excepción del Comité registrada por " + s.getExcepcionUsuario() + "."));
            } else {
                c.alertas.add(new Alerta("CAPACIDAD", "ROJO", sinRem ? "El partícipe no tiene remuneración registrada." : String.join(" ", fotoDeudor.getMensajes())));
            }
        }
        if (s.getExcepcionUsuario() != null) {
            c.alertas.add(new Alerta("EXCEPCION", "AMBAR", "Excepción pedida: " + s.getExcepcionMotivo()));
        }
        if (gr.aplica && operacion == ReglaSolicitud.OPERACION_REESTRUCTURACION) {
            boolean ok = gr.hayInformeLegal && gr.vigente != null && gr.vigente == 1L && gr.cubreMonto != null && gr.cubreMonto == 1L;
            c.alertas.add(new Alerta("INFORME_LEGAL", ok ? "VERDE" : "ROJO", ok ? "Informe legal vigente y cubre el monto." : "Informe legal pendiente."));
        }
        for (GaranteComite gc : c.garantes) {
            if (gc.evaluacion == null) {
                c.alertas.add(new Alerta("GARANTE", "AMBAR", "Todavía no se evalúa al garante " + gc.garante.getNombre() + "."));
            } else if (gc.evaluacion.getRemuneracion() == null || gc.evaluacion.getRemuneracion() <= 0.0) {
                c.alertas.add(new Alerta("GARANTE", "AMBAR", "El garante " + gc.garante.getNombre() + " no tiene remuneración registrada."));
            }
        }
        return c;
    }

    private ParticipeComite participe(SolicitudPrestamo s) throws Throwable {
        ParticipeComite p = new ParticipeComite();
        p.idEntidad = s.getIdEntidad();
        Entidad e = s.getIdEntidad() != null ? entidadDaoService.find(new Entidad(), s.getIdEntidad()) : null;
        if (e != null) {
            p.nombre = e.getRazonSocial();
            p.identificacion = e.getNumeroIdentificacion();
            p.telefono = e.getTelefono() != null ? e.getTelefono() : e.getMovil();
            p.correo = e.getCorreoPersonal() != null ? e.getCorreoPersonal() : e.getCorreoInstitucional();
            p.idEstado = e.getIdEstado();
            p.idFilial = e.getFilial() != null ? e.getFilial().getCodigo() : null;
            p.nombreFilial = e.getFilial() != null ? e.getFilial().getNombre() : null;
            p.estadoNombre = ReglaSolicitud.nombreEstadoParticipe(e.getIdEstado());
            p.condicion = ReglaSolicitud.condicionParticipe(e.getIdEstado());
            p.fechaNacimiento = ReglaSolicitud.fechaNacimiento(e.getFechaNacimiento());
            p.edad = ReglaSolicitud.aniosCumplidos(p.fechaNacimiento, LocalDate.now());
            p.porcentajeCapacidadPago = ParametroOtorgamiento.PORCENTAJE_CAPACIDAD_PAGO;
            p.porcentajeCupoCuentaIndividual = ParametroOtorgamiento.PORCENTAJE_CUPO_CUENTA_INDIVIDUAL;
            p.aportesUltimos12Meses = aportesUltimos12Meses(e.getCodigo());
            Participe ultimo = null;
            for (Participe x : participeDaoService.selectByEntidad(e.getCodigo())) {
                if (ultimo == null || (x.getCodigo() != null && ultimo.getCodigo() != null && x.getCodigo() > ultimo.getCodigo())) {
                    ultimo = x;
                }
            }
            p.remuneracion = ultimo != null ? ultimo.getRemuneracionUnificada() : null;
            p.egresos = ultimo != null ? ultimo.getTotalEgresos() : null;
            p.fechaIngresoFondo = ultimo != null && ultimo.getFechaIngresoFondo() != null ? ultimo.getFechaIngresoFondo().toLocalDate() : null;
            p.antiguedadAnios = ReglaSolicitud.aniosCumplidos(p.fechaIngresoFondo, LocalDate.now());
            for (SaldoTipoAporte sa : saldoAporteService.saldosPorEntidad(e.getCodigo())) {
                AporteResumen a = new AporteResumen();
                a.idTipoAporte = sa.getIdTipoAporte();
                a.nombre = sa.getNombre();
                a.saldo = sa.getSaldo();
                p.aportes.add(a);
                p.totalAportes += sa.getSaldo() != null ? sa.getSaldo() : 0.0;
            }
            p.totalAportes = redondear(p.totalAportes);
            p.prestamosVigentes = prestamosDe(e.getCodigo(), true);
            p.prestamosCancelados = prestamosDe(e.getCodigo(), false);
            p.comportamientoPago12 = comportamientoPago(e.getCodigo(), 12);
            p.comportamientoPago24 = comportamientoPago(e.getCodigo(), 24);
            for (SolicitudPrestamo previa : solicitudDao.selectByEntidad(e.getCodigo())) {
                if (previa.getCodigo().equals(s.getCodigo())) {
                    continue;
                }
                AnteriorResumen ar = new AnteriorResumen();
                ar.idSolicitud = previa.getCodigo();
                ar.estado = previa.getEstado();
                ar.estadoNombre = ReglaSolicitud.nombreEstado(previa.getEstado());
                ar.monto = previa.getMontoSolicitado();
                ar.fecha = previa.getFechaRegistro();
                p.solicitudesAnteriores.add(ar);
            }
        }
        return p;
    }

    /** El historial de aportes de los últimos 12 meses por mes y tipo (suma de los aportes positivos de cada mes; ver {@code ReglaSolicitud.cuentaComoAporte}). */
    private List<com.saa.ejb.crd.service.dto.SolicitudDtos.AporteMes> aportesUltimos12Meses(Long idEntidad) {
        LocalDate hoy = LocalDate.now();
        @SuppressWarnings("unchecked")
        List<com.saa.model.crd.Aporte> filas = em.createQuery("select a from Aporte a where a.entidad.codigo = :e and a.valor > 0 and (a.fechaTransaccion >= :desde or a.periodoDevengo >= :desdeP)"
            + " order by a.fechaTransaccion").setParameter("e", idEntidad)
            .setParameter("desde", hoy.minusMonths(14).withDayOfMonth(1).atStartOfDay()).setParameter("desdeP", hoy.minusMonths(14).withDayOfMonth(1)).getResultList();
        java.util.Map<String, com.saa.ejb.crd.service.dto.SolicitudDtos.AporteMes> porClave = new java.util.TreeMap<String, com.saa.ejb.crd.service.dto.SolicitudDtos.AporteMes>();
        for (com.saa.model.crd.Aporte a : filas) {
            if (!ReglaSolicitud.cuentaComoAporte(a.getTipoMovimiento(), a.getValor())) {
                continue;
            }
            String mes = ReglaSolicitud.mesDeAporte(a.getPeriodoDevengo(), a.getFechaTransaccion());
            if (!ReglaSolicitud.enUltimosMeses(mes, hoy, 12)) {
                continue;
            }
            Long idTipo = a.getTipoAporte() != null ? a.getTipoAporte().getCodigo() : null;
            String clave = mes + "|" + idTipo;
            com.saa.ejb.crd.service.dto.SolicitudDtos.AporteMes m = porClave.get(clave);
            if (m == null) {
                m = new com.saa.ejb.crd.service.dto.SolicitudDtos.AporteMes();
                m.mes = mes;
                m.idTipoAporte = idTipo;
                m.tipo = a.getTipoAporte() != null ? a.getTipoAporte().getNombre() : null;
                porClave.put(clave, m);
            }
            m.valor = redondear(m.valor + a.getValor());
        }
        return new ArrayList<com.saa.ejb.crd.service.dto.SolicitudDtos.AporteMes>(porClave.values());
    }

    private List<PrestamoResumen> prestamosDe(Long idEntidad, boolean vigentes) throws Throwable {
        List<PrestamoResumen> lista = new ArrayList<PrestamoResumen>();
        List<Prestamo> prestamos = prestamoDaoService.selectByEntidad(idEntidad);
        List<Long> ids = new ArrayList<Long>();
        List<Prestamo> elegidos = new ArrayList<Prestamo>();
        if (prestamos != null) {
            for (Prestamo p : prestamos) {
                Long est = p.getIdEstado();
                boolean vivo = est != null && EstadoPrestamo.esVivo(est);
                boolean cancelado = est != null && (est == EstadoPrestamo.CANCELADO || est == EstadoPrestamo.CANCELADO_ANTICIPADO || est == EstadoPrestamo.CANCELADO_POR_NOVACION || est == EstadoPrestamo.CANCELADO_POR_REESTRUCTURACION);
                if ((vigentes && vivo) || (!vigentes && cancelado)) {
                    elegidos.add(p);
                    ids.add(p.getCodigo());
                }
            }
        }
        Map<Long, SaldoPrestamoResumen> saldos = new LinkedHashMap<Long, SaldoPrestamoResumen>();
        if (!ids.isEmpty()) {
            for (SaldoPrestamoResumen sr : prestamoService.calcularSaldosEnLote(ids)) {
                saldos.put(sr.getIdPrestamo(), sr);
            }
        }
        for (Prestamo p : elegidos) {
            PrestamoResumen r = new PrestamoResumen();
            r.idPrestamo = p.getCodigo();
            r.idAsoprep = p.getIdAsoprep();
            r.producto = p.getProducto() != null ? p.getProducto().getNombre() : null;
            r.estado = p.getIdEstado();
            r.monto = p.getMontoSolicitado();
            r.montoOriginal = p.getTotalPrestamo();
            r.valorCuota = p.getValorCuota();
            r.diasVencido = p.getDiasVencido();
            // La calificación de riesgo del préstamo: el mismo servicio y la misma escala del G48, con los días vencidos de hoy (sin escala: sin calificación, no es un error).
            if (p.getProducto() != null && vigentes) {
                try {
                    com.saa.ejb.crd.service.dto.ResultadoCalificacionRiesgo cal = calificacionRiesgoService.calificar(p.getProducto().getCodigo(), null,
                        p.getDiasVencido() != null ? p.getDiasVencido() : Long.valueOf(0L), LocalDate.now());
                    r.calificacion = cal.getCalificacion();
                    r.porcentajeProvision = cal.getPorcentajeProvision();
                    r.calificacionFecha = LocalDate.now();
                } catch (Throwable ex) {
                    r.calificacion = null;
                }
            }
            SaldoPrestamoResumen sr = saldos.get(p.getCodigo());
            if (sr != null) {
                r.saldoCapital = sr.getSaldoCapital();
                r.saldoTotal = sr.getSaldoTotal();
                r.cuotasEnMora = sr.getCuotasEnMora();
            }
            lista.add(r);
        }
        return lista;
    }

    /** Días después del vencimiento que aún cuentan «a tiempo»: Petro descuenta a fin de mes. Propiedad {@code saa.crd.comportamientoPago.diasGracia} (por defecto 5). */
    private static int diasGracia() {
        try {
            return Integer.parseInt(System.getProperty("saa.crd.comportamientoPago.diasGracia", "5").trim());
        } catch (NumberFormatException e) {
            return 5;
        }
    }

    /**
     * Cuántas de las cuotas que vencieron en los últimos {@code meses} meses (de todos sus préstamos desembolsados) se pagaron a
     * tiempo, con atraso o siguen impagas. La fecha de pago es la del último pago vigente (PGPR) de la cuota.
     */
    private ComportamientoPago comportamientoPago(Long idEntidad, int meses) throws Throwable {
        ComportamientoPago c = new ComportamientoPago();
        c.ventanaMeses = meses;
        c.diasGracia = diasGracia();
        LocalDate hoy = LocalDate.now();
        long sumaAtraso = 0L;
        long conAtraso = 0L;
        List<Prestamo> prestamos = prestamoDaoService.selectByEntidad(idEntidad);
        if (prestamos != null) {
            for (Prestamo p : prestamos) {
                if (p.getIdEstado() == null || EstadoPrestamo.esNoDesembolsado(p.getIdEstado())) {
                    continue;
                }
                for (DetallePrestamo cuota : detallePrestamoDaoService.selectByPrestamo(p.getCodigo())) {
                    if (cuota.getNumeroCuota() == null || cuota.getNumeroCuota() < 1.0 || cuota.getFechaVencimiento() == null) {
                        continue;
                    }
                    LocalDate vencimiento = cuota.getFechaVencimiento().toLocalDate();
                    if (!ReglaComportamientoPago.enVentana(vencimiento, hoy, meses)) {
                        continue;
                    }
                    Long estado = cuota.getEstado();
                    boolean pagada = estado != null && (estado == com.saa.rubros.EstadoCuotaPrestamo.PAGADA
                        || estado == com.saa.rubros.EstadoCuotaPrestamo.CANCELADA_ANTICIPADA);
                    LocalDate ultimoPago = null;
                    if (pagada) {
                        List<com.saa.model.crd.PagoPrestamo> pagos = pagoPrestamoDaoService.selectVigentesByIdDetallePrestamo(cuota.getCodigo());
                        if (pagos != null) {
                            for (com.saa.model.crd.PagoPrestamo pago : pagos) {
                                if (pago.getFecha() != null && (ultimoPago == null || pago.getFecha().toLocalDate().isAfter(ultimoPago))) {
                                    ultimoPago = pago.getFecha().toLocalDate();
                                }
                            }
                        }
                    }
                    String clase = ReglaComportamientoPago.clasifica(vencimiento, pagada, ultimoPago, hoy, c.diasGracia);
                    if (clase == null) {
                        continue;
                    }
                    c.cuotasEnVentana++;
                    if (ReglaComportamientoPago.A_TIEMPO.equals(clase)) {
                        c.aTiempo++;
                    } else if (ReglaComportamientoPago.ATRASADA_PAGADA.equals(clase)) {
                        c.atrasadasPagadas++;
                    } else if (ReglaComportamientoPago.VENCIDA_IMPAGA.equals(clase)) {
                        c.vencidasImpagas++;
                    } else {
                        c.sinFechaDePago++;
                    }
                    long dias = ReglaComportamientoPago.diasDeAtraso(clase, vencimiento, ultimoPago, hoy);
                    if (dias > 0) {
                        sumaAtraso += dias;
                        conAtraso++;
                        c.maximoDiasDeAtraso = Math.max(c.maximoDiasDeAtraso, dias);
                    }
                }
            }
        }
        c.porcentajeATiempo = ReglaComportamientoPago.porcentajeATiempo(c.aTiempo, c.atrasadasPagadas, c.vencidasImpagas);
        c.diasPromedioDeAtraso = conAtraso == 0 ? 0.0 : Math.round(sumaAtraso * 100.0 / conAtraso) / 100.0;
        return c;
    }

    /** Cuántos préstamos vivos tienen a este partícipe como garante activo (de las solicitudes aprobadas y de los préstamos). */
    private long contarGarantiasVigentes(Long idEntidad) {
        Object n = em.createQuery("select count(g) from GarantePrestamo g where g.idEntidad = :e and g.estado = :a and g.idPrestamo is not null")
            .setParameter("e", idEntidad).setParameter("a", Long.valueOf(Estado.ACTIVO)).getSingleResult();
        return n != null ? ((Number) n).longValue() : 0L;
    }

    // ------------------------------------------------------------------ helpers

    private void exigeActiva() throws IncomeException {
        if (!ReglaSolicitud.activa()) {
            throw new IncomeException(CODIGO_NO_HABILITADO + ": el módulo de solicitudes no está habilitado (saa.crd.solicitudesSeparadas).");
        }
    }

    private static void exige(String error) throws IncomeException {
        if (error != null) {
            throw new IncomeException(error);
        }
    }

    private SolicitudPrestamo cargar(Long id) throws Throwable {
        if (id == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: el código de la solicitud es obligatorio");
        }
        SolicitudPrestamo s = solicitudDao.find(new SolicitudPrestamo(), id);
        if (s == null) {
            throw new IncomeException(CODIGO_NO_ENCONTRADA + ": no existe la solicitud " + id);
        }
        return s;
    }

    // ------------------------------------------------------------------ reglas de otorgamiento y documentos obligatorios (saa.crd.reglasOtorgamiento)

    @Override
    public ReglasSolicitud reglas(Long idSolicitud) throws Throwable {
        exigeActiva();
        boolean encendida = ReglaOtorgamiento.activa();
        System.out.println("SolicitudPrestamoService.reglas - solicitud: " + idSolicitud);
        SolicitudPrestamo s = cargar(idSolicitud);
        Prestamo comoPrestamo = comoPrestamo(s);
        long operacion = operacionDe(s, comoPrestamo);
        ReglasSolicitud r = new ReglasSolicitud();
        r.idSolicitud = s.getCodigo();
        r.activa = encendida;
        // Con saa.crd.reglasOtorgamiento apagada la evaluacion sale igual, marcada como informativa: no bloquea nada.
        r.informativo = !encendida;
        r.bloquea = encendida;
        r.avisoInformativo = encendida ? null : ReglasSolicitud.AVISO_INFORMATIVO;
        r.codigosEvaluados = ReglaOtorgamiento.codigosEvaluados();
        r.operacion = operacion;
        r.operacionNombre = nombreOperacion(operacion);
        Double cuotaUno = null;
        for (SolicitudDetalle d : detalleDao.selectBySolicitud(s.getCodigo())) {
            if (d.getNumeroCuota() != null && d.getNumeroCuota() == 1.0) {
                cuotaUno = d.getTotal() != null ? d.getTotal() : nvl(d.getCapital()) + nvl(d.getInteres()) + nvl(d.getDesgravamen()) + nvl(d.getOtros());
            }
        }
        EvaluacionOtorgamiento ev = evaluacionOtorgamientoService.evaluar(s.getIdEntidad(), s.getMontoSolicitado(), cuotaUno, null,
            s.getIdPrestamoOriginal(), codigoPetroDe(comoPrestamo), new ContextoReglas((int) operacion, s.getCodigo(), s.getPlazo(), !encendida));
        r.condicion = ev.getCondicion();
        r.reglas = ev.getReglas();
        r.mensajes = ev.getMensajes();
        r.avisos = ev.getAvisos();
        r.excedeTopeExcepcion = Boolean.TRUE.equals(ev.getExcedeTopeExcepcion());
        List<ReglaOtorgamiento.Documento> obligatorios = documentosObligatorios();
        Set<Long> presentes = tiposAdjuntoPresentes(s);
        Set<String> requisitos = requisitosValidadosPorCodigo(s);
        for (ReglaOtorgamiento.Documento d : obligatorios) {
            if (!d.obligatorioEn((int) operacion) || !d.aplicaA(ev.getCondicion())) {
                continue;
            }
            ReglasSolicitud.DocumentoObligatorio o = new ReglasSolicitud.DocumentoObligatorio();
            o.idTipoAdjunto = d.id;
            o.codigo = d.codigo;
            o.nombre = d.nombre;
            o.presente = presentes.contains(d.id);
            o.cubiertoPorRequisito = !o.presente && ReglaOtorgamiento.cubiertoPorRequisito(d, requisitos);
            r.documentos.add(o);
        }
        r.documentosFaltantes = ReglaOtorgamiento.documentosFaltantes((int) operacion, ev.getCondicion(), obligatorios, presentes, requisitos);
        return r;
    }

    /**
     * Con {@code saa.crd.reglasOtorgamiento}: los dos requisitos de la reestructuración dejan de exigirse por nombre y entran los adjuntos obligatorios de la operación
     * (según la condición del partícipe); apagada, la lista queda igual.
     */
    private List<String> conDocumentosObligatorios(List<String> faltan, SolicitudPrestamo s, long operacion) throws Throwable {
        if (!ReglaOtorgamiento.activa()) {
            return faltan;
        }
        List<String> resultado = new ArrayList<String>(ReglaOtorgamiento.sinRequisitosPorNombre(faltan));
        Entidad e = s.getIdEntidad() != null ? entidadDaoService.find(new Entidad(), s.getIdEntidad()) : null;
        String condicion = e != null ? ReglaSolicitud.condicionParticipe(e.getIdEstado()) : null;
        resultado.addAll(ReglaOtorgamiento.documentosFaltantes((int) operacion, condicion, documentosObligatorios(), tiposAdjuntoPresentes(s), requisitosValidadosPorCodigo(s)));
        return resultado;
    }

    private List<ReglaOtorgamiento.Documento> documentosObligatorios() throws Throwable {
        List<ReglaOtorgamiento.Documento> lista = new ArrayList<ReglaOtorgamiento.Documento>();
        for (com.saa.model.crd.TipoAdjunto ta : tipoAdjuntoDaoService.selectObligatorios()) {
            lista.add(new ReglaOtorgamiento.Documento(ta.getCodigo(), ta.getCodigoAlterno(), ta.getNombre(), un(ta.getObligatorioNuevo()), un(ta.getObligatorioNovacion()),
                un(ta.getObligatorioReestructuracion()), ta.getAplicacion()));
        }
        return lista;
    }

    private static boolean un(Long marca) {
        return marca != null && marca == 1L;
    }

    private Set<Long> tiposAdjuntoPresentes(SolicitudPrestamo s) throws Throwable {
        Set<Long> ids = new java.util.HashSet<Long>();
        for (Adjunto a : solicitudDao.selectAdjuntos(s.getCodigo())) {
            if (a.getTipoAdjunto() != null && (a.getEstado() == null || a.getEstado() == Estado.ACTIVO)) {
                ids.add(a.getTipoAdjunto().getCodigo());
            }
        }
        return ids;
    }

    private Set<String> requisitosValidadosPorCodigo(SolicitudPrestamo s) throws Throwable {
        Set<String> codigos = new java.util.HashSet<String>();
        for (RequisitosPrestamo r : solicitudDao.selectRequisitos(s.getCodigo())) {
            if (r.getValidado() != null && r.getValidado() == 1L && r.getTipoRequisito() != null && r.getTipoRequisito().getCodigoAlterno() != null
                    && (r.getEstado() == null || r.getEstado() == Estado.ACTIVO)) {
                codigos.add(r.getTipoRequisito().getCodigoAlterno().trim().toUpperCase());
            }
        }
        return codigos;
    }

    private Producto productoDe(SolicitudPrestamo s) throws Throwable {
        return s.getIdProducto() != null ? productoDaoService.find(new Producto(), s.getIdProducto()) : null;
    }

    private static String tipoPrestamoNombre(Producto producto) {
        return producto != null && producto.getTipoPrestamo() != null && producto.getTipoPrestamo().getNombre() != null
            ? producto.getTipoPrestamo().getNombre().trim().toUpperCase() : "";
    }

    private static Long tipoPrestamoId(Producto producto) {
        return producto != null && producto.getTipoPrestamo() != null ? producto.getTipoPrestamo().getCodigo() : null;
    }

    private static String codigoPetroDe(Prestamo prestamo) {
        if (prestamo == null || prestamo.getProducto() == null) {
            return null;
        }
        String c = prestamo.getProducto().getCodigoPetro();
        return c != null ? c : "";
    }

    /** Un Prestamo SIN guardar con los datos de la solicitud: sirve a las reglas que hoy reciben un Prestamo. */
    private Prestamo comoPrestamo(SolicitudPrestamo s) throws Throwable {
        Prestamo p = new Prestamo();
        p.setEntidad(s.getIdEntidad() != null ? entidadDaoService.find(new Entidad(), s.getIdEntidad()) : null);
        p.setProducto(productoDe(s));
        p.setTipoAmortizacion(s.getTipoAmortizacion());
        p.setMontoSolicitado(s.getMontoSolicitado());
        p.setPlazo(s.getPlazo());
        p.setTasa(s.getTasa());
        p.setFechaInicio(s.getFechaInicio());
        p.setValorAsegurado(s.getValorAsegurado());
        p.setValorGarantia(s.getValorGarantia());
        p.setIdPrestamoOriginal(s.getIdPrestamoOriginal());
        return p;
    }

    /** El Prestamo que se guarda al aprobar: los datos de la solicitud y su auditoria. */
    private Prestamo comoPrestamoPersistible(SolicitudPrestamo s) throws Throwable {
        Prestamo p = comoPrestamo(s);
        p.setAmortizacion(s.getTipoAmortizacion() != null && s.getTipoAmortizacion() == 2L ? "ALEMANA" : "FRANCESA");
        p.setFecha(s.getFechaInicio());
        p.setFechaFin(ReglaSolicitud.fechaFinParaPersistir(s.getFechaFin(), s.getFechaInicio(), s.getPlazo()));
        p.setObservacion(s.getObservacion());
        p.setUsuarioRegistro(s.getUsuarioRegistro());
        p.setFechaRegistro(s.getFechaRegistro() != null ? s.getFechaRegistro() : LocalDateTime.now());
        if (s.getIdFilial() != null) {
            p.setFilial(em.getReference(Filial.class, s.getIdFilial()));
        }
        if (s.getIdMotivo() != null) {
            p.setMotivoPrestamo(em.getReference(MotivoPrestamo.class, s.getIdMotivo()));
        }
        return p;
    }

    /** Operacion: sin original, nuevo; con original, reestructuracion o novacion con la MISMA logica de la sustitucion real. */
    private long operacionDe(SolicitudPrestamo s, Prestamo comoPrestamo) throws Throwable {
        if (s.getIdPrestamoOriginal() == null) {
            return ReglaSolicitud.OPERACION_NUEVO;
        }
        return sustitucionPrestamoService.esReestructuracion(comoPrestamo)
            ? ReglaSolicitud.OPERACION_REESTRUCTURACION : ReglaSolicitud.OPERACION_NOVACION;
    }

    private List<ReglaSolicitud.Cuota> cuotasSimuladas(Long idSolicitud) throws Throwable {
        List<ReglaSolicitud.Cuota> lista = new ArrayList<ReglaSolicitud.Cuota>();
        for (SolicitudDetalle d : detalleDao.selectBySolicitud(idSolicitud)) {
            lista.add(new ReglaSolicitud.Cuota(nvl(d.getNumeroCuota()), d.getFechaVencimiento() != null ? d.getFechaVencimiento().toLocalDate() : null,
                nvl(d.getCapital()), nvl(d.getInteres()), nvl(d.getDesgravamen()), nvl(d.getTotal())));
        }
        return lista;
    }

    private List<ReglaSolicitud.Cuota> cuotasReales(Long idPrestamo) throws Throwable {
        List<DetallePrestamo> reales = new ArrayList<DetallePrestamo>(detallePrestamoDaoService.selectByPrestamo(idPrestamo));
        Collections.sort(reales, new Comparator<DetallePrestamo>() {
            @Override
            public int compare(DetallePrestamo a, DetallePrestamo b) {
                return Double.compare(nvl(a.getNumeroCuota()), nvl(b.getNumeroCuota()));
            }
        });
        List<ReglaSolicitud.Cuota> lista = new ArrayList<ReglaSolicitud.Cuota>();
        for (DetallePrestamo d : reales) {
            lista.add(new ReglaSolicitud.Cuota(nvl(d.getNumeroCuota()), d.getFechaVencimiento() != null ? d.getFechaVencimiento().toLocalDate() : null,
                nvl(d.getCapital()), nvl(d.getInteres()), nvl(d.getDesgravamen()), nvl(d.getTotal())));
        }
        return lista;
    }

    private void evento(SolicitudPrestamo s, String usuario, String evento, Long anterior, Long nuevo, Long orden, String nivel, String nota)
            throws Throwable {
        SolicitudEvento e = new SolicitudEvento();
        e.setIdSolicitud(s.getCodigo());
        e.setFecha(LocalDateTime.now());
        e.setUsuario(usuario);
        e.setEvento(evento);
        e.setEstadoAnterior(anterior);
        e.setEstadoNuevo(nuevo);
        e.setOrden(orden);
        e.setNombreNivel(nivel);
        e.setNota(truncar(nota, 2000));
        eventoDao.save(e, null);
    }

    private static String nombreOperacion(Long operacion) {
        if (operacion == null || operacion == ReglaSolicitud.OPERACION_NUEVO) {
            return "NUEVO";
        }
        return operacion == ReglaSolicitud.OPERACION_NOVACION ? "NOVACION" : "REESTRUCTURACION";
    }

    private static void acumula(Map<String, double[]> mapa, String clave, double dias) {
        double[] v = mapa.get(clave);
        if (v == null) {
            v = new double[2];
            mapa.put(clave, v);
        }
        v[0] += dias;
        v[1] += 1;
    }

    private static List<TiempoPromedio> aTiempos(Map<String, double[]> mapa) {
        List<TiempoPromedio> lista = new ArrayList<TiempoPromedio>();
        for (Map.Entry<String, double[]> e : mapa.entrySet()) {
            TiempoPromedio t = new TiempoPromedio();
            t.clave = e.getKey();
            t.muestras = (long) e.getValue()[1];
            t.diasPromedio = Math.round(e.getValue()[0] / e.getValue()[1] * 100.0) / 100.0;
            lista.add(t);
        }
        return lista;
    }

    private static double dias(LocalDateTime desde, LocalDateTime hasta) {
        return Duration.between(desde, hasta).toMinutes() / 1440.0;
    }

    private static String aJson(Object o) {
        try {
            return JSON.writeValueAsString(o);
        } catch (Exception e) {
            return null;
        }
    }

    private static <T> T desdeJson(String json, Class<T> clase) {
        if (json == null || json.trim().isEmpty()) {
            return null;
        }
        try {
            return JSON.readValue(json, clase);
        } catch (Exception e) {
            return null;
        }
    }

    private static List<EvaluacionGarante> desdeJsonLista(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new ArrayList<EvaluacionGarante>();
        }
        try {
            return JSON.readValue(json, new TypeReference<List<EvaluacionGarante>>() { });
        } catch (Exception e) {
            return new ArrayList<EvaluacionGarante>();
        }
    }

    private static String truncar(String texto, int max) {
        return texto != null && texto.length() > max ? texto.substring(0, max) : texto;
    }

    private static double nvl(Double v) {
        return v != null ? v : 0.0;
    }

    private static double redondear(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
