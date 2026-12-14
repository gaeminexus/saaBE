package com.saa.ejb.crd.dao;

import java.time.LocalDateTime;
import java.util.List;

import com.saa.basico.util.EntityDao;
import com.saa.model.crd.DetallePrestamo;

import jakarta.ejb.Local;

@Local
public interface DetallePrestamoDaoService extends EntityDao<DetallePrestamo> {
	
	/**
	 * Consulta los detalles de préstamo en un rango de fechas.
	 * @param fechaDesde: 	Fecha de inicio del rango.
	 * @param fechaHasta: 	Fecha de fin del rango.
	 * @return: 			Lista de DetallePrestamo que caen dentro del rango de fechas especificado.
	 * @throws Throwable: 	Si ocurre algún error durante la consulta.
	 */
	List<DetallePrestamo> selectByRangoFechas(LocalDateTime fechaDesde, LocalDateTime fechaHasta) throws Throwable;

	/**
	 * Busca la cuota de un préstamo en un mes/año específico.
	 * Usado en FASE 2 para encontrar la cuota correspondiente a un registro del archivo.
	 * @param codigoPrestamo Código del préstamo
	 * @param mes Mes de vencimiento (1-12)
	 * @param anio Año de vencimiento
	 * @return Lista de cuotas que vencen en ese mes/año
	 * @throws Throwable Si ocurre algún error
	 */
	List<DetallePrestamo> selectByPrestamoYMesAnio(Long codigoPrestamo, Integer mes, Integer anio) throws Throwable;

	/**
	 * Obtiene todas las cuotas (tabla de amortización) de un préstamo.
	 * @param codigoPrestamo Código del préstamo
	 * @return Lista de todas las cuotas del préstamo ordenadas por número de cuota
	 * @throws Throwable Si ocurre algún error
	 */
	List<DetallePrestamo> selectByPrestamo(Long codigoPrestamo) throws Throwable;

	/**
	 * Las cuotas de un préstamo que NO están PAGADAS ni CANCELADAS ANTICIPADAMENTE (estado nulo incluido), ordenadas por número de cuota. Es lo que
	 * {@link #selectByPrestamo(Long)} devuelve menos esas dos, con el filtro en el SELECT: no se traen ni quedan administradas las cuotas que el llamador descartaría.
	 * A diferencia de aquel, NO absorbe errores.
	 */
	List<DetallePrestamo> selectNoPagadasByPrestamo(Long codigoPrestamo) throws Throwable;

	/**
	 * Para G44 ex-jubilados: SUM de cuota de cuotas en estado pagado (estado=4)
	 * cuya fechaVencimiento esté entre fechaInicio y fechaFin, agrupado por entidad (via prestamo).
	 * Retorna Object[]{Long codigoEntidad, Double sumaCuotas}.
	 */
	List<Object[]> selectSumaCuotasPagadasPorEntidad(LocalDateTime fechaInicio, LocalDateTime fechaFin) throws Throwable;

	/**
	 * Para G48: Obtiene la menor cuota (MIN numeroCuota) de un préstamo con estado activo
	 * (2=activa, 3=emitida, 4=pagada, 5=en mora, 6=parcial) y fechaVencimiento <= fechaCorte.
	 * @param codigoPrestamo Código del préstamo
	 * @param fechaCorte Fecha de corte (último día del mes de ejecución)
	 * @return DetallePrestamo con menor numeroCuota que cumple condiciones, o null
	 */
	DetallePrestamo selectMenorCuotaActiva(Long codigoPrestamo, LocalDateTime fechaCorte) throws Throwable;

	/**
	 * Para G48 GRUPO 1: Obtiene todas las cuotas con fechaVencimiento dentro del mes de ejecución
	 * y estado diferente de 7 (canceladoAnticipado).
	 * @param codigoPrestamo Código del préstamo
	 * @param fechaInicio Primer día del mes de ejecución
	 * @param fechaFin Último día del mes de ejecución
	 * @return Lista de cuotas que cumplen condiciones
	 */
	List<DetallePrestamo> selectCuotasDelMes(Long codigoPrestamo, LocalDateTime fechaInicio, LocalDateTime fechaFin) throws Throwable;

	/**
	 * Para G48 GRUPO 2: Obtiene la menor cuota (MIN numeroCuota) con fechaVencimiento anterior
	 * al primer día del mes de ejecución y estado en (2=activa, 3=emitida, 5=en mora, 6=parcial).
	 * Solo aplica si el préstamo está en estado 8 (plazo vencido), 2 (vigente) u 11 (en mora).
	 * @param codigoPrestamo Código del préstamo
	 * @param fechaInicio Primer día del mes de ejecución
	 * @return DetallePrestamo con menor numeroCuota que cumple condiciones, o null
	 */
	DetallePrestamo selectMenorCuotaAnteriorAlMes(Long codigoPrestamo, LocalDateTime fechaInicio) throws Throwable;

