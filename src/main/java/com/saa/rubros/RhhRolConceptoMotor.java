/**
 * Copyright Gaemi Soft Cia. Ltda. , 2011 Reservados todos los derechos
 * Jose Lucuma E6-95 y Pedro Cornelio
 * Quito - Ecuador
 * Este programa esta protegido por las leyes de derechos de autor y otros tratados internacionales.
 * La reproduccion o la distribucion no autorizadas de este programa, o de cualquier parte del mismo,
 * esta penada por la ley y con severas sanciones civiles y penales, y sera objeto de todas las
 * acciones judiciales que correspondan.
 * Usted no puede divulgar dicha Informacion confidencial y se utilizara solo en conformidad
 * con los terminos del acuerdo de licencia que ha introducido dentro de Gaemi Soft.
**/
package com.saa.rubros;

/**
 * @author GaemiSoft
 *         Interfaz del rubro RhhRolConceptoMotor (221)
 *         Rol del concepto dentro del motor de calculo (CPNMROLM). Es como el motor localiza cada concepto, sin depender del codigo alterno
 */
public interface RhhRolConceptoMotor {

	// Codigos alternos de los detalles del rubro (SCP.PDTR.PDTRALTR)
	public static final int APORTE_PERSONAL = 1;
	public static final int APORTE_PATRONAL = 2;
	public static final int IECE = 3;
	public static final int SECAP = 4;
	public static final int FONDOS_DE_RESERVA = 5;
	public static final int DECIMO_TERCERO = 6;
	public static final int DECIMO_CUARTO = 7;
	public static final int IMPUESTO_A_LA_RENTA = 8;
	public static final int HORA_SUPLEMENTARIA = 9;
	public static final int HORA_EXTRAORDINARIA = 10;
	public static final int RECARGO_NOCTURNO = 11;
	public static final int PRESTAMO_QUIROGRAFARIO = 12;
	public static final int PRESTAMO_HIPOTECARIO = 13;
	public static final int ANTICIPO_DE_SUELDO = 14;
	public static final int PRESTAMO_INTERNO = 15;
	public static final int RETENCION_JUDICIAL = 16;

	// Conceptos de provision. Llevan rol propio por dos razones: para que la fila de
	// PVNM apunte al concepto de provision y no al mensualizado, y porque la jubilacion
	// patronal y el desahucio comparten terna (PROVISION / MANUAL / SUELDO_CONTRATO) y
	// sin rol no habria forma de distinguirlos.
	public static final int PROVISION_DECIMO_TERCERO = 17;
	public static final int PROVISION_DECIMO_CUARTO = 18;
	public static final int PROVISION_VACACIONES = 19;
	public static final int PROVISION_FONDOS_DE_RESERVA = 20;
	public static final int PROVISION_JUBILACION_PATRONAL = 21;
	public static final int PROVISION_DESAHUCIO = 22;

	// Rubros del finiquito. Se anadieron el 2026-08-19 (script 17): antes se localizaban
	// por CPNMALTR 60-67, que discriminaba bien pero dejaba valores de catalogo quemados en
	// Java --contra la regla 1-- y era el unico sitio del modulo que no usaba el rol. Trece
	// sitios por rol y uno por codigo alterno acaban en que alguien copia el patron malo.
	public static final int FINIQUITO_DECIMO_TERCERO = 23;
	public static final int FINIQUITO_DECIMO_CUARTO = 24;
	public static final int FINIQUITO_VACACIONES = 25;
	public static final int FINIQUITO_FONDOS_DE_RESERVA = 26;
	public static final int FINIQUITO_DESAHUCIO = 27;
	public static final int FINIQUITO_DESPIDO_INTEMPESTIVO = 28;
	public static final int FINIQUITO_JUBILACION_PATRONAL = 29;
	public static final int FINIQUITO_REMUNERACION_PENDIENTE = 30;
	/**
	 * Aporte personal al IESS del finiquito, unico rubro de tipo EGRESO de los nueve.
	 * Se calcula <b>solo sobre la remuneracion pendiente</b>: indemnizaciones, decimos y
	 * vacaciones no son materia gravada. Script 22.
	 */
	public static final int FINIQUITO_APORTE_PERSONAL = 31;

	/**
	 * Decimo tercero ACUMULADO ya pagado por OrdenBeneficioSocialServiceImpl.confirmarPago,
	 * registrado como novedad INFORMATIVA (RhhTipoConceptoNomina.INFORMATIVO = 5) para que el
	 * rol de fin de mes lo refleje sin sumarlo al neto. No confundir con DECIMO_TERCERO (6),
	 * que es el mensualizado y SI suma al neto: usar el equivocado paga el acumulado dos veces.
	 * Ver docs/logica-negocio/rhh/PLAN-PAGO-DECIMOS-EN-EL-MES.md §7.A. Script e2-18.
	 */
	public static final int DECIMO_TERCERO_ACUMULADO_PAGADO = 32;

