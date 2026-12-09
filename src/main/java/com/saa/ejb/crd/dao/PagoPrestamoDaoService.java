package com.saa.ejb.crd.dao;

import java.util.List;

import com.saa.basico.util.EntityDao;
import com.saa.model.crd.PagoPrestamo;

import jakarta.ejb.Local;


@Local
public interface PagoPrestamoDaoService extends EntityDao<PagoPrestamo> {

	/**
	 * Busca todos los pagos asociados a un DetallePrestamo específico
	 *
	 * @param codigoDetallePrestamo Código del DetallePrestamo
	 * @return Lista de PagoPrestamo encontrados (vacía si no hay registros)
	 */
	List<PagoPrestamo> selectByIdDetallePrestamo(Long codigoDetallePrestamo);

	/**
	 * Pagos VIGENTES (anulado nulo o 0) de TODAS las cuotas de un préstamo. Solo lectura. A
	 * diferencia de {@link #selectVigentesByIdDetallePrestamo}, NO absorbe errores: la guarda
	 * de anulación del préstamo (AN2) no puede tomar un fallo de consulta por "no hay pagos".
	 *
	 * @param idPrestamo : Id del préstamo
	 * @return           : Pagos vigentes; lista vacía si no tiene
	 * @throws Throwable : Si la consulta falla
	 */
	List<PagoPrestamo> selectVigentesByPrestamo(Long idPrestamo) throws Throwable;

	/** C33: pagos ANULADOS cuyo motivo contiene la marca, anulados desde {@code desde} (los que una corrida de re-imputacion dejo sin efecto). */
	List<PagoPrestamo> selectAnuladosPorMotivoDesde(String marca, java.time.LocalDateTime desde) throws Throwable;

	/** C33: pagos VIGENTES cuya observacion contiene la marca (las copias que creo la re-imputacion). */
	List<PagoPrestamo> selectVigentesPorObservacion(String marca) throws Throwable;

	// ========================================================================
	// SERVICIOS DE PAGO DE PRÉSTAMOS (§5.2 ESPECIFICACION-SERVICIOS-PAGO-PRESTAMOS.md)
	// ========================================================================

	/**
	 * Pagos VIGENTES (anulado IS NULL OR anulado = 0) de una cuota, ordenados por código ASC.
	 * REEMPLAZA el uso directo de selectByIdDetallePrestamo en el motor de pagos nuevo:
	 * los pagos anulados por un reverso NO deben contar en la reconstrucción de saldos.
	 *
	 * @param codigoDetallePrestamo Código del DetallePrestamo
	 * @return Lista de PagoPrestamo vigentes (vacía si no hay registros o si falla la consulta)
	 */
	List<PagoPrestamo> selectVigentesByIdDetallePrestamo(Long codigoDetallePrestamo);

