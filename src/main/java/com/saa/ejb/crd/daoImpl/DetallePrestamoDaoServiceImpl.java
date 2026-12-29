package com.saa.ejb.crd.daoImpl;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.crd.dao.DetallePrestamoDaoService;
import com.saa.model.crd.DetallePrestamo;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

@Stateless
public class DetallePrestamoDaoServiceImpl extends EntityDaoImpl<DetallePrestamo> implements DetallePrestamoDaoService {
	
	//Inicializa persistence context
	@PersistenceContext
	EntityManager em;

	@SuppressWarnings("unchecked")
	@Override
	public List<DetallePrestamo> selectByRangoFechas(LocalDateTime fechaDesde, LocalDateTime fechaHasta)
			throws Throwable {
		System.out.println("Buscando detalles de préstamo entre fechas: " + fechaDesde + " y " + fechaHasta);
		
		try {
			// Truncar las fechas en Java para comparar solo por días
			// fechaDesde: inicio del día (00:00:00)
			// fechaHasta: fin del día (23:59:59.999999999)
			LocalDateTime fechaDesdeAjustada = fechaDesde.toLocalDate().atStartOfDay();
			LocalDateTime fechaHastaAjustada = fechaHasta.toLocalDate().atTime(23, 59, 59, 999999999);
			
			System.out.println("Rango ajustado: " + fechaDesdeAjustada + " hasta " + fechaHastaAjustada);
			
			String jpql = " SELECT d FROM DetallePrestamo d, Prestamo p " +
						 " WHERE d.prestamo.codigo = p.codigo " +
						 " AND d.fechaVencimiento >= :fechaDesde " +
						 " AND d.fechaVencimiento <= :fechaHasta " +
						 " AND p.idEstado IN (:estadoActivo, :estadoEnMora) " +
						 " ORDER BY d.fechaVencimiento";
			
			Query query = em.createQuery(jpql);
			query.setParameter("fechaDesde", fechaDesdeAjustada);
			query.setParameter("fechaHasta", fechaHastaAjustada);
			query.setParameter("estadoActivo", 2L);
			query.setParameter("estadoEnMora", 11L);
			
			List<DetallePrestamo> resultados = query.getResultList();
			
			System.out.println("Detalles encontrados: " + (resultados != null ? resultados.size() : 0));
			return resultados;
			
		} catch (Exception e) {
			System.err.println("Error al buscar detalles por rango de fechas: " + e.getMessage());
			e.printStackTrace();
			throw e;
		}
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<DetallePrestamo> selectByPrestamoYMesAnio(Long codigoPrestamo, Integer mes, Integer anio) throws Throwable {
		System.out.println("Buscando cuota del préstamo " + codigoPrestamo + " para " + mes + "/" + anio);
		
		try {
			String jpql = "SELECT d FROM DetallePrestamo d " +
						 "WHERE d.prestamo.codigo = :codigoPrestamo " +
						 "AND MONTH(d.fechaVencimiento) = :mes " +
						 "AND YEAR(d.fechaVencimiento) = :anio " +
						 "ORDER BY d.numeroCuota";
			
			Query query = em.createQuery(jpql);
			query.setParameter("codigoPrestamo", codigoPrestamo);
			query.setParameter("mes", mes);
			query.setParameter("anio", anio);
			
			List<DetallePrestamo> resultados = query.getResultList();
			System.out.println("Cuotas encontradas: " + (resultados != null ? resultados.size() : 0));
			return resultados;
			
		} catch (Exception e) {
			System.err.println("Error al buscar cuota por mes/año: " + e.getMessage());
			e.printStackTrace();
			// NO lanzar excepción - retornar lista vacía para no detener el proceso
			return new ArrayList<>();
		}
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<DetallePrestamo> selectNoPagadasByPrestamo(Long codigoPrestamo) throws Throwable {
		Query query = em.createQuery("SELECT d FROM DetallePrestamo d WHERE d.prestamo.codigo = :codigoPrestamo "
			+ "AND (d.estado IS NULL OR d.estado NOT IN (:pagada, :cancelada)) ORDER BY d.numeroCuota");
		query.setParameter("codigoPrestamo", codigoPrestamo);
		query.setParameter("pagada", Long.valueOf(com.saa.rubros.EstadoCuotaPrestamo.PAGADA));
		query.setParameter("cancelada", Long.valueOf(com.saa.rubros.EstadoCuotaPrestamo.CANCELADA_ANTICIPADA));
		return query.getResultList();
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<DetallePrestamo> selectByPrestamo(Long codigoPrestamo) throws Throwable {
		System.out.println("Buscando todas las cuotas del préstamo: " + codigoPrestamo);
		
		try {
			String jpql = "SELECT d FROM DetallePrestamo d " +
						 "WHERE d.prestamo.codigo = :codigoPrestamo " +
						 "ORDER BY d.numeroCuota";
			
			Query query = em.createQuery(jpql);
			query.setParameter("codigoPrestamo", codigoPrestamo);
			
			List<DetallePrestamo> resultados = query.getResultList();
			System.out.println("Total de cuotas encontradas: " + (resultados != null ? resultados.size() : 0));
			return resultados;
			
		} catch (Exception e) {
			System.err.println("Error al buscar cuotas del préstamo: " + e.getMessage());
			e.printStackTrace();
			// NO lanzar excepción - retornar lista vacía para no detener el proceso
			return new ArrayList<>();
		}
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> selectSumaCuotasPagadasPorEntidad(LocalDateTime fechaInicio, LocalDateTime fechaFin) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectSumaCuotasPagadasPorEntidad desde: " + fechaInicio + " hasta: " + fechaFin);
		Query query = em.createQuery(
			" select   d.prestamo.entidad.codigo, sum(d.cuota) " +
			" from     DetallePrestamo d " +
			" where    d.estado = :estadoPagado " +
			"   and    d.fechaVencimiento >= :fechaInicio " +
			"   and    d.fechaVencimiento <= :fechaFin " +
			" group by d.prestamo.entidad.codigo "
		);
		query.setParameter("estadoPagado", 4L);
		query.setParameter("fechaInicio", fechaInicio);
		query.setParameter("fechaFin", fechaFin);
		return query.getResultList();
	}

	@Override
	public DetallePrestamo selectMenorCuotaActiva(Long codigoPrestamo, LocalDateTime fechaCorte) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectMenorCuotaActiva prestamo: " + codigoPrestamo + ", fechaCorte: " + fechaCorte);
		Query query = em.createQuery(
			" select d from DetallePrestamo d " +
			" where d.prestamo.codigo = :codigoPrestamo " +
			"   and d.estado in (2, 3, 4, 5, 6) " +
			"   and d.fechaVencimiento <= :fechaCorte " +
			" order by d.numeroCuota asc "
		);
		query.setParameter("codigoPrestamo", codigoPrestamo);
		query.setParameter("fechaCorte", fechaCorte);
		query.setMaxResults(1);
		@SuppressWarnings("unchecked")
		List<DetallePrestamo> resultados = query.getResultList();
		return resultados.isEmpty() ? null : resultados.get(0);
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<DetallePrestamo> selectCuotasDelMes(Long codigoPrestamo, LocalDateTime fechaInicio, LocalDateTime fechaFin) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectCuotasDelMes prestamo: " + codigoPrestamo + ", rango: " + fechaInicio + " a " + fechaFin);
		Query query = em.createQuery(
			" select d from DetallePrestamo d " +
			" where d.prestamo.codigo = :codigoPrestamo " +
			"   and d.estado <> 7 " +
			"   and d.fechaVencimiento >= :fechaInicio " +
			"   and d.fechaVencimiento <= :fechaFin " +
			" order by d.numeroCuota asc "
		);
		query.setParameter("codigoPrestamo", codigoPrestamo);
		query.setParameter("fechaInicio", fechaInicio);
		query.setParameter("fechaFin", fechaFin);
		return query.getResultList();
	}

	@Override
	public DetallePrestamo selectMenorCuotaAnteriorAlMes(Long codigoPrestamo, LocalDateTime fechaInicio) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectMenorCuotaAnteriorAlMes prestamo: " + codigoPrestamo + ", fechaInicio: " + fechaInicio);
		Query query = em.createQuery(
			" select d from DetallePrestamo d " +
			" where d.prestamo.codigo = :codigoPrestamo " +
			"   and d.estado in (1, 2, 3, 5, 6) " +
			"   and d.fechaVencimiento < :fechaInicio " +
			"   and d.prestamo.idEstado in (2, 8, 11) " +
			" order by d.numeroCuota asc "
		);
		query.setParameter("codigoPrestamo", codigoPrestamo);
		query.setParameter("fechaInicio", fechaInicio);
		query.setMaxResults(1);
		@SuppressWarnings("unchecked")
		List<DetallePrestamo> resultados = query.getResultList();
		return resultados.isEmpty() ? null : resultados.get(0);
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<DetallePrestamo> selectCuotasDelMesGlobal(LocalDateTime fechaInicio, LocalDateTime fechaFin) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectCuotasDelMesGlobal rango: " + fechaInicio + " a " + fechaFin);
		Query query = em.createQuery(
			" select d from DetallePrestamo d " +
			" join fetch d.prestamo " +
			" join fetch d.prestamo.entidad " +
			" left join fetch d.prestamo.producto " +
			" where d.estado = 4 " +
			"   and d.fechaVencimiento >= :fechaInicio " +
			"   and d.fechaVencimiento <= :fechaFin "
		);
		query.setParameter("fechaInicio", fechaInicio);
		query.setParameter("fechaFin", fechaFin);
		return query.getResultList();
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<DetallePrestamo> selectMenorCuotaAnteriorAlMesGlobal(LocalDateTime fechaInicio, LocalDateTime fechaFin) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectMenorCuotaAnteriorAlMesGlobal hasta: " + fechaFin);
		Query query = em.createQuery(
			" select d from DetallePrestamo d " +
			" join fetch d.prestamo " +
			" join fetch d.prestamo.entidad " +
			" left join fetch d.prestamo.producto " +
			" where d.estado in (1, 2, 3, 5, 6, 7) " +
			"   and d.fechaVencimiento <= :fechaFin " +
			"   and d.prestamo.idEstado in (2, 8, 11) " +
			"   and d.numeroCuota = (" +
			"     select min(d2.numeroCuota) from DetallePrestamo d2 " +
			"     where d2.prestamo.codigo = d.prestamo.codigo " +
			"       and d2.estado in (1, 2, 3, 5, 6, 7) " +
			"       and d2.fechaVencimiento <= :fechaFin " +
			"       and d2.prestamo.idEstado in (2, 8, 11) " +
			"   ) "
		);
		query.setParameter("fechaFin", fechaFin);
		return query.getResultList();
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<DetallePrestamo> selectCuotasNoPagadasByPrestamo(Long codigoPrestamo) throws Throwable {
		System.out.println("Buscando cuotas NO pagadas del préstamo: " + codigoPrestamo);
		
		try {
			// ✅ OPTIMIZACIÓN: Filtrar en BD en lugar de traer todas las cuotas
			// ✅ IMPORTANTE: incluir explícitamente las cuotas con estado NULL.
			// En SQL, "NULL NOT IN (4, 7)" evalúa a NULL y la fila quedaría fuera de las
			// pendientes, aunque en cartera migrada un estado nulo sea justamente el caso
			// probable — mismo patrón que contarCuotasPendientesByPrestamo (~línea 322) y las
			// otras cinco consultas de este archivo que ya hacen esta guarda.
			String jpql = "SELECT d FROM DetallePrestamo d " +
						 "WHERE d.prestamo.codigo = :codigoPrestamo " +
						 "AND (d.estado IS NULL OR d.estado NOT IN (:estadoPagada, :estadoCanceladaAnticipada)) " +
						 "ORDER BY d.numeroCuota";
			
			Query query = em.createQuery(jpql);
			query.setParameter("codigoPrestamo", codigoPrestamo);
			// ✅ Convertir explícitamente a Long para que coincida con el tipo del campo
			query.setParameter("estadoPagada", (long) com.saa.rubros.EstadoCuotaPrestamo.PAGADA);
			query.setParameter("estadoCanceladaAnticipada", (long) com.saa.rubros.EstadoCuotaPrestamo.CANCELADA_ANTICIPADA);
			
			List<DetallePrestamo> resultados = query.getResultList();
			System.out.println("Cuotas pendientes encontradas: " + (resultados != null ? resultados.size() : 0));
			return resultados;
			
		} catch (Exception e) {
			System.err.println("Error al buscar cuotas no pagadas del préstamo: " + e.getMessage());
			e.printStackTrace();
			// NO lanzar excepción - retornar lista vacía para no detener el proceso
			return new ArrayList<>();
		}
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<DetallePrestamo> selectMinCuotaNoPagadaByPrestamo(Long codigoPrestamo) throws Throwable {
		System.out.println("Buscando la mínima cuota NO pagada del préstamo: " + codigoPrestamo);
		
		try {
			// C33 (punto 1): la primera de las cuotas con saldo posible (incluye la 4 sin respaldo desde el
			// arranque). Antes: estado NOT IN (4, 7) sin la guarda de nulos, que dejaba fuera las de estado nulo.
			List<DetallePrestamo> todas = selectCuotasConSaldoPosibleOrdenadas(codigoPrestamo,
				com.saa.ejb.crd.service.PrelacionCuotas.desde(), null);
			List<DetallePrestamo> resultados = new ArrayList<>();
			if (todas != null && !todas.isEmpty()) {
				resultados.add(todas.get(0));
			}
			System.out.println("Mínima cuota pendiente encontrada: " + (!resultados.isEmpty() ?
				"Cuota #" + resultados.get(0).getNumeroCuota() : "Ninguna"));
			return resultados;
			
		} catch (Exception e) {
			System.err.println("Error al buscar la mínima cuota no pagada del préstamo: " + e.getMessage());
			e.printStackTrace();
			// NO lanzar excepción - retornar lista vacía para no detener el proceso
			return new ArrayList<>();
		}
	}

	@Override
	public Long contarCuotasByPrestamo(Long codigoPrestamo) throws Throwable {

		String jpql = "SELECT COUNT(d) FROM DetallePrestamo d " +
					 "WHERE d.prestamo.codigo = :codigoPrestamo";

		Query query = em.createQuery(jpql);
		query.setParameter("codigoPrestamo", codigoPrestamo);

		Long total = (Long) query.getSingleResult();
		return total;
	}

	@Override
	public Long contarCuotasPendientesByPrestamo(Long codigoPrestamo) throws Throwable {

		// ✅ IMPORTANTE: incluir explícitamente las cuotas con estado NULL.
		// En SQL, "NULL NOT IN (4, 7)" evalúa a NULL y la fila quedaría fuera del conteo,
		// haciendo creer que el préstamo ya está totalmente pagado.
		// C33 (punto 1): más las PAGADAS sin respaldo desde el arranque (mismo fragmento que las cuotas con saldo
		// posible), para que un préstamo con una marca de Delta sin pagos no se cancele.
		java.time.LocalDate desde = com.saa.ejb.crd.service.PrelacionCuotas.desde();
		Query query = em.createNativeQuery("SELECT COUNT(*) FROM CRD.DTPR d WHERE d.PRSTCDGO = :codigoPrestamo AND "
			+ saldoPosibleSql(desde != null, false));
		query.setParameter("codigoPrestamo", codigoPrestamo);
		if (desde != null) {
			query.setParameter("desde", java.sql.Timestamp.valueOf(desde.atStartOfDay()));
		}

		Long pendientes = ((Number) query.getSingleResult()).longValue();
		System.out.println("Cuotas pendientes del préstamo " + codigoPrestamo + ": " + pendientes);
		return pendientes;
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<DetallePrestamo> selectMaxCuotaPagadaDelMesGlobal(java.time.LocalDateTime fechaInicio, java.time.LocalDateTime fechaFin) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectMaxCuotaPagadaDelMesGlobal rango: " + fechaInicio + " a " + fechaFin);
		// Trae la cuota con mayor numeroCuota del préstamo cuyo estado sea pagada (4)
		// y cuya fechaVencimiento esté en el mes, y que ese numeroCuota sea el máximo del préstamo completo.
		Query query = em.createQuery(
			" select d from DetallePrestamo d " +
			" join fetch d.prestamo " +
			" join fetch d.prestamo.entidad " +
			" where d.estado = 4 " +
			"   and d.fechaVencimiento >= :fechaInicio " +
			"   and d.fechaVencimiento <= :fechaFin " +
			"   and d.numeroCuota = (" +
			"     select max(d2.numeroCuota) from DetallePrestamo d2 " +
			"     where d2.prestamo.codigo = d.prestamo.codigo " +
			"   ) "
		);
		query.setParameter("fechaInicio", fechaInicio);
		query.setParameter("fechaFin", fechaFin);
		return query.getResultList();
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<DetallePrestamo> selectMaxCuotaPagadaCanceladoAnticipadoDelMesGlobal(java.time.LocalDateTime fechaInicio, java.time.LocalDateTime fechaFin) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectMaxCuotaPagadaCanceladoAnticipadoDelMesGlobal rango: " + fechaInicio + " a " + fechaFin);
		// Trae la cuota con mayor numeroCuota pagada (estado=4) dentro del mes,
		// cuyo préstamo esté en estadoPrestamo=4 (cancelado anticipado),
		// y que ese numeroCuota sea el máximo entre las cuotas pagadas del préstamo.
		Query query = em.createQuery(
			" select d from DetallePrestamo d " +
			" join fetch d.prestamo " +
			" join fetch d.prestamo.entidad " +
			" where d.estado = 4 " +
			"   and d.prestamo.idEstado = 4 " +
			"   and d.fechaVencimiento >= :fechaInicio " +
			"   and d.fechaVencimiento <= :fechaFin " +
			"   and d.numeroCuota = (" +
			"     select max(d2.numeroCuota) from DetallePrestamo d2 " +
			"     where d2.prestamo.codigo = d.prestamo.codigo " +
			"       and d2.estado = 4 " +
			"   ) "
		);
		query.setParameter("fechaInicio", fechaInicio);
		query.setParameter("fechaFin", fechaFin);
		return query.getResultList();
	}

	@Override
	public Object[] selectSumaCapitalInteresGrupo2(Long codigoPrestamo, Double numeroCuotaInicio, java.time.LocalDateTime fechaFin) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectSumaCapitalInteresGrupo2 prestamo: " + codigoPrestamo 
			+ " cuotaInicio: " + numeroCuotaInicio + " hasta: " + fechaFin);
		
		// Suma capital e interés de todas las cuotas desde numeroCuotaInicio
		// hasta la máxima cuota con fechaVencimiento <= fechaFin
		Query query = em.createQuery(
			" select sum(d.capital), sum(d.interes) " +
			" from DetallePrestamo d " +
			" where d.prestamo.codigo = :codigoPrestamo " +
			"   and d.numeroCuota >= :numeroCuotaInicio " +
			"   and d.fechaVencimiento <= :fechaFin "
		);
		query.setParameter("codigoPrestamo", codigoPrestamo);
		query.setParameter("numeroCuotaInicio", numeroCuotaInicio);
		query.setParameter("fechaFin", fechaFin);
		
		Object[] result = (Object[]) query.getSingleResult();
		
		// Convertir nulls a 0.0
		Double sumaCapital = result[0] != null ? ((Number) result[0]).doubleValue() : 0.0;
		Double sumaInteres = result[1] != null ? ((Number) result[1]).doubleValue() : 0.0;
		
		System.out.println("  → sumaCapital: " + sumaCapital + ", sumaInteres: " + sumaInteres);
		
		return new Object[]{sumaCapital, sumaInteres};
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> selectCuotasParaMora(Long codigoCuotaOrigen, java.time.LocalDateTime fechaHasta) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectCuotasParaMora cuotaOrigen: " + codigoCuotaOrigen + " hasta: " + fechaHasta);
		// Trae capital, fechaVencimiento e interesNominal del préstamo
		// de todas las cuotas del mismo préstamo, desde la cuota origen (inclusive)
		// hasta la máxima con fechaVencimiento <= fechaHasta
		Query query = em.createQuery(
			" select d.capital, d.fechaVencimiento, d.prestamo.interesNominal " +
			" from DetallePrestamo d " +
			" where d.prestamo.codigo = (" +
			"     select d0.prestamo.codigo from DetallePrestamo d0 where d0.codigo = :codigoCuotaOrigen" +
			" ) " +
			"   and d.numeroCuota >= (" +
			"     select d0.numeroCuota from DetallePrestamo d0 where d0.codigo = :codigoCuotaOrigen" +
			" ) " +
			"   and d.fechaVencimiento <= :fechaHasta " +
			" order by d.numeroCuota asc "
		);
		query.setParameter("codigoCuotaOrigen", codigoCuotaOrigen);
		query.setParameter("fechaHasta", fechaHasta);
		return query.getResultList();
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> selectSumaCapitalInteresGrupo2Batch(List<Long> codigosCuotasOrigen, java.time.LocalDateTime fechaInicio, java.time.LocalDateTime fechaFin) throws Throwable {
		if (codigosCuotasOrigen == null || codigosCuotasOrigen.isEmpty()) {
			return new ArrayList<>();
		}
		System.out.println("DetallePrestamoDaoServiceImpl.selectSumaCapitalInteresGrupo2Batch - cuotas origen: " + codigosCuotasOrigen.size());
		// El SUM y GROUP BY ocurren en la BD: devuelve exactamente 1 fila por préstamo.
		// CORRECCIÓN: fechaVencimiento < fechaInicio excluye la cuota del mes de ejecución del vencido,
		// ya que por política del fondo las cuotas vencen el último día del mes y no están en mora
		// hasta que ese día haya pasado. La cuota del mes va a valorPorVencer, no a valorVencido.
		Query query = em.createQuery(
			" select d.prestamo.codigo, sum(d.capital), sum(d.interes), sum(d.desgravamen), sum(d.valorSeguroIncendio) " +
			" from DetallePrestamo d " +
			" where d.prestamo.codigo in (" +
			"     select d0.prestamo.codigo from DetallePrestamo d0 where d0.codigo in :codigosOrigen" +
			" ) " +
			"   and d.numeroCuota >= (" +
			"     select d0.numeroCuota from DetallePrestamo d0 " +
			"     where d0.codigo in :codigosOrigen " +
			"       and d0.prestamo.codigo = d.prestamo.codigo" +
			" ) " +
			"   and d.fechaVencimiento < :fechaInicio " +
			" group by d.prestamo.codigo "
		);
		query.setParameter("codigosOrigen", codigosCuotasOrigen);
		query.setParameter("fechaInicio", fechaInicio);
		List<Object[]> filas = query.getResultList();
		List<Object[]> resultado = new java.util.ArrayList<>(filas.size());
		for (Object[] fila : filas) {
			Long   codPrest       = (Long)   fila[0];
			Double sumaCapital    = fila[1] != null ? ((Number) fila[1]).doubleValue() : 0.0;
			Double sumaInteres    = fila[2] != null ? ((Number) fila[2]).doubleValue() : 0.0;
			Double sumaDesgrav    = fila[3] != null ? ((Number) fila[3]).doubleValue() : 0.0;
			Double sumaIncendio   = fila[4] != null ? ((Number) fila[4]).doubleValue() : 0.0;
			resultado.add(new Object[]{codPrest, sumaCapital, sumaInteres, sumaDesgrav, sumaIncendio});
		}
		System.out.println("  → Sumas grupo 2 calculadas en BD: " + resultado.size() + " préstamos");
		return resultado;
	}

	/**
	 * D-325: mora de UNA cuota al corte {@code hasta}. Capital completo (como siempre, SIN redondear) o, con {@code porTramos},
	 * sobre el capital pendiente de cada tramo ({@code PrelacionCuotas.moraSobreCapitalPendiente}, la misma de
	 * {@code calcularMoraCuota}). Con {@code fechaInicioMora} (DTPRFCIM) posterior al vencimiento, la mora cuenta desde ahí:
	 * f(hasta) - f(DTPRFCIM) con la misma fórmula.
	 */
	static double moraCuotaAlCorte(double capital, java.time.LocalDate vencimiento, java.time.LocalDate fechaInicioMora,
			double tasaDiaria, java.time.LocalDate hasta, boolean porTramos, List<Object[]> pagosCapital) {
		boolean conInicio = fechaInicioMora != null && fechaInicioMora.isAfter(vencimiento);
		if (porTramos) {
			double f = com.saa.ejb.crd.service.PrelacionCuotas.moraSobreCapitalPendiente(capital, vencimiento, pagosCapital, tasaDiaria, hasta);
			if (conInicio) {
				f = Math.max(0.0, f - com.saa.ejb.crd.service.PrelacionCuotas.moraSobreCapitalPendiente(capital, vencimiento,
					pagosCapital, tasaDiaria, fechaInicioMora));
			}
			return f;
		}
		long diasMora = ChronoUnit.DAYS.between(conInicio ? fechaInicioMora : vencimiento, hasta);
		return diasMora > 0 ? capital * tasaDiaria * diasMora : 0.0;
	}

	/**
	 * D-325: pagos de capital vigentes (PGPRANUL nulo o 0) con fecha {@code <= hasta} (o sin fecha) de las cuotas de {@code filas}
	 * (el código de la cuota está en la columna {@code colCodigo}), como pares {fecha, capital} por cuota. En bloques de 500.
	 */
	@SuppressWarnings("unchecked")
	private java.util.Map<Long, List<Object[]>> pagosCapitalPorCuota(List<Object[]> filas, int colCodigo, java.time.LocalDate hasta) {
		java.util.Map<Long, List<Object[]>> r = new java.util.HashMap<>();
		List<Long> codigos = new ArrayList<>();
		for (Object[] f : filas) {
			if (f[colCodigo] != null) {
				codigos.add((Long) f[colCodigo]);
			}
		}
		for (int i = 0; i < codigos.size(); i += 500) {
			Query q = em.createQuery(
				" select p.detallePrestamo.codigo, p.fecha, p.capitalPagado from PagoPrestamo p " +
				" where p.detallePrestamo.codigo in :codigos and (p.anulado is null or p.anulado = 0) " +
				"   and (p.fecha is null or p.fecha < :sig) ");
			q.setParameter("codigos", codigos.subList(i, Math.min(i + 500, codigos.size())));
			q.setParameter("sig", hasta.plusDays(1).atStartOfDay());
			for (Object[] p : (List<Object[]>) q.getResultList()) {
				r.computeIfAbsent((Long) p[0], k -> new ArrayList<>()).add(new Object[] {
					p[1] != null ? ((LocalDateTime) p[1]).toLocalDate() : null, p[2] });
			}
		}
		return r;
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> calcularInteresMoraBatch(List<Long> codigosCuotas, java.time.LocalDateTime fechaHasta) throws Throwable {
		if (codigosCuotas == null || codigosCuotas.isEmpty()) {
			return new ArrayList<>();
		}
		System.out.println("DetallePrestamoDaoServiceImpl.calcularInteresMoraBatch - cantidad: " + codigosCuotas.size());

		// Query 1 (pequeña): obtener codigoPrestamo de cada cuota origen para el mapa de retorno.
		Query queryOrigen = em.createQuery(
			" select d0.codigo, d0.prestamo.codigo " +
			" from DetallePrestamo d0 where d0.codigo in :codigosCuotas "
		);
		queryOrigen.setParameter("codigosCuotas", codigosCuotas);
		java.util.Map<Long, Long> mapaCuotaAPrestamo = new java.util.HashMap<>();
		for (Object[] row : (List<Object[]>) queryOrigen.getResultList()) {
			mapaCuotaAPrestamo.put((Long) row[0], (Long) row[1]);
		}

		// Query 2: trae SOLO las cuotas relevantes para el cálculo de mora.
		// El filtro numeroCuota >= numeroCuotaOrigen se aplica en el SQL mediante subconsulta,
		// evitando traer cuotas anteriores a la cuota en mora.
		Query queryMora = em.createQuery(
			" select d.prestamo.codigo, d.capital, d.fechaVencimiento, d.prestamo.interesNominal, d.codigo, d.fechaInicioMora " +
			" from DetallePrestamo d " +
			" where d.prestamo.codigo in (" +
			"     select d0.prestamo.codigo from DetallePrestamo d0 where d0.codigo in :codigosCuotas" +
			" ) " +
			"   and d.numeroCuota >= (" +
			"     select d0.numeroCuota from DetallePrestamo d0 " +
			"     where d0.codigo in :codigosCuotas " +
			"       and d0.prestamo.codigo = d.prestamo.codigo" +
			" ) " +
			"   and d.fechaVencimiento <= :fechaHasta "
		);
		queryMora.setParameter("codigosCuotas", codigosCuotas);
		queryMora.setParameter("fechaHasta", fechaHasta);
		List<Object[]> cuotasMora = queryMora.getResultList();
		System.out.println("  → Cuotas para mora traídas de BD: " + cuotasMora.size());

		// Agrupar las cuotas traídas por codigoPrestamo
		java.util.Map<Long, List<Object[]>> cuotasPorPrestamo = new java.util.HashMap<>();
		for (Object[] row : cuotasMora) {
			Long codPrest = (Long) row[0];
			cuotasPorPrestamo.computeIfAbsent(codPrest, k -> new java.util.ArrayList<>()).add(row);
		}

		// D-325: con la fecha de corte >= saa.cartera.moraSobreCapitalPendienteDesde la mora es la de tramos (capital pendiente),
		// con los pagos de capital vigentes de cada cuota; antes, capital completo como siempre. DTPRFCIM en ambos casos.
		final java.time.LocalDate hastaMora = fechaHasta.toLocalDate();
		final boolean porTramos = com.saa.ejb.crd.service.PrelacionCuotas.moraPorTramosAplica(hastaMora);
		final java.util.Map<Long, List<Object[]>> pagosCapital = porTramos
			? pagosCapitalPorCuota(cuotasMora, 4, hastaMora) : new java.util.HashMap<>();

		// Calcular mora por cuota origen (la fórmula requiere días por fila, no se puede hacer SUM en BD)
		List<Object[]> resultado = new java.util.ArrayList<>();
		for (Long codCuotaOrigen : codigosCuotas) {
			Long codPrest = mapaCuotaAPrestamo.get(codCuotaOrigen);
			if (codPrest == null) {
				resultado.add(new Object[]{codCuotaOrigen, 0.0});
				continue;
			}
			List<Object[]> cuotasPrestamo = cuotasPorPrestamo.get(codPrest);
			double totalMora = 0.0;
			if (cuotasPrestamo != null) {
				for (Object[] cuota : cuotasPrestamo) {
					Double capital        = cuota[1] != null ? ((Number) cuota[1]).doubleValue() : 0.0;
					LocalDateTime fechaVenc = (LocalDateTime) cuota[2];
					Double interesNominal = cuota[3] != null ? ((Number) cuota[3]).doubleValue() : 0.0;
					if (capital <= 0.0 || fechaVenc == null) continue;
					if (interesNominal <= 0.0) interesNominal = 9.0;
					java.time.LocalDate fcim = (java.time.LocalDate) cuota[5];
					totalMora += moraCuotaAlCorte(capital, fechaVenc.toLocalDate(), fcim, interesNominal / 100.0 / 360.0,
						hastaMora, porTramos, pagosCapital.get((Long) cuota[4]));
				}
			}
			resultado.add(new Object[]{codCuotaOrigen, totalMora});
		}
		System.out.println("  → Mora calculada para " + resultado.size() + " cuotas");
		return resultado;
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> selectCapitalCuotasFuturasBatch(List<Long> codigosPrestamos, java.time.LocalDateTime fechaEjecucion) throws Throwable {
		if (codigosPrestamos == null || codigosPrestamos.isEmpty()) {
			return new ArrayList<>();
		}
		System.out.println("DetallePrestamoDaoServiceImpl.selectCapitalCuotasFuturasBatch - préstamos: " + codigosPrestamos.size());
		// Trae todas las cuotas futuras (vencen después del cierre del mes de ejecución).
		// Se excluye SOLO estado 7 (cancelada anticipada).
		// Las cuotas pagadas (estado 4) y cualquier otro estado SÍ se incluyen.
		Query query = em.createQuery(
			" select d.prestamo.codigo, d.numeroCuota, d.capital, d.saldoOtros " +
			" from DetallePrestamo d " +
			" where d.prestamo.codigo IN :codigosPrestamos " +
			"   and d.fechaVencimiento > :fechaEjecucion " +
			"   and d.estado <> 7 " +
			" order by d.prestamo.codigo asc, d.numeroCuota asc "
		);
		query.setParameter("codigosPrestamos", codigosPrestamos);
		query.setParameter("fechaEjecucion", fechaEjecucion);
		List<Object[]> resultados = query.getResultList();
		System.out.println("  → Cuotas futuras obtenidas: " + resultados.size());
		return resultados;
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> selectSaldoInicialCapitalDelMesBatch(List<Long> codigosPrestamos,
			java.time.LocalDateTime fechaInicio, java.time.LocalDateTime fechaFin) throws Throwable {
		if (codigosPrestamos == null || codigosPrestamos.isEmpty()) {
			return new ArrayList<>();
		}
		System.out.println("DetallePrestamoDaoServiceImpl.selectSaldoInicialCapitalDelMesBatch - préstamos: " + codigosPrestamos.size());
		// Para cada préstamo del Grupo 2, busca la cuota que cae dentro del mes de ejecución
		// (fechaVencimiento BETWEEN fechaInicio y fechaFin) con el menor numeroCuota.
		// Retorna saldoInicialCapital y capital para calcular: valorPorVencer = saldoInicialCapital - capital.
		Query query = em.createQuery(
			" select d.prestamo.codigo, d.saldoInicialCapital, d.capital, d.interes " +
			" from DetallePrestamo d " +
			" where d.prestamo.codigo IN :codigosPrestamos " +
			"   and d.fechaVencimiento >= :fechaInicio " +
			"   and d.fechaVencimiento <= :fechaFin " +
			"   and d.numeroCuota = (" +
			"     select min(d2.numeroCuota) from DetallePrestamo d2 " +
			"     where d2.prestamo.codigo = d.prestamo.codigo " +
			"       and d2.fechaVencimiento >= :fechaInicio " +
			"       and d2.fechaVencimiento <= :fechaFin " +
			"   ) "
		);
		query.setParameter("codigosPrestamos", codigosPrestamos);
		query.setParameter("fechaInicio", fechaInicio);
		query.setParameter("fechaFin", fechaFin);
		List<Object[]> resultados = query.getResultList();
		System.out.println("  → Cuotas del mes para Grupo 2 obtenidas: " + resultados.size());
		return resultados;
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> selectCapitalCuotasDesdeInicioMesBatch(List<Long> codigosPrestamos,
			java.time.LocalDateTime fechaInicio) throws Throwable {
		if (codigosPrestamos == null || codigosPrestamos.isEmpty()) {
			return new ArrayList<>();
		}
		System.out.println("DetallePrestamoDaoServiceImpl.selectCapitalCuotasDesdeInicioMesBatch - préstamos: " + codigosPrestamos.size());
		// Para el Grupo 2, el desglose de capital por vencer comienza desde la cuota
		// del mes de ejecución (fechaVencimiento >= fechaInicio), no desde la siguiente.
		// Se excluye SOLO estado 7 (cancelada anticipada).
		// Las cuotas pagadas (estado 4) y cualquier otro estado SÍ se incluyen.
		Query query = em.createQuery(
			" select d.prestamo.codigo, d.numeroCuota, d.capital, d.saldoOtros " +
			" from DetallePrestamo d " +
			" where d.prestamo.codigo IN :codigosPrestamos " +
			"   and d.fechaVencimiento >= :fechaInicio " +
			"   and d.estado <> 7 " +
			" order by d.prestamo.codigo asc, d.numeroCuota asc "
		);
		query.setParameter("codigosPrestamos", codigosPrestamos);
		query.setParameter("fechaInicio", fechaInicio);
		List<Object[]> resultados = query.getResultList();
		System.out.println("  → Cuotas desde inicio mes Grupo 2 obtenidas: " + resultados.size());
		return resultados;
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> calcularInteresMoraDelMesBatch(List<Long> codigosPrestamos,
			java.time.LocalDateTime fechaInicio, java.time.LocalDateTime fechaFin) throws Throwable {
		if (codigosPrestamos == null || codigosPrestamos.isEmpty()) {
			return new ArrayList<>();
		}
		System.out.println("DetallePrestamoDaoServiceImpl.calcularInteresMoraDelMesBatch - préstamos: " + codigosPrestamos.size());
		// Obtiene la cuota cuya fechaVencimiento cae dentro del mes (BETWEEN fechaInicio y fechaFin)
		// con el menor numeroCuota por préstamo, para calcular la mora solo de esa cuota.
		Query query = em.createQuery(
			" select d.prestamo.codigo, d.capital, d.fechaVencimiento, d.prestamo.interesNominal, d.codigo, d.fechaInicioMora " +
			" from DetallePrestamo d " +
			" where d.prestamo.codigo IN :codigosPrestamos " +
			"   and d.fechaVencimiento >= :fechaInicio " +
			"   and d.fechaVencimiento <= :fechaFin " +
			"   and d.estado <> 7 " +
			"   and d.numeroCuota = (" +
			"     select min(d2.numeroCuota) from DetallePrestamo d2 " +
			"     where d2.prestamo.codigo = d.prestamo.codigo " +
			"       and d2.fechaVencimiento >= :fechaInicio " +
			"       and d2.fechaVencimiento <= :fechaFin " +
			"       and d2.estado <> 7 " +
			"   ) "
		);
		query.setParameter("codigosPrestamos", codigosPrestamos);
		query.setParameter("fechaInicio", fechaInicio);
		query.setParameter("fechaFin", fechaFin);
		List<Object[]> filas = query.getResultList();
		System.out.println("  → Cuotas del mes para mora individual obtenidas: " + filas.size());

		List<Object[]> resultado = new java.util.ArrayList<>();
		// D-325: igual que calcularInteresMoraBatch, por la fecha de corte (fechaFin).
		final java.time.LocalDate hastaMora = fechaFin.toLocalDate();
		final boolean porTramos = com.saa.ejb.crd.service.PrelacionCuotas.moraPorTramosAplica(hastaMora);
		final java.util.Map<Long, List<Object[]>> pagosCapital = porTramos
			? pagosCapitalPorCuota(filas, 4, hastaMora) : new java.util.HashMap<>();
		for (Object[] fila : filas) {
			Long   codPrest       = (Long)   fila[0];
			Double capital        = fila[1] != null ? ((Number) fila[1]).doubleValue() : 0.0;
			LocalDateTime fechaVenc = (LocalDateTime) fila[2];
			Double interesNominal = fila[3] != null ? ((Number) fila[3]).doubleValue() : 9.0;
			if (interesNominal <= 0.0) interesNominal = 9.0;

			double mora = 0.0;
			if (capital > 0.0 && fechaVenc != null) {
				mora = moraCuotaAlCorte(capital, fechaVenc.toLocalDate(), (java.time.LocalDate) fila[5],
					interesNominal / 100.0 / 360.0, hastaMora, porTramos, pagosCapital.get((Long) fila[4]));
			}
			resultado.add(new Object[]{codPrest, mora});
		}
		System.out.println("  → Mora del mes calculada para " + resultado.size() + " préstamos");
		return resultado;
	}

	// ========================================================================
	// SERVICIOS DE PAGO DE PRÉSTAMOS (§5.2 ESPECIFICACION-SERVICIOS-PAGO-PRESTAMOS.md)
	// ========================================================================

	@SuppressWarnings("unchecked")
	@Override
	public List<DetallePrestamo> selectCuotasPendientesByPrestamoOrdenadas(Long codigoPrestamo) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectCuotasPendientesByPrestamoOrdenadas - Préstamo: " + codigoPrestamo);

		try {
			// ✅ Incluir explícitamente las cuotas con estado NULL ("NULL NOT IN (4, 7)" descarta la fila).
			// C33 (punto 1): más las PAGADAS (4) sin respaldo desde el arranque (marca de Delta sin pagos), con
			// todos los pagos vigentes (sin corte). El motor usa la variante con corte.
			List<DetallePrestamo> resultados = selectCuotasConSaldoPosibleOrdenadas(codigoPrestamo,
				com.saa.ejb.crd.service.PrelacionCuotas.desde(), null);
			System.out.println("  Cuotas pendientes encontradas: " + (resultados != null ? resultados.size() : 0));
			return resultados;

		} catch (Throwable e) {
			System.err.println("Error en selectCuotasPendientesByPrestamoOrdenadas: " + e.getMessage());
			e.printStackTrace();
			// NO lanzar excepción - retornar lista vacía para no detener el proceso
			return new ArrayList<>();
		}
	}

	/**
	 * C33: condición SQL (alias {@code d} = CRD.DTPR) de "cuota con saldo posible": pendiente por estado, o PAGADA (4)
	 * con vencimiento {@code >= :desde} y capital + interés sin cubrir por sus pagos vigentes (con {@code conCorte},
	 * solo los de fecha {@code <= :corte} o sin fecha). Sin {@code conDesde}, solo por estado (como antes de C33).
	 */
	static String saldoPosibleSql(boolean conDesde, boolean conCorte) {
		String porEstado = "(d.DTPRESTD IS NULL OR d.DTPRESTD NOT IN (" + com.saa.rubros.EstadoCuotaPrestamo.PAGADA + ", "
			+ com.saa.rubros.EstadoCuotaPrestamo.CANCELADA_ANTICIPADA + "))";
		if (!conDesde) {
			return porEstado;
		}
		return "(" + porEstado + " OR (d.DTPRESTD = " + com.saa.rubros.EstadoCuotaPrestamo.PAGADA
			+ " AND d.DTPRFCVN >= :desde"
			+ " AND NVL(d.DTPRCPTL,0) + NVL(d.DTPRINTR,0) - NVL((SELECT SUM(NVL(g.PGPRCPPG,0) + NVL(g.PGPRINPG,0))"
			+ "     FROM CRD.PGPR g WHERE g.DTPRCDGO = d.DTPRCDGO AND NVL(g.PGPRANUL,0) = 0"
			+ (conCorte ? " AND (g.PGPRFCHA IS NULL OR g.PGPRFCHA <= :corte OR g.PGPRFCRG <= :corte)" : "")
			+ "), 0) > " + com.saa.ejb.crd.service.PrelacionCuotas.TOLERANCIA + "))";
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<DetallePrestamo> selectCuotasConSaldoPosibleOrdenadas(Long codigoPrestamo, java.time.LocalDate desde,
			LocalDateTime corte) throws Throwable {
		// Dos pasos: los códigos por SQL nativo (la subconsulta de pagos) y las entidades por JPQL, sin mapear una
		// entidad desde una consulta nativa.
		Query nativa = em.createNativeQuery("SELECT d.DTPRCDGO FROM CRD.DTPR d WHERE d.PRSTCDGO = :codigoPrestamo AND "
			+ saldoPosibleSql(desde != null, desde != null && corte != null) + " ORDER BY d.DTPRNMCT");
		nativa.setParameter("codigoPrestamo", codigoPrestamo);
		if (desde != null) {
			nativa.setParameter("desde", java.sql.Timestamp.valueOf(desde.atStartOfDay()));
			if (corte != null) {
				nativa.setParameter("corte", java.sql.Timestamp.valueOf(corte));
			}
		}
		List<Object> codigos = nativa.getResultList();
		List<DetallePrestamo> resultado = new ArrayList<>();
		if (codigos == null || codigos.isEmpty()) {
			return resultado;
		}
		List<Long> ids = new ArrayList<>();
		for (Object c : codigos) {
			ids.add(((Number) c).longValue());
		}
		final int bloque = 900;
		for (int i = 0; i < ids.size(); i += bloque) {
			Query query = em.createQuery("SELECT d FROM DetallePrestamo d WHERE d.codigo IN :ids ORDER BY d.numeroCuota ASC");
			query.setParameter("ids", ids.subList(i, Math.min(i + bloque, ids.size())));
			resultado.addAll(query.getResultList());
		}
		resultado.sort(java.util.Comparator.comparing(DetallePrestamo::getNumeroCuota,
			java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())));
		return resultado;
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<Object[]> selectControlPrelacionAlCorte(java.time.LocalDate desde, java.time.LocalDate corte)
			throws Throwable {
		return selectControlPrelacionAlCorte(desde, corte, null);
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<Object[]> selectControlPrelacionAlCorte(java.time.LocalDate desde, java.time.LocalDate corte, Long idPrestamo)
			throws Throwable {
		if (idPrestamo != null) {
			em.flush();
		}
		System.out.println("DetallePrestamoDaoServiceImpl.selectControlPrelacionAlCorte - desde " + desde + " corte " + corte + (idPrestamo != null ? " préstamo " + idPrestamo : ""));
		// Misma definición que cuadreSuper/03-trabajo/cambios-saa/c33-cuota-parcial/sql/12-control-al-corte.sql.
		String exento = "(NVL(g.PGPRTPOO,'-') IN (" + com.saa.ejb.crd.service.PrelacionCuotas.TIPOS_EXENTOS_SQL + ")"
			+ " OR NVL(g.PGPRSLOT,0) > " + com.saa.ejb.crd.service.PrelacionCuotas.TOLERANCIA
			// ANCLA anterior al arranque (orden de Delta): :arranque es SIEMPRE PrelacionCuotas.desde(), no :desde (que con
			// desde nulo vale corte+1 y eximiría un ANCLA de cualquier fecha).
			+ " OR (UPPER(TRIM(NVL(g.PGPRTPOO,'-'))) = '" + com.saa.ejb.crd.service.PrelacionCuotas.TIPO_ANCLA + "'"
			+ " AND g.PGPRFCHA < :arranque))";
		Query query = em.createNativeQuery(
			" WITH pg AS ("
			+ "   SELECT g.DTPRCDGO, SUM(NVL(g.PGPRCPPG,0) + NVL(g.PGPRINPG,0)) nuc,"
			+ "          SUM(NVL(g.PGPRCPPG,0)) cap, SUM(NVL(g.PGPRINPG,0)) intr,"
			+ "          SUM(CASE WHEN " + exento + " THEN 0 ELSE NVL(g.PGPRCPPG,0) + NVL(g.PGPRINPG,0) END) nne,"
			+ "          SUM(CASE WHEN " + exento + " THEN 1 ELSE 0 END) nex"
			+ "   FROM CRD.PGPR g WHERE NVL(g.PGPRANUL,0) = 0 AND (g.PGPRFCHA IS NULL OR g.PGPRFCHA < :corteSig OR g.PGPRFCRG < :corteSig)"
			+ (idPrestamo != null ? " AND g.DTPRCDGO IN (SELECT x.DTPRCDGO FROM CRD.DTPR x WHERE x.PRSTCDGO = :idPrestamo)" : "")
			+ "   GROUP BY g.DTPRCDGO),"
			+ " c AS ("
			+ "   SELECT d.PRSTCDGO, p.PRSTIDAS, p.PRSTIDST, d.DTPRNMCT, d.DTPRESTD, d.DTPRFCVN,"
			+ "          NVL(d.DTPRCPTL,0) + NVL(d.DTPRINTR,0) - NVL(pg.nuc,0) nucleo, NVL(pg.nne,0) nne, NVL(pg.nex,0) nex,"
			+ "          GREATEST(ROUND(NVL(pg.cap,0) - NVL(d.DTPRCPTL,0),2),0)"
			+ "            + GREATEST(ROUND(NVL(pg.intr,0) - NVL(d.DTPRINTR,0),2),0) exceso"
			+ "   FROM CRD.DTPR d JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO LEFT JOIN pg ON pg.DTPRCDGO = d.DTPRCDGO"
			+ "   WHERE p.PRSTFCHA < :corteSig AND NVL(p.PRSTIDST,0) NOT IN ("
			+ com.saa.ejb.crd.service.ModoCorteCartera.ESTADOS_FUERA_DE_CARTERA + ", "
			+ com.saa.ejb.crd.service.ModoCorteCartera.ESTADOS_CANCELADOS + ")" + (idPrestamo != null ? " AND p.PRSTCDGO = :idPrestamo" : "") + "),"
			+ " a AS ("
			+ "   SELECT PRSTCDGO, MIN(DTPRNMCT) n0 FROM c"
			+ "   WHERE nucleo > " + com.saa.ejb.crd.service.PrelacionCuotas.TOLERANCIA
			+ "     AND ((DTPRESTD IS NULL OR DTPRESTD NOT IN (" + com.saa.rubros.EstadoCuotaPrestamo.PAGADA + ", "
			+ com.saa.rubros.EstadoCuotaPrestamo.CANCELADA_ANTICIPADA + "))"
			+ "          OR (DTPRESTD = " + com.saa.rubros.EstadoCuotaPrestamo.PAGADA + " AND DTPRFCVN >= :desde))"
			+ "   GROUP BY PRSTCDGO)"
			+ " SELECT a.PRSTCDGO, MAX(c0.PRSTIDAS), MAX(c0.PRSTIDST), a.n0, ROUND(MAX(c0.nucleo),2),"
			+ "        MIN(c.DTPRNMCT), COUNT(*), ROUND(SUM(c.nne),2), '" + com.saa.ejb.crd.service.PrelacionCuotas.Rotura.PRELACION + "'"
			+ " FROM a JOIN c c0 ON c0.PRSTCDGO = a.PRSTCDGO AND c0.DTPRNMCT = a.n0"
			+ "        JOIN c ON c.PRSTCDGO = a.PRSTCDGO AND c.DTPRNMCT > a.n0"
			+ "              AND c.nne > " + com.saa.ejb.crd.service.PrelacionCuotas.TOLERANCIA
			+ " GROUP BY a.PRSTCDGO, a.n0"
			// (b) cuota pagada de más al corte (capital o interés), con algún pago no exento que se pueda mover.
			+ " UNION ALL"
			+ " SELECT c.PRSTCDGO, MAX(c.PRSTIDAS), MAX(c.PRSTIDST), MIN(c.DTPRNMCT), ROUND(SUM(c.exceso),2),"
			+ "        NULL, COUNT(*), ROUND(SUM(c.exceso),2), '" + com.saa.ejb.crd.service.PrelacionCuotas.Rotura.SOBREIMPUTADA + "'"
			+ " FROM c WHERE c.DTPRFCVN >= :desde AND c.exceso > " + com.saa.ejb.crd.service.PrelacionCuotas.TOLERANCIA
			+ "   AND c.nne > " + com.saa.ejb.crd.service.PrelacionCuotas.TOLERANCIA + " AND c.nex = 0"
			+ " GROUP BY c.PRSTCDGO"
			+ " ORDER BY 1, 9");
		query.setParameter("corteSig", java.sql.Timestamp.valueOf(corte.plusDays(1).atStartOfDay()));
		query.setParameter("desde", java.sql.Timestamp.valueOf((desde != null ? desde : corte.plusDays(1)).atStartOfDay()));
		query.setParameter("arranque", java.sql.Timestamp.valueOf(com.saa.ejb.crd.service.PrelacionCuotas.desde().atStartOfDay()));
		if (idPrestamo != null) {
			query.setParameter("idPrestamo", idPrestamo);
		}
		List<Object[]> filas = query.getResultList();
		List<Object[]> resultado = new ArrayList<>();
		for (Object[] f : filas) {
			resultado.add(new Object[] { aLongC33(f[0]), aLongC33(f[1]), aLongC33(f[2]), aLongC33(f[3]), aDoubleC33(f[4]),
				aLongC33(f[5]), aLongC33(f[6]), aDoubleC33(f[7]), f[8] != null ? f[8].toString().trim() : null });
		}
		System.out.println("  Préstamos con la prelación rota al " + corte + ": " + resultado.size());
		return resultado;
	}

	private static Long aLongC33(Object o) {
		return o == null ? null : ((Number) o).longValue();
	}

	private static Double aDoubleC33(Object o) {
		return o == null ? null : ((Number) o).doubleValue();
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<Object[]> selectDatosSaldoCuotasPendientes(List<Long> codigosPrestamo) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectDatosSaldoCuotasPendientes - préstamos solicitados: "
				+ (codigosPrestamo != null ? codigosPrestamo.size() : 0));

		if (codigosPrestamo == null || codigosPrestamo.isEmpty()) {
			return new ArrayList<>();
		}

		// A propósito NO absorbe errores de BD en una lista vacía, a diferencia de
		// selectCuotasPendientesByPrestamoOrdenadas: acá una sola consulta cubre TODO el lote
		// de calcularSaldosEnLote, así que una falla acá es una falla real del lote entero
		// (500 legítimo), no la fila mala de un bucle que no debe abortar el resto.
		//
		// Proyección ESCALAR a propósito: "SELECT d" instanciaba DetallePrestamo, y su
		// @ManyToOne d.prestamo es EAGER (default de JPA) y arrastra en cascada Entidad,
		// Producto, Filial, MotivoPrestamo y los EAGER de Entidad — Hibernate hidrataba el
		// grafo completo de cada cuota. "d.prestamo.codigo" en JPQL usa la FK directa, sin
		// join ni hidratación.
		String jpql = "SELECT d.prestamo.codigo, d.codigo, d.desgravamen, d.mora, d.interesVencido, " +
					 "       d.interes, d.capital, d.valorSeguroIncendio, d.total, d.fechaVencimiento " +
					 "FROM DetallePrestamo d " +
					 "WHERE d.prestamo.codigo IN :codigos " +
					 "AND (d.estado IS NULL OR d.estado NOT IN (:estadoPagada, :estadoCanceladaAnticipada)) " +
					 "ORDER BY d.prestamo.codigo, d.numeroCuota ASC";

		// Fragmentado en bloques de 900: Oracle limita IN (...) a 1000 elementos (ORA-01795).
		final int TAMANIO_BLOQUE = 900;
		List<Object[]> resultados = new ArrayList<>();
		for (int inicio = 0; inicio < codigosPrestamo.size(); inicio += TAMANIO_BLOQUE) {
			List<Long> bloque = codigosPrestamo.subList(inicio,
					Math.min(inicio + TAMANIO_BLOQUE, codigosPrestamo.size()));

			Query query = em.createQuery(jpql);
			query.setParameter("codigos", bloque);
			query.setParameter("estadoPagada", (long) com.saa.rubros.EstadoCuotaPrestamo.PAGADA);
			query.setParameter("estadoCanceladaAnticipada", (long) com.saa.rubros.EstadoCuotaPrestamo.CANCELADA_ANTICIPADA);

			resultados.addAll(query.getResultList());
		}

		System.out.println("  Cuotas pendientes encontradas: " + resultados.size());
		return resultados;
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<Object[]> selectCapitalCuotasByPrestamos(List<Long> codigosPrestamo) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectCapitalCuotasByPrestamos - préstamos solicitados: "
				+ (codigosPrestamo != null ? codigosPrestamo.size() : 0));

		if (codigosPrestamo == null || codigosPrestamo.isEmpty()) {
			return new ArrayList<>();
		}

		// SUM AGRUPADO en la base a propósito: una fila por préstamo, no una por cuota — mismo
		// requisito de rendimiento del resto de este endpoint. Trae las DOS sumas de una vez
		// (capital liquidado y capital total) para no duplicar la consulta: el llamador decide
		// cuál usar según el estado del PRÉSTAMO (no de la cuota) — ver javadoc de la interfaz.
		// Mismas constantes de estado que selectCuotasPendientesByPrestamoOrdenadas (PAGADA,
		// CANCELADA_ANTICIPADA), acá con IN en vez de NOT IN: son las complementarias exactas.
		String jpql = "SELECT d.prestamo.codigo, " +
					 "       SUM(CASE WHEN d.estado IN (:estadoPagada, :estadoCanceladaAnticipada) " +
					 "                THEN d.capital ELSE 0 END), " +
					 "       SUM(d.capital) " +
					 "FROM DetallePrestamo d " +
					 "WHERE d.prestamo.codigo IN :codigos " +
					 "GROUP BY d.prestamo.codigo";

		// Fragmentado en bloques de 900: Oracle limita IN (...) a 1000 elementos (ORA-01795).
		final int TAMANIO_BLOQUE = 900;
		List<Object[]> resultados = new ArrayList<>();
		for (int inicio = 0; inicio < codigosPrestamo.size(); inicio += TAMANIO_BLOQUE) {
			List<Long> bloque = codigosPrestamo.subList(inicio,
					Math.min(inicio + TAMANIO_BLOQUE, codigosPrestamo.size()));

			Query query = em.createQuery(jpql);
			query.setParameter("codigos", bloque);
			query.setParameter("estadoPagada", (long) com.saa.rubros.EstadoCuotaPrestamo.PAGADA);
			query.setParameter("estadoCanceladaAnticipada", (long) com.saa.rubros.EstadoCuotaPrestamo.CANCELADA_ANTICIPADA);

			resultados.addAll(query.getResultList());
		}

		System.out.println("  Préstamos con cuotas: " + resultados.size());
		return resultados;
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<DetallePrestamo> selectCuotasByPrestamoDesdeNumero(Long codigoPrestamo, Double numeroCuotaExclusivo) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectCuotasByPrestamoDesdeNumero - Préstamo: " + codigoPrestamo
			+ " - desde (exclusivo): " + numeroCuotaExclusivo);

		try {
			String jpql = "SELECT d FROM DetallePrestamo d " +
						 "WHERE d.prestamo.codigo = :codigoPrestamo " +
						 "AND d.numeroCuota > :numeroCuotaExclusivo " +
						 "ORDER BY d.numeroCuota ASC";

			Query query = em.createQuery(jpql);
			query.setParameter("codigoPrestamo", codigoPrestamo);
			query.setParameter("numeroCuotaExclusivo", numeroCuotaExclusivo);

			List<DetallePrestamo> resultados = query.getResultList();
			System.out.println("  Cuotas encontradas: " + (resultados != null ? resultados.size() : 0));
			return resultados;

		} catch (Exception e) {
			System.err.println("Error en selectCuotasByPrestamoDesdeNumero: " + e.getMessage());
			e.printStackTrace();
			// NO lanzar excepción - retornar lista vacía para no detener el proceso
			return new ArrayList<>();
		}
	}

	@Override
	public DetallePrestamo selectUltimaCuotaPagada(Long codigoPrestamo) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectUltimaCuotaPagada - Préstamo: " + codigoPrestamo);

		try {
			String jpql = "SELECT d FROM DetallePrestamo d " +
						 "WHERE d.prestamo.codigo = :codigoPrestamo " +
						 "AND d.estado = :estadoPagada " +
						 "ORDER BY d.numeroCuota DESC";

			Query query = em.createQuery(jpql);
			query.setParameter("codigoPrestamo", codigoPrestamo);
			query.setParameter("estadoPagada", (long) com.saa.rubros.EstadoCuotaPrestamo.PAGADA);
			query.setMaxResults(1);

			@SuppressWarnings("unchecked")
			List<DetallePrestamo> resultados = query.getResultList();
			System.out.println("  Última cuota pagada: " + (resultados.isEmpty() ? "Ninguna"
				: "Cuota #" + resultados.get(0).getNumeroCuota()));
			return resultados.isEmpty() ? null : resultados.get(0);

		} catch (Exception e) {
			System.err.println("Error en selectUltimaCuotaPagada: " + e.getMessage());
			e.printStackTrace();
			// NO lanzar excepción - retornar null para no detener el proceso
			return null;
		}
	}

	@Override
	public List<DetallePrestamo> selectCuotasExigibles(Long codigoPrestamo, LocalDateTime fechaCorte) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectCuotasExigibles - Préstamo: " + codigoPrestamo
			+ " - corte: " + fechaCorte);

		try {
			// C33c (D-141 (5), 22-nov-2026): exigible por SALDO REAL, no por estado. Son las cuotas con saldo posible de C33
			// (punto 1: pendientes por estado, más las PAGADAS (4) desde el arranque cuyo capital + interés no cubren sus
			// pagos vigentes), las mismas de selectCuotasPendientesByPrestamoOrdenadas, con vencimiento <= fechaCorte.
			// Antes (JPQL con DTPRESTD NOT IN (4, 7)) una marca 4 vencida con saldo quedaba entre las futuras de la
			// precancelación: se cobraba solo su capital y se condonaba el resto. La 7 y la 4 anterior al arranque siguen
			// fuera. Los pagos se miden sin corte, como los mide calcularPrecancelacion: exigibles y futuras salen de la
			// misma lista y no se solapan.
			List<DetallePrestamo> conSaldo = selectCuotasConSaldoPosibleOrdenadas(codigoPrestamo,
				com.saa.ejb.crd.service.PrelacionCuotas.desde(), null);
			List<DetallePrestamo> resultados = com.saa.ejb.crd.service.PrelacionCuotas.vencidasAlCorte(conSaldo, fechaCorte);
			System.out.println("  Cuotas exigibles encontradas: " + resultados.size());
			return resultados;

		} catch (Throwable e) {
			System.err.println("Error en selectCuotasExigibles: " + e.getMessage());
			e.printStackTrace();
			// NO lanzar excepción - retornar lista vacía para no detener el proceso
			return new ArrayList<>();
		}
	}

	// ========================================================================
	// PROCESO DIARIO DE INTERÉS DE MORA
	// ========================================================================

	@SuppressWarnings("unchecked")
	@Override
	public List<Long> selectPrestamosConCuotasVencidas(LocalDateTime fechaCorte) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectPrestamosConCuotasVencidas - corte: " + fechaCorte);

		try {
			// Cuota pendiente con vencimiento anterior al corte, en préstamos
			// VIGENTE(2), EN_MORA(11) o DE_PLAZO_VENCIDO(8).
			//
			// DE_PLAZO_VENCIDO(8) VUELVE a entrar (D6/D10, API-PASE-A-PLAZO-VENCIDO.md §10,
			// 2026-09-30): el usuario decidió que un préstamo en 8 SIGUE generando mora — se
			// revisa recién cuando se cobra por la vía legal. Entre el 2026-08-14 y el
			// 2026-08-24 el 8 ya había estado incluido y fue un defecto (ver
			// PROCESO-DIARIO-INTERES-MORA.md §11): el proceso reclasificaba a EN_MORA(11) todo
			// préstamo del universo con cuotas vencidas, y TODOS los que estaban en 8 entraban
			// por ahí. La corrección de esta vuelta NO es la misma receta: el 8 entra al
			// universo (esta consulta), pero `ProcesoMoraPrestamoServiceImpl.calcularMoraPrestamo`
			// ya no cambia el estado del préstamo cuando es 8 — sólo le calcula y persiste la
			// mora a sus cuotas. Los dos niveles quedan separados a propósito.
			String jpql = "SELECT DISTINCT d.prestamo.codigo FROM DetallePrestamo d " +
						 "WHERE (d.estado IS NULL OR d.estado NOT IN (:estadoPagada, :estadoCanceladaAnticipada)) " +
						 "AND d.fechaVencimiento < :fechaCorte " +
						 "AND d.prestamo.idEstado IN (:vigente, :deplazoVencido, :enMora) " +
						 "ORDER BY d.prestamo.codigo ASC";

			Query query = em.createQuery(jpql);
			query.setParameter("estadoPagada", (long) com.saa.rubros.EstadoCuotaPrestamo.PAGADA);
			query.setParameter("estadoCanceladaAnticipada", (long) com.saa.rubros.EstadoCuotaPrestamo.CANCELADA_ANTICIPADA);
			query.setParameter("fechaCorte", fechaCorte);
			query.setParameter("vigente", (long) com.saa.rubros.EstadoPrestamo.VIGENTE);
			query.setParameter("deplazoVencido", (long) com.saa.rubros.EstadoPrestamo.DE_PLAZO_VENCIDO);
			query.setParameter("enMora", (long) com.saa.rubros.EstadoPrestamo.EN_MORA);

			List<Long> resultados = query.getResultList();
			System.out.println("  Préstamos con cuotas vencidas: " + (resultados != null ? resultados.size() : 0));
			return resultados;

		} catch (Exception e) {
			System.err.println("Error en selectPrestamosConCuotasVencidas: " + e.getMessage());
			e.printStackTrace();
			// NO lanzar excepción - retornar lista vacía para no detener el proceso
			return new ArrayList<>();
		}
	}


	@Override
	public long contarCuotasEnMora(Long codigoPrestamo, LocalDateTime fechaCorte) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.contarCuotasEnMora - Préstamo: " + codigoPrestamo
			+ " - corte: " + fechaCorte);
		Query query = em.createQuery("SELECT COUNT(d) FROM DetallePrestamo d "
			+ "WHERE d.prestamo.codigo = :codigoPrestamo "
			+ "AND (d.estado IS NULL OR d.estado NOT IN (:pagada, :canceladaAnticipada, :anulada)) "
			+ "AND d.fechaVencimiento < :fechaCorte");
		query.setParameter("codigoPrestamo", codigoPrestamo);
		query.setParameter("pagada", (long) com.saa.rubros.EstadoCuotaPrestamo.PAGADA);
		query.setParameter("canceladaAnticipada", (long) com.saa.rubros.EstadoCuotaPrestamo.CANCELADA_ANTICIPADA);
		query.setParameter("anulada", (long) com.saa.rubros.EstadoCuotaPrestamo.ANULADA);
		query.setParameter("fechaCorte", fechaCorte);
		return ((Number) query.getSingleResult()).longValue();
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<DetallePrestamo> selectCuotasVencidasByPrestamo(Long codigoPrestamo, LocalDateTime fechaCorte)
			throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectCuotasVencidasByPrestamo - Préstamo: "
			+ codigoPrestamo + " - corte: " + fechaCorte);

		try {
			String jpql = "SELECT d FROM DetallePrestamo d " +
						 "WHERE d.prestamo.codigo = :codigoPrestamo " +
						 "AND (d.estado IS NULL OR d.estado NOT IN (:estadoPagada, :estadoCanceladaAnticipada)) " +
						 "AND d.fechaVencimiento < :fechaCorte " +
						 "ORDER BY d.numeroCuota ASC";

			Query query = em.createQuery(jpql);
			query.setParameter("codigoPrestamo", codigoPrestamo);
			query.setParameter("estadoPagada", (long) com.saa.rubros.EstadoCuotaPrestamo.PAGADA);
			query.setParameter("estadoCanceladaAnticipada", (long) com.saa.rubros.EstadoCuotaPrestamo.CANCELADA_ANTICIPADA);
			query.setParameter("fechaCorte", fechaCorte);

			List<DetallePrestamo> resultados = query.getResultList();
			System.out.println("  Cuotas vencidas encontradas: " + (resultados != null ? resultados.size() : 0));
			return resultados;

		} catch (Exception e) {
			System.err.println("Error en selectCuotasVencidasByPrestamo: " + e.getMessage());
			e.printStackTrace();
			// NO lanzar excepción - retornar lista vacía para no detener el proceso
			return new ArrayList<>();
		}
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<Long> selectPrestamosConMoraNoVencidaAlCorte(LocalDateTime fechaCorte) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectPrestamosConMoraNoVencidaAlCorte - corte: " + fechaCorte);
		try {
			String jpql = "SELECT DISTINCT d.prestamo.codigo FROM DetallePrestamo d " +
						 "WHERE (d.estado IS NULL OR d.estado NOT IN (:estadoPagada, :estadoCanceladaAnticipada)) " +
						 "AND d.fechaVencimiento >= :fechaCorte " +
						 "AND (d.mora > 0 OR d.estado = :estadoEnMora) " +
						 "AND d.prestamo.idEstado IN (:vigente, :deplazoVencido, :enMora) " +
						 "ORDER BY d.prestamo.codigo ASC";
			Query query = em.createQuery(jpql);
			query.setParameter("estadoPagada", (long) com.saa.rubros.EstadoCuotaPrestamo.PAGADA);
			query.setParameter("estadoCanceladaAnticipada", (long) com.saa.rubros.EstadoCuotaPrestamo.CANCELADA_ANTICIPADA);
			query.setParameter("estadoEnMora", (long) com.saa.rubros.EstadoCuotaPrestamo.EN_MORA);
			query.setParameter("fechaCorte", fechaCorte);
			query.setParameter("vigente", (long) com.saa.rubros.EstadoPrestamo.VIGENTE);
			query.setParameter("deplazoVencido", (long) com.saa.rubros.EstadoPrestamo.DE_PLAZO_VENCIDO);
			query.setParameter("enMora", (long) com.saa.rubros.EstadoPrestamo.EN_MORA);
			List<Long> resultados = query.getResultList();
			System.out.println("  Préstamos con mora en cuotas aún no vencidas al corte: "
				+ (resultados != null ? resultados.size() : 0));
			return resultados;
		} catch (Exception e) {
			System.err.println("Error en selectPrestamosConMoraNoVencidaAlCorte: " + e.getMessage());
			e.printStackTrace();
			// NO lanzar excepción - retornar lista vacía para no detener el proceso
			return new ArrayList<>();
		}
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<DetallePrestamo> selectCuotasNoVencidasConMoraByPrestamo(Long codigoPrestamo, LocalDateTime fechaCorte)
			throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectCuotasNoVencidasConMoraByPrestamo - Préstamo: "
			+ codigoPrestamo + " - corte: " + fechaCorte);
		try {
			String jpql = "SELECT d FROM DetallePrestamo d " +
						 "WHERE d.prestamo.codigo = :codigoPrestamo " +
						 "AND (d.estado IS NULL OR d.estado NOT IN (:estadoPagada, :estadoCanceladaAnticipada)) " +
						 "AND d.fechaVencimiento >= :fechaCorte " +
						 "AND (d.mora > 0 OR d.estado = :estadoEnMora) " +
						 "ORDER BY d.numeroCuota ASC";
			Query query = em.createQuery(jpql);
			query.setParameter("codigoPrestamo", codigoPrestamo);
			query.setParameter("estadoPagada", (long) com.saa.rubros.EstadoCuotaPrestamo.PAGADA);
			query.setParameter("estadoCanceladaAnticipada", (long) com.saa.rubros.EstadoCuotaPrestamo.CANCELADA_ANTICIPADA);
			query.setParameter("estadoEnMora", (long) com.saa.rubros.EstadoCuotaPrestamo.EN_MORA);
			query.setParameter("fechaCorte", fechaCorte);
			return query.getResultList();
		} catch (Exception e) {
			System.err.println("Error en selectCuotasNoVencidasConMoraByPrestamo: " + e.getMessage());
			e.printStackTrace();
			// NO lanzar excepción - retornar lista vacía para no detener el proceso
			return new ArrayList<>();
		}
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<Long> selectPrestamosEnMoraSinCuotasVencidas(LocalDateTime fechaCorte) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectPrestamosEnMoraSinCuotasVencidas - corte: " + fechaCorte);

		try {
			// Préstamos marcados EN_MORA que ya no tienen ninguna cuota vencida impaga.
			// Se consulta sobre DetallePrestamo (no sobre Prestamo) para reutilizar el mismo
			// criterio de "cuota vencida" del resto del proceso.
			String jpql = "SELECT DISTINCT d.prestamo.codigo FROM DetallePrestamo d " +
						 "WHERE d.prestamo.idEstado = :enMora " +
						 "AND NOT EXISTS (" +
						 "   SELECT 1 FROM DetallePrestamo d2 " +
						 "   WHERE d2.prestamo.codigo = d.prestamo.codigo " +
						 "   AND (d2.estado IS NULL OR d2.estado NOT IN (:estadoPagada, :estadoCanceladaAnticipada)) " +
						 "   AND d2.fechaVencimiento < :fechaCorte" +
						 ") " +
						 "ORDER BY d.prestamo.codigo ASC";

			Query query = em.createQuery(jpql);
			query.setParameter("enMora", (long) com.saa.rubros.EstadoPrestamo.EN_MORA);
			query.setParameter("estadoPagada", (long) com.saa.rubros.EstadoCuotaPrestamo.PAGADA);
			query.setParameter("estadoCanceladaAnticipada", (long) com.saa.rubros.EstadoCuotaPrestamo.CANCELADA_ANTICIPADA);
			query.setParameter("fechaCorte", fechaCorte);

			List<Long> resultados = query.getResultList();
			System.out.println("  Préstamos EN_MORA a regularizar: " + (resultados != null ? resultados.size() : 0));
			return resultados;

		} catch (Exception e) {
			System.err.println("Error en selectPrestamosEnMoraSinCuotasVencidas: " + e.getMessage());
			e.printStackTrace();
			// NO lanzar excepción - retornar lista vacía para no detener el proceso
			return new ArrayList<>();
		}
	}

	@SuppressWarnings("unchecked")
	@Override
	public List<DetallePrestamo> selectByPrestamos(List<Long> codigosPrestamo) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectByPrestamos - prestamos solicitados: "
			+ (codigosPrestamo != null ? codigosPrestamo.size() : 0));

		if (codigosPrestamo == null || codigosPrestamo.isEmpty()) {
			return new ArrayList<>();
		}

		String jpql = "SELECT d FROM DetallePrestamo d " +
					 "WHERE d.prestamo.codigo IN :codigos " +
					 "ORDER BY d.prestamo.codigo ASC, d.numeroCuota ASC";

		// Fragmentado en bloques de 900: Oracle limita IN (...) a 1000 elementos (ORA-01795).
		final int TAMANIO_BLOQUE = 900;
		List<DetallePrestamo> resultados = new ArrayList<>();
		for (int inicio = 0; inicio < codigosPrestamo.size(); inicio += TAMANIO_BLOQUE) {
			List<Long> bloque = codigosPrestamo.subList(inicio,
					Math.min(inicio + TAMANIO_BLOQUE, codigosPrestamo.size()));

			Query query = em.createQuery(jpql);
			query.setParameter("codigos", bloque);
			resultados.addAll(query.getResultList());
		}

		System.out.println("  Cuotas encontradas: " + resultados.size());
		return resultados;
	}

	@Override
	public List<DetallePrestamo> selectByCodigos(List<Long> codigosCuota) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectByCodigos - cuotas solicitadas: "
			+ (codigosCuota != null ? codigosCuota.size() : 0));

		if (codigosCuota == null || codigosCuota.isEmpty()) {
			return new ArrayList<>();
		}

		String jpql = "SELECT d FROM DetallePrestamo d WHERE d.codigo IN :codigos";

		final int TAMANIO_BLOQUE = 900;
		List<DetallePrestamo> resultados = new ArrayList<>();
		for (int inicio = 0; inicio < codigosCuota.size(); inicio += TAMANIO_BLOQUE) {
			List<Long> bloque = codigosCuota.subList(inicio,
					Math.min(inicio + TAMANIO_BLOQUE, codigosCuota.size()));

			Query query = em.createQuery(jpql);
			query.setParameter("codigos", bloque);
			resultados.addAll(query.getResultList());
		}

		System.out.println("  Cuotas encontradas: " + resultados.size() + " de " + codigosCuota.size()
			+ " solicitadas");
		return resultados;
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<DetallePrestamo> selectCuotasProvisionables(java.time.LocalDateTime corte) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectCuotasProvisionables - corte: " + corte);
		Query query = em.createQuery(
			" select d from DetallePrestamo d " +
			" join fetch d.prestamo " +
			" left join fetch d.prestamo.producto " +
			" left join fetch d.prestamo.producto.tipoPrestamo " +
			" where d.prestamo.idEstado in (" + com.saa.rubros.EstadoPrestamo.VIGENTE + ", "
				+ com.saa.rubros.EstadoPrestamo.DE_PLAZO_VENCIDO + ", "
				+ com.saa.rubros.EstadoPrestamo.EN_MORA + ") " +
			"   and (d.estado is null or d.estado not in ("
				+ com.saa.rubros.EstadoCuotaPrestamo.PAGADA + ", "
				+ com.saa.rubros.EstadoCuotaPrestamo.CANCELADA_ANTICIPADA + ")) " +
			"   and d.fechaVencimiento <= :corte "
		);
		query.setParameter("corte", corte);
		List<DetallePrestamo> resultado = query.getResultList();
		System.out.println("  Cuotas provisionables encontradas: " + resultado.size());
		return resultado;
	}

	@Override
	@SuppressWarnings("unchecked")
	public List<DetallePrestamo> selectCuotasProvisionablesAlCorte(java.time.LocalDate corte) throws Throwable {
		System.out.println("DetallePrestamoDaoServiceImpl.selectCuotasProvisionablesAlCorte - corte: " + corte);
		java.time.LocalDateTime corteSig = corte.plusDays(1).atStartOfDay();
		Query query = em.createQuery(
			" select d from DetallePrestamo d " +
			" join fetch d.prestamo " +
			" left join fetch d.prestamo.producto " +
			" left join fetch d.prestamo.producto.tipoPrestamo " +
			" where d.prestamo.fecha < :corteSig " +
			"   and coalesce(d.prestamo.idEstado, 0) not in (" + com.saa.ejb.crd.service.ModoCorteCartera.ESTADOS_FUERA_DE_CARTERA + ") " +
			"   and not (coalesce(d.estado, 0) in ("
				+ com.saa.rubros.EstadoCuotaPrestamo.PAGADA + ", "
				+ com.saa.rubros.EstadoCuotaPrestamo.CANCELADA_ANTICIPADA + ") " +
			"            and d.fechaPagado is not null and d.fechaPagado < :corteSig) " +
			"   and d.fechaVencimiento < :corteSig " +
			// C23: mismo universo que el cierre (ModoCorteCartera.CANCELADO_TERMINADO_AL_CORTE_SQL): un
			// préstamo cancelado cuenta hasta su última cuota PAGADA, si no le quedan cuotas pendientes.
			"   and not (coalesce(d.prestamo.idEstado, 0) in (" + com.saa.ejb.crd.service.ModoCorteCartera.ESTADOS_CANCELADOS + ") " +
			"            and not exists (select cx from DetallePrestamo cx where cx.prestamo = d.prestamo " +
			"                            and coalesce(cx.estado, 0) not in ("
				+ com.saa.rubros.EstadoCuotaPrestamo.PAGADA + ", "
				+ com.saa.rubros.EstadoCuotaPrestamo.CANCELADA_ANTICIPADA + ", "
				+ com.saa.rubros.EstadoCuotaPrestamo.ANULADA + ")) " +
			"            and not exists (select cy from DetallePrestamo cy where cy.prestamo = d.prestamo " +
			"                            and cy.estado = " + com.saa.rubros.EstadoCuotaPrestamo.PAGADA +
			"                            and cy.fechaPagado >= :corte) " +
			// C27-C: ni si tiene un pago vigente posterior al corte (acuerdo de condonación, …).
			"            and not exists (select cz from PagoPrestamo cz where cz.prestamo = d.prestamo " +
			"                            and coalesce(cz.anulado, 0) = 0 and cz.fecha >= :corteSig and coalesce(cz.fechaRegistro, cz.fecha) >= :corteSig)) "
		);
		query.setParameter("corteSig", corteSig);
		query.setParameter("corte", corte.atStartOfDay());
		List<DetallePrestamo> resultado = query.getResultList();
		System.out.println("  Cuotas provisionables al corte encontradas: " + resultado.size());
		return resultado;
	}

}
