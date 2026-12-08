package com.saa.rubros;

/**
 * @author GaemiSoft
 *         Etiquetas de los procesos externos que pueden originar un pago en CXP
 *         (PGS.PGTR.PGTRORGN).
 *
 *         Para CXP el valor es una CADENA OPACA: la guarda junto al id del documento
 *         origen (PGTRIDOR) y la devuelve en los listados, pero nunca la resuelve ni la
 *         interpreta. Ninguna clase de CXP importa nada del modulo que la produce.
 *
 *         Por eso esta interfaz vive en com.saa.rubros y no en com.saa.ejb.cxp: las
 *         constantes nombran modulos, pero solo como texto. Si manana se retira el modulo
 *         crd del producto comercial, se borra la constante correspondiente y NADA deja de
 *         compilar; las columnas PGTRORGN / PGTRIDOR simplemente quedan siempre nulas.
 */
public interface OrigenPagoExterno {

	/**
	 * Devolucion de aportes a un participe, originada en CRD.DVAP.
	 * PGTRIDOR lleva el CRD.DVAP.DVAPCDGO correspondiente.
	 */
	public static final String CRD_DEVOLUCION_APORTE = "CRD_DEVOLUCION_APORTE";

	/**
	 * Apertura o reposicion de una caja chica pagada desde una cuenta bancaria,
	 * originada en TSR.MVCH. PGTRIDOR lleva el TSR.MVCH.MVCHCDGO correspondiente.
	 */
	public static final String TSR_CAJA_CHICA = "TSR_CAJA_CHICA";

	/**
	 * Anticipo de sueldo entregado a un colaborador, originado en RHH.ANTE.
	 * PGTRIDOR lleva el RHH.ANTE.ANTECDGO correspondiente.
	 */
	public static final String RHH_ANTICIPO_EMPLEADO = "RHH_ANTICIPO_EMPLEADO";

	/**
	 * Devolucion de saldo a favor de un cliente, originada en CXC.AnticipoCliente.
	 * PGTRIDOR lleva el CXC.AnticipoCliente.id correspondiente.
	 */
	public static final String CXC_DEVOLUCION_CLIENTE = "CXC_DEVOLUCION_CLIENTE";

	/**
	 * Pago mensual de una pension complementaria a un jubilado, originado en CRD.PGPC
	 * (item 4 de jubilados, 2026-08-31). PGTRIDOR lleva el CRD.PGPC.PGPCCDGO correspondiente.
	 * Valor acortado a 26 caracteres (2026-09-04): "CRD_PAGO_PENSION_COMPLEMENTARIA" son 31 y
	 * PGS.PGTR.PGTRORGN es VARCHAR2(30) -- ORA-12899 en todo INSERT. Ninguna fila pudo
	 * grabarse jamas con el valor viejo, asi que no hace falta migrar datos.
	 */
	public static final String CRD_PAGO_PENSION_COMPLEMENTARIA = "CRD_PENSION_COMPLEMENTARIA";

	/**
	 * Pago consolidado de una orden de nomina, originado en RHH.RDPG.
	 * PGTRIDOR lleva el RHH.RDPG.RDPGCDGO correspondiente. A diferencia de los demas
	 * origenes de esta interfaz, RDPG no tiene columna de enlace al pago: el vinculo se
	 * resuelve consultando (origen, idOrigen) contra PGS.PGTR, para no acoplar el
	 * despliegue del frente 2 a un DDL nuevo (ver
	 * docs/logica-negocio/rhh/PLAN-PAGO-BENEFICIOS-Y-SALIDA-POR-TESORERIA.md #4.2).
	 */
	public static final String RHH_NOMINA = "RHH_NOMINA";

	/**
	 * Pago consolidado de una orden de beneficio social (decimo acumulado, fondos de
	 * reserva), originado en RHH.ODBS. PGTRIDOR lleva el RHH.ODBS.ODBSCDGO correspondiente.
	 * Uno solo para los tres tipos de beneficio: el tipo concreto ya viaja en ODBSTPBN, y la
	 * bandeja gana un filtro legible en vez de tres origenes casi iguales (ver
	 * docs/logica-negocio/rhh/PLAN-PAGO-BENEFICIOS-Y-SALIDA-POR-TESORERIA.md #3.1).
	 */
	public static final String RHH_BENEFICIO_SOCIAL = "RHH_BENEFICIO_SOCIAL";

	/**
	 * Desembolso de un prestamo al aprobarlo, originado en CRD.PRST. PGTRIDOR lleva el
	 * CRD.PRST.PRSTCDGO correspondiente. Nace sin cuenta de origen (idCuentaBancariaOrigen
	 * null): tesoreria asigna cuenta y forma de pago al aprobar, igual que
	 * CRD_DEVOLUCION_APORTE. Ver docs/logica-negocio/crd/PLAN-DESEMBOLSO-PRESTAMO.md.
	 */
	public static final String CRD_DESEMBOLSO_PRESTAMO = "CRD_DESEMBOLSO_PRESTAMO";

