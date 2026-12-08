package com.saa.ejb.crd.service;

import java.util.List;

import com.saa.basico.util.EntityService;
import com.saa.model.crd.Entidad;

import jakarta.ejb.Local;

@Local
public interface EntidadService extends EntityService<Entidad>{
	
	/**
	 * Selecciona las coincidencias de ParticipeXCargaArchivo por nombre.
	 * @param nombre: Nombre a buscar.
	 * @return: Lista de ParticipeXCargaArchivo que coinciden con el nombre.
	 * @throws Throwable: Excepción en caso de error.
	 */
	List<Entidad> selectCoincidenciasByNombre(String nombre) throws Throwable;

	/**
	 * Recupera todas las entidades con un idEstado específico.
	 * @param idEstado : Estado a filtrar
	 * @return : Listado de entidades
	 * @throws Throwable : Excepcion
	 */
	List<Entidad> selectByIdEstado(Long idEstado) throws Throwable;

	/**
	 * Para G45 — Busca una Entidad por su número de identificación.
	 * @param numeroIdentificacion : Número de identificación (cédula/RUC)
	 * @return : Entidad encontrada o null
	 */
	/**
	 * L-4 — Guardado de la FICHA del partícipe ({@code POST/PUT /entd}): recorta el número de identificación, valida su forma
	 * (cédula, RUC o pasaporte), la unicidad frente a otras entidades y, si no es persona jurídica, los datos personales
	 * obligatorios (fecha de nacimiento, género, estado civil, estado); después llama a {@link #saveSingle(Entidad, String)}.
	 * No lo usan los procesos internos (jubilación): para esos sigue {@code saveSingle}.
	 *
	 * @param entidad : Entidad a guardar
	 * @param usuario : Usuario que hace el cambio
	 * @return : Entidad guardada
	 * @throws com.saa.ejb.crd.util.DatosObligatoriosParticipeException : faltan datos o la identificación no vale / ya existe (400)
	 * @throws Throwable : Excepcion
	 */
	Entidad saveFicha(Entidad entidad, String usuario) throws Throwable;

	Entidad selectByNumeroIdentificacion(String numeroIdentificacion) throws Throwable;

	/**
	 * Busca una Entidad por código usando em.find() — retorna null si no existe.
	 */
	Entidad findById(Long codigo) throws Throwable;

	/**
	 * Carga múltiples entidades por sus códigos en una sola consulta.
	 * Optimización para evitar N+1 queries.
	 */
	List<Entidad> findByCodigosIn(List<Long> codigos) throws Throwable;

	/**
	 * Genera el padrón de partícipes (habilitación de voto y elegibilidad para
	 * miembro) a la fecha indicada. Aplica los valores por defecto de negocio
	 * antes de delegar al DAO.
	 *
	 * El corte real es el CIERRE DEL MES ANTERIOR al de fechaEjecucion, tanto para
	 * el conteo de aportes como para los meses de mora.
	 *
	 * @param fechaEjecucion: Fecha de ejecución; si es null se usa la fecha actual.
	 * @param calidadId: Filtro opcional por ENTDIDST; null incluye todas las calidades.
	 * @param minimoAportes: Mínimo de aportes para elegibilidad; null usa 90.
	 * @return: Lista de filas del padrón.
	 * @throws Throwable: Excepción en caso de error.
	 */
	java.util.List<com.saa.model.crd.dto.PadronParticipeDTO> selectPadronParticipes(
			java.time.LocalDateTime fechaEjecucion,
			Long calidadId,
			Long minimoAportes) throws Throwable;

	/**
	 * Sella ENTD.fechaModificacion = ahora y ENTD.usuarioModificacion = usuario. Es el
	 * único punto que escribe esas dos columnas (pedido 9): cada service que guarda una
	 * tabla de la pantalla de actualización de datos del partícipe (ENTD, PRTC,
	 * direcciones, referencias, cónyuge, perfil económico, cuentas bancarias) lo invoca al
	 * final de su propio guardado, en la misma transacción.
	 *
	 * <b>Si {@code usuario} viene null o vacío, NO hace nada</b> (sólo lo deja dicho en el
	 * log): sin usuario no es una edición de pantalla — es lo que permite que el sellado
	 * esté enganchado a las 8 tablas sin que un guardado de batch/proceso interno (que no
	 * trae usuario) mienta sobre quién tocó el registro.
	 *
	 * @param idEntidad : Código de la entidad (partícipe) a sellar
	 * @param usuario   : Usuario que hizo el cambio; si es null/vacío, el método es un no-op
	 * @throws Throwable : Excepcion (propagada de selectById/save si idEntidad no existe)
	 */
	void sellarActualizacion(Long idEntidad, String usuario) throws Throwable;

	/**
	 * Igual que {@link #saveSingle(Entidad)}, pero además sella
	 * {@link #sellarActualizacion} en la misma transacción con el usuario dado. Es el que
	 * usa la pantalla de actualización de datos; el {@code saveSingle(Entidad)} heredado
	 * sigue sin sellar, para no marcar "modificado" en flujos de carga/batch que no son
	 * esa pantalla.
	 *
	 * @param entidad : Entidad a guardar
	 * @param usuario : Usuario que hace el cambio (puede ser null)
	 * @throws Throwable : Excepcion
	 */
	Entidad saveSingle(Entidad entidad, String usuario) throws Throwable;


	/**
	 * Estados a los que se puede pasar un partícipe A MANO: los de la propiedad {@code saa.crd.estadosParticipeManuales}
	 * (códigos alternos de CRD.ESPR) con su nombre. Cada elemento: {@code codigo}, {@code nombre}.
	 */
	java.util.List<java.util.Map<String, Object>> estadosManuales() throws Throwable;

	/**
	 * Cambio manual de estado (la única vía; el PUT genérico de ENTD ya no cambia el estado con
	 * {@code saa.crd.estadoSoloPorAcciones} encendida). Solo hacia un estado de la lista de {@link #estadosManuales()} y no
	 * desde uno con salida propia (2, 3, 5). Deja la bitácora en CRD.CMNT (motivo, usuario, fecha y de qué estado a cuál).
	 *
	 * @throws com.saa.basico.util.IncomeException {@code ESTADO_NO_MANUAL} (409), {@code PARAMETRO_INVALIDO} (400, falta el
	 *         motivo)
	 */
	Entidad cambiarEstadoManual(Long idEntidad, Long idEstado, String motivo, String usuario) throws Throwable;

	/**
	 * Llenado inicial de {@code ENTDFCJB} desde el historico RPR.HM44: por cada fila con fecha interpretable (los formatos de la G44)
	 * busca la entidad por cedula y, SOLO si su fecha de jubilacion esta nula, la llena. Nunca pisa una fecha ya cargada.
	 * Con {@code simular = true} no escribe (ni exige usuario); con false valida el usuario (U-2) antes de nada.
	 */
	com.saa.ejb.crd.service.dto.ResultadoPoblarFechaJubilacion poblarFechaJubilacionDesdeHistorico(String usuario, boolean simular) throws Throwable;

}
