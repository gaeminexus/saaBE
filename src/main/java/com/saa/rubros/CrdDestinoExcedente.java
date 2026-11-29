package com.saa.rubros;

/**
 * Destino elegido para el excedente de un cobro CBCR (columna {@code CRD.DCBC.DCBCTPEX}). Hoy solo existe la
 * devolución al partícipe; «siguiente cuota» la hace el motor y «aporte» es una línea de aporte sin devengo.
 */
public interface CrdDestinoExcedente {

	/** La línea es una devolución al partícipe: va al pasivo de la línea 61 y genera una orden de pago en Tesorería. */
	String DEVOLUCION = "DEVOLUCION";

	/** Propiedad de sistema que habilita el destino elegible del excedente (apagada por defecto). */
	String PROPIEDAD = "saa.cobros.destinoExcedente";

	/** {@code true} si la propiedad {@value #PROPIEDAD} está encendida. */
	static boolean habilitado() {
		return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
	}
}