	/**
	 * G48 GRUPO 1 GLOBAL: Todas las cuotas con fechaVencimiento en el mes (BETWEEN) y estado = 4 (pagada).
	 * Un query a BD devuelve todos los registros necesarios con el préstamo ya cargado.
	 */
	List<DetallePrestamo> selectCuotasDelMesGlobal(LocalDateTime fechaInicio, LocalDateTime fechaFin) throws Throwable;

	/**
	 * G48 GRUPO 2 GLOBAL: La menor cuota por préstamo (MIN numeroCuota) con fechaVencimiento < fechaInicio,
	 * estado IN (2,3,5,6) y préstamo.estadoPrestamo IN (2,8,11).
	 * Usa subquery MIN para traer solo una cuota por préstamo.
	 */
	List<DetallePrestamo> selectMenorCuotaAnteriorAlMesGlobal(LocalDateTime fechaInicio, LocalDateTime fechaFin) throws Throwable;

	/**
	 * Obtiene solo las cuotas NO pagadas ni canceladas anticipadamente de un préstamo.
	 * ✅ OPTIMIZACIÓN: Filtra directamente en la BD en lugar de traer todas las cuotas a memoria.
	 * @param codigoPrestamo Código del préstamo
	 * @return Lista de cuotas pendientes ordenadas por número de cuota
	 * @throws Throwable Si ocurre algún error
	 */
	List<DetallePrestamo> selectCuotasNoPagadasByPrestamo(Long codigoPrestamo) throws Throwable;

	/**
	 * Obtiene la mínima cuota NO pagada (por número de cuota) de un préstamo. C33: mismo criterio que
	 * {@link #selectCuotasPendientesByPrestamoOrdenadas(Long)} (incluye la 4 sin respaldo desde el arranque).
	 * ✅ OPTIMIZACIÓN: Usa subconsulta con MIN() para traer solo la primera cuota pendiente.
	 * @param codigoPrestamo Código del préstamo
	 * @return Lista con la cuota pendiente más antigua (por número de cuota), o lista vacía si no hay pendientes
	 * @throws Throwable Si ocurre algún error
	 */
	List<DetallePrestamo> selectMinCuotaNoPagadaByPrestamo(Long codigoPrestamo) throws Throwable;

	/**
	 * Cuenta el total de cuotas de un préstamo.
	 * Se usa para validar que el préstamo realmente tenga tabla de amortización
	 * antes de decidir que "todas sus cuotas están pagadas".
	 * @param codigoPrestamo Código del préstamo
	 * @return Cantidad total de cuotas del préstamo
	 * @throws Throwable Si ocurre algún error
	 */
	Long contarCuotasByPrestamo(Long codigoPrestamo) throws Throwable;

	/**
	 * Cuenta las cuotas de un préstamo que NO están PAGADAS ni CANCELADAS ANTICIPADAMENTE. C33: más las PAGADAS sin
	 * respaldo desde el arranque (mismo criterio que {@link #selectCuotasPendientesByPrestamoOrdenadas(Long)}): un
	 * préstamo con una marca sin pagos no se cancela.
	 * Incluye explícitamente las cuotas con estado NULL (en SQL, NULL NOT IN (...) es NULL
	 * y quedarían fuera del conteo, lo que haría creer que el préstamo está totalmente pagado).
	 * @param codigoPrestamo Código del préstamo
	 * @return Cantidad de cuotas pendientes (0 si todas están pagadas/canceladas)
	 * @throws Throwable Si ocurre algún error
	 */
	Long contarCuotasPendientesByPrestamo(Long codigoPrestamo) throws Throwable;

	/**
	 * G49 GRUPO 1: Préstamos cuya cuota con mayor numeroCuota esté dentro del mes
	 * y sea de estado pagada (4). Indica que la última cuota del préstamo fue pagada en el mes → cancelación normal.
	 */
	List<DetallePrestamo> selectMaxCuotaPagadaDelMesGlobal(java.time.LocalDateTime fechaInicio, java.time.LocalDateTime fechaFin) throws Throwable;

	/**
	 * G49 GRUPO 2: Préstamos en estadoPrestamo=4 (cancelado anticipado) cuya cuota
	 * con mayor numeroCuota pagada (estado=4) esté dentro del mes.
	 */
	List<DetallePrestamo> selectMaxCuotaPagadaCanceladoAnticipadoDelMesGlobal(java.time.LocalDateTime fechaInicio, java.time.LocalDateTime fechaFin) throws Throwable;

