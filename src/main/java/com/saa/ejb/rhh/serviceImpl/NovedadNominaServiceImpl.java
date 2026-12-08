package com.saa.ejb.rhh.serviceImpl;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.basico.ejb.UsuarioDaoService;
import com.saa.basico.ejb.UsuarioValidacionService;
import com.saa.ejb.rhh.dao.ContratoEmpleadoDaoService;
import com.saa.ejb.rhh.dao.NovedadNominaDaoService;
import com.saa.ejb.rhh.dao.PeriodoNominaDaoService;
import com.saa.ejb.rhh.util.EstadoPeriodoNomina;
import com.saa.ejb.rhh.util.NovedadNoExisteException;
import com.saa.ejb.rhh.util.RedondeoNomina;
import com.saa.ejb.rhh.util.SinPermisoAprobarException;
import com.saa.model.rhh.ContratoEmpleado;
import com.saa.model.rhh.PeriodoNomina;
import com.saa.rubros.Rubros;
import com.saa.ejb.rhh.service.NovedadNominaService;
import com.saa.model.rhh.NovedadNomina;
import com.saa.model.rhh.NombreEntidadesRhh;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;

/**
 * @author GaemiSoft
 * <p>Implementacion de la interfaz NovedadNominaService.
 *  Contiene los servicios relacionados con la entidad NovedadNomina.</p>
 */
@Stateless
public class NovedadNominaServiceImpl implements NovedadNominaService {

	/** Propiedad (apagada por defecto): aprobar es un acto aparte de capturar. Ver RRHH-20-MOTOR-NOMINA-9-17-18-23.md, 23 (b) y (c). */
	public static final String PROPIEDAD_APROBACION_SEPARADA = "saa.rhh.aprobacionNovedadSeparada";

	/** Propiedad con el codigo del nodo «APROBAR NOVEDAD» del arbol de seguridades (SCP.PJRQ); 1572 por defecto. */
	public static final String PROPIEDAD_PERMISO_APROBAR = "saa.rhh.permisoAprobarNovedad";

	private static final long PERMISO_APROBAR_POR_DEFECTO = 1572L;

	/** Estado «activo» de una novedad (NVNMESTD), el mismo que lee el motor. */
	private static final Long ESTADO_ACTIVA = Long.valueOf(1L);

	@EJB
	private NovedadNominaDaoService novedadNominaDaoService;

	@EJB
	private ContratoEmpleadoDaoService contratoEmpleadoDaoService;

	@EJB
	private PeriodoNominaDaoService periodoNominaDaoService;

	@EJB
	private UsuarioValidacionService usuarioValidacionService;

	@EJB
	private UsuarioDaoService usuarioDaoService;

	/** {@code true} si {@link #PROPIEDAD_APROBACION_SEPARADA} esta encendida. */
	public static boolean aprobacionSeparada() {
		return Boolean.parseBoolean(System.getProperty(PROPIEDAD_APROBACION_SEPARADA, "false").trim());
	}

	@Override
	public void save(List<NovedadNomina> lista) throws Throwable {
		System.out.println("Ingresa al metodo save de novedadNomina service");
		for (NovedadNomina registro : lista) {
			prepara(registro);
			novedadNominaDaoService.save(registro, registro.getCodigo());
		}
	}

	@Override
	public void remove(List<Long> id) throws Throwable {
		System.out.println("Ingresa al metodo remove[] de novedadNomina service");
		//INSTANCIA UNA ENTIDAD
		NovedadNomina novedadNomina = new NovedadNomina();
		//ELIMINA UNO A UNO LOS REGISTROS DEL ARREGLO
		for (Long registro : id) {
			novedadNominaDaoService.remove(novedadNomina, registro);
		}
	}

