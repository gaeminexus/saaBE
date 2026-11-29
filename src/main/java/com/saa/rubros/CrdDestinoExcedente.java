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

	/** Código de rechazo → HTTP: 400 = solicitud mal armada, 409 = solicitud bien pero el estado o la configuración no la dejan pasar. */
	static Integer estadoHttp(String mensaje, boolean enProceso) {
		if (mensaje == null) {
			return null;
		}
		int i = mensaje.indexOf(':');
		if (i <= 0) {
			return null;
		}
		String codigo = mensaje.substring(0, i).trim();
		switch (codigo) {
		case "DESTINO_EXCEDENTE_DESCONOCIDO":
		case "DEVOLUCION_DUPLICADA":
		case "DEVOLUCION_CON_CAMPOS":
		case "SIN_DEVENGO_TIPO_NO_ADMITIDO":
		case "SIN_DEVENGO_CON_PERIODO":
		case "TIPO_APORTE_NO_DEL_PARTICIPE":
		case "SIN_DEVENGO_FUERA_DE_APORTE":
		case "TIPO_APORTE_REPETIDO":
			return Integer.valueOf(400);
		case "COBRO_SOLO_DEVOLUCION":
			return Integer.valueOf(enProceso ? 409 : 400);
		case "DESTINO_EXCEDENTE_NO_HABILITADO":
		case "DEVOLUCION_REQUIERE_CONTABILIDAD":
		case "LINEA_DEVOLUCION_NO_CONFIGURADA":
		case "PRODUCTO_PAGO_DEVOLUCION_NO_RESUELTO":
		case "DEVOLUCION_YA_PAGADA":
		case "DEVOLUCION_EN_ARCHIVO":
			return Integer.valueOf(409);
		default:
			return null;
		}
	}

	/** {@code true} si la propiedad {@value #PROPIEDAD} está encendida. */
	static boolean habilitado() {
		return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
	}
}
