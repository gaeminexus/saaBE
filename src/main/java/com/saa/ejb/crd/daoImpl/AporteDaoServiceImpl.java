package com.saa.ejb.crd.daoImpl;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import com.saa.basico.util.IncomeException;
import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.crd.dao.AporteDaoService;
import com.saa.model.crd.Aporte;
import com.saa.rubros.CrdTipoMovimientoAporte;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;


@Stateless
public class AporteDaoServiceImpl extends EntityDaoImpl<Aporte> implements AporteDaoService {
	
	//Inicializa persistence context
	@PersistenceContext
	EntityManager em;

	/**
	 * Filtra todos los aportes por id de entidad
	 * 
	 * @param :idEntidad
	 * @return Lista de Aporte
	 */
	// ---------------------------------------------------------------
	// G43 — Imposiciones personales (tipos 9, 11 con valor > 0)
	// ---------------------------------------------------------------
	@Override
	public Long selectCountImposicionesPersonalesPorEntidad(Long codigoEntidad, java.time.LocalDate corte) throws Throwable {
		// Decisión del usuario (2026-08-27, mismo criterio que G44): cuenta MESES DE DEVENGO
		// (periodo efectivo), no filas. SQL nativo porque el periodo efectivo usa TRUNC, que
		// no es JPQL estándar. D-038: solo meses hasta el corte (antes contaba también los
		// aportes posteriores al mes reportado).
		Query query = em.createNativeQuery(
			" select count(distinct " + PERIODO_EFECTIVO_SQL + ") " +
			" from   CRD.APRT a " +
			" where  a.ENTDCDGO = :codigoEntidad " +
			"   and  a.TPAPCDGO in (9, 11) " +
			"   and  a.APRTVLRR > 0 " +
			"   and  " + PERIODO_EFECTIVO_SQL + " <= :corte " +
			"   and  " + VIGENTE_SQL);
		query.setParameter("codigoEntidad", codigoEntidad);
		query.setParameter("corte", java.sql.Date.valueOf(corte));
		Object result = query.getSingleResult();
		return result != null ? ((Number) result).longValue() : 0L;
	}

	// ---------------------------------------------------------------
	// G43 — Imposiciones patronales (tipos 13, 14 con valor > 0)
	// ---------------------------------------------------------------
	@Override
	public Long selectCountImposicionesPatronalesPorEntidad(Long codigoEntidad, java.time.LocalDate corte) throws Throwable {
		// Decisión del usuario (2026-08-27, mismo criterio que G44): cuenta MESES DE DEVENGO
		// (periodo efectivo), no filas. D-038: solo hasta el corte.
		Query query = em.createNativeQuery(
			" select count(distinct " + PERIODO_EFECTIVO_SQL + ") " +
			" from   CRD.APRT a " +
			" where  a.ENTDCDGO = :codigoEntidad " +
			"   and  a.TPAPCDGO in (13, 14) " +
			"   and  a.APRTVLRR > 0 " +
			"   and  " + PERIODO_EFECTIVO_SQL + " <= :corte " +
			"   and  " + VIGENTE_SQL);
		query.setParameter("codigoEntidad", codigoEntidad);
		query.setParameter("corte", java.sql.Date.valueOf(corte));
		Object result = query.getSingleResult();
		return result != null ? ((Number) result).longValue() : 0L;
	}

	@Override
	public Object[] selectLiquidacionMesPorEntidad(Long codigoEntidad, java.time.LocalDate desde,
			java.time.LocalDate hasta) throws Throwable {
		// D-038 (G43): la liquidación del cesante son sus movimientos negativos del mes (devolución de la
		// cuenta y, si hubo, cruce con préstamos, APRTTPMV = 4). Fecha de liquidación = la del último.
		Query query = em.createNativeQuery(
			" select max(a.APRTFCTR), sum(a.APRTVLRR), " +
			"        sum(case when a.APRTTPMV = 4 then a.APRTVLRR else 0 end) " +
			" from   CRD.APRT a " +
			" join   CRD.TPAP ta on ta.TPAPCDGO = a.TPAPCDGO " +
			" where  a.ENTDCDGO = :codigoEntidad " +
			"   and  ta.TPAPIDST = 1 " +
			"   and  a.APRTVLRR < 0 " +
			"   and  " + VIGENTE_SQL +
			"   and  a.APRTFCTR >= :desde and a.APRTFCTR < :hastaSig ");
		query.setParameter("codigoEntidad", codigoEntidad);
		query.setParameter("desde", java.sql.Date.valueOf(desde));
		query.setParameter("hastaSig", java.sql.Date.valueOf(hasta.plusDays(1)));
		return (Object[]) query.getSingleResult();
	}

	// ---------------------------------------------------------------
	// G43 — SUM de aportes con valor < 0, tipoAporte.estado = 1,
	//        dentro del mes de ejecucion para una entidad
	// ---------------------------------------------------------------
	@Override
	public Double selectSumaAportesNegativosMesPorEntidad(Long codigoEntidad,
			java.time.LocalDateTime fechaInicio,
			java.time.LocalDateTime fechaFin) throws Throwable {
		Query query = em.createQuery(
			" select sum(a.valor) " +
			" from   Aporte a " +
			" where  a.entidad.codigo = :codigoEntidad " +
			"   and  a.tipoAporte.estado = 1 " +
			"   and  a.valor < 0 " +
			"   and  " + VIGENTE_JPQL +
			"   and  a.fechaTransaccion >= :fechaInicio " +
			"   and  a.fechaTransaccion <= :fechaFin ");
		query.setParameter("codigoEntidad", codigoEntidad);
		query.setParameter("fechaInicio", fechaInicio);
		query.setParameter("fechaFin", fechaFin);
		Object result = query.getSingleResult();
		return result != null ? ((Number) result).doubleValue() : 0.0;
	}

