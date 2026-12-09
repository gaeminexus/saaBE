/**
 * Copyright © Gaemi Soft Cía. Ltda. , 2011 Reservados todos los derechos
 * José Lucuma E6-95 y Pedro Cornelio
 * Quito - Ecuador
 * Este programa está protegido por las leyes de derechos de autor y otros tratados internacionales.
 * La reproducción o la distribución no autorizadas de este programa, o de cualquier parte del mismo,
 * está penada por la ley y con severas sanciones civiles y penales, y será objeto de todas las
 * acciones judiciales que correspondan.
 * Usted no puede divulgar dicha Información confidencial y se utilizará sólo en  conformidad
 * con los términos del acuerdo de licencia que ha introducido dentro de Gaemi Soft.
**/
package com.saa.rubros;

/**
 * @author GaemiSoft
 *         Interfaz del rubro SubProcesoCierreCartera.
 *         Los seis sub-procesos del cierre mensual de cartera
 *         ({@code CRD.ANCC.ANCCTPOO}), en el ORDEN en que deben ejecutarse.
 *
 *         <p>
 *         La numeración de este catálogo es la del sistema, no la de la pizarra. La
 *         correspondencia con §3.2 del levantamiento es:
 *         </p>
 *
 *         <table border="1">
 *         <caption>Correspondencia con la pizarra</caption>
 *         <tr><th>Aquí</th><th>Pizarra</th><th>Qué hace</th></tr>
 *         <tr><td>1</td><td>①</td><td>Asiento de vencidos</td></tr>
 *         <tr><td>2</td><td>②</td><td>Cambio de bandas del POR VENCER</td></tr>
 *         <tr><td>3</td><td>①.1</td><td>Reclasificación del VENCIDO</td></tr>
 *         <tr><td>4</td><td>③</td><td>Apertura del período de crédito</td></tr>
 *         <tr><td>5</td><td>④</td><td>Devengo de intereses</td></tr>
 *         <tr><td>6</td><td>⑥</td><td>Neteo de planillas / cierre</td></tr>
 *         </table>
 *
 *         <p>
 *         <b>El orden importa:</b> VENCIDOS mueve capital de la banda 1 de por vencer a la
 *         banda 1 de vencido, y las dos reclasificaciones parten de ese resultado. El
 *         sub-proceso ⑤ Seguros de la pizarra NO está aquí: la factura entra por CxP, no la
 *         genera CRD.
 *         </p>
 */
public interface SubProcesoCierreCartera {

	/** ① Capital no pagado del mes cerrado: sale de por vencer banda 1, entra a vencido banda 1. */
	public static final int VENCIDOS = 1;

	/** ② Reclasificación por diferencias de las bandas de cartera POR VENCER. */
	public static final int CAMBIO_BANDAS_POR_VENCER = 2;

	/** ①.1 Reclasificación por diferencias de las bandas de cartera VENCIDA. */
	public static final int CAMBIO_BANDAS_VENCIDO = 3;

	/** ③ Apertura del período: por cobrar del mes contra las cuentas por aplicar. */
	public static final int APERTURA = 4;

	/** ④ Devengo de intereses ordinarios y de mora contra las cuentas de ingreso. */
	public static final int DEVENGO_INTERESES = 5;

	/** ⑥ Neteo de planillas: reversa lo NO cobrado. Se fecha el último día del mes cerrado. */
	public static final int NETEO = 6;

	/**
	 * ⑦ Provisión de intereses (ordinario y mora) no cobrados — sin número en la pizarra
	 * original, agregado 2026-10-05 ({@code docs/logica-negocio/crd/DISENO-PROVISION-INTERESES-Y-FECHA-AFECTACION.md}
	 * §4). D 470510 / H 149905, por tipo de préstamo. Fechado al CORTE (fin del mes que se
	 * cierra), no al proceso como los seis anteriores. Universo {@code PRSTIDST IN (2, 8, 11)}:
	 * el único sub-proceso que SÍ ve a los préstamos DE PLAZO VENCIDO (P8).
	 */
	public static final int PROVISION_INTERESES = 7;

