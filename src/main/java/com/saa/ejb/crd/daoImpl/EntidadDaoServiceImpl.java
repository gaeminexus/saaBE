package com.saa.ejb.crd.daoImpl;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import com.saa.basico.ejb.DetalleRubroDaoService;
import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.crd.dao.EntidadDaoService;
import com.saa.model.crd.Entidad;
import com.saa.rubros.ASPSensibilidadBusquedaCoincidencias;
import com.saa.rubros.EstadoCuotaPrestamo;
import com.saa.rubros.EstadoParticipeEntidad;
import com.saa.rubros.EstadoPrestamo;
import com.saa.rubros.Rubros;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

@Stateless
public class EntidadDaoServiceImpl extends EntityDaoImpl<Entidad> implements EntidadDaoService{

	//Inicializa persistence context
	@PersistenceContext
	EntityManager em;
	
	@EJB
	DetalleRubroDaoService detalleRubroDaoService;

	/** Código en CRD.ESPR del estado que habilita voto y elegibilidad. */
	private static final Long CODIGO_ESTADO_ACTIVO = (long) EstadoParticipeEntidad.ACTIVO;

	/**
	 * Estados considerados por defecto en los resúmenes agrupados por estado.
	 * No incluye CESANTE_FALLECIDO, JUBILADO_APORTANTE ni ACTIVO_EN_MORA:
	 * se mantiene el comportamiento histórico, revisar al completar la migración.
	 */
	private static final List<Long> ESTADOS_RESUMEN_POR_DEFECTO = Arrays.asList(
			(long) EstadoParticipeEntidad.ACTIVO,
			(long) EstadoParticipeEntidad.CESANTE,
			(long) EstadoParticipeEntidad.JUBILADO_COMPLEMENTARIO);

	/** Tipos de aporte que cuentan para el padrón: 9 = JUBILACIÓN, 11 = CESANTÍA. */
	private static final Long TIPO_APORTE_JUBILACION = 9L;
	private static final Long TIPO_APORTE_CESANTIA   = 11L;

	/** Meses hacia atrás que se revisan para determinar el estado de mora. */
	private static final int MESES_VENTANA_MORA = 6;

	/**
	 * Estados de CRD.PRST (PRSTIDST) que se consideran préstamo en mora para el padrón.
	 * Ojo: es PRSTIDST, no ESPSCDGO — ver la tabla de "qué columna lleva el estado" en CLAUDE.md.
	 */
	private static final List<Long> ESTADOS_PRESTAMO_MORA = Arrays.asList(
			(long) EstadoPrestamo.EN_MORA,
			(long) EstadoPrestamo.DE_PLAZO_VENCIDO);

	/**
	 * Estados de cuota (CRD.DTPR.DTPRESTD) que NO cuentan como cuota en mora, aunque la
	 * fecha de vencimiento ya haya pasado. Es el mismo criterio de "cuota vencida impaga"
	 * que usa ProcesoMoraPrestamoServiceImpl / selectCuotasVencidasByPrestamo, de modo que
	 * el conteo del padrón coincida con el del proceso diario de mora.
	 */
	private static final List<Long> ESTADOS_CUOTA_NO_EN_MORA = Arrays.asList(
			(long) EstadoCuotaPrestamo.PAGADA,
			(long) EstadoCuotaPrestamo.CANCELADA_ANTICIPADA);

	/**
	 * Tope de cuotas en mora que todavía permite votar y ser elegible como miembro. Con
	 * MÁS de este número (7 en adelante) el partícipe pierde ambas cosas aunque cumpla
	 * el mínimo de aportes y esté al día: se pierden por deuda, no solo por aportes.
	 */
	private static final Long MAXIMO_CUOTAS_MORA_ELEGIBLE = 6L;