	/**
	 * G48 GRUPO 2: Suma capital e interés de todas las cuotas desde la cuota incluida
	 * hasta la máxima cuota con fechaVencimiento <= fechaFin (último día del período).
	 * @param codigoPrestamo Código del préstamo
	 * @param numeroCuotaInicio Número de cuota desde donde iniciar la suma (incluida)
	 * @param fechaFin Último día del período de ejecución
	 * @return Object[]{Double sumaCapital, Double sumaInteres}
	 */
	Object[] selectSumaCapitalInteresGrupo2(Long codigoPrestamo, Double numeroCuotaInicio, LocalDateTime fechaFin) throws Throwable;

	/**
	 * Calculo de interés por mora: obtiene todas las cuotas desde la cuota de origen
	 * (inclusive) hasta la máxima cuota con fechaVencimiento <= fechaHasta.
	 * Retorna para cada cuota: capital, fechaVencimiento y tasa de interés nominal del préstamo.
	 * @param codigoCuotaOrigen Código (PK) de la cuota desde la que se comienza a sumar
	 * @param fechaHasta        Fecha hasta la que se considera el vencimiento (último día del período)
	 * @return Lista de Object[]{Double capital, LocalDateTime fechaVencimiento, Double interesNominal}
	 */
	List<Object[]> selectCuotasParaMora(Long codigoCuotaOrigen, LocalDateTime fechaHasta) throws Throwable;

	/**
	 * OPTIMIZACIÓN BATCH: Calcula suma de capital e interés del grupo 2 para múltiples préstamos.
	 * El SUM/GROUP BY ocurre en la BD; solo se transfiere 1 fila por préstamo.
	 * @param codigosCuotasOrigen PKs (codigo) de las cuotas origen de cada préstamo del grupo 2
	 * @param fechaFin Fecha límite (último instante del mes de ejecución)
	 * @return Lista de Object[]{Long codigoPrestamo, Double sumaCapital, Double sumaInteres}
	 */
	List<Object[]> selectSumaCapitalInteresGrupo2Batch(List<Long> codigosCuotasOrigen, LocalDateTime fechaInicio, LocalDateTime fechaFin) throws Throwable;

	/**
	 * OPTIMIZACIÓN BATCH: Calcula interés de mora para múltiples cuotas en una sola consulta.
	 * Retorna: codigoCuotaOrigen, interesMora
	 * @param codigosCuotas Lista de códigos de cuotas origen
	 * @param fechaHasta Fecha límite
	 * @return Lista de Object[]{Long codigoCuota, Double interesMora}
	 */
	List<Object[]> calcularInteresMoraBatch(List<Long> codigosCuotas, LocalDateTime fechaHasta) throws Throwable;

	/**
	 * CCPM: Obtiene todas las cuotas futuras (numeroCuota y capital) de múltiples préstamos en un solo query.
	 * Solo trae cuotas con estado != 4 (no pagadas) y estado != 7 (no canceladas anticipadas).
	 * Retorna ordenado por (codigoPrestamo, numeroCuota) para facilitar el cálculo de offsets.
	 * @param codigosPrestamos Lista de códigos de préstamo
	 * @param fechaEjecucion   Fecha fin del mes de ejecución; solo cuotas con fechaVencimiento > fechaEjecucion
	 * @return Lista de Object[]{Long codigoPrestamo, Double numeroCuota, Double capital}
	 */
	List<Object[]> selectCapitalCuotasFuturasBatch(List<Long> codigosPrestamos, java.time.LocalDateTime fechaEjecucion) throws Throwable;

	/**
	 * CCPM Grupo 2: Para una lista de préstamos, obtiene las cuotas cuya
	 * fechaVencimiento >= fechaInicio del mes de ejecución, estado != 4 y != 7,
	 * ordenadas por (codigoPrestamo ASC, numeroCuota ASC).
	 * El índice 0 del resultado corresponde a la cuota del mes de ejecución (bucket 1-30 días).
	 * @param codigosPrestamos Lista de códigos de préstamo del Grupo 2
	 * @param fechaInicio      Primer instante del mes de ejecución
	 * @return Lista de Object[]{Long codigoPrestamo, Double numeroCuota, Double capital}
	 */
	List<Object[]> selectCapitalCuotasDesdeInicioMesBatch(List<Long> codigosPrestamos,
		java.time.LocalDateTime fechaInicio) throws Throwable;

