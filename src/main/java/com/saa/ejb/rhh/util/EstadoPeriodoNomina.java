package com.saa.ejb.rhh.util;

import com.saa.rubros.RhhEstadoPeriodoNomina;

/**
 * El criterio de «el periodo todavia admite cambios» en un solo lugar: lo usan {@code ProcesoNominaServiceImpl.exigeEstadoCalculable}
 * (calcular) y {@code NovedadNominaServiceImpl.aprobar}, para que no haya dos criterios que se desalineen.
 */
public final class EstadoPeriodoNomina {

	private EstadoPeriodoNomina() {
	}

	/**
	 * @param estado	: PRDNESTD del periodo (nulo cuenta como abierto)
	 * @return			: true si es nulo, abierto, en calculo o calculado
	 */
	public static boolean admiteCalculo(Long estado) {
		return estado == null
				|| Long.valueOf(RhhEstadoPeriodoNomina.ABIERTO).equals(estado)
				|| Long.valueOf(RhhEstadoPeriodoNomina.EN_CALCULO).equals(estado)
				|| Long.valueOf(RhhEstadoPeriodoNomina.CALCULADO).equals(estado);
	}
}
