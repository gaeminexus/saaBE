package com.saa.ejb.rhh.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.rhh.dao.AcumuladoNominaDaoService;
import com.saa.ejb.rhh.dao.ConceptoFijoEmpleadoDaoService;
import com.saa.ejb.rhh.dao.ConceptoNominaDaoService;
import com.saa.ejb.rhh.dao.ContratoEmpleadoDaoService;
import com.saa.ejb.rhh.dao.CuotaDescuentoDaoService;
import com.saa.ejb.rhh.dao.HoraExtraDaoService;
import com.saa.ejb.rhh.dao.NominaDaoService;
import com.saa.ejb.rhh.dao.NovedadNominaDaoService;
import com.saa.ejb.rhh.dao.ParametroNominaDaoService;
import com.saa.ejb.rhh.dao.PeriodoNominaDaoService;
import com.saa.ejb.rhh.dao.ProvisionNominaDaoService;
import com.saa.ejb.rhh.dao.NovedadIessDaoService;
import com.saa.ejb.rhh.dao.ReglonNominaDaoService;
import com.saa.ejb.rhh.dao.ResumenNominaDaoService;
import com.saa.ejb.rhh.dao.ValorNoPagadoDaoService;
import com.saa.ejb.rhh.service.GeneracionRolPagoService;
import com.saa.ejb.rhh.service.NovedadIessService;
import com.saa.ejb.rhh.service.ProcesoNominaService;
import com.saa.ejb.rhh.service.RetencionRentaService;
import com.saa.ejb.rhh.util.RedondeoNomina;
import com.saa.model.rhh.AcumuladoNomina;
import com.saa.model.rhh.ConceptoFijoEmpleado;
import com.saa.model.rhh.ConceptoNomina;
import com.saa.model.rhh.ContratoEmpleado;
import com.saa.model.rhh.CuotaDescuento;
import com.saa.model.rhh.Empleado;
import com.saa.model.rhh.HoraExtra;
import com.saa.model.rhh.NombreEntidadesRhh;
import com.saa.model.rhh.Nomina;
import com.saa.model.rhh.NovedadIess;
import com.saa.model.rhh.NovedadNomina;
import com.saa.model.rhh.ParametroNomina;
import com.saa.model.rhh.PeriodoNomina;
import com.saa.model.rhh.ProvisionNomina;
import com.saa.model.rhh.ReglonNomina;
import com.saa.model.rhh.RenglonCalculado;
import com.saa.model.rhh.ResultadoCalculoNomina;
import com.saa.model.rhh.ResultadoCalculoPeriodo;
import com.saa.model.rhh.ValorNoPagado;
import com.saa.rubros.RhhBaseCalculo;
import com.saa.rubros.RhhCodigoAlternoConcepto;
import com.saa.rubros.RhhEstadoNomina;
import com.saa.rubros.RhhEstadoNovedadIess;
import com.saa.rubros.RhhEstadoValorNoPagado;
import com.saa.rubros.RhhEstadoPeriodoNomina;
import com.saa.rubros.RhhModoPeriodoNomina;
import com.saa.rubros.RhhModalidadDecimoCuarto;
import com.saa.rubros.RhhModalidadDecimoTercero;
import com.saa.rubros.RhhModalidadFondosReserva;
import com.saa.rubros.RhhOrigenRenglon;
import com.saa.rubros.RhhRolConceptoMotor;
import com.saa.rubros.RhhTipoAcumulado;
import com.saa.rubros.RhhTipoAusencia;
import com.saa.rubros.RhhTipoBeneficioSocial;
import com.saa.rubros.RhhTipoCalculoConcepto;
import com.saa.rubros.RhhTipoConceptoNomina;
import com.saa.rubros.RhhTipoHoraExtra;
import com.saa.rubros.RhhTipoProvision;
import com.saa.rubros.RhhTipoRelacionLaboral;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * @author GaemiSoft
 * <p>Implementacion del motor de calculo de nomina.</p>
 *
 * <h3>De donde sale cada numero</h3>
 *
 * <p>El motor no contiene ningun valor normativo. El sueldo sale del contrato; los dias y
 * horas base, el SBU, los topes y los plazos de <code>RHH.PRNM</code>; y el porcentaje de
 * cada concepto de <code>RHH.CPNM.CPNMPRCN</code>.</p>
 *
 * <p><b>Regla de precedencia del porcentaje</b> — el catalogo manda. Varios porcentajes
 * viven duplicados en <code>PRNM</code> y en <code>CPNM</code>: el aporte personal
 * (<code>PRNMAPPR</code> y el concepto de aporte personal), el patronal, el IECE, el SECAP y
 * los fondos de reserva. El motor usa <code>CPNMPRCN</code> y solo cae a <code>PRNM</code>
 * cuando el concepto no lo trae informado. La razon es que <code>PRNM</code> no puede
 * distinguir el IECE del SECAP —ambos son 0,50 % sobre la misma base— mientras que el
 * catalogo si, porque son dos filas distintas con su propia cuenta contable.
 * <code>validarPeriodo</code> avisa cuando las dos fuentes divergen.</p>
 *
 * <h3>Que concepto calcula que</h3>
 *
 * <p>El despacho es por <code>CPNMTPCL</code> (rubro RHH_TIPO_CALCULO_CONCEPTO):</p>
 *
 * <ul>
 *   <li><b>VALOR_FIJO</b> y <b>PORCENTAJE_SOBRE_BASE</b>: los resuelve el bucle generico
 *       de conceptos obligatorios.</li>
 *   <li><b>POR_CANTIDAD</b>: se alimenta de las horas extra aprobadas.</li>
 *   <li><b>TABLA_PROGRESIVA</b> y <b>DESDE_ACUMULADO</b>: los resuelven los pasos
 *       dedicados de impuesto a la renta y beneficios.</li>
 *   <li><b>FORMULA</b>: los decimos mensualizados, que tienen su propio paso.</li>
 *   <li><b>MANUAL</b>: solo entran por novedad del periodo o concepto fijo.</li>
 * </ul>
 */
@Stateless
public class ProcesoNominaServiceImpl implements ProcesoNominaService {

    /** U-4: todo proceso que graba valida el usuario PRIMERO. */
    @jakarta.ejb.EJB
    private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;

    @EJB
    private com.saa.ejb.rhh.service.ContabilizacionNominaService contabilizacionNominaService;

	/** Marca de "si" de las banderas S/N del esquema. */
	private static final String SI = "S";

	/** Marca de "no" de las banderas S/N del esquema. */
	private static final String NO = "N";

	/** Meses del anio, divisor de los decimos mensualizados. */
	private static final double MESES_ANIO = 12D;

	/**
	 * Roles del motor que generan un aporte sobre la base imponible del IESS, en el
	 * orden en que se presentan en el rol de pagos. El IECE y el SECAP comparten tipo,
	 * base y porcentaje: solo el rol los distingue.
	 */
	private static final int[] ROLES_APORTE = {
			RhhRolConceptoMotor.APORTE_PERSONAL,
			RhhRolConceptoMotor.APORTE_PATRONAL,
			RhhRolConceptoMotor.IECE,
			RhhRolConceptoMotor.SECAP };

	/**
	 * Parejas rol del motor y campo equivalente de PRNM, para la comprobacion de
	 * divergencia. Manda el catalogo; PRNM es el respaldo y el contraste.
	 */
	private static final int[] ROLES_CON_PORCENTAJE_EN_PRNM = {
			RhhRolConceptoMotor.APORTE_PERSONAL,
			RhhRolConceptoMotor.APORTE_PATRONAL,
			RhhRolConceptoMotor.IECE,
			RhhRolConceptoMotor.SECAP,
			RhhRolConceptoMotor.FONDOS_DE_RESERVA };

	@PersistenceContext
	private EntityManager em;

	@EJB
	private PeriodoNominaDaoService periodoNominaDaoService;

	@EJB
	private ParametroNominaDaoService parametroNominaDaoService;

	@EJB
	private ConceptoNominaDaoService conceptoNominaDaoService;

	@EJB
	private ContratoEmpleadoDaoService contratoEmpleadoDaoService;

	@EJB
	private NominaDaoService nominaDaoService;

	@EJB
	private ReglonNominaDaoService reglonNominaDaoService;

	@EJB
	private ProvisionNominaDaoService provisionNominaDaoService;

	@EJB
	private NovedadNominaDaoService novedadNominaDaoService;

	@EJB
	private HoraExtraDaoService horaExtraDaoService;

	@EJB
	private ConceptoFijoEmpleadoDaoService conceptoFijoEmpleadoDaoService;

	@EJB
	private CuotaDescuentoDaoService cuotaDescuentoDaoService;

	@EJB
	private AcumuladoNominaDaoService acumuladoNominaDaoService;

	@EJB
	private ResumenNominaDaoService resumenNominaDaoService;

	@EJB
	private RetencionRentaService retencionRentaService;

	/** Fase 5: emision del rol de pago al final de aprobarPeriodo. */
	@EJB
	private GeneracionRolPagoService generacionRolPagoService;

	@EJB
	private NovedadIessService novedadIessService;

	@EJB
	private NovedadIessDaoService novedadIessDaoService;

	// ===== INICIO enganche valores no pagados (script e2-26, equipo omen-saa-2) =====
	// Ver docs/logica-negocio/rhh/PLAN-VALORES-NO-PAGADOS.md §7.1.
	@EJB
	private ValorNoPagadoDaoService valorNoPagadoDaoService;

	// e3-21: decimo tercero pagado por anticipado (A2).
	@EJB
	private com.saa.ejb.rhh.service.BeneficioSocialService beneficioSocialService;

	@EJB
	private com.saa.ejb.rhh.dao.LiquidacionBeneficioSocialDaoService liquidacionBeneficioSocialDaoService;
	// ===== FIN enganche valores no pagados =====

	// =====================================================================
	// Validacion
	// =====================================================================

	/* (non-Javadoc)
	 * @see com.saa.ejb.rhh.service.ProcesoNominaService#validarPeriodo(java.lang.Long)
	 */
	@Override
	@TransactionAttribute(TransactionAttributeType.SUPPORTS)
	public List<String> validarPeriodo(Long idPeriodoNomina) throws Throwable {
		System.out.println("Ingresa al metodo validarPeriodo de procesoNomina service, periodo: " + idPeriodoNomina);
		List<String> mensajes = new ArrayList<String>();

		PeriodoNomina periodo = recuperaPeriodo(idPeriodoNomina);
		Long idEmpresa = periodo.getEmpresa() != null ? periodo.getEmpresa().getCodigo() : null;
		if (idEmpresa == null) {
			mensajes.add("El periodo no tiene empresa asignada (PRDNCDGO.PJRQCDGO).");
			return mensajes;
		}
		if (periodo.getFechaInicio() == null || periodo.getFechaFin() == null) {
			mensajes.add("El periodo no tiene fechas de inicio y fin.");
			return mensajes;
		}

		Integer anio = Integer.valueOf(periodo.getFechaFin().getYear());
		ParametroNomina prnm = parametroNominaDaoService.selectByAnio(idEmpresa, anio);
		if (prnm == null) {
			mensajes.add("No existen parametros de nomina (RHH.PRNM) para el anio " + anio + ".");
		} else {
			if (prnm.getDiasMes() == null || prnm.getDiasMes().intValue() <= 0) {
				mensajes.add("El parametro de dias base del mes (PRNMDIAS) esta vacio o es cero.");
			}
			if (prnm.getSbu() == null) {
				mensajes.add("El parametro del salario basico unificado (PRNMSBUU) esta vacio.");
			}
		}

		List<ConceptoNomina> conceptos = conceptoNominaDaoService.selectActivosByEmpresa(idEmpresa);
		if (conceptos == null || conceptos.isEmpty()) {
			mensajes.add("No hay conceptos de nomina activos (RHH.CPNM) para la empresa. Ejecute el script 08.");
		}

		List<ContratoEmpleado> contratos = contratoEmpleadoDaoService.selectActivosEnPeriodo(
				idEmpresa, periodo.getFechaInicio(), periodo.getFechaFin());
		if (contratos == null || contratos.isEmpty()) {
			mensajes.add("No hay contratos activos que se solapen con el periodo.");
		}

		// Divergencia entre el porcentaje del catalogo y el de la parametria del anio.
		// Aqui son informativas, con el prefijo "Aviso:", para que se pueda simular y
		// recalcular mientras se decide cual de las dos fuentes corregir. El bloqueo
		// real esta en aprobarPeriodo: calcular con una tasa vieja es recuperable,
		// aprobarla y contabilizarla no.
		if (prnm != null && conceptos != null) {
			for (String divergencia : comparaPorcentajes(conceptos, prnm)) {
				mensajes.add("Aviso: " + divergencia);
			}
		}

		System.out.println("validarPeriodo termino con " + mensajes.size() + " mensaje(s).");
		return mensajes;
	}

	/**
	 * Avisa cuando el porcentaje de un concepto difiere del equivalente de PRNM. No es un
	 * error: el catalogo manda. Es una alerta de que una de las dos fuentes quedo sin
	 * actualizar tras un cambio de normativa.
	 *
	 * @param conceptos	: Conceptos activos de la empresa
	 * @param prnm		: Parametros del anio
	 * @return			: Mensajes de divergencia; vacio si no hay
	 */
	private List<String> comparaPorcentajes(List<ConceptoNomina> conceptos, ParametroNomina prnm) {
		List<String> mensajes = new ArrayList<String>();
		for (int rol : ROLES_CON_PORCENTAJE_EN_PRNM) {
			ConceptoNomina concepto = conceptoPorRol(conceptos, rol);
			if (concepto == null || concepto.getPorcentaje() == null) {
				continue;
			}
			Double referencia = porcentajeEnParametria(Long.valueOf(rol), prnm);
			if (referencia != null && !RedondeoNomina.sonIguales(concepto.getPorcentaje(), referencia)) {
				mensajes.add("El concepto '" + concepto.getNombre() + "' tiene "
						+ concepto.getPorcentaje() + " % y la parametria del anio " + prnm.getAnio()
						+ " dice " + referencia + " %. El calculo usa el del catalogo."
						+ " Revise cual de las dos fuentes quedo sin actualizar.");
			}
		}
		return mensajes;
	}

	/**
	 * Devuelve las divergencias de porcentaje entre el catalogo y la parametria del
	 * anio de un periodo. Se usa dos veces con distinto rigor: como aviso informativo
	 * en validarPeriodo, y como bloqueo en aprobarPeriodo.
	 *
	 * @param periodo		: Periodo de nomina
	 * @return				: Divergencias encontradas; vacio si las dos fuentes coinciden
	 * @throws Throwable	: Excepcion
	 */
	private List<String> divergenciasDePorcentaje(PeriodoNomina periodo) throws Throwable {
		if (periodo.getEmpresa() == null || periodo.getFechaFin() == null) {
			return new ArrayList<String>();
		}
		Long idEmpresa = periodo.getEmpresa().getCodigo();
		Integer anio = Integer.valueOf(periodo.getFechaFin().getYear());
		ParametroNomina prnm = parametroNominaDaoService.selectByAnio(idEmpresa, anio);
		List<ConceptoNomina> conceptos = conceptoNominaDaoService.selectActivosByEmpresa(idEmpresa);
		if (prnm == null || conceptos == null) {
			return new ArrayList<String>();
		}
		return comparaPorcentajes(conceptos, prnm);
	}

	// =====================================================================
	// Calculo del periodo
	// =====================================================================

