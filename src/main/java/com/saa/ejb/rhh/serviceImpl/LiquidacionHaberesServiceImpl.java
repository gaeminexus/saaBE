package com.saa.ejb.rhh.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.rhh.dao.AcumuladoNominaDaoService;
import com.saa.ejb.rhh.dao.ConceptoNominaDaoService;
import com.saa.ejb.rhh.dao.ContratoEmpleadoDaoService;
import com.saa.ejb.rhh.dao.CausalTerminacionDaoService;
import com.saa.ejb.rhh.dao.DescuentoRecurrenteDaoService;
import com.saa.ejb.rhh.dao.DetalleLiquidacionDaoService;
import com.saa.ejb.rhh.dao.EmpleadoDaoService;
import com.saa.ejb.rhh.dao.LiquidacionDaoService;
import com.saa.ejb.rhh.dao.ParametroNominaDaoService;
import com.saa.ejb.rhh.dao.SaldoVacacionesDaoService;
import com.saa.ejb.rhh.dao.ValorNoPagadoDaoService;
import com.saa.ejb.rhh.service.AcreditacionVacacionesService;
import com.saa.ejb.rhh.service.LiquidacionHaberesService;
import com.saa.ejb.rhh.service.NovedadIessService;
import com.saa.ejb.rhh.util.RedondeoNomina;
import com.saa.model.rhh.AcumuladoNomina;
import com.saa.model.rhh.CausalTerminacion;
import com.saa.model.rhh.ConceptoNomina;
import com.saa.model.rhh.ContratoEmpleado;
import com.saa.model.rhh.DescuentoRecurrente;
import com.saa.model.rhh.DetalleLiquidacion;
import com.saa.model.rhh.Empleado;
import com.saa.model.rhh.Liquidacion;
import com.saa.model.rhh.NombreEntidadesRhh;
import com.saa.model.rhh.Nomina;
import com.saa.model.rhh.ParametroNomina;
import com.saa.model.rhh.LiquidacionBeneficioSocial;
import com.saa.model.rhh.PeriodoNomina;
import com.saa.rubros.RhhEstadoPeriodoNomina;
import com.saa.rubros.RhhTipoBeneficioSocial;
import com.saa.model.rhh.RenglonCalculado;
import com.saa.model.rhh.ResultadoLiquidacion;
import com.saa.model.rhh.SaldoVacaciones;
import com.saa.model.rhh.ValorNoPagado;
import com.saa.rubros.Estado;
import com.saa.rubros.RhhEstadoEmpleado;
import com.saa.rubros.RhhEstadoLiquidacion;
import com.saa.rubros.RhhEstadoValorNoPagado;
import com.saa.rubros.RhhRegionDecimoCuarto;
import com.saa.rubros.RhhRolConceptoMotor;
import com.saa.rubros.RhhTipoAcumulado;
import com.saa.rubros.RhhTipoConceptoNomina;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * @author GaemiSoft
 * <p>Implementacion de LiquidacionHaberesService.</p>
 *
 * <h3>Los ocho rubros del finiquito</h3>
 *
 * <p>Se localizan por <code>CPNMROLM</code>, roles 23 a 30, que el script 17 anadio al rubro
 * 221 y asigno a los conceptos 60 a 67. Antes se localizaban por codigo alterno: discriminaba
 * bien, pero dejaba valores de catalogo quemados en Java --contra la regla 1-- y era el unico
 * sitio del modulo que no usaba el rol. <b>Con esto no queda ningun <code>CPNMALTR</code>
 * literal en el modulo.</b></p>
 *
 * <h3>Que rubro corresponde lo decide la causal</h3>
 *
 * <p>No hay ninguna lista en Java: <code>CSTRDSHC</code> decide el desahucio,
 * <code>CSTRDSPD</code> la indemnizacion, <code>CSTRJBPT</code> la jubilacion patronal,
 * <code>CSTRDCPR</code> los decimos proporcionales y <code>CSTRVCPR</code> las vacaciones. Un
 * cambio de criterio legal se resuelve con un <code>UPDATE</code> en <code>RHH.CSTR</code>.</p>
 *
 * <h3>Los importes de ley</h3>
 *
 * <ul>
 *   <li><b>Desahucio</b>: <code>PRNMDSPR</code> por ciento de la ultima remuneracion por cada
 *       anio <b>completo</b> de servicio (Art. 185 CT).</li>
 *   <li><b>Despido intempestivo</b>: con menos de <code>PRNMDIAN</code> anios,
 *       <code>PRNMDIMN</code> remuneraciones; con mas, una por anio, acotada entre
 *       <code>PRNMDIMN</code> y <code>PRNMDIMX</code> (Art. 188 CT).</li>
 * </ul>
 */
@Stateless
public class LiquidacionHaberesServiceImpl implements LiquidacionHaberesService {

    /** U-4: todo proceso que graba valida el usuario PRIMERO. */
    @jakarta.ejb.EJB
    private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;

    /** Bandera afirmativa. */
    private static final String SI = "S";

    /**
     * Estado con el que queda <code>CNTE.CNTEESTD</code> tras ejecutar la salida.
     * <p>
     * <b>NO es texto libre.</b> La columna tiene un CHECK del esquema original,
     * <code>RHH.CK_CNTRESTD</code>, que solo admite cuatro valores:
     * <code>'BORRADOR'</code>, <code>'ACTIVO'</code>, <code>'CERRADO'</code> y
     * <code>'ANULADO'</code>. Ese CHECK no esta en ningun script del repositorio
     * --viene de la creacion original del esquema--, asi que la unica forma de
     * conocerlo es preguntarselo a la base:
     * <pre>
     * SELECT SEARCH_CONDITION FROM ALL_CONSTRAINTS
     *  WHERE OWNER = 'RHH' AND TABLE_NAME = 'CNTE' AND CONSTRAINT_TYPE = 'C';
     * </pre>
     * Se eligio <code>'CERRADO'</code> y no <code>'ANULADO'</code> porque anular
     * es deshacer un contrato que no debio existir; aqui el contrato existio y
     * llego a su fin. Un literal fuera de esa lista --como el 'TERMINADO' que
     * habia antes-- hace fallar el commit entero con ORA-02290 y tumba la salida
     * completa, aunque el System.out ya haya dicho que fue bien.
     */
    private static final String ESTADO_CONTRATO_CERRADO = "CERRADO";


    /** Mes en que arranca el periodo del decimo tercero (1-dic a 30-nov). */
    private static final int MES_INICIO_DECIMO_TERCERO = 12;

    /** Mes en que arranca el periodo del decimo cuarto en Sierra y Amazonia. */
    private static final int MES_INICIO_SIERRA = 8;

    /** Mes en que arranca el periodo del decimo cuarto en Costa e Insular. */
    private static final int MES_INICIO_COSTA = 3;

    /** Minimo de caracteres (sin espacios) del motivo de anulacion. */
    private static final int LARGO_MINIMO_MOTIVO = 10;

    /** Tamanio de LQDCMTAN. */
    private static final int BYTES_MOTIVO = 500;

    /** Tamanio de TMLQMTAJ y margen de la descripcion de un rubro. */
    private static final int BYTES_MOTIVO_RUBRO = 300;
    private static final int BYTES_DESCRIPCION = 150;

    /** Meses del anio, divisor de los decimos proporcionales. */
    private static final double MESES_ANIO = 12D;

    /** Dias de un anio, para el prorrateo de la antiguedad. */
    private static final double DIAS_ANIO_CALENDARIO = 365D;

    @PersistenceContext
    private EntityManager em;

    /** VCN #4: para excluir al colaborador de los periodos posteriores a su salida. */
    @EJB
    private com.saa.ejb.rhh.service.ProcesoNominaService procesoNominaService;

    @EJB
    private LiquidacionDaoService liquidacionDaoService;

    @EJB
    private DetalleLiquidacionDaoService detalleLiquidacionDaoService;

    @EJB
    private ContratoEmpleadoDaoService contratoEmpleadoDaoService;

    @EJB
    private CausalTerminacionDaoService causalTerminacionDaoService;

    @EJB
    private ConceptoNominaDaoService conceptoNominaDaoService;

    @EJB
    private ParametroNominaDaoService parametroNominaDaoService;

    @EJB
    private AcumuladoNominaDaoService acumuladoNominaDaoService;

    @EJB
    private SaldoVacacionesDaoService saldoVacacionesDaoService;

    @EJB
    private DescuentoRecurrenteDaoService descuentoRecurrenteDaoService;

    @EJB
    private com.saa.ejb.rhh.service.AnticipoEmpleadoService anticipoEmpleadoService;

    @EJB
    private EmpleadoDaoService empleadoDaoService;

    @EJB
    private AcreditacionVacacionesService acreditacionVacacionesService;

    @EJB
    private NovedadIessService novedadIessService;

    // e3-21: decimo tercero pagado por anticipado (A3).
    @EJB
    private com.saa.ejb.rhh.service.BeneficioSocialService beneficioSocialService;

    @EJB
    private com.saa.ejb.rhh.dao.LiquidacionBeneficioSocialDaoService liquidacionBeneficioSocialDaoService;

    @EJB
    private com.saa.ejb.rhh.dao.PeriodoNominaDaoService periodoNominaDaoService;

    // ===== INICIO enganche valores no pagados (script e2-26, equipo omen-saa-2) =====
    // Ver docs/logica-negocio/rhh/PLAN-VALORES-NO-PAGADOS.md §7.5.
    @EJB
    private ValorNoPagadoDaoService valorNoPagadoDaoService;

    @EJB
    private com.saa.ejb.cnt.service.AsientoService asientoService;

    @EJB
    private com.saa.ejb.rhh.dao.CorridaAcreditacionVacacionesDaoService corridaAcreditacionVacacionesDaoService;

    @EJB
    private com.saa.ejb.cxp.service.PagoProgramadoService pagoProgramadoService;

    @EJB
    private com.saa.ejb.cxp.dao.PagoProgramadoDaoService pagoProgramadoDaoService;

    @EJB
    private com.saa.ejb.rhh.service.ContabilizacionNominaService contabilizacionNominaService;

    @EJB
    private com.saa.ejb.rhh.dao.CuentaBancariaEmpleadoDaoService cuentaBancariaEmpleadoDaoService;
    // ===== FIN enganche valores no pagados =====

    /* (non-Javadoc)
     * @see com.saa.ejb.rhh.service.LiquidacionHaberesService#simular(java.lang.Long, java.time.LocalDate, java.lang.Long)
     */
    @Override
    @TransactionAttribute(TransactionAttributeType.SUPPORTS)
    public ResultadoLiquidacion simular(Long idContrato, LocalDate fechaSalida, Long idCausal)
            throws Throwable {
        System.out.println("Ingresa al metodo simular de liquidacionHaberes service, contrato: " + idContrato);
        List<RenglonCalculado> rubros = new ArrayList<RenglonCalculado>();
        Liquidacion liquidacion = calculaFiniquito(idContrato, fechaSalida, idCausal, null, "SIMULACION",
                false, rubros);
        return armaResultado(liquidacion, rubros);
    }

    /* (non-Javadoc)
     * @see com.saa.ejb.rhh.service.LiquidacionHaberesService#calcular(java.lang.Long, java.time.LocalDate, java.lang.Long, java.lang.String, java.lang.String)
     */
    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public Liquidacion calcular(Long idContrato, LocalDate fechaSalida, Long idCausal,
            String observaciones, String usuario) throws Throwable {
        // U-4: lo primero, el usuario existe; sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        System.out.println("Ingresa al metodo calcular de liquidacionHaberes service, contrato: " + idContrato);
        List<RenglonCalculado> rubros = new ArrayList<RenglonCalculado>();
        return calculaFiniquito(idContrato, fechaSalida, idCausal, observaciones, usuario, true, rubros);
    }