	/**
	 * ⑧ Provisión de cartera (C15, D-015): ajusta {@code 1.3.99} a la provisión requerida al
	 * corte con la regla del SAA ({@code CarteraAlCorteService}, el mismo cálculo de la G48).
	 * Plantilla alterno 37 (sql/332). Fechado al corte. Solo en modo "al corte".
	 */
	public static final int PROVISION_CARTERA = 8;

	/**
	 * ⑨ Ajuste de bandas a saldo (C15, H5/D-011): lleva cada cuenta de banda {@code 1.3.xx} al
	 * capital del módulo al corte; la diferencia neta del grupo (lo que la contabilidad y el módulo
	 * no explican igual) queda en la banda {@code .25} del grupo, a la vista. En la corrida de
	 * ARRANQUE es el reparto de la banda de más de 360 días (D-001). Fechado al corte.
	 */
	public static final int AJUSTE_BANDAS = 9;

	/**
	 * ⑩ Devengo de mora al corte (C15, D-017/H4): la mora de las cuotas vencidas impagas aún no
	 * reconocida en el libro MVIC pasa a D 1.4.02.xx / H 5.1.02.xx (plantilla 17), fechada al
	 * corte, antes de provisionarla en el ⑦. En modo al corte, o con la propiedad
	 * {@code saa.cartera.devengoMoraCierre=true}.
	 */
	public static final int DEVENGO_MORA_CORTE = 10;

	/**
	 * ④b Devengo de la PRIMERA cuota de los préstamos concedidos en el mismo mes que se cierra (C27b, D-172): el ④ del
	 * mes anterior no los vio. D 1.4.02.xx / H 5.1.02.xx (plantilla 17), fechado al corte. Solo con
	 * {@code saa.cartera.devengoCompletoDesde} activa.
	 */
	public static final int DEVENGO_PRIMERA_CUOTA = 11;

	/**
	 * ⑪ Intereses recibidos por anticipado (C27b, D-172): el interés cobrado antes de que su cuota abra en el ④ queda en
	 * el pasivo hasta entonces. Ajuste contra lo que el propio ⑪ ya asentó más la base de transición. Plantilla alterno
	 * 39, fechado al corte. Solo con {@code saa.cartera.devengoCompletoDesde} activa.
	 */
	public static final int INTERES_ANTICIPADO = 12;

	/**
	 * Ajuste de último recurso (lote 22, nivel 2.3): lo que el cierre asienta cuando, después del ⑦, la contabilidad de la 1.4.02 o de la 1.4.99.05
	 * se aparta del libro por cuota. D/H contra 5.1.02 y 4.7.05.10 con las cuentas de las plantillas 17 y 36. Requiere {@code sql/410}.
	 */
	public static final int AJUSTE_ULTIMO_RECURSO = 13;

	/**
	 * ⑮ Reverso de la provisión por pagos POSTERIORES al corte (E-C): un pago con fecha y registro posteriores al corte, registrado antes de que corra el cierre, encontró
	 * provisión 0 al registrarse (el ⑦ todavía no había provisionado la cuota) y no pudo reversarla. El paso lo hace en la misma corrida: D 1.4.99.05 / H gasto de provisión,
	 * fechado el día 1 del mes siguiente (fechaProceso), con el MVIC 2 ligado al pago y a la corrida. Solo con
	 * {@code saa.cartera.reversoPagosPosterioresAlCorte} encendida. Requiere {@code sql/465} (CK_ANCC_TPOO hasta 15).
	 */
	public static final int REVERSO_PAGOS_POSTERIORES = 15;

	/**
	 * ⑭ D-206 automático: lleva la 1.4.02 de cada tipo y la 1.4.99.05 al objetivo del corte (interés y mora devengados y no cobrados), como los asientos
	 * manuales D-206 del contador. Va al final de la corrida, fechado al corte, con las cuentas de las plantillas 17 y 36. Solo con
	 * {@code saa.cartera.ajusteD206Automatico} encendida. Requiere {@code sql/464} (CK_ANCC_TPOO hasta 14).
	 */
	public static final int AJUSTE_D206 = 14;

}