	/**
	 * Datos escalares (SIN instanciar entidades) de los pagos VIGENTES (anulado IS NULL OR
	 * anulado = 0) de VARIAS cuotas en una sola consulta, mismo criterio que
	 * {@link #selectVigentesByIdDetallePrestamo(Long)}. Para calcular saldos en lote sin el
	 * N+1 de pedir los pagos cuota por cuota, y SIN la hidratación EAGER de
	 * {@code PagoPrestamo.prestamo}/{@code detallePrestamo}/{@code cargaArchivo} (los tres
	 * {@code @ManyToOne}, con lo suyo cada uno) que una consulta de entidades arrastra en
	 * cascada (docs/logica-negocio/crd/API-SALDOS-PRESTAMO.md).
	 *
	 * <p>Fragmenta internamente en bloques de 900 para no chocar con el límite de Oracle de
	 * 1000 elementos en {@code IN (...)} (ORA-01795).</p>
	 *
	 * <p>A propósito y al REVÉS de la convención de sus vecinos en esta clase, <b>NO atrapa la
	 * excepción</b>: una sola llamada cubre todo el lote de {@code calcularSaldosEnLote}, así
	 * que una falla acá es una falla real del lote entero, no la fila mala de un bucle que no
	 * debe abortar el resto. Debe propagarse como un 500 legítimo.</p>
	 *
	 * <p>El índice 7 (agregado el 2026-09-30, al FINAL, sin mover los seis anteriores) NO es
	 * {@code saldoOtros} crudo: es {@code saldoOtros} FILTRADO por tipo de pago — solo cuenta
	 * como "pago extra" / abono a capital si {@code PagoPrestamo.tipo} está en
	 * {@code TIPOS_PAGO_CON_ABONO_CAPITAL} (impl.). Corregido el mismo día: un pago tipo "DEP"
	 * (migración vieja del 2025-04-03) usa {@code saldoOtros} para otra cosa, y sumarlo como
	 * capital fabricaba un sobrante inexistente en 8 préstamos reales
	 * (API-PASE-A-PLAZO-VENCIDO.md §2). Verificado contra los llamadores existentes de este
	 * método (ninguno depende del largo del arreglo) antes de agregar el índice.</p>
	 *
	 * @param codigosDetallePrestamo Códigos de cuota (DetallePrestamo)
	 * @return Filas {@code Object[]{Long idDetallePrestamo, Double desgravamen,
	 *         Double moraPagada, Double interesVencidoPagado, Double interesPagado,
	 *         Double capitalPagado, Double valorSeguroIncendio, Double saldoOtrosComoCapital}},
	 *         ordenadas por cuota; lista vacía si {@code codigosDetallePrestamo} es nulo o vacío
	 * @throws Throwable Si ocurre algún error
	 */
	List<Object[]> selectDatosPagosVigentes(List<Long> codigosDetallePrestamo) throws Throwable;

	/**
	 * E-C: los pagos VIGENTES de esas cuotas con fecha Y registro posteriores al corte ({@code fecha >= corte+1} y {@code fechaRegistro >= corte+1}): los que el ⑦ al corte NO descuenta
	 * (la cuota estaba impaga al corte) y que, registrados antes de correr el cierre, no pudieron reversar la provisión que todavía no existía. Con el préstamo, su producto y su tipo.
	 */
	List<com.saa.model.crd.PagoPrestamo> selectPagosPosterioresAlCorte(List<Long> codigosDetallePrestamo, java.time.LocalDate corte) throws Throwable;

	/**
	 * C15 — {@link #selectDatosPagosVigentes(List)} restringido a los pagos con fecha
	 * {@code <= corte} (estado de la cartera al corte). Mismo orden de columnas.
	 */
	List<Object[]> selectDatosPagosVigentesAlCorte(List<Long> codigosDetallePrestamo, java.time.LocalDate corte)
			throws Throwable;

