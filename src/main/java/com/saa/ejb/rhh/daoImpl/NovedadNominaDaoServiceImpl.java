package com.saa.ejb.rhh.daoImpl;

import java.util.List;

import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.rhh.dao.NovedadNominaDaoService;
import com.saa.model.rhh.NovedadNomina;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

/**
 * @author GaemiSoft.
 * Implementacion NovedadNominaDaoService.
 */
@Stateless
public class NovedadNominaDaoServiceImpl extends EntityDaoImpl<NovedadNomina> implements NovedadNominaDaoService {

	//Inicializa persistence context
	@PersistenceContext
	EntityManager em;

	/* (non-Javadoc)
	 * @see com.saa.ejb.rhh.dao.NovedadNominaDaoService#obtieneCampos()
	 */
	public String[] obtieneCampos() {
		System.out.println("Ingresa al metodo (campos) NovedadNomina");
		return new String[]{"codigo",
							"periodoNomina",
							"empleado",
							"conceptoNomina",
							"cantidad",
							"valor",
							"descripcion",
							"aprobada",
							"usuarioAprueba",
							"fechaAprobacion",
							"estado",
							"fechaRegistro",
							"usuarioRegistro"};
	}


	/* (non-Javadoc)
	 * @see com.saa.ejb.rhh.dao.NovedadNominaDaoService#selectAprobadas(java.lang.Long, java.lang.Long)
	 */
	@SuppressWarnings("unchecked")
	@Override
	public List<NovedadNomina> selectAprobadas(Long idPeriodo, Long idEmpleado) throws Throwable {
		System.out.println("Ingresa al metodo selectAprobadas de NovedadNomina, periodo: " + idPeriodo
				+ ", empleado: " + idEmpleado);
		Query query = em.createQuery(" select   t "
				+ " from     NovedadNomina t "
				+ " where    t.periodoNomina.codigo = :idPeriodo "
				+ "          and t.empleado.codigo = :idEmpleado "
				+ "          and t.aprobada = 'S' "
				+ "          and t.estado = 1 "
				+ " order by t.conceptoNomina.orden ");
		query.setParameter("idPeriodo", idPeriodo);
		query.setParameter("idEmpleado", idEmpleado);
		return query.getResultList();
	}

	/* (non-Javadoc)
	 * @see com.saa.ejb.rhh.dao.NovedadNominaDaoService#sumaCantidadAprobada(java.lang.Long, java.lang.Long, java.lang.Long)
	 */
	@Override
	public Double sumaCantidadAprobada(Long idPeriodo, Long idEmpleado, Long idConcepto) throws Throwable {
		Query query = em.createQuery(" select   coalesce(sum(t.cantidad), 0) "
				+ " from     NovedadNomina t "
				+ " where    t.periodoNomina.codigo = :idPeriodo "
				+ "          and t.empleado.codigo = :idEmpleado "
				+ "          and t.conceptoNomina.codigo = :idConcepto "
				+ "          and t.aprobada = 'S' "
				+ "          and t.estado = 1 ");
		query.setParameter("idPeriodo", idPeriodo);
		query.setParameter("idEmpleado", idEmpleado);
		query.setParameter("idConcepto", idConcepto);
		Object suma = query.getSingleResult();
		return suma != null ? Double.valueOf(((Number) suma).doubleValue()) : Double.valueOf(0D);
	}

	/* (non-Javadoc)
	 * @see com.saa.ejb.rhh.dao.NovedadNominaDaoService#selectByIdONulo(java.lang.Long)
	 */
	@SuppressWarnings("unchecked")
	@Override
	public NovedadNomina selectByIdONulo(Long id) throws Throwable {
		Query query = em.createQuery(" select   t "
				+ " from     NovedadNomina t "
				+ " where    t.codigo = :id ");
		query.setParameter("id", id);
		List<NovedadNomina> encontradas = query.getResultList();
		return (encontradas == null || encontradas.isEmpty()) ? null : encontradas.get(0);
	}

	/* (non-Javadoc)
	 * @see com.saa.ejb.rhh.dao.NovedadNominaDaoService#selectDetalleRubro(int, int)
	 */
	@SuppressWarnings("unchecked")
	@Override
	public String[] selectDetalleRubro(int rubro, int detalle) throws Throwable {
		Query query = em.createQuery(" select   t.valorAlfanumerico, t.descripcion "
				+ " from     DetalleRubro t "
				+ " where    t.rubro.codigoAlterno = :rubro "
				+ "          and t.codigoAlterno = :detalle ");
		query.setParameter("rubro", Long.valueOf(rubro));
		query.setParameter("detalle", Long.valueOf(detalle));
		List<Object[]> filas = query.getResultList();
		if (filas == null || filas.size() != 1) {
			return null;
		}
		Object[] f = filas.get(0);
		return new String[] { f[0] != null ? f[0].toString() : null, f[1] != null ? f[1].toString() : null };
	}

	/* (non-Javadoc)
	 * @see com.saa.ejb.rhh.dao.NovedadNominaDaoService#selectPorDescripcion(java.lang.Long, java.lang.Long, java.lang.String)
	 */
	@SuppressWarnings("unchecked")
	@Override
	public NovedadNomina selectPorDescripcion(Long idEmpleado, Long idConcepto, String descripcion) throws Throwable {
		Query query = em.createQuery(" select   t "
				+ " from     NovedadNomina t "
				+ " where    t.empleado.codigo = :idEmpleado "
				+ "          and t.conceptoNomina.codigo = :idConcepto "
				+ "          and t.descripcion = :descripcion "
				+ " order by t.codigo desc ");
		query.setParameter("idEmpleado", idEmpleado);
		query.setParameter("idConcepto", idConcepto);
		query.setParameter("descripcion", descripcion);
		query.setMaxResults(1);
		List<NovedadNomina> encontradas = query.getResultList();
		return (encontradas == null || encontradas.isEmpty()) ? null : encontradas.get(0);
	}
}