	@SuppressWarnings("unchecked")
	@Override
	public List<Entidad> selectByCodigoPetro(Long codigoPetro) throws Throwable {
		try {
			// System.out.println("Ingresa al metodo selectByCodigoPetro con codigoPetro: " + codigoPetro);
			Query query = em.createQuery(" select b " +
										 " from   Entidad b" +
										 " where  b.rolPetroComercial = :codigoPetro");
			query.setParameter("codigoPetro", codigoPetro);
			return  query.getResultList();
		} catch (Exception e) {
			System.err.println("Error al buscar entidad por código Petro " + codigoPetro + ": " + e.getMessage());
			e.printStackTrace();
			// NO lanzar excepción - retornar lista vacía para no detener el proceso
			// El error se registrará como novedad en el nivel superior
			return new java.util.ArrayList<>();
		}
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<Entidad> selectByCodigosPetro(java.util.List<Long> codigosPetro) throws Throwable {
		if (codigosPetro == null || codigosPetro.isEmpty()) {
			return new java.util.ArrayList<>();
		}
		try {
			Query query = em.createQuery(" select b " +
										 " from   Entidad b" +
										 " where  b.rolPetroComercial in :codigosPetro");
			query.setParameter("codigosPetro", codigosPetro);
			return query.getResultList();
		} catch (Exception e) {
			System.err.println("Error al buscar entidades por códigos Petro: " + e.getMessage());
			e.printStackTrace();
			return new java.util.ArrayList<>();
		}
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<Entidad> selectByCodigos(java.util.List<Long> codigosEntidad) throws Throwable {
		if (codigosEntidad == null || codigosEntidad.isEmpty()) {
			return new java.util.ArrayList<>();
		}
		try {
			Query query = em.createQuery(" select b " +
										 " from   Entidad b" +
										 " where  b.codigo in :codigosEntidad");
			query.setParameter("codigosEntidad", codigosEntidad);
			return query.getResultList();
		} catch (Exception e) {
			System.err.println("Error al buscar entidades por códigos: " + e.getMessage());
			e.printStackTrace();
			return new java.util.ArrayList<>();
		}
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<BigDecimal> selectCoincidenciasByNombre(String nombre) throws Throwable {
		System.out.println("Ingresa al metodo selectCoincidenciasByNombre de asiento con empresa: " + nombre);
		Double sensibilidad = detalleRubroDaoService.selectValorNumericoByRubAltDetAlt(
				Rubros.ASP_SENSIBILIDAD_BUSQUEDA_COINCIDENCIAS, 
				ASPSensibilidadBusquedaCoincidencias.PORCENTAJE_SENSIBILIDAD);
		Query query = em.createNativeQuery(" select   e.ENTDCDGO " +
									 	   " from     CRD.ENTD e " +
									 	   " where    UTL_MATCH.JARO_WINKLER_SIMILARITY(e.ENTDNMCM, :nombre) > :sensibilidad ");
		query.setParameter("nombre", nombre);		
		query.setParameter("sensibilidad", sensibilidad);
		return query.getResultList();
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<Entidad> selectByNombrePetro35(String nombre) throws Throwable {
		try {
			// System.out.println("Ingresa al metodo selectByNombrePetro35 con nombre: " + nombre);
			Query query = em.createQuery(" select b " +
										 " from   Entidad b " +
										 " where  substring(trim(b.razonSocial),1,35) = trim(:nombre) ");
			query.setParameter("nombre", nombre);
			return  query.getResultList();
		} catch (Exception e) {
			System.err.println("Error al buscar entidad por nombre Petro '" + nombre + "': " + e.getMessage());
			e.printStackTrace();
			// NO lanzar excepción - retornar lista vacía para no detener el proceso
			return new java.util.ArrayList<>();
		}
	}

	/**
	 * Obtiene resumen de entidades agrupadas por estado
	 * Query optimizada para dashboard
	 */
	@Override
	public java.util.List<com.saa.model.crd.dto.EntidadResumenEstadoDTO> selectResumenPorEstado(
			java.util.List<Long> estadosPermitidos) throws Throwable {
		
		// Validar que la lista no esté vacía
		if (estadosPermitidos == null || estadosPermitidos.isEmpty()) {
			estadosPermitidos = ESTADOS_RESUMEN_POR_DEFECTO; // Valores por defecto
		}
		
		String sql = 
			"SELECT " +
			"    e.ENTDIDST AS estado_id, " +
			"    COUNT(*) AS total_entidades " +
			"FROM CRD.ENTD e " +
			"WHERE e.ENTDIDST IN (:estadosPermitidos) " +
			"GROUP BY e.ENTDIDST " +
			"ORDER BY e.ENTDIDST";
		
		Query query = em.createNativeQuery(sql);
		query.setParameter("estadosPermitidos", estadosPermitidos);
		
		@SuppressWarnings("unchecked")
		java.util.List<Object[]> results = query.getResultList();
		
		java.util.List<com.saa.model.crd.dto.EntidadResumenEstadoDTO> dtos = new java.util.ArrayList<>();
		for (Object[] row : results) {
			Long estadoId = row[0] != null ? ((Number) row[0]).longValue() : null;
			Long totalEntidades = row[1] != null ? ((Number) row[1]).longValue() : 0L;
			
			dtos.add(new com.saa.model.crd.dto.EntidadResumenEstadoDTO(estadoId, totalEntidades));
		}
		
		return dtos;
	}

	/**
	 * Obtiene resumen de préstamos agrupados por estado de entidad
	 */
	@Override
	public java.util.List<com.saa.model.crd.dto.EntidadResumenPrestamosDTO> selectResumenPrestamosPorEstado(
			java.util.List<Long> estadosPermitidos) throws Throwable {
		
		if (estadosPermitidos == null || estadosPermitidos.isEmpty()) {
			estadosPermitidos = ESTADOS_RESUMEN_POR_DEFECTO;
		}
		
		String sql = 
			"SELECT " +
			"    e.ENTDIDST AS estado_id, " +
			"    SUM(NVL(p.PRSTTTPR, NVL(p.PRSTMNSL, 0))) AS total_prestamos " +
			"FROM CRD.ENTD e " +
			"JOIN CRD.PRST p ON p.ENTDCDGO = e.ENTDCDGO " +
			"  AND p.PRSTIDST IN (2, 8, 10, 11) " +
			"WHERE e.ENTDIDST IN (:estadosPermitidos) " +
			"GROUP BY e.ENTDIDST " +
			"ORDER BY e.ENTDIDST";
		
		Query query = em.createNativeQuery(sql);
		query.setParameter("estadosPermitidos", estadosPermitidos);
		
		@SuppressWarnings("unchecked")
		java.util.List<Object[]> results = query.getResultList();
		
		java.util.List<com.saa.model.crd.dto.EntidadResumenPrestamosDTO> dtos = new java.util.ArrayList<>();
		for (Object[] row : results) {
			Long estadoId = row[0] != null ? ((Number) row[0]).longValue() : null;
			Double totalPrestamos = row[1] != null ? ((Number) row[1]).doubleValue() : 0.0;
			
			dtos.add(new com.saa.model.crd.dto.EntidadResumenPrestamosDTO(estadoId, totalPrestamos));
		}
		
		return dtos;
	}

	/**
	 * Obtiene resumen de aportes agrupados por estado de entidad
	 */
	@Override
	public java.util.List<com.saa.model.crd.dto.EntidadResumenAportesDTO> selectResumenAportesPorEstado(
			java.util.List<Long> estadosPermitidos) throws Throwable {
		
		if (estadosPermitidos == null || estadosPermitidos.isEmpty()) {
			estadosPermitidos = ESTADOS_RESUMEN_POR_DEFECTO;
		}
		
		String sql = 
			"SELECT " +
			"    e.ENTDIDST AS estado_id, " +
			"    SUM(NVL(a.APRTVLRR, 0)) AS total_aportes " +
			"FROM CRD.ENTD e " +
			"JOIN CRD.APRT a ON a.ENTDCDGO = e.ENTDCDGO " +
			"WHERE e.ENTDIDST IN (:estadosPermitidos) " +
			"GROUP BY e.ENTDIDST " +
			"ORDER BY e.ENTDIDST";
		
		Query query = em.createNativeQuery(sql);
		query.setParameter("estadosPermitidos", estadosPermitidos);
		
		@SuppressWarnings("unchecked")
		java.util.List<Object[]> results = query.getResultList();
		
		java.util.List<com.saa.model.crd.dto.EntidadResumenAportesDTO> dtos = new java.util.ArrayList<>();
		for (Object[] row : results) {
			Long estadoId = row[0] != null ? ((Number) row[0]).longValue() : null;
			Double totalAportes = row[1] != null ? ((Number) row[1]).doubleValue() : 0.0;
			
			dtos.add(new com.saa.model.crd.dto.EntidadResumenAportesDTO(estadoId, totalAportes));
		}
		
		return dtos;
	}

	/**
	 * Obtiene resumen consolidado (entidades, préstamos y aportes) por estado
	 * Query optimizada con subqueries para evitar duplicados
	 */
	@Override
	public java.util.List<com.saa.model.crd.dto.EntidadResumenConsolidadoDTO> selectResumenConsolidadoPorEstado(
			java.util.List<Long> estadosPermitidos) throws Throwable {
		
		if (estadosPermitidos == null || estadosPermitidos.isEmpty()) {
			estadosPermitidos = ESTADOS_RESUMEN_POR_DEFECTO;
		}
		
		String sql = 
			"SELECT " +
			"    e.ENTDIDST AS estado_id, " +
			"    COUNT(*) AS total_entidades, " +
			"    NVL(SUM(pr.total_prestamos), 0) AS total_prestamos, " +
			"    NVL(SUM(ap.total_aportes), 0) AS total_aportes " +
			"FROM CRD.ENTD e " +
			"LEFT JOIN ( " +
			"    SELECT " +
			"        p.ENTDCDGO, " +
			"        SUM(NVL(p.PRSTTTPR, NVL(p.PRSTMNSL, 0))) AS total_prestamos " +
			"    FROM CRD.PRST p " +
			"    WHERE p.PRSTIDST IN (2, 8, 10, 11) " +
			"    GROUP BY p.ENTDCDGO " +
			") pr ON pr.ENTDCDGO = e.ENTDCDGO " +
			"LEFT JOIN ( " +
			"    SELECT " +
			"        a.ENTDCDGO, " +
			"        SUM(NVL(a.APRTVLRR, 0)) AS total_aportes " +
			"    FROM CRD.APRT a " +
			"    GROUP BY a.ENTDCDGO " +
			") ap ON ap.ENTDCDGO = e.ENTDCDGO " +
			"WHERE e.ENTDIDST IN (:estadosPermitidos) " +
			"GROUP BY e.ENTDIDST " +
			"ORDER BY e.ENTDIDST";
		
		Query query = em.createNativeQuery(sql);
		query.setParameter("estadosPermitidos", estadosPermitidos);
		
		@SuppressWarnings("unchecked")
		java.util.List<Object[]> results = query.getResultList();
		
		java.util.List<com.saa.model.crd.dto.EntidadResumenConsolidadoDTO> dtos = new java.util.ArrayList<>();
		for (Object[] row : results) {
			Long estadoId = row[0] != null ? ((Number) row[0]).longValue() : null;
			Long totalEntidades = row[1] != null ? ((Number) row[1]).longValue() : 0L;
			Double totalPrestamos = row[2] != null ? ((Number) row[2]).doubleValue() : 0.0;
			Double totalAportes = row[3] != null ? ((Number) row[3]).doubleValue() : 0.0;
			
			dtos.add(new com.saa.model.crd.dto.EntidadResumenConsolidadoDTO(
				estadoId, totalEntidades, totalPrestamos, totalAportes
			));
		}
		
		return dtos;
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<Entidad> selectByIdEstado(Long idEstado) throws Throwable {
		System.out.println("Ingresa al metodo selectByIdEstado Entidad con idEstado: " + idEstado);
		Query query = em.createQuery(
			"select e from Entidad e where e.idEstado = :idEstado");
		query.setParameter("idEstado", idEstado);
		return query.getResultList();
	}

	@Override
	public Entidad findById(Long codigo) throws Throwable {
		System.out.println("Ingresa al metodo findById Entidad con codigo: " + codigo);
		return em.find(Entidad.class, codigo);
	}

	@Override
	@SuppressWarnings("unchecked")
	public Entidad selectByNumeroIdentificacion(String numeroIdentificacion) throws Throwable {
		System.out.println("EntidadDaoServiceImpl.selectByNumeroIdentificacion: " + numeroIdentificacion);
		Query query = em.createQuery(
			" select e from Entidad e " +
			" where  e.numeroIdentificacion = :numeroIdentificacion "
		);
		query.setParameter("numeroIdentificacion", numeroIdentificacion);
		query.setMaxResults(1);
		List<Entidad> result = query.getResultList();
		return result.isEmpty() ? null : result.get(0);
	}

	@Override
	@SuppressWarnings("unchecked")
	public Long selectCodigoOtraConIdentificacion(String numeroIdentificacion, Long codigoExcluido) throws Throwable {
		System.out.println("EntidadDaoServiceImpl.selectCodigoOtraConIdentificacion - excluido: " + codigoExcluido);
		Query query = em.createQuery(
			" select e.codigo from Entidad e " +
			" where  trim(e.numeroIdentificacion) = :numeroIdentificacion " +
			(codigoExcluido != null ? " and e.codigo <> :codigoExcluido " : "") +
			" order by e.codigo "
		);
		query.setParameter("numeroIdentificacion", numeroIdentificacion);
		if (codigoExcluido != null) {
			query.setParameter("codigoExcluido", codigoExcluido);
		}
		query.setMaxResults(1);
		List<Long> result = query.getResultList();
		return result.isEmpty() ? null : result.get(0);
	}

	@Override
	@SuppressWarnings("unchecked")
	public Entidad selectByNumeroIdentificacionYFilial(String numeroIdentificacion, Long codigoFilial) throws Throwable {
		System.out.println("EntidadDaoServiceImpl.selectByNumeroIdentificacionYFilial: " + numeroIdentificacion
			+ " - filial " + codigoFilial);
		Query query = em.createQuery(
			" select e from Entidad e " +
			" where  e.numeroIdentificacion = :numeroIdentificacion " +
			" and    e.filial.codigo = :codigoFilial " +
			" order by e.codigo "
		);
		query.setParameter("numeroIdentificacion", numeroIdentificacion);
		query.setParameter("codigoFilial", codigoFilial);
		query.setMaxResults(1);
		List<Entidad> result = query.getResultList();
		return result.isEmpty() ? null : result.get(0);
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Entidad> findByCodigosIn(List<Long> codigos) throws Throwable {
		if (codigos == null || codigos.isEmpty()) {
			return new java.util.ArrayList<>();
		}
		System.out.println("EntidadDaoServiceImpl.findByCodigosIn - cantidad: " + codigos.size());
		Query query = em.createQuery(
			" select e from Entidad e " +
			" where  e.codigo IN :codigos "
		);
		query.setParameter("codigos", codigos);
		return query.getResultList();
	}

	/**
	 * Genera el padrón de partícipes en UNA sola consulta nativa, para evitar N+1
	 * sobre CRD.APRT. Las fronteras de mes se calculan en Java, de modo que Oracle
	 * siempre compara un bind contra una expresión derivada de columna.
	 */
	@Override
	public java.util.List<com.saa.model.crd.dto.PadronParticipeDTO> selectPadronParticipes(
			java.time.LocalDateTime fechaEjecucion,
			Long calidadId,
			Long minimoAportes) throws Throwable {

		System.out.println("Ingresa al metodo selectPadronParticipes de Entidad con fechaEjecucion: " + fechaEjecucion
				+ ", calidadId: " + calidadId + ", minimoAportes: " + minimoAportes);

		// El padrón se evalúa al CIERRE DEL MES ANTERIOR a la fecha de ejecución,
		// no a la fecha de ejecución. Los aportes se graban con fecha del último
		// día del mes, así que el mes en curso todavía no tiene su carga procesada
		// y contarlo daría a todo el mundo como si no hubiera aportado.
		//
		// Efecto: el reporte devuelve lo mismo se corra el día 5 o el 28 del mes.
		//
		// fechaEjecucion 2026-08-11  =>  mesReferencia   2026-07-01
		//                                corte aportes   < 2026-08-01
		java.time.LocalDateTime mesReferencia = fechaEjecucion.toLocalDate()
				.withDayOfMonth(1).atStartOfDay().minusMonths(1);
		java.time.LocalDateTime corteAportes  = mesReferencia.plusMonths(1);

		// Las columnas de préstamos en mora NO se evalúan al cierre del mes anterior: el
		// estado del préstamo (PRSTIDST) es un dato vivo, no hay forma de reconstruirlo al
		// mes pasado, así que las cuotas vencidas se cuentan con el mismo corte que usa el
		// proceso diario de mora: inicio del día de ejecución (la cuota que vence hoy aún
		// no está vencida).
		java.time.LocalDateTime corteCuotas = fechaEjecucion.toLocalDate().atStartOfDay();

		String sql =
			"WITH aportes AS ( " +
			// Un mes con uno o con varios aportes positivos 9/11 cuenta como UN aporte.
			// El corte es "< primer instante del mes de ejecución", es decir, se
			// consideran los aportes hasta el último día del mes anterior inclusive.
			//
			// Se agrupa por PERIODO EFECTIVO (D3, 2026-08-27), no por TRUNC(APRTFCTR,'MM'):
			// la fecha de caja (APRTFCTR) siempre es el mes de la CARGA, nunca el del
			// devengo. Sin este cambio, un partícipe que se pone al día pagando 6 meses
			// atrasados en una sola carga contaba 1 aporte (todas las filas caen en el
			// mismo mes de caja) en vez de 6. Con solo filas positivas en este WHERE, el
			// periodo efectivo equivale a NVL(APRTPRDV, TRUNC(APRTFCTR,'MM')).
			"  SELECT a.ENTDCDGO                        AS entidad_id, " +
			"         COUNT(DISTINCT " + PeriodoEfectivoAporteSql.PERIODO_EFECTIVO_SQL + ") AS numero_aportes, " +
			"         MAX(" + PeriodoEfectivoAporteSql.PERIODO_EFECTIVO_SQL + ")            AS ultimo_mes_aporte " +
			"  FROM   CRD.APRT a " +
			"  WHERE  a.TPAPCDGO IN (:tiposAporte) " +
			"    AND  a.APRTVLRR > 0 " +
			// C15 (2026-10-28): sin el aporte anulado por un reproceso (AporteVigenteSql).
			"    AND  " + AporteVigenteSql.VIGENTE_SQL +
			"    AND  a.APRTFCTR <  :corteAportes " +
			"  GROUP BY a.ENTDCDGO " +
			"), " +
			// Préstamos EN MORA / DE PLAZO VENCIDO por partícipe, con el número de cuotas
			// vencidas impagas del préstamo que más tenga. El LEFT JOIN es deliberado: un
			// préstamo marcado en mora que (por datos inconsistentes) no tenga ninguna cuota
			// vencida igual debe marcar SI, con 0 cuotas.
			"prestamos_mora AS ( " +
			"  SELECT p.ENTDCDGO                    AS entidad_id, " +
			"         MAX(NVL(cm.cuotas_mora, 0))   AS max_cuotas_mora " +
			"  FROM   CRD.PRST p " +
			"  LEFT JOIN ( " +
			"           SELECT d.PRSTCDGO AS prestamo_id, COUNT(*) AS cuotas_mora " +
			"           FROM   CRD.DTPR d " +
			"           WHERE  (d.DTPRESTD IS NULL OR d.DTPRESTD NOT IN (:estadosCuotaNoMora)) " +
			"             AND  d.DTPRFCVN < :corteCuotas " +
			"           GROUP BY d.PRSTCDGO " +
			"         ) cm ON cm.prestamo_id = p.PRSTCDGO " +
			"  WHERE  p.PRSTIDST IN (:estadosPrestamoMora) " +
			"  GROUP BY p.ENTDCDGO " +
			"), " +
			"base AS ( " +
			"  SELECT e.ENTDCDGO       AS entidad_id, " +
			"         e.ENTDNMID       AS cedula, " +
			"         TRIM(e.ENTDRZNS) AS nombres_apellidos, " +
			// Correo de contacto: institucional y personal unidos por "; " cuando
			// existen ambos, o el que exista. En Oracle TRIM('') es NULL, así que
			// los vacíos quedan cubiertos por los IS NOT NULL.
			"         CASE WHEN TRIM(e.ENTDCRIN) IS NOT NULL AND TRIM(e.ENTDCRPR) IS NOT NULL " +
			"                   THEN TRIM(e.ENTDCRIN) || '; ' || TRIM(e.ENTDCRPR) " +
			"              WHEN TRIM(e.ENTDCRIN) IS NOT NULL THEN TRIM(e.ENTDCRIN) " +
			"              ELSE TRIM(e.ENTDCRPR) " +
			"         END              AS correo, " +
			"         e.ENTDIDST       AS calidad_id, " +
			"         NVL(TRIM(esp.ESPRNMBR), 'SIN ESTADO') AS calidad_nombre, " +
			"         CASE WHEN e.ENTDIDST = :codigoEstadoActivo THEN 1 ELSE 0 END AS es_activo, " +
			"         NVL(ap.numero_aportes, 0) AS numero_aportes, " +
			// EN MORA si el partícipe nunca aportó, o si meses_en_mora > 0 (decisión del
			// usuario, 2026-09-09: cualquier atraso cuenta). Se repite el cálculo de
			// MONTHS_BETWEEN de meses_en_mora (más abajo) porque un alias de SELECT no es
			// visible para otra expresión del mismo SELECT en Oracle.
			"         CASE WHEN ap.ultimo_mes_aporte IS NULL " +
			"                   OR ROUND(MONTHS_BETWEEN(:mesReferencia, ap.ultimo_mes_aporte)) > 0 " +
			"              THEN 'EN MORA' ELSE 'AL DIA' END AS estado_mora, " +
			// Meses transcurridos desde el último aporte hasta el mes de referencia.
			// Es el desfase REAL: quien aportó en el mes de referencia da 0, el mes
			// anterior da 1, y así. Desde el 2026-09-09 CUALQUIER valor mayor a 0 implica
			// estado_mora = 'EN MORA' (arriba); la tolerancia de MESES_VENTANA_MORA ya no
			// vive acá, ahora sólo gobierna mantiene_calidad_participe (más abajo).
			// NULL cuando nunca aportó: no hay último aporte desde el cual contar.
			"         CASE WHEN ap.ultimo_mes_aporte IS NULL THEN NULL " +
			"              ELSE ROUND(MONTHS_BETWEEN(:mesReferencia, ap.ultimo_mes_aporte)) " +
			"         END AS meses_en_mora, " +
			// Tiene o no préstamos EN MORA / DE PLAZO VENCIDO, y las cuotas en mora del
			// peor de ellos. Sin préstamos en mora: 'NO' y 0 (no NULL: el 0 se lee mejor
			// en el reporte y no se confunde con "no aplica").
			"         CASE WHEN pm.entidad_id IS NOT NULL THEN 'SI' ELSE 'NO' END AS tiene_prestamo_mora, " +
			"         NVL(pm.max_cuotas_mora, 0) AS max_cuotas_mora " +
			"  FROM   CRD.ENTD e " +
			"  LEFT JOIN CRD.ESPR esp ON esp.ESPRCDEX  = e.ENTDIDST " +
			"  LEFT JOIN aportes  ap  ON ap.entidad_id = e.ENTDCDGO " +
			"  LEFT JOIN prestamos_mora pm ON pm.entidad_id = e.ENTDCDGO " +
			"  WHERE  NVL(TRIM(e.ENTDNMID), '0') <> '0' " +
			"    AND  (:calidadId IS NULL OR e.ENTDIDST = :calidadId) " +
			") " +
			"SELECT ROW_NUMBER() OVER (ORDER BY UPPER(b.nombres_apellidos), b.entidad_id) AS numero, " +
			"       b.entidad_id, " +
			"       b.cedula, " +
			"       b.nombres_apellidos, " +
			"       b.calidad_id, " +
			"       b.calidad_nombre, " +
			"       b.numero_aportes, " +
			"       b.estado_mora, " +
			"       b.meses_en_mora, " +
			// Mantiene Calidad = SI si meses_en_mora <= MESES_VENTANA_MORA (el 6 entra en el
			// SI), NO si supera esa ventana o si nunca aportó (meses_en_mora NULL). Distinta
			// de estado_mora: se cae en mora con 1 mes de atraso, pero la calidad de
			// partícipe solo se pierde pasando los MESES_VENTANA_MORA meses. Ver
			// ESPEC-PADRON-VOTO-Y-CALIDAD.md §1.3.
			"       CASE WHEN b.meses_en_mora IS NULL THEN 'NO' " +
			"                 WHEN b.meses_en_mora <= " + MESES_VENTANA_MORA + " THEN 'SI' " +
			"            ELSE 'NO' END AS mantiene_calidad_participe, " +
			// Habilitado para voto = ACTIVO + CERO meses de atraso en aportes + CERO cuotas
			// de préstamo en mora + ningún préstamo marcado en mora (decisión del usuario,
			// 2026-09-09: ya no se tolera ningún atraso, reemplaza el tope de
			// MAXIMO_CUOTAS_MORA_ELEGIBLE que regía para el voto desde el 2026-08-17).
			// meses_en_mora = 0 va explícito, no apoyado en estado_mora, para que un futuro
			// cambio del umbral de estado_mora no mueva el voto por accidente. La condición
			// de tiene_prestamo_mora NO es redundante con max_cuotas_mora = 0: hay préstamos
			// marcados EN_MORA/DE_PLAZO_VENCIDO sin ninguna cuota vencida —dato inconsistente,
			// ver REGLAS-PADRON-PARTICIPES.md §6— que saldrían con max_cuotas_mora = 0 igual.
			"       CASE WHEN b.es_activo = 1 " +
			"                 AND b.meses_en_mora = 0 " +
			"                 AND b.max_cuotas_mora = 0 " +
			"                 AND b.tiene_prestamo_mora = 'NO' " +
			"            THEN 'SI' ELSE 'NO' END AS habilitado_voto, " +
			// Elegible = ACTIVO + mínimo de aportes + no arrastrar más de
			// MAXIMO_CUOTAS_MORA_ELEGIBLE cuotas en mora. El tercer requisito manda sobre
			// el segundo: quien cumple los aportes pero debe 7 o más cuotas sale 'NO'.
			"       CASE WHEN b.es_activo = 1 AND b.numero_aportes >= :minimoAportes " +
			"                 AND b.max_cuotas_mora <= :maxCuotasMoraElegible " +
			"            THEN 'SI' ELSE 'NO' END AS elegible_miembro, " +
			"       b.correo, " +
			"       b.tiene_prestamo_mora, " +
			"       b.max_cuotas_mora " +
			"FROM   base b " +
			"ORDER BY UPPER(b.nombres_apellidos), b.entidad_id";

		Query query = em.createNativeQuery(sql);
		query.setParameter("tiposAporte", Arrays.asList(TIPO_APORTE_JUBILACION, TIPO_APORTE_CESANTIA));
		query.setParameter("corteAportes", corteAportes);
		query.setParameter("mesReferencia", mesReferencia);
		query.setParameter("codigoEstadoActivo", CODIGO_ESTADO_ACTIVO);
		query.setParameter("calidadId", calidadId);
		query.setParameter("minimoAportes", minimoAportes);
		query.setParameter("corteCuotas", corteCuotas);
		query.setParameter("estadosCuotaNoMora", ESTADOS_CUOTA_NO_EN_MORA);
		query.setParameter("estadosPrestamoMora", ESTADOS_PRESTAMO_MORA);
		query.setParameter("maxCuotasMoraElegible", MAXIMO_CUOTAS_MORA_ELEGIBLE);

		@SuppressWarnings("unchecked")
		java.util.List<Object[]> results = query.getResultList();

		java.util.List<com.saa.model.crd.dto.PadronParticipeDTO> dtos = new java.util.ArrayList<>();
		for (Object[] row : results) {
			Long   numero            = row[0]  != null ? ((Number) row[0]).longValue()  : null;
			Long   entidadId         = row[1]  != null ? ((Number) row[1]).longValue()  : null;
			String cedula            = row[2]  != null ? row[2].toString()              : null;
			String nombresApellidos  = row[3]  != null ? row[3].toString()              : null;
			Long   codigoCalidad     = row[4]  != null ? ((Number) row[4]).longValue()  : null;
			String calidadParticipe  = row[5]  != null ? row[5].toString()              : null;
			Long   numeroAportes     = row[6]  != null ? ((Number) row[6]).longValue()  : 0L;
			String estadoMora        = row[7]  != null ? row[7].toString()              : null;
			Long   mesesEnMora       = row[8]  != null ? ((Number) row[8]).longValue()  : null;
			String mantieneCalidad   = row[9]  != null ? row[9].toString()              : null;
			String habilitadoVoto    = row[10] != null ? row[10].toString()             : null;
			String elegibleMiembro   = row[11] != null ? row[11].toString()             : null;
			String correo            = row[12] != null ? row[12].toString()             : null;
			String tienePrestamoMora = row[13] != null ? row[13].toString()             : "NO";
			Long   cuotasMora        = row[14] != null ? ((Number) row[14]).longValue() : 0L;

			dtos.add(new com.saa.model.crd.dto.PadronParticipeDTO(
				numero, entidadId, cedula, nombresApellidos, codigoCalidad, calidadParticipe,
				numeroAportes, estadoMora, mesesEnMora, mantieneCalidad, habilitadoVoto,
				elegibleMiembro, correo, tienePrestamoMora, cuotasMora
			));
		}

		System.out.println("selectPadronParticipes - filas devueltas: " + dtos.size());
		return dtos;
	}

}