	@Override
	public List<NovedadNomina> selectAll() throws Throwable {
		System.out.println("Ingresa al metodo (selectAll) NovedadNomina");
		//CREA EL LISTADO CON LOS REGISTROS DE LA BUSQUEDA
		List<NovedadNomina> result = novedadNominaDaoService.selectAll(NombreEntidadesRhh.NOVEDAD_NOMINA);
		if (result.isEmpty()) {
			throw new IncomeException("Busqueda completa de novedadNomina no devolvio ningun registro");
		}
		//RETORNA ARREGLO DE OBJETOS
		return result;
	}

	@Override
	public NovedadNomina selectById(Long id) throws Throwable {
		System.out.println("Ingresa al selectById de novedadNomina con id: " + id);
		return novedadNominaDaoService.selectById(id, NombreEntidadesRhh.NOVEDAD_NOMINA);
	}

	@Override
	public List<NovedadNomina> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
		System.out.println("Ingresa al metodo (selectByCriteria) NovedadNomina");
		//CREA EL LISTADO CON LOS REGISTROS DE LA BUSQUEDA
		List<NovedadNomina> result = novedadNominaDaoService.selectByCriteria(datos, NombreEntidadesRhh.NOVEDAD_NOMINA);
		if (result.isEmpty()) {
			throw new IncomeException("Busqueda por criterio de novedadNomina no devolvio ningun registro");
		}
		//RETORNA ARREGLO DE OBJETOS
		return result;
	}

	@Override
	public NovedadNomina saveSingle(NovedadNomina novedadNomina) throws Throwable {
		System.out.println("Ingresa al metodo (saveSingle) NovedadNomina");
		prepara(novedadNomina);
		novedadNomina = novedadNominaDaoService.save(novedadNomina, novedadNomina.getCodigo());
		return novedadNomina;
	}

	/**
	 * Lo que se hace antes de grabar una novedad desde la captura (saveSingle y save(List)): (18) exige contrato vigente en el periodo y, con la
	 * propiedad de aprobacion separada encendida, (23 b) impide que la captura apruebe.
	 */
	private void prepara(NovedadNomina nueva) throws Throwable {
		NovedadNomina previo = nueva.getCodigo() != null ? novedadNominaDaoService.selectByIdONulo(nueva.getCodigo()) : null;
		exigeContratoVigente(nueva, previo);
		if (aprobacionSeparada()) {
			aplicaGuardaDeAprobacion(nueva, previo);
		}
	}

	/**
	 * RRHH #20 (18): una novedad solo vale si el empleado tiene contrato en el periodo, con el MISMO selector que usa el motor
	 * ({@code selectActivosEnPeriodo}): vale si y solo si el motor la va a leer. Corre en el alta y, en la actualizacion, solo si cambio el
	 * empleado o el periodo (para no bloquear la edicion o la anulacion de una fila vieja).
	 */
	void exigeContratoVigente(NovedadNomina nueva, NovedadNomina previo) throws Throwable {
		if (nueva.getEmpleado() == null || nueva.getEmpleado().getCodigo() == null
				|| nueva.getPeriodoNomina() == null || nueva.getPeriodoNomina().getCodigo() == null) {
			return; // los NOT NULL de RHH.NVNM dicen lo que falta
		}
		Long idEmpleado = nueva.getEmpleado().getCodigo();
		Long idPeriodo = nueva.getPeriodoNomina().getCodigo();
		if (previo != null && previo.getEmpleado() != null && previo.getPeriodoNomina() != null
				&& Objects.equals(idEmpleado, previo.getEmpleado().getCodigo())
				&& Objects.equals(idPeriodo, previo.getPeriodoNomina().getCodigo())) {
			return;
		}
		PeriodoNomina periodo = recuperaPeriodo(idPeriodo);
		List<ContratoEmpleado> contratos = contratoEmpleadoDaoService.selectActivosEnPeriodo(
				periodo.getEmpresa().getCodigo(), periodo.getFechaInicio(), periodo.getFechaFin());
		if (contratos != null) {
			for (ContratoEmpleado contrato : contratos) {
				if (contrato.getEmpleado() != null && idEmpleado.equals(contrato.getEmpleado().getCodigo())) {
					return;
				}
			}
		}
		throw new IncomeException("El empleado no tiene contrato vigente en el periodo del " + periodo.getFechaInicio() + " al "
				+ periodo.getFechaFin() + ": la novedad no entraria en la nomina.");
	}

	/**
	 * RRHH #20 (23 b), solo con la propiedad encendida. Alta: nace pendiente, venga lo que venga. Actualizacion: los tres campos de aprobacion
	 * salen de lo guardado, no del cuerpo; si estaba aprobada y cambia el empleado, el concepto, el periodo, la cantidad o el valor, vuelve a
	 * pendiente.
	 */
	void aplicaGuardaDeAprobacion(NovedadNomina nueva, NovedadNomina previo) {
		if (previo == null) {
			pendiente(nueva);
			return;
		}
		nueva.setAprobada(previo.getAprobada());
		nueva.setUsuarioAprueba(previo.getUsuarioAprueba());
		nueva.setFechaAprobacion(previo.getFechaAprobacion());
		if ("S".equals(previo.getAprobada()) && cambioLoQueSeAprobo(previo, nueva)) {
			pendiente(nueva);
		}
	}

	private void pendiente(NovedadNomina n) {
		n.setAprobada("N");
		n.setUsuarioAprueba(null);
		n.setFechaAprobacion(null);
	}

	private boolean cambioLoQueSeAprobo(NovedadNomina previo, NovedadNomina nueva) {
		return !Objects.equals(previo.getEmpleado() != null ? previo.getEmpleado().getCodigo() : null,
						nueva.getEmpleado() != null ? nueva.getEmpleado().getCodigo() : null)
				|| !Objects.equals(previo.getConceptoNomina() != null ? previo.getConceptoNomina().getCodigo() : null,
						nueva.getConceptoNomina() != null ? nueva.getConceptoNomina().getCodigo() : null)
				|| !Objects.equals(previo.getPeriodoNomina() != null ? previo.getPeriodoNomina().getCodigo() : null,
						nueva.getPeriodoNomina() != null ? nueva.getPeriodoNomina().getCodigo() : null)
				|| !RedondeoNomina.sonIguales(previo.getCantidad(), nueva.getCantidad())
				|| !RedondeoNomina.sonIguales(previo.getValor(), nueva.getValor());
	}

	private PeriodoNomina recuperaPeriodo(Long idPeriodo) throws Throwable {
		PeriodoNomina periodo = null;
		try {
			periodo = periodoNominaDaoService.selectById(idPeriodo, NombreEntidadesRhh.PERIODO_NOMINA);
		} catch (Throwable e) {
			periodo = null;
		}
		if (periodo == null) {
			throw new IncomeException("No existe el periodo de nomina " + idPeriodo + ".");
		}
		return periodo;
	}

	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRED)
	public int aprobar(List<Long> ids, String usuario) throws Throwable {
		System.out.println("Ingresa al metodo aprobar de novedadNomina service, " + (ids != null ? ids.size() : 0) + " id(s)");
		usuario = usuarioValidacionService.validar(usuario);
		if (ids == null || ids.isEmpty()) {
			throw new IncomeException("No se indico ninguna novedad que aprobar.");
		}
		// 1) Todas existen, o no se aprueba ninguna.
		List<NovedadNomina> novedades = new java.util.ArrayList<NovedadNomina>();
		for (Long id : ids) {
			NovedadNomina novedad = id != null ? novedadNominaDaoService.selectByIdONulo(id) : null;
			if (novedad == null) {
				throw new NovedadNoExisteException(id);
			}
			novedades.add(novedad);
		}
		// 2) El permiso (con la propiedad encendida), por empresa de los periodos de la tanda.
		Set<Long> empresas = new HashSet<Long>();
		for (NovedadNomina novedad : novedades) {
			PeriodoNomina periodo = recuperaPeriodo(novedad.getPeriodoNomina().getCodigo());
			if (empresas.add(periodo.getEmpresa().getCodigo())) {
				exigePermisoDeAprobar(usuario, periodo.getEmpresa().getCodigo());
			}
		}
		// 3) Reglas de cada novedad.
		List<NovedadNomina> porAprobar = new java.util.ArrayList<NovedadNomina>();
		for (NovedadNomina novedad : novedades) {
			if (!ESTADO_ACTIVA.equals(novedad.getEstado())) {
				throw new IncomeException("La novedad " + novedad.getCodigo() + " esta anulada y no se puede aprobar. No se aprobo ninguna de la tanda.");
			}
			PeriodoNomina periodo = recuperaPeriodo(novedad.getPeriodoNomina().getCodigo());
			if (!EstadoPeriodoNomina.admiteCalculo(periodo.getEstado())) {
				throw new IncomeException("La novedad " + novedad.getCodigo() + " es de un periodo en estado " + periodo.getEstado()
						+ " que ya no admite cambios. No se aprobo ninguna de la tanda.");
			}
			if (!"S".equals(novedad.getAprobada()) && !porAprobar.contains(novedad)) {
				porAprobar.add(novedad);
			}
		}
		// 4) Se escriben los tres campos juntos, por el DAO (la guarda de saveSingle no aplica).
		LocalDate hoy = LocalDate.now();
		for (NovedadNomina novedad : porAprobar) {
			novedad.setAprobada("S");
			novedad.setUsuarioAprueba(usuario);
			novedad.setFechaAprobacion(hoy);
			novedadNominaDaoService.save(novedad, novedad.getCodigo());
		}
		return porAprobar.size();
	}

	/**
	 * RRHH #20 (23 c): con la propiedad encendida, verifica EN EL SERVIDOR el permiso de aprobar. Apagada la propiedad, o el interruptor de permisos
	 * del rubro MANEJA_PERMISOS (7), detalle 1, apagado o ilegible, no valida (mismo criterio que el FE: un rubro ilegible no deja afuera a toda la
	 * empresa). Encendidos, el SP de seguridades tiene que dar «OK».
	 */
	void exigePermisoDeAprobar(String usuario, Long idEmpresa) throws Throwable {
		if (!aprobacionSeparada() || !interruptorDePermisosEncendido()) {
			return;
		}
		Long idUsuario = usuarioValidacionService.idPorNombre(usuario);
		String resultado = usuarioDaoService.verificaPermiso(idEmpresa, idUsuario, idPermisoAprobar());
		if (!"OK".equals(resultado)) {
			throw new SinPermisoAprobarException("No tiene permiso para aprobar novedades de nomina. Pidale a quien administra los permisos que se lo asigne. "
					+ "No se aprobo ninguna de la tanda.");
		}
	}

	/** El interruptor como lo lee el FE: valorAlfanumerico y, si viene vacio, descripcion; encendido si es «1». Ilegible: apagado. */
	boolean interruptorDePermisosEncendido() {
		try {
			// Una sola lectura con getResultList (selectDetalleRubro): el getSingleResult de DetalleRubroDaoService, si no hay fila o hay dos, saldria
			// del EJB como excepcion de sistema y dejaria la transaccion de aprobar en rollback-only aunque aqui se la atrape.
			String[] fila = novedadNominaDaoService.selectDetalleRubro(Rubros.MANEJA_PERMISOS, 1);
			if (fila == null) {
				return false;
			}
			String valor = fila[0];
			if (valor == null || valor.isBlank()) {
				valor = fila[1];
			}
			return valor != null && "1".equals(valor.trim());
		} catch (Throwable e) {
			System.out.println("Aviso: no se pudo leer el interruptor de permisos (rubro 7, detalle 1): " + e.getMessage());
			return false;
		}
	}

	private Long idPermisoAprobar() {
		try {
			return Long.valueOf(System.getProperty(PROPIEDAD_PERMISO_APROBAR, String.valueOf(PERMISO_APROBAR_POR_DEFECTO)).trim());
		} catch (NumberFormatException e) {
			return Long.valueOf(PERMISO_APROBAR_POR_DEFECTO);
		}
	}
}