	/**
	 * Capital ABONADO (Σ {@code PGPRCPPG} de pagos vigentes) de las cuotas EN_MORA (5) o
	 * PARCIAL (6) de VARIOS préstamos, con UN {@code SUM} AGRUPADO en la base — una fila por
	 * préstamo, no una por pago. Tercio «en mora/parcial» de {@code capitalPagado}
	 * (docs/logica-negocio/crd/API-SALDOS-PRESTAMO.md §3bis): decisión del usuario 2026-09-10
	 * — de una cuota PAGADA o CANCELADA_ANTICIPADA se confía en {@code DTPRCPTL}, no en
	 * {@code PGPR} (la migración no siempre dejó completo el registro de pago de una cuota ya
	 * liquidada); ESE otro tercio sale de
	 * {@code DetallePrestamoDaoService#selectCapitalCuotasByPrestamos}.
	 *
	 * <p>⚠️ <b>PENDIENTE (1) NO entra acá, aunque tenga pagos vigentes registrados.</b> Segunda
	 * decisión del usuario, textual: <i>«para el caso de cuotas en estado pendientes, ahí
	 * aunque exista un valor de pago, se debe asumir que todo el capital de esa cuota no fue
	 * pagado»</i>. Una cuota PENDIENTE aporta 0 a {@code capitalPagado} sin importar qué diga
	 * {@code PGPR}. Tabla completa en §3bis: 4/7 → {@code d.capital}; 5/6 → esta consulta;
	 * 1 y cualquier otro estado (incluido {@code NULL}) → 0.</p>
	 *
	 * <p>La condición de estado {@code IN (:estadoEnMora, :estadoParcial)} NO es un detalle:
	 * sin ella se contaría capital que no corresponde (PENDIENTE) o dos veces el de las
	 * liquidadas, y {@code capitalPagado} dejaría de significar lo que pide el usuario.</p>
	 *
	 * <p>Llega al préstamo por {@code p.detallePrestamo.prestamo.codigo} (navega por la cuota),
	 * NO por {@code p.prestamo.codigo}: esa FK directa en {@code CRD.PGPR} puede venir
	 * {@code NULL} en pagos viejos, mientras que todo {@code PagoPrestamo} tiene una cuota y
	 * toda cuota tiene un préstamo.</p>
	 *
	 * <p>Mismo criterio de vigencia que {@link #selectVigentesByIdDetallePrestamo(Long)}, y
	 * las constantes de {@code EstadoCuotaPrestamo} (EN_MORA, PARCIAL) — no literales 5/6.
	 * Fragmenta internamente en bloques de 900 (ORA-01795).</p>
	 *
	 * <p>Un préstamo sin pagos vigentes de cuotas EN_MORA/PARCIAL NO genera fila (el
	 * {@code GROUP BY} no la produce); el llamador debe tratar la ausencia como 0.0, igual que
	 * un {@code SUM} sobre solo nulos (que Oracle devuelve como {@code NULL}, no como 0).</p>
	 *
	 * <p>A propósito y al REVÉS de la convención de sus vecinos en esta clase, <b>NO atrapa la
	 * excepción</b>: ver {@link #selectDatosPagosVigentes(List)}.</p>
	 *
	 * @param codigosPrestamo Códigos de préstamo
	 * @return Filas {@code Object[]{Long idPrestamo, Double sumaCapitalAbonado}}; SIN fila para
	 *         los préstamos sin pagos vigentes de cuotas EN_MORA/PARCIAL;
	 *         {@code sumaCapitalAbonado} puede venir {@code null} si todos esos pagos tienen el
	 *         capital en null
	 * @throws Throwable Si ocurre algún error
	 */
	List<Object[]> selectCapitalAbonadoEnMoraOParcialByPrestamos(List<Long> codigosPrestamo) throws Throwable;

	/**
	 * Pagos de un evento (para anulación/consulta), ordenados por código ASC.
	 *
	 * @param codigoEvento Código del EventoPrestamo (EVPR)
	 * @return Lista de PagoPrestamo del evento (vacía si no hay registros o si falla la consulta)
	 */
	List<PagoPrestamo> selectByEvento(Long codigoEvento);

	/**
	 * Cuenta los pagos VIGENTES (anulado IS NULL OR anulado = 0) de una cuota.
	 * El reverso del abono a capital lo usa para verificar que ninguna cuota generada por
	 * el evento tenga pagos antes de borrarla.
	 *
	 * @param codigoDetallePrestamo Código del DetallePrestamo
	 * @return Cantidad de pagos vigentes (0 si no hay o si falla la consulta)
	 */
	Long contarVigentesByIdDetallePrestamo(Long codigoDetallePrestamo);

	/**
	 * Pagos VIGENTES (anulado IS NULL OR anulado = 0) generados por una carga Petro
	 * (CRD.CRAR), ordenados por código ASC. Base del asiento de APLICACION del cobro de
	 * Petro en dos pasos — ver {@code CobroPetroContableService.contabilizarAplicacion} y
	 * {@code docs/logica-negocio/crd/sql/DDL-TRAZABILIDAD-CARGA-PETRO.sql}.
	 *
	 * @param idCarga Código de la carga (CRD.CRAR)
	 * @return Lista de PagoPrestamo vigentes; VACÍA si la carga no generó pagos o es anterior
	 *         al 2026-08-28 (CRARCDGO sin backfill)
	 * @throws Throwable Si ocurre algún error
	 */
	List<PagoPrestamo> selectVigentesByCargaArchivo(Long idCarga) throws Throwable;