	/**
	 * CCPM / G48 Grupo 2: Para una lista de préstamos, obtiene la cuota cuya
	 * fechaVencimiento cae dentro del mes de ejecución (BETWEEN fechaInicio y fechaFin),
	 * retornando saldoInicialCapital y capital para calcular el valorPorVencer correcto.
	 * Si un préstamo tiene más de una cuota en el mes, se toma la de menor numeroCuota.
	 * @param codigosPrestamos Lista de códigos de préstamo del Grupo 2
	 * @param fechaInicio      Primer instante del mes de ejecución
	 * @param fechaFin         Último instante del mes de ejecución
	 * @return Lista de Object[]{Long codigoPrestamo, Double saldoInicialCapital, Double capital}
	 */
	List<Object[]> selectSaldoInicialCapitalDelMesBatch(List<Long> codigosPrestamos,
		LocalDateTime fechaInicio, LocalDateTime fechaFin) throws Throwable;

	/**
	 * CCPM: Calcula el interés de mora únicamente de la cuota cuya fechaVencimiento
	 * cae dentro del mes del reporte (BETWEEN fechaInicio y fechaFin), para cada préstamo.
	 * Fórmula: capital × (interesNominal / 100.0 / 360.0) × diasMora
	 * donde diasMora = días entre fechaVencimiento de esa cuota y fechaFin.
	 * @param codigosPrestamos Lista de códigos de préstamo
	 * @param fechaInicio      Primer instante del mes de ejecución
	 * @param fechaFin         Último instante del mes de ejecución
	 * @return Lista de Object[]{Long codigoPrestamo, Double interesMoraDelMes}
	 */
	List<Object[]> calcularInteresMoraDelMesBatch(List<Long> codigosPrestamos,
		LocalDateTime fechaInicio, LocalDateTime fechaFin) throws Throwable;

	// ========================================================================
	// SERVICIOS DE PAGO DE PRÉSTAMOS (§5.2 ESPECIFICACION-SERVICIOS-PAGO-PRESTAMOS.md)
	// ========================================================================

	/**
	 * Cuotas pendientes de un préstamo, ordenadas por numeroCuota ASC.
	 * Pendiente = estado IS NULL OR estado NOT IN (4 PAGADA, 7 CANCELADA_ANTICIPADA), <b>más</b> (C33, punto 1) las
	 * PAGADAS con vencimiento desde {@code PrelacionCuotas.desde()} cuyo capital + interés no cubren sus pagos
	 * vigentes (marca sin pagos). A diferencia de selectCuotasNoPagadasByPrestamo, incluye explícitamente las cuotas
	 * con estado NULL (en JPQL "NULL NOT IN (...)" descarta la fila).
	 * @param codigoPrestamo Código del préstamo
	 * @return Lista de cuotas pendientes ordenadas; vacía si no hay o si falla la consulta
	 * @throws Throwable Si ocurre algún error
	 */
	List<DetallePrestamo> selectCuotasPendientesByPrestamoOrdenadas(Long codigoPrestamo) throws Throwable;

	/**
	 * C33 (puntos 1 y 2): cuotas con saldo POSIBLE de un préstamo, ordenadas por numeroCuota ASC — las pendientes por
	 * estado (nulo o distinto de 4/7) <b>y</b> las PAGADAS (4) con vencimiento {@code >= desde} cuyo capital + interés
	 * no cubren sus pagos vigentes con fecha {@code <= corte} (marca sin pagos de Delta 21, o saldada por un pago con
	 * fecha posterior al corte). Las 7 nunca entran (ver {@code PrelacionCuotas}). El saldo exacto lo calcula el motor.
	 *
	 * @param codigoPrestamo Código del préstamo
	 * @param desde          Primer vencimiento de la regla de las 4 ({@code null} = ninguno: solo por estado)
	 * @param corte          Fecha de corte de los pagos ({@code null} = todos los pagos vigentes)
	 * @return Cuotas ordenadas; vacía si no hay. A diferencia de las consultas de arriba, un error de base se propaga.
	 * @throws Throwable Si ocurre algún error
	 */
	List<DetallePrestamo> selectCuotasConSaldoPosibleOrdenadas(Long codigoPrestamo, java.time.LocalDate desde,
		LocalDateTime corte) throws Throwable;

