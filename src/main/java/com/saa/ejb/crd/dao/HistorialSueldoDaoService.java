package com.saa.ejb.crd.dao;

import java.util.List;

import com.saa.basico.util.EntityDao;
import com.saa.model.crd.HistorialSueldo;

import jakarta.ejb.Local;

@Local
public interface HistorialSueldoDaoService extends EntityDao<HistorialSueldo>  {

	/**
	 * Busca todos los registros de HistorialSueldo para una entidad específica
	 * 
	 * @param codigoEntidad Código de la entidad
	 * @return Lista de HistorialSueldo encontrados
	 * @throws Throwable Si ocurre algún error
	 */
	List<HistorialSueldo> selectByEntidad(Long codigoEntidad) throws Throwable;

	/**
	 * Busca el registro de HistorialSueldo activo (estado 99) para una entidad
	 * ✅ CRÍTICO: Estado 99 indica el registro vigente con los montos actuales de aportes
	 * 
	 * @param codigoEntidad Código de la entidad
	 * @return HistorialSueldo con estado 99, o null si no existe
	 * @throws Throwable Si ocurre algún error
	 */
	HistorialSueldo selectByEntidadYEstadoActivo(Long codigoEntidad) throws Throwable;

	/**
	 * El historial ACTIVO (estado 99) más reciente de VARIAS entidades en pocas consultas (fragmentos de 900 ids): mismo criterio que
	 * {@link #selectByEntidadYEstadoActivo} (el de fecha de ingreso mayor de cada entidad). Las entidades sin historial activo no traen fila. No absorbe errores.
	 */
	java.util.Map<Long, HistorialSueldo> selectActivosPorEntidades(java.util.List<Long> codigosEntidad) throws Throwable;

	/**
	 * Para G42 — Aporte Personal: SUM(montoCesantia + montoJubilacion) por entidad
	 * Solo registros con estado = 99 (registro vigente activo) y fechaRegistro <= fechaCorte.
	 * Retorna Object[]{Long codigoEntidad, Double suma}
	 */
	List<Object[]> selectSumaAportePersonalPorEntidad(java.time.LocalDateTime fechaCorte) throws Throwable;

}
