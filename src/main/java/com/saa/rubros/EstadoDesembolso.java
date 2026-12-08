package com.saa.rubros;

/**
 * Estados del desembolso por acta (CRD.DSMB.DSMBESTD) y de sus préstamos (CRD.DSPR.DSPRESTD). Constantes planas, sin catálogo en base.
 * Diseño: crd/DISENO-ORDEN-DESEMBOLSO-POR-ACTA.md §6.
 */
public interface EstadoDesembolso {

	/** Armado y editable: se agregan o quitan préstamos. */
	int EN_PREPARACION = 1;
	/** Al menos un nivel autorizó y faltan otros. No se edita; se devuelve a preparación para cambiarlo. */
	int EN_AUTORIZACION = 2;
	/** Pasó el último nivel: las órdenes ya están en Tesorería. */
	int AUTORIZADO = 3;
	/** Anulado con motivo. */
	int ANULADO = 4;

	/** Estado de un préstamo dentro del desembolso (DSPR): vigente. */
	int PRESTAMO_VIGENTE = 1;
	/** Retirado por Crédito (con motivo). */
	int PRESTAMO_RETIRADO = 2;
	/** Rechazado por el banco o anulado en Tesorería: el préstamo vuelve a «por desembolsar». */
	int PRESTAMO_RECHAZADO = 3;

	/** Autorización de nivel vigente / invalidada (CRD.ADSB.ADSBESTD). */
	int AUTORIZACION_VIGENTE = 1;
	int AUTORIZACION_INVALIDADA = 0;

	/** Operación del préstamo en el desembolso (DSPR.DSPROPRC). */
	String OPERACION_NUEVO = "NUEVO";
	String OPERACION_NOVACION = "NOVACION";
}
