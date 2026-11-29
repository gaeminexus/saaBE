package com.saa.ejb.crd.dao;

import java.math.BigDecimal;
import java.util.List;

import com.saa.basico.util.EntityDao;
import com.saa.model.crd.Entidad;

import jakarta.ejb.Local;

@Local
public interface EntidadDaoService extends EntityDao<Entidad> {
	
	/**
	 * Selecciona los ParticipeXCargaArchivo por codigoPetro.
	 * @param codigoPetro: Código Petro a buscar.
	 * @return: Lista de ParticipeXCargaArchivo asociados al código Petro.
	 * @throws Throwable: Excepción en caso de error.
	 */
	List<Entidad> selectByCodigoPetro(Long codigoPetro) throws Throwable;

	/**
	 * Igual que {@link #selectByCodigoPetro} pero para VARIOS rol Petro en una sola consulta
	 * — API-AUDITORIA-BANDAS.md §4 ({@code GET /rest/dsbn/diferencia}): resolver la entidad de
	 * cada partícipe de una carga uno por uno sería la misma tormenta de consultas que ya
	 * mordió tres veces hoy (vigencias, G48, bandas de Petro). Un puñado a miles de
	 * participantes se resuelve en UNA consulta con {@code IN}.
	 *
	 * @param codigosPetro : Roles Petro a buscar
	 * @return             : Entidades encontradas; VACÍA si la lista es null/vacía o ninguna coincide
	 * @throws Throwable   : Excepcion
	 */
	List<Entidad> selectByCodigosPetro(java.util.List<Long> codigosPetro) throws Throwable;

	/**
	 * Entidades por su PK (ENTDCDGO), varias en una sola consulta — mismo motivo que
	 * {@link #selectByCodigosPetro}: API-AUDITORIA-BANDAS.md §4 necesita resolver rol/cédula
	 * de entidades que aparecen en préstamos/aportes aplicados pero que NO tienen fila PXCA
	 * (exactamente el caso que el endpoint tiene que poder señalar, no ocultar).
	 *
	 * @param codigosEntidad : Códigos de Entidad (ENTDCDGO) a buscar
	 * @return               : Entidades encontradas; VACÍA si la lista es null/vacía
	 * @throws Throwable     : Excepcion
	 */
	List<Entidad> selectByCodigos(java.util.List<Long> codigosEntidad) throws Throwable;

	/**
	 * Selecciona las coincidencias de ParticipeXCargaArchivo por nombre.
	 * @param nombre: Nombre a buscar.
	 * @return: Lista de ParticipeXCargaArchivo que coinciden con el nombre.
	 * @throws Throwable: Excepción en caso de error.
	 */
	List<BigDecimal> selectCoincidenciasByNombre(String nombre) throws Throwable;
	
	/**
	 * Recupera una lista de Entidad cuyo nombre completo coincida con el proporcionado por petro de 35 caracteres.
	 * @param nombre: Nombre completo a buscar.
	 * @return: Lista de Entidad que coinciden con el nombre completo.
	 * @throws Throwable: Excepción en caso de error.
	 */
	List<Entidad> selectByNombrePetro35(String nombre) throws Throwable;
	
	/**
	 * Obtiene resumen de entidades agrupadas por estado (para dashboard)
	 * 
	 * @param estadosPermitidos Lista de estados a incluir (ej: 10, 2, 30)
	 * @return Lista de resúmenes con estado y cantidad de entidades
	 * @throws Throwable Excepción en caso de error
	 */
	java.util.List<com.saa.model.crd.dto.EntidadResumenEstadoDTO> selectResumenPorEstado(
			java.util.List<Long> estadosPermitidos) throws Throwable;
	
	/**
	 * Obtiene resumen de préstamos agrupados por estado de entidad
	 * 
	 * @param estadosPermitidos Lista de estados a incluir (ej: 10, 2, 30)
	 * @return Lista de resúmenes con estado y total de préstamos
	 * @throws Throwable Excepción en caso de error
	 */
	java.util.List<com.saa.model.crd.dto.EntidadResumenPrestamosDTO> selectResumenPrestamosPorEstado(
			java.util.List<Long> estadosPermitidos) throws Throwable;
	
	/**
	 * Obtiene resumen de aportes agrupados por estado de entidad
	 * 
	 * @param estadosPermitidos Lista de estados a incluir (ej: 10, 2, 30)
	 * @return Lista de resúmenes con estado y total de aportes
	 * @throws Throwable Excepción en caso de error
	 */
	java.util.List<com.saa.model.crd.dto.EntidadResumenAportesDTO> selectResumenAportesPorEstado(
			java.util.List<Long> estadosPermitidos) throws Throwable;
	
	/**
	 * Obtiene resumen consolidado (entidades, préstamos y aportes) por estado
	 * 
	 * @param estadosPermitidos Lista de estados a incluir (ej: 10, 2, 30)
	 * @return Lista de resúmenes consolidados
	 * @throws Throwable Excepción en caso de error
	 */
	java.util.List<com.saa.model.crd.dto.EntidadResumenConsolidadoDTO> selectResumenConsolidadoPorEstado(
			java.util.List<Long> estadosPermitidos) throws Throwable;

