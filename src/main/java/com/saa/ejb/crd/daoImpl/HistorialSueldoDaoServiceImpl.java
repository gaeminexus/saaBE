package com.saa.ejb.crd.daoImpl;

import java.util.ArrayList;
import java.util.List;

import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.crd.dao.HistorialSueldoDaoService;
import com.saa.model.crd.HistorialSueldo;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

@Stateless
public class HistorialSueldoDaoServiceImpl extends EntityDaoImpl<HistorialSueldo> implements HistorialSueldoDaoService{

	// Inicializa persistence context
	@PersistenceContext
	EntityManager em;

	/**
	 * Busca todos los registros de HistorialSueldo para una entidad específica
	 * Retorna registros con estado = 99 (ACTIVO para HistorialSueldo)
	 * 
	 * @param codigoEntidad Código de la entidad
	 * @return Lista de HistorialSueldo encontrados (vacía si hay error o no se encuentran)
	 */
	@Override
	@SuppressWarnings("unchecked")
	public List<HistorialSueldo> selectByEntidad(Long codigoEntidad) {
		System.out.println("HistorialSueldoDaoService.selectByEntidad - Entidad: " + codigoEntidad);
		
		try {
			Query query = em.createQuery(
				"SELECT h " +
				"FROM HistorialSueldo h " +
				"WHERE h.entidad.codigo = :codigoEntidad " +
				"  AND h.estado = 99 " +
				"ORDER BY h.fechaIngreso DESC"
			);
			query.setParameter("codigoEntidad", codigoEntidad);
			
			List<HistorialSueldo> resultados = query.getResultList();
			System.out.println("  Registros encontrados: " + resultados.size());
			
			return resultados;
			
		} catch (Exception e) {
			System.err.println("ERROR en selectByEntidad: " + e.getMessage());
			e.printStackTrace();
			// Retornar lista vacía en lugar de lanzar excepción
			return new ArrayList<>();
		}
	}

	/**
	 * Busca el registro de HistorialSueldo activo (estado 99) para una entidad
	 * ✅ CRÍTICO: Estado 99 indica el registro vigente con los montos actuales de aportes
	 */
	@Override
	public java.util.Map<Long, HistorialSueldo> selectActivosPorEntidades(java.util.List<Long> codigosEntidad) throws Throwable {
		java.util.Map<Long, HistorialSueldo> resultado = new java.util.HashMap<>();
		if (codigosEntidad == null || codigosEntidad.isEmpty()) {
			return resultado;
		}
		for (int i = 0; i < codigosEntidad.size(); i += 900) {
			java.util.List<Long> bloque = codigosEntidad.subList(i, Math.min(i + 900, codigosEntidad.size()));
			@SuppressWarnings("unchecked")
			java.util.List<HistorialSueldo> filas = em.createQuery("SELECT h FROM HistorialSueldo h WHERE h.entidad.codigo IN :ids AND h.estado = 99 "
				+ "ORDER BY h.entidad.codigo, h.fechaIngreso DESC").setParameter("ids", bloque).getResultList();
			for (HistorialSueldo h : filas) {
				// la primera fila de cada entidad es la mas reciente (igual que setMaxResults(1) de la consulta por entidad)
				resultado.putIfAbsent(h.getEntidad().getCodigo(), h);
			}
		}
		return resultado;
	}

	@Override
	public HistorialSueldo selectByEntidadYEstadoActivo(Long codigoEntidad) throws Throwable {
		System.out.println("HistorialSueldoDaoService.selectByEntidadYEstadoActivo - Entidad: " + codigoEntidad);
		
		try {
			Query query = em.createQuery(
				"SELECT h " +
				"FROM HistorialSueldo h " +
				"WHERE h.entidad.codigo = :codigoEntidad " +
				"  AND h.estado = 99 " +
				"ORDER BY h.fechaIngreso DESC"
			);
			query.setParameter("codigoEntidad", codigoEntidad);
			query.setMaxResults(1); // Solo necesitamos el más reciente
			
			@SuppressWarnings("unchecked")
			List<HistorialSueldo> resultados = query.getResultList();
			
			if (resultados != null && !resultados.isEmpty()) {
				HistorialSueldo registro = resultados.get(0);
				System.out.println("  ✅ Registro encontrado - Jubilación: $" + registro.getMontoJubilacion() + 
				                   ", Cesantía: $" + registro.getMontoCesantia());
				return registro;
			}
			
			System.out.println("  ⚠️ No se encontró registro con estado 99");
			return null;
			
		} catch (Exception e) {
			System.err.println("ERROR en selectByEntidadYEstadoActivo: " + e.getMessage());
			e.printStackTrace();
			throw e;
		}
	}

	/**
	 * G42 — Aporte Personal: SUM(montoCesantia + montoJubilacion) agrupado por entidad,
	 * solo registros con estado = 99 (vigente activo).
	 * Retorna Object[]{Long codigoEntidad, Double suma}
	 */
	@Override
	@SuppressWarnings("unchecked")
	public List<Object[]> selectSumaAportePersonalPorEntidad(java.time.LocalDateTime fechaCorte) throws Throwable {
		System.out.println("HistorialSueldoDaoServiceImpl.selectSumaAportePersonalPorEntidad (sin filtro fecha)");
		Query query = em.createQuery(
			" select   h.entidad.codigo, sum(coalesce(h.montoCesantia, 0) + coalesce(h.montoJubilacion, 0)) " +
			" from     HistorialSueldo h " +
			" where    h.estado = 99 " +
			"   and    exists (select 1 from Entidad e where e.codigo = h.entidad.codigo and e.numeroIdentificacion <> '0') " +
			" group by h.entidad.codigo "
		);
		return query.getResultList();
	}

}