	/**
	 * Pago AGREGADO (una sola orden, no una por jubilado) del seguro médico de todos los
	 * jubilados de un período al proveedor titular del RUC
	 * (ver {@code PagoPensionComplementariaServiceImpl.RUC_PROVEEDOR_SEGURO_MEDICO}), decisión
	 * del usuario 2026-09-05.
	 *
	 * PGTRIDOR lleva un valor SINTÉTICO, {@code anio * 100 + mes} (agosto 2026 → 202608) — NO
	 * es una FK a ninguna tabla. Decisión del árbitro: abrir una tabla nueva para anclar esto
	 * requeriría DDL y autorización del usuario, y no hace falta — un período ya es una clave
	 * natural, y {@code (origen, idOrigen)} juntos sirven como control de idempotencia (mismo
	 * rol que {@code UNIQUE(ENTDCDGO, PGPCANNO, PGPCMESS)} en {@code CRD.PGPC}, pero del lado
	 * del proveedor): verificado que NINGÚN código existente dereferencia {@code idOrigen}
	 * contra una tabla de forma genérica según el valor de {@code origen} — cada consumidor
	 * (ver {@code TSR_CAJA_CHICA}/{@code RHH_ANTICIPO_EMPLEADO} en
	 * {@code PagoProgramadoServiceImpl}) exige explícitamente SU PROPIO origen antes de tocar
	 * {@code idOrigen}, así que un origen nuevo no puede ser mal interpretado por accidente.
	 */
	public static final String CRD_SEGURO_JUBILADOS = "CRD_SEGURO_JUBILADOS";

	/**
	 * Devolución al partícipe del sobrante de un descuento Petro/ARCH (B8, destino 3 de {@code CRD.DSSB}).
	 * {@code idOrigen} = {@code DSSBCDGO}, un código real de CRD.DSSB. 24 caracteres (cabe en PGTRIDOR).
	 */
	public static final String CRD_DEVOLUCION_DESCUENTO = "CRD_DEVOLUCION_DESCUENTO";

	/**
	 * D18 (P5): devolución al partícipe de un descuento indebido o pago de más que el usuario marcó en una fila de la carga
	 * Petro/ARCH. {@code idOrigen} = {@code PXCACDGO}, un código real de CRD.PXCA. Es OTRO origen y no
	 * {@link #CRD_DEVOLUCION_DESCUENTO} porque CXP no admite dos órdenes vivas del mismo (origen, idOrigen) y un DSSBCDGO y
	 * un PXCACDGO pueden coincidir numéricamente. 24 caracteres (cabe en PGTRIDOR).
	 */
	public static final String CRD_DEVOL_DESCUENTO_FILA = "CRD_DEVOL_DESCUENTO_FILA";

	/**
	 * Devolución al partícipe del excedente de un cobro CBCR (destino elegible del excedente, línea DEVOLUCION de
	 * {@code CRD.DCBC}). {@code idOrigen} = {@code DCBCCDGO}. 20 caracteres (cabe en PGTRORGN, VARCHAR2(30)).
	 */
	public static final String CRD_DEVOLUCION_COBRO = "CRD_DEVOLUCION_COBRO";

	/**
	 * Pago de una planilla del IESS (rol normal, prestamos quirografarios, prestamos
	 * hipotecarios o fondos de reserva), originado en RHH.PLIS. PGTRIDOR lleva el
	 * RHH.PLIS.PLISCDGO correspondiente. Nace CONFIRMADO por debito automatico: el IESS ya
	 * debito la cuenta, no se esta ordenando un pago sino registrando un hecho ya ocurrido
	 * (decision del usuario, 2026-09-07 -- ver
	 * docs/logica-negocio/rhh/API-PLANILLA-IESS.md #6). El desglose contable (una linea DEBE
	 * por producto de pago) va por el camino generico de PGS.DPGT, no por un metodo propio:
	 * no hizo falta tocar PagoProgramadoServiceImpl para esta fase.
	 */
	public static final String RHH_PLANILLA_IESS = "RHH_PLANILLA_IESS";

	/**
	 * Liquidacion de un ex-colaborador de la administracion anterior (salida antes de 2026),
	 * originada en RHH.LQEX. PGTRIDOR lleva el RHH.LQEX.LQEXCDGO correspondiente. Nace
	 * POR_APROBAR (idCuentaBancariaOrigen null, debitoAutomatico false): no es un hecho ya
	 * ocurrido, es una orden que Tesoreria aprueba y ejecuta. Ver
	 * docs/logica-negocio/rhh/API-LIQUIDACION-EXCOLABORADORES.md §4.
	 */
	public static final String RHH_LIQUIDACION_EXCOLABORADOR = "RHH_LIQ_EXCOLABORADOR";

	/**
	 * Pago de sueldo de UN empleado, uno por cada RHH.DRPG de una orden de nomina (bandeja
	 * de tesoreria "como los jubilados", decision del usuario N1-N3, 2026-09-30 --
	 * docs/logica-negocio/rhh/API-PAGO-NOMINA-POR-EMPLEADO.md). PGTRIDOR lleva el
	 * RHH.DRPG.DRPGCDGO correspondiente.
	 *
	 * <p>NO reemplaza a {@link #RHH_NOMINA}: una orden vieja con un pago consolidado
	 * RHH_NOMINA vigente sigue por ese camino (confirmar/contabilizarPago uno solo para
	 * toda la orden); este origen nuevo es exclusivo de las ordenes que nacen sin ese pago
	 * consolidado, con un PagoProgramado por empleado y el asiento generado por Tesoreria
	 * al confirmar cada uno (N3) en vez de uno consolidado desde RRHH.</p>
	 */
	public static final String RHH_NOMINA_EMPLEADO = "RHH_NOMINA_EMPLEADO";

	/** Pago del finiquito (RHH.LQDC) por la bandeja de Tesoreria. PGTRIDOR lleva LQDCCDGO. */
	public static final String RHH_FINIQUITO = "RHH_FINIQUITO";

}