	@Override
	public Double sumaAportesPositivosPorTipoYPeriodo(Long codigoEntidad, List<Long> tiposAporte,
			Long anio, Long mes) throws Throwable {
		System.out.println("AporteDaoServiceImpl.sumaAportesPositivosPorTipoYPeriodo - entidad: "
			+ codigoEntidad + ", tipos: " + tiposAporte + ", periodo: " + mes + "/" + anio);

		if (codigoEntidad == null || tiposAporte == null || tiposAporte.isEmpty()
				|| anio == null || mes == null) {
			// No se puede evaluar: null, no 0.0, para no interpretarlo como "no aportó".
			return null;
		}

		try {
			// Periodo efectivo (D3, 2026-08-27), no YEAR/MONTH(APRTFCTR): la fecha de caja
			// es siempre el mes de la CARGA, nunca el del devengo. Con solo filas positivas
			// en el WHERE, el periodo efectivo equivale a NVL(APRTPRDV, TRUNC(APRTFCTR,'MM')).
			Query query = em.createNativeQuery(
				" select coalesce(sum(a.APRTVLRR), 0) " +
				" from   CRD.APRT a " +
				" where  a.ENTDCDGO = :codigoEntidad " +
				"   and  a.TPAPCDGO in (:tiposAporte) " +
				"   and  a.APRTVLRR > 0 " +
				"   and  " + VIGENTE_SQL +
				"   and  " + PERIODO_EFECTIVO_SQL + " = :periodo "
			);
			query.setParameter("codigoEntidad", codigoEntidad);
			query.setParameter("tiposAporte", tiposAporte);
			query.setParameter("periodo",
				java.sql.Date.valueOf(java.time.LocalDate.of(anio.intValue(), mes.intValue(), 1)));

			Object resultado = query.getSingleResult();
			return resultado != null ? ((Number) resultado).doubleValue() : 0.0;

		} catch (Exception e) {
			System.err.println("Error al sumar aportes por tipo y periodo: " + e.getMessage());
			e.printStackTrace();
			return null;
		}
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> selectUltimaFechaAportePorEntidad(List<Long> codigosEntidad,
			List<Long> tiposAporte, java.time.LocalDateTime corte) throws Throwable {
		System.out.println("AporteDaoServiceImpl.selectUltimaFechaAportePorEntidad - entidades: "
			+ (codigosEntidad != null ? codigosEntidad.size() : 0) + ", corte: " + corte);

		if (codigosEntidad == null || codigosEntidad.isEmpty()
				|| tiposAporte == null || tiposAporte.isEmpty() || corte == null) {
			return new java.util.ArrayList<>();
		}

		Query query = em.createQuery(
			" select a.entidad.codigo, max(a.fechaTransaccion) " +
			" from   Aporte a " +
			" where  a.entidad.codigo in :codigosEntidad " +
			"   and  a.tipoAporte.codigo in :tiposAporte " +
			"   and  a.valor > 0 " +
			"   and  " + VIGENTE_JPQL +
			"   and  a.fechaTransaccion < :corte " +
			" group by a.entidad.codigo "
		);
		query.setParameter("codigosEntidad", codigosEntidad);
		query.setParameter("tiposAporte", tiposAporte);
		query.setParameter("corte", corte);

		List<Object[]> resultados = query.getResultList();
		System.out.println("  -> Entidades con al menos un aporte: " + resultados.size());
		return resultados;
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<Aporte> selectByEntidad(Long idEntidad) throws Throwable {
		System.out.println("metodo selectByEntidad de AporteDaoServiceImpl");
		Query query = em.createQuery(" select   b " +
				 					 " from     Aporte b " +
				 					 " where    b.entidad.codigo = :idEntidad ");
		query.setParameter("idEntidad", idEntidad);
		return  query.getResultList();
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<Aporte> selectByEntidadTipoYFechaTransaccion(Long idEntidad, Long idTipoAporte,
			LocalDateTime fechaTransaccion) throws Throwable {
		System.out.println("metodo selectByEntidadTipoYFechaTransaccion de AporteDaoServiceImpl"
				+ " - entidad: " + idEntidad + " - tipoAporte: " + idTipoAporte
				+ " - fechaTransaccion: " + fechaTransaccion);
		Query query = em.createQuery(
				" select a from Aporte a " +
				" where  a.entidad.codigo    = :idEntidad " +
				" and    a.tipoAporte.codigo = :idTipoAporte " +
				" and    a.fechaTransaccion  = :fechaTransaccion " +
				" and    a.tipoMovimiento    = :tipoMovimiento ");
		query.setParameter("idEntidad", idEntidad);
		query.setParameter("idTipoAporte", idTipoAporte);
		query.setParameter("fechaTransaccion", fechaTransaccion);
		query.setParameter("tipoMovimiento", (long) CrdTipoMovimientoAporte.DEVOLUCION);
		return query.getResultList();
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<Aporte> selectByDevolucion(Long idDevolucion) throws Throwable {
		System.out.println("metodo selectByDevolucion de AporteDaoServiceImpl - devolucion: " + idDevolucion);
		Query query = em.createQuery(
				" select a from Aporte a " +
				" where  a.devolucion.codigo = :idDevolucion ");
		query.setParameter("idDevolucion", idDevolucion);
		return query.getResultList();
	}

	/**
	 * OPTIMIZADO: Busca un aporte específico con todos los filtros en la consulta SQL
	 * Evita traer todos los aportes de la entidad y filtrar en memoria
	 */
	@Override
	public Aporte selectByEntidadTipoYCarga(Long idEntidad, Long idTipoAporte, Long idAsoprep, List<Long> estados) throws Throwable {
		Query query = em.createQuery(
			" select   b " +
			" from     Aporte b " +
			" where    b.entidad.codigo = :idEntidad " +
			"   and    b.tipoAporte.codigo = :idTipoAporte " +
			"   and    b.idAsoprep = :idAsoprep " +
			"   and    b.estado in :estados ");
		
		query.setParameter("idEntidad", idEntidad);
		query.setParameter("idTipoAporte", idTipoAporte);
		query.setParameter("idAsoprep", idAsoprep);
		query.setParameter("estados", estados);
		query.setMaxResults(1);
		
		@SuppressWarnings("unchecked")
		List<Aporte> resultados = query.getResultList();
		
		return resultados.isEmpty() ? null : resultados.get(0);
	}

	/**
	 * OPTIMIZADO: Busca aporte adelantado con saldo pendiente
	 * Excluye la carga actual para encontrar aportes del mes anterior
	 */
	@Override
	public Aporte selectAporteAdelantado(Long idEntidad, Long idTipoAporte, Long idAsoprep, List<Long> estados) throws Throwable {
		Query query = em.createQuery(
			" select   b " +
			" from     Aporte b " +
			" where    b.entidad.codigo = :idEntidad " +
			"   and    b.tipoAporte.codigo = :idTipoAporte " +
			"   and    b.idAsoprep <> :idAsoprep " +  // ✅ Excluir carga actual
			"   and    b.estado in :estados " +
			"   and    b.saldo > 0.01 " +  // ✅ Solo con saldo pendiente
			" order by b.codigo desc ");  // ✅ El más reciente primero
		
		query.setParameter("idEntidad", idEntidad);
		query.setParameter("idTipoAporte", idTipoAporte);
		query.setParameter("idAsoprep", idAsoprep);
		query.setParameter("estados", estados);
		query.setMaxResults(1);
		
		@SuppressWarnings("unchecked")
		List<Aporte> resultados = query.getResultList();
		
		return resultados.isEmpty() ? null : resultados.get(0);
	}

	/**
	 * SUPER OPTIMIZADO: Busca el aporte más antiguo (MIN codigo) con estado PARCIAL
	 * Usuario SAA_AH = Aportes creados automáticamente por el sistema
	 *
	 * @deprecated Ver {@link com.saa.ejb.crd.dao.AporteDaoService#selectMinAporteParcialSistema}.
	 */
	@Override
	@Deprecated
	public Aporte selectMinAporteParcialSistema(Long idEntidad, Long idTipoAporte) throws Throwable {
		Query query = em.createQuery(
			" select   b " +
			" from     Aporte b " +
			" where    b.entidad.codigo = :idEntidad " +
			"   and    b.tipoAporte.codigo = :idTipoAporte " +
			"   and    b.usuarioRegistro = 'SAA_AH' " +  // ✅ Creados por el sistema
			"   and    b.estado = :estadoParcial " +  // ✅ Estado PARCIAL (6)
			"   and    b.saldo > 0.01 " +  // ✅ Solo con saldo pendiente
			" order by b.codigo asc ");  // ✅ MIN codigo primero (más antiguo)
		
		query.setParameter("idEntidad", idEntidad);
		query.setParameter("idTipoAporte", idTipoAporte);
		query.setParameter("estadoParcial", (long) com.saa.rubros.EstadoCuotaPrestamo.PARCIAL);
		query.setMaxResults(1);
		
		@SuppressWarnings("unchecked")
		List<Aporte> resultados = query.getResultList();
		
		return resultados.isEmpty() ? null : resultados.get(0);
	}

	/**
	 * Busca el aporte más antiguo (MIN codigo) con saldo pendiente, SIN restricción de usuario
	 * ✅ CORREGIDO: Busca CUALQUIER aporte con saldo > 0 (PENDIENTE o PARCIAL)
	 * Esto asegura que los pagos se apliquen primero a deudas anteriores
	 *
	 * @deprecated Ver {@link com.saa.ejb.crd.dao.AporteDaoService#selectMinAporteConSaldo}.
	 */
	@Override
	@Deprecated
	public Aporte selectMinAporteConSaldo(Long idEntidad, Long idTipoAporte) throws Throwable {
		Query query = em.createQuery(
			" select   b " +
			" from     Aporte b " +
			" where    b.entidad.codigo = :idEntidad " +
			"   and    b.tipoAporte.codigo = :idTipoAporte " +
			"   and    b.saldo > 0.01 " +  // ✅ Solo con saldo pendiente
			"   and    b.estado = :estadoParcial " +  // ✅ PENDIENTE o PARCIAL
			" order by b.codigo asc ");  // ✅ MIN codigo primero (más antiguo - FIFO)
		
		query.setParameter("idEntidad", idEntidad);
		query.setParameter("idTipoAporte", idTipoAporte);
		query.setParameter("estadoParcial", (long) com.saa.rubros.EstadoCuotaPrestamo.PARCIAL);
		query.setMaxResults(1);
		
		@SuppressWarnings("unchecked")
		List<Aporte> resultados = query.getResultList();
		
		return resultados.isEmpty() ? null : resultados.get(0);
	}

	/**
	 * Expresión SQL del "periodo efectivo" de un aporte (D3). Ver
	 * {@link PeriodoEfectivoAporteSql} — fuente ÚNICA, no redefinir aquí ni en otra clase.
	 */
	private static final String PERIODO_EFECTIVO_SQL = PeriodoEfectivoAporteSql.PERIODO_EFECTIVO_SQL;

	/**
	 * Aporte vigente (C15, 2026-10-28): excluye el aporte anulado por un reproceso
	 * ({@code APRTIDST = 0}) y su contra-movimiento. Ver {@link AporteVigenteSql} — fuente ÚNICA.
	 * Obligatoria en toda lectura que filtre por signo/tipo de movimiento o cuente meses; en las
	 * sumas netas de reportes (G42, G44, CJBM, CPRM) no cambia el número y se aplica igual para
	 * que la regla sea una sola.
	 */
	private static final String VIGENTE_SQL = AporteVigenteSql.VIGENTE_SQL;

	/** {@link #VIGENTE_SQL} en JPQL. */
	private static final String VIGENTE_JPQL = AporteVigenteSql.VIGENTE_JPQL;

	@Override
	public Double sumValorPorEntidadTipoYDevengo(Long idEntidad, Long idTipoAporte,
			java.time.LocalDate periodo) throws Throwable {
		Query query = em.createNativeQuery(
			" select   sum(a.APRTVLRR) " +
			" from     CRD.APRT a " +
			" where    a.ENTDCDGO = :idEntidad " +
			"   and    a.TPAPCDGO = :idTipoAporte " +
			"   and  " + PERIODO_EFECTIVO_SQL + " = :periodo ");
		query.setParameter("idEntidad", idEntidad);
		query.setParameter("idTipoAporte", idTipoAporte);
		query.setParameter("periodo", java.sql.Date.valueOf(periodo));
		Object resultado = query.getSingleResult();
		return resultado != null ? ((Number) resultado).doubleValue() : 0.0;
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> sumValorPorEntidadTipoYRangoDevengo(Long idEntidad, java.time.LocalDate desde,
			java.time.LocalDate hasta) throws Throwable {
		Query query = em.createNativeQuery(
			" select   " + PERIODO_EFECTIVO_SQL + " as PERIODO_EFECTIVO, " +
			"          a.TPAPCDGO, sum(a.APRTVLRR) " +
			" from     CRD.APRT a " +
			" where    a.ENTDCDGO = :idEntidad " +
			" group by " + PERIODO_EFECTIVO_SQL + ", a.TPAPCDGO " +
			" having   " + PERIODO_EFECTIVO_SQL + " between :desde and :hasta ");
		query.setParameter("idEntidad", idEntidad);
		query.setParameter("desde", java.sql.Date.valueOf(desde));
		query.setParameter("hasta", java.sql.Date.valueOf(hasta));

		List<Object[]> crudas = query.getResultList();
		List<Object[]> resultado = new java.util.ArrayList<>();
		for (Object[] fila : crudas) {
			resultado.add(new Object[]{
				aFecha(fila[0]),
				fila[1] != null ? ((Number) fila[1]).longValue() : null,
				fila[2] != null ? ((Number) fila[2]).doubleValue() : 0.0
			});
		}
		return resultado;
	}

	/**
	 * Convierte a {@code LocalDate} lo que devuelva el driver para una columna DATE, igual
	 * que {@code CierreCarteraDaoServiceImpl.aFecha}: según la versión, Oracle/Hibernate
	 * puede devolver {@code java.sql.Timestamp} o {@code java.sql.Date}.
	 */
	private java.time.LocalDate aFecha(Object valor) {
		if (valor == null) {
			return null;
		}
		if (valor instanceof java.sql.Timestamp) {
			return ((java.sql.Timestamp) valor).toLocalDateTime().toLocalDate();
		}
		if (valor instanceof java.sql.Date) {
			return ((java.sql.Date) valor).toLocalDate();
		}
		if (valor instanceof java.util.Date) {
			return new java.sql.Timestamp(((java.util.Date) valor).getTime())
				.toLocalDateTime().toLocalDate();
		}
		return java.time.LocalDate.parse(valor.toString().substring(0, 10));
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> selectMovimientosPorEntidadYRangoDevengo(Long idEntidad, java.time.LocalDate desde,
			java.time.LocalDate hasta) throws Throwable {
		Query query = em.createNativeQuery(
			" select   " + PERIODO_EFECTIVO_SQL + " as PERIODO_EFECTIVO, " +
			"          a.TPAPCDGO, a.APRTCDGO, a.APRTFCTR, a.APRTVLRR, a.APRTTPMV, a.APRTGLSA " +
			" from     CRD.APRT a " +
			" where    a.ENTDCDGO = :idEntidad " +
			"   and    ( " + PERIODO_EFECTIVO_SQL + " between :desde and :hasta " +
			"            or " + PERIODO_EFECTIVO_SQL + " is null ) " +
			" order by " + PERIODO_EFECTIVO_SQL + " nulls last, a.TPAPCDGO, a.APRTFCTR, a.APRTCDGO ");
		query.setParameter("idEntidad", idEntidad);
		query.setParameter("desde", java.sql.Date.valueOf(desde));
		query.setParameter("hasta", java.sql.Date.valueOf(hasta));

		List<Object[]> crudas = query.getResultList();
		List<Object[]> resultado = new java.util.ArrayList<>();
		for (Object[] fila : crudas) {
			resultado.add(new Object[]{
				aFecha(fila[0]),
				fila[1] != null ? ((Number) fila[1]).longValue() : null,
				fila[2] != null ? ((Number) fila[2]).longValue() : null,
				aFechaHora(fila[3]),
				fila[4] != null ? ((Number) fila[4]).doubleValue() : 0.0,
				fila[5] != null ? ((Number) fila[5]).longValue() : null,
				fila[6] != null ? fila[6].toString() : null
			});
		}
		return resultado;
	}

	/** Convierte a {@code LocalDateTime} lo que devuelva el driver para una columna TIMESTAMP. */
	private java.time.LocalDateTime aFechaHora(Object valor) {
		if (valor == null) {
			return null;
		}
		if (valor instanceof java.sql.Timestamp) {
			return ((java.sql.Timestamp) valor).toLocalDateTime();
		}
		if (valor instanceof java.util.Date) {
			return new java.sql.Timestamp(((java.util.Date) valor).getTime()).toLocalDateTime();
		}
		return java.time.LocalDateTime.parse(valor.toString());
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> selectPeriodosAnticipadosConSaldo(Long idEntidad, Long idTipoAporte,
			java.time.LocalDate mesActual) throws Throwable {
		Query query = em.createQuery(
			" select   a.periodoDevengo, sum(a.valor) " +
			" from     Aporte a " +
			" where    a.entidad.codigo = :idEntidad " +
			"   and    a.tipoAporte.codigo = :idTipoAporte " +
			"   and    a.periodoDevengo > :mesActual " +
			" group by a.periodoDevengo " +
			" having   sum(a.valor) > 0.01 " +
			" order by a.periodoDevengo desc ");
		query.setParameter("idEntidad", idEntidad);
		query.setParameter("idTipoAporte", idTipoAporte);
		query.setParameter("mesActual", mesActual);
		return query.getResultList();
	}

	/**
	 * Obtiene KPIs globales de aportes para el dashboard
	 * Utiliza consulta SQL nativa optimizada con CTE
	 */
	@Override
	public com.saa.model.crd.dto.AporteKpiDTO selectKpisGlobales(
			java.time.LocalDateTime fechaDesde, 
			java.time.LocalDateTime fechaHasta, 
			Long estadoAporte) throws Throwable {
		
		String sql = 
			"WITH base AS ( " +
			"  SELECT " +
			"      a.TPAPCDGO AS tipo_aporte_id, " +
			"      a.APRTVLRR AS valor " +
			"  FROM CRD.APRT a " +
			"  WHERE (:fechaDesde IS NULL OR a.APRTFCTR >= :fechaDesde) " +
			"    AND (:fechaHasta IS NULL OR a.APRTFCTR <= :fechaHasta) " +
			"    AND (:estadoAporte IS NULL OR a.APRTIDST = :estadoAporte) " +
			") " +
			"SELECT " +
			"  COUNT(*) AS movimientos, " +
			"  COUNT(DISTINCT tipo_aporte_id) AS tipos_aporte, " +
			"  SUM(CASE WHEN valor > 0 THEN valor ELSE 0 END) AS monto_mas, " +
			"  SUM(CASE WHEN valor < 0 THEN ABS(valor) ELSE 0 END) AS monto_menos, " +
			"  SUM(valor) AS saldo_neto " +
			"FROM base";
		
		Query query = em.createNativeQuery(sql);
		query.setParameter("fechaDesde", fechaDesde);
		query.setParameter("fechaHasta", fechaHasta);
		query.setParameter("estadoAporte", estadoAporte);
		
		Object[] result = (Object[]) query.getSingleResult();
		
		// Manejo de valores null y conversión segura
		Long movimientos = result[0] != null ? ((Number) result[0]).longValue() : 0L;
		Long tiposAporte = result[1] != null ? ((Number) result[1]).longValue() : 0L;
		Double montoMas = result[2] != null ? ((Number) result[2]).doubleValue() : 0.0;
		Double montoMenos = result[3] != null ? ((Number) result[3]).doubleValue() : 0.0;
		Double saldoNeto = result[4] != null ? ((Number) result[4]).doubleValue() : 0.0;
		
		return new com.saa.model.crd.dto.AporteKpiDTO(
			movimientos, 
			tiposAporte, 
			montoMas, 
			montoMenos, 
			saldoNeto
		);
	}

	/**
	 * Obtiene resumen de aportes agrupados por tipo (para gráfico de dona/tarjetas)
	 */
	@Override
	public java.util.List<com.saa.model.crd.dto.AporteResumenTipoDTO> selectResumenPorTipo(
			java.time.LocalDateTime fechaDesde, 
			java.time.LocalDateTime fechaHasta, 
			Long estadoAporte) throws Throwable {
		
		String sql = 
			"WITH base AS ( " +
			"  SELECT " +
			"      a.TPAPCDGO AS tipo_aporte_id, " +
			"      a.APRTVLRR AS valor " +
			"  FROM CRD.APRT a " +
			"  WHERE (:fechaDesde IS NULL OR a.APRTFCTR >= :fechaDesde) " +
			"    AND (:fechaHasta IS NULL OR a.APRTFCTR <= :fechaHasta) " +
			"    AND (:estadoAporte IS NULL OR a.APRTIDST = :estadoAporte) " +
			"), " +
			"agg AS ( " +
			"  SELECT " +
			"    b.tipo_aporte_id, " +
			"    COUNT(*) AS movimientos, " +
			"    SUM(CASE WHEN b.valor > 0 THEN b.valor ELSE 0 END) AS monto_mas, " +
			"    SUM(CASE WHEN b.valor < 0 THEN ABS(b.valor) ELSE 0 END) AS monto_menos, " +
			"    SUM(b.valor) AS saldo_neto, " +
			"    ABS(SUM(b.valor)) AS magnitud_neta " +
			"  FROM base b " +
			"  GROUP BY b.tipo_aporte_id " +
			") " +
			"SELECT " +
			"  a.tipo_aporte_id, " +
			"  t.TPAPNMBR AS tipo_aporte_nombre, " +
			"  a.movimientos, " +
			"  a.monto_mas, " +
			"  a.monto_menos, " +
			"  a.saldo_neto, " +
			"  a.magnitud_neta, " +
			"  CASE " +
			"    WHEN SUM(a.magnitud_neta) OVER () = 0 THEN 0 " +
			"    ELSE ROUND(a.magnitud_neta * 100.0 / SUM(a.magnitud_neta) OVER (), 2) " +
			"  END AS porcentaje_dona " +
			"FROM agg a " +
			"JOIN CRD.TPAP t ON t.TPAPCDGO = a.tipo_aporte_id " +
			"ORDER BY a.magnitud_neta DESC";
		
		Query query = em.createNativeQuery(sql);
		query.setParameter("fechaDesde", fechaDesde);
		query.setParameter("fechaHasta", fechaHasta);
		query.setParameter("estadoAporte", estadoAporte);
		
		@SuppressWarnings("unchecked")
		java.util.List<Object[]> results = query.getResultList();
		
		java.util.List<com.saa.model.crd.dto.AporteResumenTipoDTO> dtos = new java.util.ArrayList<>();
		for (Object[] row : results) {
			Long tipoAporteId = row[0] != null ? ((Number) row[0]).longValue() : null;
			String tipoAporteNombre = (String) row[1];
			Long movimientos = row[2] != null ? ((Number) row[2]).longValue() : 0L;
			Double montoMas = row[3] != null ? ((Number) row[3]).doubleValue() : 0.0;
			Double montoMenos = row[4] != null ? ((Number) row[4]).doubleValue() : 0.0;
			Double saldoNeto = row[5] != null ? ((Number) row[5]).doubleValue() : 0.0;
			Double magnitudNeta = row[6] != null ? ((Number) row[6]).doubleValue() : 0.0;
			Double porcentajeDona = row[7] != null ? ((Number) row[7]).doubleValue() : 0.0;
			
			dtos.add(new com.saa.model.crd.dto.AporteResumenTipoDTO(
				tipoAporteId, tipoAporteNombre, movimientos, montoMas, 
				montoMenos, saldoNeto, magnitudNeta, porcentajeDona
			));
		}
		
		return dtos;
	}

	/**
	 * Obtiene top N entidades con mayor impacto por tipo de aporte
	 */
	@Override
	public java.util.List<com.saa.model.crd.dto.AporteTopEntidadDTO> selectTopEntidades(
			java.time.LocalDateTime fechaDesde, 
			java.time.LocalDateTime fechaHasta, 
			Long estadoAporte,
			Long tipoAporteId,
			Integer topN) throws Throwable {
		
		String sql = 
			"WITH base AS ( " +
			"  SELECT " +
			"    a.ENTDCDGO AS entidad_id, " +
			"    a.TPAPCDGO AS tipo_aporte_id, " +
			"    a.APRTVLRR AS valor " +
			"  FROM CRD.APRT a " +
			"  WHERE (:fechaDesde IS NULL OR a.APRTFCTR >= :fechaDesde) " +
			"    AND (:fechaHasta IS NULL OR a.APRTFCTR <= :fechaHasta) " +
			"    AND (:estadoAporte IS NULL OR a.APRTIDST = :estadoAporte) " +
			"    AND (:tipoAporteId IS NULL OR a.TPAPCDGO = :tipoAporteId) " +
			"), " +
			"agg AS ( " +
			"  SELECT " +
			"    b.entidad_id, " +
			"    b.tipo_aporte_id, " +
			"    COUNT(*) AS movimientos, " +
			"    SUM(CASE WHEN b.valor > 0 THEN b.valor ELSE 0 END) AS monto_mas, " +
			"    SUM(CASE WHEN b.valor < 0 THEN ABS(b.valor) ELSE 0 END) AS monto_menos, " +
			"    SUM(b.valor) AS saldo_neto, " +
			"    ABS(SUM(b.valor)) AS magnitud_neta " +
			"  FROM base b " +
			"  GROUP BY b.entidad_id, b.tipo_aporte_id " +
			"), " +
			"ranked AS ( " +
			"  SELECT " +
			"    a.*, " +
			"    ROW_NUMBER() OVER ( " +
			"      PARTITION BY a.tipo_aporte_id " +
			"      ORDER BY a.magnitud_neta DESC, a.entidad_id " +
			"    ) AS rn " +
			"  FROM agg a " +
			") " +
			"SELECT " +
			"  r.tipo_aporte_id, " +
			"  r.entidad_id, " +
			"  COALESCE(e.ENTDRZNS, e.ENTDNMCM) AS entidad_nombre, " +
			"  r.movimientos, " +
			"  r.monto_mas, " +
			"  r.monto_menos, " +
			"  r.saldo_neto " +
			"FROM ranked r " +
			"JOIN CRD.ENTD e ON e.ENTDCDGO = r.entidad_id " +
			"WHERE r.rn <= :topN " +
			"ORDER BY r.tipo_aporte_id, r.rn";
		
		Query query = em.createNativeQuery(sql);
		query.setParameter("fechaDesde", fechaDesde);
		query.setParameter("fechaHasta", fechaHasta);
		query.setParameter("estadoAporte", estadoAporte);
		query.setParameter("tipoAporteId", tipoAporteId);
		query.setParameter("topN", topN);
		
		@SuppressWarnings("unchecked")
		java.util.List<Object[]> results = query.getResultList();
		
		java.util.List<com.saa.model.crd.dto.AporteTopEntidadDTO> dtos = new java.util.ArrayList<>();
		for (Object[] row : results) {
			Long tipoAporte = row[0] != null ? ((Number) row[0]).longValue() : null;
			Long entidadId = row[1] != null ? ((Number) row[1]).longValue() : null;
			String entidadNombre = (String) row[2];
			Long movimientos = row[3] != null ? ((Number) row[3]).longValue() : 0L;
			Double montoMas = row[4] != null ? ((Number) row[4]).doubleValue() : 0.0;
			Double montoMenos = row[5] != null ? ((Number) row[5]).doubleValue() : 0.0;
			Double saldoNeto = row[6] != null ? ((Number) row[6]).doubleValue() : 0.0;
			
			dtos.add(new com.saa.model.crd.dto.AporteTopEntidadDTO(
				tipoAporte, entidadId, entidadNombre, movimientos, 
				montoMas, montoMenos, saldoNeto
			));
		}
		
		return dtos;
	}

	/**
	 * Obtiene top N movimientos individuales más grandes por tipo
	 */
	@Override
	public java.util.List<com.saa.model.crd.dto.AporteTopMovimientoDTO> selectTopMovimientos(
			java.time.LocalDateTime fechaDesde, 
			java.time.LocalDateTime fechaHasta, 
			Long estadoAporte,
			Long tipoAporteId,
			Integer topN) throws Throwable {
		
		String sql = 
			"WITH base AS ( " +
			"  SELECT " +
			"    a.APRTCDGO AS aporte_id, " +
			"    a.TPAPCDGO AS tipo_aporte_id, " +
			"    t.TPAPNMBR AS tipo_aporte_nombre, " +
			"    a.ENTDCDGO AS entidad_id, " +
			"    COALESCE(e.ENTDRZNS, e.ENTDNMCM) AS entidad_nombre, " +
			"    a.APRTFCTR AS fecha_transaccion, " +
			"    a.APRTVLRR AS valor, " +
			"    ABS(a.APRTVLRR) AS magnitud " +
			"  FROM CRD.APRT a " +
			"  JOIN CRD.TPAP t ON t.TPAPCDGO = a.TPAPCDGO " +
			"  LEFT JOIN CRD.ENTD e ON e.ENTDCDGO = a.ENTDCDGO " +
			"  WHERE (:fechaDesde IS NULL OR a.APRTFCTR >= :fechaDesde) " +
			"    AND (:fechaHasta IS NULL OR a.APRTFCTR <= :fechaHasta) " +
			"    AND (:estadoAporte IS NULL OR a.APRTIDST = :estadoAporte) " +
			"    AND (:tipoAporteId IS NULL OR a.TPAPCDGO = :tipoAporteId) " +
			"), " +
			"ranked AS ( " +
			"  SELECT " +
			"    b.*, " +
			"    ROW_NUMBER() OVER ( " +
			"      PARTITION BY b.tipo_aporte_id " +
			"      ORDER BY b.magnitud DESC, b.aporte_id DESC " +
			"    ) AS rn " +
			"  FROM base b " +
			") " +
			"SELECT " +
			"  aporte_id, " +
			"  tipo_aporte_id, " +
			"  tipo_aporte_nombre, " +
			"  entidad_id, " +
			"  entidad_nombre, " +
			"  fecha_transaccion, " +
			"  valor, " +
			"  magnitud " +
			"FROM ranked " +
			"WHERE rn <= :topN " +
			"ORDER BY tipo_aporte_id, rn";
		
		Query query = em.createNativeQuery(sql);
		query.setParameter("fechaDesde", fechaDesde);
		query.setParameter("fechaHasta", fechaHasta);
		query.setParameter("estadoAporte", estadoAporte);
		query.setParameter("tipoAporteId", tipoAporteId);
		query.setParameter("topN", topN);
		
		@SuppressWarnings("unchecked")
		java.util.List<Object[]> results = query.getResultList();
		
		java.util.List<com.saa.model.crd.dto.AporteTopMovimientoDTO> dtos = new java.util.ArrayList<>();
		for (Object[] row : results) {
			Long aporteId = row[0] != null ? ((Number) row[0]).longValue() : null;
			Long tipoAporte = row[1] != null ? ((Number) row[1]).longValue() : null;
			String tipoAporteNombre = (String) row[2];
			Long entidadId = row[3] != null ? ((Number) row[3]).longValue() : null;
			String entidadNombre = (String) row[4];
			java.time.LocalDateTime fechaTrans = row[5] != null ? 
				((java.sql.Timestamp) row[5]).toLocalDateTime() : null;
			Double valor = row[6] != null ? ((Number) row[6]).doubleValue() : 0.0;
			Double magnitud = row[7] != null ? ((Number) row[7]).doubleValue() : 0.0;
			
			dtos.add(new com.saa.model.crd.dto.AporteTopMovimientoDTO(
				aporteId, tipoAporte, tipoAporteNombre, entidadId, 
				entidadNombre, fechaTrans, valor, magnitud
			));
		}
		
		return dtos;
	}

	// ============================================================
	// G42 — Métodos de sumatoria agrupada por entidad
	// ============================================================

	/**
	 * G42 Grupo 1 — Rendimiento: SUM(valor) de aportes cuyo tipoAporte tiene
	 * estado=1 y codigoSBS='RE', agrupado por entidad.
	 * Retorna Object[]{Long codigoEntidad, Double suma}
	 */
	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> selectSumaRendimientoPorEntidad(java.time.LocalDateTime fechaCorte) throws Throwable {
		System.out.println("AporteDaoServiceImpl.selectSumaRendimientoPorEntidad fechaCorte: " + fechaCorte);
		Query query = em.createQuery(
			" select   a.entidad.codigo, sum(a.valor) " +
			" from     Aporte a " +
			" where    a.tipoAporte.estado = 1 " +
			"   and    a.tipoAporte.codigoSBS = 'RE' " +
			"   and    " + VIGENTE_JPQL +
			"   and    a.fechaTransaccion <= :fechaCorte " +
			"   and    exists (select 1 from Entidad e where e.codigo = a.entidad.codigo and e.numeroIdentificacion <> '0') " +
			" group by a.entidad.codigo "
		);
		query.setParameter("fechaCorte", fechaCorte);
		return query.getResultList();
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> selectSumaPatronalPorEntidad(java.time.LocalDateTime fechaCorte) throws Throwable {
		System.out.println("AporteDaoServiceImpl.selectSumaPatronalPorEntidad fechaCorte: " + fechaCorte);
		List<Long> codigosPatronal = Arrays.asList(3L, 13L, 14L);
		Query query = em.createQuery(
			" select   a.entidad.codigo, sum(a.valor) " +
			" from     Aporte a " +
			" where    a.tipoAporte.estado = 1 " +
			"   and    a.tipoAporte.codigo in :codigos " +
			"   and    " + VIGENTE_JPQL +
			"   and    a.fechaTransaccion <= :fechaCorte " +
			"   and    exists (select 1 from Entidad e where e.codigo = a.entidad.codigo and e.numeroIdentificacion <> '0') " +
			" group by a.entidad.codigo "
		);
		query.setParameter("codigos", codigosPatronal);
		query.setParameter("fechaCorte", fechaCorte);
		return query.getResultList();
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> selectSumaPersonalPorEntidad(java.time.LocalDateTime fechaCorte) throws Throwable {
		System.out.println("AporteDaoServiceImpl.selectSumaPersonalPorEntidad fechaCorte: " + fechaCorte);
		List<Long> codigosPatronal = Arrays.asList(3L, 13L, 14L);
		Query query = em.createQuery(
			" select   a.entidad.codigo, sum(a.valor) " +
			" from     Aporte a " +
			" where    a.tipoAporte.estado = 1 " +
			"   and    (a.tipoAporte.codigoSBS <> 'RE' or a.tipoAporte.codigoSBS is null) " +
			// C26 (2026-11-11): los tipos sin código SBS ('0', p. ej. 27 VALOR DE SEGURO POR ENTREGAR A BENEFICIARIOS)
			// no son cuenta individual: su pasivo está fuera de la cuenta 21 (2.3.90.90.11) y la G42 debe cuadrar con 21.
			"   and    (a.tipoAporte.codigoSBS <> '0' or a.tipoAporte.codigoSBS is null) " +
			"   and    a.tipoAporte.codigo not in :codigos " +
			"   and    " + VIGENTE_JPQL +
			"   and    a.fechaTransaccion <= :fechaCorte " +
			"   and    exists (select 1 from Entidad e where e.codigo = a.entidad.codigo and e.numeroIdentificacion <> '0') " +
			" group by a.entidad.codigo "
		);
		query.setParameter("codigos", codigosPatronal);
		query.setParameter("fechaCorte", fechaCorte);
		return query.getResultList();
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> selectCountImposicionesJubilacionPorEntidad(java.time.LocalDateTime fechaCorte) throws Throwable {
		System.out.println("AporteDaoServiceImpl.selectCountImposicionesJubilacionPorEntidad fechaCorte: " + fechaCorte);
		// Decisión del usuario (2026-08-27): cuenta MESES DE DEVENGO (periodo efectivo), no
		// filas. SQL nativo porque el periodo efectivo usa TRUNC, que no es JPQL estándar.
		Query query = em.createNativeQuery(
			" select   a.ENTDCDGO, count(distinct " + PERIODO_EFECTIVO_SQL + ") " +
			" from     CRD.APRT a " +
			" join     CRD.TPAP ta on ta.TPAPCDGO = a.TPAPCDGO " +
			" where    ta.TPAPIDST = 1 " +
			"   and    a.APRTVLRR > 0 " +
			"   and    " + VIGENTE_SQL +
			"   and    a.APRTFCTR <= :fechaCorte " +
			" group by a.ENTDCDGO "
		);
		query.setParameter("fechaCorte", java.sql.Timestamp.valueOf(fechaCorte));
		return query.getResultList();
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> selectSumaSaldoCuentaJubilacionPorEntidad(java.time.LocalDateTime fechaCorte) throws Throwable {
		System.out.println("AporteDaoServiceImpl.selectSumaSaldoCuentaJubilacionPorEntidad fechaCorte: " + fechaCorte);
		Query query = em.createQuery(
			" select   a.entidad.codigo, sum(a.valor) " +
			" from     Aporte a " +
			" where    a.tipoAporte.codigo = :codigo " +
			"   and    " + VIGENTE_JPQL +
			"   and    a.fechaTransaccion <= :fechaCorte " +
			" group by a.entidad.codigo "
		);
		query.setParameter("codigo", 23L);
		query.setParameter("fechaCorte", fechaCorte);
		return query.getResultList();
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> selectSumaAportesTipo23EnRango(java.time.LocalDateTime fechaInicio, java.time.LocalDateTime fechaFin) throws Throwable {
		System.out.println("AporteDaoServiceImpl.selectSumaAportesTipo23EnRango desde: " + fechaInicio + " hasta: " + fechaFin);
		Query query = em.createQuery(
			" select   a.entidad.codigo, sum(a.valor) " +
			" from     Aporte a " +
			" where    a.tipoAporte.codigo = :codigo " +
			"   and    " + VIGENTE_JPQL +
			"   and    a.fechaTransaccion >= :fechaInicio " +
			"   and    a.fechaTransaccion <= :fechaFin " +
			" group by a.entidad.codigo "
		);
		query.setParameter("codigo", 23L);
		query.setParameter("fechaInicio", fechaInicio);
		query.setParameter("fechaFin", fechaFin);
		return query.getResultList();
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> selectSumaAportesTipo23EnRangoSinPagoRetenido(java.time.LocalDateTime fechaInicio, java.time.LocalDateTime fechaFin) throws Throwable {
		System.out.println("AporteDaoServiceImpl.selectSumaAportesTipo23EnRangoSinPagoRetenido desde: " + fechaInicio + " hasta: " + fechaFin);
		// C32b: misma exclusión por GLOSA que el ancla (selectFechaUltimoMovimientoNegativo): el pago de un retenido es
		// la pensión de otro período; la G44 la cuenta en su mes con PGPCVLRT.
		Query query = em.createQuery(
			" select   a.entidad.codigo, sum(a.valor) " +
			" from     Aporte a " +
			" where    a.tipoAporte.codigo = :codigo " +
			"   and    " + VIGENTE_JPQL +
			"   and    a.fechaTransaccion >= :fechaInicio " +
			"   and    a.fechaTransaccion <= :fechaFin " +
			"   and    (a.glosa is null or a.glosa not like 'PAGO PENSION RETENIDA %') " +
			" group by a.entidad.codigo "
		);
		query.setParameter("codigo", 23L);
		query.setParameter("fechaInicio", fechaInicio);
		query.setParameter("fechaFin", fechaFin);
		return query.getResultList();
	}

	@Override
	public Double selectSumaTotalPorTipoAporte(java.time.LocalDateTime fechaCorte, Long tipoAporte) throws Throwable {
		System.out.println("AporteDaoServiceImpl.selectSumaTotalPorTipoAporte tipoAporte: " + tipoAporte + " fechaCorte: " + fechaCorte);
		Query query = em.createQuery(
			" select   sum(a.valor) " +
			" from     Aporte a " +
			" where    a.tipoAporte.codigo = :tipoAporte " +
			"   and    " + VIGENTE_JPQL +
			"   and    a.fechaTransaccion <= :fechaCorte "
		);
		query.setParameter("tipoAporte", tipoAporte);
		query.setParameter("fechaCorte", fechaCorte);
		Object result = query.getSingleResult();
		return result != null ? ((Number) result).doubleValue() : 0.0;
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> selectSumaPorGrupoPrestacionPorEntidad(java.time.LocalDateTime fechaCorte) throws Throwable {
		System.out.println("AporteDaoServiceImpl.selectSumaPorGrupoPrestacionPorEntidad fechaCorte: " + fechaCorte);
		// D-038 (29-oct-2026): el tipo de prestación de la G42 es el de la CUENTA INDIVIDUAL (manual de
		// catastros §2.3, campo 3): se decide por el saldo de cada grupo de prestación, no por la mera
		// presencia de filas de tipo 9/11 (una liquidación o una devolución dejaba marca para siempre).
		// El grupo de cada tipo de aporte es dato del catálogo (CRD.TPAP.TPAPTPPR, script 338), no una
		// lista en el código: TPAPCSBC no sirve porque los rendimientos de los dos grupos comparten 'RE'.
		// SQL nativo: la columna no está mapeada en la entidad TipoAporte.
		Query query = em.createNativeQuery(
			" select   a.ENTDCDGO, ta.TPAPTPPR, sum(a.APRTVLRR) " +
			" from     CRD.APRT a " +
			" join     CRD.TPAP ta on ta.TPAPCDGO = a.TPAPCDGO " +
			" where    ta.TPAPIDST = 1 " +
			"   and    ta.TPAPTPPR in ('J', 'C') " +
			"   and    " + VIGENTE_SQL +
			"   and    a.APRTFCTR <= :fechaCorte " +
			"   and    exists (select 1 from CRD.ENTD e where e.ENTDCDGO = a.ENTDCDGO and e.ENTDNMID <> '0') " +
			" group by a.ENTDCDGO, ta.TPAPTPPR "
		);
		query.setParameter("fechaCorte", java.sql.Timestamp.valueOf(fechaCorte));
		return query.getResultList();
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> selectAportePersonalDelPeriodoPorEntidad(java.time.LocalDate periodo) throws Throwable {
		System.out.println("AporteDaoServiceImpl.selectAportePersonalDelPeriodoPorEntidad periodo: " + periodo);
		// D-038: "valor mensual aportado por el partícipe" (catastros §2.3, campo 5) = aportes personales
		// del MES por devengo (periodo efectivo), no el sueldo vigente HOY de HSTR. Sin filtro de fecha de
		// caja: el aporte de junio que llega en el retorno de julio sigue siendo de junio. Mismo dato que
		// decide el estado A/P de la G41.
		Query query = em.createNativeQuery(
			" select   a.ENTDCDGO, sum(a.APRTVLRR) " +
			" from     CRD.APRT a " +
			" where    a.TPAPCDGO in (9, 11) " +
			"   and    a.APRTVLRR > 0 " +
			"   and    " + VIGENTE_SQL +
			"   and    " + PERIODO_EFECTIVO_SQL + " = :periodo " +
			"   and    exists (select 1 from CRD.ENTD e where e.ENTDCDGO = a.ENTDCDGO and e.ENTDNMID <> '0') " +
			" group by a.ENTDCDGO "
		);
		query.setParameter("periodo", java.sql.Date.valueOf(periodo.withDayOfMonth(1)));
		return query.getResultList();
	}

	/**
	 * Para CPRM — Suma de aportes agrupada por entidad Y tipo de aporte hasta fechaCorte.
	 * Genera un registro por cada combinación entidad+tipoAporte con suma != 0.
	 * Retorna Object[]{Long codigoEntidad, Long codigoTipoAporte, String nombreTipoAporte, Double suma}.
	 */
	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> selectSumaPorEntidadYTipoAporte(java.time.LocalDateTime fechaCorte) throws Throwable {
		System.out.println("AporteDaoServiceImpl.selectSumaPorEntidadYTipoAporte fechaCorte: " + fechaCorte);
		Query query = em.createQuery(
			" select   a.entidad.codigo, a.tipoAporte.codigo, a.tipoAporte.nombre, sum(a.valor) " +
			" from     Aporte a " +
			" where    a.tipoAporte.estado = 1 " +
			"   and    " + VIGENTE_JPQL +
			"   and    a.fechaTransaccion <= :fechaCorte " +
			"   and    exists (select 1 from Entidad e where e.codigo = a.entidad.codigo and e.numeroIdentificacion <> '0') " +
			" group by a.entidad.codigo, a.tipoAporte.codigo, a.tipoAporte.nombre " +
			" having   sum(a.valor) <> 0 "
		);
		query.setParameter("fechaCorte", fechaCorte);
		return query.getResultList();
	}

	// ========================================================================
	// SERVICIOS DE PAGO DE PRÉSTAMOS (§5.2 ESPECIFICACION-SERVICIOS-PAGO-PRESTAMOS.md)
	// ========================================================================

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> sumValorPorTipoAporteByEntidad(Long codigoEntidad) throws Throwable {
		System.out.println("AporteDaoServiceImpl.sumValorPorTipoAporteByEntidad entidad: " + codigoEntidad);

		try {
			// El saldo disponible ES la suma neta: los pagos con aportes son filas negativas.
			// Query agregada: la BD devuelve una fila por tipo, nunca las ~980.000 filas de APRT.
			Query query = em.createQuery(
				" select   a.tipoAporte.codigo, a.tipoAporte.nombre, sum(a.valor) " +
				" from     Aporte a " +
				" where    a.entidad.codigo = :codigoEntidad " +
				"   and    a.tipoAporte.estado = 1 " +
				" group by a.tipoAporte.codigo, a.tipoAporte.nombre " +
				" order by a.tipoAporte.codigo "
			);
			query.setParameter("codigoEntidad", codigoEntidad);

			List<Object[]> resultados = query.getResultList();
			System.out.println("  Tipos de aporte con saldo encontrados: " + (resultados != null ? resultados.size() : 0));
			return resultados;

		} catch (Exception e) {
			System.err.println("Error en sumValorPorTipoAporteByEntidad: " + e.getMessage());
			e.printStackTrace();
			// NO lanzar excepción - retornar lista vacía para no detener el proceso
			return new java.util.ArrayList<>();
		}
	}

	@Override
	public Double sumValorByEntidadYTipo(Long codigoEntidad, Long codigoTipoAporte) throws Throwable {
		System.out.println("AporteDaoServiceImpl.sumValorByEntidadYTipo entidad: " + codigoEntidad
			+ " tipoAporte: " + codigoTipoAporte);

		try {
			Query query = em.createQuery(
				" select sum(a.valor) " +
				" from   Aporte a " +
				" where  a.entidad.codigo = :codigoEntidad " +
				"   and  a.tipoAporte.codigo = :codigoTipoAporte "
			);
			query.setParameter("codigoEntidad", codigoEntidad);
			query.setParameter("codigoTipoAporte", codigoTipoAporte);

			Object resultado = query.getSingleResult();
			Double suma = resultado != null ? ((Number) resultado).doubleValue() : 0.0;
			System.out.println("  Saldo del tipo " + codigoTipoAporte + ": " + suma);
			return suma;

		} catch (Exception e) {
			System.err.println("Error en sumValorByEntidadYTipo: " + e.getMessage());
			e.printStackTrace();
			// NO lanzar excepción - retornar 0.0 para no detener el proceso
			return 0.0;
		}
	}

	@SuppressWarnings("unchecked")
	@Override
	public void bloquearAportesEntidad(Long idEntidad) throws Throwable {
		System.out.println("AporteDaoServiceImpl.bloquearAportesEntidad - entidad: " + idEntidad);

		// H61 (INVARIANTE-SALDO-APORTES.md §3.1): sin catch — a diferencia de sus vecinos de
		// este DAO, un bloqueo que traga su propia excepción es un bloqueo que no existe.
		Query query = em.createNativeQuery(
			" SELECT ENTDCDGO FROM CRD.ENTD WHERE ENTDCDGO = :id FOR UPDATE WAIT 30"
		);
		query.setParameter("id", idEntidad);

		List<Object> filas;
		try {
			filas = query.getResultList();
		} catch (Exception e) {
			if (contieneOra30006(e)) {
				throw new IncomeException("otra operación está moviendo los aportes del partícipe "
					+ idEntidad + "; intente de nuevo en unos segundos");
			}
			throw e;
		}

		if (filas == null || filas.isEmpty()) {
			throw new IncomeException("no existe el partícipe " + idEntidad);
		}
	}

	/**
	 * Recorre la cadena de {@code getCause()} buscando "ORA-30006" (timeout de
	 * {@code FOR UPDATE WAIT}) en el mensaje de alguna excepción — Hibernate envuelve la
	 * excepción JDBC original en una o más capas propias.
	 */
	private boolean contieneOra30006(Throwable e) {
		Throwable actual = e;
		while (actual != null) {
			if (actual.getMessage() != null && actual.getMessage().contains("ORA-30006")) {
				return true;
			}
			actual = actual.getCause();
		}
		return false;
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<Object[]> sumValorPorTipoAporteByCarga(Long idCarga) throws Throwable {
		System.out.println("AporteDaoServiceImpl.sumValorPorTipoAporteByCarga - Carga: " + idCarga);

		try {
			// ⚠️ TRANSITORIO (2026-08-28/29) — filtra por a.idAsoprep, NO por a.cargaArchivo,
			// a propósito. CRARCDGO es la columna gobernada (FK + índice, DDL-TRAZABILIDAD-
			// CARGA-PETRO.sql) y es la que se sigue llenando en cargas nuevas, pero idAsoprep
			// es la trazabilidad de carga que YA EXISTÍA desde antes (usada en vivo por
			// AporteDaoServiceImpl.selectByEntidadTipoYCarga/selectAporteAdelantado) y es lo
			// único poblado en el histórico. Cambiar este filtro a a.cargaArchivo.codigo antes
			// de correr y verificar en producción 78_BACKFILL_CRARCDGO_APORTES.sql dejaría el
			// asiento leyendo una columna a medio llenar y saldría corto en silencio — el
			// mismo error que la trazabilidad se creó para evitar.
			// Migrar cuando: (a) el backfill corrió en producción, y (b) su control 3.1 (aportes
			// con idAsoprep sin CRARCDGO) da 0. Ahí este WHERE cambia a a.cargaArchivo.codigo.
			// B3 (PLAN-CORRECCIONES-CARGA-2026-11-01.md, 2026-11-01): ademas de idAsoprep exige CARGA
			// REAL (a.cargaArchivo is not null). Un aporte sin carga (migrado del sistema anterior,
			// cobro personal) puede traer en APRTIDAS un numero que coincide con el de una carga y se
			// sumaba a ella (carga ARCH 510, crd/sql/340-342). Se conserva idAsoprep porque
			// el reverso del reproceso y los aportes nuevos llevan las DOS columnas, asi que el neteo
			// original/contra-movimiento no cambia. Requiere sql/78 control 3.1 = 0 (todo aporte de
			// carga con idAsoprep tiene CRARCDGO); si no, un aporte historico sin CRARCDGO quedaria fuera.
			Query query = em.createQuery(
				" select   a.tipoAporte.codigo, sum(a.valor) " +
				" from     Aporte a " +
				" where    a.idAsoprep = :idCarga " +
				"   and    a.cargaArchivo is not null " +
				" group by a.tipoAporte.codigo " +
				" order by a.tipoAporte.codigo "
			);
			query.setParameter("idCarga", idCarga);

			List<Object[]> resultados = query.getResultList();
			System.out.println("  Tipos de aporte de la carga: " + (resultados != null ? resultados.size() : 0));
			return resultados;

		} catch (Exception e) {
			System.err.println("Error en sumValorPorTipoAporteByCarga: " + e.getMessage());
			e.printStackTrace();
			return new java.util.ArrayList<>();
		}
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Aporte> selectByCarga(Long idCarga) throws Throwable {
		System.out.println("AporteDaoServiceImpl.selectByCarga - Carga: " + idCarga);

		try {
			// Mismo filtro (a.idAsoprep, no a.cargaArchivo) que sumValorPorTipoAporteByCarga —
			// ver su javadoc para el porqué transitorio. Tienen que leer exactamente la misma
			// carga o el detalle y el asiento pueden divergir.
			// B3: tambien exige carga real (a.cargaArchivo is not null), igual que
			// sumValorPorTipoAporteByCarga — ver el comentario de ese metodo.
			Query query = em.createQuery(
				" select a from Aporte a where a.idAsoprep = :idCarga and a.cargaArchivo is not null "
			);
			query.setParameter("idCarga", idCarga);
			return query.getResultList();

		} catch (Exception e) {
			System.err.println("Error en selectByCarga: " + e.getMessage());
			e.printStackTrace();
			return new java.util.ArrayList<>();
		}
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> selectAplicadoPorEntidadEnCarga(Long idCarga) throws Throwable {
		System.out.println("AporteDaoServiceImpl.selectAplicadoPorEntidadEnCarga - Carga: " + idCarga);

		try {
			// B3: tambien exige carga real (a.cargaArchivo is not null) — mismo universo que
			// selectByCarga y sumValorPorTipoAporteByCarga.
			Query query = em.createQuery(
				" select   a.entidad.codigo, sum(a.valor) " +
				" from     Aporte a " +
				" where    a.idAsoprep = :idCarga " +
				"   and    a.cargaArchivo is not null " +
				" group by a.entidad.codigo "
			);
			query.setParameter("idCarga", idCarga);
			return query.getResultList();

		} catch (Exception e) {
			System.err.println("Error en selectAplicadoPorEntidadEnCarga: " + e.getMessage());
			e.printStackTrace();
			return new java.util.ArrayList<>();
		}
	}

	@Override
	/**
	 * Ancla del retroactivo de jubilados: fecha del último negativo vigente del aporte. Tres casos con el negativo
	 * enlazado desde un PGPC (PGPCIDAP):
	 * <ol>
	 *   <li><b>Stub de seguro</b> (PGPC con PGPCVLPN null): no cuenta; si contara, la corrida de pensiones del mismo mes
	 *       lo vería AL_DIA y no pagaría la pensión.</li>
	 *   <li><b>Pago de un retenido</b> (glosa propia «PAGO PENSION RETENIDA …»): no cuenta. Se fecha el mes en que se
	 *       paga; si contara, movería el ancla a ese mes y la pensión del mes en curso quedaría AL_DIA sin generarse
	 *       (DISENO-PENSION-RETENIDA-SIN-CUENTA.md §3.2). Se excluye por la GLOSA y no por PGPCVLRT &gt; 0 (§3.4): una
	 *       pensión rechazada vuelve a pendiente con PGPCVLRT &gt; 0, y su negativo ORIGINAL sí debe seguir contando o el
	 *       ancla retrocedería.</li>
	 *   <li><b>Negativo del seguro de un mes retenido</b> (glosa «- SEGURO MEDICO») y el negativo original de una pensión
	 *       rechazada: SÍ cuentan, como siempre.</li>
	 * </ol>
	 */
	public LocalDateTime selectFechaUltimoMovimientoNegativo(Long idEntidad, Long idTipoAporte) throws Throwable {
		System.out.println("AporteDaoServiceImpl.selectFechaUltimoMovimientoNegativo - entidad: "
			+ idEntidad + " - tipoAporte: " + idTipoAporte);
		Query query = em.createQuery(
			" select max(a.fechaTransaccion) " +
			" from   Aporte a " +
			" where  a.entidad.codigo    = :idEntidad " +
			" and    a.tipoAporte.codigo = :idTipoAporte " +
			" and    a.valor             < 0 " +
			// El seguro debitado al GENERAR el seguro no mueve el ancla mientras su PGPC siga siendo
			// un stub (PGPCVLPN null): ver DISENO-SEGURO-MEDICO-DEBITO-AL-GENERAR.md §4.
			" and    not exists (select 1 from PagoPensionComplementaria p " +
			"                    where  p.idAporte = a.codigo and p.valorPension is null) " +
			" and    (a.glosa is null or a.glosa not like 'PAGO PENSION RETENIDA %') " +
			" and    " + VIGENTE_JPQL);
		query.setParameter("idEntidad", idEntidad);
		query.setParameter("idTipoAporte", idTipoAporte);
		return (LocalDateTime) query.getSingleResult();
	}

	@Override
	public LocalDateTime selectFechaMovimientoJubilacion(Long idEntidad, Long idTipoAporte, Long tipoMovimiento) throws Throwable {
		System.out.println("AporteDaoServiceImpl.selectFechaMovimientoJubilacion - entidad: "
			+ idEntidad + " - tipoAporte: " + idTipoAporte + " - tipoMovimiento: " + tipoMovimiento);
		Query query = em.createQuery(
			" select max(a.fechaTransaccion) " +
			" from   Aporte a " +
			" where  a.entidad.codigo    = :idEntidad " +
			" and    a.tipoAporte.codigo = :idTipoAporte " +
			" and    a.tipoMovimiento    = :tipoMovimiento " +
			" and    a.valor             > 0 " +
			" and    " + VIGENTE_JPQL);
		query.setParameter("idEntidad", idEntidad);
		query.setParameter("idTipoAporte", idTipoAporte);
		query.setParameter("tipoMovimiento", tipoMovimiento);
		return (LocalDateTime) query.getSingleResult();
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Aporte> selectVigentesLegadoPorGlosaCarga(Long idCarga) throws Throwable {
		System.out.println("AporteDaoServiceImpl.selectVigentesLegadoPorGlosaCarga - Carga: " + idCarga);

		// Sin try/catch a propósito: es la base de una anulación (reproceso de carga). Un error
		// que devolviera lista vacía dejaría los aportes viejos vivos debajo de los nuevos.
		Query query = em.createQuery(
			" select a from Aporte a " +
			" where  a.idAsoprep is null " +
			"   and  a.cargaArchivo is null " +
			"   and  a.glosa like :patron " +
			"   and  (a.tipoMovimiento is null or a.tipoMovimiento <> :reverso) " +
			"   and  (a.estado is null or a.estado <> 0) " +
			" order by a.codigo "
		);
		query.setParameter("patron", "%CargaArchivo: " + idCarga);
		query.setParameter("reverso", (long) CrdTipoMovimientoAporte.REVERSO);
		List<Aporte> resultados = query.getResultList();
		System.out.println("  Aportes del esquema viejo de la carga: " + resultados.size());
		return resultados;
	}

	@Override
	public Integer selectMaxCorridaReproceso(Long idCarga) throws Throwable {
		System.out.println("AporteDaoServiceImpl.selectMaxCorridaReproceso - Carga: " + idCarga);

		Query query = em.createNativeQuery(
			" select max(to_number(regexp_substr(a.APRTGLSA, 'corrida (\\d+)', 1, 1, null, 1))) " +
			" from   CRD.APRT a " +
			" where  a.APRTGLSA like :patron "
		);
		query.setParameter("patron", "REPROCESO carga " + idCarga + " corrida %");
		Object resultado = query.getSingleResult();
		return resultado != null ? Integer.valueOf(((Number) resultado).intValue()) : null;
	}

	@Override
	public Long selectTipoAporteUltimoAnteriorA(Long idEntidad, LocalDateTime antesDe) throws Throwable {
		System.out.println("AporteDaoServiceImpl.selectTipoAporteUltimoAnteriorA - Entidad: " + idEntidad
			+ " antes de " + antesDe);
		Query query = em.createQuery(
			" select a.tipoAporte.codigo from Aporte a " +
			" where  a.entidad.codigo = :idEntidad " +
			"   and  (a.estado is null or a.estado <> 0) " +
			"   and  a.fechaTransaccion < :antesDe " +
			"   and  a.tipoAporte.codigo in (9, 11) " +
			" order by a.fechaTransaccion desc, a.codigo desc");
		query.setParameter("idEntidad", idEntidad);
		query.setParameter("antesDe", antesDe);
		query.setMaxResults(1);
		List<?> resultado = query.getResultList();
		return resultado.isEmpty() || resultado.get(0) == null ? null : ((Number) resultado.get(0)).longValue();
	}

	@Override
	public java.time.LocalDate selectFechaPrimerAporte(Long codigoEntidad) {
		System.out.println("AporteDaoServiceImpl.selectFechaPrimerAporte - Entidad: " + codigoEntidad);
		try {
			// Mismo criterio de vigencia y misma columna de fecha que las sumas de la G42 (selectSumaPersonalPorEntidad y hermanas).
			Query query = em.createQuery(
				" select min(a.fechaTransaccion) from Aporte a " +
				" where  a.entidad.codigo = :codigoEntidad " +
				"   and  " + VIGENTE_JPQL);
			query.setParameter("codigoEntidad", codigoEntidad);
			List<?> resultado = query.getResultList();
			return resultado.isEmpty() || resultado.get(0) == null ? null : ((LocalDateTime) resultado.get(0)).toLocalDate();
		} catch (Exception e) {
			System.out.println("AporteDaoServiceImpl.selectFechaPrimerAporte - error absorbido: " + e.getMessage());
			return null;
		}
	}

	@Override
	public LocalDateTime selectFechaPrimerAporteVigente(Long idEntidad) throws Throwable {
		System.out.println("AporteDaoServiceImpl.selectFechaPrimerAporteVigente - Entidad: " + idEntidad);
		Query query = em.createQuery(
			" select min(a.fechaTransaccion) from Aporte a " +
			" where  a.entidad.codigo = :idEntidad " +
			"   and  (a.estado is null or a.estado <> 0) ");
		query.setParameter("idEntidad", idEntidad);
		List<?> resultado = query.getResultList();
		return resultado.isEmpty() ? null : (LocalDateTime) resultado.get(0);
	}

	@Override
	public boolean participeTieneTipoAporte(Long idEntidad, Long idTipoAporte) throws Throwable {
		System.out.println("AporteDaoServiceImpl.participeTieneTipoAporte - Entidad: " + idEntidad + " - tipo: " + idTipoAporte);
		if (idEntidad == null || idTipoAporte == null) {
			return false;
		}
		Query vigencias = em.createQuery(
			" select count(v.codigo) from VigenciaContrato v " +
			" where  v.contrato.entidad.codigo = :idEntidad " +
			"   and  v.tipoAporte.codigo = :idTipoAporte ");
		vigencias.setParameter("idEntidad", idEntidad);
		vigencias.setParameter("idTipoAporte", idTipoAporte);
		List<?> r1 = vigencias.getResultList();
		if (!r1.isEmpty() && r1.get(0) != null && ((Number) r1.get(0)).longValue() > 0L) {
			return true;
		}
		Query aportes = em.createQuery(
			" select count(a.codigo) from Aporte a " +
			" where  a.entidad.codigo = :idEntidad " +
			"   and  a.tipoAporte.codigo = :idTipoAporte " +
			"   and  (a.estado is null or a.estado <> 0) ");
		aportes.setParameter("idEntidad", idEntidad);
		aportes.setParameter("idTipoAporte", idTipoAporte);
		List<?> r2 = aportes.getResultList();
		return !r2.isEmpty() && r2.get(0) != null && ((Number) r2.get(0)).longValue() > 0L;
	}

}