	/**
	 * Cuenta TODOS los pagos de una cuota, incluidos los ANULADOS — a diferencia de
	 * {@link #contarVigentesByIdDetallePrestamo}, este método NO filtra por {@code anulado}.
	 * Un {@code PagoPrestamo} anulado sigue siendo una fila con FK a esa cuota: si la cuota
	 * desaparece, esa fila queda huérfana igual, aunque no cuente para saldos.
	 *
	 * <p><b>Guarda de borrado, no de saldos.</b> Este método existe para que
	 * {@code generarTablaAmortizacion(..., regenerar = true)} decida si puede borrar y
	 * recrear las cuotas de {@code CRD.DTPR}. Por eso, a propósito y al REVÉS de la
	 * convención de sus vecinos en este archivo, <b>NO atrapa la excepción</b>: la propaga
	 * ({@code throws Throwable}, sin {@code catch}). Una guarda de borrado que ante un error
	 * de consulta devolviera 0 le diría a la llamadora "adelante, no hay pagos" cuando en
	 * realidad no se pudo verificar — y borraría cuotas con pagos. No "uniformizar" este
	 * método con {@link #contarVigentesByIdDetallePrestamo} ni con los demás de esta clase:
	 * el catch-y-devolver-vacío es intencional en ellos y sería un bug acá.
	 *
	 * @param codigoDetallePrestamo Código del DetallePrestamo
	 * @return Cantidad total de pagos (vigentes + anulados) de la cuota
	 * @throws Throwable Si ocurre algún error en la consulta — se propaga, nunca se traga
	 */
	long countByIdDetallePrestamo(Long codigoDetallePrestamo) throws Throwable;

	/**
	 * Aplicado a préstamos de una carga Petro, agregado POR ENTIDAD (partícipe), con el
	 * desglose manual/automático por el que sale de la brecha — API-AUDITORIA-BANDAS.md §4
	 * ({@code GET /rest/dsbn/diferencia}), sql/184 bloque 3. El desglose usa el prefijo
	 * estable de {@code PGPROBSR} que dejó {@code e7b76c8}: {@code 'AFECTACION_MANUAL:%'} es
	 * manual, cualquier otra cosa (incluido {@code null}) es automático.
	 *
	 * @param idCarga Código de la carga (CRD.CRAR)
	 * @return Filas {@code Object[]{Long idEntidad, Double aplicadoManual, Double
	 *         aplicadoAutomatico, Double aplicadoTotal}}; VACÍA si la carga no generó pagos
	 * @throws Throwable Si ocurre algún error
	 */
	List<Object[]> selectAplicadoPorEntidadEnCarga(Long idCarga) throws Throwable;

	/**
	 * Última fecha de pago VIGENTE (anulado IS NULL OR anulado = 0) de VARIOS préstamos, con un
	 * {@code MAX(p.fecha)} AGRUPADO en la base — una fila por préstamo, no una por pago. Para
	 * {@code DeclaracionPlazoVencidoServiceImpl#construirCuadro} (API-PASE-A-PLAZO-VENCIDO.md
	 * §3): en préstamos migrados, {@code DetallePrestamo.fechaPagado} suele venir {@code null}
	 * aunque el préstamo sí tenga pagos reales en {@code CRD.PGPR}; esta consulta es la fuente
	 * verdadera de "última fecha de cobro", con {@code fechaPagado} como respaldo cuando el
	 * préstamo no tiene ningún pago vigente.
	 *
	 * <p>Llega al préstamo por {@code p.detallePrestamo.prestamo.codigo} (navega por la cuota),
	 * NO por {@code p.prestamo.codigo}: esa FK directa puede venir {@code NULL} en pagos viejos
	 * (mismo criterio que {@link #selectCapitalAbonadoEnMoraOParcialByPrestamos}).</p>
	 *
	 * <p>Fragmenta internamente en bloques de 900 (ORA-01795). Un préstamo sin ningún pago
	 * vigente NO genera fila; el llamador trata la ausencia como "usar el respaldo".</p>
	 *
	 * <p>A propósito y al REVÉS de la convención de sus vecinos en esta clase, <b>NO atrapa la
	 * excepción</b>: ver {@link #selectDatosPagosVigentes(List)}.</p>
	 *
	 * @param codigosPrestamo Códigos de préstamo
	 * @return Filas {@code Object[]{Long idPrestamo, LocalDateTime maxFecha}}; SIN fila para los
	 *         préstamos sin pagos vigentes
	 * @throws Throwable Si ocurre algún error
	 */
	List<Object[]> selectMaxFechaPagoByPrestamos(List<Long> codigosPrestamo) throws Throwable;

