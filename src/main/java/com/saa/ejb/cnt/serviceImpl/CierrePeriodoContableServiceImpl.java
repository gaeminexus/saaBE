package com.saa.ejb.cnt.serviceImpl;

import java.time.LocalDateTime;
import java.util.List;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.cnt.service.CierrePeriodoContableService;
import com.saa.ejb.cnt.service.EstadoCierreService;
import com.saa.ejb.cnt.service.dto.EstadoPeriodo;
import com.saa.model.cnt.CierrePeriodoListener;
import com.saa.model.cnt.HistorialCierrePeriodo;
import com.saa.model.cnt.Periodo;
import com.saa.rubros.EstadoPeriodos;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * C17 — Implementación de {@link CierrePeriodoContableService}. docs/logica-negocio/cnt/CIERRES-BLOQUEANTES.md.
 */
@Stateless
public class CierrePeriodoContableServiceImpl implements CierrePeriodoContableService {

    /** U-2: todo proceso que graba valida el usuario PRIMERO (sin usuario válido no se hace nada). */
    @jakarta.ejb.EJB
    private com.saa.basico.ejb.UsuarioValidacionService usuarioValidacionService;

	@PersistenceContext
	private EntityManager em;

	@EJB
	private EstadoCierreService estadoCierreService;

	/** Lote 22 (2.4): control 1.4.02 = 1.4.99.05 del cierre de cartera, para el bloqueo de /prdo/cerrar. */
	@EJB
	private com.saa.ejb.crd.service.ControlProvisionInteresService controlProvisionInteresService;

	private static String mesTexto(Long anio, Long mes) {
		return anio + "-" + (mes != null && mes < 10 ? "0" + mes : String.valueOf(mes));
	}

	private static long clave(Long anio, Long mes) {
		return anio.longValue() * 100L + mes.longValue();
	}

	private static long claveAnterior(Long anio, Long mes) {
		return mes.longValue() == 1L ? (anio.longValue() - 1L) * 100L + 12L : clave(anio, mes) - 1L;
	}

	private static String textoClave(long c) {
		long m = c % 100L;
		return (c / 100L) + "-" + (m < 10 ? "0" + m : String.valueOf(m));
	}

	private void validaParametros(Long idEmpresa, Long anio, Long mes, String usuario) {
		if (idEmpresa == null || anio == null || mes == null || mes < 1 || mes > 12) {
			throw new IncomeException("idEmpresa, anio y mes (1 a 12) son obligatorios.");
		}
		// U-2: lo primero, el usuario existe (helper único); sin usuario válido no se hace nada.
		usuario = usuarioValidacionService.validar(usuario);
	}

	private Periodo periodo(Long idEmpresa, Long anio, Long mes) {
		List<Periodo> lista = em.createQuery("select p from Periodo p where p.empresa.codigo = :e and p.anio = :a"
				+ " and p.mes = :m order by p.codigo", Periodo.class)
				.setParameter("e", idEmpresa).setParameter("a", anio).setParameter("m", mes)
				.getResultList();
		if (lista.isEmpty()) {
			throw new IncomeException("No existe el período contable " + mesTexto(anio, mes) + " en la empresa "
					+ idEmpresa + " (CNT.PRDO).");
		}
		return lista.get(0);
	}

	private boolean cerrado(String tipo, Long idEmpresa, long c) throws Throwable {
		Long anio = c / 100L;
		Long mes = c % 100L;
		return HistorialCierrePeriodo.TIPO_CARTERA.equals(tipo)
				? estadoCierreService.carteraCerrada(idEmpresa, anio, mes)
				: estadoCierreService.contableCerrado(idEmpresa, anio, mes);
	}

	private Long ultimoCerrado(String tipo, Long idEmpresa) throws Throwable {
		return HistorialCierrePeriodo.TIPO_CARTERA.equals(tipo)
				? estadoCierreService.ultimoMesCerradoCartera(idEmpresa)
				: estadoCierreService.ultimoMesCerradoContable(idEmpresa);
	}