	/* (non-Javadoc)
	 * @see com.saa.ejb.rhh.service.ProcesoNominaService#calcularPeriodo(java.lang.Long, java.lang.String)
	 */
	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRED)
	public ResultadoCalculoPeriodo calcularPeriodo(Long idPeriodoNomina, String usuario) throws Throwable {
		// U-4: lo primero, el usuario existe; sin usuario válido no se hace nada.
		usuario = usuarioValidacionService.validar(usuario);
		System.out.println("Ingresa al metodo calcularPeriodo de procesoNomina service, periodo: " + idPeriodoNomina);

		PeriodoNomina periodo = recuperaPeriodo(idPeriodoNomina);
		exigeEstadoCalculable(periodo);

		List<String> problemas = validarPeriodo(idPeriodoNomina);
		List<String> errores = new ArrayList<String>();
		for (String problema : problemas) {
			// Los avisos de divergencia no bloquean el calculo; el resto si.
			if (problema.startsWith("Aviso:")) {
				errores.add(problema);
			} else {
				throw new IncomeException("No se puede calcular el periodo: " + problema);
			}
		}

		Long idEmpresa = periodo.getEmpresa().getCodigo();
		Integer anio = Integer.valueOf(periodo.getFechaFin().getYear());
		ParametroNomina prnm = parametroNominaDaoService.selectByAnio(idEmpresa, anio);
		List<ConceptoNomina> conceptos = conceptoNominaDaoService.selectActivosByEmpresa(idEmpresa);

		periodo.setEstado(Long.valueOf(RhhEstadoPeriodoNomina.EN_CALCULO));
		periodoNominaDaoService.save(periodo, periodo.getCodigo());

		// Idempotencia: se borran las provisiones del periodo completo antes de regenerar.
		provisionNominaDaoService.eliminaByPeriodo(idPeriodoNomina);

		List<ContratoEmpleado> contratos = contratoEmpleadoDaoService.selectActivosEnPeriodo(
				idEmpresa, periodo.getFechaInicio(), periodo.getFechaFin());

		Double totalIngresos = Double.valueOf(0D);
		Double totalDescuentos = Double.valueOf(0D);
		Double totalNeto = Double.valueOf(0D);
		Double totalPatronal = Double.valueOf(0D);
		int procesados = 0;
		int conError = 0;

		for (ContratoEmpleado contrato : contratos) {
			try {
				// Una nomina EXCLUIDA (excluirEmpleado) se respeta: no se recalcula ni cuenta en procesados ni en conError. Sigue con su estado, sus
				// totales en 0 y su observacion. Antes calculaContrato la reusaba y la ponia en CALCULADA: la exclusion duraba hasta el siguiente calculo.
				if (contrato.getEmpleado() != null && estaExcluida(idPeriodoNomina, contrato.getEmpleado().getCodigo())) {
					System.out.println("calcularPeriodo: se salta al empleado " + contrato.getEmpleado().getCodigo() + ", excluido del periodo.");
					continue;
				}
				Nomina nomina = calculaContrato(periodo, contrato, prnm, conceptos, usuario, true, true, null);
				generaVariacionIess(periodo, contrato, nomina, prnm, usuario, errores);
				procesados++;
			} catch (Throwable e) {
				conError++;
				String nombre = contrato.getEmpleado() != null
						? contrato.getEmpleado().getApellidos() + " " + contrato.getEmpleado().getNombres()
						: "contrato " + contrato.getCodigo();
				errores.add(nombre + ": " + e.getMessage());
				System.out.println("Error calculando " + nombre + ": " + e.getMessage());
			}
		}

		// RRHH #20 (9): la cabecera sale de lo GUARDADO en RHH.NMNA, no de lo acumulado en memoria sobre los contratos de esta corrida. Una nomina
		// de una corrida anterior de un contrato que ya no esta activo sigue en el detalle; antes no sumaba en la cabecera y cabecera y detalle
		// divergian sin ruido.
		Object[] sumas = actualizaCabecera(periodo);
		totalIngresos = periodo.getTotalIngresos();
		totalDescuentos = periodo.getTotalDescuentos();
		totalNeto = periodo.getTotalNeto();
		totalPatronal = periodo.getTotalPatronal();
		long enDetalle = ((Long) sumas[4]).longValue();
		String avisoConteo = avisoConteo(enDetalle, procesados);
		if (avisoConteo != null) {
			errores.add(avisoConteo);
		}
		periodo.setEstado(Long.valueOf(RhhEstadoPeriodoNomina.CALCULADO));
		periodoNominaDaoService.save(periodo, periodo.getCodigo());

		ResultadoCalculoPeriodo resultado = new ResultadoCalculoPeriodo();
		resultado.setIdPeriodo(idPeriodoNomina);
		resultado.setEmpleadosProcesados(Integer.valueOf(procesados));
		resultado.setEmpleadosConError(Integer.valueOf(conError));
		resultado.setTotalIngresos(totalIngresos);
		resultado.setTotalDescuentos(totalDescuentos);
		resultado.setTotalNeto(totalNeto);
		resultado.setTotalPatronal(totalPatronal);
		resultado.setErrores(errores);

		System.out.println("calcularPeriodo termino: " + procesados + " procesados, " + conError + " con error.");
		return resultado;
	}

	/**
	 * Escribe en el periodo (SIN guardarlo y SIN cambiar su estado) los totales y la cantidad de empleados que salen de lo guardado en RHH.NMNA
	 * (sumasByPeriodo, que deja afuera las EXCLUIDA y ANULADA). Lo usan calcularPeriodo y reincorporarEmpleado; el que llama guarda el periodo.
	 *
	 * @param periodo		: Periodo de nomina
	 * @return				: Las sumas del DAO (ingresos, descuentos, neto, patronal y cantidad de nominas)
	 * @throws Throwable	: Excepcion
	 */
	private Object[] actualizaCabecera(PeriodoNomina periodo) throws Throwable {
		em.flush();
		Object[] sumas = nominaDaoService.sumasByPeriodo(periodo.getCodigo());
		periodo.setTotalIngresos(RedondeoNomina.redondea((Double) sumas[0]));
		periodo.setTotalDescuentos(RedondeoNomina.redondea((Double) sumas[1]));
		periodo.setTotalNeto(RedondeoNomina.redondea((Double) sumas[2]));
		periodo.setTotalPatronal(RedondeoNomina.redondea((Double) sumas[3]));
		periodo.setNumeroEmpleados(Integer.valueOf((int) ((Long) sumas[4]).longValue()));
		return sumas;
	}

	/**
	 * Crea la novedad de variacion de sueldo por extras cuando el imponible del mes
	 * supera al sueldo declarado al IESS.
	 *
	 * <p><b>La variacion no se deduce del catalogo de conceptos, se deduce de la
	 * diferencia</b>, y por eso no hace falta marcar cada concepto como permanente o no.
	 * Para el IESS es variacion todo imponible por encima del sueldo declarado, venga de
	 * horas extras, de una subrogacion, de un encargo o de un bono ocasional. El sueldo
	 * declarado es <code>CNTESLRB x NVL(CNTEDIAD,30) / 30</code>: el referencial de
	 * treinta dias prorrateado a los dias que se declaran, que en jornada completa son
	 * los treinta y el prorrateo no hace nada.</p>
	 *
	 * <p><b>Esto no toca el calculo.</b> Se ejecuta despues de que la nomina esta hecha,
	 * lee sus totales y no los modifica. Si falla, el fallo va a la lista de avisos del
	 * resultado y el periodo se sigue calculando: una novedad que no se pudo crear no
	 * puede tumbar la nomina de nadie. Quien no deja pasar el hueco es
	 * <code>cerrarPeriodo</code>, que se niega a cerrar con novedades pendientes.</p>
	 *
	 * <p>Prueba negativa disponible: en los siete meses de 2026 de ASOPREP el imponible
	 * de todos coincide con su sueldo, asi que <b>este metodo no debe generar ni una
	 * sola novedad</b> al recalcular enero a julio. Si aparece alguna, o el imponible o
	 * el sueldo declarado del contrato estan mal.</p>
	 *
	 * @param periodo	: Periodo que se esta calculando
	 * @param contrato	: Contrato del empleado
	 * @param nomina	: Nomina ya calculada
	 * @param usuario	: Usuario que ejecuta
	 * @param errores	: Lista de avisos del resultado, donde se deja constancia si falla
	 */
	private void generaVariacionIess(PeriodoNomina periodo, ContratoEmpleado contrato,
			Nomina nomina, ParametroNomina prnm, String usuario, List<String> errores) {
		try {
			if (nomina == null || contrato == null || nomina.getBaseIess() == null
					|| contrato.getSalarioBase() == null || prnm == null
					|| prnm.getDiasMes() == null || prnm.getDiasMes().doubleValue() == 0D) {
				return;
			}
			// Los dias del mes salen de PRNMDMES, no de un 30 escrito aqui: es la misma
			// regla que gobierna el resto de la parametria.
			double diasMes = prnm.getDiasMes().doubleValue();
			double dias = contrato.getDiasDeclaradosIess() != null
					? contrato.getDiasDeclaradosIess().doubleValue()
					: diasMes;
			Double sueldoDeclarado = RedondeoNomina.redondea(Double.valueOf(
					contrato.getSalarioBase().doubleValue() * dias / diasMes));
			Double variacion = RedondeoNomina.redondea(Double.valueOf(
					nomina.getBaseIess().doubleValue() - sueldoDeclarado.doubleValue()));
			if (variacion.doubleValue() <= 0D) {
				// Una pasada anterior pudo dejar una PENDIENTE que este recalculo ya no justifica
				// (caso Diana: vacaciones sumadas al sueldo completo). Se anula; las ENVIADA o
				// ACEPTADA no se tocan.
				novedadIessService.anularVariacionPorExtrasPendiente(contrato.getCodigo(),
						periodo.getFechaInicio(), periodo.getFechaFin(), usuario);
				return;
			}
			// Robustez: se verifica ANTES, sin lanzar. Una excepcion de aplicacion (rollback=true) o de sistema que salga del EJB deja rollback-only la
			// transaccion del calculo aunque se atrape aqui. Con la verificacion el aviso sale y nada se marca. NO se pasa a REQUIRES_NEW: dejaria
			// variaciones huerfanas si la nomina se deshace.
			String problema = novedadIessService.verificarGeneracionVariacion(contrato.getCodigo());
			if (problema != null) {
				String nombreContrato = contrato.getEmpleado() != null
						? contrato.getEmpleado().getApellidos() + " " + contrato.getEmpleado().getNombres()
						: "contrato " + contrato.getCodigo();
				errores.add("Aviso: no se pudo generar la novedad de variacion al IESS de " + nombreContrato + ": " + problema);
				System.out.println("Aviso: no se genera la novedad de variacion al IESS de " + nombreContrato + ": " + problema);
				return;
			}
			novedadIessService.generarVariacionPorExtras(contrato.getCodigo(), periodo.getFechaFin(),
					variacion, periodo.getFechaInicio(), periodo.getFechaFin(), usuario);
		} catch (Throwable e) {
			String nombre = contrato != null && contrato.getEmpleado() != null
					? contrato.getEmpleado().getApellidos() + " " + contrato.getEmpleado().getNombres()
					: "contrato " + (contrato != null ? contrato.getCodigo() : null);
			errores.add("Aviso: no se pudo generar la novedad de variacion al IESS de " + nombre
					+ ": " + e.getMessage());
			System.out.println("Aviso: fallo la novedad de variacion al IESS de " + nombre
					+ ": " + e.getMessage());
		}
	}

	/* (non-Javadoc)
	 * @see com.saa.ejb.rhh.service.ProcesoNominaService#recalcularEmpleado(java.lang.Long, java.lang.Long, boolean, java.lang.String)
	 */
	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
	public ResultadoCalculoNomina recalcularEmpleado(Long idPeriodoNomina, Long idEmpleado,
			boolean preservarManuales, String usuario) throws Throwable {
		// U-4: lo primero, el usuario existe; sin usuario válido no se hace nada.
		usuario = usuarioValidacionService.validar(usuario);
		System.out.println("Ingresa al metodo recalcularEmpleado, periodo: " + idPeriodoNomina
				+ ", empleado: " + idEmpleado);

		PeriodoNomina periodo = recuperaPeriodo(idPeriodoNomina);
		exigeEstadoCalculable(periodo);
		// Antes de borrar nada: un excluido no se recalcula (la unica forma de deshacer la exclusion no existe todavia).
		if (estaExcluida(idPeriodoNomina, idEmpleado)) {
			throw new IncomeException("El colaborador esta excluido de este periodo y no se recalcula.");
		}

		Long idEmpresa = periodo.getEmpresa().getCodigo();
		Integer anio = Integer.valueOf(periodo.getFechaFin().getYear());
		ParametroNomina prnm = parametroNominaDaoService.selectByAnio(idEmpresa, anio);
		List<ConceptoNomina> conceptos = conceptoNominaDaoService.selectActivosByEmpresa(idEmpresa);

		ContratoEmpleado contrato = localizaContrato(periodo, idEmpresa, idEmpleado);
		provisionNominaDaoService.eliminaByPeriodoYEmpleado(idPeriodoNomina, idEmpleado);

		List<ReglonNomina> renglones = new ArrayList<ReglonNomina>();
		Nomina nomina = calculaContrato(periodo, contrato, prnm, conceptos, usuario, true, preservarManuales, renglones);
		// Se alinea con un recalculo del periodo: la novedad de variacion al IESS se genera en el momento (sus avisos van a las advertencias) y la
		// cabecera del periodo se actualiza desde el detalle, sin cambiar su estado.
		List<String> avisos = new ArrayList<String>();
		generaVariacionIess(periodo, contrato, nomina, prnm, usuario, avisos);
		actualizaCabecera(periodo);
		periodoNominaDaoService.save(periodo, periodo.getCodigo());
		ResultadoCalculoNomina resultado = armaResultado(nomina, renglones);
		agregaAvisos(resultado, avisos);
		return resultado;
	}

	/** Agrega a las advertencias del resultado los avisos de una generacion (la variacion al IESS), sin perder las que ya traia. */
	static void agregaAvisos(ResultadoCalculoNomina resultado, List<String> avisos) {
		if (avisos == null || avisos.isEmpty()) {
			return;
		}
		List<String> todas = new ArrayList<String>();
		if (resultado.getAdvertencias() != null) {
			todas.addAll(resultado.getAdvertencias());
		}
		todas.addAll(avisos);
		resultado.setAdvertencias(todas);
	}

	/* (non-Javadoc)
	 * @see com.saa.ejb.rhh.service.ProcesoNominaService#simular(java.lang.Long, java.lang.Long)
	 */
	@Override
	@TransactionAttribute(TransactionAttributeType.SUPPORTS)
	public ResultadoCalculoNomina simular(Long idContrato, Long idPeriodoNomina, String usuario) throws Throwable {
		// U-4: la simulación puede generar la proyección de renta del empleado si no existe: pide usuario y lo valida primero.
		usuario = usuarioValidacionService.validar(usuario);
		System.out.println("Ingresa al metodo simular, contrato: " + idContrato
				+ ", periodo: " + idPeriodoNomina);

		PeriodoNomina periodo = recuperaPeriodo(idPeriodoNomina);
		ContratoEmpleado contrato = em.find(ContratoEmpleado.class, idContrato);
		if (contrato == null) {
			throw new IncomeException("No existe el contrato " + idContrato + ".");
		}
		Long idEmpresa = periodo.getEmpresa() != null ? periodo.getEmpresa().getCodigo() : null;
		Integer anio = Integer.valueOf(periodo.getFechaFin().getYear());
		ParametroNomina prnm = parametroNominaDaoService.selectByAnio(idEmpresa, anio);
		List<ConceptoNomina> conceptos = conceptoNominaDaoService.selectActivosByEmpresa(idEmpresa);

		// persistir = false: no se toca la base, es solo previsualizacion.
		List<ReglonNomina> renglones = new ArrayList<ReglonNomina>();
		Nomina nomina = calculaContrato(periodo, contrato, prnm, conceptos, usuario, false, false, renglones);
		ResultadoCalculoNomina resultado = armaResultado(nomina, renglones);
		// La simulacion no escribe, asi que no rompe la exclusion; solo se avisa que el calculo del periodo no incluira a este colaborador.
		if (contrato.getEmpleado() != null && estaExcluida(idPeriodoNomina, contrato.getEmpleado().getCodigo())) {
			agregaAvisoDeExcluido(resultado);
		}
		return resultado;
	}

	/** Agrega a las advertencias de la simulacion el aviso de que el colaborador esta excluido del periodo. */
	static void agregaAvisoDeExcluido(ResultadoCalculoNomina resultado) {
		List<String> avisos = new ArrayList<String>();
		if (resultado.getAdvertencias() != null) {
			avisos.addAll(resultado.getAdvertencias());
		}
		avisos.add("El colaborador esta excluido de este periodo: el calculo del periodo no lo incluira.");
		resultado.setAdvertencias(avisos);
	}

	/**
	 * @param idPeriodoNomina	: Id del periodo
	 * @param idEmpleado		: Id del empleado
	 * @return					: true si el empleado tiene en el periodo una nomina en estado EXCLUIDA (nominaDaoService no lanza por «sin fila»: devuelve null)
	 * @throws Throwable		: Excepcion
	 */
	private boolean estaExcluida(Long idPeriodoNomina, Long idEmpleado) throws Throwable {
		Nomina nomina = nominaDaoService.selectByPeriodoYEmpleado(idPeriodoNomina, idEmpleado);
		return nomina != null && Long.valueOf(RhhEstadoNomina.EXCLUIDA).equals(nomina.getEstado());
	}

	// =====================================================================
	// Maquina de estados del periodo
	// =====================================================================

	/* (non-Javadoc)
	 * @see com.saa.ejb.rhh.service.ProcesoNominaService#aprobarPeriodo(java.lang.Long, java.lang.String)
	 */
	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRED)
	public void aprobarPeriodo(Long idPeriodoNomina, String usuario) throws Throwable {
		// U-4: lo primero, el usuario existe; sin usuario válido no se hace nada.
		usuario = usuarioValidacionService.validar(usuario);
		System.out.println("Ingresa al metodo aprobarPeriodo, periodo: " + idPeriodoNomina);
		PeriodoNomina periodo = recuperaPeriodo(idPeriodoNomina);
		if (!Long.valueOf(RhhEstadoPeriodoNomina.CALCULADO).equals(periodo.getEstado())) {
			throw new IncomeException("El periodo debe estar CALCULADO para aprobarse. Estado actual: "
					+ periodo.getEstado());
		}

		// Aqui la divergencia de porcentajes SI bloquea. En validarPeriodo es solo un
		// aviso, porque calcular con una tasa desactualizada se corrige recalculando;
		// aprobar y contabilizar con ella, no. Este es el ultimo punto reversible.
		List<String> divergencias = divergenciasDePorcentaje(periodo);
		if (!divergencias.isEmpty()) {
			StringBuilder mensaje = new StringBuilder();
			mensaje.append("No se puede aprobar el periodo: el porcentaje de ")
					.append(divergencias.size())
					.append(" concepto(s) no coincide con la parametria del anio.")
					.append(" Corrija RHH.CPNM o RHH.PRNM y recalcule antes de aprobar:\n");
			for (String divergencia : divergencias) {
				mensaje.append("  ").append(divergencia).append("\n");
			}
			throw new IncomeException(mensaje.toString());
		}

		periodo.setEstado(Long.valueOf(RhhEstadoPeriodoNomina.APROBADO));
		periodo.setFechaAprobacion(LocalDate.now());
		periodo.setUsuarioAprueba(usuario);
		periodoNominaDaoService.save(periodo, periodo.getCodigo());

		// Fase 5: el rol de pago se emite AQUI, no antes. Es el documento que el empleado
		// firma, y no debe existir mientras el calculo todavia se puede recalcular. La
		// generacion es idempotente, asi que reabrir, recalcular y volver a aprobar
		// actualiza el rol en vez de duplicarlo.
		int roles = generacionRolPagoService.generarRoles(idPeriodoNomina, usuario);
		System.out.println("aprobarPeriodo emitio " + roles + " rol(es) de pago.");
	}

	/* (non-Javadoc)
	 * @see com.saa.ejb.rhh.service.ProcesoNominaService#reabrirPeriodo(java.lang.Long, java.lang.String, java.lang.String)
	 */
	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRED)
	public void reabrirPeriodo(Long idPeriodoNomina, String motivo, String usuario) throws Throwable {
		// U-4: lo primero, el usuario existe; sin usuario válido no se hace nada.
		usuario = usuarioValidacionService.validar(usuario);
		System.out.println("Ingresa al metodo reabrirPeriodo, periodo: " + idPeriodoNomina);
		if (motivo == null || motivo.trim().isEmpty()) {
			throw new IncomeException("La reapertura de un periodo exige un motivo.");
		}
		PeriodoNomina periodo = recuperaPeriodo(idPeriodoNomina);
		if (Long.valueOf(RhhEstadoPeriodoNomina.PAGADO).equals(periodo.getEstado())) {
			throw new IncomeException("Un periodo PAGADO no se puede reabrir.");
		}
		// El cierre escribio acumulados: hay que retirarlos o el recalculo los duplica.
		int borrados = acumuladoNominaDaoService.eliminaByPeriodo(idPeriodoNomina);
		System.out.println("reabrirPeriodo retiro " + borrados + " acumulado(s) del periodo.");
		// e3-21: si este era el cierre de diciembre, el ajuste del decimo tercero anticipado que grabo se
		// retira: al recalcular, el rol lo vuelve a generar (la liquidacion queda pendiente de ajuste).
		if (periodo.getMes() != null && periodo.getMes().intValue() == MES_DICIEMBRE) {
			for (com.saa.model.rhh.LiquidacionBeneficioSocial lqbs
					: liquidacionBeneficioSocialDaoService.selectByPeriodoAjuste(idPeriodoNomina)) {
				lqbs.setValorAjuste(null);
				lqbs.setPeriodoAjuste(null);
				liquidacionBeneficioSocialDaoService.save(lqbs, lqbs.getCodigo());
			}
		}

		periodo.setEstado(Long.valueOf(RhhEstadoPeriodoNomina.CALCULADO));
		periodo.setFechaCierre(null);
		periodo.setUsuarioCierra(null);
		periodo.setObservaciones(com.saa.ejb.rhh.util.ObservacionNomina.ajustar("Reabierto por " + usuario + ": " + motivo));
		periodoNominaDaoService.save(periodo, periodo.getCodigo());
	}

	/**
	 * Se niega a cerrar el periodo si quedan novedades del IESS sin reportar.
	 *
	 * <p><b>Es la regla que habria evitado marzo.</b> La planilla del 2026-03 declaro a
	 * Castro Arce y a Cevallos Aleman con sueldo entero y treinta dias porque nadie
	 * registro el aviso de salida dentro del plazo; el IESS siguio usando el sueldo que
	 * tenia y ASOPREP pago 208,22 de mas. La novedad existia en el sistema, en estado
	 * PENDIENTE, y nada impidio cerrar el mes por encima de ella.</p>
	 *
	 * <p><b>PENDIENTE y RECHAZADA cuentan las dos.</b> Una novedad que el IESS devolvio
	 * rechazada no esta reportada: esta peor que pendiente, porque alguien ya creyo
	 * haberla mandado. Dejarla fuera del filtro seria dar por bueno justo el caso que mas
	 * vigilancia necesita.</p>
	 *
	 * <p>La ventana es <code>NVISFCHC entre la fecha de inicio y la de fin del periodo</code>,
	 * la misma que usan la pantalla de novedades del mes y el exportador batch. Si aqui se
	 * definiera de otro modo, esta regla dejaria pasar lo que aquella pantalla muestra.</p>
	 *
	 * <h3>En modo historico NO bloquea: avisa</h3>
	 *
	 * <p><b>La regla existe para impedir cerrar un mes mientras al IESS todavia se le puede
	 * informar.</b> En un periodo historico eso ya no se cumple: enero de 2026 mirado desde
	 * agosto tiene el plazo vencido hace siete meses, y bloquear no informa a nadie — solo
	 * impide registrar lo que paso.</p>
	 *
	 * <p><b>En un periodo historico una novedad sin reportar es un hecho registrado, no una
	 * tarea pendiente</b>, y el regimen historico guarda lo que ocurrio. Las cuatro novedades
	 * vencidas de 2026 se quedan PENDIENTE y sin fecha de reporte para siempre: son la
	 * evidencia de los 208,22 que ASOPREP pago de mas y de los dos avisos de enero que
	 * tampoco se presentaron. Marcarlas enviadas falsearia una fecha ante el IESS; anularlas
	 * diria que no correspondian, y correspondian.</p>
	 *
	 * <p>Se deja constancia por dos vias: el log enumera cada una, y las observaciones del
	 * periodo quedan con el numero. Un cierre que ignora algo en silencio es lo que se estaba
	 * evitando; uno que lo deja escrito, no.</p>
	 *
	 * @param periodo		: Periodo que se intenta cerrar
	 * @return				: Aviso para el cierre si es historico y quedan novedades, o null
	 * @throws Throwable	: IncomeException con cuantas son y de quien, solo en modo productivo
	 */
	private String exigeNovedadesIessReportadas(PeriodoNomina periodo) throws Throwable {
		List<Long> sinReportar = List.of(Long.valueOf(RhhEstadoNovedadIess.PENDIENTE),
				Long.valueOf(RhhEstadoNovedadIess.RECHAZADA));
		List<NovedadIess> novedades = novedadIessDaoService.selectByVentana(
				periodo.getEmpresa().getCodigo(), periodo.getFechaInicio(), periodo.getFechaFin(),
				sinReportar);
		if (novedades == null || novedades.isEmpty()) {
			return null;
		}
		// El mensaje dice cuantas y de quien: un "hay novedades pendientes" obliga a ir a
		// buscarlas y es la clase de aviso que se termina ignorando.
		StringBuilder detalle = new StringBuilder();
		for (NovedadIess novedad : novedades) {
			if (detalle.length() > 0) {
				detalle.append("; ");
			}
			String nombre = novedad.getEmpleado() != null
					? novedad.getEmpleado().getApellidos() + " " + novedad.getEmpleado().getNombres()
					: "empleado sin identificar";
			detalle.append(nombre).append(" (tipo ").append(novedad.getTipoNovedad());
			if (novedad.getFechaLimite() != null) {
				detalle.append(", limite ").append(novedad.getFechaLimite());
			}
			detalle.append(", estado ").append(novedad.getEstado()).append(")");
		}
		// MODO HISTORICO: NO BLOQUEA, AVISA. El plazo legal ya vencio; impedir el cierre no
		// informa al IESS, solo impide registrar lo que paso.
		if (esHistorico(periodo)) {
			System.out.println("Aviso: el periodo " + periodo.getCodigo() + " se cierra en modo"
					+ " HISTORICO con " + novedades.size() + " novedad(es) del IESS sin reportar."
					+ " El plazo legal ya vencio: quedan como evidencia de lo que no se declaro."
					+ " Son: " + detalle);
			return "Cerrado con " + novedades.size() + " novedad(es) del IESS sin declarar"
					+ " (periodo historico, plazo vencido).";
		}

		throw new IncomeException("No se puede cerrar el periodo: quedan " + novedades.size()
				+ " novedades del IESS sin reportar (PENDIENTE o RECHAZADA) con fecha de hecho"
				+ " dentro del periodo. Reportelas en el portal del IESS y marquelas como"
				+ " enviadas o aceptadas, o anulelas si no corresponden. Son: " + detalle);
	}

	/**
	 * El periodo no genera contabilidad: es historico.
	 *
	 * <p>Misma definicion que usa <code>ContabilizacionNominaServiceImpl</code>, y con el
	 * mismo criterio para el nulo: los periodos creados antes de que existiera la columna se
	 * tratan como historicos.</p>
	 *
	 * @param periodo	: Periodo de nomina
	 * @return			: true si es historico
	 */
	private boolean esHistorico(PeriodoNomina periodo) {
		return periodo.getModo() == null
				|| Long.valueOf(RhhModoPeriodoNomina.HISTORICO_SIN_CONTABILIZAR).equals(periodo.getModo());
	}

	/* (non-Javadoc)
	 * @see com.saa.ejb.rhh.service.ProcesoNominaService#cerrarPeriodo(java.lang.Long, java.lang.String)
	 */
	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRED)
	public void cerrarPeriodo(Long idPeriodoNomina, String usuario) throws Throwable {
		// U-4: lo primero, el usuario existe; sin usuario válido no se hace nada.
		usuario = usuarioValidacionService.validar(usuario);
		System.out.println("Ingresa al metodo cerrarPeriodo, periodo: " + idPeriodoNomina);
		PeriodoNomina periodo = recuperaPeriodo(idPeriodoNomina);

		Long estado = periodo.getEstado();
		// Decision del usuario 2026-09-09: cerrar sin haber pagado es lo que produjo el
		// incidente que este cambio corrige (e2-31) - el periodo quedaba CERRADO habiendo
		// saltado la orden de pago, y despues la orden de pago rechazaba un periodo CERRADO:
		// una guarda que fabricaba un estado del que no se podia salir. Por eso ahora se exige
		// PAGADO, no CONTABILIZADO o PAGADO como antes.
		//
		// Excepcion obligatoria: un periodo HISTORICO (PRDNMODO = HISTORICO_SIN_CONTABILIZAR,
		// ver esHistorico()) nunca pasa por pago en este sistema - su nomina se pago en el
		// sistema anterior, y contabilizarRol() lo deja en CONTABILIZADO como estado terminal
		// (nunca en PAGADO: ContabilizacionNominaServiceImpl.contabilizarPago corta antes con
		// un early-return para historicos y jamas escribe PAGADO sobre el periodo). Exigirle
		// PAGADO a un historico repetiria el mismo error de diseño -una guarda sin salida-
		// que este cambio viene a corregir. Confirmado antes de escribir esto: no existe hoy
		// ningun otro camino para cerrar un historico salvo este mismo metodo.
		boolean historico = esHistorico(periodo);
		boolean estadoValido = historico
				? (Long.valueOf(RhhEstadoPeriodoNomina.CONTABILIZADO).equals(estado)
						|| Long.valueOf(RhhEstadoPeriodoNomina.PAGADO).equals(estado))
				: Long.valueOf(RhhEstadoPeriodoNomina.PAGADO).equals(estado);
		if (!estadoValido) {
			String mensaje = historico
					? "El periodo (historico) debe estar CONTABILIZADO para cerrarse. Estado actual: " + estado
					: "El periodo debe estar PAGADO para cerrarse. Genere la orden de pago de nomina y confirme"
							+ " la acreditacion antes de cerrar. Estado actual: " + estado;
			throw new IncomeException(mensaje);
		}

		// U-5b (#20): un periodo no historico que genera provisiones no se cierra sin su asiento de provisiones.
		if (!historico && contabilizacionNominaService.provisionesPendientes(idPeriodoNomina)) {
			throw new IncomeException("El periodo genera provisiones y su asiento de provisiones no se ha emitido:"
					+ " contabilicelas antes de cerrar el periodo.");
		}

		String avisoNovedades = exigeNovedadesIessReportadas(periodo);

		// Este es el UNICO punto donde se escriben los acumulados. Se retiran primero los
		// que hubiera dejado un cierre anterior, para que cerrar dos veces no duplique.
		acumuladoNominaDaoService.eliminaByPeriodo(idPeriodoNomina);

		List<Nomina> nominas = nominaDaoService.selectByPeriodo(idPeriodoNomina);
		Integer anio = periodo.getAnio();
		Integer mes = periodo.getMes();
		for (Nomina nomina : nominas) {
			if (Long.valueOf(RhhEstadoNomina.EXCLUIDA).equals(nomina.getEstado())
					|| Long.valueOf(RhhEstadoNomina.ANULADA).equals(nomina.getEstado())) {
				continue;
			}
			Long idEmpleado = nomina.getEmpleado().getCodigo();
			escribeAcumulado(periodo, idEmpleado, anio, mes, RhhTipoAcumulado.IMPONIBLE_IESS,
					nomina.getBaseIess(), null, usuario);
			escribeAcumulado(periodo, idEmpleado, anio, mes, RhhTipoAcumulado.GRAVADO_IR,
					nomina.getBaseImpuestoRenta(), null, usuario);
			escribeAcumulado(periodo, idEmpleado, anio, mes, RhhTipoAcumulado.BASE_DECIMO_TERCERO,
					nomina.getBaseDecimoTercero(), null, usuario);
			escribeAcumulado(periodo, idEmpleado, anio, mes, RhhTipoAcumulado.BASE_DECIMO_CUARTO,
					nomina.getBaseDecimoCuarto(), null, usuario);
			escribeAcumulado(periodo, idEmpleado, anio, mes, RhhTipoAcumulado.BASE_FONDOS_DE_RESERVA,
					nomina.getBaseFondosReserva(), null, usuario);
			escribeAcumulado(periodo, idEmpleado, anio, mes, RhhTipoAcumulado.APORTE_PERSONAL,
					nomina.getAportePersonal(), null, usuario);
			escribeAcumulado(periodo, idEmpleado, anio, mes, RhhTipoAcumulado.RETENCION_IR,
					nomina.getRetencionImpuestoRenta(), null, usuario);
			escribeAcumulado(periodo, idEmpleado, anio, mes, RhhTipoAcumulado.DIAS_TRABAJADOS,
					Double.valueOf(0D), nomina.getDiasTrabajados(), usuario);
			if (periodo.getMes() != null && periodo.getMes().intValue() == MES_DICIEMBRE) {
				grabaAjusteDecimoAnticipado(periodo, nomina);
			}
		}

		periodo.setEstado(Long.valueOf(RhhEstadoPeriodoNomina.CERRADO));
		periodo.setFechaCierre(LocalDate.now());
		periodo.setUsuarioCierra(usuario);
		if (avisoNovedades != null) {
			// Que quede en el periodo, no solo en el log: un cierre que ignora algo en
			// silencio es lo que la regla venia a evitar.
			periodo.setObservaciones(com.saa.ejb.rhh.util.ObservacionNomina.ajustar(avisoNovedades));
		}
		periodoNominaDaoService.save(periodo, periodo.getCodigo());
		System.out.println("cerrarPeriodo termino: " + nominas.size() + " nomina(s) acumuladas.");
	}

	/** Limite de NMNAOBSR en BYTES (columna de 500). */
	private static final int LIMITE_OBSERVACION_NMNA = 500;

	/* (non-Javadoc)
	 * @see com.saa.ejb.rhh.service.ProcesoNominaService#reincorporarEmpleado(java.lang.Long, java.lang.Long, java.lang.String, java.lang.String)
	 */
	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRED)
	public ResultadoCalculoNomina reincorporarEmpleado(Long idPeriodoNomina, Long idEmpleado, String motivo,
			String usuario) throws Throwable {
		usuario = usuarioValidacionService.validar(usuario);
		System.out.println("Ingresa al metodo reincorporarEmpleado, periodo: " + idPeriodoNomina + ", empleado: " + idEmpleado);
		if (motivo == null || motivo.isBlank()) {
			throw new IncomeException("El motivo de la reincorporación es obligatorio.");
		}
		PeriodoNomina periodo = recuperaPeriodo(idPeriodoNomina);
		exigeEstadoCalculable(periodo);

		Nomina previa = nominaDaoService.selectByPeriodoYEmpleado(idPeriodoNomina, idEmpleado);
		if (previa == null || !Long.valueOf(RhhEstadoNomina.EXCLUIDA).equals(previa.getEstado())) {
			throw new IncomeException("El colaborador no está excluido de este período.");
		}
		Long idEmpresa = periodo.getEmpresa().getCodigo();
		// Contrato vigente (selectActivosEnPeriodo, via localizaContrato): si no hay, lanza. Todo esto ANTES de tocar nada.
		ContratoEmpleado contrato = localizaContrato(periodo, idEmpresa, idEmpleado);
		Integer anio = Integer.valueOf(periodo.getFechaFin().getYear());
		ParametroNomina prnm = parametroNominaDaoService.selectByAnio(idEmpresa, anio);
		List<ConceptoNomina> conceptos = conceptoNominaDaoService.selectActivosByEmpresa(idEmpresa);

		// El texto de la exclusion, el de ANTES del calculo (calculaContrato no escribe la observacion, pero no se depende de eso).
		String observacionExclusion = previa.getObservacion();

		// Lo mismo que recalcularEmpleado, pero llamando a calculaContrato directo: recalcularEmpleado rechaza al excluido.
		provisionNominaDaoService.eliminaByPeriodoYEmpleado(idPeriodoNomina, idEmpleado);
		List<ReglonNomina> renglones = new ArrayList<ReglonNomina>();
		Nomina nomina = calculaContrato(periodo, contrato, prnm, conceptos, usuario, true, true, renglones);

		nomina.setObservacion(com.saa.ejb.rhh.util.ObservacionNomina.ajustar(observacionReincorporada(observacionExclusion, usuario, LocalDate.now(), motivo.trim())));
		nomina = nominaDaoService.save(nomina, nomina.getCodigo());

		// Igual que recalcularEmpleado: la variacion al IESS en el momento (avisos a las advertencias) y la cabecera desde el detalle; el estado del
		// periodo no cambia.
		List<String> avisos = new ArrayList<String>();
		generaVariacionIess(periodo, contrato, nomina, prnm, usuario, avisos);
		actualizaCabecera(periodo);
		periodoNominaDaoService.save(periodo, periodo.getCodigo());
		ResultadoCalculoNomina resultado = armaResultado(nomina, renglones);
		agregaAvisos(resultado, avisos);
		return resultado;
	}

	/**
	 * La observacion de una nomina reincorporada: «<exclusion> | Reincorporado por <usuario> el <dd/MM/yyyy>: <motivo>». Si no cabe en NMNAOBSR
	 * (500 BYTES UTF-8), prevalece el ultimo texto, truncado por bytes.
	 */
	static String observacionReincorporada(String exclusion, String usuario, LocalDate fecha, String motivo) {
		String nuevo = "Reincorporado por " + usuario + " el " + fecha.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ": " + motivo;
		String completo = exclusion == null || exclusion.isBlank() ? nuevo : exclusion.trim() + " | " + nuevo;
		if (com.saa.ejb.rpr.util.TextoBytes.bytesUtf8(completo) <= LIMITE_OBSERVACION_NMNA) {
			return completo;
		}
		return com.saa.ejb.rpr.util.TextoBytes.truncarBytes(nuevo, LIMITE_OBSERVACION_NMNA);
	}

	/* (non-Javadoc)
	 * @see com.saa.ejb.rhh.service.ProcesoNominaService#excluirEmpleado(java.lang.Long, java.lang.Long, java.lang.String, java.lang.String)
	 */
	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRED)
	public void excluirEmpleado(Long idPeriodoNomina, Long idEmpleado, String motivo,
			String usuario) throws Throwable {
		// U-4: lo primero, el usuario existe; sin usuario válido no se hace nada.
		usuario = usuarioValidacionService.validar(usuario);
		System.out.println("Ingresa al metodo excluirEmpleado, periodo: " + idPeriodoNomina
				+ ", empleado: " + idEmpleado);
		PeriodoNomina periodo = recuperaPeriodo(idPeriodoNomina);
		exigeEstadoCalculable(periodo);

		Nomina nomina = nominaDaoService.selectByPeriodoYEmpleado(idPeriodoNomina, idEmpleado);
		if (nomina == null) {
			throw new IncomeException("El empleado " + idEmpleado + " no tiene nomina en el periodo "
					+ idPeriodoNomina + ".");
		}
		reglonNominaDaoService.eliminaGeneradosByNomina(nomina.getCodigo());
		provisionNominaDaoService.eliminaByPeriodoYEmpleado(idPeriodoNomina, idEmpleado);

		nomina.setEstado(Long.valueOf(RhhEstadoNomina.EXCLUIDA));
		nomina.setTotalIngresos(Double.valueOf(0D));
		nomina.setTotalDescuentos(Double.valueOf(0D));
		nomina.setNetoPagar(Double.valueOf(0D));
		nomina.setTotalPatronal(Double.valueOf(0D));
		nomina.setObservacion(com.saa.ejb.rhh.util.ObservacionNomina.ajustar("Excluido por " + usuario + ": " + motivo));
		nominaDaoService.save(nomina, nomina.getCodigo());
	}

	// =====================================================================
	// Nucleo: calculo de un contrato
	// =====================================================================

	/**
	 * Calcula la nomina de un contrato en un periodo. Es el corazon del motor.
	 *
	 * @param periodo			: Periodo de nomina
	 * @param contrato			: Contrato a calcular
	 * @param prnm				: Parametros normativos del anio
	 * @param conceptos			: Catalogo de conceptos activos de la empresa
	 * @param usuario			: Usuario que ejecuta
	 * @param persistir			: false para simular sin tocar la base
	 * @param preservarManuales	: Conservar los renglones editados a mano
	 * @return					: La nomina calculada, con sus renglones en memoria
	 * @throws Throwable		: Excepcion
	 */
	private Nomina calculaContrato(PeriodoNomina periodo, ContratoEmpleado contrato, ParametroNomina prnm,
			List<ConceptoNomina> conceptos, String usuario, boolean persistir,
			boolean preservarManuales, List<ReglonNomina> salida) throws Throwable {

		Empleado empleado = contrato.getEmpleado();
		Long idEmpleado = empleado.getCodigo();
		LocalDate desde = periodo.getFechaInicio();
		LocalDate hasta = periodo.getFechaFin();

		// --- Paso 3: dias trabajados -------------------------------------------------
		Double diasBase = Double.valueOf(prnm.getDiasMes().doubleValue());
		Double diasTrabajados = calculaDiasTrabajados(contrato, periodo, prnm);

		// --- Paso 4: sueldo del periodo ----------------------------------------------
		// LAS VACACIONES SE PAGAN CON SU CONCEPTO, NO CON EL SUELDO.
		//
		// Aprobar una solicitud crea la novedad «Vacaciones pagadas» (dias x valor del dia). Si el
		// sueldo se calculara sobre todos los dias, el empleado cobraria 30 dias de sueldo MAS
		// las vacaciones. Igual que el rol del cliente (GUION-MES-2026-07 §1: 29 dias de sueldo +
		// vacaciones pagadas aparte), el sueldo sale de (dias - dias de vacacion).
		//
		// Solo el sueldo usa estos "dias de sueldo". diasTrabajados queda como DIAS DE SERVICIO
		// para todo lo demas -- NMNADITR (que lee la planilla del IESS), base prorrateada de
		// fondos de reserva y decimo cuarto --: las vacaciones son tiempo de servicio, no lo
		// reducen.
		Double diasVacacion = calculaDiasVacacionesPagadas(periodo, idEmpleado);
		Double diasSueldo = Double.valueOf(Math.max(0D, diasTrabajados.doubleValue() - diasVacacion.doubleValue()));
		Double sueldoPeriodo = calculaSueldoPeriodo(contrato, prnm, diasSueldo, diasBase);

		// --- Nomina cabecera ---------------------------------------------------------
		Nomina nomina = persistir
				? nominaDaoService.selectByPeriodoYEmpleado(periodo.getCodigo(), idEmpleado) : null;
		if (nomina == null) {
			nomina = new Nomina();
			nomina.setPeriodoNomina(periodo);
			nomina.setEmpleado(empleado);
			nomina.setContrato(contrato);
			nomina.setFechaRegistro(LocalDate.now());
			nomina.setUsuarioRegistro(usuario);
		}
		nomina.setSalarioBase(RedondeoNomina.redondea(contrato.getSalarioBase()));
		nomina.setDiasTrabajados(RedondeoNomina.redondeaCantidad(diasTrabajados));
		nomina.setEstado(Long.valueOf(RhhEstadoNomina.CALCULADA));

		// La cabecera se persiste ANTES de calcular los renglones, porque los renglones
		// necesitan el codigo generado de la nomina. En ese momento los totales todavia
		// no existen, y RHH.NMNA declara NMNATING, NMNATDSC y NMNANETO como NOT NULL, asi
		// que hay que sembrarlos en cero: al final del metodo se sobreescriben con los
		// valores reales. Sin esto el INSERT falla con ORA-02290.
		ceroSiNulo(nomina);

		if (persistir) {
			nomina = nominaDaoService.save(nomina, nomina.getCodigo());
			em.flush();
			// Idempotencia: se borran los renglones generados, nunca los manuales.
			reglonNominaDaoService.eliminaGeneradosByNomina(nomina.getCodigo());
		}

		// Si el llamador paso una lista, se llena ahi para que pueda armar el DTO sin releer.
		List<ReglonNomina> renglones = salida != null ? salida : new ArrayList<ReglonNomina>();

		// --- Paso 5: renglones de ingreso --------------------------------------------
		// 5.a Conceptos obligatorios del catalogo, evaluados genericamente.
		for (ConceptoNomina concepto : conceptos) {
			if (!SI.equals(concepto.getObligatorio())) {
				continue;
			}
			if (!aplicaARelacionLaboral(concepto, contrato)) {
				continue;
			}
			if (!esEvaluableEnBucleGenerico(concepto)) {
				continue;
			}
			Double valor = evaluaConcepto(concepto, contrato, prnm, sueldoPeriodo, diasTrabajados,
					diasBase, renglones);
			if (valor == null) {
				continue;
			}
			renglones.add(nuevoRenglon(nomina, concepto, null, valor,
					baseDelConcepto(concepto, prnm, sueldoPeriodo, renglones), concepto.getPorcentaje(),
					RhhOrigenRenglon.CALCULO_AUTOMATICO, null, null));
		}

		// 5.b Conceptos fijos del empleado vigentes en el rango.
		List<ConceptoFijoEmpleado> fijos = conceptoFijoEmpleadoDaoService.selectVigentes(
				idEmpleado, desde, hasta);
		for (ConceptoFijoEmpleado fijo : fijos) {
			Double valor = fijo.getValor();
			if (valor == null && fijo.getPorcentaje() != null) {
				valor = RedondeoNomina.porcentaje(sueldoPeriodo, fijo.getPorcentaje());
			}
			if (valor == null) {
				continue;
			}
			renglones.add(nuevoRenglon(nomina, fijo.getConcepto(), fijo.getCantidad(),
					RedondeoNomina.redondea(valor), sueldoPeriodo, fijo.getPorcentaje(),
					RhhOrigenRenglon.CONCEPTO_FIJO_DEL_EMPLEADO, "RHH.CPXM", fijo.getCodigo()));
		}

		// 5.c Novedades aprobadas del periodo.
		List<NovedadNomina> novedades = novedadNominaDaoService.selectAprobadas(
				periodo.getCodigo(), idEmpleado);
		for (NovedadNomina novedad : novedades) {
			renglones.add(nuevoRenglon(nomina, novedad.getConceptoNomina(), novedad.getCantidad(),
					RedondeoNomina.redondea(novedad.getValor()), null, null,
					RhhOrigenRenglon.NOVEDAD_DEL_PERIODO, "RHH.NVNM", novedad.getCodigo()));
		}

		// 5.d Horas extra aprobadas y aun no pagadas.
		Double valorHora = calculaValorHora(contrato, prnm);
		List<HoraExtra> horasExtra = horaExtraDaoService.selectAprobadasPendientes(idEmpleado, desde, hasta);
		for (HoraExtra hora : horasExtra) {
			// El recargo sale de la propia hora extra, que lo copio del rubro al registrarse.
			Double recargo = hora.getRecargo();
			Double valorBase = hora.getValorHora() != null ? hora.getValorHora() : valorHora;
			Double valor = RedondeoNomina.redondea(Double.valueOf(
					hora.getHoras().doubleValue() * valorBase.doubleValue()
							* (1D + (recargo != null ? recargo.doubleValue() : 0D) / 100D)));
			ConceptoNomina conceptoHora = conceptoDeHoraExtra(conceptos, hora);
			renglones.add(nuevoRenglon(nomina, conceptoHora, hora.getHoras(), valor, valorBase, recargo,
					RhhOrigenRenglon.HORA_EXTRA, "RHH.HREX", hora.getCodigo()));
		}

		// --- Paso 6: bases, en una sola pasada sobre los renglones ya generados -------
		Double baseIess = sumaPorBandera(renglones, "IMIE");
		Double baseIr = sumaPorBandera(renglones, "IMIR");
		Double baseFr = sumaPorBandera(renglones, "APFR");
		Double baseDec3 = sumaPorBandera(renglones, "BSDT");
		Double baseDec4 = sumaPorBandera(renglones, "BSDC");
		Double baseVac = sumaPorBandera(renglones, "BSVC");

		// --- Paso 7: aportes ----------------------------------------------------------
		// Los cuatro aportes se localizan por su rol, no por la terna: el IECE y el SECAP
		// comparten tipo, tipo de calculo, base y porcentaje, y solo el rol los separa.
		if (SI.equals(contrato.getAportaIess())) {
			for (int rolAporte : ROLES_APORTE) {
				ConceptoNomina concepto = conceptoPorRol(conceptos, rolAporte);
				if (concepto == null || yaTieneRenglon(renglones, concepto)) {
					continue;
				}
				Double porcentaje = porcentajeVigente(concepto, prnm);
				if (porcentaje == null) {
					continue;
				}
				Double valor = RedondeoNomina.porcentaje(baseIess, porcentaje);
				renglones.add(nuevoRenglon(nomina, concepto, null, valor, baseIess, porcentaje,
						RhhOrigenRenglon.CALCULO_AUTOMATICO, null, null));
			}
		}

		// --- Paso 8: fondos de reserva ------------------------------------------------
		//
		// EL PRIMER MES NO SE PAGA ENTERO: SE PRORRATEA DESDE EL ANIVERSARIO.
		//
		// El derecho al fondo de reserva nace a partir del mes trece, y el mes doce se
		// completa el dia del aniversario. Antes esta rama pagaba el mes completo en
		// cuanto superaUnAnio decia que si, lo que en junio de 2026 daba 237,49 a los
		// cuatro mensualizados contra los 45,56 que corresponden.
		//
		// LAS DOS MODALIDADES COMPARTEN LA MISMA CUENTA --guarda de aniversario y
		// prorrateo del primer mes-- y por eso se escribe UNA sola vez, aqui arriba, y
		// las dos ramas consumen el resultado. Escrita dos veces, arreglar una de las
		// dos dejaria a la otra con el mismo defecto y con aspecto de resuelta: la rama
		// ACUMULADO_EN_EL_IESS no tenia siquiera la guarda del aniversario --provisionaba
		// desde el primer mes-- y anadirsela sin el prorrateo la habria dejado dando el
		// mes entero en el mes del aniversario.
		Double fondosReserva = Double.valueOf(0D);
		LocalDate aniversarioFr = fechaAniversarioFondosReserva(empleado, contrato);
		boolean tieneDerechoFr = aniversarioFr != null && !aniversarioFr.isAfter(hasta);
		Double baseFrPeriodo = tieneDerechoFr
				? baseFondosReservaProrrateada(contrato, periodo, prnm, aniversarioFr, baseFr, diasTrabajados)
				: Double.valueOf(0D);

		if (tieneDerechoFr && Long.valueOf(RhhModalidadFondosReserva.MENSUALIZADO)
				.equals(contrato.getModalidadFondosReserva())) {
			ConceptoNomina conceptoFr = conceptoPorRol(conceptos, RhhRolConceptoMotor.FONDOS_DE_RESERVA);
			if (conceptoFr != null && !yaTieneRenglon(renglones, conceptoFr)) {
				Double porcentajeFr = porcentajeVigente(conceptoFr, prnm);
				fondosReserva = RedondeoNomina.porcentaje(baseFrPeriodo, porcentajeFr);
				// La base que se graba es la PRORRATEADA, no el sueldo entero: es la que
				// la planilla de fondos de reserva del IESS declara --Viteri, 366,67-- y
				// la que la planilla de control lee de RNGL. Con el sueldo entero el
				// importe seria correcto y su base incuadrable.
				renglones.add(nuevoRenglon(nomina, conceptoFr, null, fondosReserva, baseFrPeriodo,
						porcentajeFr,
						RhhOrigenRenglon.CALCULO_AUTOMATICO, null, null));
			}
		} else if (tieneDerechoFr && Long.valueOf(RhhModalidadFondosReserva.ACUMULADO_EN_EL_IESS)
				.equals(contrato.getModalidadFondosReserva())) {
			ConceptoNomina conceptoFr = conceptoPorRol(conceptos, RhhRolConceptoMotor.FONDOS_DE_RESERVA);
			Double provision = RedondeoNomina.porcentaje(baseFrPeriodo,
					conceptoFr != null ? porcentajeVigente(conceptoFr, prnm) : prnm.getFondosReserva());
			generaProvision(periodo, empleado,
					conceptoPorRol(conceptos, RhhRolConceptoMotor.PROVISION_FONDOS_DE_RESERVA),
					RhhTipoProvision.FONDOS_DE_RESERVA,
					baseFrPeriodo, provision, usuario, persistir);
		}

		// --- Paso 9: decimo tercero ---------------------------------------------------
		Double decimoTercero = RedondeoNomina.divide(baseDec3, Double.valueOf(MESES_ANIO));
		if (Long.valueOf(RhhModalidadDecimoTercero.MENSUALIZADO).equals(contrato.getModalidadDecimoTercero())) {
			ConceptoNomina conceptoD3 = conceptoPorRol(conceptos, RhhRolConceptoMotor.DECIMO_TERCERO);
			if (conceptoD3 != null) {
				renglones.add(nuevoRenglon(nomina, conceptoD3, null, decimoTercero, baseDec3, null,
						RhhOrigenRenglon.CALCULO_AUTOMATICO, null, null));
			}
		} else {
			generaProvision(periodo, empleado,
					conceptoPorRol(conceptos, RhhRolConceptoMotor.PROVISION_DECIMO_TERCERO),
					RhhTipoProvision.DECIMO_TERCERO, baseDec3, decimoTercero, usuario, persistir);
		}

		// --- Paso 10: decimo cuarto ---------------------------------------------------
		if (SI.equals(contrato.getDerechoDecimoCuarto())) {
			Double decimoCuarto = RedondeoNomina.redondea(Double.valueOf(
					(prnm.getSbu().doubleValue() / MESES_ANIO)
							* (diasTrabajados.doubleValue() / diasBase.doubleValue())));
			if (Long.valueOf(RhhModalidadDecimoCuarto.MENSUALIZADO)
					.equals(contrato.getModalidadDecimoCuarto())) {
				ConceptoNomina conceptoD4 = conceptoPorRol(conceptos, RhhRolConceptoMotor.DECIMO_CUARTO);
				if (conceptoD4 != null) {
					renglones.add(nuevoRenglon(nomina, conceptoD4, null, decimoCuarto, prnm.getSbu(), null,
							RhhOrigenRenglon.CALCULO_AUTOMATICO, null, null));
				}
			} else {
				generaProvision(periodo, empleado,
						conceptoPorRol(conceptos, RhhRolConceptoMotor.PROVISION_DECIMO_CUARTO),
						RhhTipoProvision.DECIMO_CUARTO, prnm.getSbu(), decimoCuarto, usuario, persistir);
			}
		}

		// --- Paso 10b: provision de vacaciones ----------------------------------------
		// Las vacaciones NO admiten mensualizacion, a diferencia de los decimos y los
		// fondos de reserva: el trabajador las goza en dias o se le liquidan al salir.
		// Por eso esta provision se genera SIEMPRE, sin depender de ninguna modalidad
		// del contrato, y es la unica que no tiene un renglon equivalente en el rol.
		//
		// La formula sale entera de PRNM, sin ninguna constante en el codigo:
		//   provision mensual = baseVacaciones x PRNMDIVC / PRNMDANO
		// Con la parametria 2026 (15 dias sobre 360) eso es la base entre 24, que es la
		// cifra que suele citarse. Se deja derivada y no escrita como 24 porque si la
		// escala base cambia, el divisor cambia con ella.
		Double provisionVacaciones = RedondeoNomina.redondea(Double.valueOf(
				baseVac.doubleValue() * prnm.getDiasVacaciones().doubleValue()
						/ prnm.getDiasAnio().doubleValue()));
		generaProvision(periodo, empleado,
				conceptoPorRol(conceptos, RhhRolConceptoMotor.PROVISION_VACACIONES),
				RhhTipoProvision.VACACIONES, baseVac, provisionVacaciones, usuario, persistir);

		// --- Paso 11: retencion de impuesto a la renta --------------------------------
		Double retencionIr = Double.valueOf(0D);
		// ESTE EMPLEADOR NO LE RETIENE A ESTE TRABAJADOR.
		//
		// Art. 43 LRTI: con varios empleadores, el trabajador presenta su proyeccion al que
		// mas le paga --ese retiene sobre el total-- y entrega a los demas copia certificada
		// para que se abstengan. La proyeccion NO se toca: lo que al trabajador le corresponde
		// sigue siendo lo que dice PYIR, y agosto lo necesita intacto para calcular el
		// alcance. Lo que cambia es que este empleador no lo descuenta.
		if (SI.equals(contrato.getNoRetieneImpuestoRenta())) {
			System.out.println("Contrato " + contrato.getCodigo() + ": este empleador no retiene IR"
					+ " (art. 43 LRTI). Motivo: " + contrato.getMotivoNoRetencion());
		} else if (!SI.equals(contrato.getRetieneFuente())) {
			retencionIr = retencionRentaService.obtenerRetencionMensual(idEmpleado,
					periodo.getAnio(), periodo.getMes(), usuario);
			ConceptoNomina conceptoIr = conceptoPorRol(conceptos, RhhRolConceptoMotor.IMPUESTO_A_LA_RENTA);
			if (conceptoIr != null && retencionIr != null && retencionIr.doubleValue() > 0D) {
				renglones.add(nuevoRenglon(nomina, conceptoIr, null, retencionIr, baseIr, null,
						RhhOrigenRenglon.CALCULO_AUTOMATICO, null, null));
			}
		} else if (contrato.getPorcentajeRetencionFuente() != null) {
			// Servicios profesionales sin dependencia: retencion puntual sobre el honorario.
			ConceptoNomina conceptoRet = conceptoRetencionServicios(conceptos);
			if (conceptoRet != null) {
				retencionIr = RedondeoNomina.porcentaje(sueldoPeriodo,
						contrato.getPorcentajeRetencionFuente());
				renglones.add(nuevoRenglon(nomina, conceptoRet, null, retencionIr, sueldoPeriodo,
						contrato.getPorcentajeRetencionFuente(),
						RhhOrigenRenglon.CALCULO_AUTOMATICO, null, null));
			}
		}

		// --- Paso 11b: ajuste del decimo tercero pagado por anticipado (e3-21, A2) ----
		// Solo en diciembre: el decimo real (con noviembre ya cerrado) contra lo pagado por anticipado.
		// Los conceptos 37/38 no son base de nada (IESS, IR, fondos, decimos, vacaciones, utilidades).
		if (periodo.getMes() != null && periodo.getMes().intValue() == MES_DICIEMBRE) {
			Double ajuste = calculaAjusteDecimoAnticipado(periodo, idEmpleado);
			if (ajuste != null && Math.abs(ajuste.doubleValue()) >= AJUSTE_MINIMO_DECIMO_ANTICIPADO) {
				int rolAjuste = ajuste.doubleValue() > 0D
						? RhhRolConceptoMotor.AJUSTE_DECIMO_TERCERO_ANTICIPADO_A_FAVOR
						: RhhRolConceptoMotor.AJUSTE_DECIMO_TERCERO_ANTICIPADO_EN_CONTRA;
				ConceptoNomina conceptoAjuste = conceptoPorRol(conceptos, rolAjuste);
				if (conceptoAjuste == null) {
					throw new IncomeException("El empleado tiene decimo tercero pagado por anticipado por ajustar"
							+ " (" + ajuste + ") y la empresa no tiene un concepto con rol de motor " + rolAjuste
							+ ". Ejecute el script rhh/sql/e3-21 antes de calcular diciembre.");
				}
				ReglonNomina renglonAjuste = nuevoRenglon(nomina, conceptoAjuste, null,
						Double.valueOf(Math.abs(ajuste.doubleValue())), null, null,
						RhhOrigenRenglon.CALCULO_AUTOMATICO, null, null);
				renglonAjuste.setDescripcion("Ajuste décimo tercero " + periodo.getAnio()
						+ " pagado por anticipado");
				renglones.add(renglonAjuste);
			}
		}

		// --- Paso 12: descuentos recurrentes ------------------------------------------
		List<CuotaDescuento> cuotas = cuotaDescuentoDaoService.selectPendientesPorVencer(
				idEmpleado, desde, hasta);
		Double netoPreliminar = calculaNeto(renglones);
		for (CuotaDescuento cuota : cuotas) {
			Double valor;
			if (cuota.getDescuentoRecurrente().getPorcentaje() != null) {
				// Los porcentuales (retencion judicial) van sobre el neto preliminar.
				valor = RedondeoNomina.porcentaje(netoPreliminar,
						cuota.getDescuentoRecurrente().getPorcentaje());
			} else {
				valor = RedondeoNomina.redondea(cuota.getTotal());
			}
			renglones.add(nuevoRenglon(nomina, cuota.getDescuentoRecurrente().getConceptoNomina(),
					null, valor, null, cuota.getDescuentoRecurrente().getPorcentaje(),
					RhhOrigenRenglon.DESCUENTO_RECURRENTE, "RHH.CTDS", cuota.getCodigo()));
		}

		// --- Pasos 13 y 14: neto y proteccion de neto negativo ------------------------
		Double neto = calculaNeto(renglones);
		if (neto.doubleValue() < 0D) {
			neto = recortaDescuentos(renglones, neto, empleado);
		}

		// ===== INICIO enganche valores no pagados (script e2-26, equipo omen-saa-2) =====
		// Renglones INFORMATIVOS (CPNMTPCN=5): no entran a calculaNeto/sumaPorTipo (solo
		// suman INGRESO y EGRESO), asi que agregarlos aqui, despues del neto ya calculado,
		// no lo altera -- el rol de este periodo se contabiliza por el neto completo (N),
		// tal como pide el diseno. Ver docs/logica-negocio/rhh/PLAN-VALORES-NO-PAGADOS.md §7.1.
		agregaRenglonesValorNoPagado(periodo, empleado, conceptos, nomina, renglones, neto);
		// ===== FIN enganche valores no pagados =====

		// --- Paso 15: persistir --------------------------------------------------------
		Double ingresos = sumaPorTipo(renglones, RhhTipoConceptoNomina.INGRESO);
		Double descuentos = sumaPorTipo(renglones, RhhTipoConceptoNomina.EGRESO);
		Double patronal = sumaPorTipo(renglones, RhhTipoConceptoNomina.APORTE_PATRONAL);

		nomina.setTotalIngresos(ingresos);
		nomina.setTotalDescuentos(descuentos);
		nomina.setNetoPagar(neto);
		nomina.setTotalPatronal(patronal);
		nomina.setBaseIess(baseIess);
		nomina.setBaseImpuestoRenta(baseIr);
		nomina.setBaseFondosReserva(baseFr);
		nomina.setBaseDecimoTercero(baseDec3);
		nomina.setBaseDecimoCuarto(baseDec4);
		// Los tres campos de aporte de la cabecera son distintos entre si y se reparten
		// por rol, no por la terna: NMNAAPPT lleva SOLO el aporte patronal al IESS y
		// NMNAIESC el IECE mas el SECAP. NMNATTPT, que es todo el costo patronal, se
		// mantiene con la suma de los renglones patronales.
		nomina.setAportePersonal(sumaPorRol(renglones, RhhRolConceptoMotor.APORTE_PERSONAL));
		nomina.setAportePatronal(sumaPorRol(renglones, RhhRolConceptoMotor.APORTE_PATRONAL));
		nomina.setAporteIeceSecap(RedondeoNomina.suma(
				sumaPorRol(renglones, RhhRolConceptoMotor.IECE),
				sumaPorRol(renglones, RhhRolConceptoMotor.SECAP)));
		nomina.setFondosReserva(fondosReserva);
		nomina.setRetencionImpuestoRenta(retencionIr);

		if (persistir) {
			nominaDaoService.save(nomina, nomina.getCodigo());
			int orden = 1;
			for (ReglonNomina renglon : renglones) {
				renglon.setNomina(nomina);
				renglon.setOrden(Integer.valueOf(orden++));
				renglon.setFechaRegistro(LocalDate.now());
				renglon.setUsuarioRegistro(usuario);
				reglonNominaDaoService.save(renglon, renglon.getCodigo());
			}
			if (preservarManuales) {
				// Los manuales ya estaban en base y no se tocaron; solo se informa.
				List<ReglonNomina> manuales = reglonNominaDaoService.selectManualesByNomina(nomina.getCodigo());
				System.out.println("Se preservaron " + manuales.size() + " renglon(es) manual(es).");
			}
		}

		return nomina;
	}

	// =====================================================================
	// Piezas del calculo
	// =====================================================================

	/**
	 * Dias trabajados: los dias base del mes menos las ausencias no remuneradas,
	 * ajustados por ingreso o salida a mitad de periodo.
	 *
	 * @param contrato		: Contrato
	 * @param periodo		: Periodo de nomina
	 * @param prnm			: Parametros del anio
	 * @return				: Dias trabajados
	 * @throws Throwable	: Excepcion
	 */
	private Double calculaDiasTrabajados(ContratoEmpleado contrato, PeriodoNomina periodo,
			ParametroNomina prnm) throws Throwable {
		double diasBase = prnm.getDiasMes().doubleValue();
		LocalDate desde = periodo.getFechaInicio();
		LocalDate hasta = periodo.getFechaFin();

		// Ajuste por ingreso o salida a mitad de periodo.
		LocalDate inicioReal = contrato.getFechaInicio() != null && contrato.getFechaInicio().isAfter(desde)
				? contrato.getFechaInicio() : desde;
		LocalDate finReal = hasta;
		if (contrato.getFechaTerminacion() != null && contrato.getFechaTerminacion().isBefore(hasta)) {
			finReal = contrato.getFechaTerminacion();
		} else if (contrato.getFechaFin() != null && contrato.getFechaFin().isBefore(hasta)) {
			finReal = contrato.getFechaFin();
		}

		// EL MES COMERCIAL SE CUENTA POR EL DIA DEL MES, NO POR FRACCION DEL CALENDARIO.
		//
		// Antes se hacia diasBase x diasEfectivos / diasCalendario, que en enero es x/31 y
		// devuelve decimales: quien entra el 15 de enero cobraba 16,4516 dias. El cliente y
		// el IESS cuentan igual que la ley, sobre un mes de treinta: del dia de ingreso al
		// 30, ambos inclusive, que son 30 - 15 + 1 = 16 dias justos.
		//
		// No es que nuestro motor afinara mas: es que pagaba 44,59 al anio que nadie cobro,
		// y esos 44,59 son la mayor de las diferencias de enero. Un mes completo sigue dando
		// 1..30 = 30, asi que no mueve a nadie que no entre o salga a mitad de mes.
		//
		// Radio verificado antes de tocarlo: solo enero, y solo dos personas -- Bravo Caiza
		// (ingreso 15-01) de 16,4516 a 16, y Cevallos Montenegro (19-01) de 12,5806 a 12.
		// Nadie mas tiene dias distintos de 30 en ningun mes del ejercicio.
		double diaInicio = inicioReal.isAfter(desde) ? inicioReal.getDayOfMonth() : 1D;
		double diaFin = finReal.isBefore(hasta) ? finReal.getDayOfMonth() : diasBase;
		double dias = Math.min(diaFin, diasBase) - Math.min(diaInicio, diasBase) + 1D;
		if (dias < 0D) {
			dias = 0D;
		}
		if (dias > diasBase) {
			dias = diasBase;
		}

		// Ausencias no remuneradas del periodo.
		List<Long> tiposDescuentan = Arrays.asList(
				Long.valueOf(RhhTipoAusencia.FALTA_INJUSTIFICADA),
				Long.valueOf(RhhTipoAusencia.PERMISO_SIN_GOCE));
		Double ausencias = resumenNominaDaoService.contarDiasAusenciaNoRemunerada(
				contrato.getEmpleado().getCodigo(), desde, hasta, tiposDescuentan);
		if (ausencias != null) {
			dias = dias - ausencias.doubleValue();
		}
		if (dias < 0D) {
			dias = 0D;
		}
		return RedondeoNomina.redondeaCantidad(Double.valueOf(dias));
	}

	/**
	 * Dias de vacaciones pagadas aprobadas del empleado en el periodo: la suma de la cantidad de
	 * las novedades del concepto «Vacaciones pagadas» (codigo alterno 12, resuelto por empresa).
	 *
	 * @param periodo		: Periodo de nomina
	 * @param idEmpleado	: Id del empleado
	 * @return				: Dias de vacacion; 0 si no hay o la empresa no tiene el concepto
	 * @throws Throwable	: Excepcion
	 */
	private Double calculaDiasVacacionesPagadas(PeriodoNomina periodo, Long idEmpleado) throws Throwable {
		ConceptoNomina concepto = conceptoNominaDaoService.selectByCodigoAlterno(
				Long.valueOf(RhhCodigoAlternoConcepto.VACACIONES_PAGADAS), periodo.getEmpresa().getCodigo());
		if (concepto == null) {
			return Double.valueOf(0D);
		}
		Double dias = novedadNominaDaoService.sumaCantidadAprobada(periodo.getCodigo(), idEmpleado,
				concepto.getCodigo());
		return dias != null ? dias : Double.valueOf(0D);
	}

	/**
	 * Sueldo del periodo segun el tipo de relacion laboral.
	 *
	 * @param contrato			: Contrato
	 * @param prnm				: Parametros del anio
	 * @param diasTrabajados	: Dias trabajados
	 * @param diasBase			: Dias base del mes
	 * @return					: El sueldo del periodo
	 * @throws Throwable		: Excepcion
	 */
	private Double calculaSueldoPeriodo(ContratoEmpleado contrato, ParametroNomina prnm,
			Double diasTrabajados, Double diasBase) throws Throwable {
		Double salario = contrato.getSalarioBase() != null ? contrato.getSalarioBase() : Double.valueOf(0D);

		// Servicios profesionales: el honorario pactado, sin prorrateo.
		if (Long.valueOf(RhhTipoRelacionLaboral.SERVICIOS_PROFESIONALES_SIN_DEPENDENCIA)
				.equals(contrato.getTipoRelacionLaboral())) {
			return RedondeoNomina.redondea(salario);
		}

		// Por horas o jornada parcial: horas efectivas por el valor de la hora pactado.
		boolean porHoras = Long.valueOf(RhhTipoRelacionLaboral.POR_HORAS)
				.equals(contrato.getTipoRelacionLaboral());
		if (porHoras && contrato.getValorHora() != null && contrato.getHorasSemanales() != null) {
			double semanasMes = diasBase.doubleValue() / 7D;
			double horas = contrato.getHorasSemanales().doubleValue() * semanasMes;
			return RedondeoNomina.redondea(Double.valueOf(horas * contrato.getValorHora().doubleValue()));
		}

		// Jornada completa: prorrateo por dias trabajados.
		return RedondeoNomina.redondea(Double.valueOf(
				salario.doubleValue() * diasTrabajados.doubleValue() / diasBase.doubleValue()));
	}

	/**
	 * Valor de la hora ordinaria: sueldo del contrato entre las horas base del mes.
	 *
	 * @param contrato	: Contrato
	 * @param prnm		: Parametros del anio
	 * @return			: El valor de la hora
	 */
	private Double calculaValorHora(ContratoEmpleado contrato, ParametroNomina prnm) {
		if (contrato.getValorHora() != null) {
			return contrato.getValorHora();
		}
		if (prnm.getHorasMes() == null || prnm.getHorasMes().intValue() == 0) {
			return Double.valueOf(0D);
		}
		return RedondeoNomina.divide(contrato.getSalarioBase(),
				Double.valueOf(prnm.getHorasMes().doubleValue()));
	}

	/**
	 * Evalua un concepto del catalogo segun su tipo de calculo.
	 *
	 * @param concepto			: Concepto del catalogo
	 * @param contrato			: Contrato
	 * @param prnm				: Parametros del anio
	 * @param sueldoPeriodo		: Sueldo ya prorrateado
	 * @param diasTrabajados	: Dias trabajados
	 * @param diasBase			: Dias base del mes
	 * @param renglones			: Renglones ya generados, para las bases acumulativas
	 * @return					: El valor del concepto, o null si no aplica
	 */
	private Double evaluaConcepto(ConceptoNomina concepto, ContratoEmpleado contrato, ParametroNomina prnm,
			Double sueldoPeriodo, Double diasTrabajados, Double diasBase, List<ReglonNomina> renglones) {
		Long tipoCalculo = concepto.getTipoCalculo();
		Double base = baseDelConcepto(concepto, prnm, sueldoPeriodo, renglones);

		if (Long.valueOf(RhhTipoCalculoConcepto.VALOR_FIJO).equals(tipoCalculo)) {
			// Con base SUELDO_CONTRATO el valor es el sueldo ya prorrateado.
			if (Long.valueOf(RhhBaseCalculo.SUELDO_DEL_CONTRATO).equals(concepto.getBaseCalculo())) {
				return sueldoPeriodo;
			}
			return concepto.getValor() != null ? RedondeoNomina.redondea(concepto.getValor()) : null;
		}
		if (Long.valueOf(RhhTipoCalculoConcepto.PORCENTAJE_SOBRE_BASE).equals(tipoCalculo)) {
			Double porcentaje = porcentajeVigente(concepto, prnm);
			if (porcentaje == null || base == null) {
				return null;
			}
			return RedondeoNomina.porcentaje(base, porcentaje);
		}
		// Los demas tipos de calculo tienen su propio paso en el algoritmo.
		return null;
	}

	/**
	 * Resuelve la base de calculo de un concepto segun el rubro RHH_BASE_CALCULO.
	 *
	 * @param concepto		: Concepto del catalogo
	 * @param prnm			: Parametros del anio
	 * @param sueldoPeriodo	: Sueldo ya prorrateado
	 * @param renglones		: Renglones ya generados
	 * @return				: La base, o null si no se puede resolver
	 */
	private Double baseDelConcepto(ConceptoNomina concepto, ParametroNomina prnm, Double sueldoPeriodo,
			List<ReglonNomina> renglones) {
		Long base = concepto.getBaseCalculo();
		if (base == null) {
			return null;
		}
		if (Long.valueOf(RhhBaseCalculo.SUELDO_DEL_CONTRATO).equals(base)) {
			return sueldoPeriodo;
		}
		if (Long.valueOf(RhhBaseCalculo.SBU).equals(base)) {
			return prnm.getSbu();
		}
		if (Long.valueOf(RhhBaseCalculo.IMPONIBLE_IESS).equals(base)) {
			return sumaPorBandera(renglones, "IMIE");
		}
		if (Long.valueOf(RhhBaseCalculo.GRAVADO_IR).equals(base)) {
			return sumaPorBandera(renglones, "IMIR");
		}
		if (Long.valueOf(RhhBaseCalculo.TOTAL_INGRESOS).equals(base)) {
			return sumaPorTipo(renglones, RhhTipoConceptoNomina.INGRESO);
		}
		if (Long.valueOf(RhhBaseCalculo.NETO).equals(base)) {
			return calculaNeto(renglones);
		}
		return null;
	}

	/**
	 * Porcentaje vigente de un concepto: manda el catalogo, con caida a la parametria
	 * del anio cuando el concepto no lo trae informado.
	 *
	 * @param concepto	: Concepto del catalogo
	 * @param prnm		: Parametros del anio
	 * @return			: El porcentaje aplicable
	 */
	private Double porcentajeVigente(ConceptoNomina concepto, ParametroNomina prnm) {
		if (concepto.getPorcentaje() != null) {
			return concepto.getPorcentaje();
		}
		return porcentajeEnParametria(concepto.getRolMotor(), prnm);
	}

	/**
	 * Devuelve el porcentaje que la parametria del anio declara para un rol del motor.
	 * Es el respaldo cuando el concepto no trae CPNMPRCN, y el contraste con el que
	 * validarPeriodo detecta divergencias.
	 *
	 * @param rolMotor	: Codigo alterno del detalle del rubro RHH_ROL_CONCEPTO_MOTOR
	 * @param prnm		: Parametros del anio
	 * @return			: El porcentaje, o null si el rol no tiene equivalente en PRNM
	 */
	private Double porcentajeEnParametria(Long rolMotor, ParametroNomina prnm) {
		if (rolMotor == null || prnm == null) {
			return null;
		}
		if (Long.valueOf(RhhRolConceptoMotor.APORTE_PERSONAL).equals(rolMotor)) {
			return prnm.getAportePersonal();
		}
		if (Long.valueOf(RhhRolConceptoMotor.APORTE_PATRONAL).equals(rolMotor)) {
			return prnm.getAportePatronal();
		}
		if (Long.valueOf(RhhRolConceptoMotor.IECE).equals(rolMotor)) {
			return prnm.getIece();
		}
		if (Long.valueOf(RhhRolConceptoMotor.SECAP).equals(rolMotor)) {
			return prnm.getSecap();
		}
		if (Long.valueOf(RhhRolConceptoMotor.FONDOS_DE_RESERVA).equals(rolMotor)) {
			return prnm.getFondosReserva();
		}
		return null;
	}

	/**
	 * Indica si el bucle generico debe evaluar el concepto, o si lo resuelve un paso propio.
	 *
	 * @param concepto	: Concepto del catalogo
	 * @return			: true si lo evalua el bucle generico
	 */
	private boolean esEvaluableEnBucleGenerico(ConceptoNomina concepto) {
		Long tipoCalculo = concepto.getTipoCalculo();
		if (tipoCalculo == null) {
			return false;
		}
		boolean valorFijo = Long.valueOf(RhhTipoCalculoConcepto.VALOR_FIJO).equals(tipoCalculo);
		boolean porcentaje = Long.valueOf(RhhTipoCalculoConcepto.PORCENTAJE_SOBRE_BASE).equals(tipoCalculo);
		if (!valorFijo && !porcentaje) {
			return false;
		}
		// Todo concepto con rol tiene su propio paso en el algoritmo, que ademas respeta
		// las banderas del contrato (CNTEAPRT para los aportes, las modalidades para los
		// decimos y los fondos de reserva). Dejarlo tambien en el bucle generico lo
		// duplicaria.
		if (concepto.getRolMotor() != null) {
			return false;
		}
		return true;
	}

	/**
	 * Indica si el concepto aplica al tipo de relacion laboral del contrato.
	 *
	 * @param concepto	: Concepto del catalogo
	 * @param contrato	: Contrato
	 * @return			: true si aplica
	 */
	private boolean aplicaARelacionLaboral(ConceptoNomina concepto, ContratoEmpleado contrato) {
		if (concepto.getTipoRelacionLaboral() == null) {
			return true;
		}
		return concepto.getTipoRelacionLaboral().equals(contrato.getTipoRelacionLaboral());
	}

	/**
	 * Suma los renglones que llevan activa una bandera de base.
	 *
	 * @param renglones	: Renglones generados
	 * @param bandera	: IMIE, IMIR, APFR, BSDT o BSDC
	 * @return			: La suma de renglones redondeados
	 */
	private Double sumaPorBandera(List<ReglonNomina> renglones, String bandera) {
		Double total = Double.valueOf(0D);
		for (ReglonNomina renglon : renglones) {
			ConceptoNomina concepto = renglon.getConceptoNomina();
			if (concepto == null) {
				continue;
			}
			String valor;
			if ("IMIE".equals(bandera)) {
				valor = concepto.getImponibleIess();
			} else if ("IMIR".equals(bandera)) {
				valor = concepto.getImponibleIr();
			} else if ("APFR".equals(bandera)) {
				valor = concepto.getAportaFondosReserva();
			} else if ("BSDT".equals(bandera)) {
				valor = concepto.getBaseDecimoTercero();
			} else if ("BSDC".equals(bandera)) {
				valor = concepto.getBaseDecimoCuarto();
			} else if ("BSVC".equals(bandera)) {
				valor = concepto.getBaseVacaciones();
			} else if ("BSUT".equals(bandera)) {
				valor = concepto.getBaseUtilidades();
			} else {
				throw new IllegalArgumentException("Bandera de base desconocida: " + bandera
						+ ". Las validas son IMIE, IMIR, APFR, BSDT, BSDC, BSVC y BSUT.");
			}
			if (SI.equals(valor)) {
				total = RedondeoNomina.suma(total, renglon.getValor());
			}
		}
		return total;
	}

	/**
	 * Suma los renglones de un tipo de concepto.
	 *
	 * @param renglones	: Renglones generados
	 * @param tipo		: Codigo alterno del detalle del rubro RHH_TIPO_CONCEPTO_NOMINA
	 * @return			: La suma de renglones redondeados
	 */
	private Double sumaPorTipo(List<ReglonNomina> renglones, int tipo) {
		Double total = Double.valueOf(0D);
		for (ReglonNomina renglon : renglones) {
			if (Long.valueOf(tipo).equals(renglon.getTipoConcepto())) {
				total = RedondeoNomina.suma(total, renglon.getValor());
			}
		}
		return total;
	}

	/**
	 * Suma los renglones cuyo concepto cumple un rol del motor.
	 *
	 * Sustituye al antiguo sumaAporte, que localizaba los aportes por la terna
	 * baseCalculo = IMPONIBLE_IESS mas tipoConcepto. Eso contradecia la decision de que
	 * el motor localiza SIEMPRE por CPNMROLM: la terna discrimina en el catalogo del
	 * script 08, pero deja de hacerlo en cuanto el cliente agrega un egreso propio sobre
	 * la base imponible del IESS, y ese egreso se sumaria al aporte personal sin que
	 * nadie lo note.
	 *
	 * @param renglones		: Renglones generados
	 * @param rolConcepto	: Codigo alterno del detalle del rubro RHH_ROL_CONCEPTO_MOTOR
	 * @return				: La suma de renglones redondeados
	 */
	private Double sumaPorRol(List<ReglonNomina> renglones, int rolConcepto) {
		Double total = Double.valueOf(0D);
		for (ReglonNomina renglon : renglones) {
			ConceptoNomina concepto = renglon.getConceptoNomina();
			if (concepto == null || concepto.getRolMotor() == null) {
				continue;
			}
			if (Long.valueOf(rolConcepto).equals(concepto.getRolMotor())) {
				total = RedondeoNomina.suma(total, renglon.getValor());
			}
		}
		return total;
	}

	/**
	 * Neto = ingresos menos egresos. Los patronales y las provisiones no lo afectan.
	 *
	 * @param renglones	: Renglones generados
	 * @return			: El neto
	 */
	private Double calculaNeto(List<ReglonNomina> renglones) {
		Double ingresos = sumaPorTipo(renglones, RhhTipoConceptoNomina.INGRESO);
		Double egresos = sumaPorTipo(renglones, RhhTipoConceptoNomina.EGRESO);
		return RedondeoNomina.redondea(Double.valueOf(
				ingresos.doubleValue() - egresos.doubleValue()));
	}

	// ===== INICIO enganche valores no pagados (script e2-26, equipo omen-saa-2) =====
	/**
	 * Agrega los dos renglones INFORMATIVOS del ciclo de valores no pagados (§7.1 del plan):
	 * la retencion del periodo actual P (rol de motor 34, -X) y la recuperacion del periodo
	 * anterior P-1 (rol de motor 35, +X). Idempotente por construccion: se llama siempre
	 * despues de {@code eliminaGeneradosByNomina}, asi que reprocesar el rol no duplica nada.
	 *
	 * @param periodo		: Periodo que se esta calculando (P)
	 * @param empleado		: Empleado
	 * @param conceptos		: Catalogo activo de la empresa, para localizar los conceptos por rol
	 * @param nomina		: Cabecera de la nomina en calculo
	 * @param renglones		: Renglones ya generados; se les agregan los dos de este ciclo
	 * @param neto			: Neto ya calculado del periodo P, para la validacion dura
	 * @throws Throwable	: IncomeException si la retencion de P supera el neto de P
	 */
	private void agregaRenglonesValorNoPagado(PeriodoNomina periodo, Empleado empleado,
			List<ConceptoNomina> conceptos, Nomina nomina, List<ReglonNomina> renglones, Double neto)
			throws Throwable {
		Long idEmpleado = empleado.getCodigo();

		// Retencion del periodo P: REGISTRADO (recien creado) o RETENIDO (si el rol ya se
		// habia procesado antes y se esta reprocesando).
		ValorNoPagado vivoEnP = valorNoPagadoDaoService.selectVivoByEmpleadoPeriodo(idEmpleado, periodo.getCodigo());
		if (vivoEnP != null) {
			Double x = vivoEnP.getValor();
			if (x != null && x.doubleValue() > 0D) {
				if (neto != null && x.doubleValue() > neto.doubleValue()) {
					throw new IncomeException("El valor no pagado " + vivoEnP.getCodigo() + " del empleado "
							+ idEmpleado + " (" + x + ") supera el neto calculado del periodo "
							+ periodo.getMes() + "/" + periodo.getAnio() + " (" + neto + "). Jamas puede"
							+ " superar el neto: revise o anule el registro antes de procesar el rol.");
				}
				ConceptoNomina conceptoRetenido = conceptoPorRol(conceptos, RhhRolConceptoMotor.VALOR_NO_PAGADO_RETENIDO);
				if (conceptoRetenido == null) {
					throw new IncomeException("No existe en la empresa el concepto de nomina con rol de motor "
							+ RhhRolConceptoMotor.VALOR_NO_PAGADO_RETENIDO + " (valor no pagado). Falta correr"
							+ " el script que lo crea (rhh/sql/e2-26) antes de procesar el rol del empleado "
							+ idEmpleado + ".");
				}
				renglones.add(nuevoRenglon(nomina, conceptoRetenido, null, Double.valueOf(-x.doubleValue()),
						null, null, RhhOrigenRenglon.CALCULO_AUTOMATICO, "RHH.VNPG", vivoEnP.getCodigo()));
			}
		}

		// Recuperacion del periodo P-1: solo si esta RETENIDO (si esta REGISTRADO, nunca se
		// retuvo porque la orden de P-1 no se genero -- esa inconsistencia la rechaza
		// GeneracionOrdenPagoServiceImpl §7.2, no el motor).
		if (periodo.getEmpresa() == null || periodo.getFechaInicio() == null) {
			return;
		}
		PeriodoNomina periodoAnterior = periodoNominaDaoService.selectByFechaEmpresa(
				periodo.getEmpresa().getCodigo(), periodo.getFechaInicio().minusDays(1));
		if (periodoAnterior == null) {
			return;
		}
		ValorNoPagado retenidoEnPAnterior = valorNoPagadoDaoService
				.selectVivoByEmpleadoPeriodo(idEmpleado, periodoAnterior.getCodigo());
		if (retenidoEnPAnterior == null
				|| !Long.valueOf(RhhEstadoValorNoPagado.RETENIDO).equals(retenidoEnPAnterior.getEstado())) {
			return;
		}
		Double xAnterior = retenidoEnPAnterior.getValor();
		if (xAnterior == null || xAnterior.doubleValue() <= 0D) {
			return;
		}
		ConceptoNomina conceptoRecuperado = conceptoPorRol(conceptos, RhhRolConceptoMotor.VALOR_NO_PAGADO_RECUPERADO);
		if (conceptoRecuperado == null) {
			throw new IncomeException("No existe en la empresa el concepto de nomina con rol de motor "
					+ RhhRolConceptoMotor.VALOR_NO_PAGADO_RECUPERADO + " (valor no pagado del mes anterior)."
					+ " Falta correr el script que lo crea (rhh/sql/e2-26) antes de procesar el rol del"
					+ " empleado " + idEmpleado + ".");
		}
		renglones.add(nuevoRenglon(nomina, conceptoRecuperado, null, xAnterior, null, null,
				RhhOrigenRenglon.CALCULO_AUTOMATICO, "RHH.VNPG", retenidoEnPAnterior.getCodigo()));
	}
	// ===== FIN enganche valores no pagados =====

	/**
	 * Proteccion de neto negativo: recorta los descuentos recortables en orden
	 * descendente de prelacion hasta que el neto deje de ser negativo. Los de ley
	 * nunca se recortan.
	 *
	 * @param renglones		: Renglones generados
	 * @param neto			: Neto negativo actual
	 * @param empleado		: Empleado, para el mensaje de error
	 * @return				: El neto corregido
	 * @throws Throwable	: IncomeException si aun asi queda negativo
	 */
	private Double recortaDescuentos(List<ReglonNomina> renglones, Double neto,
			Empleado empleado) throws Throwable {
		System.out.println("Neto negativo (" + neto + ") para " + empleado.getIdentificacion()
				+ ": se recortan descuentos.");

		// Orden descendente de CPNMORDN: se recorta primero el de menor prelacion.
		List<ReglonNomina> recortables = new ArrayList<ReglonNomina>();
		for (ReglonNomina renglon : renglones) {
			ConceptoNomina concepto = renglon.getConceptoNomina();
			if (concepto != null && SI.equals(concepto.getRecortable())
					&& Long.valueOf(RhhTipoConceptoNomina.EGRESO).equals(renglon.getTipoConcepto())) {
				recortables.add(renglon);
			}
		}
		recortables.sort((uno, otro) -> {
			Integer ordenUno = uno.getConceptoNomina().getOrden();
			Integer ordenOtro = otro.getConceptoNomina().getOrden();
			int a = ordenUno == null ? 0 : ordenUno.intValue();
			int b = ordenOtro == null ? 0 : ordenOtro.intValue();
			return Integer.compare(b, a);
		});

		Double faltante = Double.valueOf(-neto.doubleValue());
		for (ReglonNomina renglon : recortables) {
			if (faltante.doubleValue() <= 0D) {
				break;
			}
			Double valor = renglon.getValor();
			Double recorte = Double.valueOf(Math.min(valor.doubleValue(), faltante.doubleValue()));
			renglon.setValor(RedondeoNomina.redondea(Double.valueOf(
					valor.doubleValue() - recorte.doubleValue())));
			faltante = RedondeoNomina.redondea(Double.valueOf(
					faltante.doubleValue() - recorte.doubleValue()));
		}

		Double netoFinal = calculaNeto(renglones);
		if (netoFinal.doubleValue() < 0D) {
			throw new IncomeException("El neto de " + empleado.getApellidos() + " " + empleado.getNombres()
					+ " (" + empleado.getIdentificacion() + ") queda en " + netoFinal
					+ " aun tras recortar todos los descuentos recortables. Los descuentos de ley"
					+ " —aporte IESS, impuesto a la renta, retencion judicial y prestamos IESS—"
					+ " no se pueden recortar. Revise las novedades y los descuentos del empleado.");
		}
		return netoFinal;
	}

	// =====================================================================
	// Apoyo
	// =====================================================================

	/**
	 * Construye un renglon con el snapshot completo del concepto.
	 *
	 * @param nomina		: Nomina a la que pertenece
	 * @param concepto		: Concepto del catalogo
	 * @param cantidad		: Cantidad, si aplica
	 * @param valor			: Valor ya redondeado
	 * @param base			: Base de calculo usada
	 * @param porcentaje	: Porcentaje aplicado
	 * @param origen		: Codigo alterno del detalle del rubro RHH_ORIGEN_RENGLON
	 * @param tablaOrigen	: Tabla de la que proviene, para trazabilidad
	 * @param idOrigen		: Id del registro de origen
	 * @return				: El renglon sin persistir
	 */
	private ReglonNomina nuevoRenglon(Nomina nomina, ConceptoNomina concepto, Double cantidad, Double valor,
			Double base, Double porcentaje, int origen, String tablaOrigen, Long idOrigen) {
		ReglonNomina renglon = new ReglonNomina();
		renglon.setNomina(nomina);
		renglon.setConceptoNomina(concepto);
		// RNGLCANT y RNGLIMPN son NOT NULL en la tabla original. La mayoria de los
		// renglones no tienen cantidad —un sueldo o un aporte no se miden en unidades—,
		// asi que se graba cero, que es lo que la columna admite para decir "no aplica".
		renglon.setCantidad(cantidad != null ? cantidad : Double.valueOf(0D));
		renglon.setImponible(NO);
		renglon.setValor(RedondeoNomina.redondea(valor));
		renglon.setBaseCalculo(base);
		renglon.setPorcentaje(porcentaje);
		renglon.setOrigen(Long.valueOf(origen));
		renglon.setManual(NO);
		renglon.setTablaReferencia(tablaOrigen);
		renglon.setIdReferencia(idOrigen);
		if (concepto != null) {
			renglon.setDescripcion(concepto.getNombre());
			renglon.setTipoConcepto(concepto.getTipoConcepto());
			// Snapshot de las banderas: si manana cambia el catalogo, el rol historico
			// sigue explicando por que ese renglon entro en cada base.
			renglon.setImponibleIess(concepto.getImponibleIess());
			renglon.setGravadoIr(concepto.getImponibleIr());
			renglon.setPatronal(concepto.getPatronal());
			renglon.setImponible(concepto.getImponibleIess());
		}
		return renglon;
	}

	/**
	 * Genera y opcionalmente persiste una provision del periodo.
	 *
	 * @param periodo		: Periodo de nomina
	 * @param empleado		: Empleado
	 * @param concepto		: Concepto asociado, que aporta la cuenta contable
	 * @param tipoProvision	: Codigo alterno del detalle del rubro RHH_TIPO_PROVISION
	 * @param base			: Base de calculo
	 * @param valor			: Valor provisionado
	 * @param usuario		: Usuario que ejecuta
	 * @param persistir		: false para simular
	 * @throws Throwable	: Excepcion
	 */
	private void generaProvision(PeriodoNomina periodo, Empleado empleado, ConceptoNomina concepto,
			int tipoProvision, Double base, Double valor, String usuario, boolean persistir) throws Throwable {
		if (valor == null || valor.doubleValue() == 0D) {
			return;
		}
		// RRHH #20 (17): una provision con valor y sin concepto se grababa con CPNMCDGO nulo y la cuenta contable quedaba nula. Se rechaza, con o sin
		// persistir, para que tambien la simulacion muestre el problema. Con valor 0 no pasa nada: una empresa sin ese concepto y sin nadie con derecho
		// no se bloquea. calcularPeriodo atrapa la excepcion por contrato (queda en errores) sin cruzar ningun EJB.
		if (concepto == null) {
			throw new IncomeException("No hay un concepto de nomina activo con el rol de provision de " + nombreTipoProvision(tipoProvision)
					+ ": la provision quedaria sin cuenta contable. Configure el concepto y vuelva a calcular.");
		}
		if (!persistir) {
			return;
		}
		ProvisionNomina provision = new ProvisionNomina();
		provision.setPeriodoNomina(periodo);
		provision.setEmpleado(empleado);
		provision.setConceptoNomina(concepto);
		provision.setTipoProvision(Long.valueOf(tipoProvision));
		provision.setBaseCalculo(RedondeoNomina.redondea(base));
		provision.setValor(RedondeoNomina.redondea(valor));
		provision.setEstado(Long.valueOf(1L));
		provision.setFechaRegistro(LocalDateTime.now());
		provision.setUsuarioRegistro(usuario);
		provisionNominaDaoService.save(provision, provision.getCodigo());
	}

	/**
	 * El aviso de la cabecera del periodo (RRHH #20, 9): una nomina huerfana (de un contrato que ya no esta activo) o la de un contrato que fallo a
	 * medias (su cabecera queda en cero) cuentan en el detalle pero no son «procesados».
	 *
	 * @param enDetalle		: Cantidad de nominas guardadas del periodo (COUNT de RHH.NMNA)
	 * @param procesados	: Contratos de esta corrida que terminaron sin error
	 * @return				: «Aviso: ...» con los dos numeros, o null si coinciden
	 */
	static String avisoConteo(long enDetalle, int procesados) {
		if (enDetalle == procesados) {
			return null;
		}
		return "Aviso: el periodo tiene " + enDetalle + " nomina(s) guardada(s) y esta corrida proceso " + procesados
				+ " contrato(s) sin error; la cabecera suma las " + enDetalle + " del detalle.";
	}

	/**
	 * Nombre, en lenguaje de usuario, del tipo de provision (para el mensaje de «sin concepto»).
	 *
	 * @param tipoProvision	: Codigo alterno del detalle del rubro RHH_TIPO_PROVISION
	 * @return				: Por ejemplo «decimo tercero»
	 */
	static String nombreTipoProvision(int tipoProvision) {
		switch (tipoProvision) {
		case RhhTipoProvision.DECIMO_TERCERO: return "decimo tercero";
		case RhhTipoProvision.DECIMO_CUARTO: return "decimo cuarto";
		case RhhTipoProvision.VACACIONES: return "vacaciones";
		case RhhTipoProvision.FONDOS_DE_RESERVA: return "fondos de reserva";
		case RhhTipoProvision.APORTE_PATRONAL: return "aporte patronal";
		case RhhTipoProvision.JUBILACION_PATRONAL: return "jubilacion patronal";
		case RhhTipoProvision.DESAHUCIO: return "desahucio";
		default: return "tipo " + tipoProvision;
		}
	}

	/**
	 * Escribe un acumulado del periodo. Solo se invoca desde cerrarPeriodo.
	 *
	 * @param periodo		: Periodo de nomina
	 * @param idEmpleado	: Id del empleado
	 * @param anio			: Anio
	 * @param mes			: Mes
	 * @param tipo			: Codigo alterno del detalle del rubro RHH_TIPO_ACUMULADO
	 * @param valor			: Valor acumulado
	 * @param dias			: Dias, cuando el tipo es DIAS_TRABAJADOS
	 * @param usuario		: Usuario que ejecuta
	 * @throws Throwable	: Excepcion
	 */
	private void escribeAcumulado(PeriodoNomina periodo, Long idEmpleado, Integer anio, Integer mes,
			int tipo, Double valor, Double dias, String usuario) throws Throwable {
		if ((valor == null || valor.doubleValue() == 0D) && (dias == null || dias.doubleValue() == 0D)) {
			return;
		}
		AcumuladoNomina acumulado = acumuladoNominaDaoService.selectByClave(idEmpleado, anio, mes,
				Long.valueOf(tipo));
		if (acumulado == null) {
			acumulado = new AcumuladoNomina();
			acumulado.setEmpleado(em.find(Empleado.class, idEmpleado));
			acumulado.setAnio(anio);
			acumulado.setMes(mes);
			acumulado.setTipoAcumulado(Long.valueOf(tipo));
			acumulado.setAperturaMigracion(NO);
			acumulado.setEstado(Long.valueOf(1L));
			acumulado.setFechaRegistro(LocalDateTime.now());
		}
		acumulado.setPeriodoNomina(periodo);
		acumulado.setValor(RedondeoNomina.redondea(valor));
		acumulado.setDias(RedondeoNomina.redondeaCantidad(dias));
		acumulado.setUsuarioRegistro(usuario);
		acumuladoNominaDaoService.save(acumulado, acumulado.getCodigo());
	}

	/**
	 * Fecha en que el trabajador cumple el anio de servicio: el dia en que se completa
	 * el mes doce y, por tanto, el ultimo dia SIN derecho a fondo de reserva.
	 *
	 * <p>Antes esto era <code>superaUnAnio</code>, que devolvia un booleano y tiraba la
	 * fecha. El prorrateo del primer mes la necesita, asi que se devuelve la fecha y la
	 * comparacion queda en el llamador. La fuente no cambia: la de ingreso del empleado,
	 * con la de inicio del contrato como respaldo.</p>
	 *
	 * @param empleado	: Empleado
	 * @param contrato	: Contrato
	 * @return			: La fecha del aniversario, o null si no hay fecha de ingreso
	 */
	private LocalDate fechaAniversarioFondosReserva(Empleado empleado, ContratoEmpleado contrato) {
		LocalDate ingreso = empleado.getFechaIngreso() != null
				? empleado.getFechaIngreso() : contrato.getFechaInicio();
		return ingreso == null ? null : ingreso.plusYears(1);
	}

	/**
	 * Base de fondos de reserva del periodo, prorrateada desde el aniversario.
	 *
	 * <p><b>LA CONVENCION DE DIAS ES EXCLUSIVA, Y NO ES LA DE
	 * {@link #calculaDiasTrabajados}.</b> Alli el dia de ingreso SI se trabaja y entra en
	 * la cuenta, que por eso es <code>30 - d + 1</code>. Aqui el mes doce se completa EL
	 * DIA DEL ANIVERSARIO y el derecho nace a partir del mes trece, asi que ese dia NO
	 * cuenta y la cuenta es <code>30 - d</code>. Las dos se parecen lo bastante como para
	 * que reutilizar la primera parezca coherencia: seria un dia de mas en cada mes de
	 * aniversario, con aspecto de estar bien.</p>
	 *
	 * <p>Verificado contra la planilla de fondos de reserva del IESS: Viteri, aniversario
	 * el 25-06, declarado con <b>5 dias y base 366,67</b> = 2200 x 5/30. Del 25 al 30 hay
	 * seis dias; del 26 al 30, cinco. El rol del cliente usa la otra convencion y le paga
	 * seis: cuando las dos fuentes se contradicen, la planilla manda sobre lo que se
	 * declara al IESS.</p>
	 *
	 * <p>El prorrateo se aplica a la BASE y no al importe. Antes de redondear son lo
	 * mismo, pero la base viaja a <code>RNGL</code> y de ahi a la planilla; con el sueldo
	 * entero el importe saldria bien y su base no cuadraria con nada.</p>
	 *
	 * <p>El factor se calcula contra los dias TRABAJADOS, no contra los del mes: asi
	 * quien cumple el anio y sale el mismo mes no se prorratea dos veces --su base ya
	 * viene reducida por {@link #calculaDiasTrabajados}-- y la ventana queda acotada por
	 * los dos extremos. Es el borde que obliga a que este calculo sea uno solo y no una
	 * copia por rama.</p>
	 *
	 * @param contrato		: Contrato a calcular
	 * @param periodo		: Periodo de nomina
	 * @param prnm			: Parametros normativos del anio
	 * @param aniversario	: Fecha del aniversario, ya comprobada dentro del periodo
	 * @param baseFr		: Base de fondos de reserva del periodo, sin prorratear
	 * @param diasTrabajados: Dias trabajados del periodo
	 * @return				: La base prorrateada, o cero si no hay ventana
	 */
	private Double baseFondosReservaProrrateada(ContratoEmpleado contrato, PeriodoNomina periodo,
			ParametroNomina prnm, LocalDate aniversario, Double baseFr, Double diasTrabajados) {
		if (baseFr == null || diasTrabajados == null || diasTrabajados.doubleValue() <= 0D) {
			return Double.valueOf(0D);
		}
		double diasBase = prnm.getDiasMes().doubleValue();
		LocalDate desde = periodo.getFechaInicio();
		LocalDate hasta = periodo.getFechaFin();

		LocalDate inicioReal = contrato.getFechaInicio() != null
				&& contrato.getFechaInicio().isAfter(desde) ? contrato.getFechaInicio() : desde;
		// EL DIA DEL ANIVERSARIO NO CUENTA: el derecho nace al dia siguiente.
		LocalDate inicioFr = aniversario.plusDays(1);
		if (inicioFr.isAfter(inicioReal)) {
			inicioReal = inicioFr;
		}
		LocalDate finReal = hasta;
		if (contrato.getFechaTerminacion() != null && contrato.getFechaTerminacion().isBefore(hasta)) {
			finReal = contrato.getFechaTerminacion();
		} else if (contrato.getFechaFin() != null && contrato.getFechaFin().isBefore(hasta)) {
			finReal = contrato.getFechaFin();
		}
		if (inicioReal.isAfter(finReal)) {
			return Double.valueOf(0D);
		}

		double diaInicio = inicioReal.isAfter(desde) ? inicioReal.getDayOfMonth() : 1D;
		double diaFin = finReal.isBefore(hasta) ? finReal.getDayOfMonth() : diasBase;
		double dias = Math.min(diaFin, diasBase) - Math.min(diaInicio, diasBase) + 1D;
		if (dias < 0D) {
			dias = 0D;
		}
		if (dias > diasBase) {
			dias = diasBase;
		}

		double trabajados = diasTrabajados.doubleValue();
		double factor = Math.min(dias, trabajados) / trabajados;
		return Double.valueOf(baseFr.doubleValue() * factor);
	}

	/**
	 * Indica si ya existe un renglon de ese concepto, para no duplicarlo.
	 *
	 * @param renglones	: Renglones generados
	 * @param concepto	: Concepto a buscar
	 * @return			: true si ya existe
	 */
	private boolean yaTieneRenglon(List<ReglonNomina> renglones, ConceptoNomina concepto) {
		if (concepto == null) {
			return false;
		}
		for (ReglonNomina renglon : renglones) {
			if (renglon.getConceptoNomina() != null
					&& concepto.getCodigo().equals(renglon.getConceptoNomina().getCodigo())) {
				return true;
			}
		}
		return false;
	}

	/**
	/**
	/**
	 * Localiza en el catalogo el concepto que cumple un rol del motor.
	 *
	 * <p>Antes esto se resolvia por la terna (tipo de concepto, tipo de calculo, base de
	 * calculo), que era discriminante en el catalogo inicial pero dejaba de serlo en
	 * cuanto el cliente agregaba un concepto propio: un "Bono navideno" definido como
	 * INGRESO / FORMULA / SBU se habria confundido con el decimo cuarto. Con
	 * <code>CPNMROLM</code> la identificacion es explicita y el indice unico
	 * <code>UQ_CPNM_ROLM</code> impide que dos conceptos reclamen el mismo rol.</p>
	 *
	 * @param conceptos	: Catalogo activo de la empresa
	 * @param rolMotor	: Codigo alterno del detalle del rubro RHH_ROL_CONCEPTO_MOTOR
	 * @return			: El concepto, o null si el rol no esta asignado en el catalogo
	 */
	private ConceptoNomina conceptoPorRol(List<ConceptoNomina> conceptos, int rolMotor) {
		for (ConceptoNomina concepto : conceptos) {
			if (Long.valueOf(rolMotor).equals(concepto.getRolMotor())) {
				return concepto;
			}
		}
		return null;
	}

	/**
	 * Localiza el concepto de hora extra que corresponde al tipo de la hora.
	 *
	 * <p>El tipo de la <code>HREX</code> es un detalle del rubro RHH_TIPO_HORA_EXTRA
	 * (1 suplementaria, 2 extraordinaria, 3 recargo nocturno) y se traduce al rol
	 * equivalente del motor. Ya no se empareja por coincidencia de porcentaje, que
	 * fallaba si dos conceptos compartian recargo.</p>
	 *
	 * @param conceptos	: Catalogo activo de la empresa
	 * @param hora		: Hora extra
	 * @return			: El concepto, o null si el rol no esta asignado
	 */
	private ConceptoNomina conceptoDeHoraExtra(List<ConceptoNomina> conceptos, HoraExtra hora) {
		Long tipo = hora.getTipoHoraExtra();
		if (tipo == null) {
			return null;
		}
		if (Long.valueOf(RhhTipoHoraExtra.SUPLEMENTARIA_50).equals(tipo)) {
			return conceptoPorRol(conceptos, RhhRolConceptoMotor.HORA_SUPLEMENTARIA);
		}
		if (Long.valueOf(RhhTipoHoraExtra.EXTRAORDINARIA_100).equals(tipo)) {
			return conceptoPorRol(conceptos, RhhRolConceptoMotor.HORA_EXTRAORDINARIA);
		}
		if (Long.valueOf(RhhTipoHoraExtra.RECARGO_NOCTURNO_25).equals(tipo)) {
			return conceptoPorRol(conceptos, RhhRolConceptoMotor.RECARGO_NOCTURNO);
		}
		return null;
	}

	/**
	 * Localiza el concepto de retencion en la fuente por servicios profesionales.
	 *
	 * <p><b>Este es el unico concepto que sigue localizandose por la terna</b>: el rubro
	 * 221 no incluye un rol para el, porque no forma parte del calculo ordinario de
	 * nomina sino de la via de servicios profesionales sin dependencia. Si el catalogo
	 * llegara a tener dos egresos porcentuales sobre el total de ingresos, habria que
	 * agregarle su propio rol.</p>
	 *
	 * @param conceptos	: Catalogo activo de la empresa
	 * @return			: El concepto, o null
	 */
	private ConceptoNomina conceptoRetencionServicios(List<ConceptoNomina> conceptos) {
		for (ConceptoNomina concepto : conceptos) {
			if (Long.valueOf(RhhTipoConceptoNomina.EGRESO).equals(concepto.getTipoConcepto())
					&& Long.valueOf(RhhTipoCalculoConcepto.PORCENTAJE_SOBRE_BASE)
							.equals(concepto.getTipoCalculo())
					&& Long.valueOf(RhhBaseCalculo.TOTAL_INGRESOS).equals(concepto.getBaseCalculo())) {
				return concepto;
			}
		}
		return null;
	}

	/**
	 * Siembra en cero los totales monetarios de la cabecera que RHH.NMNA declara
	 * NOT NULL, para que el INSERT previo al calculo de los renglones no los viole.
	 *
	 * @param nomina	: Nomina recien armada
	 */
	private void ceroSiNulo(Nomina nomina) {
		if (nomina.getSalarioBase() == null) {
			nomina.setSalarioBase(Double.valueOf(0D));
		}
		if (nomina.getTotalIngresos() == null) {
			nomina.setTotalIngresos(Double.valueOf(0D));
		}
		if (nomina.getTotalDescuentos() == null) {
			nomina.setTotalDescuentos(Double.valueOf(0D));
		}
		if (nomina.getNetoPagar() == null) {
			nomina.setNetoPagar(Double.valueOf(0D));
		}
	}

	/**
	 * Recupera el periodo y falla con mensaje explicito si no existe.
	 *
	 * @param idPeriodoNomina	: Id del periodo
	 * @return					: El periodo
	 * @throws Throwable		: IncomeException si no existe
	 */
	private PeriodoNomina recuperaPeriodo(Long idPeriodoNomina) throws Throwable {
		PeriodoNomina periodo = periodoNominaDaoService.selectById(idPeriodoNomina,
				NombreEntidadesRhh.PERIODO_NOMINA);
		if (periodo == null) {
			throw new IncomeException("No existe el periodo de nomina " + idPeriodoNomina + ".");
		}
		return periodo;
	}

	/**
	 * Exige que el periodo admita calculo.
	 *
	 * @param periodo		: Periodo de nomina
	 * @throws Throwable	: IncomeException si el estado no lo permite
	 */
	private void exigeEstadoCalculable(PeriodoNomina periodo) throws Throwable {
		Long estado = periodo.getEstado();
		// El criterio vive en EstadoPeriodoNomina: tambien lo usa NovedadNominaService.aprobar (RRHH #20, 23).
		boolean calculable = com.saa.ejb.rhh.util.EstadoPeriodoNomina.admiteCalculo(estado);
		if (!calculable) {
			throw new IncomeException("El periodo esta en estado " + estado
					+ " y ya no admite calculo. Reabralo primero si necesita recalcularlo.");
		}
	}

	/**
	 * Localiza el contrato de un empleado dentro del periodo.
	 *
	 * @param periodo		: Periodo de nomina
	 * @param idEmpresa		: Id de la empresa
	 * @param idEmpleado	: Id del empleado
	 * @return				: El contrato
	 * @throws Throwable	: IncomeException si no lo encuentra
	 */
	private ContratoEmpleado localizaContrato(PeriodoNomina periodo, Long idEmpresa,
			Long idEmpleado) throws Throwable {
		List<ContratoEmpleado> contratos = contratoEmpleadoDaoService.selectActivosEnPeriodo(
				idEmpresa, periodo.getFechaInicio(), periodo.getFechaFin());
		for (ContratoEmpleado contrato : contratos) {
			if (contrato.getEmpleado() != null && idEmpleado.equals(contrato.getEmpleado().getCodigo())) {
				return contrato;
			}
		}
		throw new IncomeException("El empleado " + idEmpleado
				+ " no tiene contrato activo en el periodo " + periodo.getCodigo() + ".");
	}

	/**
	 * Arma el DTO de respuesta a partir de la nomina calculada.
	 *
	 * @param nomina		: Nomina calculada
	 * @param renglones	: Renglones generados en el calculo
	 * @return				: El DTO
	 * @throws Throwable	: Excepcion
	 */
	private ResultadoCalculoNomina armaResultado(Nomina nomina, List<ReglonNomina> renglones) throws Throwable {
		ResultadoCalculoNomina resultado = new ResultadoCalculoNomina();
		resultado.setIdEmpleado(nomina.getEmpleado().getCodigo());
		resultado.setNombreEmpleado(nomina.getEmpleado().getApellidos() + " "
				+ nomina.getEmpleado().getNombres());
		resultado.setDiasTrabajados(nomina.getDiasTrabajados());
		resultado.setTotalIngresos(nomina.getTotalIngresos());
		resultado.setTotalDescuentos(nomina.getTotalDescuentos());
		resultado.setNeto(nomina.getNetoPagar());

		if (renglones == null || renglones.isEmpty()) {
			renglones = reglonNominaDaoService.selectByNomina(nomina.getCodigo());
		}
		List<RenglonCalculado> detalle = new ArrayList<RenglonCalculado>();
		int orden = 1;
		for (ReglonNomina renglon : renglones) {
			RenglonCalculado item = new RenglonCalculado();
			if (renglon.getConceptoNomina() != null) {
				item.setCodigoConcepto(renglon.getConceptoNomina().getCodigoAlterno());
				item.setNombreConcepto(renglon.getConceptoNomina().getNombre());
			}
			item.setTipoConcepto(renglon.getTipoConcepto());
			item.setCantidad(renglon.getCantidad());
			item.setBase(renglon.getBaseCalculo());
			item.setPorcentaje(renglon.getPorcentaje());
			item.setValor(renglon.getValor());
			item.setOrden(renglon.getOrden() != null ? renglon.getOrden() : Integer.valueOf(orden));
			detalle.add(item);
			orden++;
		}
		resultado.setRenglones(detalle);
		return resultado;
	}

	// =====================================================================
	// Decimo tercero pagado por anticipado (e3-21, DISENO-DECIMO-TERCERO-ANTICIPADO.md §A2)
	// =====================================================================

	/** Diciembre: el mes en que se concilia el decimo tercero pagado por anticipado. */
	private static final int MES_DICIEMBRE = 12;

	/** Mes de noviembre: debe estar cerrado para calcular el ajuste de diciembre. */
	private static final int MES_NOVIEMBRE = 11;

	/** Diferencia minima (en valor absoluto) para generar el renglon de ajuste. */
	private static final double AJUSTE_MINIMO_DECIMO_ANTICIPADO = 0.01D;

	/** Estado PAGADA de una liquidacion de beneficio social (LQBSESTD). */
	private static final long LQBS_PAGADA = 2L;

	/**
	 * Liquidacion del decimo tercero del anio del periodo si esta pendiente de ajuste: anticipada
	 * ('S'), PAGADA y sin ajuste aplicado todavia (LQBSVLAJ nulo). Null si no aplica.
	 */
	private com.saa.model.rhh.LiquidacionBeneficioSocial liquidacionAnticipadaPendiente(PeriodoNomina periodo,
			Long idEmpleado) throws Throwable {
		com.saa.model.rhh.LiquidacionBeneficioSocial lqbs = liquidacionBeneficioSocialDaoService
				.selectByEmpleadoTipoAnio(idEmpleado, Long.valueOf(RhhTipoBeneficioSocial.DECIMO_TERCERO),
						periodo.getAnio());
		if (lqbs == null || !"S".equals(lqbs.getAnticipado())
				|| !Long.valueOf(LQBS_PAGADA).equals(lqbs.getEstado()) || lqbs.getValorAjuste() != null) {
			return null;
		}
		return lqbs;
	}

	/**
	 * A2: diferencia entre el decimo tercero real (noviembre ya cerrado, base exacta por ACMN) y lo
	 * pagado por anticipado. Falla si noviembre no esta cerrado. Null si el empleado no tiene un
	 * anticipo pendiente de ajuste.
	 *
	 * @param periodo		: Periodo de diciembre que se calcula
	 * @param idEmpleado	: Id del empleado
	 * @return				: real - pagado, redondeado; null si no aplica
	 * @throws Throwable	: IncomeException si noviembre no esta cerrado
	 */
	private Double calculaAjusteDecimoAnticipado(PeriodoNomina periodo, Long idEmpleado) throws Throwable {
		com.saa.model.rhh.LiquidacionBeneficioSocial lqbs = liquidacionAnticipadaPendiente(periodo, idEmpleado);
		if (lqbs == null) {
			return null;
		}
		if (!noviembreCerrado(periodo)) {
			throw new IncomeException("Cierre el rol de noviembre antes de calcular diciembre: hay décimo"
					+ " tercero pagado por anticipado por conciliar");
		}
		Double real = beneficioSocialService.valorDecimoTerceroReal(idEmpleado, periodo.getAnio());
		double pagado = lqbs.getValorPagado() != null ? lqbs.getValorPagado().doubleValue() : 0D;
		return RedondeoNomina.redondea(Double.valueOf(real.doubleValue() - pagado));
	}

	/** Noviembre del anio del periodo (mensual, de la misma empresa) esta CERRADO. */
	private boolean noviembreCerrado(PeriodoNomina periodo) throws Throwable {
		Integer clave = Integer.valueOf(periodo.getAnio().intValue() * 100 + MES_NOVIEMBRE);
		List<PeriodoNomina> noviembre = periodoNominaDaoService.selectMensualesEntre(
				periodo.getEmpresa().getCodigo(), clave, clave);
		for (PeriodoNomina p : noviembre) {
			if (Long.valueOf(RhhEstadoPeriodoNomina.CERRADO).equals(p.getEstado())) {
				return true;
			}
		}
		return false;
	}

	/**
	 * A2, al cerrar diciembre: graba en la liquidacion anticipada el ajuste que llevo el rol
	 * (renglones 37 menos 38 de la nomina; 0 si no hubo diferencia) y el periodo donde se aplico.
	 */
	private void grabaAjusteDecimoAnticipado(PeriodoNomina periodo, Nomina nomina) throws Throwable {
		Long idEmpleado = nomina.getEmpleado().getCodigo();
		com.saa.model.rhh.LiquidacionBeneficioSocial lqbs = liquidacionAnticipadaPendiente(periodo, idEmpleado);
		if (lqbs == null) {
			return;
		}
		double ajuste = 0D;
		List<ReglonNomina> renglones = reglonNominaDaoService.selectByNomina(nomina.getCodigo());
		if (renglones != null) {
			for (ReglonNomina renglon : renglones) {
				Long rol = renglon.getConceptoNomina() != null ? renglon.getConceptoNomina().getRolMotor() : null;
				double valor = renglon.getValor() != null ? renglon.getValor().doubleValue() : 0D;
				if (rol != null && rol.intValue() == RhhRolConceptoMotor.AJUSTE_DECIMO_TERCERO_ANTICIPADO_A_FAVOR) {
					ajuste += valor;
				} else if (rol != null
						&& rol.intValue() == RhhRolConceptoMotor.AJUSTE_DECIMO_TERCERO_ANTICIPADO_EN_CONTRA) {
					ajuste -= valor;
				}
			}
		}
		lqbs.setValorAjuste(RedondeoNomina.redondea(Double.valueOf(ajuste)));
		lqbs.setPeriodoAjuste(periodo);
		liquidacionBeneficioSocialDaoService.save(lqbs, lqbs.getCodigo());
		System.out.println("Ajuste del decimo tercero anticipado grabado, empleado: " + idEmpleado + ", ajuste: "
				+ lqbs.getValorAjuste());
	}
}
