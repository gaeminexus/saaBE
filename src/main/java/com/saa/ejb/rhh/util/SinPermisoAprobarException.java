package com.saa.ejb.rhh.util;

import com.saa.basico.util.IncomeException;

/**
 * RRHH #20 (23 c): el usuario no tiene el permiso de aprobar novedades de nomina (nodo del arbol de seguridades, propiedad
 * {@code saa.rhh.permisoAprobarNovedad}). Se distingue de {@link IncomeException} para que el REST responda 403 y no 500.
 */
public class SinPermisoAprobarException extends IncomeException {

	private static final long serialVersionUID = 1L;

	public SinPermisoAprobarException(String mensaje) {
		super(mensaje);
	}
}