	// =====================================================================
	// Orden
	// =====================================================================

	@Override
	public boolean validarOrdenCierre(String tipo, Long idEmpresa, Long anio, Long mes, boolean esArranque)
			throws Throwable {
		long c = clave(anio, mes);
		String problema = null;
		Long ultimo = ultimoCerrado(tipo, idEmpresa);
		if (ultimo != null && ultimo.longValue() > c) {
			problema = "ya hay un mes posterior cerrado (" + textoClave(ultimo) + "): se cierra en orden, del más"
					+ " antiguo al más reciente";
		} else if (!esArranque && ultimo != null && !cerrado(tipo, idEmpresa, claveAnterior(anio, mes))) {
			problema = "el mes anterior " + textoClave(claveAnterior(anio, mes)) + " no está cerrado (último "
					+ "cerrado: " + textoClave(ultimo) + "): cierre primero los meses intermedios";
		}
		if (problema == null) {
			return false;
		}
		if (estadoCierreService.permiteFueraDeOrden()) {
			System.out.println("C17: cierre " + tipo + " " + mesTexto(anio, mes) + " FUERA DE ORDEN permitido por "
					+ EstadoCierreService.PROPIEDAD_FUERA_DE_ORDEN + ": " + problema);
			return true;
		}
		throw new IncomeException("CIERRE_FUERA_DE_ORDEN: no se puede cerrar " + tipo.toLowerCase() + " de "
				+ mesTexto(anio, mes) + ": " + problema + ".");
	}

	@Override
	public boolean validarOrdenReapertura(String tipo, Long idEmpresa, Long anio, Long mes) throws Throwable {
		long c = clave(anio, mes);
		Long ultimo = ultimoCerrado(tipo, idEmpresa);
		if (ultimo == null || ultimo.longValue() <= c) {
			return false;
		}
		if (estadoCierreService.permiteFueraDeOrden()) {
			System.out.println("C17: reapertura " + tipo + " " + mesTexto(anio, mes) + " FUERA DE ORDEN permitida por "
					+ EstadoCierreService.PROPIEDAD_FUERA_DE_ORDEN + " (último cerrado " + textoClave(ultimo) + ")");
			return true;
		}
		throw new IncomeException("CIERRE_FUERA_DE_ORDEN: solo se reabre el último mes cerrado; " + mesTexto(anio, mes)
				+ " tiene meses posteriores cerrados para " + tipo.toLowerCase() + " (el último es " + textoClave(ultimo)
				+ "). Reabra en cascada desde el más reciente.");
	}