	/**
	 * Decimo cuarto ACUMULADO ya pagado. Misma logica y misma advertencia que
	 * DECIMO_TERCERO_ACUMULADO_PAGADO, contra DECIMO_CUARTO (7).
	 */
	public static final int DECIMO_CUARTO_ACUMULADO_PAGADO = 33;

	/**
	 * Valor no pagado al empleado en el periodo P, registrado en RHH.VNPG. Concepto
	 * INFORMATIVO (RhhTipoConceptoNomina.INFORMATIVO = 5) de signo -X en el rol de P: no
	 * suma al neto, ni a bases de IESS/IR, ni a provisiones ni a la contabilidad -- solo la
	 * orden de pago de P lo resta del neto real que se transfiere. Ver companero
	 * VALOR_NO_PAGADO_RECUPERADO (35) y docs/logica-negocio/rhh/PLAN-VALORES-NO-PAGADOS.md.
	 * Script e2-26.
	 */
	public static final int VALOR_NO_PAGADO_RETENIDO = 34;

	/**
	 * Devolucion del valor no pagado del periodo anterior (P-1), en el rol de P. Concepto
	 * INFORMATIVO de signo +X: no confundir con VALOR_NO_PAGADO_RETENIDO (34), que es la
	 * retencion del mes en curso -- usar el equivocado deja el valor sin devolver o lo
	 * devuelve dos veces. Script e2-26.
	 */
	public static final int VALOR_NO_PAGADO_RECUPERADO = 35;

	/**
	 * Vacaciones gozadas y pagadas en el rol (concepto de alterno historico 12,
	 * "Vacaciones pagadas"). Antes de este rol el renglon se clasificaba solo por tipo
	 * INGRESO y caia siempre en gasto de sueldos y salarios -el mismo gasto que ya habia
	 * entrado por la provision mensual (rol 19, PROVISION_VACACIONES), asi que el gasto
	 * quedaba contado dos veces y la provision nunca bajaba. Con este rol,
	 * ContabilizacionNominaServiceImpl.importesDelRol debita RHH.PVNM tipo VACACIONES
	 * (topeado por empleado) en vez de gasto, hasta el saldo real de cada uno; el excedente
	 * sin provision detras sigue yendo a gasto, igual que antes. Medido en produccion
	 * 2026-09-08: 164 filas, $6.840,03 acumulados en PVNM sin bajar nunca. Script e2-29.
	 */
	public static final int VACACIONES_GOZADAS = 36;

	/**
	 * Ajuste A FAVOR del decimo tercero pagado por anticipado, en el rol de diciembre (o en el
	 * finiquito de una salida en diciembre): el decimo real, ya con noviembre cerrado, supera lo
	 * pagado por anticipado. Concepto INGRESO sin ninguna base (no es aportable). Contabilidad:
	 * linea de provision de decimo tercero por pagar, mismo lado que FINIQUITO_DECIMO_TERCERO (23).
	 * Ver docs/logica-negocio/rhh/DISENO-DECIMO-TERCERO-ANTICIPADO.md §A2. Script e3-21.
	 */
	public static final int AJUSTE_DECIMO_TERCERO_ANTICIPADO_A_FAVOR = 37;

	/**
	 * Ajuste EN CONTRA del decimo tercero pagado por anticipado: lo pagado supera al decimo real.
	 * Concepto EGRESO (el valor va en positivo, es un descuento), sin ninguna base. Contabilidad:
	 * la misma linea que el 37 pero del lado contrario. Ver §A2 del diseno. Script e3-21.
	 */
	public static final int AJUSTE_DECIMO_TERCERO_ANTICIPADO_EN_CONTRA = 38;

	/**
	 * Decimo tercero pagado por anticipado, descontado en el finiquito (EGRESO) por todo lo pagado
	 * (LQBSVLPG, menos el ajuste si ya se aplico). Se aplica aunque la causal no pague proporcionales.
	 * Contabilidad: la linea de provision de decimo tercero por pagar, del lado contrario al 23:
	 * la provision, que el anticipo debito por el ano completo, vuelve a su saldo devengado.
	 * Ver §A3 del diseno. Script e3-21.
	 */
	public static final int FINIQUITO_DECIMO_TERCERO_ANTICIPADO = 39;

	/** Concepto que solo se agrega a mano al finiquito (p. ej. «Bonificacion voluntaria»). */
	public static final int FINIQUITO_MANUAL = 40;

}