	/**
	 * Recupera todas las entidades que tengan un idEstado específico.
	 * @param idEstado : Estado a filtrar
	 * @return : Listado de entidades con ese estado
	 * @throws Throwable : Excepcion
	 */
	List<Entidad> selectByIdEstado(Long idEstado) throws Throwable;

	/**
	 * Para G45 — Busca una Entidad por su número de identificación.
	 * @param numeroIdentificacion : Número de identificación (cédula/RUC)
	 * @return : Entidad encontrada o null
	 */
	Entidad selectByNumeroIdentificacion(String numeroIdentificacion) throws Throwable;

	/**
	 * L-4 — Unicidad de la identificación al grabar la ficha: código de OTRA entidad cuyo número, sin espacios en los
	 * extremos, es igual al dado (se compara con trim en la base: hay duplicados creados por un espacio).
	 * @param numeroIdentificacion : Número ya trimeado
	 * @param codigoExcluido       : Código de la entidad que se está grabando (null en un alta)
	 * @return : Código de otra entidad con ese número, o null si no hay
	 */
	Long selectCodigoOtraConIdentificacion(String numeroIdentificacion, Long codigoExcluido) throws Throwable;

	/**
	 * Carga de la respuesta de ARCH (DISENO-CARGA-RESPUESTA-ARCH.md §9.2): busca una Entidad por su
	 * número de identificación DENTRO de una filial. A diferencia de
	 * {@link #selectByNumeroIdentificacion}, no mezcla cédulas de otras filiales.
	 * @param numeroIdentificacion : Cédula ya normalizada (solo dígitos, 10)
	 * @param codigoFilial : Código de la filial (CRD.FLLL)
	 * @return : Entidad de menor código si hay varias, o null si no existe
	 */
	Entidad selectByNumeroIdentificacionYFilial(String numeroIdentificacion, Long codigoFilial) throws Throwable;

	/**
	 * Busca una Entidad por su código usando em.find() — retorna null si no existe.
	 */
	Entidad findById(Long codigo) throws Throwable;

	/**
	 * Carga múltiples entidades por sus códigos en una sola consulta.
	 * Optimización para evitar N+1 queries.
	 */
	List<Entidad> findByCodigosIn(List<Long> codigos) throws Throwable;

	/**
	 * Genera el padrón de partícipes a partir de CRD.ENTD, con el nombre de la
	 * calidad tomado de CRD.ESPR y los indicadores de aportes y mora calculados
	 * sobre CRD.APRT (tipos 9 = jubilación, 11 = cesantía, con valor positivo).
	 *
	 * Todo el padrón se evalúa al CIERRE DEL MES ANTERIOR al de fechaEjecucion,
	 * no a fechaEjecucion. Los aportes se graban con fecha del último día del mes,
	 * así que el mes en curso todavía no tiene su carga procesada. Consecuencia
	 * deseada: el reporte devuelve lo mismo se corra el día 5 o el 28 del mes.
	 *
	 * Reglas aplicadas:
	 *  - Número de aportes: meses distintos con al menos un aporte positivo 9/11,
	 *    hasta el último día del mes anterior inclusive.
	 *  - Estado de mora: EN MORA al acumular 6 meses consecutivos sin aportar
	 *    respecto del mes de referencia.
	 *  - Meses en mora: desfase real entre el último aporte y el mes de referencia.
	 *    0 si aportó en el mes de referencia, 1 el mes anterior, y así. Es
	 *    independiente de la tolerancia, así que una fila AL DIA puede mostrar 1.
	 *    NULL si nunca aportó.
	 *  - Habilitado para voto: estado ACTIVO, AL DIA y no arrastrar más de 6 cuotas
	 *    en mora.
	 *  - Elegible para miembro: estado ACTIVO, numeroAportes >= minimoAportes y no
	 *    arrastrar más de 6 cuotas en mora. Con 7 o más cuotas en mora se pierden voto
	 *    y elegibilidad aunque los aportes alcancen.
	 *  - Tiene préstamo en mora: SI si tiene algún CRD.PRST con PRSTIDST en
	 *    EN MORA (11) o DE PLAZO VENCIDO (8).
	 *  - Máximo de cuotas en mora: cuotas vencidas impagas del peor de esos
	 *    préstamos; 0 si no tiene ninguno. A diferencia del resto del padrón,
	 *    estas dos columnas se evalúan al día de ejecución, no al mes anterior:
	 *    el estado del préstamo es un dato vivo y no se puede reconstruir al corte.
	 *
	 * @param fechaEjecucion: Fecha de ejecución; el corte real es el fin del mes anterior.
	 * @param calidadId: Filtro opcional por ENTDIDST; null incluye todas las calidades.
	 * @param minimoAportes: Mínimo de aportes para ser elegible como miembro.
	 * @return: Lista de filas del padrón, numeradas y ordenadas por nombre.
	 * @throws Throwable: Excepción en caso de error.
	 */
	java.util.List<com.saa.model.crd.dto.PadronParticipeDTO> selectPadronParticipes(
			java.time.LocalDateTime fechaEjecucion,
			Long calidadId,
			Long minimoAportes) throws Throwable;

}