	/**
	 * C33 (punto 6): control de prelación AL CORTE de toda la cartera, solo lectura. Una fila por préstamo vivo al
	 * corte que tenga una cuota con capital + interés sin cubrir al corte (pendiente por estado, o 4 con vencimiento
	 * desde {@code desde}) y una cuota POSTERIOR con capital o interés pagado al corte por pagos vigentes no exentos
	 * (ni PRECANCELACION, ni ABONO_CAPITAL, ni ACUERDO_CONDONACION, ni PGPRSLOT &gt; 0). Pagos al corte =
	 * {@code PGPRFCHA <= corte} (o sin fecha). El seguro de incendio, el desgravamen y la mora no cuentan: la carga
	 * Petro aplica el HS por cuota y la mora la recalcula el proceso diario después del pago. Además (tipo
	 * {@code SOBREIMPUTADA}) las cuotas con vencimiento desde {@code desde} cuyos pagos al corte pagan más capital o
	 * más interés que la cuota, con algún pago no exento (el efecto de un pago anterior aplicado a una cuota que un pago
	 * de fecha posterior ya saldaba, regla del punto 2).
	 *
	 * @param desde Primer vencimiento de la regla de las 4
	 * @param corte Fecha de corte (inclusive)
	 * @return Filas {@code [PRSTCDGO, PRSTIDAS, PRSTIDST, cuota, capital + interés pendiente (PRELACION) o pagado de
	 *         más (SOBREIMPUTADA), primera cuota posterior con pagos (o nulo), cuotas, valor, tipo]} (Long, Long, Long,
	 *         Long, Double, Long, Long, Double, String), ordenadas por préstamo; un préstamo puede salir dos veces
	 * @throws Throwable Si ocurre algún error
	 */
	List<Object[]> selectControlPrelacionAlCorte(java.time.LocalDate desde, java.time.LocalDate corte) throws Throwable;

	/**
	 * Lote 10: el mismo control, acotado a UN préstamo (fuente única de los criterios de C33: lo usa la re-imputación para decidir si
	 * actúa y para comprobar que el préstamo quedó sin rotura). {@code idPrestamo = null} = todos, igual que el de dos parámetros.
	 * Hace flush antes de leer, para ver los cambios pendientes de la transacción.
	 */
	List<Object[]> selectControlPrelacionAlCorte(java.time.LocalDate desde, java.time.LocalDate corte, Long idPrestamo) throws Throwable;

	/**
	 * Datos escalares (SIN instanciar entidades) de las cuotas pendientes de VARIOS préstamos,
	 * mismo criterio EXACTO que {@link #selectCuotasPendientesByPrestamoOrdenadas(Long)}:
	 * estado IS NULL OR estado NOT IN (4 PAGADA, 7 CANCELADA_ANTICIPADA). Para calcular saldos
	 * en lote sin el N+1 de pedir las cuotas préstamo por préstamo, y SIN la hidratación EAGER
	 * de {@code DetallePrestamo.prestamo} (→ {@code Entidad}/{@code Producto}/{@code Filial}/
	 * {@code MotivoPrestamo}, y los de {@code Entidad}) que una consulta de entidades arrastra
	 * en cascada (docs/logica-negocio/crd/API-SALDOS-PRESTAMO.md).
	 *
	 * {@code d.prestamo.codigo} en JPQL usa la FK directa, no hace join a {@code Prestamo}.
	 *
	 * <p>Fragmenta internamente en bloques de 900 para no chocar con el límite de Oracle de
	 * 1000 elementos en {@code IN (...)} (ORA-01795).</p>
	 *
	 * @param codigosPrestamo Códigos de préstamo
	 * @return Filas {@code Object[]{Long idPrestamo, Long idCuota, Double desgravamen,
	 *         Double mora, Double interesVencido, Double interes, Double capital,
	 *         Double valorSeguroIncendio, Double total, LocalDateTime fechaVencimiento}},
	 *         ordenadas por préstamo y luego por numeroCuota ASC; lista vacía si
	 *         {@code codigosPrestamo} es nulo o vacío, o si no hay ninguna
	 * @throws Throwable Si ocurre algún error
	 */
	List<Object[]> selectDatosSaldoCuotasPendientes(List<Long> codigosPrestamo) throws Throwable;