	/**
	 * Pagos VIGENTES del ESQUEMA VIEJO de una carga Petro: sin {@code CRARCDGO} (anteriores a la
	 * trazabilidad del 2026-08-28), donde la carga solo figura en la observación con la forma
	 * {@code "Pago cuota #N - Mes M/AAAA - Carga N [CargaArchivo: N]"}. Se filtra por el sufijo
	 * {@code "[CargaArchivo: N]"} (con corchetes, para que la 35 no arrastre a la 352). Base de
	 * la anulación del reproceso de una carga — {@code ReprocesoCargaPetroService}, ver
	 * {@code docs/logica-negocio/petro/REPROCESO-CARGA-PETRO.md}.
	 *
	 * <p>Medido en la base del proyecto (2026-10-28): la carga 352 tiene 1.313 pagos así,
	 * todos con {@code PRSTCDGO} NULO — el préstamo se resuelve por la cuota.</p>
	 *
	 * @param idCarga Código de la carga (CRD.CRAR)
	 * @return Pagos vigentes sin enlace cuya observación nombra la carga; vacía si no hay
	 * @throws Throwable Si ocurre algún error (NO se absorbe: es la base de una anulación)
	 */
	List<PagoPrestamo> selectVigentesLegadoPorObservacionCarga(Long idCarga) throws Throwable;

	/**
	 * Mayor número de corrida de reproceso estampado en {@code PGPRMTAN} con la etiqueta
	 * {@code "REPROCESO carga N corrida M"} para la carga dada; {@code null} si nunca se
	 * reprocesó. La siguiente corrida es este valor + 1 (junto con el gemelo de
	 * {@code AporteDaoService}, se toma el máximo de los dos).
	 *
	 * @param idCarga Código de la carga (CRD.CRAR)
	 * @return Máximo M encontrado, o {@code null}
	 * @throws Throwable Si ocurre algún error
	 */
	Integer selectMaxCorridaReproceso(Long idCarga) throws Throwable;

	/**
	 * D-025 (reproceso de carga Petro): pagos de préstamo MIGRADOS de Delta con fecha dentro del
	 * mes de la carga, sobre cuotas de préstamos cuyo partícipe tiene fila en la carga para el
	 * mismo producto. Criterio estricto de "migrado": {@code PGPRTPOO = 'MIGRACION'},
	 * observación de migración ("Pago cargado desde Excel - Migracion de datos"), sin carga
	 * ({@code CRARCDGO} nulo), sin evento ({@code EVPRCDGO} nulo) y vigente. El préstamo se
	 * resuelve por la cuota ({@code PGPR.PRSTCDGO} puede venir nulo).
	 *
	 * <p>No decide nada: el llamador compara, por rol y producto, la suma de estos pagos con el
	 * descuento real de la fila ({@code PXCADSDO}) al centavo y anula solo los grupos que
	 * coinciden con descuento mayor que cero.</p>
	 *
	 * @param idCarga Código de la carga (CRD.CRAR)
	 * @param desde   Primer día del mes de la carga
	 * @param hasta   Último día del mes de la carga
	 * @return Filas {@code [idPago (Long), rolPetro (Long), codigoProductoPetro (String),
	 *         valorConDesgravamen (Double), descuentoFila (Double), idPrestamo (Long),
	 *         numeroCuota (Long)]}, ordenadas por rol, producto y pago
	 * @throws Throwable Si ocurre algún error (NO se absorbe: es la base de una anulación)
	 */
	List<Object[]> selectMigradosDelMesConFilaEnCarga(Long idCarga, java.time.LocalDate desde,
			java.time.LocalDate hasta) throws Throwable;

}
