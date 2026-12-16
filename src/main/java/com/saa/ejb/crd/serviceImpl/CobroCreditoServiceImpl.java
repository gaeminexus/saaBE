package com.saa.ejb.crd.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.cnt.dao.DetallePlantillaDaoService;
import com.saa.ejb.cnt.service.AsientoContableService;
import com.saa.ejb.cnt.service.AsientoService;
import com.saa.ejb.cnt.service.PlantillaService;
import com.saa.ejb.crd.dao.AcuerdoCondonacionDaoService;
import com.saa.ejb.crd.dao.CargaArchivoDaoService;
import com.saa.ejb.crd.dao.CobroCreditoDaoService;
import com.saa.ejb.crd.dao.CorridaCierreCarteraDaoService;
import com.saa.ejb.crd.dao.DetalleAportePrecancelacionDaoService;
import com.saa.ejb.crd.dao.DetalleCobroCreditoDaoService;
import com.saa.ejb.crd.dao.EntidadDaoService;
import com.saa.ejb.crd.dao.EventoPrestamoDaoService;
import com.saa.ejb.crd.dao.PagoAporteDaoService;
import com.saa.ejb.crd.dao.PrestamoDaoService;
import com.saa.ejb.crd.dao.TipoAporteDaoService;
import com.saa.ejb.crd.service.AbonoCapitalPrestamoService;
import com.saa.ejb.crd.service.AcuerdoCondonacionService;
import com.saa.ejb.crd.service.AporteService;
import com.saa.ejb.crd.service.CobroCreditoService;
import com.saa.ejb.crd.service.ConfiguracionContabilidadService;
import com.saa.ejb.crd.service.ContabilidadPrestamoService;
import com.saa.ejb.crd.service.ProcesoPagoPrestamoService;
import com.saa.ejb.crd.service.dto.BandaProductoDetalle;
import com.saa.ejb.crd.service.dto.DesgloseAporte;
import com.saa.ejb.crd.service.dto.ResultadoClasificacionBanda;
import com.saa.ejb.crd.service.dto.DetalleRegistroCobroDTO;
import com.saa.ejb.crd.service.dto.FilaBandejaAprobacion;
import com.saa.ejb.crd.service.dto.FilaSeguimientoCobro;
import com.saa.ejb.crd.service.dto.ResultadoAbonoCapital;
import com.saa.ejb.crd.service.dto.ResultadoAnulacion;
import com.saa.ejb.crd.service.dto.ResultadoAplicacionAcuerdo;
import com.saa.ejb.crd.service.dto.ResultadoAplicacionPago;
import com.saa.ejb.crd.service.dto.ResultadoPagoMultiple;
import com.saa.ejb.crd.service.dto.ResultadoPrecancelacion;
import com.saa.ejb.crd.service.dto.ItemReclasificacionBanda;
import com.saa.ejb.crd.service.dto.ResultadoProcesoCobro;
import com.saa.ejb.crd.service.dto.ResultadoReversoProvision;
import com.saa.ejb.crd.service.dto.ResultadoRegistroAporte;
import com.saa.ejb.crd.service.dto.ResultadoRegistroCobro;
import com.saa.ejb.crd.service.dto.SimulacionPrecancelacion;
import com.saa.ejb.crd.service.dto.SolicitudAbonoCapital;
import com.saa.ejb.crd.service.dto.SolicitudAnulacion;
import com.saa.ejb.crd.service.dto.SolicitudEdicionCobro;
import com.saa.ejb.crd.service.dto.SolicitudPagoCuota;
import com.saa.ejb.crd.service.dto.SolicitudPagoMultiple;
import com.saa.ejb.crd.service.dto.SolicitudPrecancelacion;
import com.saa.ejb.crd.service.dto.SolicitudRegistroAporte;
import com.saa.ejb.crd.service.dto.SolicitudRegistroCobro;
import com.saa.ejb.tsr.dao.CuentaBancariaDaoService;
import com.saa.model.cnt.Asiento;
import com.saa.model.cnt.DetalleAsiento;
import com.saa.model.cnt.DetallePlantilla;
import com.saa.model.cnt.NombreEntidadesContabilidad;
import com.saa.model.cnt.PlanCuenta;
import com.saa.model.crd.AcuerdoCondonacion;
import com.saa.model.crd.CargaArchivo;
import com.saa.model.crd.CobroCredito;
import com.saa.model.crd.CorridaCierreCartera;
import com.saa.model.crd.DetalleAporteAcuerdoCondonacion;
import com.saa.model.crd.DetalleAportePrecancelacion;
import com.saa.model.crd.DetalleCobroCredito;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.EventoPrestamo;
import com.saa.model.crd.NombreEntidadesCredito;
import com.saa.model.crd.PagoAporte;
import com.saa.model.crd.DetallePrestamo;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.Producto;
import com.saa.model.crd.TipoAporte;
import com.saa.model.tsr.CuentaBancaria;
import com.saa.model.tsr.NombreEntidadesTesoreria;
import com.saa.rubros.CrdEstadoAcuerdoCondonacion;
import com.saa.rubros.CrdEstadoCargaArchivo;
import com.saa.rubros.CrdDestinoExcedente;
import com.saa.rubros.CrdEstadoCobro;
import com.saa.rubros.CrdLineaAsiento;
import com.saa.rubros.CrdTipoOperacionCobro;
import com.saa.rubros.DsbnOrigen;
import com.saa.rubros.EstadoParticipeEntidad;
import com.saa.rubros.ModuloSistema;
import com.saa.rubros.MovimientoCuentaPlantilla;
import com.saa.rubros.PlantillasCredito;
import com.saa.rubros.TipoAsientos;
import com.saa.rubros.TipoCarteraBanda;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.NoResultException;

/**
 * @see CobroCreditoService
 * @author Sistema SAA
 * @since 2026-08-29
 */
@Stateless
public class CobroCreditoServiceImpl implements CobroCreditoService {

    /** U-2: todo proceso que graba valida el usuario PRIMERO (sin usuario válido no se hace nada). */
    @jakarta.ejb.EJB
    private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;

    /** Destino elegible del excedente: predicado «el partícipe tiene ese tipo de aporte». */
    @jakarta.ejb.EJB
    private com.saa.ejb.crd.dao.AporteDaoService aporteDaoService;

    /** Destino elegible del excedente: orden de pago de la devolución (Tesorería). */
    @jakarta.ejb.EJB
    private com.saa.ejb.cxp.service.PagoProgramadoService pagoProgramadoService;

    @jakarta.ejb.EJB
    private com.saa.ejb.cxp.dao.PagoProgramadoDaoService pagoProgramadoDaoService;

    @jakarta.ejb.EJB
    private com.saa.ejb.crd.service.ProductoPagoParametroService productoPagoParametroService;

    private static final double TOLERANCIA_CUADRE = 0.01;

    /**
     * CRD.TPAP.TPAPCDGO — tipos de aporte con cuenta contable en la plantilla 21 (aux1
     * 51/50/52 respectivamente). Confirmado con el usuario 2026-08-29: eran los únicos que
     * se registraban manualmente en la práctica (después se sumaron el 23, el 21 y el 22; ver
     * abajo y {@link #esTipoAporteContabilizable}). Cualquier otro tipo se rechaza en el
     * registro (ver {@link #esTipoAporteContabilizable}).
     */
    private static final long TIPO_APORTE_JUBILACION = 9L;
    private static final long TIPO_APORTE_CESANTIA = 11L;
    private static final long TIPO_APORTE_ADICIONAL = 2L;

    /**
     * CRD.TPAP.TPAPCDGO = 23 — PENSIÓN COMPLEMENTARIA. Sumado a la lista blanca el
     * 2026-09-16, decisión del usuario: cobro temporal para registrar valores que se les
     * pagaron de más a los jubilados (devolución de sobrepago, ver
     * docs/logica-negocio/crd/API-COBRO-APORTE-PENSION-COMPLEMENTARIA.md). Va por aux1 53 de
     * la plantilla 21, la MISMA cuenta de cuenta individual (2.1.02.25.01) que usa la corrida
     * mensual de jubilados — resuelta por {@code ContabilizacionIndividualCreditoServiceImpl
     * .aux1ParaTipoAporte}. Sólo se acepta para partícipes JUBILADO_COMPLEMENTARIO (ver
     * {@link #validar}); no habilita "pagar con aportes" ni participa de
     * {@code validarDesgloseAportes}, la precancelación con aportes ni el cruce contra
     * préstamos — sigue siendo exclusivo de cesantía y jubilación.
     */
    private static final long TIPO_APORTE_PENSION_COMPLEMENTARIA = 23L;

    /**
     * CRD.TPAP.TPAPCDGO 21 (CESANTIA RETIRO VOLUNTARIO, aux1 55) y 22 (JUBILACION RETIRO
     * VOLUNTARIO, aux1 54) de la plantilla 21. Habilitados el 2026-10-19 (decisión del usuario,
     * API-COBROS-APORTES-RETIRO-VOLUNTARIO.md): depósito vía CBCR y débito con pagarConAportes.
     * Sin restricción de estado del partícipe y sin contrato ni vigencia.
     */
    private static final long TIPO_APORTE_CESANTIA_RETIRO_VOLUNTARIO = 21L;
    private static final long TIPO_APORTE_JUBILACION_RETIRO_VOLUNTARIO = 22L;

    @EJB
    private CobroCreditoDaoService cobroCreditoDaoService;

    @EJB
    private com.saa.ejb.crd.service.ProcesoMoraPrestamoService procesoMoraPrestamoService;

    /** Fecha de afectación (ex-C6): el período contable tiene que estar abierto para contabilizarla. */
    @EJB
    private com.saa.ejb.cnt.service.PeriodoService periodoService;

    /** C17: mes cerrado para cartera / contabilidad (CIERRES-BLOQUEANTES.md). */
    @EJB
    private com.saa.ejb.cnt.service.EstadoCierreService estadoCierreService;

    @EJB
    private CorridaCierreCarteraDaoService corridaCierreCarteraDaoService;

    @EJB
    private DetalleCobroCreditoDaoService detalleCobroCreditoDaoService;

    @EJB
    private DetalleAportePrecancelacionDaoService detalleAportePrecancelacionDaoService;

    @EJB
    private com.saa.ejb.crd.dao.DetalleAporteAcuerdoCondonacionDaoService detalleAporteAcuerdoCondonacionDaoService;

    @EJB
    private EntidadDaoService entidadDaoService;

    @EJB
    private CuentaBancariaDaoService cuentaBancariaDaoService;

    @EJB
    private PrestamoDaoService prestamoDaoService;

    @EJB
    private TipoAporteDaoService tipoAporteDaoService;

    @EJB
    private ConfiguracionContabilidadService configuracionContabilidadService;

    @EJB
    private AsientoContableService asientoContableService;

    @EJB
    private PlantillaService plantillaService;

    @EJB
    private DetallePlantillaDaoService detallePlantillaDaoService;

    @EJB
    private CargaArchivoDaoService cargaArchivoDaoService;

    @EJB
    private EventoPrestamoDaoService eventoPrestamoDaoService;

    @EJB
    private PagoAporteDaoService pagoAporteDaoService;

    @EJB
    private ProcesoPagoPrestamoService procesoPagoPrestamoService;

    @EJB
    private AbonoCapitalPrestamoService abonoCapitalPrestamoService;

    /** AA10: solo para las dos líneas de cierre de apertura (lineasCierreApertura). */
    @EJB
    private ContabilidadPrestamoService contabilidadPrestamoService;

    /** Lote 1b (C27b): reverso del devengo de las cuotas que la precancelación pasa a 7, dentro de CBCRASN2. */
    @EJB
    private com.saa.ejb.crd.service.DevengoCompletoService devengoCompletoService;

    @EJB
    private AporteService aporteService;

    @EJB
    private AcuerdoCondonacionService acuerdoCondonacionService;

    @EJB
    private AcuerdoCondonacionDaoService acuerdoCondonacionDaoService;

    @EJB
    private AsientoService asientoService;

    @EJB
    private com.saa.ejb.crd.dao.PagoPrestamoDaoService pagoPrestamoDaoService;

    /** Lote 15 (D-195): reverso de la mora devengada y no cobrada de un préstamo que se cancela. */
    @EJB
    private com.saa.ejb.crd.service.ReversoMoraCancelacionService reversoMoraCancelacionService;

    @EJB
    private com.saa.ejb.cnt.dao.PlanCuentaDaoService planCuentaDaoService;

    @EJB
    private com.saa.ejb.crd.service.ClasificadorBandaService clasificadorBandaService;

    @EJB
    private com.saa.ejb.crd.service.ContabilizacionIndividualCreditoService contabilizacionIndividualCreditoService;

    @EJB
    private com.saa.ejb.crd.service.DistribucionBandaService distribucionBandaService;

    @EJB
    private com.saa.ejb.crd.service.ProvisionInteresService provisionInteresService;

    @Override
    public ResultadoRegistroCobro registrarCobro(SolicitudRegistroCobro solicitud) throws Throwable {
        System.out.println("CobroCreditoService.registrarCobro - entidad: "
                + (solicitud != null ? solicitud.getIdEntidad() : null));

        // U-2: lo primero, el usuario existe (el asiento transitorio y el cobro quedan a su nombre).
        if (solicitud == null) {
            throw new IncomeException("Falta la solicitud de registro del cobro.");
        }
        solicitud.setUsuario(usuarioValidacionService.validar(solicitud.getUsuario()));

        Entidad entidad = validar(solicitud);

        CobroCredito cobro = new CobroCredito();
        cobro.setEntidad(entidad);
        cobro.setTipoOperacion(solicitud.getTipoOperacion());
        cobro.setEstado(Long.valueOf(CrdEstadoCobro.REGISTRADO));
        cobro.setCuentaBancaria(cuentaBancariaDaoService.selectById(solicitud.getIdCuentaBancaria(),
                NombreEntidadesTesoreria.CUENTA_BANCARIA));
        cobro.setReferencia(solicitud.getReferencia());
        cobro.setRutaRespaldo(solicitud.getRutaRespaldo().trim());
        cobro.setValor(redondear(solicitud.getValor()));
        cobro.setFecha(solicitud.getFecha());
        cobro.setFechaAfectacion(solicitud.getFechaAfectacion());
        cobro.setObservacion(solicitud.getObservacion());
        cobro.setUsuarioRegistro(solicitud.getUsuario());
        cobro.setFechaRegistro(LocalDateTime.now());
        cobro = cobroCreditoDaoService.save(cobro, null);

        for (DetalleRegistroCobroDTO lineaSolicitud : solicitud.getDetalles()) {
            DetalleCobroCredito linea = new DetalleCobroCredito();
            linea.setCobroCredito(cobro);
            if (lineaSolicitud.getIdPrestamo() != null) {
                linea.setPrestamo(buscarPrestamo(lineaSolicitud.getIdPrestamo()));
            }
            linea.setValor(redondear(lineaSolicitud.getValor()));
            linea.setModalidad(modalidadAPersistir(lineaSolicitud));
            if (lineaSolicitud.getIdTipoAporte() != null) {
                linea.setTipoAporte(buscarTipoAporte(lineaSolicitud.getIdTipoAporte()));
            }
            linea.setPeriodoDevengo(lineaSolicitud.getPeriodoDevengo());
            linea.setObservacion(lineaSolicitud.getObservacion());
            copiarDestinoExcedente(linea, lineaSolicitud);
            if (lineaSolicitud.getValorPorCobrarHerederos() != null && lineaSolicitud.getValorPorCobrarHerederos() != 0.0) {
                linea.setValorPorCobrar(redondear(lineaSolicitud.getValorPorCobrarHerederos()));
            }
            if (lineaSolicitud.getIdAcuerdo() != null) {
                linea.setAcuerdoCondonacion(acuerdoCondonacionDaoService.selectById(lineaSolicitud.getIdAcuerdo(),
                        NombreEntidadesCredito.ACUERDO_CONDONACION));
            }
            linea = detalleCobroCreditoDaoService.save(linea, null);

            // Precancelación mixta (2026-08-30): el desglose de aportes CONSUMIDOS se persiste
            // ya, aunque recién se consuma al procesar — entre el registro y la aprobación de
            // contabilidad no puede perderse de qué cuentas sale el dinero.
            if (lineaSolicitud.getAportes() != null && !lineaSolicitud.getAportes().isEmpty()) {
                for (DesgloseAporte renglon : lineaSolicitud.getAportes()) {
                    DetalleAportePrecancelacion lineaAporte = new DetalleAportePrecancelacion();
                    lineaAporte.setDetalleCobroCredito(linea);
                    lineaAporte.setTipoAporte(buscarTipoAporte(renglon.getIdTipoAporte()));
                    lineaAporte.setValor(redondear(renglon.getValor()));
                    detalleAportePrecancelacionDaoService.save(lineaAporte, null);
                }
            }
        }

        ResultadoRegistroCobro resultado = new ResultadoRegistroCobro();
        resultado.setIdCobro(cobro.getCodigo());
        resultado.setEstado(cobro.getEstado());
        resultado.setValor(cobro.getValor());

        // Flag global de contabilidad de CRD: apagado, el registro IGUAL ocurre (ya se
        // guardó arriba) pero sin asiento. No es un error — mismo criterio que
        // CobroPetroContableServiceImpl/CierreCarteraServiceImpl.
        if (!configuracionContabilidadService.contabilidadActiva()) {
            System.out.println("CobroCreditoService.registrarCobro - contabilidad de CRD INACTIVA:"
                    + " cobro " + cobro.getCodigo() + " registrado sin generar asiento.");
            resultado.setContabilidadActiva(Boolean.FALSE);
            resultado.setMensaje("Cobro registrado. La contabilidad de CRD está desactivada:"
                    + " no se generó asiento.");
            return resultado;
        }

        Asiento asientoTransitorio = generarAsientoTransitorio(cobro);
        cobro.setAsientoTransitorio(asientoTransitorio);
        cobroCreditoDaoService.save(cobro, cobro.getCodigo());

        resultado.setContabilidadActiva(Boolean.TRUE);
        resultado.setIdAsientoTransitorio(asientoTransitorio.getCodigo());
        resultado.setNumeroAsientoTransitorio(asientoTransitorio.getNumero() != null
                ? asientoTransitorio.getNumero().toString() : null);
        resultado.setMensaje("Cobro registrado y asiento transitorio generado.");
        return resultado;
    }

    @Override
    public CobroCredito aprobarCobro(Long idCobro, String usuario) throws Throwable {
        System.out.println("CobroCreditoService.aprobarCobro - cobro: " + idCobro);
        // U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        CobroCredito cobro = buscarCobro(idCobro);
        if (cobro.getEstado() == null || cobro.getEstado() != CrdEstadoCobro.REGISTRADO) {
            throw new IncomeException("El cobro " + idCobro + " está en estado "
                    + textoEstado(cobro.getEstado()) + "; solo se puede aprobar un cobro en"
                    + " estado REGISTRADO");
        }
        // C17: no se aprueba un cobro cuya fecha de afectación cae en un mes ya cerrado.
        estadoCierreService.validarMovimientoCartera(derivarEmpresaCobro(cobro), cobro.getFechaAfectacion(),
                "la aprobación del cobro " + idCobro);
        cobro.setEstado(Long.valueOf(CrdEstadoCobro.APROBADO));
        cobro.setUsuarioAprobacion(usuario);
        cobro.setFechaAprobacion(LocalDateTime.now());
        return cobroCreditoDaoService.save(cobro, cobro.getCodigo());
    }