	/**
	 * Para VARIOS préstamos, en UNA consulta agregada (una fila por préstamo, no una por
	 * cuota): el capital de las cuotas LIQUIDADAS y el capital de TODAS las cuotas. Las dos
	 * mitades de {@code capitalPagado} que dependen de cuotas, no de pagos
	 * (docs/logica-negocio/crd/API-SALDOS-PRESTAMO.md §3bis):
	 *
	 * <ul>
	 *   <li><b>capitalLiquidado</b> (Σ {@code DTPRCPTL} donde la cuota está PAGADA o
	 *       CANCELADA_ANTICIPADA): decisión del usuario 2026-09-10 — de una cuota liquidada se
	 *       confía en {@code DTPRCPTL}, no en sus pagos (la base viene de una migración y
	 *       {@code CRD.PGPR} no siempre está completo para cuotas ya liquidadas). Se usa para
	 *       TODO préstamo salvo el caso de abajo.</li>
	 *   <li><b>capitalTotal</b> (Σ {@code DTPRCPTL} de TODAS las cuotas, sin filtrar por
	 *       estado): segunda decisión del usuario — un préstamo con {@code idEstado}
	 *       CANCELADO_ANTICIPADO (4) da por pagado TODO su capital, sin mirar el estado de cada
	 *       cuota (hay cuotas mal marcadas en préstamos precancelados, defecto P21). Se usa
	 *       SÓLO cuando el préstamo está en ese estado — el llamador decide cuál de las dos
	 *       columnas usar, esta consulta trae ambas siempre.</li>
	 * </ul>
	 *
	 * <p>El tercio restante de {@code capitalPagado} (cuotas EN_MORA/PARCIAL) sale de
	 * {@code PagoPrestamoDaoService#selectCapitalAbonadoEnMoraOParcialByPrestamos}.</p>
	 *
	 * <p>Mismo par de estados de cuota que {@link #selectCuotasPendientesByPrestamoOrdenadas(Long)}
	 * (PAGADA, CANCELADA_ANTICIPADA) para {@code capitalLiquidado} — reusadas, no literales.</p>
	 *
	 * <p>Fragmenta internamente en bloques de 900 (ORA-01795). Un préstamo sin ninguna cuota
	 * NO genera fila (el {@code GROUP BY} no la produce); el llamador trata la ausencia como
	 * 0.0 en las dos columnas.</p>
	 *
	 * @param codigosPrestamo Códigos de préstamo
	 * @return Filas {@code Object[]{Long idPrestamo, Double capitalLiquidado, Double
	 *         capitalTotal}}; SIN fila para los préstamos sin ninguna cuota
	 * @throws Throwable Si ocurre algún error
	 */
	List<Object[]> selectCapitalCuotasByPrestamos(List<Long> codigosPrestamo) throws Throwable;

	/**
	 * Cuotas del préstamo con numeroCuota &gt; :numeroCuotaExclusivo, de cualquier estado,
	 * ordenadas por numeroCuota ASC. Se usa en la re-amortización del abono a capital.
	 * @param codigoPrestamo       Código del préstamo
	 * @param numeroCuotaExclusivo Número de cuota a partir del cual (exclusivo) se listan
	 * @return Lista de cuotas ordenadas; vacía si no hay o si falla la consulta
	 * @throws Throwable Si ocurre algún error
	 */
	List<DetallePrestamo> selectCuotasByPrestamoDesdeNumero(Long codigoPrestamo, Double numeroCuotaExclusivo) throws Throwable;

	/**
	 * Cuota PAGADA (estado = 4) con mayor numeroCuota del préstamo, o null si no hay ninguna.
	 * Es la cuota ANCLA donde el abono a capital y la precancelación acumulan saldoOtros.
	 * @param codigoPrestamo Código del préstamo
	 * @return Última cuota pagada, o null
	 * @throws Throwable Si ocurre algún error
	 */
	DetallePrestamo selectUltimaCuotaPagada(Long codigoPrestamo) throws Throwable;

	/**
	 * Cuotas pendientes con fechaVencimiento &lt;= :fechaCorte (deuda exigible),
	 * ordenadas por numeroCuota ASC. C33c: pendiente por SALDO REAL, la regla C33 de
	 * {@link #selectCuotasPendientesByPrestamoOrdenadas}: estado IS NULL OR estado NOT IN (4, 7), más la PAGADA (4)
	 * con vencimiento desde el arranque y capital + interés sin cubrir por sus pagos vigentes (marca sin respaldo).
	 * @param codigoPrestamo Código del préstamo
	 * @param fechaCorte     Fin del día de la fecha de precancelación
	 * @return Lista de cuotas exigibles ordenadas; vacía si no hay o si falla la consulta
	 * @throws Throwable Si ocurre algún error
	 */
	List<DetallePrestamo> selectCuotasExigibles(Long codigoPrestamo, LocalDateTime fechaCorte) throws Throwable;

	// ========================================================================
	// PROCESO DIARIO DE INTERÉS DE MORA
	// ========================================================================