    /* (non-Javadoc)
     * @see com.saa.ejb.rhh.service.LiquidacionHaberesService#aprobar(java.lang.Long, java.lang.String)
     */
    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public void aprobar(Long idLiquidacion, String usuario) throws Throwable {
        // U-4: lo primero, el usuario existe; sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        System.out.println("Ingresa al metodo aprobar de liquidacionHaberes service, liquidacion: "
                + idLiquidacion);
        Liquidacion liquidacion = recuperaLiquidacion(idLiquidacion);
        if (Long.valueOf(RhhEstadoLiquidacion.APROBADA).equals(liquidacion.getEstado())) {
            throw new IncomeException("La liquidacion " + idLiquidacion + " ya estaba aprobada.");
        }
        if (!Long.valueOf(RhhEstadoLiquidacion.CALCULADA).equals(liquidacion.getEstado())
                && !Long.valueOf(RhhEstadoLiquidacion.BORRADOR).equals(liquidacion.getEstado())) {
            throw new IncomeException("Solo se aprueba una liquidacion en BORRADOR ("
                    + RhhEstadoLiquidacion.BORRADOR + ") o CALCULADA ("
                    + RhhEstadoLiquidacion.CALCULADA + "). La " + idLiquidacion + " esta en estado "
                    + liquidacion.getEstado() + ".");
        }
        liquidacion.setEstado(Long.valueOf(RhhEstadoLiquidacion.APROBADA));
        liquidacion.setFechaAprobacion(LocalDate.now());
        liquidacion.setUsuarioAprueba(usuario);
        liquidacionDaoService.save(liquidacion, liquidacion.getCodigo());
    }

    /* (non-Javadoc)
     * @see com.saa.ejb.rhh.service.LiquidacionHaberesService#ejecutarSalida(java.lang.Long, java.lang.String)
     */
    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public void ejecutarSalida(Long idLiquidacion, String usuario) throws Throwable {
        // U-4: lo primero, el usuario existe; sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        System.out.println("Ingresa al metodo ejecutarSalida de liquidacionHaberes service, liquidacion: "
                + idLiquidacion);

        Liquidacion liquidacion = recuperaLiquidacion(idLiquidacion);
        if (!Long.valueOf(RhhEstadoLiquidacion.APROBADA).equals(liquidacion.getEstado())) {
            throw new IncomeException("La liquidacion debe estar APROBADA ("
                    + RhhEstadoLiquidacion.APROBADA + ") para ejecutar la salida. La "
                    + idLiquidacion + " esta en estado " + liquidacion.getEstado()
                    + ": ejecutar la salida sobre un finiquito que todavia se puede recalcular"
                    + " dejaria al empleado cesante con un finiquito que cambia.");
        }

        ContratoEmpleado contrato = liquidacion.getContrato();
        Empleado empleado = liquidacion.getEmpleado();

        // 1. El contrato se cierra con la fecha de salida del finiquito.
        contrato.setFechaTerminacion(liquidacion.getFechaSalida());
        // Y su estado deja de decir ACTIVO. No cambia ningun calculo --el DAO selecciona los
        // contratos por fechas y por el estado del EMPLEADO, nunca por CNTEESTD-- pero un
        // contrato que se queda en 'ACTIVO' con su titular cesante es un dato que miente:
        // cualquiera que lo consulte por estado ve un contrato vigente de alguien que ya no
        // esta. Ademas es lo que rompia la comprobacion 1 del guion de carga, que cuenta
        // contratos activos.
        //
        // El valor sale del vocabulario que impone el CHECK RHH.CK_CNTRESTD; ver la
        // constante. NO es texto libre, aunque la columna sea VARCHAR2.
        contrato.setEstado(ESTADO_CONTRATO_CERRADO);
        if (liquidacion.getCausalTerminacion() != null) {
            contrato.setCausalTerminacion(liquidacion.getCausalTerminacion());
        }
        em.merge(contrato);

        // 2. El empleado pasa a CESANTE: es lo que hace que el motor deje de incluirlo.
        empleado.setEstado(Long.valueOf(RhhEstadoEmpleado.CESANTE));
        em.merge(empleado);

        // 3. Aviso de salida al IESS, si la causal lo exige. El plazo lo sabe el servicio.
        CausalTerminacion causal = liquidacion.getCausalTerminacion();
        if (causal == null || SI.equals(causal.getRequiereAvisoSalida())) {
            novedadIessService.generarAvisoSalida(idLiquidacion, usuario);
        }

        // 4. Los descuentos recurrentes vigentes se cancelan: el saldo ya se cruzo en el
        //    finiquito, dejarlos vivos los volveria a descontar de una nomina que no habra.
        int cancelados = cancelaDescuentos(empleado.getCodigo(), usuario, idLiquidacion);

        // 5. Los saldos de vacaciones caducan: ya se pagaron como rubro del finiquito.
        int caducados = caducaSaldosVacaciones(empleado.getCodigo());

        // 6. Los acumulados del finiquito.
        int acumulados = escribeAcumuladosDelFiniquito(liquidacion, usuario);

        // 7. e3-21 (A3.4): salida en diciembre con decimo anticipado sin ajuste: el ajuste que llevo el finiquito
        //    (rol 37 menos rol 38) se graba en la LQBS, y deja de estar pendiente.
        if (liquidacion.getFechaSalida() != null && liquidacion.getFechaSalida().getMonthValue() == MES_DICIEMBRE_FINIQUITO) {
            LiquidacionBeneficioSocial pendiente = liquidacionAnticipadaPendiente(empleado.getCodigo(),
                    liquidacion.getFechaSalida().getYear());
            if (pendiente != null) {
                double ajuste = 0D;
                for (DetalleLiquidacion detalle : detalleLiquidacionDaoService.selectByLiquidacion(idLiquidacion)) {
                    Long rol = detalle.getConceptoNomina() != null ? detalle.getConceptoNomina().getRolMotor() : null;
                    double valor = detalle.getValor() != null ? detalle.getValor().doubleValue() : 0D;
                    if (rol != null && rol.intValue() == RhhRolConceptoMotor.AJUSTE_DECIMO_TERCERO_ANTICIPADO_A_FAVOR) {
                        ajuste += valor;
                    } else if (rol != null
                            && rol.intValue() == RhhRolConceptoMotor.AJUSTE_DECIMO_TERCERO_ANTICIPADO_EN_CONTRA) {
                        ajuste -= valor;
                    }
                }
                pendiente.setValorAjuste(RedondeoNomina.redondea(Double.valueOf(ajuste)));
                pendiente.setPeriodoAjuste(periodoNominaDaoService.selectByFechaEmpresa(
                        empleado.getEmpresa() != null ? empleado.getEmpresa().getCodigo() : null,
                        liquidacion.getFechaSalida()));
                liquidacionBeneficioSocialDaoService.save(pendiente, pendiente.getCodigo());
                System.out.println("Ajuste del decimo tercero anticipado grabado en la salida, empleado: "
                        + empleado.getCodigo() + ", ajuste: " + pendiente.getValorAjuste());
            }
        }

        // 8. VCN #4: el colaborador sale de los periodos abiertos que empiezan despues de su fecha de salida (si ya tenia nomina ahi).
        int excluidos = excluyeDePeriodosPosteriores(empleado.getCodigo(), liquidacion.getFechaSalida(), usuario);

        System.out.println("Salida ejecutada para " + empleado.getIdentificacion() + ": contrato"
                + " cerrado, empleado CESANTE, " + cancelados + " descuento(s) cancelado(s), "
                + caducados + " saldo(s) de vacaciones caducado(s), " + acumulados
                + " acumulado(s) escrito(s), " + excluidos + " periodo(s) posterior(es) excluido(s).");
    }

    /** Fin del ultimo periodo (que empiece hasta la fecha de salida) con una nomina del colaborador que no este excluida ni anulada. */
    private LocalDate ultimoFinConNomina(Long idEmpleado, LocalDate fechaSalida) {
        List<LocalDate> l = em.createQuery("select max(p.fechaFin) from Nomina n join n.periodoNomina p where n.empleado.codigo = :e "
                + "and n.estado not in (:ex, :an) and p.fechaInicio <= :s", LocalDate.class)
                .setParameter("e", idEmpleado).setParameter("s", fechaSalida)
                .setParameter("ex", Long.valueOf(com.saa.rubros.RhhEstadoNomina.EXCLUIDA))
                .setParameter("an", Long.valueOf(com.saa.rubros.RhhEstadoNomina.ANULADA)).getResultList();
        return l.isEmpty() ? null : l.get(0);
    }

    /** La nomina del colaborador en el mes de la fecha (sin contar excluidas ni anuladas), o null. */
    private Nomina nominaDelMes(Long idEmpleado, LocalDate fecha) {
        List<Nomina> l = em.createQuery("select n from Nomina n where n.empleado.codigo = :e and n.periodoNomina.anio = :a "
                + "and n.periodoNomina.mes = :m and n.estado not in (:ex, :an) order by n.codigo", Nomina.class)
                .setParameter("e", idEmpleado).setParameter("a", Integer.valueOf(fecha.getYear()))
                .setParameter("m", Integer.valueOf(fecha.getMonthValue()))
                .setParameter("ex", Long.valueOf(com.saa.rubros.RhhEstadoNomina.EXCLUIDA))
                .setParameter("an", Long.valueOf(com.saa.rubros.RhhEstadoNomina.ANULADA)).getResultList();
        return l.isEmpty() ? null : l.get(0);
    }

    /**
     * Excluye al colaborador de los periodos no cerrados que empiezan despues de su fecha de salida y donde ya tiene nomina. Solo los que admiten
     * calculo (abierto, en calculo, calculado) se pueden excluir; en uno aprobado o posterior se deja constancia en el log para que se reabra.
     */
    private int excluyeDePeriodosPosteriores(Long idEmpleado, LocalDate fechaSalida, String usuario) throws Throwable {
        List<PeriodoNomina> periodos = em.createQuery("select distinct p from Nomina n join n.periodoNomina p where n.empleado.codigo = :e "
                + "and n.estado not in (:ex, :an) and p.fechaInicio > :s and p.estado < :cerrado order by p.fechaInicio", PeriodoNomina.class)
                .setParameter("e", idEmpleado).setParameter("s", fechaSalida)
                .setParameter("ex", Long.valueOf(com.saa.rubros.RhhEstadoNomina.EXCLUIDA))
                .setParameter("an", Long.valueOf(com.saa.rubros.RhhEstadoNomina.ANULADA))
                .setParameter("cerrado", Long.valueOf(RhhEstadoPeriodoNomina.CERRADO)).getResultList();
        int n = 0;
        for (PeriodoNomina p : periodos) {
            Long estado = p.getEstado();
            boolean calculable = estado == null || Long.valueOf(RhhEstadoPeriodoNomina.ABIERTO).equals(estado)
                    || Long.valueOf(RhhEstadoPeriodoNomina.EN_CALCULO).equals(estado)
                    || Long.valueOf(RhhEstadoPeriodoNomina.CALCULADO).equals(estado);
            if (calculable) {
                procesoNominaService.excluirEmpleado(p.getCodigo(), idEmpleado, "Salida de la empresa el " + fechaSalida, usuario);
                n++;
            } else {
                System.out.println("Aviso: el periodo " + p.getCodigo() + " (estado " + estado + ") empieza despues de la salida del colaborador "
                        + idEmpleado + " y ya no admite exclusion: reabralo para excluirlo.");
            }
        }
        return n;
    }

    // =====================================================================
    // El calculo
    // =====================================================================

    /**
     * Calcula el finiquito y, si se pide, lo persiste con sus rubros.
     *
     * @param idContrato		: Id del contrato
     * @param fechaSalida		: Fecha de salida
     * @param idCausal			: Causal de terminacion
     * @param observaciones		: Observaciones
     * @param usuario			: Usuario que ejecuta
     * @param persistir			: true para grabar
     * @param rubros			: Lista de salida con los rubros calculados
     * @return					: La liquidacion
     * @throws Throwable		: Excepcion
     */
    private Liquidacion calculaFiniquito(Long idContrato, LocalDate fechaSalida, Long idCausal,
            String observaciones, String usuario, boolean persistir, List<RenglonCalculado> rubros)
            throws Throwable {

        if (fechaSalida == null) {
            throw new IncomeException("La liquidacion exige la fecha de salida.");
        }
        ContratoEmpleado contrato = contratoEmpleadoDaoService.selectById(idContrato,
                NombreEntidadesRhh.CONTRATO_EMPLEADO);
        if (contrato == null) {
            throw new IncomeException("No existe el contrato " + idContrato + ".");
        }
        Empleado empleado = contrato.getEmpleado();
        Long idEmpresa = empleado.getEmpresa() != null ? empleado.getEmpresa().getCodigo() : null;

        CausalTerminacion causal = null;
        if (idCausal != null) {
            causal = causalTerminacionDaoService.selectById(idCausal,
                    NombreEntidadesRhh.CAUSAL_TERMINACION);
            if (causal == null) {
                throw new IncomeException("No existe la causal de terminacion " + idCausal + ".");
            }
        }

        ParametroNomina prnm = parametroNominaDaoService.selectByAnio(idEmpresa,
                Integer.valueOf(fechaSalida.getYear()));
        if (prnm == null) {
            throw new IncomeException("No existen parametros de nomina (RHH.PRNM) para el anio "
                    + fechaSalida.getYear() + ": sin ellos no se puede liquidar.");
        }
        List<ConceptoNomina> conceptos = conceptoNominaDaoService.selectActivosByEmpresa(idEmpresa);

        LocalDate fechaIngreso = empleado.getFechaIngreso() != null
                ? empleado.getFechaIngreso() : contrato.getFechaInicio();
        if (fechaIngreso == null) {
            throw new IncomeException("El empleado " + empleado.getIdentificacion()
                    + " no tiene fecha de ingreso: sin ella no se puede calcular la antiguedad.");
        }
        double aniosServicio = ChronoUnit.DAYS.between(fechaIngreso, fechaSalida) / DIAS_ANIO_CALENDARIO;
        Double ultimaRemuneracion = contrato.getSalarioBase() != null
                ? contrato.getSalarioBase() : Double.valueOf(0D);

        // --- Remuneracion pendiente del mes en curso -------------------------------
        double diasBase = prnm.getDiasMes() != null ? prnm.getDiasMes().doubleValue() : 30D;
        // VCN #4: solo se pagan los dias POSTERIORES al fin del ultimo periodo en que el colaborador ya tiene nomina (calculada, aprobada,
        // contabilizada, pagada o cerrada; las excluidas y anuladas no cuentan). Si noviembre ya tiene rol y sale el 30 de noviembre, no queda nada
        // pendiente: pagarlo otra vez seria un pago doble. Sin nomina en el mes, cuenta desde el dia 1 (como siempre).
        LocalDate inicioMesSalida = fechaSalida.withDayOfMonth(1);
        LocalDate cubiertoHasta = ultimoFinConNomina(empleado.getCodigo(), fechaSalida);
        LocalDate desdePendiente = (cubiertoHasta != null && !cubiertoHasta.isBefore(inicioMesSalida))
                ? cubiertoHasta.plusDays(1L) : inicioMesSalida;
        double diasTrabajados = desdePendiente.isAfter(fechaSalida) ? 0D
                : Math.max(0D, Math.min(fechaSalida.getDayOfMonth(), diasBase)
                        - Math.min(desdePendiente.getDayOfMonth(), diasBase) + 1D);
        // La nomina del mes de salida (si la hay) ya trae su base del decimo tercero y sus dias: entran a los proporcionales porque el rango de
        // acumulados llega solo al mes anterior (el rol no escribe ACMN hasta cerrarse) y esos dias ya no van en la remuneracion pendiente.
        Nomina nominaMesSalida = nominaDelMes(empleado.getCodigo(), fechaSalida);
        double baseDecimoNomina = nominaMesSalida != null && nominaMesSalida.getBaseDecimoTercero() != null
                ? nominaMesSalida.getBaseDecimoTercero().doubleValue() : 0D;
        double diasNomina = nominaMesSalida != null && nominaMesSalida.getDiasTrabajados() != null
                ? nominaMesSalida.getDiasTrabajados().doubleValue() : 0D;
        Double remuneracion = RedondeoNomina.redondea(Double.valueOf(
                ultimaRemuneracion.doubleValue() * diasTrabajados / diasBase));

        // ===== INICIO enganche valores no pagados (script e2-26, equipo omen-saa-2) =====
        // §7.5 del plan: todo VNPG RETENIDO del empleado se paga en el finiquito, pero como
        // LINEA PROPIA (concepto de rol 34, "Valor no pagado") -- NUNCA sumado a
        // "remuneracion": esa variable es la BASE del aporte personal al IESS unas lineas mas
        // abajo (y de los decimos proporcionales, RedondeoNomina.suma(baseAcumulada,
        // remuneracion)), y X ya pago IESS/IR el mes P en que se devengo -- el rol de P
        // devengo completo, solo se le retuvo el PAGO. Sumarlo aqui lo haria tributar dos
        // veces, violando la decision 6 del usuario ("no afecta IESS ni impuesto a la renta").
        // El concepto de rol 34 es INFORMATIVO (tipo 5) en el rol mensual, pero el totalizador
        // de ESTE metodo (linea ~558) no filtra por tipo -solo separa EGRESO de "lo demas"-,
        // asi que la linea SI entra al total a pagar del finiquito, que es lo correcto: aqui
        // no hay mes siguiente que lo recupere, se paga ya. escribeAcumuladosDelFiniquito, en
        // cambio, solo suma a gravadoIr las lineas con tipoConcepto==INGRESO exacto (no
        // "distinto de EGRESO"): al ser tipo 5, esta linea queda afuera de esa acumulacion
        // tambien, sin necesidad de tocar ese metodo.
        List<ValorNoPagado> valoresNoPagadosRetenidos =
                valorNoPagadoDaoService.selectRetenidosByEmpleado(empleado.getCodigo());
        Double totalValorNoPagado = Double.valueOf(0D);
        for (ValorNoPagado valorNoPagado : valoresNoPagadosRetenidos) {
            if (valorNoPagado.getValor() != null) {
                totalValorNoPagado = RedondeoNomina.suma(totalValorNoPagado, valorNoPagado.getValor());
            }
        }
        if (totalValorNoPagado.doubleValue() > 0D) {
            ConceptoNomina conceptoValorNoPagado = conceptoPorRol(conceptos,
                    RhhRolConceptoMotor.VALOR_NO_PAGADO_RETENIDO);
            if (conceptoValorNoPagado == null) {
                // Igual criterio que FINIQUITO_APORTE_PERSONAL mas abajo: sin el concepto,
                // agrega() lo etiquetaria INGRESO por defecto en vez de INFORMATIVO, y esa
                // linea SI entraria a gravadoIr en escribeAcumuladosDelFiniquito. Mejor no
                // generarla y dejar traza que generarla mal tipada.
                throw new IncomeException("El empleado " + empleado.getIdentificacion() + " tiene "
                        + valoresNoPagadosRetenidos.size() + " valor(es) no pagado(s) RETENIDO por "
                        + totalValorNoPagado + " y la empresa no tiene un concepto de nomina con rol"
                        + " de motor " + RhhRolConceptoMotor.VALOR_NO_PAGADO_RETENIDO + " (valor no"
                        + " pagado). Ejecute el script rhh/sql/e2-26 antes de liquidar.");
            }
            agrega(rubros, conceptos, RhhRolConceptoMotor.VALOR_NO_PAGADO_RETENIDO,
                    null, null, totalValorNoPagado);
        }
        // ===== FIN enganche valores no pagados =====

        agrega(rubros, conceptos, RhhRolConceptoMotor.FINIQUITO_REMUNERACION_PENDIENTE,
                ultimaRemuneracion, diasTrabajados, remuneracion);

        // --- Fondo de reserva de los dias pendientes ---------------------------------
        agregaFondoReserva(rubros, conceptos, contrato, prnm, fechaIngreso, desdePendiente, fechaSalida,
                diasTrabajados, remuneracion);

        // --- Aporte personal al IESS ------------------------------------------------
        // La base es la remuneracion pendiente y NADA MAS: indemnizaciones, decimos y
        // vacaciones no son materia gravada. Es ley, no criterio -- 9,45 % de 1.000,00, no de
        // los 7.650,91 de ingresos del finiquito. Si el importe sale del total, el porcentaje
        // se esta aplicando donde no debe.
        if (SI.equals(contrato.getAportaIess())) {
            ConceptoNomina conceptoAporte = conceptoPorRol(conceptos,
                    RhhRolConceptoMotor.FINIQUITO_APORTE_PERSONAL);
            if (conceptoAporte == null) {
                // No se llama a agrega sin concepto: cuando falta, el rubro se etiquetaria como
                // INGRESO por defecto y el aporte SUMARIA al neto en vez de restarlo. Preferible
                // no generarlo y dejar traza.
                System.out.println("Aviso: no hay concepto con rol "
                        + RhhRolConceptoMotor.FINIQUITO_APORTE_PERSONAL + " (aporte personal del"
                        + " finiquito): el descuento no se genera. Ejecute el script 22.");
            } else {
                Double aporte = RedondeoNomina.porcentaje(remuneracion,
                        porcentajeAporte(conceptoAporte, prnm));
                agrega(rubros, conceptos, RhhRolConceptoMotor.FINIQUITO_APORTE_PERSONAL,
                        remuneracion, null, aporte);
            }
        }

        // --- Decimos proporcionales ------------------------------------------------
        // LOS DOS SE DEVENGAN EN TODO EL PERIODO, NO EN EL MES QUE SE LIQUIDA.
        //
        // Hasta el 2026-08-21 esta rama pagaba remuneracion/12 y sbu/12 x dias/30, es decir
        // SOLO la fraccion del ultimo mes. A quien cobra los decimos mensualizados le da
        // igual --no acumula-- y por eso el finiquito de enero de Torres Chavez cuadro con
        // el acta; pero a quien los ACUMULA le faltaba todo lo anterior. Castro Arce, con
        // tres meses de servicio, cobraba 8,03 de cada decimo en vez de 118,40 y 119,16.
        //
        // El mes en curso no tiene fila de ACMN --se escribe al cerrar-- asi que entra
        // aparte: la remuneracion pendiente en el decimo tercero, y los dias trabajados en
        // el cuarto. El rango de los acumulados llega al mes ANTERIOR, para no contarlo dos
        // veces si el periodo del mes de salida llegara a cerrarse.
        LocalDate mesAnterior = fechaSalida.withDayOfMonth(1).minusMonths(1L);
        if (causal == null || SI.equals(causal.getPagaDecimosProporcionales())) {
            // Decimo tercero: el periodo va del 1 de diciembre al 30 de noviembre.
            int anioPeriodo13 = fechaSalida.getMonthValue() >= MES_INICIO_DECIMO_TERCERO
                    ? fechaSalida.getYear() : fechaSalida.getYear() - 1;
            Double baseAcumulada = acumuladoNominaDaoService.sumaValorRango(empleado.getCodigo(),
                    Long.valueOf(RhhTipoAcumulado.BASE_DECIMO_TERCERO),
                    Integer.valueOf(anioPeriodo13), Integer.valueOf(MES_INICIO_DECIMO_TERCERO),
                    Integer.valueOf(mesAnterior.getYear()),
                    Integer.valueOf(mesAnterior.getMonthValue()));
            Double base13 = RedondeoNomina.suma(RedondeoNomina.suma(baseAcumulada, remuneracion), Double.valueOf(baseDecimoNomina));
            Double decimoTercero = RedondeoNomina.divide(base13, Double.valueOf(MESES_ANIO));
            agrega(rubros, conceptos, RhhRolConceptoMotor.FINIQUITO_DECIMO_TERCERO, base13,
                    null, decimoTercero);

            // Decimo cuarto: SBU por dias trabajados del periodo regional sobre PRNMDANO.
            // Los dias salen de tres sitios y los tres hacen falta: los meses cerrados
            // (ACMN tipo DIAS_TRABAJADOS), la fila de apertura de la migracion --que trae
            // los dias anteriores al sistema en el acumulado del propio decimo cuarto-- y
            // los dias del mes que se liquida.
            boolean sierra = empleado.getRegion() == null
                    || Long.valueOf(RhhRegionDecimoCuarto.SIERRA_Y_AMAZONIA).equals(empleado.getRegion());
            int mesInicio14 = sierra ? MES_INICIO_SIERRA : MES_INICIO_COSTA;
            int anioPeriodo14 = fechaSalida.getMonthValue() >= mesInicio14
                    ? fechaSalida.getYear() : fechaSalida.getYear() - 1;
            Double diasCerrados = acumuladoNominaDaoService.sumaDiasRango(empleado.getCodigo(),
                    Long.valueOf(RhhTipoAcumulado.DIAS_TRABAJADOS),
                    Integer.valueOf(anioPeriodo14), Integer.valueOf(mesInicio14),
                    Integer.valueOf(mesAnterior.getYear()),
                    Integer.valueOf(mesAnterior.getMonthValue()));
            Double diasApertura = acumuladoNominaDaoService.sumaDiasRango(empleado.getCodigo(),
                    Long.valueOf(RhhTipoAcumulado.BASE_DECIMO_CUARTO),
                    Integer.valueOf(anioPeriodo14), Integer.valueOf(mesInicio14),
                    Integer.valueOf(mesAnterior.getYear()),
                    Integer.valueOf(mesAnterior.getMonthValue()));
            double dias14 = (diasCerrados != null ? diasCerrados.doubleValue() : 0D)
                    + (diasApertura != null ? diasApertura.doubleValue() : 0D)
                    + diasTrabajados + diasNomina;

            Double sbu = prnm.getSbu() != null ? prnm.getSbu() : Double.valueOf(0D);
            double diasAnio = prnm.getDiasAnio() != null ? prnm.getDiasAnio().doubleValue() : 0D;
            Double decimoCuarto = diasAnio != 0D
                    ? RedondeoNomina.redondea(Double.valueOf(sbu.doubleValue() * dias14 / diasAnio))
                    : Double.valueOf(0D);
            // Tope de un SBU, igual que en el calculo anual.
            if (decimoCuarto.doubleValue() > sbu.doubleValue()) {
                decimoCuarto = RedondeoNomina.redondea(sbu);
            }
            agrega(rubros, conceptos, RhhRolConceptoMotor.FINIQUITO_DECIMO_CUARTO, sbu,
                    RedondeoNomina.redondeaCantidad(Double.valueOf(dias14)).doubleValue(),
                    decimoCuarto);
        }

        // --- Decimo tercero pagado por anticipado (e3-21, DISENO-DECIMO-TERCERO-ANTICIPADO.md §A3) ----
        // Se aplica AUNQUE la causal no pague proporcionales: lo ya pagado se descuenta igual.
        // La LQBS se identifica por el anio del 30 de noviembre: el del periodo que se liquida + 1.
        {
            int anioVentana13 = fechaSalida.getMonthValue() >= MES_INICIO_DECIMO_TERCERO
                    ? fechaSalida.getYear() : fechaSalida.getYear() - 1;
            LiquidacionBeneficioSocial pagadoAnticipado = liquidacionBeneficioSocialDaoService
                    .selectByEmpleadoTipoAnio(empleado.getCodigo(),
                            Long.valueOf(RhhTipoBeneficioSocial.DECIMO_TERCERO),
                            Integer.valueOf(anioVentana13 + 1));
            if (pagadoAnticipado != null && Long.valueOf(LQBS_PAGADA).equals(pagadoAnticipado.getEstado())
                    && pagadoAnticipado.getValorPagado() != null && pagadoAnticipado.getValorPagado().doubleValue() > 0D) {
                if (conceptoPorRol(conceptos, RhhRolConceptoMotor.FINIQUITO_DECIMO_TERCERO_ANTICIPADO) == null) {
                    // Sin el concepto, agrega() lo etiquetaria INGRESO y SUMARIA al finiquito en vez de restar.
                    throw new IncomeException("El empleado " + empleado.getIdentificacion() + " tiene décimo tercero"
                            + " pagado por anticipado (" + pagadoAnticipado.getValorPagado() + ") y la empresa no tiene"
                            + " un concepto de nomina con rol de motor "
                            + RhhRolConceptoMotor.FINIQUITO_DECIMO_TERCERO_ANTICIPADO
                            + ". Ejecute el script rhh/sql/e3-21 antes de liquidar.");
                }
                double ajusteAplicado = pagadoAnticipado.getValorAjuste() != null
                        ? pagadoAnticipado.getValorAjuste().doubleValue() : 0D;
                Double descuentoAnticipo = RedondeoNomina.redondea(Double.valueOf(
                        pagadoAnticipado.getValorPagado().doubleValue() + ajusteAplicado));
                agrega(rubros, conceptos, RhhRolConceptoMotor.FINIQUITO_DECIMO_TERCERO_ANTICIPADO,
                        pagadoAnticipado.getValorPagado(), null, descuentoAnticipo);
            }

            // A3.4: salida en DICIEMBRE (despues del 30-nov). La LQBS anterior (anio de la salida) no se toca
            // por A3, pero si esta anticipada y sin ajuste, el finiquito lleva el ajuste de A2.
            if (fechaSalida.getMonthValue() == MES_DICIEMBRE_FINIQUITO) {
                LiquidacionBeneficioSocial pendiente = liquidacionAnticipadaPendiente(empleado.getCodigo(),
                        fechaSalida.getYear());
                if (pendiente != null) {
                    if (!noviembreCerradoFiniquito(idEmpresa, fechaSalida.getYear())) {
                        throw new IncomeException("Cierre el rol de noviembre antes de liquidar: hay décimo"
                                + " tercero pagado por anticipado por conciliar");
                    }
                    Double real = beneficioSocialService.valorDecimoTerceroReal(empleado.getCodigo(),
                            Integer.valueOf(fechaSalida.getYear()));
                    double pagado = pendiente.getValorPagado() != null ? pendiente.getValorPagado().doubleValue() : 0D;
                    Double dif = RedondeoNomina.redondea(Double.valueOf(real.doubleValue() - pagado));
                    if (Math.abs(dif.doubleValue()) >= 0.01D) {
                        int rolAjuste = dif.doubleValue() > 0D
                                ? RhhRolConceptoMotor.AJUSTE_DECIMO_TERCERO_ANTICIPADO_A_FAVOR
                                : RhhRolConceptoMotor.AJUSTE_DECIMO_TERCERO_ANTICIPADO_EN_CONTRA;
                        if (conceptoPorRol(conceptos, rolAjuste) == null) {
                            throw new IncomeException("El empleado " + empleado.getIdentificacion() + " tiene décimo"
                                    + " tercero anticipado por ajustar (" + dif + ") y la empresa no tiene un concepto"
                                    + " con rol de motor " + rolAjuste + ". Ejecute el script rhh/sql/e3-21.");
                        }
                        agrega(rubros, conceptos, rolAjuste, null, null,
                                Double.valueOf(Math.abs(dif.doubleValue())));
                    }
                }
            }
        }

        // --- Vacaciones no gozadas -------------------------------------------------
        if (causal == null || SI.equals(causal.getPagaVacacionesProporcionales())) {
            // TRES TRAMOS, Y ANTES SOLO SE PAGABAN DOS.
            //
            //   1. El saldo de SLDV, que es lo acreditado hasta el ultimo cierre de periodo
            //      vacacional --para ASOPREP, el saldo de apertura al 31-dic-2025--.
            //   2. Los meses YA CERRADOS que nadie acredito. acreditar() solo escribe a
            //      quien cumple un anio de servicio, asi que entre la apertura y la salida
            //      queda un hueco que no estaba en ningun sitio: a Castro Arce le faltaban
            //      enero y febrero enteros, 2,5 dias.
            //   3. El mes en curso, que no tiene fila de acumulado todavia.
            //
            // Cada tramo se redondea antes de sumarse, que es la regla 4.
            double diasSaldo = 0D;
            double importeSaldo = 0D;
            int anioAcreditado = 0;
            for (SaldoVacaciones saldo : saldoVacacionesDaoService.selectDisponibles(empleado.getCodigo())) {
                if (saldo.getDiasPendientes() == null) {
                    continue;
                }
                diasSaldo += saldo.getDiasPendientes().doubleValue();
                if (saldo.getValorDia() != null) {
                    // A SU PROPIA tarifa, no a la del mes de salida: es la unica valoracion
                    // que devuelve el importe con el que se migro el saldo. La de Castro Arce
                    // es de 2025 y vale 15,6354, no los 16,0667 del sueldo de hoy.
                    importeSaldo += saldo.getDiasPendientes().doubleValue()
                            * saldo.getValorDia().doubleValue();
                }
                if (saldo.getAnio() != null && saldo.getAnio().intValue() > anioAcreditado) {
                    anioAcreditado = saldo.getAnio().intValue();
                }
            }
            Double valorSaldo = RedondeoNomina.redondea(Double.valueOf(importeSaldo));

            // Lo devengado se valora a la remuneracion del momento en que se gano, que con
            // sueldo estable es la misma tarifa de ventana que calcula AcreditacionVacaciones
            // --482/30 = 16,0667 en estos dos casos--.
            Double valorDiaActual = RedondeoNomina.redondea(
                    Double.valueOf(ultimaRemuneracion.doubleValue() / diasBase),
                    RedondeoNomina.DECIMALES_CANTIDAD);
            double factorVacaciones = prnm.getDiasVacaciones() != null && prnm.getDiasAnio() != null
                    && prnm.getDiasAnio().doubleValue() != 0D
                    ? prnm.getDiasVacaciones().doubleValue() / prnm.getDiasAnio().doubleValue()
                    : 0D;
            if (factorVacaciones == 0D) {
                System.out.println("Aviso: PRNMDIVC o PRNMDANO no estan informados, asi que el"
                        + " finiquito no devenga vacaciones fuera del saldo acreditado.");
            }

            // Tramo 2: del anio siguiente al ultimo acreditado hasta el mes anterior a la
            // salida. Sin saldo ninguno se arranca en el mes de ingreso.
            int anioDesdeVac = anioAcreditado > 0 ? anioAcreditado + 1 : fechaIngreso.getYear();
            int mesDesdeVac = anioAcreditado > 0 ? 1 : fechaIngreso.getMonthValue();
            // Con devengo mensual el saldo ya trae los dias hasta el corte de la acreditacion: los tramos 2 y 3 cuentan
            // solo lo posterior.
            LocalDate corte = corteVacacionesAcreditadas(empleado, contrato, idEmpresa, fechaSalida);
            double diasParcialesCorte = 0D;
            if (corte != null) {
                LocalDate desdeCorte = corte.withDayOfMonth(1).plusMonths(1L);
                anioDesdeVac = desdeCorte.getYear();
                mesDesdeVac = desdeCorte.getMonthValue();
                if (corte.isBefore(fechaSalida.withDayOfMonth(1)) && corte.getDayOfMonth() < corte.lengthOfMonth()) {
                    Double diasMesCorte = acumuladoNominaDaoService.sumaDiasRango(empleado.getCodigo(),
                            Long.valueOf(RhhTipoAcumulado.DIAS_TRABAJADOS), Integer.valueOf(corte.getYear()),
                            Integer.valueOf(corte.getMonthValue()), Integer.valueOf(corte.getYear()),
                            Integer.valueOf(corte.getMonthValue()));
                    diasParcialesCorte = Math.max(0D, (diasMesCorte != null ? diasMesCorte.doubleValue() : 0D)
                            - Math.min(corte.getDayOfMonth(), 30));
                }
            }
            Double diasCerradosVac = acumuladoNominaDaoService.sumaDiasRango(empleado.getCodigo(),
                    Long.valueOf(RhhTipoAcumulado.DIAS_TRABAJADOS),
                    Integer.valueOf(anioDesdeVac), Integer.valueOf(mesDesdeVac),
                    Integer.valueOf(mesAnterior.getYear()),
                    Integer.valueOf(mesAnterior.getMonthValue()));
            double diasVacCerrados = RedondeoNomina.redondeaCantidad(Double.valueOf(
                    ((diasCerradosVac != null ? diasCerradosVac.doubleValue() : 0D) + diasParcialesCorte)
                            * factorVacaciones)).doubleValue();
            Double valorCerrados = RedondeoNomina.redondea(Double.valueOf(
                    diasVacCerrados * valorDiaActual.doubleValue()));

            // Tramo 3: el mes que se liquida.
            double diasMesSinAcreditar = diasTrabajados;
            if (corte != null && !corte.isBefore(fechaSalida)) {
                diasMesSinAcreditar = 0D;
                diasVacCerrados = 0D;
                valorCerrados = Double.valueOf(0D);
            } else if (corte != null && !corte.isBefore(fechaSalida.withDayOfMonth(1))) {
                diasMesSinAcreditar = Math.min(diasTrabajados,
                        Math.max(0D, Math.min(fechaSalida.getDayOfMonth(), 30) - Math.min(corte.getDayOfMonth(), 30)));
            }
            double diasVacMes = RedondeoNomina.redondeaCantidad(
                    Double.valueOf(diasMesSinAcreditar * factorVacaciones)).doubleValue();
            Double valorMes = RedondeoNomina.redondea(Double.valueOf(
                    diasVacMes * valorDiaActual.doubleValue()));

            double diasTotales = diasSaldo + diasVacCerrados + diasVacMes;
            Double vacaciones = RedondeoNomina.suma(valorSaldo, valorCerrados, valorMes);
            if (diasTotales > 0D && vacaciones.doubleValue() > 0D) {
                // La base del rubro es la tarifa EFECTIVA --importe entre dias-- porque el
                // renglon mezcla la del saldo migrado con la del sueldo actual. Asi base por
                // cantidad sigue devolviendo el importe.
                Double baseEfectiva = RedondeoNomina.redondea(
                        Double.valueOf(vacaciones.doubleValue() / diasTotales),
                        RedondeoNomina.DECIMALES_CANTIDAD);
                agrega(rubros, conceptos, RhhRolConceptoMotor.FINIQUITO_VACACIONES, baseEfectiva,
                        RedondeoNomina.redondeaCantidad(Double.valueOf(diasTotales)).doubleValue(),
                        vacaciones);
            }
        }

        // --- Desahucio (Art. 185 CT) -----------------------------------------------
        Double desahucio = Double.valueOf(0D);
        if (causal != null && SI.equals(causal.getGeneraDesahucio()) && prnm.getPorcentajeDesahucio() != null) {
            // Solo por anios calendario cumplidos (el dia de salida cuenta): menos de uno no genera rubro.
            long aniosCompletos = ChronoUnit.YEARS.between(fechaIngreso, fechaSalida.plusDays(1));
            if (aniosCompletos >= 1L) {
                desahucio = RedondeoNomina.redondea(Double.valueOf(
                        ultimaRemuneracion.doubleValue() * prnm.getPorcentajeDesahucio().doubleValue()
                                / 100D * aniosCompletos));
                agrega(rubros, conceptos, RhhRolConceptoMotor.FINIQUITO_DESAHUCIO, ultimaRemuneracion,
                        Double.valueOf(aniosCompletos), desahucio);
            }
        }

        // --- Despido intempestivo (Art. 188 CT) ------------------------------------
        Double despido = Double.valueOf(0D);
        if (causal != null && SI.equals(causal.getGeneraDespido())) {
            despido = calculaIndemnizacion(ultimaRemuneracion, aniosServicio, prnm);
            agrega(rubros, conceptos, RhhRolConceptoMotor.FINIQUITO_DESPIDO_INTEMPESTIVO,
                    ultimaRemuneracion, aniosServicio, despido);
        }

        // --- Jubilacion patronal ---------------------------------------------------
        Double jubilacion = Double.valueOf(0D);
        if (causal != null && SI.equals(causal.getGeneraJubilacionPatronal())) {
            // El importe viene del estudio actuarial: aqui se deja el rubro en cero para que
            // el usuario lo complete. Calcularlo con una formula propia contradiria que la
            // provision actuarial se carga desde fuera.
            agrega(rubros, conceptos, RhhRolConceptoMotor.FINIQUITO_JUBILACION_PATRONAL,
                    ultimaRemuneracion, aniosServicio, jubilacion);
            System.out.println("La causal genera jubilacion patronal: el rubro entra en cero, el"
                    + " importe sale del estudio actuarial y se completa a mano.");
        }

        // --- Descuentos recurrentes con saldo: un rubro EGRESO por cada uno ----------
        agregaDescuentosRecurrentes(rubros, empleado.getCodigo());

        // Los rubros manuales de un finiquito que se recalcula se conservan y entran a los totales.
        Liquidacion existente = persistir ? localizaLiquidacion(idContrato, fechaSalida) : null;
        List<DetalleLiquidacion> manuales = new ArrayList<DetalleLiquidacion>();
        if (existente != null) {
            for (DetalleLiquidacion detalle : detalleLiquidacionDaoService.selectByLiquidacion(existente.getCodigo())) {
                if (SI.equals(detalle.getManual())) {
                    manuales.add(detalle);
                }
            }
        }

        // --- Totales ---------------------------------------------------------------
        ConceptoNomina conceptoFondoReserva = conceptoPorRol(conceptos, RhhRolConceptoMotor.FINIQUITO_FONDOS_DE_RESERVA);
        Double ingresos = Double.valueOf(0D);
        Double descuentos = Double.valueOf(0D);
        for (RenglonCalculado rubro : rubros) {
            if (Long.valueOf(RhhTipoConceptoNomina.EGRESO).equals(rubro.getTipoConcepto())) {
                descuentos = RedondeoNomina.suma(descuentos, rubro.getValor());
            } else if (!(conceptoFondoReserva != null
                    && Long.valueOf(RhhTipoConceptoNomina.INFORMATIVO).equals(rubro.getTipoConcepto())
                    && conceptoFondoReserva.getCodigoAlterno().equals(rubro.getCodigoConcepto()))) {
                // El fondo de reserva que se acumula en el IESS no suma al neto.
                ingresos = RedondeoNomina.suma(ingresos, rubro.getValor());
            }
        }
        for (DetalleLiquidacion manual : manuales) {
            if (Long.valueOf(RhhTipoConceptoNomina.EGRESO).equals(manual.getTipoConcepto())) {
                descuentos = RedondeoNomina.suma(descuentos, manual.getValor());
            } else {
                ingresos = RedondeoNomina.suma(ingresos, manual.getValor());
            }
        }

        Double neto = RedondeoNomina.redondea(Double.valueOf(
                ingresos.doubleValue() - descuentos.doubleValue()));
        if (neto.doubleValue() < 0D) {
            // A diferencia del rol, aqui NO se lanza: un neto negativo significa que el
            // trabajador debe dinero a la empresa, y ese saldo hay que registrarlo para
            // gestionar su cobro, no hacerlo desaparecer.
            System.out.println("Aviso: el finiquito de " + empleado.getIdentificacion()
                    + " queda en " + neto + ". Se registra para gestion de cobro.");
        }

        Liquidacion liquidacion = existente;
        if (liquidacion == null) {
            liquidacion = new Liquidacion();
            liquidacion.setEmpleado(empleado);
            liquidacion.setContrato(contrato);
            liquidacion.setFechaRegistro(LocalDate.now());
            liquidacion.setUsuarioRegistro(usuario);
        } else if (Long.valueOf(RhhEstadoLiquidacion.APROBADA).equals(liquidacion.getEstado())) {
            throw new IncomeException("La liquidacion " + liquidacion.getCodigo()
                    + " ya esta aprobada y no se puede recalcular.");
        } else if (Long.valueOf(RhhEstadoLiquidacion.REGISTRADA_EN_SUT).equals(liquidacion.getEstado())) {
            throw new IncomeException("La liquidacion " + liquidacion.getCodigo()
                    + " esta REGISTRADA EN EL SUT y no se puede recalcular.");
        } else if (Long.valueOf(RhhEstadoLiquidacion.PAGADA).equals(liquidacion.getEstado())) {
            throw new IncomeException("La liquidacion " + liquidacion.getCodigo()
                    + " esta PAGADA y no se puede recalcular.");
        } else if (Long.valueOf(RhhEstadoLiquidacion.ANULADA).equals(liquidacion.getEstado())) {
            // «Des-anular»: la fila se reutiliza limpia. El asiento anulado se suelta para poder contabilizar de nuevo.
            if (liquidacion.getAsiento() != null) {
                System.out.println("Liquidacion " + liquidacion.getCodigo() + " anulada que se recalcula: suelta el asiento anulado "
                        + liquidacion.getAsiento() + ".");
            }
            liquidacion.setAsiento(null);
            liquidacion.setIdPago(null);
            liquidacion.setFechaPago(null);
            liquidacion.setFechaAprobacion(null);
            liquidacion.setUsuarioAprueba(null);
            liquidacion.setUsuarioAnulacion(null);
            liquidacion.setFechaAnulacion(null);
            liquidacion.setMotivoAnulacion(null);
        }

        liquidacion.setFechaSalida(fechaSalida);
        liquidacion.setCausalTerminacion(causal);
        liquidacion.setFechaIngreso(fechaIngreso);
        liquidacion.setAniosServicio(RedondeoNomina.redondeaCantidad(Double.valueOf(aniosServicio)));
        liquidacion.setUltimaRemuneracion(ultimaRemuneracion);
        liquidacion.setTotalIngresos(ingresos);
        liquidacion.setTotalDescuentos(descuentos);
        liquidacion.setDesahucio(desahucio);
        liquidacion.setDespidoIntempestivo(despido);
        liquidacion.setJubilacionPatronal(jubilacion);
        liquidacion.setNeto(neto);
        liquidacion.setEstado(Long.valueOf(RhhEstadoLiquidacion.CALCULADA));
        if (observaciones != null) {
            liquidacion.setMotivo(observaciones);
        }

        if (persistir) {
            liquidacion = liquidacionDaoService.save(liquidacion, liquidacion.getCodigo());
            em.flush();
            detalleLiquidacionDaoService.eliminaCalculadosByLiquidacion(liquidacion.getCodigo());
            int orden = 1;
            for (RenglonCalculado rubro : rubros) {
                DetalleLiquidacion detalle = new DetalleLiquidacion();
                detalle.setLiquidacion(liquidacion);
                detalle.setConceptoNomina(conceptoPorCodigo(conceptos, rubro.getCodigoConcepto()));
                detalle.setDescripcion(rubro.getNombreConcepto());
                detalle.setTipoConcepto(rubro.getTipoConcepto());
                detalle.setBaseCalculo(rubro.getBase());
                detalle.setDias(rubro.getCantidad());
                detalle.setValor(rubro.getValor());
                detalle.setOrden(Integer.valueOf(orden++));
                detalle.setFechaRegistro(LocalDate.now());
                detalle.setUsuarioRegistro(usuario);
                detalleLiquidacionDaoService.save(detalle, detalle.getCodigo());
            }
            for (DetalleLiquidacion manual : manuales) {
                manual.setOrden(Integer.valueOf(orden++));
                detalleLiquidacionDaoService.save(manual, manual.getCodigo());
            }

            // ===== INICIO enganche valores no pagados (script e2-26, equipo omen-saa-2) =====
            for (ValorNoPagado valorNoPagado : valoresNoPagadosRetenidos) {
                valorNoPagado.setEstado(Long.valueOf(RhhEstadoValorNoPagado.FINIQUITADO));
                valorNoPagado.setLiquidacion(liquidacion);
                valorNoPagadoDaoService.save(valorNoPagado, valorNoPagado.getCodigo());
            }
            if (!valoresNoPagadosRetenidos.isEmpty()) {
                System.out.println(valoresNoPagadosRetenidos.size() + " valor(es) no pagado(s) del"
                        + " empleado " + empleado.getCodigo() + " absorbido(s) por el finiquito "
                        + liquidacion.getCodigo() + ".");
            }
            // ===== FIN enganche valores no pagados =====
        }

        return liquidacion;
    }

    /**
     * Indemnizacion por despido intempestivo (Art. 188 CT).
     *
     * @param remuneracion	: Ultima remuneracion
     * @param anios			: Anios de servicio
     * @param prnm			: Parametros del anio
     * @return				: El importe
     */
    private Double calculaIndemnizacion(Double remuneracion, double anios, ParametroNomina prnm) {
        double minimo = prnm.getIndemnizacionMinima() != null
                ? prnm.getIndemnizacionMinima().doubleValue() : 0D;
        double maximo = prnm.getIndemnizacionMaxima() != null
                ? prnm.getIndemnizacionMaxima().doubleValue() : Double.MAX_VALUE;
        double umbral = prnm.getAniosIndemnizacionMinima() != null
                ? prnm.getAniosIndemnizacionMinima().doubleValue() : 0D;

        double remuneraciones = anios < umbral ? minimo : Math.max(minimo, Math.min(anios, maximo));
        return RedondeoNomina.redondea(Double.valueOf(remuneracion.doubleValue() * remuneraciones));
    }

    /**
     * Agrega un rubro al finiquito, localizando su concepto por codigo alterno.
     *
     * <p><b>Es el unico sitio del modulo que localiza un concepto por <code>CPNMALTR</code>.</b>
     * Lo fija el §8 del plan, y el script 08 deja los rubros de liquidacion sin
     * <code>CPNMROLM</code> a proposito. Si se decide darles rol, este es el unico metodo que
     * cambia.</p>
     *
     * @param rubros	: Lista de rubros
     * @param conceptos	: Catalogo de conceptos de la empresa
     * @param alterno	: Codigo alterno del concepto
     * @param base		: Base del calculo
     * @param cantidad	: Dias o anios considerados
     * @param valor		: Importe
     */
    private void agrega(List<RenglonCalculado> rubros, List<ConceptoNomina> conceptos, int rolMotor,
            Double base, Double cantidad, Double valor) {
        ConceptoNomina concepto = conceptoPorRol(conceptos, rolMotor);
        RenglonCalculado rubro = new RenglonCalculado();
        // El DTO lleva el codigo ALTERNO, no la PK: es lo que pone el motor en
        // armaResultado, y RenglonCalculado lo comparten los dos. Si aqui fuera la PK, la
        // misma propiedad significaria cosas distintas segun quien la produjo.
        rubro.setCodigoConcepto(concepto != null ? concepto.getCodigoAlterno() : null);
        rubro.setNombreConcepto(concepto != null ? concepto.getNombre() : "Rubro con rol " + rolMotor);
        rubro.setTipoConcepto(concepto != null ? concepto.getTipoConcepto()
                : Long.valueOf(RhhTipoConceptoNomina.INGRESO));
        rubro.setBase(base);
        rubro.setCantidad(cantidad);
        rubro.setValor(valor);
        rubro.setOrden(Integer.valueOf(rubros.size() + 1));
        rubros.add(rubro);
    }

    /**
     * Variante de <code>agrega</code> que recibe la cantidad como primitivo.
     *
     * @param rubros	: Lista de rubros
     * @param conceptos	: Catalogo de conceptos
     * @param alterno	: Codigo alterno
     * @param base		: Base del calculo
     * @param cantidad	: Cantidad
     * @param valor		: Importe
     */
    private void agrega(List<RenglonCalculado> rubros, List<ConceptoNomina> conceptos, int rolMotor,
            Double base, double cantidad, Double valor) {
        agrega(rubros, conceptos, rolMotor, base, Double.valueOf(cantidad), valor);
    }

    /**
     * Porcentaje del aporte personal, con la misma precedencia que usa el motor mensual en
     * <code>porcentajeVigente</code>: <b>manda <code>CPNMPRCN</code>, con caida a la
     * parametria del anio</b>.
     *
     * <p>El concepto del script 22 nace con <code>CPNMPRCN</code> en <b>NULL</b> a proposito,
     * de modo que hoy el valor sale de <code>PRNM.aportePersonal</code> y sigue solo un cambio
     * de ley. Escribir 9,45 en el catalogo obligaria a acordarse de dos sitios, y el mensual y
     * el finiquito podrian quedar con tasas distintas sin que nada avisara. La anulacion por
     * empresa queda disponible sin estar usada.</p>
     *
     * <p>No se reutiliza <code>porcentajeEnParametria</code> del motor: es privado, el motor
     * esta congelado, y su tabla de roles no contempla el 31 --devolveria null--. El aporte del
     * finiquito es la misma tasa normativa que el del rol mensual, asi que su respaldo es
     * <code>PRNMAPPR</code>.</p>
     *
     * @param concepto	: Concepto del aporte, ya localizado por su rol
     * @param prnm		: Parametros del anio
     * @return			: El porcentaje vigente, o null si no hay ninguno
     */
    private Double porcentajeAporte(ConceptoNomina concepto, ParametroNomina prnm) {
        if (concepto != null && concepto.getPorcentaje() != null) {
            return concepto.getPorcentaje();
        }
        return prnm != null ? prnm.getAportePersonal() : null;
    }

    /**
     * Localiza un concepto por su rol del motor dentro del catalogo ya cargado.
     *
     * <p>Desde el script 17 los ocho rubros del finiquito tienen rol propio (23 a 30), asi
     * que <b>ya no queda ningun <code>CPNMALTR</code> literal en el modulo</b>. El indice
     * <code>UQ_CPNM_ROLM</code> garantiza que solo un concepto por empresa reclame cada rol.</p>
     *
     * @param conceptos	: Catalogo
     * @param rolMotor	: Detalle del rubro RHH_ROL_CONCEPTO_MOTOR
     * @return			: El concepto, o null
     */
    private ConceptoNomina conceptoPorRol(List<ConceptoNomina> conceptos, int rolMotor) {
        if (conceptos == null) {
            return null;
        }
        for (ConceptoNomina concepto : conceptos) {
            if (concepto.getRolMotor() != null
                    && concepto.getRolMotor().longValue() == rolMotor) {
                return concepto;
            }
        }
        return null;
    }

    /**
     * Un rubro EGRESO por cada descuento recurrente vigente con saldo, con su concepto y una descripcion legible.
     */
    private void agregaDescuentosRecurrentes(List<RenglonCalculado> rubros, Long idEmpleado) throws Throwable {
        List<DescuentoRecurrente> descuentos = descuentoRecurrenteDaoService.selectVigentesByEmpleado(idEmpleado);
        if (descuentos == null) {
            return;
        }
        for (DescuentoRecurrente descuento : descuentos) {
            if (descuento.getSaldo() == null || descuento.getSaldo().doubleValue() <= 0D) {
                continue;
            }
            ConceptoNomina concepto = descuento.getConceptoNomina();
            String nombre = concepto != null ? concepto.getNombre() : "Descuento recurrente";
            if (descuento.getNumero() != null && !descuento.getNumero().trim().isEmpty()) {
                nombre = nombre + " " + descuento.getNumero().trim();
            }
            RenglonCalculado rubro = new RenglonCalculado();
            rubro.setCodigoConcepto(concepto != null ? concepto.getCodigoAlterno() : null);
            rubro.setNombreConcepto(recortaBytes(nombre, BYTES_DESCRIPCION));
            rubro.setTipoConcepto(Long.valueOf(RhhTipoConceptoNomina.EGRESO));
            rubro.setValor(RedondeoNomina.redondea(descuento.getSaldo()));
            rubro.setOrden(Integer.valueOf(rubros.size() + 1));
            rubros.add(rubro);
        }
    }

    /**
     * Fondo de reserva de los dias pendientes con derecho (desde el dia siguiente al aniversario), con el porcentaje del rol.
     * Mensualizado: INGRESO. Acumulado en el IESS: INFORMATIVO, no suma al neto.
     */
    private void agregaFondoReserva(List<RenglonCalculado> rubros, List<ConceptoNomina> conceptos, ContratoEmpleado contrato,
            ParametroNomina prnm, LocalDate fechaIngreso, LocalDate desdePendiente, LocalDate fechaSalida,
            double diasTrabajados, Double remuneracion) throws Throwable {
        boolean mensualiza = Long.valueOf(com.saa.rubros.RhhModalidadFondosReserva.MENSUALIZADO)
                .equals(contrato.getModalidadFondosReserva());
        boolean acumula = Long.valueOf(com.saa.rubros.RhhModalidadFondosReserva.ACUMULADO_EN_EL_IESS)
                .equals(contrato.getModalidadFondosReserva());
        LocalDate desdeDerecho = fechaIngreso.plusYears(1).plusDays(1);
        if ((!mensualiza && !acumula) || diasTrabajados <= 0D || desdeDerecho.isAfter(fechaSalida)) {
            return;
        }
        double dias = diasTrabajados;
        if (desdeDerecho.isAfter(desdePendiente)) {
            dias = Math.min(diasTrabajados, Math.max(0D,
                    Math.min(fechaSalida.getDayOfMonth(), 30) - Math.min(desdeDerecho.getDayOfMonth(), 30) + 1D));
        }
        ConceptoNomina conceptoRol = conceptoPorRol(conceptos, RhhRolConceptoMotor.FONDOS_DE_RESERVA);
        Double porcentaje = conceptoRol != null && conceptoRol.getPorcentaje() != null
                ? conceptoRol.getPorcentaje() : prnm.getFondosReserva();
        if (porcentaje == null || dias <= 0D) {
            return;
        }
        Double base = RedondeoNomina.redondea(Double.valueOf(remuneracion.doubleValue() * dias / diasTrabajados));
        Double valor = RedondeoNomina.porcentaje(base, porcentaje);
        if (valor.doubleValue() <= 0D) {
            return;
        }
        if (conceptoPorRol(conceptos, RhhRolConceptoMotor.FINIQUITO_FONDOS_DE_RESERVA) == null) {
            throw new IncomeException("El colaborador tiene derecho a fondo de reserva (" + valor + ") y la empresa no tiene un"
                    + " concepto de nomina con rol de motor " + RhhRolConceptoMotor.FINIQUITO_FONDOS_DE_RESERVA
                    + ". Corra la semilla del finiquito antes de liquidar.");
        }
        agrega(rubros, conceptos, RhhRolConceptoMotor.FINIQUITO_FONDOS_DE_RESERVA, base, dias, valor);
        rubros.get(rubros.size() - 1).setTipoConcepto(Long.valueOf(
                mensualiza ? RhhTipoConceptoNomina.INGRESO : RhhTipoConceptoNomina.INFORMATIVO));
    }

    /**
     * Corte hasta el que el saldo de vacaciones ya trae acreditados los dias: solo con la ultima corrida OK del anio de la salida,
     * en devengo mensual y si el colaborador tiene saldo de ese anio. Nulo = se calcula como siempre.
     */
    private LocalDate corteVacacionesAcreditadas(Empleado empleado, ContratoEmpleado contrato, Long idEmpresa,
            LocalDate fechaSalida) throws Throwable {
        com.saa.model.rhh.CorridaAcreditacionVacaciones corrida = corridaAcreditacionVacacionesDaoService
                .selectUltimaOkByEmpresaAnio(idEmpresa, Integer.valueOf(fechaSalida.getYear()));
        if (corrida == null || corrida.getFechaCorte() == null || corrida.getModalidad() == null
                || corrida.getModalidad().intValue() != com.saa.rubros.RhhModalidadVacaciones.DEVENGO_MENSUAL
                || saldoVacacionesDaoService.selectByEmpleadoYAnio(empleado.getCodigo(),
                        Integer.valueOf(fechaSalida.getYear())) == null) {
            return null;
        }
        LocalDate corte = corrida.getFechaCorte();
        LocalDate finContrato = contrato.getFechaTerminacion() != null ? contrato.getFechaTerminacion() : contrato.getFechaFin();
        return finContrato != null && finContrato.isBefore(corte) ? finContrato : corte;
    }

    /**
     * Cancela los descuentos recurrentes vigentes del empleado.
     *
     * @param idEmpleado	: Id del empleado
     * @param usuario		: Usuario que ejecuta
     * @param idLiquidacion	: Finiquito que los descuenta
     * @return				: Numero de descuentos cancelados
     * @throws Throwable	: Excepcion
     */
    private int cancelaDescuentos(Long idEmpleado, String usuario, Long idLiquidacion) throws Throwable {
        List<DescuentoRecurrente> descuentos = descuentoRecurrenteDaoService
                .selectVigentesByEmpleado(idEmpleado);
        if (descuentos == null) {
            return 0;
        }
        int cancelados = 0;
        for (DescuentoRecurrente descuento : descuentos) {
            descuento.setSaldo(Double.valueOf(0D));
            descuento.setFechaFin(LocalDate.now());
            descuento.setObservacion(concatena(descuento.getObservacion(),
                    "Cancelado por liquidacion de haberes (" + usuario + ")"));
            em.merge(descuento);
            // El saldo ya se descontó en el acta: el descuento queda CANCELADO, sus cuotas DESCONTADAS y el anticipo
            // ligado CANCELADO, sin asiento (el del finiquito ya lo contabilizó). Misma transacción.
            anticipoEmpleadoService.cierraDescuentoPorFiniquito(descuento.getCodigo(), idLiquidacion);
            cancelados++;
        }
        return cancelados;
    }

    /**
     * Caduca los saldos de vacaciones del empleado: ya se pagaron en el finiquito.
     *
     * @param idEmpleado	: Id del empleado
     * @return				: Numero de saldos caducados
     */
    /**
     * Escribe los acumulados del finiquito.
     *
     * <p><b>Sin esto, quien sale por liquidacion no existe para el RDEP.</b> Los acumulados
     * solo se escribian al cerrar un periodo, y el mes en que alguien se va su finiquito no
     * pasa por ninguna nomina: Torres Chavez cobro 7.556,41 en enero de 2026 y para el
     * declarativo del SRI era como si no hubiera cobrado nada. El finiquito es la ultima
     * cosa que le pagamos y tiene que dejar la misma huella que un mes normal.</p>
     *
     * <p><b>Que se escribe y de donde sale, sin inventar reglas:</b> el gravado de IR es la
     * suma de los renglones de ingreso cuyo concepto esta marcado como gravado
     * --<code>CPNMIMIR</code>; hoy son la remuneracion pendiente y las vacaciones no
     * gozadas, y las indemnizaciones y los decimos quedan fuera, que es lo correcto--; el
     * aporte personal es el renglon del rol 31; y el imponible del IESS es la base sobre la
     * que ese aporte se calculo, no el total del finiquito.</p>
     *
     * <p><b>Idempotente</b>, como el cierre: se busca el acumulado de esa clave y se
     * actualiza. Ejecutar la salida dos veces no duplica --hoy no se puede, pero un reverso
     * y una reejecucion si--.</p>
     *
     * <p>Falla sin ruido y deja traza: no puede impedir una salida ya aprobada. Lo que no se
     * escribio se ve en el RDEP, que es donde importa.</p>
     *
     * @param liquidacion	: Liquidacion ya ejecutada
     * @param usuario		: Usuario que ejecuta
     * @return				: Cuantos acumulados se escribieron
     */
    private int escribeAcumuladosDelFiniquito(Liquidacion liquidacion, String usuario) {
        int escritos = 0;
        try {
            Empleado empleado = liquidacion.getEmpleado();
            LocalDate salida = liquidacion.getFechaSalida();
            if (empleado == null || salida == null) {
                return 0;
            }
            Integer anio = Integer.valueOf(salida.getYear());
            Integer mes = Integer.valueOf(salida.getMonthValue());

            double gravadoIr = 0D;
            double aportePersonal = 0D;
            double baseAporte = 0D;

            for (DetalleLiquidacion detalle : detalleLiquidacionDaoService.selectByLiquidacion(
                    liquidacion.getCodigo())) {
                ConceptoNomina concepto = detalle.getConceptoNomina();
                Double valor = detalle.getValor() != null ? detalle.getValor() : Double.valueOf(0D);
                if (concepto == null) {
                    continue;
                }
                boolean esIngreso = Long.valueOf(RhhTipoConceptoNomina.INGRESO)
                        .equals(detalle.getTipoConcepto());
                if (esIngreso && SI.equals(concepto.getImponibleIr())) {
                    gravadoIr += valor.doubleValue();
                }
                if (concepto.getRolMotor() != null
                        && concepto.getRolMotor().longValue() == RhhRolConceptoMotor.FINIQUITO_APORTE_PERSONAL) {
                    aportePersonal += valor.doubleValue();
                    if (detalle.getBaseCalculo() != null) {
                        baseAporte += detalle.getBaseCalculo().doubleValue();
                    }
                }
            }

            escritos += acumulaDelFiniquito(empleado, anio, mes, RhhTipoAcumulado.GRAVADO_IR,
                    RedondeoNomina.redondea(Double.valueOf(gravadoIr)), usuario);
            escritos += acumulaDelFiniquito(empleado, anio, mes, RhhTipoAcumulado.APORTE_PERSONAL,
                    RedondeoNomina.redondea(Double.valueOf(aportePersonal)), usuario);
            escritos += acumulaDelFiniquito(empleado, anio, mes, RhhTipoAcumulado.IMPONIBLE_IESS,
                    RedondeoNomina.redondea(Double.valueOf(baseAporte)), usuario);
        } catch (Throwable e) {
            System.out.println("Aviso: no se pudieron escribir los acumulados del finiquito "
                    + liquidacion.getCodigo() + "; el empleado no aparecera en el RDEP del anio."
                    + " Detalle: " + e.getMessage());
        }
        return escritos;
    }

    /**
     * Graba o actualiza un acumulado del finiquito. Los ceros no se escriben: una fila en
     * cero no aporta nada y ensucia el contraste de acumulados.
     *
     * @param empleado	: Empleado
     * @param anio		: Anio de la salida
     * @param mes		: Mes de la salida
     * @param tipo		: Tipo de acumulado
     * @param valor		: Importe
     * @param usuario	: Usuario
     * @return			: 1 si se escribio, 0 si no
     */
    private int acumulaDelFiniquito(Empleado empleado, Integer anio, Integer mes, int tipo,
            Double valor, String usuario) {
        if (valor == null || valor.doubleValue() == 0D) {
            return 0;
        }
        try {
            AcumuladoNomina acumulado = acumuladoNominaDaoService.selectByClave(empleado.getCodigo(),
                    anio, mes, Long.valueOf(tipo));
            if (acumulado == null) {
                acumulado = new AcumuladoNomina();
                acumulado.setEmpleado(empleado);
                acumulado.setAnio(anio);
                acumulado.setMes(mes);
                acumulado.setTipoAcumulado(Long.valueOf(tipo));
                acumulado.setEstado(Long.valueOf(Estado.ACTIVO));
            }
            acumulado.setValor(valor);
            acumulado.setFechaRegistro(LocalDateTime.now());
            acumulado.setUsuarioRegistro(usuario);
            acumuladoNominaDaoService.save(acumulado, acumulado.getCodigo());
            return 1;
        } catch (Throwable e) {
            System.out.println("Aviso: no se pudo escribir el acumulado tipo " + tipo
                    + " del finiquito de " + empleado.getIdentificacion() + ": " + e.getMessage());
            return 0;
        }
    }

    private int caducaSaldosVacaciones(Long idEmpleado) {
        return em.createQuery(" update SaldoVacaciones t "
                + " set    t.caducado = 'S' "
                + " where  t.empleado.codigo = :idEmpleado "
                + "        and (t.caducado is null or t.caducado <> 'S') ")
                .setParameter("idEmpleado", idEmpleado)
                .executeUpdate();
    }

    /**
     * Localiza la liquidacion de un contrato y fecha, si ya existe.
     *
     * @param idContrato	: Id del contrato
     * @param fechaSalida	: Fecha de salida
     * @return				: La liquidacion, o null
     */
    @SuppressWarnings("unchecked")
    private Liquidacion localizaLiquidacion(Long idContrato, LocalDate fechaSalida) {
        List<Liquidacion> lista = em.createQuery(" select t "
                + " from   Liquidacion t "
                + " where  t.contratoEmpleado.codigo = :idContrato "
                + "        and t.fechaSalida = :fechaSalida ")
                .setParameter("idContrato", idContrato)
                .setParameter("fechaSalida", fechaSalida)
                .getResultList();
        return lista.isEmpty() ? null : lista.get(0);
    }

    /**
     * Recupera la liquidacion y falla con mensaje explicito si no existe.
     *
     * @param idLiquidacion	: Id de la liquidacion
     * @return				: La liquidacion
     * @throws Throwable	: IncomeException si no existe
     */
    private Liquidacion recuperaLiquidacion(Long idLiquidacion) throws Throwable {
        Liquidacion liquidacion = liquidacionDaoService.selectById(idLiquidacion,
                NombreEntidadesRhh.LIQUIDACION);
        if (liquidacion == null) {
            throw new IncomeException("No existe la liquidacion " + idLiquidacion + ".");
        }
        return liquidacion;
    }

    /**
     * Arma el DTO de salida de la simulacion.
     *
     * @param liquidacion	: Liquidacion calculada
     * @param rubros		: Rubros del finiquito
     * @return				: El DTO
     */
    private ResultadoLiquidacion armaResultado(Liquidacion liquidacion, List<RenglonCalculado> rubros) {
        ResultadoLiquidacion resultado = new ResultadoLiquidacion();
        resultado.setIdEmpleado(liquidacion.getEmpleado() != null
                ? liquidacion.getEmpleado().getCodigo() : null);
        resultado.setFechaSalida(liquidacion.getFechaSalida());
        resultado.setCausal(liquidacion.getCausalTerminacion() != null
                ? liquidacion.getCausalTerminacion().getNombre() : null);
        resultado.setAniosServicio(liquidacion.getAniosServicio());
        resultado.setRubros(rubros);
        resultado.setTotalIngresos(liquidacion.getTotalIngresos());
        resultado.setTotalDescuentos(liquidacion.getTotalDescuentos());
        resultado.setNeto(liquidacion.getNeto());
        return resultado;
    }

    /**
     * Concatena una entrada a una observacion existente.
     *
     * @param actual	: Observacion actual
     * @param entrada	: Entrada nueva
     * @return			: La observacion con la entrada al final
     */
    private String concatena(String actual, String entrada) {
        if (actual == null || actual.trim().isEmpty()) {
            return entrada;
        }
        return actual + " | " + entrada;
    }

    /**
     * Localiza un concepto por el codigo alterno que el rubro ya lleva grabado.
     *
     * <p>No es una busqueda por valor de catalogo quemado: el alterno sale del propio concepto
     * que <code>agrega</code> localizo por rol un momento antes.</p>
     *
     * @param conceptos	: Catalogo
     * @param codigo		: Codigo alterno del concepto
     * @return			: El concepto, o null
     */
    private ConceptoNomina conceptoPorCodigo(List<ConceptoNomina> conceptos, Long codigo) {
        if (conceptos == null || codigo == null) {
            return null;
        }
        for (ConceptoNomina concepto : conceptos) {
            if (codigo.equals(concepto.getCodigoAlterno())) {
                return concepto;
            }
        }
        return null;
    }

    // =====================================================================
    // Decimo tercero pagado por anticipado (e3-21, §A3)
    // =====================================================================

    /** Estado PAGADA de una liquidacion de beneficio social (LQBSESTD). */
    private static final long LQBS_PAGADA = 2L;

    /** Diciembre: salida despues del 30-nov, donde se concilia el anticipo (A3.4). */
    private static final int MES_DICIEMBRE_FINIQUITO = 12;

    /**
     * LQBS del decimo tercero del anio dado, anticipada ('S'), PAGADA y sin ajuste aplicado
     * (LQBSVLAJ nulo). Null si no aplica.
     */
    private LiquidacionBeneficioSocial liquidacionAnticipadaPendiente(Long idEmpleado, int anio)
            throws Throwable {
        LiquidacionBeneficioSocial lqbs = liquidacionBeneficioSocialDaoService.selectByEmpleadoTipoAnio(
                idEmpleado, Long.valueOf(RhhTipoBeneficioSocial.DECIMO_TERCERO), Integer.valueOf(anio));
        if (lqbs == null || !SI.equals(lqbs.getAnticipado())
                || !Long.valueOf(LQBS_PAGADA).equals(lqbs.getEstado()) || lqbs.getValorAjuste() != null) {
            return null;
        }
        return lqbs;
    }

    /** Noviembre del anio (periodo mensual de la empresa) esta CERRADO. */
    private boolean noviembreCerradoFiniquito(Long idEmpresa, int anio) throws Throwable {
        Integer clave = Integer.valueOf(anio * 100 + 11);
        for (PeriodoNomina p : periodoNominaDaoService.selectMensualesEntre(idEmpresa, clave, clave)) {
            if (Long.valueOf(RhhEstadoPeriodoNomina.CERRADO).equals(p.getEstado())) {
                return true;
            }
        }
        return false;
    }

    // =====================================================================
    // Anular y pagar el finiquito (saaFE/docs/rrh/API-FINIQUITO-ANULAR-PAGAR.md)
    // =====================================================================

    /* (non-Javadoc)
     * @see com.saa.ejb.rhh.service.LiquidacionHaberesService#anular(java.lang.Long, java.lang.String, java.lang.String)
     */
    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public Liquidacion anular(Long idLiquidacion, String usuario, String motivo) throws Throwable {
        // U-4: lo primero, el usuario existe; sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        System.out.println("Ingresa al metodo anular de liquidacionHaberes service, liquidacion: " + idLiquidacion);

        if (motivo == null || motivo.replaceAll("\\s", "").length() < LARGO_MINIMO_MOTIVO) {
            throw new IncomeException("Debe indicar el motivo de la anulacion, con al menos " + LARGO_MINIMO_MOTIVO
                    + " caracteres sin contar espacios.");
        }
        motivo = recortaBytes(motivo.trim(), BYTES_MOTIVO);

        Liquidacion liquidacion = recuperaLiquidacion(idLiquidacion);
        long estado = liquidacion.getEstado() != null ? liquidacion.getEstado().longValue() : 0L;
        if (estado != RhhEstadoLiquidacion.BORRADOR && estado != RhhEstadoLiquidacion.CALCULADA
                && estado != RhhEstadoLiquidacion.APROBADA) {
            throw new IncomeException("El finiquito " + idLiquidacion + " esta en estado " + textoEstadoLiquidacion(estado)
                    + ": solo se anula en borrador, calculado o aprobado.");
        }

        // Salida no ejecutada POR ESTE finiquito. En borrador o calculado un contrato cerrado lo cerro otro finiquito.
        ContratoEmpleado contrato = liquidacion.getContrato();
        Empleado empleado = liquidacion.getEmpleado();
        boolean contratoCerrado = contrato != null && ESTADO_CONTRATO_CERRADO.equals(contrato.getEstado());
        boolean cesante = empleado != null && Long.valueOf(RhhEstadoEmpleado.CESANTE).equals(empleado.getEstado());
        if (estado == RhhEstadoLiquidacion.APROBADA && (contratoCerrado || cesante)) {
            throw new IncomeException("Ya se ejecuto la salida: el finiquito no se puede anular desde la pantalla.");
        }
        List<ValorNoPagado> ligados = valoresNoPagadosLigados(idLiquidacion);
        if (contratoCerrado && !ligados.isEmpty()) {
            throw new IncomeException("El finiquito tiene " + ligados.size() + " valores no pagados ligados y el colaborador"
                    + " ya salio: corrijalo con Sistemas.");
        }

        List<com.saa.model.cxp.PagoProgramado> vivos = pagoProgramadoDaoService
                .selectVigentesByOrigen(com.saa.rubros.OrigenPagoExterno.RHH_FINIQUITO, idLiquidacion);
        if (!vivos.isEmpty()) {
            com.saa.model.cxp.PagoProgramado pago = vivos.get(0);
            throw new IncomeException("El finiquito tiene el pago N.º " + pago.getId() + " en Tesoreria en estado "
                    + textoEstadoPago(pago.getEstado()) + ": anulelo o rechacelo en Tesoreria antes de anular el finiquito.");
        }

        // ASNTCDGO se conserva como pista; si el periodo esta mayorizado, anulaAsiento reversa.
        if (liquidacion.getAsiento() != null) {
            asientoService.anulaAsiento(liquidacion.getAsiento(), usuario,
                    "Anulación del finiquito " + idLiquidacion + ": " + motivo);
        }

        // Inverso del enganche de calcular: FINIQUITADO vuelve a RETENIDO y se desliga.
        for (ValorNoPagado valorNoPagado : ligados) {
            if (Long.valueOf(RhhEstadoValorNoPagado.FINIQUITADO).equals(valorNoPagado.getEstado())) {
                valorNoPagado.setEstado(Long.valueOf(RhhEstadoValorNoPagado.RETENIDO));
                valorNoPagado.setLiquidacion(null);
                valorNoPagadoDaoService.save(valorNoPagado, valorNoPagado.getCodigo());
            }
        }

        liquidacion.setEstado(Long.valueOf(RhhEstadoLiquidacion.ANULADA));
        liquidacion.setIdPago(null);
        liquidacion.setUsuarioAnulacion(usuario);
        liquidacion.setFechaAnulacion(LocalDateTime.now());
        liquidacion.setMotivoAnulacion(motivo);
        return liquidacionDaoService.save(liquidacion, liquidacion.getCodigo());
    }

    /* (non-Javadoc)
     * @see com.saa.ejb.rhh.service.LiquidacionHaberesService#pagar(java.lang.Long, java.lang.String, java.lang.Long)
     */
    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public Map<String, Object> pagar(Long idLiquidacion, String usuario, Long idUsuario) throws Throwable {
        // U-4: lo primero, los dos datos del usuario existen; sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        usuarioValidacionService.validarPorId(idUsuario);
        System.out.println("Ingresa al metodo pagar de liquidacionHaberes service, liquidacion: " + idLiquidacion);
        if (idUsuario == null) {
            throw new IncomeException("Falta idUsuario para registrar el pago en Tesoreria.");
        }

        Liquidacion liquidacion = recuperaLiquidacion(idLiquidacion);
        if (!Long.valueOf(RhhEstadoLiquidacion.APROBADA).equals(liquidacion.getEstado())) {
            throw new IncomeException("Solo se paga un finiquito APROBADO. El " + idLiquidacion + " esta en estado "
                    + textoEstadoLiquidacion(liquidacion.getEstado() != null ? liquidacion.getEstado().longValue() : 0L) + ".");
        }
        if (liquidacion.getAsiento() == null) {
            throw new IncomeException("El finiquito " + idLiquidacion + " no esta contabilizado: contabilicelo antes de pagarlo.");
        }
        // Pagar solo despues de la salida: si no, al confirmarse pasaria a PAGADA y ya no se podria ejecutar.
        ContratoEmpleado contrato = liquidacion.getContrato();
        Empleado colaborador = liquidacion.getEmpleado();
        if (contrato == null || !ESTADO_CONTRATO_CERRADO.equals(contrato.getEstado())
                || colaborador == null || !Long.valueOf(RhhEstadoEmpleado.CESANTE).equals(colaborador.getEstado())) {
            throw new IncomeException("Ejecute la salida antes de pagar el finiquito.");
        }
        double neto = liquidacion.getNeto() != null ? liquidacion.getNeto().doubleValue() : 0D;
        if (neto <= 0D) {
            throw new IncomeException("El neto del finiquito es " + neto + ": no hay nada que pagar. Un neto negativo es una"
                    + " cuenta por cobrar al excolaborador.");
        }

        Long idPago;
        List<com.saa.model.cxp.PagoProgramado> vivos = pagoProgramadoDaoService
                .selectVigentesByOrigen(com.saa.rubros.OrigenPagoExterno.RHH_FINIQUITO, idLiquidacion);
        if (!vivos.isEmpty()) {
            idPago = vivos.get(0).getId();
            System.out.println("El finiquito " + idLiquidacion + " ya tiene un pago vivo (" + idPago + "): no se crea otro.");
        } else {
            idPago = registraPagoDelFiniquito(liquidacion, Double.valueOf(neto), idUsuario);
        }

        liquidacion.setIdPago(idPago);
        liquidacion = liquidacionDaoService.save(liquidacion, liquidacion.getCodigo());
        llenaEstadoPago(liquidacion);

        Map<String, Object> resultado = new LinkedHashMap<String, Object>();
        resultado.put("liquidacion", liquidacion);
        resultado.put("idPago", idPago);
        return resultado;
    }

    /** Beneficiario desde la cuenta bancaria principal del empleado y una sola linea con el producto CFNMPRLQ. */
    private Long registraPagoDelFiniquito(Liquidacion liquidacion, Double neto, Long idUsuario) throws Throwable {
        Empleado empleado = liquidacion.getEmpleado();
        Long idEmpresa = empleado != null && empleado.getEmpresa() != null ? empleado.getEmpresa().getCodigo() : null;
        if (idEmpresa == null) {
            throw new IncomeException("El finiquito " + liquidacion.getCodigo() + " no tiene empresa: sin ella no se puede"
                    + " registrar el pago en la bandeja de Tesoreria.");
        }
        com.saa.model.rhh.CuentaBancariaEmpleado cuenta = null;
        for (com.saa.model.rhh.CuentaBancariaEmpleado candidata : cuentaBancariaEmpleadoDaoService
                .selectActivasByEmpleado(empleado.getCodigo())) {
            if (SI.equals(candidata.getPrincipal())) {
                cuenta = candidata;
                break;
            }
        }
        if (cuenta == null) {
            throw new IncomeException("El colaborador no tiene cuenta bancaria principal registrada.");
        }
        Long idProducto = contabilizacionNominaService.resolverProductoPagoFiniquito(idEmpresa);

        String nombre = cuenta.getTitular() != null ? cuenta.getTitular()
                : empleado.getApellidos() + " " + empleado.getNombres();
        com.saa.ejb.cxp.service.dto.BeneficiarioOcasional beneficiario = new com.saa.ejb.cxp.service.dto.BeneficiarioOcasional();
        beneficiario.setNombre(nombre);
        beneficiario.setIdentificacion(cuenta.getIdentificacionTitular() != null
                ? cuenta.getIdentificacionTitular() : empleado.getIdentificacion());
        if (cuenta.getBanco() != null) {
            beneficiario.setIdBancoExterno(cuenta.getBanco().getCodigo());
        }
        beneficiario.setTipoCuenta(cuenta.getTipoCuenta());
        beneficiario.setNumeroCuenta(cuenta.getNumeroCuenta());

        com.saa.ejb.cxp.service.dto.LineaContablePago linea = new com.saa.ejb.cxp.service.dto.LineaContablePago();
        linea.setIdProductoPago(idProducto);
        linea.setValor(neto);
        linea.setConcepto("Finiquito " + liquidacion.getCodigo() + " - " + nombre);
        List<com.saa.ejb.cxp.service.dto.LineaContablePago> desglose = new ArrayList<com.saa.ejb.cxp.service.dto.LineaContablePago>();
        desglose.add(linea);

        Map<String, Object> respuesta = pagoProgramadoService.registrarPagoDeOrigenExterno(
                com.saa.rubros.OrigenPagoExterno.RHH_FINIQUITO, liquidacion.getCodigo(), idEmpresa, null, neto,
                LocalDate.now().toString(), beneficiario, desglose, "Finiquito " + liquidacion.getCodigo(),
                idUsuario, false, null);
        Long idPago = (Long) respuesta.get("pago");
        if (idPago == null) {
            throw new IncomeException("El circuito de pagos no devolvio el pago generado para el finiquito "
                    + liquidacion.getCodigo() + ".");
        }
        return idPago;
    }

    /* (non-Javadoc)
     * @see com.saa.ejb.rhh.service.LiquidacionHaberesService#sincronizarPago(java.lang.Long, java.lang.String)
     */
    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public Liquidacion sincronizarPago(Long idLiquidacion, String usuario) throws Throwable {
        // U-4: lo primero, el usuario existe; sin usuario válido no se hace nada.
        usuario = usuarioValidacionService.validar(usuario);
        System.out.println("Ingresa al metodo sincronizarPago de liquidacionHaberes service, liquidacion: " + idLiquidacion);
        return sincroniza(recuperaLiquidacion(idLiquidacion));
    }

    /* (non-Javadoc)
     * @see com.saa.ejb.rhh.service.LiquidacionHaberesService#sincronizarPagoAlConsultar(java.lang.Long)
     */
    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public Liquidacion sincronizarPagoAlConsultar(Long idLiquidacion) throws Throwable {
        System.out.println("Ingresa al metodo sincronizarPagoAlConsultar de liquidacionHaberes service, liquidacion: " + idLiquidacion);
        return sincroniza(recuperaLiquidacion(idLiquidacion));
    }

    /** CONFIRMADO: PAGADA con la fecha del pago. RECHAZADO o ANULADO: suelta el pago. No genera asiento (lo hace Tesoreria). */
    private Liquidacion sincroniza(Liquidacion liquidacion) throws Throwable {
        if (liquidacion.getIdPago() == null) {
            return liquidacion;
        }
        com.saa.model.cxp.PagoProgramado pago = em.find(com.saa.model.cxp.PagoProgramado.class, liquidacion.getIdPago());
        if (pago == null || pago.getEstado() == null) {
            return liquidacion;
        }
        int estadoPago = pago.getEstado().intValue();
        if (Long.valueOf(RhhEstadoLiquidacion.APROBADA).equals(liquidacion.getEstado())) {
            if (estadoPago == com.saa.rubros.EstadoPagoProgramado.CONFIRMADO) {
                liquidacion.setEstado(Long.valueOf(RhhEstadoLiquidacion.PAGADA));
                liquidacion.setFechaPago(pago.getFechaRespuesta() != null ? pago.getFechaRespuesta() : pago.getFechaProgramada());
                liquidacion = liquidacionDaoService.save(liquidacion, liquidacion.getCodigo());
                System.out.println("Finiquito " + liquidacion.getCodigo() + " sincronizado: PAGADA.");
            } else if (estadoPago == com.saa.rubros.EstadoPagoProgramado.RECHAZADO
                    || estadoPago == com.saa.rubros.EstadoPagoProgramado.ANULADO) {
                liquidacion.setIdPago(null);
                liquidacion = liquidacionDaoService.save(liquidacion, liquidacion.getCodigo());
                System.out.println("Finiquito " + liquidacion.getCodigo() + " sincronizado: se suelta el pago rechazado o anulado.");
            }
        }
        llenaEstadoPago(liquidacion);
        return liquidacion;
    }

    private void llenaEstadoPago(Liquidacion liquidacion) {
        if (liquidacion.getIdPago() == null) {
            liquidacion.setEstadoPago(null);
            return;
        }
        com.saa.model.cxp.PagoProgramado pago = em.find(com.saa.model.cxp.PagoProgramado.class, liquidacion.getIdPago());
        liquidacion.setEstadoPago(pago != null ? textoEstadoPago(pago.getEstado()) : null);
    }

    @SuppressWarnings("unchecked")
    private List<ValorNoPagado> valoresNoPagadosLigados(Long idLiquidacion) {
        return em.createQuery("select v from ValorNoPagado v where v.liquidacion.codigo = :id")
                .setParameter("id", idLiquidacion)
                .getResultList();
    }

    private static String textoEstadoPago(Long estado) {
        if (estado == null) {
            return "SIN ESTADO";
        }
        switch (estado.intValue()) {
            case com.saa.rubros.EstadoPagoProgramado.POR_APROBAR:
                return "POR APROBAR";
            case com.saa.rubros.EstadoPagoProgramado.REGISTRADO:
                return "REGISTRADO";
            case com.saa.rubros.EstadoPagoProgramado.EN_ARCHIVO:
                return "EN ARCHIVO";
            case com.saa.rubros.EstadoPagoProgramado.CONFIRMADO:
                return "CONFIRMADO";
            case com.saa.rubros.EstadoPagoProgramado.RECHAZADO:
                return "RECHAZADO";
            case com.saa.rubros.EstadoPagoProgramado.ANULADO:
                return "ANULADO";
            default:
                return "ESTADO " + estado;
        }
    }

    private static String textoEstadoLiquidacion(long estado) {
        switch ((int) estado) {
            case RhhEstadoLiquidacion.BORRADOR:
                return "BORRADOR";
            case RhhEstadoLiquidacion.CALCULADA:
                return "CALCULADA";
            case RhhEstadoLiquidacion.APROBADA:
                return "APROBADA";
            case RhhEstadoLiquidacion.REGISTRADA_EN_SUT:
                return "REGISTRADA EN EL SUT";
            case RhhEstadoLiquidacion.PAGADA:
                return "PAGADA";
            case RhhEstadoLiquidacion.ANULADA:
                return "ANULADA";
            default:
                return String.valueOf(estado);
        }
    }

    /** Las columnas se miden en bytes: recorta sin partir un caracter. */
    private static String recortaBytes(String texto, int maximo) {
        int bytes = 0;
        int i = 0;
        while (i < texto.length()) {
            int punto = texto.codePointAt(i);
            bytes += punto < 0x80 ? 1 : punto < 0x800 ? 2 : punto < 0x10000 ? 3 : 4;
            if (bytes > maximo) {
                break;
            }
            i += Character.charCount(punto);
        }
        return texto.substring(0, i);
    }

    // =====================================================================
    // Rubros manuales y ajustes (solo en CALCULADA)
    // =====================================================================

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public Map<String, Object> agregarRubro(Long idLiquidacion, Long idConcepto, String descripcion, Double valor,
            String motivo, String usuario) throws Throwable {
        usuario = usuarioValidacionService.validar(usuario);
        System.out.println("Ingresa al metodo agregarRubro de liquidacionHaberes service, liquidacion: " + idLiquidacion);
        Liquidacion liquidacion = liquidacionEditable(idLiquidacion);
        motivo = exigeMotivo(motivo);
        if (valor == null || RedondeoNomina.redondea(valor).doubleValue() <= 0D) {
            throw new IncomeException("El valor del rubro debe ser mayor que cero.");
        }
        Long idEmpresa = liquidacion.getEmpleado() != null && liquidacion.getEmpleado().getEmpresa() != null
                ? liquidacion.getEmpleado().getEmpresa().getCodigo() : null;
        ConceptoNomina concepto = null;
        for (ConceptoNomina candidato : conceptoNominaDaoService.selectActivosByEmpresa(idEmpresa)) {
            if (candidato.getCodigo().equals(idConcepto)) {
                concepto = candidato;
                break;
            }
        }
        if (concepto == null || !admiteRubroManual(concepto)) {
            throw new IncomeException("El concepto " + idConcepto + " no se puede usar como rubro manual del finiquito.");
        }
        int orden = 0;
        for (DetalleLiquidacion detalle : detalleLiquidacionDaoService.selectByLiquidacion(idLiquidacion)) {
            if (detalle.getOrden() != null && detalle.getOrden().intValue() > orden) {
                orden = detalle.getOrden().intValue();
            }
        }
        DetalleLiquidacion detalle = new DetalleLiquidacion();
        detalle.setLiquidacion(liquidacion);
        detalle.setConceptoNomina(concepto);
        detalle.setDescripcion(recortaBytes(descripcion != null && !descripcion.trim().isEmpty()
                ? descripcion.trim() : concepto.getNombre(), BYTES_DESCRIPCION));
        detalle.setTipoConcepto(concepto.getTipoConcepto());
        detalle.setValor(RedondeoNomina.redondea(valor));
        detalle.setOrden(Integer.valueOf(orden + 1));
        detalle.setManual(SI);
        detalle.setMotivoAjuste(motivo);
        detalle.setFechaRegistro(LocalDate.now());
        detalle.setUsuarioRegistro(usuario);
        detalleLiquidacionDaoService.save(detalle, detalle.getCodigo());
        return recalculaTotales(liquidacion);
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public Map<String, Object> ajustarRubro(Long idLiquidacion, Long idDetalle, Double valor, String motivo, String usuario)
            throws Throwable {
        usuario = usuarioValidacionService.validar(usuario);
        System.out.println("Ingresa al metodo ajustarRubro de liquidacionHaberes service, liquidacion: " + idLiquidacion
                + ", rubro: " + idDetalle);
        Liquidacion liquidacion = liquidacionEditable(idLiquidacion);
        motivo = exigeMotivo(motivo);
        if (valor == null || valor.doubleValue() < 0D) {
            throw new IncomeException("El valor ajustado no puede ser vacio ni negativo.");
        }
        DetalleLiquidacion detalle = rubroDe(idLiquidacion, idDetalle);
        if (!SI.equals(detalle.getManual()) && detalle.getValorCalculado() == null) {
            detalle.setValorCalculado(detalle.getValor());
        }
        detalle.setValor(RedondeoNomina.redondea(valor));
        detalle.setMotivoAjuste(motivo);
        detalle.setUsuarioRegistro(usuario);
        detalleLiquidacionDaoService.save(detalle, detalle.getCodigo());
        return recalculaTotales(liquidacion);
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    public Map<String, Object> quitarRubro(Long idLiquidacion, Long idDetalle, String usuario) throws Throwable {
        usuario = usuarioValidacionService.validar(usuario);
        System.out.println("Ingresa al metodo quitarRubro de liquidacionHaberes service, liquidacion: " + idLiquidacion
                + ", rubro: " + idDetalle + ", usuario: " + usuario);
        Liquidacion liquidacion = liquidacionEditable(idLiquidacion);
        DetalleLiquidacion detalle = rubroDe(idLiquidacion, idDetalle);
        if (!SI.equals(detalle.getManual())) {
            throw new IncomeException("Solo se quitan rubros manuales. Un rubro calculado se ajusta.");
        }
        em.remove(em.contains(detalle) ? detalle : em.merge(detalle));
        em.flush();
        return recalculaTotales(liquidacion);
    }

    @Override
    @TransactionAttribute(TransactionAttributeType.SUPPORTS)
    public List<ConceptoNomina> conceptosManuales(Long idEmpresa) throws Throwable {
        System.out.println("Ingresa al metodo conceptosManuales de liquidacionHaberes service, empresa: " + idEmpresa);
        if (idEmpresa == null) {
            throw new IncomeException("Debe indicar la empresa.");
        }
        List<ConceptoNomina> permitidos = new ArrayList<ConceptoNomina>();
        for (ConceptoNomina concepto : conceptoNominaDaoService.selectActivosByEmpresa(idEmpresa)) {
            if (admiteRubroManual(concepto)) {
                permitidos.add(concepto);
            }
        }
        return permitidos;
    }

    private Liquidacion liquidacionEditable(Long idLiquidacion) throws Throwable {
        Liquidacion liquidacion = recuperaLiquidacion(idLiquidacion);
        if (!Long.valueOf(RhhEstadoLiquidacion.CALCULADA).equals(liquidacion.getEstado())) {
            throw new IncomeException("Los rubros solo se modifican en un finiquito CALCULADO. El " + idLiquidacion
                    + " esta en estado " + textoEstadoLiquidacion(liquidacion.getEstado() != null
                            ? liquidacion.getEstado().longValue() : 0L) + ".");
        }
        return liquidacion;
    }

    private String exigeMotivo(String motivo) throws IncomeException {
        if (motivo == null || motivo.trim().isEmpty()) {
            throw new IncomeException("Debe indicar el motivo.");
        }
        return recortaBytes(motivo.trim(), BYTES_MOTIVO_RUBRO);
    }

    private DetalleLiquidacion rubroDe(Long idLiquidacion, Long idDetalle) throws Throwable {
        for (DetalleLiquidacion detalle : detalleLiquidacionDaoService.selectByLiquidacion(idLiquidacion)) {
            if (detalle.getCodigo().equals(idDetalle)) {
                return detalle;
            }
        }
        throw new IncomeException("El rubro " + idDetalle + " no pertenece al finiquito " + idLiquidacion + ".");
    }

    /** INGRESO o EGRESO con rol de finiquito, el rol manual, o uno de los descuentos del rol. */
    static boolean admiteRubroManual(ConceptoNomina concepto) {
        Long tipo = concepto.getTipoConcepto();
        if (!Long.valueOf(RhhTipoConceptoNomina.INGRESO).equals(tipo)
                && !Long.valueOf(RhhTipoConceptoNomina.EGRESO).equals(tipo)) {
            return false;
        }
        if (concepto.getRolMotor() == null) {
            return false;
        }
        int rol = concepto.getRolMotor().intValue();
        return (rol >= RhhRolConceptoMotor.FINIQUITO_DECIMO_TERCERO && rol <= RhhRolConceptoMotor.FINIQUITO_APORTE_PERSONAL)
                || rol == RhhRolConceptoMotor.FINIQUITO_DECIMO_TERCERO_ANTICIPADO
                || rol == RhhRolConceptoMotor.FINIQUITO_MANUAL
                || (rol >= RhhRolConceptoMotor.PRESTAMO_QUIROGRAFARIO && rol <= RhhRolConceptoMotor.RETENCION_JUDICIAL);
    }

    /** Totales, neto y los tres importes de ley de la cabecera, a partir de los rubros grabados. */
    private Map<String, Object> recalculaTotales(Liquidacion liquidacion) throws Throwable {
        em.flush();
        List<DetalleLiquidacion> detalles = detalleLiquidacionDaoService.selectByLiquidacion(liquidacion.getCodigo());
        Double ingresos = Double.valueOf(0D);
        Double descuentos = Double.valueOf(0D);
        Double desahucio = Double.valueOf(0D);
        Double despido = Double.valueOf(0D);
        Double jubilacion = Double.valueOf(0D);
        for (DetalleLiquidacion detalle : detalles) {
            Long rol = detalle.getConceptoNomina() != null ? detalle.getConceptoNomina().getRolMotor() : null;
            if (Long.valueOf(RhhTipoConceptoNomina.EGRESO).equals(detalle.getTipoConcepto())) {
                descuentos = RedondeoNomina.suma(descuentos, detalle.getValor());
                continue;
            }
            if (rol != null && rol.intValue() == RhhRolConceptoMotor.FINIQUITO_FONDOS_DE_RESERVA
                    && Long.valueOf(RhhTipoConceptoNomina.INFORMATIVO).equals(detalle.getTipoConcepto())) {
                continue;
            }
            ingresos = RedondeoNomina.suma(ingresos, detalle.getValor());
            if (rol == null) {
                continue;
            }
            if (rol.intValue() == RhhRolConceptoMotor.FINIQUITO_DESAHUCIO) {
                desahucio = RedondeoNomina.suma(desahucio, detalle.getValor());
            } else if (rol.intValue() == RhhRolConceptoMotor.FINIQUITO_DESPIDO_INTEMPESTIVO) {
                despido = RedondeoNomina.suma(despido, detalle.getValor());
            } else if (rol.intValue() == RhhRolConceptoMotor.FINIQUITO_JUBILACION_PATRONAL) {
                jubilacion = RedondeoNomina.suma(jubilacion, detalle.getValor());
            }
        }
        liquidacion.setTotalIngresos(ingresos);
        liquidacion.setTotalDescuentos(descuentos);
        liquidacion.setDesahucio(desahucio);
        liquidacion.setDespidoIntempestivo(despido);
        liquidacion.setJubilacionPatronal(jubilacion);
        liquidacion.setNeto(RedondeoNomina.redondea(Double.valueOf(ingresos.doubleValue() - descuentos.doubleValue())));
        liquidacion = liquidacionDaoService.save(liquidacion, liquidacion.getCodigo());

        Map<String, Object> resultado = new LinkedHashMap<String, Object>();
        resultado.put("liquidacion", liquidacion);
        resultado.put("rubros", detalles);
        return resultado;
    }

}