    @Override
    public CobroCredito rechazarCobro(Long idCobro, String usuario, String motivo) throws Throwable {
        System.out.println("CobroCreditoService.rechazarCobro - cobro: " + idCobro);
        // U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        if (motivo == null || motivo.trim().isEmpty()) {
            throw new IncomeException("El motivo del rechazo es obligatorio");
        }
        // La comprobación del estado ocurre ACÁ, dentro de la misma transacción que el
        // cambio (@Stateless sin @TransactionAttribute -> REQUIRED por default): no hay
        // ventana entre leer el estado y escribirlo donde un PROCESO simultáneo pueda
        // colarse sin que esta transacción lo vea.
        CobroCredito cobro = buscarCobro(idCobro);
        long estado = cobro.getEstado() != null ? cobro.getEstado() : -1L;
        if (estado != CrdEstadoCobro.REGISTRADO && estado != CrdEstadoCobro.APROBADO) {
            throw new IncomeException("El cobro " + idCobro + " está en estado "
                    + textoEstado(cobro.getEstado()) + "; solo se puede rechazar un cobro"
                    + " REGISTRADO o APROBADO (nunca uno ya PROCESADO)");
        }
        cobro.setEstado(Long.valueOf(CrdEstadoCobro.RECHAZADO));
        cobro.setUsuarioRechazo(usuario);
        cobro.setFechaRechazo(LocalDateTime.now());
        cobro.setMotivoRechazo(motivo.trim());
        return cobroCreditoDaoService.save(cobro, cobro.getCodigo());
    }

    @Override
    public CobroCredito editarYReenviarCobro(Long idCobro, String usuario,
            SolicitudEdicionCobro correccion) throws Throwable {
        System.out.println("CobroCreditoService.editarYReenviarCobro - cobro: " + idCobro);
        // U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        if (correccion == null) {
            throw new IncomeException("La corrección es obligatoria");
        }
        CobroCredito cobro = buscarCobro(idCobro);
        if (cobro.getEstado() == null || cobro.getEstado() != CrdEstadoCobro.RECHAZADO) {
            throw new IncomeException("El cobro " + idCobro + " está en estado "
                    + textoEstado(cobro.getEstado()) + "; solo se puede corregir y reenviar un"
                    + " cobro RECHAZADO");
        }

        // Reusa EXACTAMENTE las mismas validaciones que un registro nuevo — entidad y tipo de
        // operación son los del cobro existente, no se pueden cambiar acá.
        SolicitudRegistroCobro solicitudValidacion = new SolicitudRegistroCobro();
        solicitudValidacion.setIdEntidad(cobro.getEntidad().getCodigo());
        solicitudValidacion.setTipoOperacion(cobro.getTipoOperacion());
        solicitudValidacion.setIdCuentaBancaria(correccion.getIdCuentaBancaria());
        solicitudValidacion.setReferencia(correccion.getReferencia());
        solicitudValidacion.setRutaRespaldo(correccion.getRutaRespaldo());
        solicitudValidacion.setValor(correccion.getValor());
        solicitudValidacion.setFecha(correccion.getFecha());
        // fechaAfectacion es OPCIONAL en la corrección (contrato §2): si no viene, se revalida
        // la que el cobro ya tenía — nunca se queda sin fecha de afectación, y un período que se
        // cerró entre el registro y el reenvío igual se detecta acá.
        LocalDate fechaAfectacionEfectiva = correccion.getFechaAfectacion() != null
                ? correccion.getFechaAfectacion() : cobro.getFechaAfectacion();
        solicitudValidacion.setFechaAfectacion(fechaAfectacionEfectiva);
        solicitudValidacion.setObservacion(correccion.getObservacion());
        solicitudValidacion.setOmitirControlDuplicado(correccion.getOmitirControlDuplicado());
        solicitudValidacion.setMotivoOmision(correccion.getMotivoOmision());
        solicitudValidacion.setUsuario(usuario);
        solicitudValidacion.setDetalles(correccion.getDetalles());
        // referenciaOriginal = la que YA tiene guardada este cobro (recortada) — si la corrección
        // no la cambia, validar() se salta el chequeo de unicidad. Necesario porque puede existir
        // un duplicado histórico (p.ej. otro cobro ANULADO o pre-índice) contra el que este mismo
        // cobro ya choca sin que el usuario esté tocando la referencia.
        String referenciaOriginal = cobro.getReferencia() != null ? cobro.getReferencia().trim() : null;
        validar(solicitudValidacion, idCobro, referenciaOriginal);
        // validar() normaliza (trim) la referencia mutando solicitudValidacion — pero el WRITE
        // de más abajo (:372) lee de `correccion`, un objeto DISTINTO. Sin este propagado, la
        // referencia se guardaría sin recortar y divergiría del valor ya validado como único.
        correccion.setReferencia(solicitudValidacion.getReferencia());
        // L-9: la constancia de una omision de cobro duplicado quedo en la observacion validada: es la que se guarda.
        correccion.setObservacion(solicitudValidacion.getObservacion());

        // ¿Hace falta rehacer el asiento? Solo si cambia el monto o la cuenta bancaria — el
        // DEBE del asiento transitorio depende de las dos. Referencia/observación/respaldo no
        // afectan ninguna cuenta contable.
        boolean cambioMonto = Math.abs(redondear(correccion.getValor()) - redondear(nvl(cobro.getValor()))) > TOLERANCIA_CUADRE;
        boolean cambioCuenta = cobro.getCuentaBancaria() == null
                || !cobro.getCuentaBancaria().getCodigo().equals(correccion.getIdCuentaBancaria());
        // fechaAfectacion fija la fecha del transitorio (contrato §2): si cambia, se rehace
        // igual que con el monto o la cuenta, aunque no haya cambiado ninguno de los dos.
        boolean cambioFechaAfectacion = !java.util.Objects.equals(cobro.getFechaAfectacion(), fechaAfectacionEfectiva);
        boolean rehacerAsiento = cambioMonto || cambioCuenta || cambioFechaAfectacion;

        if (rehacerAsiento && cobro.getAsientoTransitorio() != null) {
            anularAsientoDelCobro(cobro.getAsientoTransitorio(), idCobro, usuario,
                    "Corrección del cobro " + idCobro + ": se " + (cambioMonto && cambioCuenta
                            ? "corrigió el monto y la cuenta bancaria" : cambioMonto
                                    ? "corrigió el monto" : "corrigió la cuenta bancaria")
                            + ". El asiento se rehace con los datos corregidos.");
            cobro.setAsientoTransitorio(null);
        }

        // El detalle se reemplaza entero: las líneas viejas nunca tuvieron
        // EventoPrestamo/PagoAporte porque el cobro nunca se procesó (solo se llega acá desde
        // RECHAZADO), así que no hay nada que preservar.
        for (DetalleCobroCredito lineaVieja : detalleCobroCreditoDaoService.selectByCobro(idCobro)) {
            // 2026-10-12: los aportes consumidos (CRD.DAPR) cuelgan de la línea por FK — se
            // borran ANTES que ella; sin esto el reenvío de una precancelación/abono mixto
            // rechazado reventaba por la FK, o dejaba huérfano el desglose viejo.
            for (DetalleAportePrecancelacion aporteViejo
                    : detalleAportePrecancelacionDaoService.selectByDetalleCobro(lineaVieja.getCodigo())) {
                detalleAportePrecancelacionDaoService.remove(new DetalleAportePrecancelacion(),
                        aporteViejo.getCodigo());
            }
            detalleCobroCreditoDaoService.remove(new DetalleCobroCredito(), lineaVieja.getCodigo());
        }

        cobro.setCuentaBancaria(cuentaBancariaDaoService.selectById(correccion.getIdCuentaBancaria(),
                NombreEntidadesTesoreria.CUENTA_BANCARIA));
        cobro.setReferencia(correccion.getReferencia());
        cobro.setRutaRespaldo(correccion.getRutaRespaldo().trim());
        cobro.setValor(redondear(correccion.getValor()));
        cobro.setFecha(correccion.getFecha());
        cobro.setFechaAfectacion(fechaAfectacionEfectiva);
        cobro.setObservacion(correccion.getObservacion());
        cobro.setEstado(Long.valueOf(CrdEstadoCobro.REGISTRADO));
        cobro.setUsuarioRegistro(usuario);
        cobro.setFechaRegistro(LocalDateTime.now());
        cobro = cobroCreditoDaoService.save(cobro, cobro.getCodigo());

        for (DetalleRegistroCobroDTO lineaSolicitud : correccion.getDetalles()) {
            DetalleCobroCredito linea = new DetalleCobroCredito();
            linea.setCobroCredito(cobro);
            if (lineaSolicitud.getIdPrestamo() != null) {
                linea.setPrestamo(buscarPrestamo(lineaSolicitud.getIdPrestamo()));
            }
            linea.setValor(redondear(lineaSolicitud.getValor()));
            linea.setModalidad(modalidadAPersistir(lineaSolicitud));
            if (lineaSolicitud.getIdTipoAporte() != null) {
                linea.setTipoAporte(buscarTipoAporte(lineaSolicitud.getIdTipoAporte()));
            }
            linea.setPeriodoDevengo(lineaSolicitud.getPeriodoDevengo());
            linea.setObservacion(lineaSolicitud.getObservacion());
            copiarDestinoExcedente(linea, lineaSolicitud);
            if (lineaSolicitud.getValorPorCobrarHerederos() != null && lineaSolicitud.getValorPorCobrarHerederos() != 0.0) {
                linea.setValorPorCobrar(redondear(lineaSolicitud.getValorPorCobrarHerederos()));
            }
            linea = detalleCobroCreditoDaoService.save(linea, null);

            // Mismo guardado de aportes que registrarCobro (validar() ya los revisó arriba).
            if (lineaSolicitud.getAportes() != null && !lineaSolicitud.getAportes().isEmpty()) {
                for (DesgloseAporte renglon : lineaSolicitud.getAportes()) {
                    DetalleAportePrecancelacion lineaAporte = new DetalleAportePrecancelacion();
                    lineaAporte.setDetalleCobroCredito(linea);
                    lineaAporte.setTipoAporte(buscarTipoAporte(renglon.getIdTipoAporte()));
                    lineaAporte.setValor(redondear(renglon.getValor()));
                    detalleAportePrecancelacionDaoService.save(lineaAporte, null);
                }
            }
        }

        if (rehacerAsiento && configuracionContabilidadService.contabilidadActiva()) {
            Asiento nuevoAsiento = generarAsientoTransitorio(cobro);
            cobro.setAsientoTransitorio(nuevoAsiento);
            cobro = cobroCreditoDaoService.save(cobro, cobro.getCodigo());
        }

        return cobro;
    }

    @Override
    public CobroCredito anularCobro(Long idCobro, String usuario, String motivo) throws Throwable {
        System.out.println("CobroCreditoService.anularCobro - cobro: " + idCobro);
        // U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        if (motivo == null || motivo.trim().isEmpty()) {
            throw new IncomeException("El motivo de la anulación es obligatorio");
        }
        CobroCredito cobro = buscarCobro(idCobro);
        long estado = cobro.getEstado() != null ? cobro.getEstado() : -1L;
        // Criterio (2026-08-30, extendido tras revisión del árbitro): el reverso lo maneja
        // ESTE método cuando el tipo de operación no tiene una única herramienta externa de
        // un-solo-evento que le sirva — PAGO_MULTIPLE y COBRO_MIXTO porque generan VARIOS
        // EventoPrestamo (anularOperacion solo toma uno), REGISTRO_APORTE porque NO genera
        // ningún EventoPrestamo — no hay redirección posible, el único reverso de un aporte es
        // el que se construye acá (ver AporteService#reversarAporte). Y desde 2026-08-31,
        // REGISTRO_APORTE puede tener VARIAS líneas (varios tipos de aporte en el mismo
        // cobro) — el bucle de abajo ya reversaba por línea antes de ese cambio, así que
        // sigue cubriendo N aportes sin tocarlo: cada línea con pagoAporte se reversa
        // independiente. Se delega al reverso por préstamo (anularOperacion) solo cuando la
        // operación es de una sola línea Y esa línea es de préstamo: PAGO_CUOTA,
        // ABONO_CAPITAL, PRECANCELACION — ahí un evento, un préstamo, es exactamente lo
        // correcto y no hay nada que arreglar.
        boolean reversoPorLineas = CrdTipoOperacionCobro.COBRO_MIXTO.equals(cobro.getTipoOperacion())
                || CrdTipoOperacionCobro.PAGO_MULTIPLE.equals(cobro.getTipoOperacion())
                || CrdTipoOperacionCobro.REGISTRO_APORTE.equals(cobro.getTipoOperacion());
        if (estado == CrdEstadoCobro.PROCESADO && !reversoPorLineas) {
            throw new IncomeException("El cobro " + idCobro + " ya fue PROCESADO; para"
                    + " deshacerlo use el reverso del proceso (POST /rest/cbcr/" + idCobro
                    + "/reversar), que revierte los pagos, las bandas y los asientos, y"
                    + " devuelve el cobro a la bandeja.");
        }
        if (estado == CrdEstadoCobro.ANULADO) {
            throw new IncomeException("El cobro " + idCobro + " ya está ANULADO");
        }

        // Cobro PROCESADO de un tipo con reverso por líneas: "un depósito = un cobro = una
        // aprobación = un reverso" (defecto de producción del 2026-08-30 — un cobro múltiple
        // bypaseó la bandeja y, al anularlo por fuera con un solo idEvento, revirtió un
        // préstamo y dejó el otro y los aportes intactos). Acá se revierten TODAS las líneas
        // del detalle, en la MISMA transacción que este método: si cualquier línea falla, el
        // contenedor revierte todo y ninguna queda a medias.
        if (estado == CrdEstadoCobro.PROCESADO) {
            // C17: anular un cobro procesado de un mes cerrado para cartera solo si su contabilidad
            // también está cerrada (el efecto va al reverso en un mes abierto); si no, reabrir la cartera.
            estadoCierreService.validarAnulacionCartera(derivarEmpresaCobro(cobro), cobro.getFechaAfectacion(),
                    "la anulación del cobro " + idCobro);
            String motivoLinea = "Anulación del cobro " + idCobro + ": " + motivo.trim();
            reversarLineasProcesadas(cobro, usuario, motivoLinea);
        }

        // Idempotente por (origen, idOrigen) — PLAN-AUDITORIA-BANDAS.md §9: si el cobro nunca
        // llegó a PROCESADO no hay filas de CRD.DSBN que borrar y esto no hace nada. Antes de
        // este cambio (2026-09-07) nunca se llamaba acá: cada PAGO_MULTIPLE/COBRO_MIXTO/
        // REGISTRO_APORTE anulado dejaba su distribución de bandas viva, y la auditoría de
        // bandas contaba plata ya revertida.
        distribucionBandaService.eliminarDistribucion(DsbnOrigen.COBRO_INDIVIDUAL, idCobro);

        // No hubo cobro: el DEBE al banco nunca debió registrarse, a diferencia de un rechazo
        // simple (que sí corresponde a un cobro real, mal registrado). Por eso ACÁ SÍ se
        // reversan los tres asientos (2026-08-31: antes eran dos, ahora con el de reparto).
        //
        // Orden 3, 2, 1 — inverso al de generación (1 al registrar; 2 y 3 al procesar, 2
        // antes que 3). Contablemente da igual: cada Asiento es autocontenido (D=H propio) y
        // asientoService.anulaAsiento no depende de que otro ya esté anulado. Es solo
        // legibilidad — quien lea el log de una anulación entiende el orden inverso sin
        // pensarlo — no hay ninguna dependencia funcional entre los tres que exija este
        // orden hoy.
        if (cobro.getAsientoDefinitivo() != null) {
            anularAsientoDelCobro(cobro.getAsientoDefinitivo(), idCobro, usuario,
                    "Anulación del cobro " + idCobro + ": " + motivo.trim());
        }
        if (cobro.getAsientoReparto() != null) {
            anularAsientoDelCobro(cobro.getAsientoReparto(), idCobro, usuario,
                    "Anulación del cobro " + idCobro + ": " + motivo.trim());
        }
        if (cobro.getAsientoTransitorio() != null) {
            anularAsientoDelCobro(cobro.getAsientoTransitorio(), idCobro, usuario,
                    "Anulación del cobro " + idCobro + ": " + motivo.trim());
        }

        // ÍTEM 4, diseño §5/0c: re-provisión, una sola vez, de lo que este cobro había
        // reversado al procesar — CASO B del javadoc de ContabilidadPrestamoService#contabilizarReverso
        // (el asiento es de CBCR, no del hook por evento; acá es donde corresponde). Solo si
        // llegó a PROCESADO: antes de eso nunca se generó ningún MVIC tipo 2 que compensar.
        if (estado == CrdEstadoCobro.PROCESADO) {
            List<PagoPrestamo> pagosAnuladosDelCobro = new ArrayList<>();
            for (DetalleCobroCredito detalle : detalleCobroCreditoDaoService.selectByCobro(idCobro)) {
                if (detalle.getEventoPrestamo() != null) {
                    pagosAnuladosDelCobro.addAll(pagoPrestamoDaoService.selectByEvento(
                        detalle.getEventoPrestamo().getCodigo()));
                }
            }
            provisionInteresService.reProvisionarPorAnulacion(pagosAnuladosDelCobro, derivarEmpresaCobro(cobro),
                fechaReProvision(cobro), "REVERSO_CBCR", idCobro, usuario);
            for (DetalleCobroCredito detalle : detalleCobroCreditoDaoService.selectByCobro(idCobro)) {
                if (detalle.getEventoPrestamo() != null) {
                    reversoMoraCancelacionService.anularPorEvento(detalle.getEventoPrestamo().getCodigo());
                devengoCompletoService.anularPorEvento(detalle.getEventoPrestamo().getCodigo());
                    devengoCompletoService.anularPorEvento(detalle.getEventoPrestamo().getCodigo());
                }
            }
        }

        cobro.setEstado(Long.valueOf(CrdEstadoCobro.ANULADO));
        cobro.setUsuarioAnulacion(usuario);
        cobro.setFechaAnulacion(LocalDateTime.now());
        cobro.setMotivoAnulacion(motivo.trim());
        cobro = cobroCreditoDaoService.save(cobro, cobro.getCodigo());

        // Cascada a ACCN (§5 del plan): "anulado" en el ciclo de vida del acuerdo significa
        // exactamente esto — se anuló su CBCR antes de procesarlo. No es una acción que el
        // usuario dispare sobre el acuerdo directamente.
        if (CrdTipoOperacionCobro.ACUERDO_CONDONACION.equals(cobro.getTipoOperacion())) {
            AcuerdoCondonacion acuerdo = acuerdoCondonacionDaoService.selectByCobroCredito(idCobro);
            if (acuerdo != null) {
                acuerdoCondonacionService.anularAcuerdoPorCobro(acuerdo.getCodigo(),
                        cobro.getUsuarioAnulacion(), cobro.getFechaAnulacion(), cobro.getMotivoAnulacion());
            }
        }

        return cobro;
    }

    /**
     * Reversa TODAS las líneas del detalle de un cobro PROCESADO — préstamos vía
     * {@link ProcesoPagoPrestamoService#anularOperacion} (una llamada por línea, ese método NO
     * se toca) y aportes vía {@link AporteService#reversarAporte}. Extraído de
     * {@link #anularCobro} (2026-09-07) para compartirlo con {@link #reversarProceso}: el
     * bucle es el MISMO en los dos casos, solo cambia qué pasa con el cobro después (queda
     * ANULADO y terminal, o vuelve a APROBADO para reprocesar).
     *
     * Todo o nada: si cualquier línea falla, el llamador (dentro de la misma transacción)
     * revierte el resto. El mensaje de error identifica la línea/préstamo/aporte que bloqueó
     * — típico {@code ERR_EVENTO_POSTERIOR_VIGENTE}, porque ESE préstamo recibió otra
     * operación después de este cobro y hay que anular esa primero.
     *
     * @param cobro       : El cobro cuyas líneas se reversan
     * @param usuario     : Usuario que ejecuta la reversión
     * @param motivoLinea : Motivo ya armado por el llamador (nombra el cobro y el motivo de
     *                      quien anula o reversa)
     * @throws Throwable  : Si alguna línea rechaza su reverso
     */
    private void reversarLineasProcesadas(CobroCredito cobro, String usuario, String motivoLinea)
            throws Throwable {
        Long idCobro = cobro.getCodigo();
        List<DetalleCobroCredito> detalles = detalleCobroCreditoDaoService.selectByCobro(idCobro);
        // Destino elegible del excedente: PRIMERO se valida (si la orden de pago de una devolución ya se pagó no se toca NADA), y recién
        // después se reversa lo demás y se anulan las órdenes. Vale con la propiedad apagada: un cobro ya procesado se reversa igual.
        List<Long> ordenesAAnular = validarOrdenesDeDevolucion(detalles, idCobro);
        for (DetalleCobroCredito linea : detalles) {
            if (linea.getPagoAporte() != null) {
                Long idAporte = linea.getPagoAporte().getAporte() != null
                        ? linea.getPagoAporte().getAporte().getCodigo() : null;
                if (idAporte != null) {
                    try {
                        aporteService.reversarAporte(idAporte, usuario, motivoLinea);
                    } catch (com.saa.basico.util.UsuarioInvalidoException e) {
                        throw e; // U-5b §5.C: el rechazo por usuario inválido llega tal cual, sin re-envolver
                    } catch (IncomeException e) {
                        throw new IncomeException("No se pudo anular el cobro " + idCobro
                                + ": el aporte " + idAporte + " (línea " + linea.getCodigo()
                                + ") lo rechazó: " + e.getMessage());
                    }
                }
            } else if (linea.getEventoPrestamo() != null) {
                SolicitudAnulacion solicitudAnulacion = new SolicitudAnulacion();
                solicitudAnulacion.setIdEvento(linea.getEventoPrestamo().getCodigo());
                solicitudAnulacion.setUsuario(usuario);
                solicitudAnulacion.setMotivo(motivoLinea);
                // idEmpresa lo pone CBCR con la empresa derivada de la cuenta bancaria del
                // cobro, NUNCA la que vino del cliente (contrato
                // API-EMPRESA-CONTABLE-CRD.md §2).
                solicitudAnulacion.setIdEmpresa(derivarEmpresaCobro(cobro));
                Long idPrestamoLinea = linea.getPrestamo() != null
                        ? linea.getPrestamo().getCodigo() : null;
                ResultadoAnulacion resultadoAnulacion;
                try {
                    resultadoAnulacion = procesoPagoPrestamoService.anularOperacion(solicitudAnulacion);
                } catch (com.saa.basico.util.UsuarioInvalidoException e) {
                    throw e; // U-5b §5.C: el rechazo por usuario inválido llega tal cual, sin re-envolver
                } catch (IncomeException e) {
                    // Todo-o-nada es correcto (si un préstamo no se puede reversar, no se
                    // reversa nada) — pero sin este contexto, un cobro de 3+ líneas deja al
                    // usuario con un error genérico sin saber cuál de los préstamos lo
                    // bloqueó ni por qué (típicamente ERR_EVENTO_POSTERIOR_VIGENTE: hay una
                    // operación más nueva sobre ESE préstamo específico que hay que anular
                    // primero).
                    throw new IncomeException("No se pudo anular el cobro " + idCobro
                            + ": el préstamo " + idPrestamoLinea + " (línea " + linea.getCodigo()
                            + ", evento " + linea.getEventoPrestamo().getCodigo() + ") lo rechazó: "
                            + e.getMessage());
                }
                System.out.println("  ↩️ Cobro " + idCobro + " - préstamo "
                        + resultadoAnulacion.getIdPrestamo() + " revertido (evento "
                        + resultadoAnulacion.getIdEvento() + ")");
            }
        }
        anularOrdenesDeDevolucion(ordenesAAnular, usuario, motivoLinea);
    }

    @Override
    public CobroCredito reversarProceso(Long idCobro, String usuario, String motivo) throws Throwable {
        System.out.println("CobroCreditoService.reversarProceso - cobro: " + idCobro);
        // U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        // Comprobación de estado DENTRO de la misma transacción que el cambio — mismo
        // razonamiento que aprobarCobro/rechazarCobro/procesarCobro.
        CobroCredito cobro = buscarCobro(idCobro);
        long estado = cobro.getEstado() != null ? cobro.getEstado() : -1L;
        if (estado != CrdEstadoCobro.PROCESADO) {
            throw new IncomeException("El cobro " + idCobro + " está en estado "
                    + textoEstado(cobro.getEstado()) + "; solo se puede reversar un cobro PROCESADO");
        }
        if (motivo == null || motivo.trim().isEmpty()) {
            throw new IncomeException("El motivo del reverso es obligatorio");
        }
        String motivoTrim = motivo.trim();
        String motivoLinea = "Reverso del cobro " + idCobro + ": " + motivoTrim;
        // C17: mismo criterio que la anulación de un cobro procesado.
        estadoCierreService.validarAnulacionCartera(derivarEmpresaCobro(cobro), cobro.getFechaAfectacion(),
                "el reverso del cobro " + idCobro);

        // Paso 2 — reversar TODAS las líneas del detalle (mismo bucle que anularCobro, ver
        // reversarLineasProcesadas).
        reversarLineasProcesadas(cobro, usuario, motivoLinea);

        // ÍTEM 4, diseño §5/0c: re-provisión de lo que este cobro había reversado al procesar.
        // Tiene que ir ACÁ, antes del paso 6 (desenganchar el detalle): después de eso
        // detalle.getEventoPrestamo() ya es null y no hay cómo llegar a los pagos.
        List<PagoPrestamo> pagosAnuladosDelReverso = new ArrayList<>();
        for (DetalleCobroCredito detalle : detalleCobroCreditoDaoService.selectByCobro(idCobro)) {
            if (detalle.getEventoPrestamo() != null) {
                pagosAnuladosDelReverso.addAll(pagoPrestamoDaoService.selectByEvento(
                    detalle.getEventoPrestamo().getCodigo()));
            }
        }
        provisionInteresService.reProvisionarPorAnulacion(pagosAnuladosDelReverso, derivarEmpresaCobro(cobro),
            fechaReProvision(cobro), "REVERSO_CBCR", idCobro, usuario);
        for (DetalleCobroCredito detalle : detalleCobroCreditoDaoService.selectByCobro(idCobro)) {
            if (detalle.getEventoPrestamo() != null) {
                reversoMoraCancelacionService.anularPorEvento(detalle.getEventoPrestamo().getCodigo());
            }
        }

        // ACUERDO_CONDONACION (2026-09-07, CORRECCION-REVERSO-ACUERDO-CONDONACION.md): además
        // del reverso de línea de arriba, el acuerdo mismo tiene que volver a VIGENTE, y
        // desengancharse del EventoPrestamo que reversarLineasProcesadas acaba de anular —
        // igual criterio que anularCobro:549-555 para su cascada a ACCN. Si el acuerdo no
        // existe, no falla: sigue, igual que anularCobro.
        if (CrdTipoOperacionCobro.ACUERDO_CONDONACION.equals(cobro.getTipoOperacion())) {
            AcuerdoCondonacion acuerdo = acuerdoCondonacionDaoService.selectByCobroCredito(idCobro);
            if (acuerdo != null) {
                acuerdoCondonacionService.reabrirAcuerdoPorReverso(acuerdo.getCodigo(), usuario,
                        LocalDateTime.now(), motivoLinea);
            }
        }

        // Paso 3 — borrar la distribución de bandas. Siempre corrió al procesar (procesarCobro),
        // así que un cobro PROCESADO siempre tiene algo que borrar acá.
        distribucionBandaService.eliminarDistribucion(DsbnOrigen.COBRO_INDIVIDUAL, idCobro);

        // Paso 4 — anular los asientos del proceso, orden inverso al de generación (3 -> 2), y
        // dejar las dos referencias en null: a diferencia de anularCobro (donde el cobro queda
        // muerto y no importa), acá el cobro vuelve a vivir y procesarCobro va a generar
        // asientos NUEVOS si se reprocesa.
        if (cobro.getAsientoDefinitivo() != null) {
            anularAsientoDelCobro(cobro.getAsientoDefinitivo(), idCobro, usuario, motivoLinea);
            cobro.setAsientoDefinitivo(null);
        }
        if (cobro.getAsientoReparto() != null) {
            anularAsientoDelCobro(cobro.getAsientoReparto(), idCobro, usuario, motivoLinea);
            cobro.setAsientoReparto(null);
        }

        // Paso 5 — anular y REGENERAR el transitorio (decisión del usuario 2026-09-07). Patrón
        // calcado de editarYReenviarCobro (líneas ~373-380 y ~416-420): la guarda de
        // contabilidadActiva() no es opcional, si la contabilidad de CRD está apagada el cobro
        // se queda sin transitorio, igual que al registrar. El asiento nuevo lleva la fecha de
        // HOY; si el período del asiento original está MAYORIZADO, generarAsientoTransitorio
        // falla fuerte (AsientoService#saveSingle ya valida el período) y toda la transacción
        // se revierte.
        if (cobro.getAsientoTransitorio() != null) {
            anularAsientoDelCobro(cobro.getAsientoTransitorio(), idCobro, usuario,
                    "Reverso del cobro " + idCobro + ": " + motivoTrim + ". El asiento se rehace.");
            cobro.setAsientoTransitorio(null);
        }
        if (configuracionContabilidadService.contabilidadActiva()) {
            cobro.setAsientoTransitorio(generarAsientoTransitorio(cobro));
        }

        // Paso 6 — desenganchar el detalle. NO existe en anularCobro y acá es obligatorio:
        // allá el cobro muere, acá vuelve a vivir, y sin esto enlazarEvento escribiría encima
        // de un evento YA ANULADO al reprocesar (y un anularCobro posterior intentaría
        // re-anular ese evento muerto).
        List<DetalleCobroCredito> detalles = detalleCobroCreditoDaoService.selectByCobro(idCobro);
        for (DetalleCobroCredito linea : detalles) {
            linea.setEventoPrestamo(null);
            linea.setPagoAporte(null);
            detalleCobroCreditoDaoService.save(linea, linea.getCodigo());
        }

        // Paso 7 — sellar la huella y devolver el cobro a la bandeja. usuarioAprobacion/
        // fechaAprobacion NO se tocan: la aprobación original sigue siendo válida y es lo que
        // habilita reprocesar sin que contabilidad apruebe de nuevo.
        cobro.setEstado(Long.valueOf(CrdEstadoCobro.APROBADO));
        cobro.setUsuarioReverso(usuario);
        cobro.setFechaReverso(LocalDateTime.now());
        cobro.setMotivoReverso(motivoTrim);
        cobro.setNumeroReversos((cobro.getNumeroReversos() != null ? cobro.getNumeroReversos() : 0L) + 1);
        cobro = cobroCreditoDaoService.save(cobro, cobro.getCodigo());

        return cobro;
    }

    private double nvl(Double valor) {
        return valor != null ? valor : 0.0;
    }

    // =====================================================================
    // Destino elegible del excedente (propiedad saa.cobros.destinoExcedente, apagada por defecto) —
    // docs/logica-negocio/crd/P3-E2-DESTINO-EXCEDENTE-CBCR.md. La línea DEVOLUCION de un cobro no es de préstamo ni de aporte: no
    // pasa por el motor, no cuenta para clasificar el cobro y se contabiliza aparte (H línea 61 + orden de pago en Tesorería).
    // =====================================================================

    static boolean esLineaDevolucion(DetalleRegistroCobroDTO linea) {
        return linea != null && CrdDestinoExcedente.DEVOLUCION.equals(linea.getDestinoExcedente());
    }

    static boolean esDevolucion(DetalleCobroCredito linea) {
        return linea != null && CrdDestinoExcedente.DEVOLUCION.equals(linea.getDestinoExcedente());
    }

    /** Cuántas líneas del registro NO son de devolución (las que cuentan para «una sola línea ⇒ PAGO_CUOTA»). */
    static int contarSinDevolucion(List<DetalleRegistroCobroDTO> detalles) {
        int n = 0;
        for (DetalleRegistroCobroDTO linea : detalles) {
            if (!esLineaDevolucion(linea)) {
                n++;
            }
        }
        return n;
    }

    static List<DetalleCobroCredito> sinDevolucion(List<DetalleCobroCredito> lineas) {
        List<DetalleCobroCredito> resultado = new ArrayList<>();
        if (lineas != null) {
            for (DetalleCobroCredito linea : lineas) {
                if (!esDevolucion(linea)) {
                    resultado.add(linea);
                }
            }
        }
        return resultado;
    }

    static List<DetalleCobroCredito> soloDevolucion(List<DetalleCobroCredito> lineas) {
        List<DetalleCobroCredito> resultado = new ArrayList<>();
        if (lineas != null) {
            for (DetalleCobroCredito linea : lineas) {
                if (esDevolucion(linea)) {
                    resultado.add(linea);
                }
            }
        }
        return resultado;
    }

    private double sumaValores(List<DetalleCobroCredito> lineas) {
        double suma = 0.0;
        for (DetalleCobroCredito linea : lineas) {
            suma += nvl(linea.getValor());
        }
        return suma;
    }

    /** Guarda en la línea los campos del destino elegible del excedente (nulos si la solicitud no los trae). */
    private void copiarDestinoExcedente(DetalleCobroCredito linea, DetalleRegistroCobroDTO lineaSolicitud) {
        linea.setDestinoExcedente(esLineaDevolucion(lineaSolicitud) ? CrdDestinoExcedente.DEVOLUCION : null);
        linea.setSinDevengo(Boolean.TRUE.equals(lineaSolicitud.getSinDevengo()) ? Long.valueOf(1L) : null);
    }

    /**
     * Forma de las líneas de destino del excedente y gate de la propiedad. Va ANTES del resto de {@code validar}: con la propiedad
     * apagada, cualquier línea de devolución o de aporte sin devengo se rechaza con {@code DESTINO_EXCEDENTE_NO_HABILITADO}.
     */
    private void validarDestinoExcedente(List<DetalleRegistroCobroDTO> detalles) throws Throwable {
        int devoluciones = 0;
        int otras = 0;
        boolean usaDestino = false;
        for (DetalleRegistroCobroDTO linea : detalles) {
            if (linea == null) {
                continue;
            }
            String destino = linea.getDestinoExcedente();
            if (destino != null && !destino.trim().isEmpty() && !CrdDestinoExcedente.DEVOLUCION.equals(destino)) {
                throw new IncomeException("DESTINO_EXCEDENTE_DESCONOCIDO: Destino de excedente no reconocido: '" + destino + "'; el único destino admitido es "
                        + CrdDestinoExcedente.DEVOLUCION + ".");
            }
            if (esLineaDevolucion(linea)) {
                devoluciones++;
            } else {
                otras++;
            }
            if (Boolean.TRUE.equals(linea.getSinDevengo())) {
                usaDestino = true;
            }
        }
        if (devoluciones > 0) {
            usaDestino = true;
        }
        if (usaDestino && !CrdDestinoExcedente.habilitado()) {
            throw new IncomeException("DESTINO_EXCEDENTE_NO_HABILITADO: el destino elegible del excedente (devolución o aporte sin devengo) no está"
                    + " habilitado.");
        }
        if (devoluciones > 1) {
            throw new IncomeException("DEVOLUCION_DUPLICADA: El cobro admite como máximo una línea de devolución");
        }
        if (devoluciones == 1 && otras == 0) {
            throw new IncomeException("COBRO_SOLO_DEVOLUCION: Un cobro no puede ser solo devolución: debe tener al menos otra línea (préstamo o aporte)");
        }
        for (DetalleRegistroCobroDTO linea : detalles) {
            if (!esLineaDevolucion(linea)) {
                continue;
            }
            if (linea.getIdPrestamo() != null || linea.getIdTipoAporte() != null || linea.getPeriodoDevengo() != null
                    || linea.getIdAcuerdo() != null || linea.getModalidad() != null || Boolean.TRUE.equals(linea.getSinDevengo())
                    || linea.getRegenerarTabla() != null || linea.getNumeroCuotaAbono() != null
                    || (linea.getAportes() != null && !linea.getAportes().isEmpty())) {
                throw new IncomeException("DEVOLUCION_CON_CAMPOS: La línea de devolución no lleva préstamo, tipo de aporte, período de devengo, acuerdo, modalidad,"
                        + " aportes consumidos ni sinDevengo: es solo el valor que se devuelve");
            }
        }
    }

    /** Aporte sin devengo: solo cesantía (11) o jubilación (9), de un tipo que el partícipe tenga, y sin período de devengo. */
    private void validarAporteSinDevengo(DetalleRegistroCobroDTO linea, TipoAporte tipoAporte, Entidad entidad) throws Throwable {
        long idTipo = linea.getIdTipoAporte().longValue();
        if (idTipo != TIPO_APORTE_CESANTIA && idTipo != TIPO_APORTE_JUBILACION) {
            throw new IncomeException("SIN_DEVENGO_TIPO_NO_ADMITIDO: El aporte sin devengo solo admite los tipos " + TIPO_APORTE_CESANTIA + " (cesantía) y "
                    + TIPO_APORTE_JUBILACION + " (jubilación); el tipo " + idTipo + " (" + tipoAporte.getNombre() + ") no se puede");
        }
        if (linea.getPeriodoDevengo() != null) {
            throw new IncomeException("SIN_DEVENGO_CON_PERIODO: Una línea de aporte lleva período de devengo o sinDevengo, no las dos cosas");
        }
        if (!aporteDaoService.participeTieneTipoAporte(entidad.getCodigo(), Long.valueOf(idTipo))) {
            throw new IncomeException("TIPO_APORTE_NO_DEL_PARTICIPE: El partícipe " + entidad.getCodigo() + " no tiene el tipo de aporte " + idTipo + " ("
                    + tipoAporte.getNombre() + "); no se le puede registrar un aporte sin devengo de ese tipo");
        }
    }

    /** Mensaje de «sobra plata del préstamo» (procesarCobro): solo ofrece lo que existe según la propiedad. */
    static String mensajeSobrante(boolean destinoHabilitado, Long idCobro, double cobrado, double aplicado, double sobran) {
        return "El cobro " + idCobro + " registra $" + cobrado + " sobre préstamos, pero solo se pudieron aplicar $" + aplicado
                + ": sobran $" + sobran + " que el préstamo no puede absorber (ya está cancelado, o el valor excede la deuda). "
                + (destinoHabilitado
                    ? "Registre el excedente en el cobro como aporte sin devengo o como devolución, corrija el detalle y vuelva a procesarlo."
                    : "Corrija el valor de la línea del préstamo y vuelva a procesarlo.");
    }

    /**
     * Orden de pago (Tesorería) de cada devolución, después del definitivo y en la misma transacción. Nace POR_APROBAR (sin cuenta
     * bancaria de origen): Tesorería la asigna al aprobar. {@code idOrigen} = DCBCCDGO. El producto ya se resolvió antes del asiento.
     */
    private void registrarOrdenesDeDevolucion(CobroCredito cobro, List<DetalleCobroCredito> lineas, Long idProductoPago,
            String usuario) throws Throwable {
        if (lineas == null || lineas.isEmpty()) {
            return;
        }
        Long idEmpresa = derivarEmpresaCobro(cobro);
        Long idUsuario = usuarioValidacionService.idPorNombre(usuario);
        Entidad entidad = cobro.getEntidad();
        for (DetalleCobroCredito linea : lineas) {
            double valor = redondear(nvl(linea.getValor()));
            String concepto = "Devolución del excedente del cobro " + cobro.getCodigo();
            com.saa.ejb.cxp.service.dto.BeneficiarioOcasional beneficiario = new com.saa.ejb.cxp.service.dto.BeneficiarioOcasional();
            beneficiario.setNombre(entidad.getRazonSocial());
            beneficiario.setIdentificacion(entidad.getNumeroIdentificacion());
            com.saa.ejb.cxp.service.dto.LineaContablePago lineaPago = new com.saa.ejb.cxp.service.dto.LineaContablePago();
            lineaPago.setIdProductoPago(idProductoPago);
            lineaPago.setValor(valor);
            lineaPago.setConcepto(concepto);
            List<com.saa.ejb.cxp.service.dto.LineaContablePago> desglose = new ArrayList<>();
            desglose.add(lineaPago);
            Map<String, Object> respuesta = pagoProgramadoService.registrarPagoDeOrigenExterno(
                    com.saa.rubros.OrigenPagoExterno.CRD_DEVOLUCION_COBRO, linea.getCodigo(), idEmpresa, null, valor, null,
                    beneficiario, desglose, concepto, idUsuario, false, null);
            Object idPago = respuesta != null ? respuesta.get("pago") : null;
            if (idPago == null) {
                throw new IncomeException("Cuentas por Pagar no devolvió el número de la orden de la devolución del cobro "
                        + cobro.getCodigo() + " (línea " + linea.getCodigo() + ").");
            }
            linea.setIdPagoProgramado(((Number) idPago).longValue());
            detalleCobroCreditoDaoService.save(linea, linea.getCodigo());
            System.out.println("CobroCreditoService.procesarCobro - cobro " + cobro.getCodigo() + ": devolución $" + valor
                    + " -> orden de pago " + idPago + " (estado " + (respuesta != null ? respuesta.get("estado") : null) + ")");
        }
    }

    /** Motivo por el que la orden de una devolución NO permite reversar el cobro (ya se pagó o está en un archivo del banco); {@code null} si sí. */
    static String motivoOrdenDevolucionNoReversable(Long idCobro, Long idOrden, int estadoOrden) {
        if (estadoOrden == com.saa.rubros.EstadoPagoProgramado.CONFIRMADO) {
            return "DEVOLUCION_YA_PAGADA: La devolución del cobro " + idCobro + " ya se pagó (orden " + idOrden + "). Primero se reversa el pago en Tesorería.";
        }
        if (estadoOrden == com.saa.rubros.EstadoPagoProgramado.EN_ARCHIVO) {
            return "DEVOLUCION_EN_ARCHIVO: La devolución del cobro " + idCobro + " está en un archivo enviado al banco (orden " + idOrden
                    + "). Primero se procesa la respuesta del banco o se saca la orden del archivo en Tesorería.";
        }
        return null;
    }

    /** {@code true} si la orden ya está en un estado terminal (anulada o rechazada): no hay nada que anular. */
    static boolean ordenCerrada(int estadoOrden) {
        return estadoOrden == com.saa.rubros.EstadoPagoProgramado.ANULADO || estadoOrden == com.saa.rubros.EstadoPagoProgramado.RECHAZADO;
    }

    /**
     * Valida (sin tocar nada) las órdenes de pago de las devoluciones del cobro y devuelve las que hay que anular. Lee el estado con
     * {@code find} (null si no existe), nunca con un {@code getSingleResult} que lance.
     */
    private List<Long> validarOrdenesDeDevolucion(List<DetalleCobroCredito> detalles, Long idCobro) throws Throwable {
        List<Long> aAnular = new ArrayList<>();
        for (DetalleCobroCredito linea : detalles) {
            if (!esDevolucion(linea) || linea.getIdPagoProgramado() == null) {
                continue;
            }
            com.saa.model.cxp.PagoProgramado orden = pagoProgramadoDaoService.find(new com.saa.model.cxp.PagoProgramado(),
                    linea.getIdPagoProgramado());
            if (orden == null) {
                continue;
            }
            int estado = orden.getEstado() != null ? orden.getEstado().intValue() : com.saa.rubros.EstadoPagoProgramado.POR_APROBAR;
            String motivo = motivoOrdenDevolucionNoReversable(idCobro, orden.getId(), estado);
            if (motivo != null) {
                throw new IncomeException(motivo);
            }
            if (!ordenCerrada(estado)) {
                aAnular.add(orden.getId());
            }
        }
        return aAnular;
    }

    private void anularOrdenesDeDevolucion(List<Long> ordenes, String usuario, String motivoLinea) throws Throwable {
        if (ordenes == null || ordenes.isEmpty()) {
            return;
        }
        Long idUsuario = usuarioValidacionService.idPorNombre(usuario);
        for (Long idOrden : ordenes) {
            pagoProgramadoService.anularPago(idOrden, motivoLinea, idUsuario);
            System.out.println("  ↩️ Orden de pago " + idOrden + " de la devolución anulada");
        }
    }

    @Override
    public List<Map<String, Object>> tiposAporteExcedente(Long idEntidad) throws Throwable {
        System.out.println("CobroCreditoService.tiposAporteExcedente - entidad: " + idEntidad);
        List<Map<String, Object>> resultado = new ArrayList<>();
        if (idEntidad == null || !CrdDestinoExcedente.habilitado()) {
            return resultado;
        }
        for (long idTipo : new long[] { TIPO_APORTE_CESANTIA, TIPO_APORTE_JUBILACION }) {
            if (!aporteDaoService.participeTieneTipoAporte(idEntidad, Long.valueOf(idTipo))) {
                continue;
            }
            TipoAporte tipo = tipoAporteDaoService.find(new TipoAporte(), Long.valueOf(idTipo));
            if (tipo == null) {
                continue;
            }
            Map<String, Object> fila = new LinkedHashMap<>();
            fila.put("idTipoAporte", Long.valueOf(idTipo));
            fila.put("nombre", tipo.getNombre());
            resultado.add(fila);
        }
        return resultado;
    }

    @Override
    public List<FilaBandejaAprobacion> bandejaAprobacion() throws Throwable {
        System.out.println("CobroCreditoService.bandejaAprobacion");
        List<FilaBandejaAprobacion> filas = new ArrayList<>();

        List<CobroCredito> cobros = cobroCreditoDaoService.selectByEstado(
                Long.valueOf(CrdEstadoCobro.REGISTRADO));
        for (CobroCredito cobro : cobros) {
            FilaBandejaAprobacion fila = new FilaBandejaAprobacion();
            fila.setTipo("COBRO_CREDITO");
            fila.setId(cobro.getCodigo());
            fila.setDescripcion(cobro.getEntidad() != null ? cobro.getEntidad().getRazonSocial() : null);
            fila.setValor(cobro.getValor());
            fila.setUsuarioRegistro(cobro.getUsuarioRegistro());
            fila.setFechaRegistro(cobro.getFechaRegistro());
            fila.setFecha(cobro.getFecha());
            fila.setFechaAfectacion(cobro.getFechaAfectacion());
            filas.add(fila);
        }

        // Cargas Petro pendientes del paso 1 (confirmación de recepción): estado CARGADO,
        // sin fechaAutorizacionContabilidad todavía. Ver CobroPetroContableServiceImpl.
        List<CargaArchivo> cargas = cargaArchivoDaoService.selectByEstado(
                Long.valueOf(CrdEstadoCargaArchivo.CARGADO));
        for (CargaArchivo carga : cargas) {
            FilaBandejaAprobacion fila = new FilaBandejaAprobacion();
            fila.setTipo("CARGA_PETRO");
            fila.setId(carga.getCodigo());
            fila.setDescripcion(carga.getFilial() != null ? carga.getFilial().getNombre() : null);
            fila.setValor(carga.getTotalDescontado());
            fila.setUsuarioRegistro(carga.getUsuarioCarga() != null
                    ? carga.getUsuarioCarga().getNombre() : null);
            fila.setFechaRegistro(carga.getFechaCarga());
            filas.add(fila);
        }

        filas.sort(Comparator.comparing(FilaBandejaAprobacion::getFechaRegistro,
                Comparator.nullsLast(Comparator.naturalOrder())));
        return filas;
    }

    // =====================================================================
    // PROCESO (paso 3): reconstruye la Solicitud y llama al motor existente. El motor de
    // pago NO SE TOCA — ver DDL-COBROS-APROBACION-CONTABILIDAD.sql.
    //
    // El asiento definitivo (CBCRASN2, ver generarAsientoDefinitivo más abajo) SÍ se genera
    // acá desde 2026-08-30 — docs/logica-negocio/crd/ESPECIFICACION-CBCRASN2.md. Las dos
    // trampas que bloquearon la primera versión de este comentario (abono a capital y capital
    // futuro de precancelación grabando en saldoOtros, no en capitalPagado; aportes de tipo
    // distinto a 9/11 quedando fuera) están resueltas: haberDesdeEvento lee saldoOtros si es
    // mayor a 0 y si no capitalPagado (una sola regla para las dos trampas), y las cuentas de
    // aporte se resuelven contra la plantilla 21 por aux1 (50/51/52), no por un if/else de
    // tipos — cualquier tipo sin cuenta falla fuerte en vez de quedar afuera en silencio.
    //
    // ⚠️ PENDIENTE, explícitamente diferido (§4 de la especificación, decisión de no meterlo
    // en esta entrega): el RE-BANDEO de un abono a capital — la redistribución del saldo
    // restante entre bandas tras el abono (nueva tabla de amortización) — es un asiento
    // APARTE del cobro, con diferencias netas por banda (mismo criterio que el cambio de
    // bandas mensual de CierreCarteraServiceImpl, no bruto contra bruto). CBCRASN2 hoy
    // contabiliza el COBRO del abono (baja las bandas por el monto abonado) pero NO genera
    // ese segundo asiento de re-bandeo. Sin él, las cuentas de banda de ese préstamo quedan
    // con la distribución VIEJA hasta el próximo cierre mensual de cartera, que sí recalcula
    // todas las bandas de toda la cartera — así que el descuadre es transitorio, no permanente,
    // pero existe entre un abono y el siguiente cierre.
    // =====================================================================

    private static final double TOLERANCIA_STALENESS_PRECANCELACION = 0.01;

    /**
     * Medio centavo — misma constante y mismo motivo que
     * {@code MotorPagoPrestamoServiceImpl#MEDIO_CENTAVO}: todo importe pasa por
     * {@code redondear()} a 2 decimales, así que un residuo real es 0,00 o >= 0,01 y nunca algo
     * intermedio; comparar contra medio centavo evita depender de la representación binaria del
     * double. La usa el invariante cobrado-vs-aplicado de {@link #procesarCobro}
     * (CORRECCION-H48-CENTAVO-CASCADA.md §2.2). No es la misma idea que
     * {@link #TOLERANCIA_CUADRE} (0,01: cuánto puede diferir un monto editado del guardado antes
     * de considerarse "el mismo"), así que no la reemplaza.
     */
    private static final double MEDIO_CENTAVO = 0.005;

    @Override
    public ResultadoProcesoCobro procesarCobro(Long idCobro, String usuario) throws Throwable {
        return procesarCobro(idCobro, usuario, false);
    }

    /**
     * C45 (DS-01) — rechaza el proceso si alguna línea con préstamo (sin tipo de aporte) ya
     * tiene, en ese préstamo, un evento vigente de la misma fecha del depósito y el mismo valor
     * que no está enlazado a ningún cobro. Solo mira eventos huérfanos: los eventos de otros
     * cobros (incluidos dos cobros legítimos del mismo valor) quedan enlazados en CRD.DCBC y no
     * cuentan. En la copia del 15-nov la regla encuentra 3 casos, los tres duplicados ya
     * documentados o por documentar (eventos 1, 42 y 1151).
     */
    /** Marcador fijo (lote 6) al inicio de cada constancia de omisión, para buscarlas por SQL (sql/390). */
    private static final String MARCA_OMISION_COBRO_DUPLICADO = "[OMISION-COBRO-DUPLICADO]";

    private void rechazarSiYaAplicadoSinCobro(CobroCredito cobro, List<DetalleCobroCredito> detalles,
            boolean omitir, String motivoOmision, String usuario) throws Throwable {
        if (cobro.getFecha() == null) {
            return;
        }
        String tipo = cobro.getTipoOperacion();
        boolean conPrestamo = CrdTipoOperacionCobro.PAGO_CUOTA.equals(tipo)
                || CrdTipoOperacionCobro.PAGO_MULTIPLE.equals(tipo)
                || CrdTipoOperacionCobro.ABONO_CAPITAL.equals(tipo)
                || CrdTipoOperacionCobro.PRECANCELACION.equals(tipo)
                || CrdTipoOperacionCobro.COBRO_MIXTO.equals(tipo);
        if (!conPrestamo) {
            return;
        }
        // Todas las coincidencias (una por línea con préstamo): sin omisión se rechaza por la primera, como siempre; con
        // omisión se registran todas.
        List<DetalleCobroCredito> lineasConCoincidencia = new ArrayList<>();
        List<Object[]> eventosCoincidentes = new ArrayList<>();
        for (DetalleCobroCredito linea : detalles) {
            if (linea.getPrestamo() == null || linea.getTipoAporte() != null || linea.getValor() == null
                    || linea.getValor() <= 0.0) {
                continue;
            }
            List<Object[]> sueltos = cobroCreditoDaoService.selectEventosSinCobroCoincidentes(
                    linea.getPrestamo().getCodigo(), cobro.getFecha(), linea.getValor());
            if (sueltos != null && !sueltos.isEmpty()) {
                lineasConCoincidencia.add(linea);
                eventosCoincidentes.add(sueltos.get(0));
                if (!omitir) {
                    break;
                }
            }
        }
        if (lineasConCoincidencia.isEmpty()) {
            return;
        }
        if (!omitir) {
            DetalleCobroCredito linea = lineasConCoincidencia.get(0);
            Object[] ev = eventosCoincidentes.get(0);
            throw new IncomeException("POSIBLE_COBRO_DUPLICADO: el préstamo " + linea.getPrestamo().getCodigo()
                    + " ya tiene el evento " + ev[0] + " (" + ev[1] + ") del " + cobro.getFecha() + " por "
                    + linea.getValor() + " que no pertenece a ningún cobro: procesar el cobro "
                    + cobro.getCodigo() + " aplicaría el mismo pago dos veces. Si es el mismo dinero,"
                    + " anule ese evento antes de procesar; si son dos pagos distintos, procese con la omisión"
                    + " explícita (omitirControlDuplicado = true) y su motivo.");
        }
        String motivo = motivoOmision != null ? motivoOmision.trim() : "";
        if (motivo.isEmpty()) {
            throw new IncomeException("OMISION_SIN_MOTIVO: para procesar el cobro " + cobro.getCodigo()
                    + " omitiendo el control de cobro duplicado hay que indicar el motivo de la omisión.");
        }
        // Constancia, sin tabla nueva: observación del cobro y huella de cada préstamo, con el marcador fijo al inicio.
        String observacionCobro = cobro.getObservacion() != null ? cobro.getObservacion() : "";
        for (int i = 0; i < lineasConCoincidencia.size(); i++) {
            DetalleCobroCredito linea = lineasConCoincidencia.get(i);
            Object[] ev = eventosCoincidentes.get(i);
            String texto = MARCA_OMISION_COBRO_DUPLICADO + " cobro " + cobro.getCodigo() + ", préstamo "
                    + linea.getPrestamo().getCodigo() + ", evento coincidente " + ev[0] + " (" + ev[1]
                    + "), omitido por " + usuario + ": " + motivo;
            observacionCobro = observacionCobro + (observacionCobro.isEmpty() ? "" : "\n") + texto;
            procesoPagoPrestamoService.registrarHuellaPrestamo(linea.getPrestamo(),
                    "OMISION CONTROL COBRO DUPLICADO", nvl(linea.getValor()), texto, LocalDateTime.now(), usuario);
            System.out.println("CobroCreditoService - " + texto);
        }
        cobro.setObservacion(truncarPorLaIzquierda(observacionCobro, 2000));
    }

    /**
     * L-9: resuelve una coincidencia de cobro duplicado con referencia exenta. Sin omision: rechaza con el mensaje. Con omision y motivo: deja constancia con el marcador
     * {@link #MARCA_OMISION_COBRO_DUPLICADO} en la observacion de la solicitud (que pasa a CBCROBSR al guardar el cobro, el mismo lugar de la omision c45-1 al procesar).
     * Con omision sin motivo: OMISION_SIN_MOTIVO.
     */
    private void resuelveDuplicado(SolicitudRegistroCobro solicitud, String mensajeRechazo, String descripcionCoincidencia) {
        switch (com.saa.ejb.crd.service.ReglaCobroDuplicado.decidir(true, solicitud.getOmitirControlDuplicado(), solicitud.getMotivoOmision())) {
            case RECHAZA:
                throw new IncomeException(mensajeRechazo);
            case OMITE_SIN_MOTIVO:
                throw new IncomeException("OMISION_SIN_MOTIVO: para registrar el cobro omitiendo el control de cobro duplicado hay que indicar el motivo de la omisión (motivoOmision).");
            default:
                String texto = com.saa.ejb.crd.service.ReglaCobroDuplicado.constancia(MARCA_OMISION_COBRO_DUPLICADO, descripcionCoincidencia, solicitud.getUsuario(), solicitud.getMotivoOmision());
                String actual = solicitud.getObservacion() != null ? solicitud.getObservacion() : "";
                solicitud.setObservacion(truncarPorLaIzquierda(actual + (actual.isEmpty() ? "" : "\n") + texto, 2000));
                System.out.println("CobroCreditoService - " + texto);
        }
    }

    /** Recorta por la izquierda hasta que el texto quepa en {@code maxBytes} UTF-8 (CBCROBSR es VARCHAR2(2000) en bytes). */
    private static String truncarPorLaIzquierda(String texto, int maxBytes) {
        String actual = texto;
        while (actual != null) {
            int exceso = actual.getBytes(java.nio.charset.StandardCharsets.UTF_8).length - maxBytes;
            if (exceso <= 0) {
                break;
            }
            // Cada carácter ocupa a lo sumo 4 bytes: quitar exceso/4 (mínimo 1) caracteres avanza siempre.
            actual = actual.substring(Math.max(1, exceso / 4));
        }
        return actual;
    }

    /** D-019 en CBCR: la misma regla del re-proceso Petro, compartida. */
    @EJB
    private com.saa.ejb.crd.service.ReaperturaVigenteAlCorteService reaperturaVigenteAlCorteService;

    /**
     * Modo re-proceso de un mes pasado (D-019 en el motor de cobros, aprobado por el líder el
     * 2026-10-28 — docs/logica-negocio/crd/API-REPROCESO-COBRO-FECHA-PASADA.md). Corre ANTES de
     * cualquier motor y de la corrección H42 de la mora, en la MISMA transacción que el proceso:
     * si el motor rechaza después, la reapertura también se revierte.
     *
     * <p>Se exige pedirlo explícitamente ({@code reproceso: true}) y que la fecha de pago y la de
     * afectación caigan en un mes anterior al mes en curso: un cobro tardío normal (sin la bandera)
     * no reabre préstamos cancelados. El corte es el último día del mes de la fecha de PAGO (el
     * estado del préstamo cuando entró el dinero).</p>
     *
     * @return las líneas de lo que se reabrió (vacía si nada cambió)
     */
    private List<String> prepararReprocesoFechaPasada(CobroCredito cobro, List<DetalleCobroCredito> detalles)
            throws Throwable {
        String tipoOperacion = cobro.getTipoOperacion();
        if (!CrdTipoOperacionCobro.PAGO_CUOTA.equals(tipoOperacion)
                && !CrdTipoOperacionCobro.PAGO_MULTIPLE.equals(tipoOperacion)
                && !CrdTipoOperacionCobro.ABONO_CAPITAL.equals(tipoOperacion)
                && !CrdTipoOperacionCobro.PRECANCELACION.equals(tipoOperacion)
                && !CrdTipoOperacionCobro.COBRO_MIXTO.equals(tipoOperacion)) {
            throw new IncomeException("REPROCESO_NO_APLICA: el modo re-proceso solo aplica a cobros con"
                    + " préstamo (PAGO_CUOTA, PAGO_MULTIPLE, ABONO_CAPITAL, PRECANCELACION, COBRO_MIXTO);"
                    + " el cobro " + cobro.getCodigo() + " es " + tipoOperacion);
        }
        if (cobro.getFecha() == null || cobro.getFechaAfectacion() == null) {
            throw new IncomeException("REPROCESO_NO_APLICA: el cobro " + cobro.getCodigo()
                    + " no tiene fecha de pago o de afectación");
        }
        java.time.YearMonth mesEnCurso = java.time.YearMonth.now();
        if (!java.time.YearMonth.from(cobro.getFecha()).isBefore(mesEnCurso)
                || !java.time.YearMonth.from(cobro.getFechaAfectacion()).isBefore(mesEnCurso)) {
            throw new IncomeException("REPROCESO_NO_APLICA: el modo re-proceso es para cobros de un mes"
                    + " pasado; el cobro " + cobro.getCodigo() + " tiene fecha de pago " + cobro.getFecha()
                    + " y de afectación " + cobro.getFechaAfectacion() + " (mes en curso " + mesEnCurso
                    + "). Procéselo sin reproceso.");
        }
        // El período de la fecha de afectación tiene que seguir abierto (se validó al registrar;
        // se repite acá porque entre el registro y el proceso pudo cerrarse).
        Long idEmpresa = derivarEmpresaCobro(cobro);
        try {
            periodoService.verificaPeriodoAbierto(idEmpresa, cobro.getFechaAfectacion());
        } catch (IncomeException e) {
            throw new IncomeException("PERIODO_CERRADO: el período contable de la fecha de afectación "
                    + cobro.getFechaAfectacion() + " está cerrado — " + e.getMessage());
        }

        LocalDate fechaCorte = java.time.YearMonth.from(cobro.getFecha()).atEndOfMonth();
        String etiqueta = "REPROCESO CBCR " + cobro.getCodigo() + " (corte " + fechaCorte + ")";
        List<String> bitacora = new ArrayList<>();
        Set<Long> preparados = new LinkedHashSet<>();
        for (DetalleCobroCredito linea : detalles) {
            if (linea.getPrestamo() == null || linea.getTipoAporte() != null
                    || !preparados.add(linea.getPrestamo().getCodigo())) {
                continue;
            }
            Prestamo prestamo = buscarPrestamo(linea.getPrestamo().getCodigo());
            reaperturaVigenteAlCorteService.prepararPrestamoAlCorte(prestamo, fechaCorte, etiqueta, bitacora);
        }
        System.out.println("  [REPROCESO] Cobro " + cobro.getCodigo() + " - corte " + fechaCorte + " - "
                + preparados.size() + " préstamo(s) evaluados vigentes al corte, " + bitacora.size()
                + " cambio(s): " + bitacora);
        return bitacora;
    }

    @Override
    public ResultadoProcesoCobro procesarCobro(Long idCobro, String usuario, boolean reproceso) throws Throwable {
        return procesarCobro(idCobro, usuario, reproceso, false, null);
    }

    @Override
    public ResultadoProcesoCobro procesarCobro(Long idCobro, String usuario, boolean reproceso,
            boolean omitirControlDuplicado, String motivoOmision) throws Throwable {
        List<String> avisosRetroactivos = new ArrayList<>();
        System.out.println("CobroCreditoService.procesarCobro - cobro: " + idCobro
                + (reproceso ? " - MODO REPROCESO (D-019)" : "")
                + (omitirControlDuplicado ? " - OMITE CONTROL DE COBRO DUPLICADO" : ""));
        // U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);

        // C45 (DS-01): bloqueo de la fila del cobro ANTES de leer su estado. Sin él, dos
        // llamadas casi simultáneas leían las dos APROBADO y lo aplicaban dos veces (producción,
        // 10-nov-2026: cobro 244, eventos 1151 y 1152; la 1.ª quedó huérfana con sus pagos, MVIC
        // y asientos). Con el bloqueo, la 2.ª responde COBRO_EN_PROCESO o, si llega después del
        // commit de la 1.ª, ve PROCESADO y la regla de abajo la rechaza.
        if (idCobro == null) {
            throw new IncomeException("idCobro es obligatorio");
        }
        cobroCreditoDaoService.bloquearParaProcesar(idCobro);

        // Comprobación de estado DENTRO de la misma transacción que el cambio — mismo
        // razonamiento que aprobarCobro/rechazarCobro.
        CobroCredito cobro = buscarCobro(idCobro);
        if (cobro.getEstado() == null || cobro.getEstado() != CrdEstadoCobro.APROBADO) {
            throw new IncomeException("El cobro " + idCobro + " está en estado "
                    + textoEstado(cobro.getEstado()) + "; solo se puede procesar un cobro en"
                    + " estado APROBADO");
        }
        if (cobro.getAsientoTransitorio() != null) {
            Asiento transitorio = asientoService.selectById(cobro.getAsientoTransitorio().getCodigo());
            String sinEfecto = transitorio != null ? estadoSinEfecto(transitorio) : null;
            if (sinEfecto != null) {
                throw new com.saa.ejb.cxp.service.ConflictoNegocioException("el asiento transitorio "
                        + transitorio.getCodigo() + " está " + sinEfecto + "; anule el cobro " + idCobro);
            }
        }
        // C17: validación temprana, antes de la primera escritura: el mes de la fecha de afectación
        // tiene que estar abierto para cartera y para contabilidad.
        estadoCierreService.validarMovimientoCartera(derivarEmpresaCobro(cobro), cobro.getFechaAfectacion(),
                "el procesamiento del cobro " + idCobro);

        // Idempotente por (origen, idOrigen) — PLAN-AUDITORIA-BANDAS.md §9, mismo criterio que
        // Petro (§5.1 punto 2). UNA sola vez acá arriba: este método puede llamar a
        // registrarDistribucionBandaEvento() más de una vez más abajo (PAGO_MULTIPLE, COBRO_MIXTO
        // con varias líneas de préstamo), y cada una de esas llamadas NO borra por su cuenta —
        // ver el javadoc de DistribucionBandaService#registrarDistribucionPorPagos.
        distribucionBandaService.eliminarDistribucion(DsbnOrigen.COBRO_INDIVIDUAL, idCobro);

        List<DetalleCobroCredito> lineasDelCobro = detalleCobroCreditoDaoService.selectByCobro(idCobro);
        if (lineasDelCobro == null || lineasDelCobro.isEmpty()) {
            throw new IncomeException("El cobro " + idCobro + " no tiene líneas de detalle");
        }
        // Destino elegible del excedente: la línea de devolución NO pasa por el motor ni por la clasificación del cobro. Todo lo que
        // sigue (tipo de operación, motor, rechazos, reparto, definitivo) trabaja con `detalles`, que ya no la trae.
        List<DetalleCobroCredito> detalles = sinDevolucion(lineasDelCobro);
        List<DetalleCobroCredito> lineasDevolucion = soloDevolucion(lineasDelCobro);
        if (detalles.isEmpty()) {
            throw new IncomeException("COBRO_SOLO_DEVOLUCION: El cobro " + idCobro + " no tiene líneas aparte de la devolución: un cobro no puede ser solo devolución");
        }
        double devolucionTotal = redondear(sumaValores(lineasDevolucion));
        DetallePlantilla lineaDevolucionPlantilla = null;
        Long idProductoDevolucion = null;
        if (!lineasDevolucion.isEmpty()) {
            // Todo lo que puede fallar de la devolución se resuelve ANTES de escribir nada (el producto de pago, la línea 61).
            if (!CrdDestinoExcedente.habilitado()) {
                throw new IncomeException("DESTINO_EXCEDENTE_NO_HABILITADO: el cobro " + idCobro + " tiene una línea de devolución y la propiedad "
                        + CrdDestinoExcedente.PROPIEDAD + " está apagada.");
            }
            if (!configuracionContabilidadService.contabilidadActiva()) {
                throw new IncomeException("DEVOLUCION_REQUIERE_CONTABILIDAD: el cobro " + idCobro + " tiene una línea de devolución y la contabilidad de CRD"
                        + " está desactivada; la devolución se asienta en el definitivo.");
            }
            Long idEmpresaDevolucion = derivarEmpresaCobro(cobro);
            Long idPlantillaDevolucion = contabilizacionIndividualCreditoService.resolverPlantillaAplicacion(idEmpresaDevolucion);
            lineaDevolucionPlantilla = detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantillaDevolucion,
                    CrdLineaAsiento.DEVOLUCION_DESCUENTO_PARTICIPE);
            if (lineaDevolucionPlantilla == null || lineaDevolucionPlantilla.getPlanCuenta() == null) {
                throw new IncomeException("LINEA_DEVOLUCION_NO_CONFIGURADA: La línea de devolución al partícipe (aux1=" + CrdLineaAsiento.DEVOLUCION_DESCUENTO_PARTICIPE
                        + ") de la plantilla de aplicación no existe o no tiene cuenta; no se puede procesar la devolución del cobro " + idCobro + ".");
            }
            idProductoDevolucion = productoPagoParametroService.resolver(
                    com.saa.rubros.CrdParametroContabilidad.PRODUCTO_PAGO_DEVOLUCION_DESCUENTO, lineaDevolucionPlantilla.getPlanCuenta(),
                    "devolución al partícipe del excedente del cobro", "PRODUCTO_PAGO_DEVOLUCION_NO_RESUELTO");
        }

        String tipoOperacion = cobro.getTipoOperacion();
        LocalDateTime fechaNegocio = cobro.getFecha() != null
                ? cobro.getFecha().atStartOfDay() : LocalDateTime.now();

        // C45 (DS-01): el mismo pago ya aplicado por otro camino. Si el préstamo de una línea
        // tiene un evento VIGENTE de la misma fecha y el mismo valor que NO pertenece a ningún
        // cobro (pago manual directo), procesar este cobro lo aplicaría por segunda vez
        // (producción, agosto 2026: evento 42 del préstamo 8085 frente al cobro 69). Se rechaza
        // antes de cualquier escritura; si de verdad son dos pagos, el evento suelto se anula o
        // se documenta antes de procesar.
        // Lote 6 (c45-1): con omisión explícita y motivo, se procesa igual y queda constancia.
        rechazarSiYaAplicadoSinCobro(cobro, detalles, omitirControlDuplicado, motivoOmision, usuario);

        // D-019 en CBCR (modo re-proceso, solo con la bandera): préstamos evaluados vigentes al
        // corte del mes del cobro ANTES de la mora H42 y de cualquier motor.
        List<String> reaperturaAlCorte = reproceso
                ? prepararReprocesoFechaPasada(cobro, detalles) : new ArrayList<>();

        // H42 (cobro tardío, FASE 1 — DISENO-COBRO-CON-FECHA-EFECTIVA.md §4quater): si la fecha
        // efectiva del pago es anterior a hoy, la mora que calculó la corrida nocturna hasta
        // ANOCHE queda por encima de la que correspondía a esa fecha. Se recalcula y persiste
        // ACÁ, para TODOS los préstamos del detalle, ANTES de llamar a cualquier motor de pago
        // (pagarCuota, pagarMultiplesCuotas, abonoCapitalPrestamoService.aplicar, precancelar) —
        // incluido antes de la simulación de staleness de la precancelación (~líneas más abajo):
        // esa simulación ya recalcula su propia mora a la fecha con la misma fórmula pura
        // (calcularMoraCuota, vía recalcularMoraALaFecha en calcularPrecancelacion), así que el
        // resultado de la simulación no cambia la haga antes o después de este bloque — pero
        // corre antes igual, para no depender de ese detalle de implementación. REGISTRO_APORTE
        // no tiene préstamo (fuera de alcance) y ACUERDO_CONDONACION tiene su propio staleness
        // check previo al motor (tampoco es H42: no hay "fecha efectiva" distinta de hoy ahí).
        double moraEliminadaTotal = 0.0;
        Long idAsientoCobroTardioTotal = null;
        // ÍTEM 5, tipo 8: acumula, por pago, la banda de CAPITAL que registrarDistribucionBandaEvento
        // ya resolvió al bandear — "la banda a la fecha de pago" que el tipo 8 reusa sin
        // recalcular (aprobado por el árbitro 2026-10-05).
        Map<Long, ResultadoClasificacionBanda> clasificacionBandaPorPago = new LinkedHashMap<>();
        if (cobro.getFecha() != null && cobro.getFecha().isBefore(LocalDate.now())) {
            Set<Long> prestamosDelCobro = new LinkedHashSet<>();
            if (CrdTipoOperacionCobro.COBRO_MIXTO.equals(tipoOperacion)) {
                for (DetalleCobroCredito linea : detalles) {
                    if (linea.getTipoAporte() == null && linea.getPrestamo() != null) {
                        prestamosDelCobro.add(linea.getPrestamo().getCodigo());
                    }
                }
            } else if (CrdTipoOperacionCobro.PAGO_CUOTA.equals(tipoOperacion)
                    || CrdTipoOperacionCobro.PAGO_MULTIPLE.equals(tipoOperacion)
                    || CrdTipoOperacionCobro.ABONO_CAPITAL.equals(tipoOperacion)
                    || CrdTipoOperacionCobro.PRECANCELACION.equals(tipoOperacion)) {
                for (DetalleCobroCredito linea : detalles) {
                    if (linea.getPrestamo() != null) {
                        prestamosDelCobro.add(linea.getPrestamo().getCodigo());
                    }
                }
            }
            for (Long idPrestamoCobro : prestamosDelCobro) {
                List<Object[]> detalleMora = procesoMoraPrestamoService.recalcularMoraALaFechaDePagoDetalle(
                        idPrestamoCobro, cobro.getFecha());
                double moraEliminada = 0.0;
                for (Object[] fila : detalleMora) {
                    moraEliminada += redondear((Double) fila[1] - (Double) fila[2]);
                }
                moraEliminada = redondear(moraEliminada);
                moraEliminadaTotal += moraEliminada;
                System.out.println("  [H42] Cobro " + idCobro + " - préstamo " + idPrestamoCobro
                        + " - fecha de pago " + cobro.getFecha() + " (anterior a hoy) - mora eliminada: $"
                        + moraEliminada);

                // ÍTEM 5, §6.2/§7bis: el exceso de mora PROVISIONADA por un cierre anterior,
                // ahora que se sabe la mora real a la fecha efectiva de pago, se reversa con su
                // propio asiento — separado del asiento normal del cobro, con la misma fecha
                // de afectación.
                if (configuracionContabilidadService.contabilidadActiva()) {
                    ResultadoReversoProvision reversoTardio = provisionInteresService
                        .reversarExcesoProvisionPorCobroTardio(idPrestamoCobro, detalleMora,
                            derivarEmpresaCobro(cobro), cobro.getFechaAfectacion(), "CBCR_TARDIO", idCobro,
                            usuario);
                    if (reversoTardio.getIdAsiento() != null) {
                        idAsientoCobroTardioTotal = reversoTardio.getIdAsiento();
                    }
                    ResultadoReversoProvision reversoDevengoTardio = provisionInteresService
                        .reversarExcesoDevengoPorCobroTardio(idPrestamoCobro, detalleMora,
                            derivarEmpresaCobro(cobro), cobro.getFechaAfectacion(), "CBCR_TARDIO", idCobro,
                            usuario);
                    if (reversoDevengoTardio.getIdAsiento() != null) {
                        idAsientoCobroTardioTotal = reversoDevengoTardio.getIdAsiento();
                    }
                }
            }
            moraEliminadaTotal = redondear(moraEliminadaTotal);
        }

        if (CrdTipoOperacionCobro.PRECANCELACION.equals(tipoOperacion)) {
            DetalleCobroCredito linea = detalles.get(0);

            // Precancelación mixta (2026-08-30): el desglose de aportes CONSUMIDOS, si lo hay
            // — linea.getValor() es SOLO la parte de depósito, nunca el total.
            List<DetalleAportePrecancelacion> desgloseAportesGuardado =
                    detalleAportePrecancelacionDaoService.selectByDetalleCobro(linea.getCodigo());
            double totalAportesGuardado = 0.0;
            List<DesgloseAporte> aportesParaPrecancelar = new ArrayList<>();
            for (DetalleAportePrecancelacion lineaAporte : desgloseAportesGuardado) {
                totalAportesGuardado += nvl(lineaAporte.getValor());
                DesgloseAporte renglon = new DesgloseAporte();
                renglon.setIdTipoAporte(lineaAporte.getTipoAporte().getCodigo());
                renglon.setValor(lineaAporte.getValor());
                aportesParaPrecancelar.add(renglon);
            }
            totalAportesGuardado = redondear(totalAportesGuardado);

            // Pre-chequeos de SOLO LECTURA, ANTES de llamar al motor: si se llamara a
            // precancelar() directo y este (o consumirAportes dentro de él) lanzara, el
            // contenedor marca la transacción rollback-only apenas se lanza la IncomeException
            // (@ApplicationException(rollback=true)) — atraparla acá NO alcanza para salvar la
            // transacción (mismo defecto que documenta el comentario de
            // ConfiguracionContabilidadServiceImpl.contabilidadActiva). Por eso el rechazo
            // automático se decide ANTES de tocar nada mutable, nunca atrapando el fallo del
            // motor después. Dos cosas pueden haber cambiado desde el registro: el préstamo
            // (staleness de siempre) y el saldo de aportes (puede haberse gastado en el medio,
            // sobre todo si hubo parte de depósito y pasaron días hasta la aprobación).
            SimulacionPrecancelacion simulacion = procesoPagoPrestamoService.simularPrecancelacion(
                    linea.getPrestamo().getCodigo(), cobro.getFecha());
            double valorActual = simulacion.getValorTotalPrecancelacion() != null
                    ? simulacion.getValorTotalPrecancelacion() : 0.0;
            double porCobrarHerederos = redondear(nvl(linea.getValorPorCobrar()));
            double valorEnviado = com.saa.ejb.crd.service.ReglaPrecancelacionPorCobrar.valorEnviado(nvl(linea.getValor()), totalAportesGuardado, porCobrarHerederos);
            double diferencia = Math.abs(valorActual - valorEnviado);
            String motivoRechazo = null;
            if (diferencia > TOLERANCIA_STALENESS_PRECANCELACION) {
                motivoRechazo = "Rechazado automáticamente por el sistema: el depósito ($"
                        + linea.getValor() + ") más los aportes ($" + totalAportesGuardado
                        + (porCobrarHerederos > 0.0 ? ") más la cuenta por cobrar a los herederos ($" + porCobrarHerederos : "")
                        + ") suman $" + valorEnviado + ", que ya no coincide con el valor de"
                        + " precancelación recalculado al procesar ($" + valorActual
                        + "); el préstamo cambió entre el registro y el proceso. Verifique y"
                        + " vuelva a registrar.";
            } else if (!aportesParaPrecancelar.isEmpty()) {
                // Variante que NO lanza (2026-10-12): validarDesgloseAportes cruzando el proxy EJB
                // lanzaba una IncomeException @ApplicationException(rollback=true) que marcaba la
                // transacción rollback-only aunque se atrapara acá, y el RECHAZADO que se guarda
                // abajo se perdía al commit.
                String motivoAportes = procesoPagoPrestamoService.motivoDesgloseAportesInvalido(
                        aportesParaPrecancelar, cobro.getEntidad());
                if (motivoAportes != null) {
                    motivoRechazo = "Rechazado automáticamente por el sistema: el saldo de aportes"
                            + " cambió entre el registro y el proceso — " + motivoAportes;
                }
            }
            if (motivoRechazo != null) {
                cobro.setEstado(Long.valueOf(CrdEstadoCobro.RECHAZADO));
                cobro.setUsuarioRechazo(usuario); // U-2: quien procesa (antes «SISTEMA»)
                cobro.setFechaRechazo(LocalDateTime.now());
                cobro.setMotivoRechazo(motivoRechazo);
                cobroCreditoDaoService.save(cobro, cobro.getCodigo());

                ResultadoProcesoCobro resultado = new ResultadoProcesoCobro();
                resultado.setIdCobro(idCobro);
                resultado.setEstado(cobro.getEstado());
                resultado.setProcesado(false);
                resultado.setMensaje(motivoRechazo);
                // El recálculo H42 de arriba ya corrió y commiteó (corrige la mora persistida a
                // la fecha de pago con independencia de que ESTE cobro se rechace o no); se
                // informa igual para que quien lea el resultado sepa que el préstamo quedó con
                // la mora corregida aunque el cobro no se haya podido procesar.
                resultado.setMoraEliminada(moraEliminadaTotal);
                // Re-proceso: la reapertura D-019 ya quedó (igual que la mora H42); se informa.
                resultado.setReproceso(reproceso);
                resultado.setReaperturaAlCorte(reaperturaAlCorte);
                return resultado;
            }

            SolicitudPrecancelacion solicitud = new SolicitudPrecancelacion();
            solicitud.setIdPrestamo(linea.getPrestamo().getCodigo());
            solicitud.setValorEfectivo(linea.getValor());
            solicitud.setAportes(aportesParaPrecancelar.isEmpty() ? null : aportesParaPrecancelar);
            solicitud.setValorPorCobrarHerederos(porCobrarHerederos > 0.0 ? porCobrarHerederos : null);
            solicitud.setUsuario(usuario);
            solicitud.setObservacion(observacionLinea(cobro, linea));
            solicitud.setFecha(cobro.getFecha());
            solicitud.setRutaDocumentoRespaldo(cobro.getRutaRespaldo());
            // idEmpresa lo pone CBCR con la empresa derivada de la cuenta bancaria del cobro,
            // NUNCA la que vino del cliente (contrato API-EMPRESA-CONTABLE-CRD.md §2).
            solicitud.setIdEmpresa(derivarEmpresaCobro(cobro));
            // idCobroCredito: discriminador de origen (2026-08-31, circuito de cobros con
            // aportes) — nunca lo manda el cliente. Con esto seteado, contabilizarPrecancelacion
            // sabe que ESTE método ya genera el asiento (CBCRASN2) y no debe generar el suyo.
            solicitud.setIdCobroCredito(idCobro);
            // Defecto corregido 2026-10-05: sin esto, precancelar() caía al default
            // fechaAfectacion = fecha (la de pago, antigua en un cobro tardío) y
            // validarFechaAfectacionPrecancelacion reventaba con PERIODO_CERRADO sobre un
            // período ya cerrado — justo el caso que este frente existe para resolver.
            solicitud.setFechaAfectacion(cobro.getFechaAfectacion());
            // C35: en reproceso, el DTPRSLOT sin respaldo del préstamo se normaliza en vez de rechazar.
            solicitud.setReproceso(reproceso);
            // precancelar() no se toca: ya sabía sumar valorEfectivo + aportes y consumirlos
            // con consumirAportes desde antes de este cambio.
            ResultadoPrecancelacion resultado = procesoPagoPrestamoService.precancelar(solicitud);
            enlazarEvento(linea, resultado.getIdEvento());
            clasificacionBandaPorPago.putAll(registrarDistribucionBandaEvento(idCobro, derivarEmpresaCobro(cobro),
                resultado.getIdEvento(), usuario));

        } else if (CrdTipoOperacionCobro.PAGO_CUOTA.equals(tipoOperacion)) {
            DetalleCobroCredito linea = detalles.get(0);
            ResultadoAplicacionPago resultado = procesoPagoPrestamoService.pagarCuota(
                    aSolicitudPagoCuota(cobro, linea, usuario));
            anotarAvisoRetroactivo(avisosRetroactivos, resultado);
            enlazarEvento(linea, resultado.getIdEvento());
            clasificacionBandaPorPago.putAll(registrarDistribucionBandaEvento(idCobro, derivarEmpresaCobro(cobro),
                resultado.getIdEvento(), usuario));

        } else if (CrdTipoOperacionCobro.PAGO_MULTIPLE.equals(tipoOperacion)) {
            SolicitudPagoMultiple solicitud = new SolicitudPagoMultiple();
            List<SolicitudPagoCuota> pagos = new ArrayList<>();
            for (DetalleCobroCredito linea : detalles) {
                pagos.add(aSolicitudPagoCuota(cobro, linea, usuario));
            }
            solicitud.setPagos(pagos);
            // idEmpresa lo pone CBCR con la empresa derivada de la cuenta bancaria del cobro,
            // NUNCA la que vino del cliente (contrato API-EMPRESA-CONTABLE-CRD.md §2).
            solicitud.setIdEmpresa(derivarEmpresaCobro(cobro));
            ResultadoPagoMultiple resultado = procesoPagoPrestamoService.pagarMultiplesCuotas(solicitud);
            // Mismo orden que 'detalles': ResultadoPagoMultiple.resultados respeta el orden de
            // 'pagos', que se armó en el mismo orden que 'detalles'.
            List<ResultadoAplicacionPago> resultados = resultado.getResultados();
            for (int i = 0; i < detalles.size(); i++) {
                anotarAvisoRetroactivo(avisosRetroactivos, resultados.get(i));
                enlazarEvento(detalles.get(i), resultados.get(i).getIdEvento());
                clasificacionBandaPorPago.putAll(registrarDistribucionBandaEvento(idCobro,
                    derivarEmpresaCobro(cobro), resultados.get(i).getIdEvento(), usuario));
            }

        } else if (CrdTipoOperacionCobro.ABONO_CAPITAL.equals(tipoOperacion)) {
            DetalleCobroCredito linea = detalles.get(0);

            // Abono mixto (2026-10-12, AA1/AA4/AA8): linea.getValor() es SOLO el depósito; los
            // aportes consumidos viven en CRD.DAPR y el abono total es depósito + Σ aportes.
            List<DetalleAportePrecancelacion> desgloseAbonoGuardado =
                    detalleAportePrecancelacionDaoService.selectByDetalleCobro(linea.getCodigo());
            double totalAportesAbono = 0.0;
            List<DesgloseAporte> aportesParaAbono = new ArrayList<>();
            for (DetalleAportePrecancelacion lineaAporte : desgloseAbonoGuardado) {
                totalAportesAbono += nvl(lineaAporte.getValor());
                DesgloseAporte renglon = new DesgloseAporte();
                renglon.setIdTipoAporte(lineaAporte.getTipoAporte().getCodigo());
                renglon.setValor(lineaAporte.getValor());
                aportesParaAbono.add(renglon);
            }
            totalAportesAbono = redondear(totalAportesAbono);
            double valorTotalAbono = redondear(nvl(linea.getValor()) + totalAportesAbono);
            // C16b: DCBCMDLD 0 / -N = abono sin regenerar tabla (en la cuota vigente / en la N).
            boolean abonoSinRegenerar = AbonoCapitalPrestamoService.esModalidadCobroSinRegenerar(linea.getModalidad());
            Integer numeroCuotaAbono = AbonoCapitalPrestamoService.numeroCuotaDeModalidadCobro(linea.getModalidad());

            // Pre-chequeo de SOLO LECTURA (AA8), solo si hay aportes: el saldo de aportes NO se
            // reserva al registrar, y la simulación se repite con el TOTAL. Si algo falló, el
            // cobro pasa a RECHAZADO por SISTEMA (mismo comportamiento que la precancelación
            // mixta). Se usan las variantes que NO lanzan (motivo*): una IncomeException cruzando
            // el proxy EJB marcaría la transacción rollback-only y el RECHAZADO no se guardaría.
            if (!aportesParaAbono.isEmpty()) {
                String motivoRechazo = procesoPagoPrestamoService.motivoDesgloseAportesInvalido(
                        aportesParaAbono, cobro.getEntidad());
                if (motivoRechazo != null) {
                    motivoRechazo = "Rechazado automáticamente por el sistema: el saldo de aportes"
                            + " cambió entre el registro y el proceso — " + motivoRechazo;
                } else {
                    String motivoSimulacion = abonoSinRegenerar
                            ? abonoCapitalPrestamoService.motivoAbonoSinRegenerarInviable(
                                    linea.getPrestamo().getCodigo(), valorTotalAbono, numeroCuotaAbono)
                            // D-048: el pre-chequeo se hace a la fecha del abono (la misma con la que se
                            // aplica más abajo), no hoy, y con la regla de re-proceso si corresponde.
                            : abonoCapitalPrestamoService.motivoAbonoInviable(
                                    linea.getPrestamo().getCodigo(), valorTotalAbono,
                                    linea.getModalidad() != null ? linea.getModalidad().intValue() : 0,
                                    cobro.getFecha(), reproceso);
                    if (motivoSimulacion != null) {
                        motivoRechazo = "Rechazado automáticamente por el sistema: el abono total ($"
                                + valorTotalAbono + " = depósito $" + linea.getValor() + " + aportes $"
                                + totalAportesAbono + ") ya no se puede aplicar al préstamo — "
                                + motivoSimulacion;
                    }
                }
                if (motivoRechazo != null) {
                    cobro.setEstado(Long.valueOf(CrdEstadoCobro.RECHAZADO));
                    cobro.setUsuarioRechazo(usuario); // U-2: quien procesa (antes «SISTEMA»)
                    cobro.setFechaRechazo(LocalDateTime.now());
                    cobro.setMotivoRechazo(motivoRechazo);
                    cobroCreditoDaoService.save(cobro, cobro.getCodigo());

                    ResultadoProcesoCobro resultadoRechazo = new ResultadoProcesoCobro();
                    resultadoRechazo.setIdCobro(idCobro);
                    resultadoRechazo.setEstado(cobro.getEstado());
                    resultadoRechazo.setProcesado(false);
                    resultadoRechazo.setMensaje(motivoRechazo);
                    resultadoRechazo.setMoraEliminada(moraEliminadaTotal);
                    resultadoRechazo.setReproceso(reproceso);
                    resultadoRechazo.setReaperturaAlCorte(reaperturaAlCorte);
                    return resultadoRechazo;
                }
            }

            SolicitudAbonoCapital solicitud = new SolicitudAbonoCapital();
            solicitud.setIdPrestamo(linea.getPrestamo().getCodigo());
            // Con aportes, el abono se aplica por el TOTAL; sin aportes valorTotalAbono == linea.getValor().
            solicitud.setValor(valorTotalAbono);
            solicitud.setAportes(aportesParaAbono.isEmpty() ? null : aportesParaAbono);
            // Discriminador de origen: con cobro, el cruce de aportes lo genera CBCRASN2 y el
            // hook contable del abono solo hace el re-bandeo (nunca lo manda el cliente).
            solicitud.setIdCobroCredito(idCobro);
            if (abonoSinRegenerar) {
                solicitud.setRegenerarTabla(Boolean.FALSE);
                solicitud.setNumeroCuota(numeroCuotaAbono);
                solicitud.setModalidad(null);
            } else {
                solicitud.setModalidad(linea.getModalidad() != null ? linea.getModalidad().intValue() : null);
            }
            solicitud.setUsuario(usuario);
            solicitud.setObservacion(observacionLinea(cobro, linea));
            solicitud.setFecha(cobro.getFecha());
            solicitud.setRutaDocumentoRespaldo(cobro.getRutaRespaldo());
            // idEmpresa lo pone CBCR con la empresa derivada de la cuenta bancaria del cobro,
            // NUNCA la que vino del cliente (contrato API-EMPRESA-CONTABLE-CRD.md §2).
            solicitud.setIdEmpresa(derivarEmpresaCobro(cobro));
            // D-048: fecha de afectación del cobro (C17 valida ese mes, igual que la precancelación
            // desde 2026-10-05) y modo re-proceso: "al día" a la fecha del abono, no hoy.
            solicitud.setFechaAfectacion(cobro.getFechaAfectacion());
            solicitud.setReproceso(reproceso);
            ResultadoAbonoCapital resultado = abonoCapitalPrestamoService.aplicar(solicitud);
            enlazarEvento(linea, resultado.getIdEvento());
            clasificacionBandaPorPago.putAll(registrarDistribucionBandaEvento(idCobro, derivarEmpresaCobro(cobro),
                resultado.getIdEvento(), usuario));

        } else if (CrdTipoOperacionCobro.REGISTRO_APORTE.equals(tipoOperacion)) {
            // Varias líneas desde 2026-08-31 (un partícipe puede aportar cesantía Y
            // jubilación en el mismo cobro) — UNA llamada a registrarAporte POR LÍNEA. Antes
            // solo tomaba detalles.get(0): con una sola línea no se notaba, pero con dos o
            // más, la segunda se ignoraba en silencio y esa plata quedaba sin aplicar sin
            // ningún error — el mismo defecto que se cerró en otros lugares hoy.
            for (DetalleCobroCredito linea : detalles) {
                SolicitudRegistroAporte solicitud = new SolicitudRegistroAporte();
                solicitud.setIdEntidad(cobro.getEntidad().getCodigo());
                solicitud.setIdTipoAporte(linea.getTipoAporte().getCodigo());
                solicitud.setValor(linea.getValor());
                solicitud.setUsuario(usuario);
                solicitud.setObservacion(observacionLinea(cobro, linea));
                solicitud.setFechaTransaccion(cobro.getFecha());
                solicitud.setRutaDocumentoRespaldo(cobro.getRutaRespaldo());
                solicitud.setPeriodoDevengo(linea.getPeriodoDevengo());
                solicitud.setSinDevengo(linea.getSinDevengo() != null && linea.getSinDevengo().longValue() == 1L ? Boolean.TRUE : null);
                // idEmpresa lo pone CBCR con la empresa derivada de la cuenta bancaria del
                // cobro, NUNCA la que vino del cliente (contrato API-EMPRESA-CONTABLE-CRD.md §2).
                solicitud.setIdEmpresa(derivarEmpresaCobro(cobro));
                ResultadoRegistroAporte resultado = aporteService.registrarAporte(solicitud);
                if (resultado.getIdPagoAporte() != null) {
                    PagoAporte pagoAporte = pagoAporteDaoService.selectById(resultado.getIdPagoAporte(),
                            NombreEntidadesCredito.PAGO_APORTE);
                    linea.setPagoAporte(pagoAporte);
                    detalleCobroCreditoDaoService.save(linea, linea.getCodigo());
                }
            }

        } else if (CrdTipoOperacionCobro.ACUERDO_CONDONACION.equals(tipoOperacion)) {
            DetalleCobroCredito linea = detalles.get(0);
            Long idAcuerdo = linea.getAcuerdoCondonacion().getCodigo();

            // Staleness (§3 del plan, reubicado al proceso el 2026-08-30): mismo motivo que
            // precancelación — pre-chequeo de SOLO LECTURA antes de llamar al motor, para no
            // dejar la transacción marcada rollback-only si el acuerdo ya no coincide.
            String motivoStaleness = acuerdoCondonacionService.verificarVigencia(idAcuerdo);
            if (motivoStaleness != null) {
                cobro.setEstado(Long.valueOf(CrdEstadoCobro.RECHAZADO));
                cobro.setUsuarioRechazo(usuario); // U-2: quien procesa (antes «SISTEMA»)
                cobro.setFechaRechazo(LocalDateTime.now());
                cobro.setMotivoRechazo(motivoStaleness);
                cobroCreditoDaoService.save(cobro, cobro.getCodigo());

                ResultadoProcesoCobro resultado = new ResultadoProcesoCobro();
                resultado.setIdCobro(idCobro);
                resultado.setEstado(cobro.getEstado());
                resultado.setProcesado(false);
                resultado.setMensaje(motivoStaleness);
                return resultado;
            }

            ResultadoAplicacionAcuerdo resultado = acuerdoCondonacionService.aplicarAcuerdo(idAcuerdo, usuario,
                cobro.getFechaAfectacion());
            enlazarEvento(linea, resultado.getIdEvento());
            clasificacionBandaPorPago.putAll(registrarDistribucionBandaEvento(idCobro, derivarEmpresaCobro(cobro),
                resultado.getIdEvento(), usuario));

        } else if (CrdTipoOperacionCobro.COBRO_MIXTO.equals(tipoOperacion)) {
            // Un depósito = un cobro = una aprobación = un reverso (defecto de producción del
            // 2026-08-30): las líneas de préstamo y de aporte se aplican TODAS acá, en la
            // misma transacción que este método — si cualquiera falla, el contenedor revierte
            // TODO (ninguna línea queda aplicada a medias). Cada línea de préstamo se paga
            // individualmente (como PAGO_CUOTA) en vez de agruparlas en pagarMultiplesCuotas:
            // así cada línea guarda su propio EventoPrestamo sin depender del orden de un
            // resultado agregado.
            for (DetalleCobroCredito linea : detalles) {
                if (linea.getTipoAporte() != null) {
                    SolicitudRegistroAporte solicitud = new SolicitudRegistroAporte();
                    solicitud.setIdEntidad(cobro.getEntidad().getCodigo());
                    solicitud.setIdTipoAporte(linea.getTipoAporte().getCodigo());
                    solicitud.setValor(linea.getValor());
                    solicitud.setUsuario(usuario);
                    solicitud.setObservacion(observacionLinea(cobro, linea));
                    solicitud.setFechaTransaccion(cobro.getFecha());
                    solicitud.setRutaDocumentoRespaldo(cobro.getRutaRespaldo());
                    solicitud.setPeriodoDevengo(linea.getPeriodoDevengo());
                    solicitud.setSinDevengo(linea.getSinDevengo() != null && linea.getSinDevengo().longValue() == 1L ? Boolean.TRUE : null);
                    // idEmpresa lo pone CBCR con la empresa derivada de la cuenta bancaria del
                    // cobro, NUNCA la que vino del cliente (contrato
                    // API-EMPRESA-CONTABLE-CRD.md §2).
                    solicitud.setIdEmpresa(derivarEmpresaCobro(cobro));
                    ResultadoRegistroAporte resultadoAporte = aporteService.registrarAporte(solicitud);
                    if (resultadoAporte.getIdPagoAporte() != null) {
                        PagoAporte pagoAporte = pagoAporteDaoService.selectById(
                                resultadoAporte.getIdPagoAporte(), NombreEntidadesCredito.PAGO_APORTE);
                        linea.setPagoAporte(pagoAporte);
                        detalleCobroCreditoDaoService.save(linea, linea.getCodigo());
                    }
                } else {
                    ResultadoAplicacionPago resultadoPago = procesoPagoPrestamoService.pagarCuota(
                            aSolicitudPagoCuota(cobro, linea, usuario));
                    anotarAvisoRetroactivo(avisosRetroactivos, resultadoPago);
                    enlazarEvento(linea, resultadoPago.getIdEvento());
                    clasificacionBandaPorPago.putAll(registrarDistribucionBandaEvento(idCobro,
                        derivarEmpresaCobro(cobro), resultadoPago.getIdEvento(), usuario));
                }
            }

        } else {
            throw new IncomeException("Tipo de operación desconocido: " + tipoOperacion);
        }

        cobro.setUsuarioProceso(usuario);
        cobro.setFechaProceso(LocalDateTime.now());

        // Invariante que el asiento definitivo asume, hecho explícito (2026-09-07,
        // CORRECCION-H48-CENTAVO-CASCADA.md §2.2): el DEBE se arma desde CRD.DCBC y el HABER
        // desde los PGPR que la cascada grabó. Si el préstamo ya no tiene ninguna cuota con
        // saldo (o el valor del cobro excede la deuda), la cascada aplica MENOS de lo cobrado —
        // eso es plata sin destino, y hoy ese caso llegaba intacto hasta
        // AsientoContableServiceImpl como un descuadre D/H opaco. Se verifica ACÁ, antes de
        // generar nada, con un mensaje que el operador puede accionar. Solo las líneas CON
        // préstamo: las de aporte no pasan por la cascada del motor y meterlas daría falsos
        // positivos.
        //
        // ⛔ NO aplica a PRECANCELACION ni a ACUERDO_CONDONACION (2026-09-07, corregido tras el
        // cobro 68 en producción): en esos dos tipos, DCBC.valor de la línea con préstamo es
        // SOLO la parte de depósito — los aportes consumidos viven en tablas aparte (CRD.DAPR
        // / CRD.DAAP), fuera del DCBC. Los PGPR que graba precancelar/aplicarAcuerdo llevan el
        // TOTAL (depósito + aportes), así que comparar acá daría una diferencia NEGATIVA del
        // tamaño exacto de lo cruzado con aportes — no es un descuadre real, es una diferencia
        // de qué mide cada lado. No se pierde cobertura real: precancelar y aplicarAcuerdo
        // calculan montos exactos y NO usan la cascada del motor, que es lo único que este
        // invariante existe para atrapar.
        if (!CrdTipoOperacionCobro.PRECANCELACION.equals(tipoOperacion)
                && !CrdTipoOperacionCobro.ACUERDO_CONDONACION.equals(tipoOperacion)) {
            List<DetalleCobroCredito> detallesPrestamoVerificar = detalleCobroCreditoDaoService.selectByCobro(idCobro);
            double cobradoPrestamos = 0.0;
            double aplicadoPrestamos = 0.0;
            for (DetalleCobroCredito lineaVerificar : detallesPrestamoVerificar) {
                if (lineaVerificar.getPrestamo() == null) {
                    continue;
                }
                cobradoPrestamos += nvl(lineaVerificar.getValor());
                // ABONO_CAPITAL mixto (2026-10-12): el PGPR del abono lleva depósito + aportes,
                // y DCBC.valor es solo el depósito; los aportes viven en CRD.DAPR.
                if (CrdTipoOperacionCobro.ABONO_CAPITAL.equals(tipoOperacion)) {
                    cobradoPrestamos += totalAportesDeLinea(lineaVerificar);
                }
                if (lineaVerificar.getEventoPrestamo() != null) {
                    for (PagoPrestamo pagoVerificar
                            : pagoPrestamoDaoService.selectByEvento(lineaVerificar.getEventoPrestamo().getCodigo())) {
                        if (pagoVerificar.getAnulado() != null && pagoVerificar.getAnulado() == 1L) {
                            continue;
                        }
                        aplicadoPrestamos += nvl(pagoVerificar.getValor());
                    }
                }
            }
            cobradoPrestamos = redondear(cobradoPrestamos);
            aplicadoPrestamos = redondear(aplicadoPrestamos);
            double diferenciaPrestamos = redondear(cobradoPrestamos - aplicadoPrestamos);
            if (Math.abs(diferenciaPrestamos) > MEDIO_CENTAVO) {
                if (diferenciaPrestamos > 0) {
                    // Sobra plata del depósito: el préstamo no pudo absorber todo lo cobrado.
                    throw new IncomeException(mensajeSobrante(CrdDestinoExcedente.habilitado(), idCobro, cobradoPrestamos,
                            aplicadoPrestamos, diferenciaPrestamos));
                }
                // Dirección inversa: se aplicó más de lo que el DCBC dice cobrado. No debería
                // pasar con la exclusión de arriba, pero si pasa el mensaje tiene que decir
                // algo accionable, nunca "sobran $-N".
                throw new IncomeException("El cobro " + idCobro + " aplicó $" + aplicadoPrestamos
                        + " sobre préstamos pero solo registra $" + cobradoPrestamos + " cobrado: hay $"
                        + Math.abs(diferenciaPrestamos) + " aplicados de más. Revise el detalle del"
                        + " cobro antes de procesarlo.");
            }
        }

        double provisionReversadaTotal = 0.0;
        Long idAsientoReversoProvisionTotal = null;

        // Tres asientos por cobro (2026-08-31, decisión del usuario): 1=transitorio (ya
        // generado al registrar), 2=REPARTO (CBCRASRP, nuevo), 3=definitivo (CBCRASN2, sin
        // cambios). Los dos de acá abajo, detrás del mismo gate y con el mismo criterio que
        // registrarCobro con el transitorio: apagado, se procesa igual y se informa, no es un
        // error. Se generan DESPUÉS de todo lo de arriba porque necesitan los EventoPrestamo/
        // PagoAporte que ese bloque acaba de crear.
        if (configuracionContabilidadService.contabilidadActiva()) {
            List<DetalleCobroCredito> detallesActualizados = sinDevolucion(detalleCobroCreditoDaoService.selectByCobro(idCobro));
            // Capital futuro (2026-09-05): calculado UNA sola vez acá y compartido entre los
            // asientos 2 y 3, para que las dos restas contra la cuenta de apertura salgan del
            // mismo número. Ver el javadoc de calcularCapitalFuturoDelCobro.
            CapitalFuturoCobro futuroCobro = calcularCapitalFuturoDelCobro(cobro, detallesActualizados);
            double capitalFuturo = futuroCobro.efectivo;
            Asiento asientoReparto = generarAsientoReparto(cobro, detallesActualizados, capitalFuturo, devolucionTotal);
            cobro.setAsientoReparto(asientoReparto);
            Asiento asientoDefinitivo = generarAsientoDefinitivo(cobro, detallesActualizados, capitalFuturo,
                    futuroCobro.tramoAbiertoPagadoConAportes, devolucionTotal, lineaDevolucionPlantilla);
            cobro.setAsientoDefinitivo(asientoDefinitivo);
            // Destino elegible del excedente: la orden de pago de cada devolución, en la misma transacción, después del definitivo.
            registrarOrdenesDeDevolucion(cobro, lineasDevolucion, idProductoDevolucion, usuario);

            // ÍTEM 4, diseño §5: reverso de la provisión de intereses por lo efectivamente
            // cobrado en ESTE cobro — todos los pagos de todos los eventos que generaron los
            // detalles del cobro (préstamos distintos entre sí, posible en un PAGO_MULTIPLE).
            List<PagoPrestamo> pagosDelCobro = new ArrayList<>();
            for (DetalleCobroCredito detalle : detallesActualizados) {
                if (detalle.getEventoPrestamo() != null) {
                    pagosDelCobro.addAll(pagoPrestamoDaoService.selectByEvento(
                        detalle.getEventoPrestamo().getCodigo()));
                }
            }
            Long idEmpresaCobro = derivarEmpresaCobro(cobro);
            // Lote 17: el PGPR del acuerdo ya reversó su provisión cuota por cuota en aplicarAcuerdo (reversarCobradoEnCuotas);
            // reversarPorPagos lo contaría otra vez contra la cuota ancla del pago.
            List<PagoPrestamo> pagosParaReverso = new ArrayList<>();
            for (PagoPrestamo pago : pagosDelCobro) {
                if (!CrdTipoOperacionCobro.ACUERDO_CONDONACION.equals(pago.getTipo())) {
                    pagosParaReverso.add(pago);
                }
            }
            ResultadoReversoProvision reverso = provisionInteresService.reversarPorPagos(pagosParaReverso,
                idEmpresaCobro, cobro.getFechaAfectacion(), "CBCR", cobro.getCodigo(), usuario);
            provisionReversadaTotal = reverso.getTotalReversado();
            idAsientoReversoProvisionTotal = reverso.getIdAsiento();

            // ÍTEM 5, tipo 8 (gate corregido por el árbitro 2026-10-05): solo si existe una
            // corrida EJECUTADA antes de la fecha de afectación Y la fecha REAL de pago es
            // anterior al corte de esa corrida — ese es el caso en que el cierre clasificó por
            // banda un capital que, en la realidad, ya estaba pagado antes de ese corte.
            if (cobro.getFechaAfectacion() != null && cobro.getFecha() != null) {
                CorridaCierreCartera corridaAnterior = corridaCierreCarteraDaoService.selectUltimaEjecutadaAntesDe(
                    idEmpresaCobro, Long.valueOf(cobro.getFechaAfectacion().getYear()),
                    Long.valueOf(cobro.getFechaAfectacion().getMonthValue()));
                if (corridaAnterior != null && corridaAnterior.getFechaCorte() != null
                        && cobro.getFecha().isBefore(corridaAnterior.getFechaCorte())) {
                    List<ItemReclasificacionBanda> itemsReclasificacion = new ArrayList<>();
                    for (PagoPrestamo pago : pagosDelCobro) {
                        ResultadoClasificacionBanda bandaFechaPago = clasificacionBandaPorPago.get(pago.getCodigo());
                        if (bandaFechaPago == null || bandaFechaPago.getBanda() == null
                                || pago.getDetallePrestamo() == null
                                || pago.getDetallePrestamo().getFechaVencimiento() == null) {
                            continue;
                        }
                        DetallePrestamo cuota = pago.getDetallePrestamo();
                        Prestamo prestamoCuota = cuota.getPrestamo();
                        if (prestamoCuota == null || prestamoCuota.getProducto() == null) {
                            continue;
                        }
                        long[] tipoYDias = contabilizacionIndividualCreditoService.tipoCarteraYDias(
                            cuota.getFechaVencimiento().toLocalDate(), corridaAnterior.getFechaCorte());
                        ResultadoClasificacionBanda bandaUltimoCierre = clasificadorBandaService.clasificar(
                            prestamoCuota.getProducto().getCodigo(), idEmpresaCobro, tipoYDias[0], tipoYDias[1],
                            corridaAnterior.getFechaProceso());

                        double capital = redondear(nvl(pago.getCapitalPagado())
                            + (esTipoPagoConAbonoCapital(pago.getTipo()) ? nvl(pago.getSaldoOtros()) : 0.0));

                        ItemReclasificacionBanda item = new ItemReclasificacionBanda();
                        item.setIdCuota(cuota.getCodigo());
                        item.setIdPrestamo(prestamoCuota.getCodigo());
                        item.setCapital(capital);
                        item.setBandaUltimoCierre(bandaUltimoCierre);
                        item.setBandaFechaPago(bandaFechaPago);
                        itemsReclasificacion.add(item);
                    }
                    ResultadoReversoProvision reclasificacion = provisionInteresService
                        .registrarReclasificacionBandaPorCobroTardio(itemsReclasificacion, idEmpresaCobro,
                            cobro.getFechaAfectacion(), "CBCR_TARDIO", cobro.getCodigo(), usuario);
                    if (reclasificacion.getIdAsiento() != null) {
                        idAsientoCobroTardioTotal = reclasificacion.getIdAsiento();
                    }
                }
            }
        } else {
            System.out.println("CobroCreditoService.procesarCobro - contabilidad de CRD INACTIVA:"
                    + " cobro " + idCobro + " procesado sin generar asientos de reparto/definitivo.");
        }

        cobro.setEstado(Long.valueOf(CrdEstadoCobro.PROCESADO));
        cobroCreditoDaoService.save(cobro, cobro.getCodigo());

        ResultadoProcesoCobro resultado = new ResultadoProcesoCobro();
        resultado.setIdCobro(idCobro);
        resultado.setEstado(cobro.getEstado());
        resultado.setProcesado(true);
        resultado.setAvisosPagoRetroactivo(avisosRetroactivos);
        resultado.setMensaje("Cobro procesado.");
        resultado.setMoraEliminada(moraEliminadaTotal);
        resultado.setProvisionReversada(provisionReversadaTotal);
        resultado.setIdAsientoReversoProvision(idAsientoReversoProvisionTotal);
        resultado.setIdAsientoCobroTardio(idAsientoCobroTardioTotal);
        resultado.setReproceso(reproceso);
        resultado.setReaperturaAlCorte(reaperturaAlCorte);
        if (reproceso) {
            resultado.setMensaje("Cobro procesado en modo re-proceso (D-019, corte "
                    + java.time.YearMonth.from(cobro.getFecha()).atEndOfMonth() + ")."
                    + (reaperturaAlCorte.isEmpty() ? "" : " Reapertura al corte: " + reaperturaAlCorte.size()
                        + " cambio(s), ver reaperturaAlCorte."));
        }
        return resultado;
    }

    private SolicitudPagoCuota aSolicitudPagoCuota(CobroCredito cobro, DetalleCobroCredito linea,
            String usuario) throws Throwable {
        SolicitudPagoCuota solicitud = new SolicitudPagoCuota();
        solicitud.setIdPrestamo(linea.getPrestamo().getCodigo());
        solicitud.setValor(linea.getValor());
        solicitud.setUsuario(usuario);
        solicitud.setObservacion(observacionLinea(cobro, linea));
        solicitud.setFechaPago(cobro.getFecha());
        // La cartera se aplica con la fecha de pago; los asientos que dispare el motor, con la de afectación.
        solicitud.setFechaAfectacion(cobro.getFechaAfectacion());
        solicitud.setRutaDocumentoRespaldo(cobro.getRutaRespaldo());
        // idEmpresa lo pone CBCR con la empresa derivada de la cuenta bancaria del cobro,
        // NUNCA la que vino del cliente (contrato API-EMPRESA-CONTABLE-CRD.md §2).
        solicitud.setIdEmpresa(derivarEmpresaCobro(cobro));
        return solicitud;
    }

    private String observacionLinea(CobroCredito cobro, DetalleCobroCredito linea) {
        if (linea.getObservacion() != null && !linea.getObservacion().trim().isEmpty()) {
            return linea.getObservacion();
        }
        return cobro.getObservacion();
    }

    private void enlazarEvento(DetalleCobroCredito linea, Long idEvento) throws Throwable {
        if (idEvento == null) {
            return;
        }
        EventoPrestamo evento = eventoPrestamoDaoService.selectById(idEvento,
                NombreEntidadesCredito.EVENTO_PRESTAMO);
        linea.setEventoPrestamo(evento);
        detalleCobroCreditoDaoService.save(linea, linea.getCodigo());
    }

    /**
     * Anula un asiento del cobro, salvo que ya esté ANULADO o REVERSADO (se anuló desde contabilidad): ahí no hay nada
     * que deshacer y {@code anulaAsiento} rechazaría, dejando el cobro sin salida.
     */
    private void anularAsientoDelCobro(Asiento asiento, Long idCobro, String usuario, String motivo) throws Throwable {
        Asiento actual = asientoService.selectById(asiento.getCodigo());
        String sinEfecto = actual != null ? estadoSinEfecto(actual) : null;
        if (sinEfecto != null) {
            System.out.println("  Cobro " + idCobro + ": el asiento " + asiento.getCodigo() + " ya está " + sinEfecto
                    + "; no se vuelve a anular.");
            return;
        }
        asientoService.anulaAsiento(asiento.getCodigo(), usuario, motivo);
    }

    /** "anulado", "reversado" o null si el asiento sigue vivo. */
    private String estadoSinEfecto(Asiento asiento) {
        if (Long.valueOf(com.saa.rubros.EstadoAsiento.ANULADO).equals(asiento.getEstado())) {
            return "anulado";
        }
        if (Long.valueOf(com.saa.rubros.EstadoAsiento.REVERSADO).equals(asiento.getEstado())) {
            return "reversado";
        }
        return null;
    }

    private CobroCredito buscarCobro(Long idCobro) throws Throwable {
        if (idCobro == null) {
            throw new IncomeException("idCobro es obligatorio");
        }
        try {
            return cobroCreditoDaoService.selectById(idCobro, NombreEntidadesCredito.COBRO_CREDITO);
        } catch (NoResultException e) {
            throw new IncomeException("No existe el cobro " + idCobro);
        }
    }

    private String textoEstado(Long estado) {
        if (estado == null) {
            return "desconocido";
        }
        if (estado == CrdEstadoCobro.REGISTRADO) {
            return "REGISTRADO";
        }
        if (estado == CrdEstadoCobro.APROBADO) {
            return "APROBADO";
        }
        if (estado == CrdEstadoCobro.PROCESADO) {
            return "PROCESADO";
        }
        if (estado == CrdEstadoCobro.RECHAZADO) {
            return "RECHAZADO";
        }
        return String.valueOf(estado);
    }

    /**
     * Nombre legible del estado de un partícipe (CRD.ENTD.ENTDIDST, código ALTERNO de
     * CRD.ESPR — {@link EstadoParticipeEntidad}), para el mensaje de la guarda del tipo de
     * aporte 23. No consulta CRD.ESPR: es solo para mensajes de validación.
     */
    private String textoEstadoParticipe(Long idEstado) {
        if (idEstado == null) {
            return "SIN ESTADO";
        }
        switch (idEstado.intValue()) {
            case EstadoParticipeEntidad.ACTIVO:                  return "ACTIVO";
            case EstadoParticipeEntidad.CESANTE:                 return "CESANTE";
            case EstadoParticipeEntidad.JUBILADO_COMPLEMENTARIO: return "JUBILADO COMPLEMENTARIO";
            case EstadoParticipeEntidad.CESANTE_DESAFILIADO:     return "CESANTE DESAFILIADO";
            case EstadoParticipeEntidad.CESANTE_FALLECIDO:       return "CESANTE FALLECIDO";
            case EstadoParticipeEntidad.JUBILADO_APORTANTE:      return "JUBILADO APORTANTE";
            case EstadoParticipeEntidad.JUBILADO_PASIVO:         return "JUBILADO PASIVO";
            case EstadoParticipeEntidad.ACTIVO_EN_MORA:          return "ACTIVO EN MORA";
            case EstadoParticipeEntidad.NUEVO:                   return "NUEVO";
            default: return "ESTADO " + idEstado;
        }
    }

    // =====================================================================
    // Validaciones
    // =====================================================================

    /** Registro nuevo: nada que excluir, y no hay una referencia previa que pueda ser "la misma". */
    private Entidad validar(SolicitudRegistroCobro solicitud) throws Throwable {
        return validar(solicitud, null, null);
    }

    /**
     * Fecha de AFECTACIÓN contable (ex-C6) — {@code docs/logica-negocio/crd/API-FECHA-AFECTACION-COBRO.md}
     * §1: obligatoria, nunca menor que la fecha de pago, no futura, y su período contable
     * tiene que estar abierto (se reusa {@code PeriodoService.verificaPeriodoAbierto}, la misma
     * verificación de {@code /prdo/verificaPeriodoAbierto} en cnt — no una copia).
     *
     * @param fechaAfectacion la fecha a validar
     * @param fechaPago       {@code solicitud.getFecha()} — la fecha de pago real
     * @param cuentaBancaria  ya resuelta por el llamador, para derivar la empresa contable
     *                        (mismo camino que {@code derivarEmpresaCobro}, antes de que exista
     *                        el {@code CobroCredito})
     */
    private void validarFechaAfectacion(LocalDate fechaAfectacion, LocalDate fechaPago, CuentaBancaria cuentaBancaria)
            throws Throwable {
        if (fechaAfectacion == null) {
            throw new IncomeException("FECHA_AFECTACION_OBLIGATORIA: fechaAfectacion es obligatoria");
        }
        if (fechaPago != null && fechaAfectacion.isBefore(fechaPago)) {
            throw new IncomeException("FECHA_AFECTACION_MENOR_A_PAGO: la fecha de afectación "
                    + fechaAfectacion + " no puede ser anterior a la fecha de pago " + fechaPago);
        }
        if (fechaAfectacion.isAfter(LocalDate.now())) {
            throw new IncomeException("FECHA_AFECTACION_FUTURA: la fecha de afectación " + fechaAfectacion
                    + " es futura");
        }
        Long idEmpresa = cuentaBancaria != null && cuentaBancaria.getPlanCuenta() != null
                && cuentaBancaria.getPlanCuenta().getEmpresa() != null
                ? cuentaBancaria.getPlanCuenta().getEmpresa().getCodigo() : null;
        if (idEmpresa == null) {
            throw new IncomeException("La cuenta bancaria no tiene empresa contable asignada; no se"
                    + " puede verificar el período de la fecha de afectación.");
        }
        try {
            periodoService.verificaPeriodoAbierto(idEmpresa, fechaAfectacion);
        } catch (IncomeException e) {
            throw new IncomeException("PERIODO_CERRADO: el período contable de la fecha de afectación "
                    + fechaAfectacion + " está cerrado — " + e.getMessage());
        }
        // C17: además, el mes no puede haber pasado por el cierre–apertura de cartera.
        estadoCierreService.validarCarteraAbierta(idEmpresa, fechaAfectacion, "cobros (CBCR)");
    }

    /**
     * D-043 — Fecha contable de la re-provisión al anular o reversar un cobro PROCESADO.
     *
     * <p>El reverso de provisión del proceso se registró con la fecha de afectación del cobro
     * ({@code reversarPorPagos}). Si el período de esa fecha sigue abierto (ACTIVO o DESMAYORIZADO,
     * sin cierre contable: {@code PeriodoService.verificaPeriodoAbierto}), los asientos del cobro
     * se anulan en su sitio ({@code AsientoService.anulaAsiento}) y la re-provisión va en esa misma
     * fecha: el mes queda como si el cobro no se hubiera procesado. Si el período ya está mayorizado
     * o cerrado, los asientos del cobro se reversan en el período abierto y la re-provisión va a ese
     * mismo período (C45; antes, hoy). Antes iba siempre con la fecha de hoy: al reversar en re-proceso un
     * cobro de un mes pasado dejaba un asiento de re-provisión en el mes en curso.</p>
     */
    private LocalDate fechaReProvision(CobroCredito cobro) throws Throwable {
        LocalDate fechaAfectacion = cobro.getFechaAfectacion();
        if (fechaAfectacion == null || fechaAfectacion.isAfter(LocalDate.now())) {
            return LocalDate.now();
        }
        Long idEmpresa = derivarEmpresaCobro(cobro);
        // C45: el estado del período se lee SIN verificaPeriodoAbierto, que lanza IncomeException (rollback = true): al
        // cruzar el límite del EJB marcaba la transacción para rollback aunque aquí se capturara, así que la anulación o
        // el reverso de un cobro de un período mayorizado terminaba en un rollback opaco al confirmar.
        com.saa.model.cnt.Periodo periodo = periodoService.recuperaByMesAnioEmpresa(idEmpresa,
                Long.valueOf(fechaAfectacion.getMonthValue()), Long.valueOf(fechaAfectacion.getYear()));
        if (periodo == null) {
            return LocalDate.now(); // sin período para esa fecha: como antes
        }
        boolean abierto = !com.saa.model.cnt.CierrePeriodoListener.contableCerrado(periodo) && periodo.getEstado() != null
                && (periodo.getEstado().longValue() == com.saa.rubros.EstadoPeriodos.ACTIVO
                        || periodo.getEstado().longValue() == com.saa.rubros.EstadoPeriodos.DESMAYORIZADO);
        if (abierto) {
            return fechaAfectacion;
        }
        // C45 (auditoría §2.6): con el período de afectación mayorizado o cerrado, la misma regla que el reverso de
        // sus asientos (AsientoServiceImpl.anulaAsiento): el primer período posterior abierto (su día 1, u hoy si es el
        // mes en curso), y no hoy a secas. Si no hay ninguno lanza PERIODO_CERRADO, el mismo que daría el reverso.
        System.out.println("  Re-provisión del cobro " + cobro.getCodigo() + ": el período de " + fechaAfectacion
                + " no está abierto; va al primer período abierto posterior.");
        return estadoCierreService.fechaReversoEnPeriodoAbierto(idEmpresa, fechaAfectacion);
    }

    /**
     * @param idCobroExcluido    Solo lo manda {@code editarYReenviarCobro}: el cobro que se
     *                           está corrigiendo no debe chocar contra su propia referencia.
     * @param referenciaOriginal La referencia YA GUARDADA del cobro que se corrige (recortada
     *                           por el llamador), o {@code null} en un registro nuevo. Si la
     *                           nueva referencia es IGUAL a esta, se salta la unicidad —
     *                           2026-09-01: hay referencias históricas duplicadas de antes de
     *                           esta regla (verificado por el usuario: '31072026' se repite en
     *                           tres cobros), y volver a guardar la MISMA referencia de un
     *                           cobro no crea un conflicto nuevo, aunque otro cobro histórico
     *                           también la tenga. Sin este salto, esos cobros quedarían sin
     *                           poder corregirse nunca más.
     */
    private Entidad validar(SolicitudRegistroCobro solicitud, Long idCobroExcluido, String referenciaOriginal)
            throws Throwable {
        if (solicitud == null) {
            throw new IncomeException("La solicitud de registro de cobro es obligatoria");
        }
        if (solicitud.getIdEntidad() == null) {
            throw new IncomeException("idEntidad es obligatorio");
        }
        Entidad entidad;
        try {
            entidad = entidadDaoService.selectById(solicitud.getIdEntidad(), NombreEntidadesCredito.ENTIDAD);
        } catch (NoResultException e) {
            throw new IncomeException("No existe la entidad " + solicitud.getIdEntidad());
        }

        if (!esTipoOperacionValido(solicitud.getTipoOperacion())) {
            throw new IncomeException("tipoOperacion inválido: " + solicitud.getTipoOperacion()
                    + "; debe ser uno de PAGO_CUOTA, PAGO_MULTIPLE, ABONO_CAPITAL, PRECANCELACION,"
                    + " REGISTRO_APORTE, ACUERDO_CONDONACION, COBRO_MIXTO");
        }

        if (solicitud.getIdCuentaBancaria() == null) {
            throw new IncomeException("idCuentaBancaria es obligatorio: todo cobro es depósito o"
                    + " transferencia a una cuenta bancaria de la institución");
        }
        CuentaBancaria cuentaBancariaValidacion;
        try {
            cuentaBancariaValidacion = cuentaBancariaDaoService.selectById(solicitud.getIdCuentaBancaria(),
                    NombreEntidadesTesoreria.CUENTA_BANCARIA);
        } catch (NoResultException e) {
            throw new IncomeException("No existe la cuenta bancaria " + solicitud.getIdCuentaBancaria());
        }

        if (solicitud.getRutaRespaldo() == null || solicitud.getRutaRespaldo().trim().isEmpty()) {
            throw new IncomeException("El respaldo digitalizado es obligatorio: suba el comprobante"
                    + " antes de registrar el cobro");
        }

        // Referencia única (2026-09-01, pedido del usuario): obligatoria — el '9'/'09' existen
        // justamente para los casos sin referencia real, así que dejarla en blanco no tiene
        // sentido (decisión confirmada con el árbitro). Se normaliza acá, UNA vez, mutando la
        // propia `solicitud` — registrarCobro y editarYReenviarCobro leen `solicitud
        // .getReferencia()` después de este método, así que el valor recortado les llega solo.
        if (solicitud.getReferencia() == null || solicitud.getReferencia().trim().isEmpty()) {
            throw new IncomeException("La referencia es obligatoria: use '9' o '09' si el cobro no"
                    + " tiene un número de referencia real");
        }
        String referenciaTrim = solicitud.getReferencia().trim();
        solicitud.setReferencia(referenciaTrim);

        // Valores exentos de la unicidad — MISMA regla que el índice CRD.UX_CBCR_REFERENCIA
        // (CASE WHEN TRIM(CBCRRFRN) IN ('9','09') OR NVL(CBCRESTD,0) = 5 THEN NULL...):
        // '9'/'09' exactos tras el trim, nada más — ningún otro valor que empiece o contenga
        // un 9 exime.
        boolean exento = "9".equals(referenciaTrim) || "09".equals(referenciaTrim);
        // Sin cambio real: si el cobro ya tenía ESTA MISMA referencia, no es un conflicto
        // nuevo — hay históricos duplicados de antes de esta regla (verificado en producción:
        // '31072026' se repite en tres cobros) y hay que poder seguir corrigiendo esos cobros
        // sin la referencia como excusa, mientras no la cambien a otra cosa.
        boolean sinCambio = referenciaOriginal != null && referenciaOriginal.equals(referenciaTrim);
        if (!exento && !sinCambio) {
            // Excluye ANULADO (5) — CrdEstadoCobro.ANULADO, nunca el literal (ver el javadoc
            // de selectByReferencia): un cobro anulado libera su referencia, misma regla que
            // el índice de la base.
            List<CobroCredito> enConflicto = cobroCreditoDaoService.selectByReferencia(referenciaTrim,
                    idCobroExcluido);
            if (enConflicto != null && !enConflicto.isEmpty()) {
                CobroCredito existente = enConflicto.get(0);
                throw new IncomeException("La referencia '" + referenciaTrim + "' ya está en uso por"
                        + " el cobro " + existente.getCodigo() + " (estado " + textoEstado(existente.getEstado())
                        + "); cada referencia debe ser única. Use '9' o '09' si el cobro no tiene un"
                        + " número de referencia real.");
            }
        }

        if (solicitud.getValor() == null || solicitud.getValor() <= 0.0) {
            throw new IncomeException("El valor del cobro debe ser mayor a cero");
        }

        if (solicitud.getFecha() == null) {
            throw new IncomeException("La fecha del cobro es obligatoria");
        }

        // C45 (DS-01): el '9'/'09' sigue pudiendo repetirse (decisión del usuario del
        // 2026-09-01, sql/106: son los valores de «no tengo referencia»), pero no para el MISMO
        // depósito: misma entidad + cuenta bancaria + fecha del depósito + valor en un cobro no
        // anulado es el mismo dinero registrado dos veces. Un segundo depósito real e idéntico
        // tiene su propio comprobante (papeleta, número de transferencia): se registra con ese
        // número, que pasa por la unicidad normal. En la copia del 15-nov no hay ningún par así
        // (40 cobros con '9'/'09'), así que la regla no bloquea nada de lo ya registrado.
        if (exento) {
            List<CobroCredito> mismoDeposito = cobroCreditoDaoService.selectSinReferenciaCoincidentes(
                    solicitud.getIdEntidad(), solicitud.getIdCuentaBancaria(), solicitud.getFecha(),
                    solicitud.getValor(), idCobroExcluido);
            if (mismoDeposito != null && !mismoDeposito.isEmpty()) {
                CobroCredito existente = mismoDeposito.get(0);
                // L-9: con omitirControlDuplicado = true y un motivo, se registra igual y queda constancia en la observacion del cobro.
                resuelveDuplicado(solicitud, "POSIBLE_COBRO_DUPLICADO: el cobro " + existente.getCodigo()
                        + " (estado " + textoEstado(existente.getEstado()) + ") ya registra un depósito sin"
                        + " referencia de la misma entidad, en la misma cuenta, del " + solicitud.getFecha()
                        + " y por " + solicitud.getValor() + ". Si es el mismo dinero, no lo registre otra vez;"
                        + " si es un segundo depósito real, regístrelo con el número de su comprobante en"
                        + " lugar de '9'/'09', o con omitirControlDuplicado = true y su motivo.",
                        "depósito de la entidad " + solicitud.getIdEntidad() + ", cuenta " + solicitud.getIdCuentaBancaria() + ", del " + solicitud.getFecha()
                        + " por " + solicitud.getValor() + " coincide con el cobro " + existente.getCodigo());
            }
        }

        validarFechaAfectacion(solicitud.getFechaAfectacion(), solicitud.getFecha(), cuentaBancariaValidacion);

        // L-9: el mismo pago al MISMO préstamo (valor de la línea y fecha de afectación) en otro cobro sin referencia real, en cualquier cuenta bancaria. Se suma al criterio
        // de DS-01 de arriba; se omite igual (omitirControlDuplicado + motivo).
        if (exento && solicitud.getFechaAfectacion() != null && solicitud.getDetalles() != null) {
            for (DetalleRegistroCobroDTO lineaDup : solicitud.getDetalles()) {
                if (lineaDup == null || lineaDup.getIdPrestamo() == null || lineaDup.getIdTipoAporte() != null || lineaDup.getValor() == null || lineaDup.getValor() <= 0.0) {
                    continue;
                }
                List<Object[]> mismos = cobroCreditoDaoService.selectExentosMismoPrestamoValorYAfectacion(lineaDup.getIdPrestamo(), lineaDup.getValor(),
                        solicitud.getFechaAfectacion(), idCobroExcluido);
                if (mismos != null && !mismos.isEmpty()) {
                    Object[] otro = mismos.get(0);
                    resuelveDuplicado(solicitud, "POSIBLE_COBRO_DUPLICADO: el cobro " + otro[0] + " (estado " + textoEstado(otro[1] != null ? ((Number) otro[1]).longValue() : null)
                            + ") ya registra, sin referencia real ('9'/'09'), una línea del préstamo " + lineaDup.getIdPrestamo() + " por " + lineaDup.getValor()
                            + " con la misma fecha de afectación " + solicitud.getFechaAfectacion() + " (cuenta bancaria " + otro[2] + "). Si es el mismo dinero, no lo registre otra vez;"
                            + " si es otro pago, regístrelo con el número de su comprobante o con omitirControlDuplicado = true y su motivo.",
                            "préstamo " + lineaDup.getIdPrestamo() + " por " + lineaDup.getValor() + " con fecha de afectación " + solicitud.getFechaAfectacion() + " coincide con el cobro " + otro[0]);
                }
            }
        }

        if (solicitud.getDetalles() == null || solicitud.getDetalles().isEmpty()) {
            throw new IncomeException("El cobro debe tener al menos una línea de detalle");
        }
        // Destino elegible del excedente: la forma de las líneas de devolución y el gate de la propiedad, ANTES del resto.
        validarDestinoExcedente(solicitud.getDetalles());
        boolean esMultiple = CrdTipoOperacionCobro.PAGO_MULTIPLE.equals(solicitud.getTipoOperacion());
        boolean esMixto = CrdTipoOperacionCobro.COBRO_MIXTO.equals(solicitud.getTipoOperacion());
        boolean esAporte = CrdTipoOperacionCobro.REGISTRO_APORTE.equals(solicitud.getTipoOperacion());
        // REGISTRO_APORTE admite varias líneas desde 2026-08-31 (decisión del usuario, ejemplo
        // textual: un partícipe que aporta 30 de cesantía y 40 de jubilación en el mismo
        // cobro son DOS líneas del mismo REGISTRO_APORTE, no un COBRO_MIXTO). El resto de las
        // reglas de "una sola línea" no cambia.
        // La línea de devolución no cuenta: «préstamo + devolución» sigue siendo UNA línea de préstamo (PAGO_CUOTA).
        if (!esMultiple && !esMixto && !esAporte && contarSinDevolucion(solicitud.getDetalles()) != 1) {
            throw new IncomeException("El tipo de operación " + solicitud.getTipoOperacion()
                    + " admite exactamente una línea de detalle; use PAGO_MULTIPLE para varios"
                    + " préstamos, COBRO_MIXTO para préstamos y aportes en un mismo cobro, o"
                    + " REGISTRO_APORTE con varias líneas para varios tipos de aporte");
        }

        boolean esAbono = CrdTipoOperacionCobro.ABONO_CAPITAL.equals(solicitud.getTipoOperacion());
        boolean esAcuerdo = CrdTipoOperacionCobro.ACUERDO_CONDONACION.equals(solicitud.getTipoOperacion());
        boolean esPrecancelacion = CrdTipoOperacionCobro.PRECANCELACION.equals(solicitud.getTipoOperacion());
        // REGISTRO_APORTE (o las líneas de aporte de un COBRO_MIXTO) con varias líneas: cada
        // tipo de aporte una sola vez — dos líneas del mismo tipo son un error de la pantalla
        // (producirían dos aportes del mismo tipo en el mismo cobro, y el asiento 3 saldría con
        // dos líneas de pasivo contra la misma cuenta), no un caso legítimo de "aportar el
        // doble". En COBRO_MIXTO el Set solo se llena con las líneas de aporte (lineaEsAporte
        // más abajo); las líneas de préstamo no participan, y dos préstamos distintos son
        // válidos (2026-08-31).
        java.util.Set<Long> tiposAporteVistos = new java.util.HashSet<>();
        double sumaDetalles = 0.0;
        for (DetalleRegistroCobroDTO linea : solicitud.getDetalles()) {
            if (linea.getValor() == null || linea.getValor() <= 0.0) {
                throw new IncomeException("El valor de cada línea del detalle debe ser mayor a cero");
            }
            sumaDetalles += linea.getValor();

            // Destino elegible del excedente: la devolución no es de préstamo ni de aporte; ya se validó su forma arriba.
            if (esLineaDevolucion(linea)) {
                continue;
            }

            // COBRO_MIXTO: cada línea decide su propia clase (préstamo o aporte) — a
            // diferencia de los demás tipos, donde la clase la fija el tipoOperacion entero.
            if (esMixto) {
                boolean traeAporte = linea.getIdTipoAporte() != null;
                boolean traePrestamo = linea.getIdPrestamo() != null;
                if (traeAporte == traePrestamo) {
                    throw new IncomeException("En COBRO_MIXTO cada línea debe traer exactamente"
                            + " uno de idPrestamo o idTipoAporte, nunca ambos ni ninguno");
                }
                if (linea.getIdAcuerdo() != null) {
                    throw new IncomeException("idAcuerdo solo aplica a ACUERDO_CONDONACION;"
                            + " no aplica dentro de COBRO_MIXTO");
                }
                if (linea.getModalidad() != null) {
                    throw new IncomeException("modalidad solo aplica a ABONO_CAPITAL;"
                            + " COBRO_MIXTO no admite abono a capital");
                }
            }
            boolean lineaEsAporte = esAporte || (esMixto && linea.getIdTipoAporte() != null);

            if (lineaEsAporte) {
                // Mensajes con el tipo de operación REAL (2026-08-31): esta rama también la
                // pisa una línea de aporte de COBRO_MIXTO, y un mensaje que dice
                // "REGISTRO_APORTE" ahí confunde al operador aunque el rechazo sea correcto.
                if (linea.getIdPrestamo() != null) {
                    throw new IncomeException(solicitud.getTipoOperacion() + " no lleva préstamo"
                            + " en una línea de aporte: el aporte es de la entidad, no de un"
                            + " préstamo");
                }
                if (linea.getIdTipoAporte() == null) {
                    throw new IncomeException("idTipoAporte es obligatorio en una línea de aporte de "
                            + solicitud.getTipoOperacion());
                }
                // Sin tipos repetidos DENTRO de un REGISTRO_APORTE de varias líneas, ni entre
                // las líneas de aporte de un COBRO_MIXTO (2026-08-31) — dos líneas del mismo
                // tipo son un error de la pantalla; lineaEsAporte ya filtra las líneas de
                // préstamo de COBRO_MIXTO, así que el Set nunca las ve.
                if (!tiposAporteVistos.add(linea.getIdTipoAporte())) {
                    throw new IncomeException("TIPO_APORTE_REPETIDO: El tipo de aporte " + linea.getIdTipoAporte()
                            + " está repetido en más de una línea del cobro; cada tipo de aporte"
                            + " va en una sola línea");
                }
                TipoAporte tipoAporte;
                try {
                    tipoAporte = tipoAporteDaoService.selectById(linea.getIdTipoAporte(),
                            NombreEntidadesCredito.TIPO_APORTE);
                } catch (NoResultException e) {
                    throw new IncomeException("No existe el tipo de aporte " + linea.getIdTipoAporte());
                }
                // Solo 9 (jubilación), 11 (cesantía), 2 (aporte adicional), 23 (pensión
                // complementaria), 21 y 22 (retiro voluntario) tienen cuenta contable asignada
                // en la plantilla 21 (aux1 51/50/52/53/55/54) — verificado contra CNT.PLNS/DTPL, no todos los tipos vigentes
                // de CRD.TPAP tienen una. Rechazar acá, no al procesar: mejor que falle en el
                // registro que dejarlo pasar y reventar después de aprobado, con el dinero ya
                // adentro.
                if (!esTipoAporteContabilizable(linea.getIdTipoAporte())) {
                    throw new IncomeException("El tipo de aporte " + linea.getIdTipoAporte() + " ("
                            + tipoAporte.getNombre() + ") no tiene cuenta contable asignada en la"
                            + " plantilla 21; no se puede contabilizar este cobro");
                }
                // Pensión complementaria (23) es temporal y SOLO para jubilados (decisión del
                // usuario 2026-09-16, §2.3 del contrato): se cobra acá para devolver un
                // sobrepago a la cuenta individual, así que sólo tiene sentido para quien esa
                // cuenta le pertenece. Va en el registro, no al procesar: el dinero no debe
                // entrar y quedar trabado.
                if (linea.getIdTipoAporte() == TIPO_APORTE_PENSION_COMPLEMENTARIA
                        && (entidad.getIdEstado() == null || entidad.getIdEstado()
                                != EstadoParticipeEntidad.JUBILADO_COMPLEMENTARIO)) {
                    throw new IncomeException("El tipo de aporte " + linea.getIdTipoAporte() + " ("
                            + tipoAporte.getNombre() + ") solo se puede cobrar a partícipes en"
                            + " estado JUBILADO COMPLEMENTARIO; el partícipe " + entidad.getCodigo()
                            + " (" + entidad.getRazonSocial() + ") está "
                            + textoEstadoParticipe(entidad.getIdEstado()));
                }
                if (Boolean.TRUE.equals(linea.getSinDevengo())) {
                    // Destino elegible del excedente: aporte SIN período de devengo (solo cesantía y jubilación, y solo de un
                    // tipo que el partícipe tenga). La regla del período obligatorio se salta SOLO en esta línea.
                    validarAporteSinDevengo(linea, tipoAporte, entidad);
                } else if (linea.getPeriodoDevengo() == null) {
                    throw new IncomeException("El período de devengo es obligatorio en REGISTRO_APORTE");
                }
                if (linea.getIdAcuerdo() != null) {
                    throw new IncomeException("idAcuerdo solo aplica a ACUERDO_CONDONACION");
                }
            } else {
                if (linea.getIdPrestamo() == null) {
                    throw new IncomeException("idPrestamo es obligatorio para " + solicitud.getTipoOperacion());
                }
                Prestamo prestamo = buscarPrestamo(linea.getIdPrestamo());
                if (prestamo.getEntidad() == null
                        || !prestamo.getEntidad().getCodigo().equals(solicitud.getIdEntidad())) {
                    throw new IncomeException("El préstamo " + linea.getIdPrestamo()
                            + " no pertenece a la entidad " + solicitud.getIdEntidad());
                }
                // Solo estos tres estados, sin lista blanca: un préstamo anulado (12), cancelado por
                // reestructuración (13) o cancelado por novación (5) no recibe cobros.
                if (prestamo.getIdEstado() != null) {
                    long estadoPrestamo = prestamo.getIdEstado();
                    String nombreEstado = estadoPrestamo == com.saa.rubros.EstadoPrestamo.ANULADO ? "ANULADO"
                        : estadoPrestamo == com.saa.rubros.EstadoPrestamo.CANCELADO_POR_REESTRUCTURACION
                            ? "CANCELADO POR REESTRUCTURACIÓN"
                        : estadoPrestamo == com.saa.rubros.EstadoPrestamo.CANCELADO_POR_NOVACION
                            ? "CANCELADO POR NOVACIÓN" : null;
                    if (nombreEstado == null && com.saa.rubros.EstadoPrestamo.esNoDesembolsado(prestamo.getIdEstado())) {
                        // Aún sin desembolsar (1 GENERADO, 6, 7, 14 APROBADO): no es deuda, no recibe cobros.
                        nombreEstado = "SIN DESEMBOLSAR (estado " + estadoPrestamo + ")";
                    }
                    if (nombreEstado != null) {
                        throw new IncomeException("el préstamo " + linea.getIdPrestamo() + " está " + nombreEstado);
                    }
                }
                if (linea.getIdTipoAporte() != null || linea.getPeriodoDevengo() != null) {
                    throw new IncomeException("idTipoAporte/periodoDevengo solo aplican a"
                            + " REGISTRO_APORTE");
                }
                if (Boolean.TRUE.equals(linea.getSinDevengo())) {
                    throw new IncomeException("SIN_DEVENGO_FUERA_DE_APORTE: sinDevengo solo aplica a una línea de aporte (tipo de aporte 11 o 9)");
                }

                if (esAcuerdo) {
                    if (linea.getIdAcuerdo() == null) {
                        throw new IncomeException("idAcuerdo es obligatorio para ACUERDO_CONDONACION");
                    }
                    AcuerdoCondonacion acuerdo;
                    try {
                        acuerdo = acuerdoCondonacionDaoService.selectById(linea.getIdAcuerdo(),
                                NombreEntidadesCredito.ACUERDO_CONDONACION);
                    } catch (NoResultException e) {
                        throw new IncomeException("No existe el acuerdo " + linea.getIdAcuerdo());
                    }
                    if (acuerdo.getEstado() == null || acuerdo.getEstado() != CrdEstadoAcuerdoCondonacion.VIGENTE) {
                        throw new IncomeException("El acuerdo " + linea.getIdAcuerdo()
                                + " no está VIGENTE; no se puede registrar su cobro");
                    }
                    if (acuerdo.getPrestamo() == null
                            || !acuerdo.getPrestamo().getCodigo().equals(linea.getIdPrestamo())) {
                        throw new IncomeException("El acuerdo " + linea.getIdAcuerdo()
                                + " no corresponde al préstamo " + linea.getIdPrestamo());
                    }
                    if (acuerdo.getEntidad() == null
                            || !acuerdo.getEntidad().getCodigo().equals(solicitud.getIdEntidad())) {
                        throw new IncomeException("El acuerdo " + linea.getIdAcuerdo()
                                + " no corresponde a la entidad " + solicitud.getIdEntidad());
                    }
                    // El monto nace fijo del acuerdo (§5 del plan): el cobro no puede pedir un
                    // valor distinto del que el acuerdo ya decidió. ⚠️ Contra valorPagarDeposito,
                    // NO valorPagar (2026-08-30, cruce con aportes): el CBCR solo cubre la parte
                    // de depósito — la de aportes ni siquiera genera este cobro.
                    double diferencia = Math.abs(nvl(acuerdo.getValorPagarDeposito()) - linea.getValor());
                    if (diferencia > TOLERANCIA_CUADRE) {
                        throw new IncomeException("El valor de la línea ($" + linea.getValor()
                                + ") no coincide con el valor a cubrir con depósito del acuerdo "
                                + linea.getIdAcuerdo() + " ($" + acuerdo.getValorPagarDeposito() + ")");
                    }
                } else if (linea.getIdAcuerdo() != null) {
                    throw new IncomeException("idAcuerdo solo aplica a ACUERDO_CONDONACION");
                }
            }

            if (esAbono && Boolean.FALSE.equals(linea.getRegenerarTabla())) {
                // C16b (D-030): abono sobre una tabla que ya lo refleja — sin modalidad. Se valida
                // ya (solo lectura) que la tabla cuadre con él; al procesar se vuelve a validar.
                if (linea.getModalidad() != null) {
                    throw new IncomeException("Con regenerarTabla = false no se envía modalidad: la tabla"
                            + " no se re-amortiza");
                }
                if (linea.getNumeroCuotaAbono() != null && linea.getNumeroCuotaAbono() <= 0L) {
                    throw new IncomeException("numeroCuotaAbono debe ser un número de cuota mayor a cero");
                }
                double totalAbono = nvl(linea.getValor());
                if (linea.getAportes() != null) {
                    for (DesgloseAporte renglon : linea.getAportes()) {
                        totalAbono += renglon != null ? nvl(renglon.getValor()) : 0.0;
                    }
                }
                String motivo = abonoCapitalPrestamoService.motivoAbonoSinRegenerarInviable(linea.getIdPrestamo(),
                        redondear(totalAbono), linea.getNumeroCuotaAbono() != null
                                ? Integer.valueOf(linea.getNumeroCuotaAbono().intValue()) : null);
                if (motivo != null) {
                    throw new IncomeException(motivo);
                }
            } else if (esAbono) {
                if (linea.getModalidad() == null || (linea.getModalidad() != 1L && linea.getModalidad() != 2L)) {
                    throw new IncomeException("modalidad es obligatoria en ABONO_CAPITAL y debe ser"
                            + " 1 (reduce plazo) o 2 (reduce cuota)");
                }
            } else if (linea.getModalidad() != null) {
                throw new IncomeException("modalidad solo aplica a ABONO_CAPITAL");
            }
            if (!esAbono && (linea.getRegenerarTabla() != null || linea.getNumeroCuotaAbono() != null)) {
                throw new IncomeException("regenerarTabla y numeroCuotaAbono solo aplican a ABONO_CAPITAL");
            }

            // Consumo de aportes (precancelación mixta, 2026-08-30): SOLO en PRECANCELACION —
            // en cualquier otro tipo se rechaza, sobre todo COBRO_MIXTO, donde una línea con
            // aportes significa exactamente lo OPUESTO (el socio ENTREGA plata, su saldo SUBE;
            // acá se CONSUME saldo del socio, su saldo BAJA). Reusar el mismo campo para los
            // dos sentidos del dinero es la clase de ambigüedad que corrompe saldos sin dar
            // ningún error.
            //
            // 2026-10-12, abono a capital con aportes (AA1/AA4): ABONO_CAPITAL también admite
            // aportes. El valor de la línea sigue siendo SOLO el depósito (obligatorio y > 0,
            // ya validado arriba); el abono total es depósito + Σ aportes y se simula recién
            // al procesar.
            // Tercer componente del fallecimiento (valorPorCobrarHerederos): solo PRECANCELACION y solo con su propiedad; con 0/nulo no hace nada.
            String errorPorCobrar = com.saa.ejb.crd.service.ReglaPrecancelacionPorCobrar.errorDeLinea(solicitud.getTipoOperacion(),
                linea.getValorPorCobrarHerederos() != null ? linea.getValorPorCobrarHerederos() : 0.0,
                com.saa.ejb.crd.service.ReglaPrecancelacionPorCobrar.activa());
            if (errorPorCobrar != null) {
                throw new IncomeException(errorPorCobrar);
            }
            if (esPrecancelacion || esAbono) {
                if (linea.getAportes() != null && !linea.getAportes().isEmpty()) {
                    // Solo valida que el desglose sea sano y financiable AHORA (tipo vigente +
                    // saldo suficiente) — no se compara contra el total de la precancelación:
                    // ese total nunca se guarda, se recalcula fresco con simularPrecancelacion
                    // recién al procesar (mismo criterio que ya rige linea.getValor() hoy, que
                    // tampoco se valida contra el total al registrar).
                    procesoPagoPrestamoService.validarDesgloseAportes(linea.getAportes(), entidad);
                }
            } else if (linea.getAportes() != null && !linea.getAportes().isEmpty()) {
                throw new IncomeException("aportes solo aplica a PRECANCELACION y ABONO_CAPITAL; en "
                        + solicitud.getTipoOperacion() + " no se admite");
            }
        }

        double diferencia = redondear(solicitud.getValor() - sumaDetalles);
        if (Math.abs(diferencia) > TOLERANCIA_CUADRE) {
            throw new IncomeException("El valor total del cobro ($" + solicitud.getValor()
                    + ") no cuadra con la suma de sus líneas de detalle ($" + redondear(sumaDetalles)
                    + "); revise los montos");
        }

        return entidad;
    }

    private boolean esTipoAporteContabilizable(Long idTipoAporte) {
        return idTipoAporte != null && (idTipoAporte == TIPO_APORTE_JUBILACION
                || idTipoAporte == TIPO_APORTE_CESANTIA || idTipoAporte == TIPO_APORTE_ADICIONAL
                || idTipoAporte == TIPO_APORTE_PENSION_COMPLEMENTARIA
                || idTipoAporte == TIPO_APORTE_CESANTIA_RETIRO_VOLUNTARIO
                || idTipoAporte == TIPO_APORTE_JUBILACION_RETIRO_VOLUNTARIO);
    }

    private boolean esTipoOperacionValido(String tipoOperacion) {
        return CrdTipoOperacionCobro.PAGO_CUOTA.equals(tipoOperacion)
                || CrdTipoOperacionCobro.PAGO_MULTIPLE.equals(tipoOperacion)
                || CrdTipoOperacionCobro.ABONO_CAPITAL.equals(tipoOperacion)
                || CrdTipoOperacionCobro.PRECANCELACION.equals(tipoOperacion)
                || CrdTipoOperacionCobro.REGISTRO_APORTE.equals(tipoOperacion)
                || CrdTipoOperacionCobro.ACUERDO_CONDONACION.equals(tipoOperacion)
                || CrdTipoOperacionCobro.COBRO_MIXTO.equals(tipoOperacion);
    }

    private Prestamo buscarPrestamo(Long idPrestamo) throws Throwable {
        try {
            return prestamoDaoService.selectById(idPrestamo, NombreEntidadesCredito.PRESTAMO);
        } catch (NoResultException e) {
            throw new IncomeException("No existe el préstamo " + idPrestamo);
        }
    }

    private TipoAporte buscarTipoAporte(Long idTipoAporte) throws Throwable {
        try {
            return tipoAporteDaoService.selectById(idTipoAporte, NombreEntidadesCredito.TIPO_APORTE);
        } catch (NoResultException e) {
            throw new IncomeException("No existe el tipo de aporte " + idTipoAporte);
        }
    }

    // =====================================================================
    // Empresa contable del cobro — derivada UNA SOLA VEZ de la cuenta bancaria elegida, nunca
    // de la que mande el cliente en la solicitud (contrato API-EMPRESA-CONTABLE-CRD.md §2).
    // Único punto de derivación: lo usan ASN1 (generarAsientoTransitorio), ASN2
    // (generarAsientoDefinitivo), aSolicitudPagoCuota y las llamadas internas a
    // precancelar/abonarCapital/registrarAporte/anularOperacion dentro de procesarCobro y
    // anularCobro. Antes estaba repetida entre ASN1 y ASN2 sin chequear que cobro tuviera
    // cuenta bancaria asignada (NPE si no la tenía); acá se chequea una sola vez.
    // =====================================================================

    /**
     * Distribución en bandas de UN evento de préstamo — PLAN-AUDITORIA-BANDAS.md §9. Se llama
     * justo después de CADA aplicación de pago dentro de {@link #procesarCobro} (precancelación,
     * pago de cuota, pago múltiple, abono a capital, cobro mixto), nunca detrás del guardarraíl
     * de {@code contabilidadActiva} — la banda es un dato de cartera, no contable.
     *
     * <b>No comparte la clasificación con el asiento</b> (DEUDA anotada en el plan, decisión del
     * árbitro 2026-09-02): {@code ContabilizacionIndividualCreditoService#haberDesdePagos} va a
     * volver a clasificar los mismos pagos cuando arme el asiento definitivo. Se acepta a
     * propósito porque son operaciones individuales de un puñado de cuotas —la regla de "no
     * clasificar dos veces" nació del LOTE de Petro (miles de filas)— y porque compartir
     * requeriría cambiar la firma de {@code haberDesdePagos}, que tiene otros 3 llamadores, en
     * medio de una carga en producción. Si el cobro individual pasa a procesarse en lote, esta
     * duplicación deja de ser barata.
     *
     * Reconsulta los pagos por evento ({@code pagoPrestamoDaoService.selectByEvento}) en vez de
     * reconstruirlos desde {@code ResultadoAplicacionPago.cuotasAfectadas}: es la MISMA consulta
     * que ya usa {@code haberDesdeEvento} para lo mismo, así que la lista que ve esta escritura
     * es exactamente la que verá el asiento.
     *
     * @param idEvento null-safe: los flujos sin EventoPrestamo (registro de aporte) no llaman
     *                 a este método
     *
     * <p>⚠️ Confirmado por el árbitro (2026-09-02): incluye {@code ACUERDO_CONDONACION}, que
     * también corre dentro de {@code procesarCobro} y pasa por {@code haberDesdePagos}. PERO una
     * condonación NO es dinero recibido — es deuda que se perdona. Mueve saldos fuera de las
     * bandas igual que un pago (por eso contabilidad la quiere ver acá), pero nadie la pagó. Hoy
     * no rompe nada porque el cuadre de {@code COBRO_INDIVIDUAL} es {@code null} (sin fuente
     * independiente de "recibido"). El día que se conecte una fuente de recibido para este
     * origen, la condonación tiene que quedar EXCLUIDA de ese contraste — si no, va a parecer
     * plata que apareció de la nada.</p>
     */
    private Map<Long, ResultadoClasificacionBanda> registrarDistribucionBandaEvento(Long idCobro, Long idEmpresa,
            Long idEvento, String usuario) throws Throwable {
        if (idEvento == null) {
            return new LinkedHashMap<>();
        }
        List<PagoPrestamo> pagos = pagoPrestamoDaoService.selectByEvento(idEvento);
        // ÍTEM 5, tipo 8 (aprobado por el árbitro 2026-10-05): este es el único cálculo de "banda
        // a la fecha de pago" que existe — se devuelve para que procesarCobro lo reutilice sin
        // volver a clasificar los mismos pagos.
        return distribucionBandaService.registrarDistribucionPorPagos(
            DsbnOrigen.COBRO_INDIVIDUAL, idCobro, idEmpresa, pagos, usuario);
    }

    /**
     * Mismo criterio que {@code PagoPrestamoDaoServiceImpl.TIPOS_PAGO_CON_ABONO_CAPITAL}
     * (ÍTEM 5, tipo 8) — no reimplementado ahí porque esa lista es privada de ese DAO y acá
     * hace falta para UN pago en la mano, no una consulta en lote.
     */
    /**
     * C16b: {@code DCBCMDLD} a guardar. Un ABONO_CAPITAL con {@code regenerarTabla = false} se
     * codifica sin DDL ({@link AbonoCapitalPrestamoService#modalidadCobroSinRegenerar}: 0 = cuota
     * vigente, -N = cuota N); cualquier otra línea guarda la modalidad tal cual vino.
     */
    private Long modalidadAPersistir(DetalleRegistroCobroDTO lineaSolicitud) {
        if (Boolean.FALSE.equals(lineaSolicitud.getRegenerarTabla())) {
            return AbonoCapitalPrestamoService.modalidadCobroSinRegenerar(lineaSolicitud.getNumeroCuotaAbono());
        }
        return lineaSolicitud.getModalidad();
    }

    private boolean esTipoPagoConAbonoCapital(String tipoPago) {
        return ProcesoPagoPrestamoService.TIPO_ABONO_CAPITAL.equals(tipoPago)
                || ProcesoPagoPrestamoService.TIPO_PRECANCELACION.equals(tipoPago)
                || "MIGRACION".equals(tipoPago);
    }

    private Long derivarEmpresaCobro(CobroCredito cobro) throws Throwable {
        CuentaBancaria cuentaBancaria = cobro.getCuentaBancaria();
        if (cuentaBancaria == null) {
            throw new IncomeException("El cobro " + cobro.getCodigo() + " no tiene cuenta"
                    + " bancaria asignada; no se puede determinar la empresa contable de la"
                    + " operación.");
        }
        if (cuentaBancaria.getPlanCuenta() == null || cuentaBancaria.getPlanCuenta().getEmpresa() == null) {
            throw new IncomeException("La cuenta bancaria " + cuentaBancaria.getCodigo()
                    + " no tiene cuenta contable/empresa asignada; no se puede determinar la"
                    + " empresa contable del cobro " + cobro.getCodigo() + ".");
        }
        return cuentaBancaria.getPlanCuenta().getEmpresa().getCodigo();
    }

    // =====================================================================
    // Asiento transitorio (paso 1): D cuenta contable de la cuenta bancaria elegida
    // -> H 2.3.01.15.01, plantilla alterno 19 (la misma de Petro, reutilizada a propósito
    // — ver DDL-COBROS-APROBACION-CONTABILIDAD.sql).
    // =====================================================================

    private Asiento generarAsientoTransitorio(CobroCredito cobro) throws Throwable {
        Long idEmpresa = derivarEmpresaCobro(cobro);
        PlanCuenta cuentaBanco = cobro.getCuentaBancaria().getPlanCuenta();
        DetallePlantilla lineaTransitoria = resolverLineaTransitoria(idEmpresa);

        List<DetalleAsiento> lineas = new ArrayList<>();

        DetalleAsiento debe = new DetalleAsiento();
        debe.setPlanCuenta(cuentaBanco);
        debe.setNumeroCuenta(cuentaBanco.getCuentaContable());
        debe.setNombreCuenta(cuentaBanco.getNombre());
        debe.setDescripcion("Cobro crédito " + cobro.getCodigo() + " - " + cobro.getTipoOperacion());
        debe.setValorDebe(cobro.getValor());
        debe.setValorHaber(0.0);
        lineas.add(debe);

        DetalleAsiento haber = new DetalleAsiento();
        haber.setPlanCuenta(lineaTransitoria.getPlanCuenta());
        haber.setNumeroCuenta(lineaTransitoria.getPlanCuenta().getCuentaContable());
        haber.setNombreCuenta(lineaTransitoria.getPlanCuenta().getNombre());
        haber.setDescripcion("Cobro crédito " + cobro.getCodigo() + " - cuenta transitoria");
        haber.setValorDebe(0.0);
        haber.setValorHaber(cobro.getValor());
        lineas.add(haber);

        // Fecha de AFECTACIÓN (ex-C6, contrato API-FECHA-AFECTACION-COBRO.md §1-§2): los tres
        // asientos del cobro se fechan con ella, nunca con cobro.getFecha() (la de pago real,
        // que sigue gobernando PGPR/EVPR/aportes y la clasificación de banda del definitivo).
        return asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, cobro.getFechaAfectacion(),
                observacionEnriquecida(cobro, null, "Cobro crédito " + cobro.getCodigo()
                        + " - registro pendiente de aprobación"
                        + (cobro.getObservacion() != null ? ": " + cobro.getObservacion() : "")),
                cobro.getUsuarioRegistro(), lineas, Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));
    }

    /**
     * Resuelve la línea de la cuenta TRANSITORIA (2.3.01.15.01) — plantilla alterno
     * {@link PlantillasCredito#COBRO_TRANSITORIO_PETRO} (19), auxiliar1 = 1.
     *
     * ⚠️ EXTRAÍDO A PROPÓSITO (2026-08-30, especificación CBCRASN2 §1; ampliado 2026-08-31
     * con el asiento de reparto): lo usan LOS TRES asientos de un cobro —
     * {@code generarAsientoTransitorio} (ASN1, al registrar), {@code generarAsientoReparto}
     * (CBCRASRP, al procesar) y {@code generarAsientoDefinitivo} (ASN2, al procesar) — el
     * MISMO método, nunca una resolución independiente por asiento. Si la cuenta se
     * resolviera por caminos distintos y difiriera aunque sea una vez, la transitoria
     * quedaría abierta por ese cobro para siempre, sin que nada lo detecte (el asiento igual
     * cuadraría). Que no puedan divergir importa más que que estén bien hoy. Nunca resolverla
     * con la plantilla de reparto (alterno 20, aux1=1) — ver el javadoc de
     * {@code ContabilizacionIndividualCreditoService#lineasReparto}.
     */
    private DetallePlantilla resolverLineaTransitoria(Long idEmpresa) throws Throwable {
        Long idPlantilla = plantillaService.codigoByAlterno(PlantillasCredito.COBRO_TRANSITORIO_PETRO,
                idEmpresa);
        if (idPlantilla == null) {
            throw new IncomeException("No existe la plantilla contable alterno "
                    + PlantillasCredito.COBRO_TRANSITORIO_PETRO + " para la empresa " + idEmpresa + ".");
        }
        DetallePlantilla lineaTransitoria = detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantilla, 1);
        if (lineaTransitoria == null || lineaTransitoria.getPlanCuenta() == null) {
            throw new IncomeException("La plantilla alterno " + PlantillasCredito.COBRO_TRANSITORIO_PETRO
                    + " no tiene la línea de la cuenta transitoria (2.3.01.15.01).");
        }
        return lineaTransitoria;
    }

    // =====================================================================
    // Asiento de REPARTO (paso 2, CBCRASRP, 2026-08-31) — tres asientos por cobro, decisión
    // del usuario. Entre el transitorio (paso 1) y el definitivo (paso 3, sin cambios):
    // D la MISMA cuenta transitoria (resolverLineaTransitoria, compartida con ASN1/ASN2) →
    // H las cuentas de activo que abrió el asiento ③ de apertura (1.4.05.05 aportes,
    // 1.4.05.10 préstamos) — mismo patrón que ya usa Petro
    // (CobroPetroContableServiceImpl.contabilizarReparto), MISMA implementación de las
    // líneas de activo vía ContabilizacionIndividualCreditoService#lineasReparto (no una
    // copia: dos asientos de reparto con código distinto divergen tarde o temprano).
    //
    // ⚠️ El monto es cobro.getValor() — lo que EFECTIVAMENTE pasó por la transitoria (el
    // depósito), NUNCA "el total cobrado" de la operación completa. La parte pagada con
    // APORTES CONSUMIDOS (precancelación/acuerdo mixtos) no toca la transitoria — nunca
    // entró por el banco — y ya tiene su propio cruce en el asiento 3
    // (lineasCruceAportesConsumidos, sin cambios). El invariante que esto preserva: LA
    // TRANSITORIA CIERRA EXACTAMENTE LO QUE ABRIÓ (§5.1 del plan de cierre contable). Si el
    // asiento 2 debitara más de lo que el asiento 1 acreditó, no neteraría — quedaría
    // sobre-debitada para siempre, y eso solo se descubre conciliando.
    // =====================================================================

    /**
     * Total depositado por aportes y por préstamos, SOLO lo depositado (nunca lo pagado con
     * aportes consumidos, que vive aparte) — compartido entre {@code generarAsientoReparto}
     * (2, su Haber) y {@code generarAsientoDefinitivo} (3, su Debe, desde 2026-08-31): las dos
     * mitades de la misma cuenta "por aplicar" tienen que salir de la MISMA suma, nunca de dos
     * cálculos independientes que puedan desalinearse.
     *
     * @return {@code [totalAportes, totalPrestamos]}
     */
    private double[] totalesAportesPrestamos(List<DetalleCobroCredito> detalles) {
        double totalAportes = 0.0;
        double totalPrestamos = 0.0;
        for (DetalleCobroCredito detalle : detalles) {
            double valor = nvl(detalle.getValor());
            if (detalle.getPrestamo() != null) {
                totalPrestamos += valor;
            } else if (detalle.getTipoAporte() != null) {
                totalAportes += valor;
            }
        }
        return new double[]{redondear(totalAportes), redondear(totalPrestamos)};
    }

    /**
     * Agrega cédula, nombre del partícipe y los préstamos del cobro a la observación de un
     * asiento — mismo formato en los tres asientos de un cobro, un solo lugar (2026-08-31,
     * pedido del usuario, aplicado primero al circuito de CBCR — condonación/devolución/Petro/
     * cierre de cartera arman su propia observación por separado y quedan afuera de este
     * cambio).
     *
     * <p><b>Consumido por CBCRASN2 y por TODA la ruta de cobros</b> (transitorio, reparto y
     * definitivo) — no solo por precancelación. Un cambio acá se ve en cualquier asiento nuevo
     * de cobro individual, incluidos los que generan otros procesos en paralelo sobre el mismo
     * préstamo (carga Petro, retroactivo de jubilados): tocar este método con eso corriendo es
     * a propósito no invasivo (agrega texto, no cambia montos ni cuentas), pero es la razón por
     * la que el alcance real de este cambio es más grande de lo que el nombre del método
     * sugiere.</p>
     *
     * <p><b>2026-09-04, corregido:</b> antes cortaba en el primer préstamo con {@code idAsoprep}
     * no nulo (un cobro múltiple o una precancelación con varios préstamos mostraba uno solo) y
     * dependía de {@code idAsoprep}, que es {@code null} en todo préstamo que no venga de Petro
     * (en ese caso no mostraba ninguno). Ahora lista TODOS los préstamos distintos del cobro,
     * con su código siempre, y el {@code idAsoprep} además cuando existe.</p>
     *
     * @param detalles Si viene {@code null} (como en {@code generarAsientoTransitorio}, que no
     *                 recibe la lista), se leen de la base con {@code selectByCobro} — un costo
     *                 aceptable porque el registro de un cobro no es una ruta de alto volumen.
     */
    private String observacionEnriquecida(CobroCredito cobro, List<DetalleCobroCredito> detalles, String base)
            throws Throwable {
        List<DetalleCobroCredito> lista = detalles != null
                ? detalles : detalleCobroCreditoDaoService.selectByCobro(cobro.getCodigo());

        StringBuilder obs = new StringBuilder(base);
        Entidad entidad = cobro.getEntidad();
        if (entidad != null) {
            obs.append(" | Cédula: ").append(entidad.getNumeroIdentificacion() != null
                    ? entidad.getNumeroIdentificacion() : "-");
            obs.append(" | Nombre: ").append(entidad.getRazonSocial() != null
                    ? entidad.getRazonSocial() : "-");
        }
        if (lista != null) {
            List<Long> prestamosListados = new ArrayList<>();
            for (DetalleCobroCredito detalle : lista) {
                Prestamo prestamo = detalle.getPrestamo();
                if (prestamo == null || prestamo.getCodigo() == null
                        || prestamosListados.contains(prestamo.getCodigo())) {
                    continue;
                }
                prestamosListados.add(prestamo.getCodigo());
                obs.append(" | Préstamo: ").append(prestamo.getCodigo());
                if (prestamo.getIdAsoprep() != null) {
                    obs.append(" (idAsoprep: ").append(prestamo.getIdAsoprep()).append(")");
                }
            }
        }

        String resultado = obs.toString();
        // ASNTOBSR admite 2000 caracteres (verificado en com.saa.model.cnt.Asiento) — tope
        // defensivo: nunca asumir que la observación base más esto no va a crecer más que eso.
        // Con varios préstamos se llega mucho antes que antes de este cambio (2026-09-04) — el
        // recorte sigue siendo la última línea de defensa, no algo que dejó de hacer falta.
        if (resultado.length() > 2000) {
            resultado = resultado.substring(0, 1997) + "...";
        }
        return resultado;
    }

    /**
     * Capital de cuotas posteriores al corte del período abierto que este cobro cancela — el
     * tramo que la apertura mensual NUNCA abrió, y que por eso los asientos 2 y 3 NO deben
     * cerrar contra la cuenta de apertura (2.3.02.10). Compartido entre
     * {@code generarAsientoReparto} y {@code generarAsientoDefinitivo}: las dos restas tienen
     * que salir del MISMO número, calculado UNA sola vez acá, nunca de dos cálculos
     * independientes que puedan desalinearse (2026-09-05, ver
     * {@code docs/logica-negocio/crd/DISENO-CIERRE-APERTURA-SOLO-LO-ABIERTO.md}).
     *
     * <p>Da igual si el tramo futuro se pagó con dinero o con cruce de valores — decisión del
     * usuario: lo que decide es QUÉ se pagó, no CÓMO. Por eso este método mira
     * {@code capitalFuturoPosteriorACorte} sobre los {@code PagoPrestamo} de cada préstamo del
     * cobro, sin importar el tipo de operación del cobro en sí.</p>
     *
     * <p><b>2026-09-05, corregido — la corrida que ABRE un mes vive registrada bajo el mes
     * ANTERIOR (el que cerró).</b> {@code CierreCarteraServiceImpl.ejecutar} graba
     * {@code corrida.anio/mes} como el período que CIERRA (solicitud.getAnio()/getMes()), pero
     * la apertura que ese mismo proceso genera (sub-proceso ③) corresponde al mes SIGUIENTE
     * (`fechaProceso`, el 01 del mes que se abre). Buscar la corrida viva del mes DEL COBRO con
     * {@code selectVivaByPeriodo} nunca la encuentra — hay que buscar la última corrida
     * EJECUTADA ANTES del mes del cobro con {@code selectUltimaEjecutadaAntesDe} (ya resuelve
     * el cruce de año, no reimplementar) y sacar el corte de {@code getFechaProceso()} (el 01
     * del mes abierto), NUNCA de {@code getFechaCorte()} (el 31 del mes anterior, que es el
     * corte del CIERRE, no de la apertura) ni del mes del cobro (dos formas de derivar el mismo
     * dato es la trampa que este proyecto viene pagando caro).</p>
     *
     * <p><b>Sin corrida ejecutada previa: 0.0, con traza.</b> No se bloquea el cobro — los dos
     * asientos se comportan exactamente como hoy, con el total completo, porque sin período
     * abierto no hay apertura que cerrar de más (§5.1 de la especificación).</p>
     */
    private FuturoBruto calcularCapitalFuturoBrutoDelCobro(CobroCredito cobro, List<DetalleCobroCredito> detalles)
            throws Throwable {
        Long idEmpresa = derivarEmpresaCobro(cobro);
        Long anio = Long.valueOf(cobro.getFecha().getYear());
        Long mes = Long.valueOf(cobro.getFecha().getMonthValue());
        // La corrida que abrió el mes del cobro es la que se EJECUTÓ el mes anterior (la que lo
        // cerró) — nunca la "corrida viva del mes del cobro", que no existe para esto.
        CorridaCierreCartera corrida = corridaCierreCarteraDaoService.selectUltimaEjecutadaAntesDe(idEmpresa, anio,
                mes);
        if (corrida == null || corrida.getFechaProceso() == null) {
            System.out.println("CobroCreditoService.calcularCapitalFuturoDelCobro - cobro " + cobro.getCodigo()
                    + ": no se encontró la corrida de cierre de cartera que abrió " + mes + "/" + anio
                    + " en empresa " + idEmpresa + "; los asientos 2 y 3 cierran la apertura por el total, sin"
                    + " partir.");
            return new FuturoBruto(false, 0.0);
        }
        // fechaProceso es el 01 del mes que esa corrida abrió; el corte de ESA apertura es su
        // último día — NUNCA corrida.getFechaCorte() (eso es el corte del CIERRE del mes
        // anterior, un mes antes de lo que corresponde).
        LocalDate fechaProceso = corrida.getFechaProceso();
        LocalDate fechaCorteApertura = fechaProceso.withDayOfMonth(fechaProceso.lengthOfMonth());

        double capitalFuturo = 0.0;
        for (DetalleCobroCredito detalle : detalles) {
            if (detalle.getPrestamo() == null || detalle.getEventoPrestamo() == null) {
                continue;
            }
            List<PagoPrestamo> pagos = pagoPrestamoDaoService.selectByEvento(detalle.getEventoPrestamo().getCodigo());
            capitalFuturo += contabilizacionIndividualCreditoService.capitalFuturoPosteriorACorte(
                    pagos, fechaCorteApertura, "Cobro " + cobro.getCodigo());
        }
        return new FuturoBruto(true, redondear(capitalFuturo));
    }

    /**
     * Capital futuro bruto del cobro + si había corrida de apertura. Se separan a propósito:
     * {@code valor == 0} es ambiguo (sin corrida = no hay apertura que cerrar; con corrida y sin
     * capital futuro = los aportes pagaron solo lo abierto) y el tramo de AA10 se decide distinto.
     */
    private static final class FuturoBruto {
        private final boolean hayCorrida;
        private final double valor;

        private FuturoBruto(boolean hayCorrida, double valor) {
            this.hayCorrida = hayCorrida;
            this.valor = valor;
        }
    }

    /** Resultado de {@link #calcularCapitalFuturoDelCobro}: los números que comparten los asientos 2 y 3. */
    private static final class CapitalFuturoCobro {
        /** Capital futuro que NO cubrieron los aportes (AA9): lo que reparto y definitivo restan. */
        private final double efectivo;
        /** Tramo abierto pagado con aportes (AA10): Σ aportes − capital futuro, si es positivo. */
        private final double tramoAbiertoPagadoConAportes;

        private CapitalFuturoCobro(double efectivo, double tramoAbiertoPagadoConAportes) {
            this.efectivo = efectivo;
            this.tramoAbiertoPagadoConAportes = tramoAbiertoPagadoConAportes;
        }
    }

    /**
     * Σ de los aportes CONSUMIDOS (CRD.DAPR) de una línea del cobro; 0 si no tiene o si la línea no
     * es de préstamo. Solo PRECANCELACION y ABONO_CAPITAL pueden tenerlos.
     */
    private double totalAportesDeLinea(DetalleCobroCredito linea) throws Throwable {
        if (linea == null || linea.getPrestamo() == null) {
            return 0.0;
        }
        double total = 0.0;
        for (DetalleAportePrecancelacion consumido
                : detalleAportePrecancelacionDaoService.selectByDetalleCobro(linea.getCodigo())) {
            total += nvl(consumido.getValor());
        }
        return redondear(total);
    }

    /**
     * AA9 (2026-10-12, DISENO-ABONO-CAPITAL-CON-APORTES.md §4.2): el capital futuro que se
     * descuenta del reparto y del definitivo es el que NO cubrieron los aportes:
     * {@code efectivo = max(0, capitalFuturoBruto − Σ DAPR del cobro)}. Sin esto, en un abono (o
     * precancelación) mixto el Debe del reparto ({@code cobro.valor − capitalFuturo}, con
     * {@code cobro.valor} = solo el depósito) sale negativo y el cuadre lo rechaza. Se calcula UNA
     * sola vez acá para que los dos asientos sigan saliendo del mismo número. Con 100% depósito
     * (Σ DAPR = 0) es idéntico al cálculo de antes.
     *
     * <p>AA10: si los aportes superan al capital futuro bruto, el tramo
     * {@code Σ DAPR − capitalFuturoBruto} pagó parte de lo que estaba abierto en la apertura y el
     * reparto (que solo mueve el depósito) no lo puede cerrar; lo cierra el asiento definitivo.</p>
     */
    private CapitalFuturoCobro calcularCapitalFuturoDelCobro(CobroCredito cobro, List<DetalleCobroCredito> detalles)
            throws Throwable {
        FuturoBruto futuroBruto = calcularCapitalFuturoBrutoDelCobro(cobro, detalles);
        double bruto = futuroBruto.valor;
        double aportes = 0.0;
        for (DetalleCobroCredito detalle : detalles) {
            aportes += totalAportesDeLinea(detalle);
        }
        aportes = redondear(aportes);
        // Fallecimiento (§6.1): el faltante a la cuenta por cobrar a los herederos tampoco es depósito; se imputa al capital futuro igual que los aportes.
        double porCobrar = 0.0;
        for (DetalleCobroCredito detalle : detalles) {
            porCobrar += nvl(detalle.getValorPorCobrar());
        }
        porCobrar = redondear(porCobrar);
        if (aportes <= 0.0 && porCobrar <= 0.0) {
            return new CapitalFuturoCobro(bruto, 0.0);
        }
        double efectivo = com.saa.ejb.crd.service.ReglaPrecancelacionPorCobrar.capitalFuturoEfectivo(bruto, aportes, porCobrar);
        // Sin corrida previa no hay apertura que cerrar, tampoco por el tramo de los aportes
        // (mismo criterio que agregaCierreAperturaCaminoDirecto). CON corrida, el tramo es
        // max(0, aportes − bruto) también cuando bruto = 0 (no queda capital futuro: los aportes
        // pagaron solo lo abierto, y toda esa parte hay que cerrarla).
        double tramo = com.saa.ejb.crd.service.ReglaPrecancelacionPorCobrar.tramoAbiertoSinDeposito(bruto, aportes, porCobrar, futuroBruto.hayCorrida);
        System.out.println("CobroCreditoService.calcularCapitalFuturoDelCobro - cobro " + cobro.getCodigo()
                + ": capital futuro bruto $" + bruto + ", aportes consumidos $" + aportes
                + " → capital futuro efectivo $" + efectivo + ", tramo abierto pagado con aportes $" + tramo);
        return new CapitalFuturoCobro(efectivo, tramo);
    }

    private Asiento generarAsientoReparto(CobroCredito cobro, List<DetalleCobroCredito> detalles,
            double capitalFuturo, double devolucion) throws Throwable {
        Long idEmpresa = derivarEmpresaCobro(cobro);
        DetallePlantilla lineaTransitoria = resolverLineaTransitoria(idEmpresa);

        // Reparto entre aportes/préstamos SOLO de lo depositado — cada línea de detalle es
        // préstamo (depósito a un préstamo) o aporte (depósito a la cuenta de aportes,
        // REGISTRO_APORTE/COBRO_MIXTO); linea.getValor() nunca incluye lo pagado con aportes
        // consumidos (eso vive aparte, en DetalleAportePrecancelacion/
        // DetalleAporteAcuerdoCondonacion, y no entra acá).
        //
        // capitalFuturo (2026-09-05) se resta SOLO del lado préstamos, nunca de aportes: es
        // capital que la apertura mensual nunca abrió (vence después del corte del período
        // abierto), así que este asiento no debe cerrar la cuenta de apertura (2.3.02.10) por
        // ese tramo — se resta acá y también del Debe a la transitoria, para que las dos
        // patas de este asiento sigan cuadrando entre sí. El asiento 3 (generarAsientoDefinitivo)
        // se encarga de dejar ese tramo pendiente en la transitoria. Ver
        // docs/logica-negocio/crd/DISENO-CIERRE-APERTURA-SOLO-LO-ABIERTO.md §4.
        double[] totales = totalesAportesPrestamos(detalles);
        double totalAportes = totales[0];
        double totalPrestamosCerrado = redondear(totales[1] - capitalFuturo);

        Long idPlantillaReparto = contabilizacionIndividualCreditoService.resolverPlantillaReparto(idEmpresa);

        List<DetalleAsiento> lineas = new ArrayList<>();
        DetalleAsiento debe = new DetalleAsiento();
        debe.setPlanCuenta(lineaTransitoria.getPlanCuenta());
        debe.setNumeroCuenta(lineaTransitoria.getPlanCuenta().getCuentaContable());
        debe.setNombreCuenta(lineaTransitoria.getPlanCuenta().getNombre());
        debe.setDescripcion("Cobro crédito " + cobro.getCodigo() + " - reparto - cuenta transitoria");
        // Destino elegible del excedente: lo que se devuelve no se reparte a aportes ni préstamos, así que no entra al debe de la
        // transitoria en el reparto (el definitivo la debita por la devolución). Sin devolución, devolucion = 0: idéntico a siempre.
        debe.setValorDebe(redondear(cobro.getValor() - capitalFuturo - devolucion));
        debe.setValorHaber(0.0);
        lineas.add(debe);
        lineas.addAll(contabilizacionIndividualCreditoService.lineasReparto(idPlantillaReparto, totalAportes,
                totalPrestamosCerrado, "Cobro crédito " + cobro.getCodigo() + " - reparto"));
        // D-024 (28-oct-2026): si el reparto acredita 1.4.05.05 / 1.4.05.10 por más de lo abierto
        // en el mes, las líneas que abren la diferencia (D por cobrar / H por aplicar) van en
        // este MISMO asiento: el reverso del cobro anula el reparto y con él el complemento.
        // D-032 (29-oct-2026): lo que el reparto acredita a 1.4.05.10 se reparte entre los préstamos del
        // cobro por el valor de cada línea, la misma regla con que el cierre lee después este asiento.
        lineas.addAll(contabilizacionIndividualCreditoService.complementoApertura(idEmpresa,
                cobro.getFechaAfectacion(), lineas, "cobro " + cobro.getCodigo(),
                contabilizacionIndividualCreditoService.repartePorLineasDePrestamo(detalles, totalPrestamosCerrado),
                0.0, null).getLineas());

        // Cuadre explícito, no asumido: si la plantilla de reparto tuviera el movimiento
        // configurado al revés de lo que espera Petro, esto lo revienta acá en vez de dejar
        // pasar un asiento invertido.
        double totalDebe = 0.0;
        double totalHaber = 0.0;
        for (DetalleAsiento linea : lineas) {
            totalDebe += nvl(linea.getValorDebe());
            totalHaber += nvl(linea.getValorHaber());
        }
        if (Math.abs(redondear(totalDebe - totalHaber)) > TOLERANCIA_CUADRE) {
            throw new IncomeException("El asiento de reparto del cobro " + cobro.getCodigo()
                    + " no cuadra: DEBE $" + redondear(totalDebe) + " vs HABER $" + redondear(totalHaber)
                    + ". No se genera un asiento desbalanceado.");
        }

        return asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, cobro.getFechaAfectacion(),
                observacionEnriquecida(cobro, detalles, "Cobro crédito " + cobro.getCodigo() + " - reparto"
                        + (cobro.getObservacion() != null ? ": " + cobro.getObservacion() : "")),
                cobro.getUsuarioProceso(), lineas, Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));
    }

    private double redondear(double valor) {
        return Math.round(valor * 100.0) / 100.0;
    }

    // =====================================================================
    // Asiento DEFINITIVO (paso 3, CBCRASN2) — docs/logica-negocio/crd/ESPECIFICACION-CBCRASN2.md
    //
    // Cierra la transitoria que abrió generarAsientoTransitorio (ASN1): D la MISMA cuenta
    // transitoria (resuelta por resolverLineaTransitoria, compartido con ASN1 — nunca dos
    // resoluciones independientes) → H las cuentas que la operación efectivamente liquidó.
    //
    // ⚠️ ALTERNATIVA, NO COMPLEMENTO, a los hooks de ContabilidadPrestamoService.
    //
    // Actualizado 2026-08-31 (circuito de cobros con aportes, decisión del usuario): ya existe
    // el discriminador. contabilizarPagoConAportes y contabilizarPrecancelacion generan asiento
    // SOLO cuando ContextoPago.idCobroCredito viene null (llamada directa, sin depósito) — con
    // valor, la llamada nació de este procesarCobro, que ya genera CBCRASN2 por la misma plata,
    // y esos dos hooks devuelven null sin tocar nada. precancelar() setea idCobroCredito desde
    // SolicitudPrecancelacion.idCobroCredito, que este método pone explícitamente más abajo
    // (nunca lo manda el cliente). contabilizarPagoCuota y contabilizarAbonoCapital TODAVÍA no
    // tienen ese discriminador — siguen devolviendo null a propósito; llenarlos sin agregarles
    // el mismo idCobroCredito duplicaría el asiento exactamente como describía este comentario.
    // =====================================================================

    private Asiento generarAsientoDefinitivo(CobroCredito cobro, List<DetalleCobroCredito> detalles,
            double capitalFuturo, double tramoAbiertoPagadoConAportes, double devolucion,
            DetallePlantilla lineaDevolucion) throws Throwable {
        Long idEmpresa = derivarEmpresaCobro(cobro);
        Long idPlantillaAplicacion = contabilizacionIndividualCreditoService.resolverPlantillaAplicacion(idEmpresa);
        LocalDate fechaCorte = cobro.getFecha();
        String tipoOperacion = cobro.getTipoOperacion();

        List<DetalleAsiento> haber = new ArrayList<>();
        for (DetalleCobroCredito detalle : detalles) {
            if (detalle.getPrestamo() != null && detalle.getEventoPrestamo() != null) {
                haber.addAll(haberDesdeEvento(detalle.getEventoPrestamo().getCodigo(), idEmpresa,
                        idPlantillaAplicacion, fechaCorte, "Cobro " + cobro.getCodigo(), cobro.getUsuarioProceso()));
            } else if (detalle.getTipoAporte() != null) {
                double valorAporte = detalle.getPagoAporte() != null && detalle.getPagoAporte().getValor() != null
                        ? detalle.getPagoAporte().getValor() : nvl(detalle.getValor());
                if (valorAporte > 0.0) {
                    haber.add(contabilizacionIndividualCreditoService.lineaAporteRegistrado(idPlantillaAplicacion,
                            detalle.getTipoAporte().getCodigo(), valorAporte,
                            "Cobro " + cobro.getCodigo()));
                }
            }
            // La mitad de aportes CONSUMIDOS (precancelación mixta / acuerdo mixto, §5 de la
            // especificación) se agrega más abajo, por línea, para no perder la referencia a
            // linea.getCodigo()/getAcuerdoCondonacion() en DAPR/DAAP.
            // ABONO_CAPITAL mixto (2026-10-12): mismo cruce que la precancelación mixta.
            if (CrdTipoOperacionCobro.PRECANCELACION.equals(tipoOperacion)
                    || CrdTipoOperacionCobro.ABONO_CAPITAL.equals(tipoOperacion)) {
                List<DetalleAportePrecancelacion> consumidos =
                        detalleAportePrecancelacionDaoService.selectByDetalleCobro(detalle.getCodigo());
                if (!consumidos.isEmpty()) {
                    List<DesgloseAporte> desglose = new ArrayList<>();
                    for (DetalleAportePrecancelacion consumido : consumidos) {
                        DesgloseAporte renglon = new DesgloseAporte();
                        renglon.setIdTipoAporte(consumido.getTipoAporte().getCodigo());
                        renglon.setValor(consumido.getValor());
                        desglose.add(renglon);
                    }
                    haber.addAll(contabilizacionIndividualCreditoService.lineasCruceAportesConsumidos(
                            idPlantillaAplicacion, desglose, "Cobro " + cobro.getCodigo()));
                }
                // Fallecimiento (§6.1): el faltante sin dinero va al DEBE de la cuenta por cobrar a los herederos (plantilla de aplicación, aux1 89); sin su línea o su
                // cuenta, ni se arma el asiento (nunca una cuenta inventada). Resta del haber neto igual que los aportes consumidos.
                double porCobrarLinea = redondear(nvl(detalle.getValorPorCobrar()));
                if (porCobrarLinea > 0.0 && CrdTipoOperacionCobro.PRECANCELACION.equals(tipoOperacion)) {
                    DetallePlantilla lineaPorCobrar = detallePlantillaDaoService.selectByPlantillaYAuxiliar(idPlantillaAplicacion,
                            CrdLineaAsiento.CUENTA_POR_COBRAR_HEREDEROS);
                    if (lineaPorCobrar == null || lineaPorCobrar.getPlanCuenta() == null) {
                        throw new IncomeException("LINEA_CUENTA_POR_COBRAR_NO_CONFIGURADA: la línea de la cuenta por cobrar a los herederos (aux1="
                                + CrdLineaAsiento.CUENTA_POR_COBRAR_HEREDEROS + ") de la plantilla de aplicación no existe o no tiene cuenta (semilla 434); el cobro "
                                + cobro.getCodigo() + " no se puede contabilizar.");
                    }
                    DetalleAsiento debePorCobrar = new DetalleAsiento();
                    debePorCobrar.setPlanCuenta(lineaPorCobrar.getPlanCuenta());
                    debePorCobrar.setNumeroCuenta(lineaPorCobrar.getPlanCuenta().getCuentaContable());
                    debePorCobrar.setNombreCuenta(lineaPorCobrar.getPlanCuenta().getNombre());
                    debePorCobrar.setDescripcion("Cobro " + cobro.getCodigo() + " - faltante a la cuenta por cobrar a los herederos");
                    debePorCobrar.setValorDebe(porCobrarLinea);
                    debePorCobrar.setValorHaber(0.0);
                    haber.add(debePorCobrar);
                }
            } else if (CrdTipoOperacionCobro.ACUERDO_CONDONACION.equals(tipoOperacion)
                    && detalle.getAcuerdoCondonacion() != null) {
                // Acuerdo MIXTO (depósito + aportes): el 100%-aportes nunca llega acá — no
                // genera CBCR, su cruce lo genera aplicarAcuerdo directamente (ver su
                // javadoc). Acá solo el caso con parte de depósito, donde SÍ hay CBCRASN2.
                List<DetalleAporteAcuerdoCondonacion> consumidos = detalleAporteAcuerdoCondonacionDaoService
                        .selectByAcuerdo(detalle.getAcuerdoCondonacion().getCodigo());
                if (!consumidos.isEmpty()) {
                    List<DesgloseAporte> desglose = new ArrayList<>();
                    for (DetalleAporteAcuerdoCondonacion consumido : consumidos) {
                        DesgloseAporte renglon = new DesgloseAporte();
                        renglon.setIdTipoAporte(consumido.getTipoAporte().getCodigo());
                        renglon.setValor(consumido.getValor());
                        desglose.add(renglon);
                    }
                    haber.addAll(contabilizacionIndividualCreditoService.lineasCruceAportesConsumidos(
                            idPlantillaAplicacion, desglose, "Cobro " + cobro.getCodigo()));
                }
            }
        }

        if (haber.isEmpty()) {
            throw new IncomeException("El cobro " + cobro.getCodigo() + " no generó ninguna línea"
                    + " de haber para el asiento definitivo; no se puede contabilizar.");
        }
        // Destino elegible del excedente: H a la línea 61 (pasivo de devolución al partícipe), FORZADA al haber.
        if (devolucion > 0.0) {
            if (lineaDevolucion == null || lineaDevolucion.getPlanCuenta() == null) {
                throw new IncomeException("LINEA_DEVOLUCION_NO_CONFIGURADA: La línea de devolución al partícipe (aux1=" + CrdLineaAsiento.DEVOLUCION_DESCUENTO_PARTICIPE
                        + ") de la plantilla de aplicación no existe o no tiene cuenta; el cobro " + cobro.getCodigo() + " no se puede contabilizar.");
            }
            DetalleAsiento haberDevolucion = new DetalleAsiento();
            haberDevolucion.setPlanCuenta(lineaDevolucion.getPlanCuenta());
            haberDevolucion.setNumeroCuenta(lineaDevolucion.getPlanCuenta().getCuentaContable());
            haberDevolucion.setNombreCuenta(lineaDevolucion.getPlanCuenta().getNombre());
            haberDevolucion.setDescripcion("Cobro crédito " + cobro.getCodigo() + " - devolución al partícipe del excedente");
            haberDevolucion.setValorDebe(0.0);
            haberDevolucion.setValorHaber(redondear(devolucion));
            haber.add(haberDevolucion);
        }

        double totalHaber = 0.0;
        for (DetalleAsiento linea : haber) {
            totalHaber += nvl(linea.getValorHaber()) - nvl(linea.getValorDebe());
        }
        totalHaber = redondear(totalHaber);

        // Debe: "aportes/préstamos por aplicar" — 2026-08-31, corrección: antes volvía a
        // debitar la cuenta transitoria (resolverLineaTransitoria), pero el asiento de reparto
        // (2) ya la cerró ENTERA (D transitoria → H por-aplicar, por el total del cobro) —
        // debitarla OTRA VEZ acá la dejaba en -cobro.getValor() en vez de en cero. El asiento 3
        // tiene que cerrar lo que el 2 dejó abierto: debita las MISMAS cuentas "por aplicar"
        // que apertura (③, cierre de cartera) y la aplicación de Petro ya usan
        // (CrdLineaAsiento.APORTES_POR_APLICAR/PRESTAMOS_POR_APLICAR, catálogo semántico — NO
        // la plantilla posicional del reparto).
        //
        // 2026-09-05, DISENO-CIERRE-APERTURA-SOLO-LO-ABIERTO.md: el motivo de arriba sigue
        // siendo válido, pero ahora el asiento 2 YA NO cierra la transitoria entera — le resta
        // capitalFuturo (ver generarAsientoReparto). Por eso acá el Debe "por aplicar" también
        // resta capitalFuturo del lado préstamos (mismo total que dejó cerrado el 2, nunca un
        // cálculo aparte), y SE AGREGA una línea de Debe a la transitoria por ESE capitalFuturo
        // — no es el defecto que corrigió el comentario de arriba: aquella vez se debitaba la
        // transitoria por el TOTAL cuando el asiento 2 ya la había cerrado entera; acá se debita
        // solo por el TRAMO que el asiento 2 dejó a propósito sin cerrar. Las bandas (Haber,
        // más abajo) siguen recibiendo el TOTAL sin partir — el capital futuro SÍ se cobró,
        // solo que no contra la cuenta de apertura.
        double[] totales = totalesAportesPrestamos(detalles);
        double totalPrestamosCerrado = redondear(totales[1] - capitalFuturo);
        List<DetalleAsiento> debe = contabilizacionIndividualCreditoService.lineasAplicacionPorAplicar(
                idPlantillaAplicacion, totales[0], totalPrestamosCerrado, "Cobro crédito " + cobro.getCodigo());
        if (debe.isEmpty() && capitalFuturo <= 0.0) {
            throw new IncomeException("El cobro " + cobro.getCodigo() + " no generó ninguna línea de"
                    + " aportes/préstamos por aplicar para el Debe del asiento definitivo; no se puede"
                    + " contabilizar.");
        }

        if (capitalFuturo > 0.0) {
            DetallePlantilla lineaTransitoriaFuturo = resolverLineaTransitoria(idEmpresa);
            boolean movimientoDeclaradoDebe = lineaTransitoriaFuturo.getMovimiento() != null
                    && lineaTransitoriaFuturo.getMovimiento().longValue() == MovimientoCuentaPlantilla.DEBE;
            // ⚠️ Esta línea va SIEMPRE al Debe, IGNORANDO lo que acabamos de leer arriba. La
            // plantilla de la transitoria (alterno COBRO_TRANSITORIO_PETRO, aux1=1) está
            // declarada HABER (movimientoDeclaradoDebe = false es lo esperado acá) porque esa
            // configuración es correcta para su uso normal: el asiento 1 la acredita cuando
            // RECIBE el depósito. Esta línea tiene un sentido fijo por diseño, distinto del
            // normal: es lo que deja pendiente de cerrar el capital futuro que el asiento 2 no
            // tocó (DISENO-CIERRE-APERTURA-SOLO-LO-ABIERTO.md §4). No es un defecto que
            // movimientoDeclaradoDebe dé false — es la razón por la que este Debe se fuerza en
            // vez de leerse tal cual.
            System.out.println("CobroCreditoService.generarAsientoDefinitivo - cobro " + cobro.getCodigo()
                    + ": línea de transitoria por capital futuro forzada a Debe (plantilla la declara "
                    + (movimientoDeclaradoDebe ? "DEBE" : "HABER") + " para su uso normal).");
            DetalleAsiento debeTransitoriaFuturo = new DetalleAsiento();
            debeTransitoriaFuturo.setPlanCuenta(lineaTransitoriaFuturo.getPlanCuenta());
            debeTransitoriaFuturo.setNumeroCuenta(lineaTransitoriaFuturo.getPlanCuenta().getCuentaContable());
            debeTransitoriaFuturo.setNombreCuenta(lineaTransitoriaFuturo.getPlanCuenta().getNombre());
            debeTransitoriaFuturo.setDescripcion("Cobro crédito " + cobro.getCodigo()
                    + " - capital futuro no cerrado contra la cuenta de apertura");
            debeTransitoriaFuturo.setValorDebe(redondear(capitalFuturo));
            debeTransitoriaFuturo.setValorHaber(0.0);
            debe.add(debeTransitoriaFuturo);
        }

        // Destino elegible del excedente: D a la MISMA transitoria por lo devuelto, FORZADA al debe (igual que el capital futuro: la
        // plantilla la declara HABER para su uso normal). El ASN1 la acreditó por el total; el reparto la debitó por lo aplicado y
        // esta línea la debita por lo devuelto: queda en cero.
        if (devolucion > 0.0) {
            DetallePlantilla lineaTransitoriaDevolucion = resolverLineaTransitoria(idEmpresa);
            DetalleAsiento debeTransitoriaDevolucion = new DetalleAsiento();
            debeTransitoriaDevolucion.setPlanCuenta(lineaTransitoriaDevolucion.getPlanCuenta());
            debeTransitoriaDevolucion.setNumeroCuenta(lineaTransitoriaDevolucion.getPlanCuenta().getCuentaContable());
            debeTransitoriaDevolucion.setNombreCuenta(lineaTransitoriaDevolucion.getPlanCuenta().getNombre());
            debeTransitoriaDevolucion.setDescripcion("Cobro crédito " + cobro.getCodigo() + " - devolución del excedente (cuenta transitoria)");
            debeTransitoriaDevolucion.setValorDebe(redondear(devolucion));
            debeTransitoriaDevolucion.setValorHaber(0.0);
            debe.add(debeTransitoriaDevolucion);
        }

        // AA10: el tramo abierto que se pagó con aportes (Σ aportes > capital futuro) lo cierra el
        // definitivo con las mismas dos líneas del camino directo (D 2.3.02.10 / H 1.4.05.10),
        // resueltas por ContabilidadPrestamoService#lineasCierreApertura — una sola copia de la
        // resolución de cuentas. Las dos líneas se netean entre sí (autobalanceadas), así que el
        // cuadre por construcción de más abajo no cambia.
        List<DetalleAsiento> lineasCierreTramoAportes = new ArrayList<>();
        if (tramoAbiertoPagadoConAportes > 0.0) {
            lineasCierreTramoAportes.addAll(contabilidadPrestamoService.lineasCierreApertura(idEmpresa,
                    tramoAbiertoPagadoConAportes, "cobro " + cobro.getCodigo() + " (tramo pagado con aportes)"));
            // D-024: el cierre del tramo acredita 1.4.05.10; si supera lo abierto en el mes, se
            // abre la diferencia en este mismo asiento (líneas autobalanceadas: no tocan el cuadre).
            lineasCierreTramoAportes.addAll(contabilizacionIndividualCreditoService.complementoApertura(idEmpresa,
                    cobro.getFechaAfectacion(), lineasCierreTramoAportes,
                    "cobro " + cobro.getCodigo() + " (tramo pagado con aportes)",
                    contabilizacionIndividualCreditoService.repartePorLineasDePrestamo(detalles,
                            tramoAbiertoPagadoConAportes), 0.0, null).getLineas());
        }

        // Lote 1b (C27b): las cuotas que la precancelación pasó a 7 (precancelar() las cierra con la fecha del cobro:
        // solicitud.setFecha(cobro.getFecha())) y cuyo mes ya devengó el cierre reversan su devengo, D ingreso /
        // H interés por cobrar, dentro de ESTE asiento, para que reversar el cobro lo anule. Autobalanceadas: no
        // tocan el cuadre de arriba. Vacío si el devengo completo no está activo.
        List<DetalleAsiento> lineasReversoDevengo = new ArrayList<>();
        List<com.saa.ejb.crd.service.dto.ResultadoReversoMora> reversosMora = new ArrayList<>();
        List<com.saa.ejb.crd.service.dto.ResultadoReversoDevengo> reversosDevengoInteres = new ArrayList<>();
        for (DetalleCobroCredito detalle : detalles) {
            if (detalle.getPrestamo() != null && detalle.getEventoPrestamo() != null
                    && ProcesoPagoPrestamoService.TIPO_PRECANCELACION.equals(detalle.getEventoPrestamo().getTipoOperacion())) {
                com.saa.ejb.crd.service.dto.ResultadoReversoDevengo reversoDevengoDelPrestamo = devengoCompletoService.calcularReversoCuotasCanceladas(idEmpresa,
                        detalle.getPrestamo(), cobro.getFecha(), "Cobro " + cobro.getCodigo(), detalle.getEventoPrestamo().getCodigo());
                lineasReversoDevengo.addAll(reversoDevengoDelPrestamo.getLineas());
                reversosDevengoInteres.add(reversoDevengoDelPrestamo);
                // Lote 15 (D-195): reverso de la mora devengada y no cobrada del préstamo cancelado (sus pagos ya están grabados).
                com.saa.ejb.crd.service.dto.ResultadoReversoMora reversoMoraDelPrestamo = reversoMoraCancelacionService.calcular(
                        idEmpresa, detalle.getPrestamo(), cobro.getFecha(), pagoPrestamoDaoService.selectByEvento(
                                detalle.getEventoPrestamo().getCodigo()), 0.0,
                        com.saa.ejb.crd.service.ReversoMoraCancelacionService.ORIGEN_EVENTO,
                        detalle.getEventoPrestamo().getCodigo(), "Cobro " + cobro.getCodigo());
                lineasReversoDevengo.addAll(reversoMoraDelPrestamo.getLineas());
                reversosMora.add(reversoMoraDelPrestamo);
            }
        }

        List<DetalleAsiento> lineas = new ArrayList<>();
        lineas.addAll(debe);
        lineas.addAll(haber);
        lineas.addAll(lineasCierreTramoAportes);
        lineas.addAll(lineasReversoDevengo);

        // Cuadre por construcción: D = suma de "por aplicar" (totales[0]+totalPrestamosCerrado,
        // lo mismo que acreditó el asiento de reparto) MÁS la línea de transitoria por
        // capitalFuturo — entre las dos, D vuelve a sumar el total completo del cobro, que es
        // lo que tiene que igualar al H de las líneas armadas más abajo (bandas por el TOTAL).
        // Si no cuadran, algo quedó mal clasificado — fallar acá es más seguro que ajustar la
        // diferencia con una línea de cuadre, porque "cuadra" no prueba que la clasificación
        // sea correcta (§7 de la especificación): un ajuste de centavos escondería
        // precisamente ese tipo de error.
        double totalDebe = 0.0;
        for (DetalleAsiento linea : debe) {
            totalDebe += nvl(linea.getValorDebe()) - nvl(linea.getValorHaber());
        }
        totalDebe = redondear(totalDebe);
        double diferencia = redondear(totalDebe - totalHaber);
        if (Math.abs(diferencia) > TOLERANCIA_CUADRE) {
            throw new IncomeException("El asiento definitivo del cobro " + cobro.getCodigo()
                    + " no cuadra: por aplicar $" + totalDebe + " vs. clasificado $" + totalHaber
                    + " (diferencia $" + diferencia + "). No se genera un asiento desbalanceado.");
        }
        // Destino elegible del excedente: con devolución, cuadre explícito de TODAS las líneas que se graban (como en el reparto).
        // Sin devolución no se agrega ningún control nuevo: el asiento sale idéntico a siempre.
        if (devolucion > 0.0) {
            double sumaDebe = 0.0;
            double sumaHaber = 0.0;
            for (DetalleAsiento linea : lineas) {
                sumaDebe += nvl(linea.getValorDebe());
                sumaHaber += nvl(linea.getValorHaber());
            }
            if (Math.abs(redondear(sumaDebe - sumaHaber)) > TOLERANCIA_CUADRE) {
                throw new IncomeException("El asiento definitivo del cobro " + cobro.getCodigo() + " con devolución no cuadra: DEBE $"
                        + redondear(sumaDebe) + " vs HABER $" + redondear(sumaHaber) + ". No se genera un asiento desbalanceado.");
            }
        }

        // El asiento se fecha con la de AFECTACIÓN; fechaCorte (cobro.getFecha(), la de pago
        // real) sigue siendo la que clasifica la banda del capital arriba (haberDesdeEvento,
        // C5 — eso NO cambia) y la que usa calcularCapitalFuturoDelCobro.
        Asiento asientoDefinitivo = asientoContableService.generarAsiento(idEmpresa, TipoAsientos.CREDITOS, cobro.getFechaAfectacion(),
                observacionEnriquecida(cobro, detalles, "Cobro crédito " + cobro.getCodigo()
                        + " - asiento definitivo"
                        + (cobro.getObservacion() != null ? ": " + cobro.getObservacion() : "")),
                cobro.getUsuarioProceso(), lineas, Long.valueOf(ModuloSistema.CUENTAS_POR_COBRAR));
        for (com.saa.ejb.crd.service.dto.ResultadoReversoMora reversoMora : reversosMora) {
            reversoMoraCancelacionService.registrar(reversoMora, asientoDefinitivo.getCodigo(), cobro.getFechaAfectacion(),
                    cobro.getUsuarioProceso());
        }
        for (com.saa.ejb.crd.service.dto.ResultadoReversoDevengo reversoDevengoInteres : reversosDevengoInteres) {
            // Lote 20: el libro por cuota del reverso del devengo de interés (MVIC 12), con el mismo asiento.
            devengoCompletoService.registrarReverso(reversoDevengoInteres, asientoDefinitivo.getCodigo(), cobro.getFechaAfectacion(),
                    cobro.getUsuarioProceso());
        }
        return asientoDefinitivo;
    }

    /**
     * Todas las líneas de haber que salen de un EventoPrestamo — cubre PAGO_CUOTA,
     * PAGO_MULTIPLE, ABONO_CAPITAL, PRECANCELACION, COBRO_MIXTO (líneas de préstamo) y
     * ACUERDO_CONDONACION (K9: el único PagoPrestamo que genera lleva SOLO lo pagado, nunca lo
     * condonado — este método nunca ve lo condonado, así que "solo lo pagado" sale gratis, sin
     * ninguna rama especial) CON UNA SOLA REGLA, EN VEZ DE UNA POR TIPO:
     *
     * <p>Por cada {@code PagoPrestamo} vigente del evento, el capital a bandear es
     * {@code saldoOtros} si es &gt; 0, si no {@code capitalPagado}. Es la regla que evita las
     * trampas 2.1 (abono a capital) y 2.2 (capital futuro de precancelación) — las dos escriben
     * en {@code saldoOtros} con {@code capitalPagado = 0}, y un pago normal es al revés; nunca
     * los dos a la vez, por construcción de todo el motor de pagos. Para un pago normal, la
     * banda se resuelve con la fecha de vencimiento de la cuota real que se pagó; para el
     * capital futuro de una precancelación, sigue siendo la de la cuota ancla. Para un abono a
     * capital YA NO: se reparte proporcional entre las cuotas que el abono historizó en
     * CRD.HDTP, no contra la ancla (2026-08-31, ver el javadoc de {@code
     * ContabilizacionIndividualCreditoService#haberDesdePagos}).
     */
    private List<DetalleAsiento> haberDesdeEvento(Long idEvento, Long idEmpresa, Long idPlantillaAplicacion,
            LocalDate fechaCorte, String prefijoDescripcion, String usuario) throws Throwable {
        // Delegado a ContabilizacionIndividualCreditoService.haberDesdePagos (2026-08-31,
        // PLAN-CIERRE-CONTABLE-TOTAL): la MISMA regla la necesitaba también el cruce de
        // valores/precancelación directa — un tercer lugar con esta lógica copiada era
        // exactamente el riesgo de divergencia que este servicio existe para evitar.
        List<PagoPrestamo> pagos = pagoPrestamoDaoService.selectByEvento(idEvento);
        return contabilizacionIndividualCreditoService.haberDesdePagos(pagos, idEmpresa, idPlantillaAplicacion,
                fechaCorte, prefijoDescripcion, usuario);
    }

    // =====================================================================
    // Seguimiento mensual de cobros personales (2026-09-07, solo lectura) — ver
    // docs/logica-negocio/crd/API-SEGUIMIENTO-COBROS.md. No cambia el circuito.
    // =====================================================================

    @Override
    public List<FilaSeguimientoCobro> seguimiento(LocalDate desde, LocalDate hasta) throws Throwable {
        System.out.println("CobroCreditoService.seguimiento - desde: " + desde + " - hasta: " + hasta);
        if (desde == null || hasta == null) {
            throw new IncomeException("desde y hasta son obligatorios (yyyy-MM-dd)");
        }
        if (hasta.isBefore(desde)) {
            throw new IncomeException("hasta no puede ser anterior a desde");
        }

        List<CobroCredito> cobros = cobroCreditoDaoService.selectByRangoFechaCobro(desde, hasta);
        List<FilaSeguimientoCobro> filas = new ArrayList<>();
        for (CobroCredito cobro : cobros) {
            FilaSeguimientoCobro fila = new FilaSeguimientoCobro();
            fila.setIdCobro(cobro.getCodigo());
            fila.setTipoOperacion(cobro.getTipoOperacion());
            fila.setEstado(cobro.getEstado());
            fila.setNombreEstado(textoEstado(cobro.getEstado()));
            fila.setFechaCobro(cobro.getFecha());
            fila.setFechaAfectacion(cobro.getFechaAfectacion());
            fila.setReferencia(cobro.getReferencia());
            fila.setValor(cobro.getValor());

            if (cobro.getEntidad() != null) {
                fila.setIdEntidad(cobro.getEntidad().getCodigo());
                fila.setParticipe(cobro.getEntidad().getRazonSocial());
                fila.setIdentificacion(cobro.getEntidad().getNumeroIdentificacion());
            }

            if (cobro.getCuentaBancaria() != null) {
                // "{banco} - {numeroCuenta}", mismo formato que el resto del proyecto
                // (ConciliacionCierreServiceImpl.formatoCuenta, TransferenciaServiceImpl, etc.).
                // No incluye el tipo de cuenta (Ahorros/Corriente): ningún lugar del proyecto
                // resuelve ese rubro a texto para mostrar, y no se inventa esa resolución acá.
                String nombreBanco = cobro.getCuentaBancaria().getBanco() != null
                        ? cobro.getCuentaBancaria().getBanco().getNombre() : "";
                fila.setCuentaBancaria(nombreBanco + " - " + cobro.getCuentaBancaria().getNumeroCuenta());
            }

            fila.setUsuarioRegistro(cobro.getUsuarioRegistro());
            fila.setFechaRegistro(cobro.getFechaRegistro());
            fila.setUsuarioAprobacion(cobro.getUsuarioAprobacion());
            fila.setFechaAprobacion(cobro.getFechaAprobacion());
            fila.setUsuarioRechazo(cobro.getUsuarioRechazo());
            fila.setFechaRechazo(cobro.getFechaRechazo());
            fila.setMotivoRechazo(cobro.getMotivoRechazo());
            fila.setUsuarioProceso(cobro.getUsuarioProceso());
            fila.setFechaProceso(cobro.getFechaProceso());
            fila.setUsuarioAnulacion(cobro.getUsuarioAnulacion());
            fila.setFechaAnulacion(cobro.getFechaAnulacion());
            fila.setMotivoAnulacion(cobro.getMotivoAnulacion());
            fila.setUsuarioReverso(cobro.getUsuarioReverso());
            fila.setFechaReverso(cobro.getFechaReverso());
            fila.setMotivoReverso(cobro.getMotivoReverso());
            fila.setNumeroReversos(cobro.getNumeroReversos());

            // null si la etapa no ocurrió — nunca 0, que se confundiría con "fue inmediato"
            // (§3 del contrato).
            fila.setHorasHastaAprobacion(horasEntre(cobro.getFechaRegistro(), cobro.getFechaAprobacion()));
            fila.setHorasHastaProceso(horasEntre(cobro.getFechaAprobacion(), cobro.getFechaProceso()));

            String ruta = cobro.getRutaRespaldo();
            fila.setRutaRespaldo(ruta);
            fila.setTieneRespaldo(ruta != null && !ruta.trim().isEmpty());

            fila.setAsientoTransitorio(cobro.getAsientoTransitorio() != null
                    ? cobro.getAsientoTransitorio().getNumeroAlterno() : null);
            fila.setAsientoReparto(cobro.getAsientoReparto() != null
                    ? cobro.getAsientoReparto().getNumeroAlterno() : null);
            fila.setAsientoDefinitivo(cobro.getAsientoDefinitivo() != null
                    ? cobro.getAsientoDefinitivo().getNumeroAlterno() : null);

            filas.add(fila);
        }
        return filas;
    }

    /** Horas entre dos fechas, con el mismo {@code redondear()} de 2 decimales que usa el
     * resto del archivo. {@code null} si cualquiera falta — NUNCA 0.0, que en el seguimiento
     * significaría "fue inmediato". */
    private Double horasEntre(LocalDateTime desde, LocalDateTime hasta) {
        if (desde == null || hasta == null) {
            return null;
        }
        return redondear(java.time.Duration.between(desde, hasta).toMinutes() / 60.0);
    }

    private static void anotarAvisoRetroactivo(List<String> avisos, ResultadoAplicacionPago resultado) {
        if (resultado.getAvisoPagoRetroactivo() != null) {
            avisos.add("Préstamo " + resultado.getIdPrestamo() + ": " + resultado.getAvisoPagoRetroactivo());
        }
    }
}