	/**
	 * Códigos de los préstamos que tienen al menos una cuota VENCIDA e impaga a la fecha.
	 *
	 * Cuota pendiente (estado IS NULL OR NOT IN (4, 7)) con fechaVencimiento anterior a la
	 * fecha de corte, en préstamos con <b>idEstado IN (2 VIGENTE, 11 EN_MORA)</b>.
	 *
	 * <p><b>DE_PLAZO_VENCIDO(8) queda FUERA a propósito</b> (corregido el 2026-08-24). Estuvo
	 * incluido desde el 2026-08-14, copiando el universo del Grupo 2 del G48, y fue un
	 * defecto: el proceso diario reclasificaba a EN_MORA(11) todos los préstamos que estaban
	 * en DE PLAZO VENCIDO. <b>El G48 solo LEE; este proceso ESCRIBE el estado del préstamo</b>,
	 * así que no pueden compartir universo.</p>
	 *
	 * <p>Este método lo usa ÚNICAMENTE {@code ProcesoMoraPrestamoServiceImpl}. Si algún día lo
	 * necesita un reporte, que no lo reutilice: un reporte que quiera incluir el 8 necesita su
	 * propia consulta.</p>
	 *
	 * @param fechaCorte Instante de corte (para el proceso diario, hoy)
	 * @return Códigos de préstamo, ordenados; vacía si no hay o si falla la consulta
	 * @throws Throwable Si ocurre algún error
	 */
	List<Long> selectPrestamosConCuotasVencidas(LocalDateTime fechaCorte) throws Throwable;

	/**
	 * Cuotas VENCIDAS e impagas de un préstamo a la fecha de corte, ordenadas por numeroCuota.
	 * Es el detalle del universo de {@link #selectPrestamosConCuotasVencidas(LocalDateTime)}.
	 *
	 * @param codigoPrestamo Código del préstamo
	 * @param fechaCorte     Instante de corte
	 * @return Lista de cuotas vencidas; vacía si no hay o si falla la consulta
	 * @throws Throwable Si ocurre algún error
	 */
	List<DetallePrestamo> selectCuotasVencidasByPrestamo(Long codigoPrestamo, LocalDateTime fechaCorte) throws Throwable;

	/**
	 * Número de cuotas en mora: vencimiento anterior al corte y estado distinto de PAGADA, CANCELADA_ANTICIPADA
	 * y ANULADA. A diferencia de {@link #selectCuotasVencidasByPrestamo} NO absorbe errores.
	 */
	long contarCuotasEnMora(Long codigoPrestamo, java.time.LocalDateTime fechaCorte) throws Throwable;

	/**
	 * Códigos de los préstamos marcados EN_MORA (idEstado = 11) que YA NO tienen ninguna cuota
	 * vencida impaga a la fecha: el proceso diario los devuelve a VIGENTE (2).
	 *
	 * <p><b>Asume que el 11 es legítimo.</b> Este método no puede saber si un préstamo llegó a
	 * EN_MORA porque de verdad se atrasó o porque lo reclasificó mal el defecto del universo
	 * (ver {@link #selectPrestamosConCuotasVencidas(LocalDateTime)}): el estado anterior no se
	 * guarda en ningún lado.</p>
	 *
	 * <p><b>Consecuencia: la regularización SIEMPRE manda a 2 VIGENTE, nunca a
	 * 8 DE_PLAZO_VENCIDO.</b> Un préstamo que estaba en 8, fue mal reclasificado a 11 y
	 * después se regulariza, termina en 2 — no vuelve a 8. Restituir esos préstamos es
	 * corrección de datos, no algo que este proceso pueda deshacer solo.</p>
	 *
	 * @param fechaCorte Instante de corte
	 * @return Códigos de préstamo a regularizar; vacía si no hay o si falla la consulta
	 * @throws Throwable Si ocurre algún error
	 */
	List<Long> selectPrestamosEnMoraSinCuotasVencidas(LocalDateTime fechaCorte) throws Throwable;

	/**
	 * Proceso de mora con fecha de negocio PASADA (cuadre Superintendencia C4, paso 0): préstamos
	 * VIGENTE(2), DE_PLAZO_VENCIDO(8) o EN_MORA(11) con alguna cuota impaga que todavía NO estaba
	 * vencida al corte ({@code fechaVencimiento >= fechaCorte}) y que trae mora calculada
	 * ({@code mora > 0}) o está EN_MORA — restos de una corrida posterior a esa fecha.
	 *
	 * @param fechaCorte Instante de corte (inicio del día de la fecha de negocio)
	 * @return Códigos de préstamo; vacía si no hay o si falla la consulta
	 * @throws Throwable Si ocurre algún error
	 */
	List<Long> selectPrestamosConMoraNoVencidaAlCorte(LocalDateTime fechaCorte) throws Throwable;

	/**
	 * Detalle de {@link #selectPrestamosConMoraNoVencidaAlCorte}: cuotas impagas del préstamo con
	 * {@code fechaVencimiento >= fechaCorte} y mora calculada o estado EN_MORA.
	 *
	 * @param codigoPrestamo Código del préstamo
	 * @param fechaCorte     Instante de corte
	 * @return Lista de cuotas; vacía si no hay o si falla la consulta
	 * @throws Throwable Si ocurre algún error
	 */
	List<DetallePrestamo> selectCuotasNoVencidasConMoraByPrestamo(Long codigoPrestamo, LocalDateTime fechaCorte)
			throws Throwable;

