package com.saa.ejb.rhh.util;

import com.saa.basico.util.IncomeException;

/**
 * RRHH #20 (23): una novedad que se quiso aprobar no existe. Se distingue de {@link IncomeException} para que el REST responda 404 y no 500.
 */
public class NovedadNoExisteException extends IncomeException {

	private static final long serialVersionUID = 1L;

	private final Long codigo;

	public NovedadNoExisteException(Long codigo) {
		super("No existe la novedad " + codigo + ". No se aprobo ninguna de la tanda.");
		this.codigo = codigo;
	}

	public Long getCodigo() {
		return codigo;
	}
}