	// =====================================================================
	// Cierre / reapertura contable
	// =====================================================================

	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRED)
	public EstadoPeriodo cerrar(Long idEmpresa, Long anio, Long mes, String usuario, String ip, String motivo)
			throws Throwable {
		return cerrar(idEmpresa, anio, mes, usuario, ip, motivo, null);
	}

	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRED)
	public EstadoPeriodo cerrar(Long idEmpresa, Long anio, Long mes, String usuario, String ip, String motivo,
			List<com.saa.ejb.cnt.service.dto.ExcepcionCandado> excepciones) throws Throwable {
		System.out.println("C17 cerrar periodo contable " + mesTexto(anio, mes) + " empresa " + idEmpresa + " usuario " + usuario);
		validaParametros(idEmpresa, anio, mes, usuario);
		Periodo periodo = periodo(idEmpresa, anio, mes);
		if (CierrePeriodoListener.contableCerrado(periodo)) {
			throw new IncomeException("El período contable " + mesTexto(anio, mes) + " ya está CERRADO"
					+ (periodo.getUsuarioCierreContable() != null ? " (por " + periodo.getUsuarioCierreContable() + ")" : "") + ".");
		}
		if (periodo.getEstado() == null || periodo.getEstado().longValue() != EstadoPeriodos.MAYORIZADO) {
			throw new IncomeException("El período contable " + mesTexto(anio, mes) + " no está MAYORIZADO (estado "
					+ periodo.getEstado() + "): mayorice el período antes de cerrarlo, para que los estados financieros"
					+ " definitivos salgan de saldos mayorizados.");
		}
		if (!estadoCierreService.carteraCerrada(idEmpresa, anio, mes)) {
			throw new IncomeException("El cierre contable de " + mesTexto(anio, mes) + " exige la cartera del mes cerrada:"
					+ " ejecute antes el cierre–apertura de cartera (POST /cierrecartera/ejecutar).");
		}
		// Lote 22 (2.4) + L-8: con el devengo completo activo al corte y la propiedad encendida (apagada por defecto), no se cierra el período contable si la CONTABILIDAD
		// de hoy tiene la 1.4.02 distinta de la 1.4.99.05 (por grupo de cuentas y en total, con todos los asientos vigentes del mes: el asiento D206 que el contador hace
		// despues del cierre de cartera la deja en cero y levanta el bloqueo). Ya no depende de que la corrida tenga un ajuste de ultimo recurso.
		java.time.LocalDate corteMes = java.time.YearMonth.of(anio.intValue(), mes.intValue()).atEndOfMonth();
		if (com.saa.ejb.crd.service.ModoCorteCartera.bloqueoCierreProvisionActivo()
				&& com.saa.ejb.crd.service.ModoCorteCartera.devengoCompletoActivo(corteMes)) {
			com.saa.ejb.crd.service.dto.ResultadoControlProvision control =
					controlProvisionInteresService.controlParaCierreContable(idEmpresa, corteMes);
			if (control.isAplica() && !control.isCuadra()) {
				StringBuilder detalle = new StringBuilder();
				for (String excepcion : control.getExcepciones()) {
					detalle.append(detalle.length() > 0 ? "; " : "").append(excepcion);
				}
				if (detalle.length() == 0) {
					detalle.append("1.4.02 ").append(control.getTotalContable1402()).append(" vs 1.4.99.05 ").append(control.getTotalContable149905());
				}
				throw new IncomeException("CIERRE_PROVISION_DESCUADRADA: no se puede cerrar el período contable " + mesTexto(anio, mes)
						+ ": la 1.4.02 y la 1.4.99.05 no cuadran en la contabilidad actual (" + detalle + ")."
						+ " Registre el asiento que falta (con todos los asientos vigentes del mes ya contados) y vuelva a cerrar.");
			}
		}
		// C51: candado del cierre contable (propiedad saa.cierres.candadoCierre, apagada por defecto). Encendido: se rechaza con controles en ERROR sin excepcion o con las G
		// incompletas, con errores o no vigentes. Apagado: el cierre sigue como siempre y la bitacora deja lo que habria bloqueado (nunca corta).
		String notaCandado = null;
		boolean candadoActivo = com.saa.ejb.cnt.service.CandadoCierreContableService.activo();
		if (candadoActivo) {
			com.saa.ejb.cnt.service.dto.ResultadoCandado candado = candadoCierreContableService.consultar(idEmpresa, anio, mes, excepciones);
			if (candado.isBloquearia()) {
				throw new IncomeException("CIERRE_CANDADO: no se puede cerrar el período contable " + mesTexto(anio, mes) + ": "
						+ com.saa.ejb.cnt.service.ReglaCandadoCierre.texto(candado.getFallas(), false)
						+ ". Corrija lo que falla; solo los controles del semaforo admiten una excepcion con motivo (cuerpo de POST /prdo/cerrar:"
						+ " [{codigoControl, motivo}]); las G incompletas, con errores o desactualizadas no. Consulta: GET /prdo/candado/{idEmpresa}/{anio}/{mes}.");
			}
			notaCandado = notaCandado(candado, true);
		} else {
			try {
				notaCandado = notaCandado(candadoCierreContableService.consultar(idEmpresa, anio, mes, excepciones), false);
			} catch (Throwable e) {
				System.out.println("C51: candado apagado; no se pudo evaluar lo que habria bloqueado: " + e.getMessage());
				notaCandado = "CANDADO APAGADO: no se pudo evaluar (" + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()) + ").";
			}
		}

		boolean fueraDeOrden = validarOrdenCierre(HistorialCierrePeriodo.TIPO_CONTABLE, idEmpresa, anio, mes, false);

		LocalDateTime ahora = LocalDateTime.now();
		periodo.setCerradoContable(1L);
		periodo.setFechaCierreContable(ahora);
		periodo.setUsuarioCierreContable(usuario.trim());
		em.merge(periodo);
		registrarBitacora(HistorialCierrePeriodo.TIPO_CONTABLE, HistorialCierrePeriodo.ACCION_CIERRE, idEmpresa, anio, mes,
				usuario, ip, motivoConCandado(motivo, notaCandado), periodo.getCodigo(), null, fueraDeOrden);
		em.flush();
		return estadoCierreService.estadoPeriodo(idEmpresa, anio, mes);
	}

	/** C51: texto para la bitacora (CNT.HCPR): excepciones aplicadas (candado encendido) o lo que habria bloqueado (apagado); nulo si no hay nada que decir. */
	private String notaCandado(com.saa.ejb.cnt.service.dto.ResultadoCandado candado, boolean activo) {
		String cubiertas = com.saa.ejb.cnt.service.ReglaCandadoCierre.texto(candado.getFallas(), true);
		String sinCubrir = com.saa.ejb.cnt.service.ReglaCandadoCierre.texto(candado.getFallas(), false);
		StringBuilder sb = new StringBuilder();
		if (!cubiertas.isEmpty()) {
			sb.append("CANDADO EXCEPCIONES: ").append(cubiertas).append(". ");
		}
		if (!activo && !sinCubrir.isEmpty()) {
			sb.append("CANDADO APAGADO, habria bloqueado: ").append(sinCubrir).append(".");
		}
		return sb.length() == 0 ? null : sb.toString().trim();
	}

	/** C51: motivo del usuario (hasta 200 caracteres) mas la nota del candado; HCPRMTVO tiene 1000 y registrarBitacora trunca el sobrante. */
	private String motivoConCandado(String motivo, String nota) {
		if (nota == null) {
			return motivo;
		}
		String base = motivo != null && !motivo.trim().isEmpty() ? motivo.trim() : "";
		if (base.length() > 200) {
			base = base.substring(0, 200);
		}
		return (base.isEmpty() ? "" : base + " | ") + nota;
	}

	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRED)
	public EstadoPeriodo reabrir(Long idEmpresa, Long anio, Long mes, String usuario, String ip, String motivo)
			throws Throwable {
		System.out.println("C17 reabrir periodo contable " + mesTexto(anio, mes) + " empresa " + idEmpresa + " usuario " + usuario);
		validaParametros(idEmpresa, anio, mes, usuario);
		if (motivo == null || motivo.trim().isEmpty()) {
			throw new IncomeException("El motivo de la reapertura es obligatorio (queda en la bitácora CNT.HCPR).");
		}
		Periodo periodo = periodo(idEmpresa, anio, mes);
		if (!CierrePeriodoListener.contableCerrado(periodo)) {
			throw new IncomeException("El período contable " + mesTexto(anio, mes) + " no está cerrado.");
		}
		boolean fueraDeOrden = validarOrdenReapertura(HistorialCierrePeriodo.TIPO_CONTABLE, idEmpresa, anio, mes);

		// A21 (P3-e1): con saa.periodos.toleraMayorizacionColgante (apagada) una referencia PRDOMYRZ a una mayorizacion que ya no existe se limpia al reabrir, con constancia en la bitacora.
		if (com.saa.ejb.cnt.service.ReglaMayorizacionColgante.activa() && com.saa.ejb.cnt.service.ReglaMayorizacionColgante.esColgante(periodo.getIdMayorizacion(),
				periodo.getIdMayorizacion() != null && em.find(com.saa.model.cnt.Mayorizacion.class, periodo.getIdMayorizacion()) != null)) {
			motivo = motivo + com.saa.ejb.cnt.service.ReglaMayorizacionColgante.nota(periodo.getIdMayorizacion());
			periodo.setIdMayorizacion(null);
			if (periodo.getEstado() != null && periodo.getEstado().longValue() == EstadoPeriodos.MAYORIZADO) {
				periodo.setEstado(Long.valueOf(EstadoPeriodos.DESMAYORIZADO));
			}
		}

		periodo.setCerradoContable(0L);
		periodo.setFechaCierreContable(null);
		periodo.setUsuarioCierreContable(null);
		if (periodo.getEstado() != null && periodo.getEstado().longValue() == EstadoPeriodos.CERRADO) {
			// Estado legado 4 (nadie lo pone hoy): se devuelve a MAYORIZADO si tiene mayorización, si no ACTIVO.
			periodo.setEstado(Long.valueOf(periodo.getIdMayorizacion() != null ? EstadoPeriodos.MAYORIZADO : EstadoPeriodos.ACTIVO));
		}
		em.merge(periodo);
		registrarBitacora(HistorialCierrePeriodo.TIPO_CONTABLE, HistorialCierrePeriodo.ACCION_REAPERTURA, idEmpresa, anio,
				mes, usuario, ip, motivo, periodo.getCodigo(), null, fueraDeOrden);
		em.flush();
		return estadoCierreService.estadoPeriodo(idEmpresa, anio, mes);
	}

	// =====================================================================
	// 6.5 — Desmayorizar un período mayorizado sin cierre contable
	// =====================================================================

		/** C51: candado del cierre contable. */
	@EJB
	private com.saa.ejb.cnt.service.CandadoCierreContableService candadoCierreContableService;

	@EJB
	private com.saa.ejb.cnt.service.MayorizacionService mayorizacionService;

	@EJB
	private com.saa.ejb.cnt.service.AsientoService asientoService;

	@Override
	@TransactionAttribute(TransactionAttributeType.REQUIRED)
	public com.saa.ejb.cnt.service.dto.ResultadoDesmayorizacion desmayorizar(Long idEmpresa, Long anio, Long mes,
			String usuario, String ip, String motivo) throws Throwable {
		System.out.println("6.5 desmayorizar periodo contable " + mesTexto(anio, mes) + " empresa " + idEmpresa
				+ " usuario " + usuario);
		validaParametros(idEmpresa, anio, mes, usuario);
		if (motivo == null || motivo.trim().isEmpty()) {
			throw new IncomeException("El motivo de la desmayorización es obligatorio (queda en la bitácora CNT.HCPR).");
		}
		Periodo periodo = periodo(idEmpresa, anio, mes);
		if (CierrePeriodoListener.contableCerrado(periodo)) {
			throw new IncomeException("El período contable " + mesTexto(anio, mes) + " está CERRADO: reábralo primero"
					+ " (POST /prdo/reabrir); la desmayorización es para un período mayorizado sin cierre contable.");
		}
		if (periodo.getEstado() == null || periodo.getEstado().longValue() != EstadoPeriodos.MAYORIZADO) {
			throw new IncomeException("El período contable " + mesTexto(anio, mes) + " no está MAYORIZADO (estado "
					+ periodo.getEstado() + "): no hay nada que desmayorizar.");
		}

		Long idMayorizacion = periodo.getIdMayorizacion();
		boolean colgante = idMayorizacion == null || em.find(com.saa.model.cnt.Mayorizacion.class, idMayorizacion) == null;
		Long estadoAnterior = periodo.getEstado();
		if (!colgante) {
			// Vía de siempre: respaldo de saldos (MYRH/DTMH), asientos desvinculados, mayorización eliminada.
			mayorizacionService.desmayorizacion(idEmpresa, periodo.getCodigo(), periodo.getCodigo(),
					com.saa.rubros.ProcesosMayorizacion.DESMAYORIZACION);
			em.flush();
			em.refresh(periodo);
		} else {
			// PRDOMYRZ colgante (o nulo con el período MAYORIZADO): no hay qué respaldar. Se desvinculan los asientos
			// que apunten a esa mayorización inexistente y se deja el período DESMAYORIZADO.
			if (idMayorizacion != null) {
				asientoService.eliminaIdMayorizacion(idMayorizacion);
			}
			periodo.setIdMayorizacion(null);
			periodo.setEstado(Long.valueOf(EstadoPeriodos.DESMAYORIZADO));
			em.merge(periodo);
			em.flush();
		}
		registrarBitacora(HistorialCierrePeriodo.TIPO_CONTABLE, HistorialCierrePeriodo.ACCION_DESMAYORIZAR, idEmpresa,
				anio, mes, usuario, ip, motivo + (colgante ? " [referencia PRDOMYRZ colgante: " + idMayorizacion + "]" : ""),
				periodo.getCodigo(), null, false);

		com.saa.ejb.cnt.service.dto.ResultadoDesmayorizacion r = new com.saa.ejb.cnt.service.dto.ResultadoDesmayorizacion();
		r.setIdEmpresa(idEmpresa);
		r.setAnio(anio);
		r.setMes(mes);
		r.setEstadoAnterior(estadoAnterior);
		r.setEstadoNuevo(periodo.getEstado());
		r.setReferenciaColgante(colgante);
		r.setMensaje(colgante
				? "Período " + mesTexto(anio, mes) + " desmayorizado: la mayorización " + idMayorizacion
						+ " ya no existía; solo se limpió la referencia."
				: "Período " + mesTexto(anio, mes) + " desmayorizado.");
		return r;
	}

	// =====================================================================
	// Bitácora
	// =====================================================================

	@Override
	public void registrarBitacora(String tipo, String accion, Long idEmpresa, Long anio, Long mes, String usuario,
			String ip, String motivo, Long idPeriodo, Long idCorrida, boolean fueraDeOrden) throws Throwable {
		HistorialCierrePeriodo h = new HistorialCierrePeriodo();
		h.setTipo(tipo);
		h.setAccion(accion);
		h.setIdEmpresa(idEmpresa);
		h.setAnio(anio);
		h.setMes(mes);
		h.setFecha(LocalDateTime.now());
		// U-2: sin relleno; la bitácora lleva al usuario real (validado por quien llama, y acá otra vez).
		h.setUsuario(usuarioValidacionService.validar(usuario));
		h.setIp(ip);
		if (motivo != null && !motivo.trim().isEmpty()) {
			String m = motivo.trim();
			h.setMotivo(m.length() > 1000 ? m.substring(0, 1000) : m);
		}
		h.setIdPeriodo(idPeriodo);
		h.setIdCorrida(idCorrida);
		h.setFueraDeOrden(fueraDeOrden ? 1L : 0L);
		em.persist(h);
	}

	@Override
	public List<HistorialCierrePeriodo> listarBitacora(Long idEmpresa, String tipo) throws Throwable {
		if (idEmpresa == null) {
			throw new IncomeException("idEmpresa es obligatorio.");
		}
		boolean conTipo = tipo != null && !tipo.trim().isEmpty();
		jakarta.persistence.TypedQuery<HistorialCierrePeriodo> q = em.createQuery(
				"select h from HistorialCierrePeriodo h where h.idEmpresa = :e"
						+ (conTipo ? " and h.tipo = :t" : "") + " order by h.fecha desc, h.codigo desc",
				HistorialCierrePeriodo.class).setParameter("e", idEmpresa);
		if (conTipo) {
			q.setParameter("t", tipo.trim().toUpperCase());
		}
		return q.getResultList();
	}
}