	/**
	 * TODAS las cuotas (entidades completas, con su grafo EAGER) de VARIOS préstamos a la vez,
	 * en UNA consulta — para {@code GET /rest/plvn/candidatos} y {@code POST /rest/plvn/declarar}
	 * (API-PASE-A-PLAZO-VENCIDO.md §2/§3): pueden ser cientos de préstamos, y una consulta por
	 * préstamo sería un N+1 sobre una entidad cuyos {@code @ManyToOne} son EAGER.
	 *
	 * <p>Es un método NUEVO — no reemplaza ni cambia {@link #selectByPrestamo(Long)} ni los
	 * demás {@code selectByPrestamo*} existentes, que siguen siendo por un solo préstamo.</p>
	 *
	 * <p>Fragmenta internamente en bloques de 900 (ORA-01795), mismo criterio que
	 * {@code PagoPrestamoDaoService#selectDatosPagosVigentes}.</p>
	 *
	 * @param codigosPrestamo Códigos de préstamo
	 * @return Cuotas de todos esos préstamos, ordenadas por préstamo y luego por número de
	 *         cuota; vacía si la lista de entrada es nula o vacía
	 * @throws Throwable Si ocurre algún error
	 */
	List<DetallePrestamo> selectByPrestamos(List<Long> codigosPrestamo) throws Throwable;

	/**
	 * Cuotas por su propio código (DTPRCDGO), EN LOTE, TOLERANTE a que alguno ya no exista — un
	 * simple {@code IN (...)} devuelve menos filas de las pedidas, nunca lanza. Para historia
	 * por cuota que guarda el id suelto, sin relación ni FK, a propósito (H82: el abono a
	 * capital y el reverso de operaciones BORRAN cuotas de DTPR) — {@code CRD.PSCT} (pólizas de
	 * seguro) y {@code CRD.DPLV} (plazo vencido).
	 *
	 * <p>Fragmenta internamente en bloques de 900 (ORA-01795).</p>
	 *
	 * @param codigosCuota códigos de cuota (DTPRCDGO) a buscar
	 * @return las cuotas que todavía existen de esos códigos; vacía si la lista de entrada es
	 *         nula o vacía
	 * @throws Throwable Si ocurre algún error
	 */
	List<DetallePrestamo> selectByCodigos(List<Long> codigosCuota) throws Throwable;

	/**
	 * Universo del paso ⑦ del cierre de cartera (provisión de intereses, EN LOTE, UNA sola
	 * consulta para toda la cartera — nunca una por préstamo): cuotas de préstamos
	 * {@code PRSTIDST IN (2, 8, 11)} (P8 — el ÚNICO paso del cierre que SÍ ve al 8, DE_PLAZO_VENCIDO),
	 * no PAGADAS (4) ni CANCELADAS ANTICIPADAMENTE (7), con {@code fechaVencimiento <= corte}.
	 * Las PARCIALES(6) entran. {@code docs/logica-negocio/crd/DISENO-PROVISION-INTERESES-Y-FECHA-AFECTACION.md}
	 * §4.
	 *
	 * <p>{@code join fetch} del préstamo y su tipo (para resolver la cuenta por tipo de
	 * préstamo, R4) — igual que {@code selectMenorCuotaAnteriorAlMesGlobal}.</p>
	 *
	 * @param corte fecha de corte (fin del mes que se cierra); se compara al final de ese día
	 * @return cuotas del universo, con el préstamo y su producto/tipo ya cargados
	 * @throws Throwable Si ocurre algún error
	 */
	List<DetallePrestamo> selectCuotasProvisionables(java.time.LocalDateTime corte) throws Throwable;

	/**
	 * C15 — {@link #selectCuotasProvisionables} con el estado de la cartera AL CORTE
	 * ({@code com.saa.ejb.crd.service.ModoCorteCartera}): préstamos con fecha {@code <= corte}
	 * que no estén en 0/1/6/7/12, cuotas con vencimiento {@code <= corte} no liquidadas al corte
	 * (estado 4/7 con fecha de pago posterior al corte, o sin fecha, cuenta como impaga).
	 *
	 * @param corte fecha de corte (fin del mes que se cierra)
	 * @return cuotas del universo, con el préstamo y su producto/tipo ya cargados
	 * @throws Throwable Si ocurre algún error
	 */
	List<DetallePrestamo> selectCuotasProvisionablesAlCorte(java.time.LocalDate corte) throws Throwable;

}

