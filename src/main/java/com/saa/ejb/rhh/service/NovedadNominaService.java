package com.saa.ejb.rhh.service;

import java.util.List;

import com.saa.basico.util.EntityService;
import com.saa.model.rhh.NovedadNomina;

import jakarta.ejb.Local;

/**
 * @author GaemiSoft
 * <p>Servicio para la entidad NovedadNomina.
 *  Accede a los metodos DAO y procesa los datos para el NovedadNomina.</p>
 */
@Local
public interface NovedadNominaService extends EntityService<NovedadNomina> {

	/**
	 * Recupera entidad con el id
	 * @param id			: Id de la entidad
	 * @return				: Recupera entidad
	 * @throws Throwable	: Excepcion
	 */
	NovedadNomina selectById(Long id) throws Throwable;

	/**
	 * Aprueba novedades por tanda, TODO O NADA: escribe juntos aprobada='S', usuarioAprueba y fechaAprobacion (la del servidor). Una novedad que ya
	 * estaba aprobada no se toca (conserva autor y fecha) y no cuenta. Se rechaza, sin aprobar ninguna, si el usuario no es valido, si una novedad
	 * no existe ({@link com.saa.ejb.rhh.util.NovedadNoExisteException}), si esta anulada, si su periodo ya no admite cambios, o, con
	 * {@code saa.rhh.aprobacionNovedadSeparada} encendida, si el usuario no tiene el permiso
	 * ({@link com.saa.ejb.rhh.util.SinPermisoAprobarException}).
	 *
	 * @param ids			: Codigos de las novedades
	 * @param usuario		: Nombre del usuario de la sesion (obligatorio, debe existir)
	 * @return				: Cuantas novedades se aprobaron ahora
	 * @throws Throwable	: Excepcion
	 */
	int aprobar(List<Long> ids, String usuario) throws Throwable;

}
