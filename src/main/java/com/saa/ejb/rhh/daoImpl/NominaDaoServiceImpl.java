/**
 * Copyright (c) 2010 Compuseg Cía. Ltda. 
 * Av. Amazonas 3517 y Juan Pablo Sanz, Edif Xerox 6to. piso
 * Quito - Ecuador
 * Todos los derechos reservados. 
 * Este software es la información confidencial y patentada de   Compuseg Cía. Ltda. ( "Información Confidencial"). 
 * Usted no puede divulgar dicha Información confidencial y se utilizará sólo en  conformidad con los términos del acuerdo de licencia que ha introducido dentro de Compuseg
 */
package com.saa.ejb.rhh.daoImpl;

import java.util.List;

import com.saa.basico.utilImpl.EntityDaoImpl;
import com.saa.ejb.rhh.dao.NominaDaoService;
import com.saa.model.rhh.Nomina;
import com.saa.rubros.RhhEstadoNomina;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;

/**
 * @author GaemiSoft.
 * Implementacion NominaDaoService. 
 */
@Stateless
public class NominaDaoServiceImpl extends EntityDaoImpl<Nomina>  implements NominaDaoService{

	//Inicializa persistence context
	@PersistenceContext
	EntityManager em;

	/* (non-Javadoc)
	 * @see com.saa.ejb.rhh.dao.NominaDaoService#obtieneCampos()
	 */
	public String[] obtieneCampos() {
		System.out.println("Ingresa al metodo (campos) Nomina");
		return new String[]{"codigo",
							"periodoNomina",
							"empleado",
							"contratoEmpleado",
							"salarioBase",
							"totalIngresos",
							"totalDescuentos",
							"netoPagar",
							"estado",
							"fechaRegistro",
							"usuarioRegistro",
							"diasTrabajados",
							"horasTrabajadas",
							"baseIess",
							"baseImpuestoRenta",
							"baseFondosReserva",
							"baseDecimoTercero",
							"baseDecimoCuarto",
							"aportePersonal",
							"aportePatronal",
							"aporteIeceSecap",
							"fondosReserva",
							"retencionImpuestoRenta",
							"totalPatronal",
							"observacion"};
	}
	

	/* (non-Javadoc)
	 * @see com.saa.ejb.rhh.dao.NominaDaoService#selectByPeriodo(java.lang.Long)
	 */
	@SuppressWarnings("unchecked")
	@Override
	public List<Nomina> selectByPeriodo(Long idPeriodo) throws Throwable {
		System.out.println("Ingresa al metodo selectByPeriodo de Nomina, periodo: " + idPeriodo);
		Query query = em.createQuery(" select   t "
				+ " from     Nomina t "
				+ " where    t.periodoNomina.codigo = :idPeriodo "
				+ " order by t.empleado.apellidos, t.empleado.nombres ");
		query.setParameter("idPeriodo", idPeriodo);
		return query.getResultList();
	}

	/* (non-Javadoc)
	 * @see com.saa.ejb.rhh.dao.NominaDaoService#selectByPeriodoYEmpleado(java.lang.Long, java.lang.Long)
	 */
	@SuppressWarnings("unchecked")
	@Override
	public Nomina selectByPeriodoYEmpleado(Long idPeriodo, Long idEmpleado) throws Throwable {
		System.out.println("Ingresa al metodo selectByPeriodoYEmpleado de Nomina, periodo: " + idPeriodo
				+ ", empleado: " + idEmpleado);
		Query query = em.createQuery(" select   t "
				+ " from     Nomina t "
				+ " where    t.periodoNomina.codigo = :idPeriodo "
				+ "          and t.empleado.codigo = :idEmpleado ");
		query.setParameter("idPeriodo", idPeriodo);
		query.setParameter("idEmpleado", idEmpleado);
		List<Nomina> encontrados = query.getResultList();
		return (encontrados == null || encontrados.isEmpty()) ? null : encontrados.get(0);
	}

	/* (non-Javadoc)
	 * @see com.saa.ejb.rhh.dao.NominaDaoService#sumasByPeriodo(java.lang.Long)
	 */
	@Override
	public Object[] sumasByPeriodo(Long idPeriodo) throws Throwable {
		System.out.println("Ingresa al metodo sumasByPeriodo de Nomina, periodo: " + idPeriodo);
		Query query = em.createQuery(" select   coalesce(sum(t.totalIngresos), 0), "
				+ "          coalesce(sum(t.totalDescuentos), 0), "
				+ "          coalesce(sum(t.netoPagar), 0), "
				+ "          coalesce(sum(t.totalPatronal), 0), "
				+ "          count(t) "
				+ " from     Nomina t "
				+ " where    t.periodoNomina.codigo = :idPeriodo "
				// Mismo criterio que cerrarPeriodo y PlanillaControlIessServiceImpl: una nomina EXCLUIDA o ANULADA no es un empleado de la nomina.
				+ "          and (t.estado is null or t.estado not in (:excluida, :anulada)) ");
		query.setParameter("idPeriodo", idPeriodo);
		query.setParameter("excluida", Long.valueOf(RhhEstadoNomina.EXCLUIDA));
		query.setParameter("anulada", Long.valueOf(RhhEstadoNomina.ANULADA));
		Object[] fila = (Object[]) query.getSingleResult();
		return new Object[] {
				Double.valueOf(((Number) fila[0]).doubleValue()),
				Double.valueOf(((Number) fila[1]).doubleValue()),
				Double.valueOf(((Number) fila[2]).doubleValue()),
				Double.valueOf(((Number) fila[3]).doubleValue()),
				Long.valueOf(((Number) fila[4]).longValue()) };
	}
}
