package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import com.saa.basico.util.IncomeException;
import com.saa.rubros.EstadoCuotaPrestamo;
import com.saa.rubros.TipoCarteraBanda;

/**
 * C15 (cuadre Superintendencia, 2026-10-28) — modo "a fecha de corte" de la cartera.
 *
 * <p>El cierre de cartera, la provisión de intereses, la G48 y el CCPM leían el estado de HOY
 * ({@code PRSTIDST}, {@code DTPRESTD}, todos los {@code CRD.PGPR} vigentes, todo el libro
 * {@code CRD.MVIC}). Para re-procesar un mes pasado (jun-2025 en adelante) con la operación de
 * meses posteriores ya cargada, esos procesos tienen que ver la cartera COMO ESTABA al corte
 * (hueco H1 de C14). Este helper decide cuándo se usa ese modo y con qué convención de
 * vencimiento, en UN solo lugar, para que el cierre, la G48 y el CCPM no puedan divergir.</p>
 *
 * <h3>Cuándo es "al corte"</h3>
 * <ul>
 * <li>Propiedad de sistema {@code saa.cartera.alCorte}: {@code siempre} | {@code nunca} |
 *     {@code auto} (defecto).</li>
 * <li>{@code auto}: al corte si la fecha de corte es ANTERIOR al último día del mes anterior a
 *     hoy (un mes ya cerrado y re-procesado). El mes que se cierra normalmente (el anterior al
 *     de hoy) y el mes en curso siguen con el comportamiento de siempre, intacto.</li>
 * <li>El cierre de cartera acepta además {@code estadoAlCorte} explícito en la solicitud.</li>
 * </ul>
 *
 * <h3>Regla de corte (la de C3 §2.1 y la cuadratura C14)</h3>
 * <ul>
 * <li>Préstamo en el universo: {@code PRSTFCHA <= corte}, no anulado (12) ni nunca aprobado
 *     (1 generado, 6 pendiente de aprobación, 7 rechazado), y no cancelado antes del corte
 *     ({@link #CANCELADO_TERMINADO_AL_CORTE_SQL}, C23).</li>
 * <li>Cuota pagada al corte: {@code DTPRESTD IN (4,7) AND DTPRFCPG <= corte}.</li>
 * <li>Pagado al corte: pagos vigentes con {@code PGPRFCHA <= corte}; capital pagado de la cuota =
 *     {@code PGPRSLOT} si es mayor que cero, si no {@code PGPRCPPG} — salvo el abono a capital
 *     ({@code PGPRTPOO = ABONO_CAPITAL}), que solo descuenta {@code PGPRCPPG}: ver
 *     {@link #CAPITAL_PAGADO_CUOTA_SQL} (C14b).</li>
 * <li>Mora al corte: fórmula del proceso diario ({@code calcularMoraCuota}): capital de la cuota
 *     × tasa nominal (9 si falta) / 36000 × días desde el vencimiento, menos la mora pagada al
 *     corte. No lee {@code DTPRMRAA}.</li>
 * <li>Libro {@code CRD.MVIC}: solo movimientos con fecha contable {@code <= corte}.</li>
 * </ul>
 *
 * <h3>Convención de vencimiento ({@code saa.cartera.corteInclusivo}, defecto {@code true})</h3>
 * <p>Todas las cuotas vencen el último día del mes. Con {@code true} (convención de la G48 de
 * Delta aceptada en mayo 2025 y de la cuadratura C14): una cuota con vencimiento {@code <=}
 * corte e impaga es VENCIDA con {@code corte - vto + 1} días; por vencer con
 * {@code vto - corte} días. Con {@code false}: la regla del SAA del 2026-09-04
 * ({@code ContabilizacionIndividualCreditoService#tipoCarteraYDias}: el día del vencimiento aún es
 * POR VENCER). Solo aplica en modo al corte; el modo normal usa siempre la regla del SAA.
 * <b>C42 (D-156, 24-nov-2026):</b> sin la propiedad, la convención depende del corte: inclusiva antes de
 * {@code saa.cartera.corteExclusivoDesde} (defecto 2025-08-01, lo ya presentado a la Super) y del SAA desde ahí.</p>
 */
public final class ModoCorteCartera {

    /** Propiedad de sistema que fuerza el modo: siempre | nunca | auto. */
    public static final String PROPIEDAD_MODO = "saa.cartera.alCorte";

    /** Propiedad de sistema de la convención de vencimiento en modo al corte. */
    public static final String PROPIEDAD_CORTE_INCLUSIVO = "saa.cartera.corteInclusivo";

    /** Préstamos que nunca formaron cartera: raíz, generado, pendiente, rechazado, anulado. */
    public static final String ESTADOS_FUERA_DE_CARTERA = "0, 1, 6, 7, 12, 14";

    /**
     * Préstamos cancelados: normal, anticipado, por novación, por revisar y por reestructuración
     * (3, 4, 5, 9, 13).
     */
    public static final String ESTADOS_CANCELADOS = "3, 4, 5, 9, 13";

    /**
     * C23 (2026-11-05, regla del líder): un préstamo cancelado cuenta en la cartera al corte hasta
     * la fecha de su última cuota PAGADA, incluido ese día; desde el día siguiente ya no existe,
     * aunque sus cuotas canceladas anticipadas no tengan fecha de pago (así quedan la novación, la
     * migración y el cambio directo de estado). Sin esta regla el universo al corte los revivía con
     * todo su capital: el cierre de octubre 2026 en producción los llevó a más de 360 días.
     *
     * <p>Solo sale si TODAS sus demás cuotas están pagadas, canceladas anticipadas o anuladas. Si
     * le queda alguna en mora, parcial o pendiente, es un dato incoherente de la migración: sigue
     * contando como antes (así estaban en la G48 de mayo 2025 aceptada las operaciones 68353, 68783
     * y 61578) y el cierre lo avisa ({@link #CANCELADO_CON_CUOTAS_PENDIENTES_SQL}) para que se
     * depure con su documento.</p>
     *
     * <p><b>C27-C (2026-11-11):</b> tampoco sale si tiene algún pago vigente ({@code CRD.PGPR}) con
     * fecha posterior al corte. Caso de la operación 70882: el acuerdo de condonación del 26-sep-2025
     * dejó sus últimas cuotas canceladas anticipadas sin fecha de pago y el préstamo cancelado; con la
     * regla de C23 sola quedaba terminado al 31-may-2025 (su última cuota PAGADA) y salía del universo
     * de junio a agosto 2025, cuando la G48 y la contabilidad de esos meses lo tienen vivo. En la base
     * del 9-nov-2026 los únicos pagos que activan esta condición son acuerdos de condonación.</p>
     *
     * <p>SQL nativo: alias {@code p} = {@code CRD.PRST}, parámetro {@code :corteSig} = corte + 1 día.</p>
     */
    public static final String CANCELADO_TERMINADO_AL_CORTE_SQL =
            " (NVL(p.PRSTIDST,0) IN (" + ESTADOS_CANCELADOS + ")"
            + " AND NOT EXISTS (SELECT 1 FROM CRD.DTPR cx WHERE cx.PRSTCDGO = p.PRSTCDGO"
            + "      AND NVL(cx.DTPRESTD,0) NOT IN (" + EstadoCuotaPrestamo.PAGADA + ", "
            + EstadoCuotaPrestamo.CANCELADA_ANTICIPADA + ", " + EstadoCuotaPrestamo.ANULADA + "))"
            + " AND NOT EXISTS (SELECT 1 FROM CRD.DTPR cy WHERE cy.PRSTCDGO = p.PRSTCDGO"
            + "      AND cy.DTPRESTD = " + EstadoCuotaPrestamo.PAGADA + " AND cy.DTPRFCPG >= :corteSig - 1)"
            // C27-C: un pago vigente posterior al corte (acuerdo de condonación, precancelación, …)
            // prueba que el préstamo seguía vivo al corte, aunque su última cuota PAGADA sea anterior.
            + " AND NOT EXISTS (SELECT 1 FROM CRD.PGPR cz WHERE cz.PRSTCDGO = p.PRSTCDGO"
            + "      AND NVL(cz.PGPRANUL,0) = 0 AND LEAST(cz.PGPRFCHA, NVL(cz.PGPRFCRG, cz.PGPRFCHA)) >= :corteSig)) ";

    /**
     * L-23c: propiedad {@code saa.cartera.reversoCobroSaldoALaFecha}, <b>apagada por defecto</b> (apagada, los cuatro reversos de provision leen el saldo igual que siempre, byte a byte).
     * Encendida, el saldo provisionado que acota el reverso de un cobro, de una condonacion, de un cobro por prestamo o de un cobro tardio se lee a la FECHA CONTABLE del movimiento que
     * se escribe ({@code MVICFCCT}), con {@code selectSaldoProvisionadoPorCuotas(ids, fecha)}: un reverso con fecha de julio ya no se acota contra una constitucion de agosto, que dejaba
     * la provision de la cuota al 31-jul NEGATIVA. <b>No corrige lo ya escrito</b>: las filas negativas existentes se ajustan aparte (A1, tipo 14, o un UPDATE aprobado). Se enciende solo
     * cuando el cuadre confirme la causa con el SELECT de movimientos de mora por cuota.
     */
    public static final String PROPIEDAD_REVERSO_COBRO_SALDO_A_LA_FECHA = "saa.cartera.reversoCobroSaldoALaFecha";

    /** L-23c: ¿el saldo que acota los reversos de provision se lee a la fecha contable del movimiento? Apagada por defecto. */
    public static boolean reversoCobroSaldoALaFechaActivo() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD_REVERSO_COBRO_SALDO_A_LA_FECHA, "false").trim());
    }

    // ------------------------------------------------------------------------
    // C49e — el ④ lee el estado de la cuota AL CORTE, no el de hoy
    // ------------------------------------------------------------------------

    /**
     * C49e: propiedad {@code saa.cartera.devengoEstadoCuotaAlCorte}, <b>apagada por defecto</b> (apagada, el ④ y el ④b son byte a byte los de siempre).
     *
     * <p>Encendida, el ④ y el ④b (las cuatro consultas por cuota y por tipo de {@code CierreCarteraDaoServiceImpl}) tratan una cuota como cancelada anticipada
     * solo si LO ESTABA al corte: {@code DTPRESTD = 7 AND DTPRFCPG IS NOT NULL AND DTPRFCPG < :corteSig}. Una 7 con fecha posterior al corte (la dejó un acuerdo de
     * condonación de producción posterior al mes), o sin fecha, estaba viva: devenga su interés completo menos lo cobrado antes del ancla. Y el préstamo
     * ({@link #canceladoTerminadoDevengoSql()}) no se da por terminado al corte si tiene alguna cuota 7 con fecha posterior al corte o sin fecha. Es la misma regla que
     * el objetivo del control ({@code pendiente(corte)}: {@code NOT (estado IN (4,7) AND NVL(DTPRFCPG, corteSig) < corteSig)}).</p>
     *
     * <p>⛔ <b>Para el pase:</b> los meses ya cerrados tienen D206 asentados que compensaron este defecto. La propiedad se enciende SOLO para cierres nuevos; encenderla
     * y reprocesar un mes ya cerrado movería su ④ y dejaría ese D206 de más. {@code universo(corte)}, las bandas y la provisión NO cambian (siguen con
     * {@link #CANCELADO_TERMINADO_AL_CORTE_SQL}).</p>
     */
    public static final String PROPIEDAD_DEVENGO_ESTADO_CUOTA_AL_CORTE = "saa.cartera.devengoEstadoCuotaAlCorte";

    /** C49e: ¿el ④/④b leen el estado de la cuota al corte? Apagada por defecto. */
    public static boolean devengoEstadoCuotaAlCorteActivo() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD_DEVENGO_ESTADO_CUOTA_AL_CORTE, "false").trim());
    }

    /** C49e: condición SQL (alias {@code d} sobre {@code CRD.DTPR}) de la cuota cancelada anticipada del ④/④b según la propiedad. Apagada: exactamente la de siempre. */
    public static String cuotaCanceladaDevengoSql() {
        return cuotaCanceladaDevengoSql(devengoEstadoCuotaAlCorteActivo());
    }

    public static String cuotaCanceladaDevengoSql(boolean alCorte) {
        if (!alCorte) {
            return "NVL(d.DTPRESTD,0) = " + EstadoCuotaPrestamo.CANCELADA_ANTICIPADA;
        }
        return "(NVL(d.DTPRESTD,0) = " + EstadoCuotaPrestamo.CANCELADA_ANTICIPADA + " AND d.DTPRFCPG IS NOT NULL AND d.DTPRFCPG < :corteSig)";
    }

    /**
     * C49e: variante de {@link #CANCELADO_TERMINADO_AL_CORTE_SQL} solo para el ④/④b: además de las cuotas PAGADA con fecha {@code >= corte}, una cuota 7 con
     * {@code DTPRFCPG >= :corteSig} o sin fecha prueba que el préstamo seguía vivo al corte. Apagada la propiedad, es la constante de siempre.
     */
    public static String canceladoTerminadoDevengoSql() {
        return canceladoTerminadoDevengoSql(devengoEstadoCuotaAlCorteActivo());
    }

    public static String canceladoTerminadoDevengoSql(boolean alCorte) {
        if (!alCorte) {
            return CANCELADO_TERMINADO_AL_CORTE_SQL;
        }
        String base = CANCELADO_TERMINADO_AL_CORTE_SQL;
        String cuerpo = base.substring(0, base.lastIndexOf("))"));
        return cuerpo + ")"
                + " AND NOT EXISTS (SELECT 1 FROM CRD.DTPR cw WHERE cw.PRSTCDGO = p.PRSTCDGO"
                + "      AND cw.DTPRESTD = " + EstadoCuotaPrestamo.CANCELADA_ANTICIPADA + " AND (cw.DTPRFCPG IS NULL OR cw.DTPRFCPG >= :corteSig))) ";
    }

    /** C49e (misma regla en Java, para las pruebas): ¿la cuota estaba cancelada anticipada AL CORTE (corteSig = corte + 1)? */
    public static boolean cuotaCanceladaAlCorte(Long estado, LocalDate fechaPago, LocalDate corteSig, boolean alCorte) {
        if (estado == null || estado.longValue() != EstadoCuotaPrestamo.CANCELADA_ANTICIPADA) {
            return false;
        }
        return !alCorte || (fechaPago != null && fechaPago.isBefore(corteSig));
    }

    /**
     * C49e (misma regla en Java, para las pruebas): ¿esta cuota prueba que el préstamo seguía vivo al corte? Una PAGADA con fecha {@code >= corte} (como siempre) o,
     * con la propiedad encendida, una 7 sin fecha o con fecha {@code >= corteSig}.
     */
    public static boolean cuotaPruebaVivoAlCorte(Long estado, LocalDate fechaPago, LocalDate corteSig, boolean alCorte) {
        if (estado == null) {
            return false;
        }
        if (estado.longValue() == EstadoCuotaPrestamo.PAGADA) {
            return fechaPago != null && !fechaPago.isBefore(corteSig.minusDays(1));
        }
        return alCorte && estado.longValue() == EstadoCuotaPrestamo.CANCELADA_ANTICIPADA && (fechaPago == null || !fechaPago.isBefore(corteSig));
    }

    /**
     * C23: préstamo cancelado que sigue en el universo al corte porque le quedan cuotas en mora,
     * parciales o pendientes (ver {@link #CANCELADO_TERMINADO_AL_CORTE_SQL}). Mismo alias.
     */
    public static final String CANCELADO_CON_CUOTAS_PENDIENTES_SQL =
            " (NVL(p.PRSTIDST,0) IN (" + ESTADOS_CANCELADOS + ")"
            + " AND EXISTS (SELECT 1 FROM CRD.DTPR cx WHERE cx.PRSTCDGO = p.PRSTCDGO"
            + "      AND NVL(cx.DTPRESTD,0) NOT IN (" + EstadoCuotaPrestamo.PAGADA + ", "
            + EstadoCuotaPrestamo.CANCELADA_ANTICIPADA + ", " + EstadoCuotaPrestamo.ANULADA + "))) ";

    /**
     * C14b (2026-10-29) — capital que un pago vigente ({@code CRD.PGPR}, columnas sin alias) descuenta
     * de SU cuota al corte. Regla de la cuadratura C14 ({@code PGPRSLOT} si &gt; 0, si no
     * {@code PGPRCPPG}: los pagos migrados DEP/MIGRACION traen el capital en "otros"), con una
     * excepción: el pago de <b>abono a capital</b> ({@code PGPRTPOO = ABONO_CAPITAL}). Su
     * {@code PGPRSLOT} no es pago de la cuota donde quedó registrado: es una reducción del saldo
     * por vencer del préstamo que la tabla ya refleja — re-amortizada (abono de siempre) o sin
     * regenerar (C16b, {@code Σ DTPRCPTL + Σ DTPRSLOT = monto}). Contarlo en la cuota la daba por
     * pagada (préstamo 8052, cuota 42: capital 891,80, abono 1.293,24 del 13-jun-2025, quedaban sin
     * vencido los 445,72 impagos). Del abono la cuota solo descuenta {@code PGPRCPPG} (0 en el motor).
     * La contabilidad no cambia: el asiento del abono sigue bandeando {@code PGPRSLOT} contra capital
     * ({@code ContabilizacionIndividualCreditoService#haberDesdePagos}).
     */
    public static final String CAPITAL_PAGADO_CUOTA_SQL =
            " CASE WHEN PGPRTPOO = '" + ProcesoPagoPrestamoService.TIPO_ABONO_CAPITAL + "' THEN NVL(PGPRCPPG,0)"
            + " WHEN NVL(PGPRSLOT,0) > 0 THEN PGPRSLOT ELSE NVL(PGPRCPPG,0) END ";

    /**
     * C27-B (2026-11-11): propiedad con la fecha (AAAA-MM-DD, EXCLUSIVA) hasta la que los abonos a
     * capital posteriores al corte se suman de vuelta al capital pendiente al corte. Defecto
     * {@link #LIMITE_ABONOS_POSTERIORES_DEFECTO}. Ver {@link #abonosPosterioresSql()}.
     */
    public static final String PROPIEDAD_LIMITE_ABONOS_POSTERIORES = "saa.cartera.abonosPosterioresHasta";

    /**
     * Defecto de {@link #PROPIEDAD_LIMITE_ABONOS_POSTERIORES}: 1-ago-2026, desde cuando toda la
     * operación corre en el SAA. Los abonos a capital que registró la operación del SAA desde esa
     * fecha (9 en la base del 9-nov-2026, 54.628,76) ya estaban descontados en la G48 de mayo 2025
     * aceptada (el ancla) y en las G48 y balances de jun–sep 2025 cerrados: sumarlos de vuelta rompería
     * esos cierres. Los abonos con fecha anterior (los que se cargan al re-procesar 2025-2026 desde los
     * soportes del cliente) sí son posteriores reales al corte.
     */
    public static final LocalDate LIMITE_ABONOS_POSTERIORES_DEFECTO = LocalDate.of(2026, 8, 1);

    /** Fecha límite (exclusiva) de los abonos posteriores que se suman de vuelta (C27-B). */
    public static LocalDate limiteAbonosPosteriores() {
        String valor = System.getProperty(PROPIEDAD_LIMITE_ABONOS_POSTERIORES, "").trim();
        if (valor.isEmpty()) {
            return LIMITE_ABONOS_POSTERIORES_DEFECTO;
        }
        return LocalDate.parse(valor);
    }

    /**
     * D-302 (1): propiedad con la fecha de corte (AAAA-MM-DD, INCLUSIVA) desde la cual se suman de vuelta TODOS los abonos a capital
     * posteriores al corte, sin el tope de {@link #PROPIEDAD_LIMITE_ABONOS_POSTERIORES}. Defecto
     * {@link #ABONOS_POSTERIORES_TODOS_DESDE_DEFECTO}. No hace falta crearla: el defecto es el correcto. Un valor vacío o inválido usa el defecto.
     */
    public static final String PROPIEDAD_ABONOS_POSTERIORES_TODOS_DESDE = "saa.cartera.abonosPosterioresTodosDesde";

    /**
     * Defecto de {@link #PROPIEDAD_ABONOS_POSTERIORES_TODOS_DESDE}: el corte del 30-nov-2026. Los cortes anteriores (los meses ya presentados,
     * hasta oct-2026) siguen con el tope D-064 y se regeneran idénticos; desde el 30-nov un abono registrado después del corte (hoy, dic-2026)
     * sí es posterior real y se suma de vuelta, aunque su fecha sea posterior al límite de agosto 2026.
     */
    public static final LocalDate ABONOS_POSTERIORES_TODOS_DESDE_DEFECTO = LocalDate.of(2026, 11, 30);

    /** Fecha de corte (inclusiva) desde la que no rige el tope de los abonos posteriores (D-302 (1)); sin valor o inválida, el defecto. */
    public static LocalDate abonosPosterioresTodosDesde() {
        String valor = System.getProperty(PROPIEDAD_ABONOS_POSTERIORES_TODOS_DESDE, "").trim();
        if (valor.isEmpty()) {
            return ABONOS_POSTERIORES_TODOS_DESDE_DEFECTO;
        }
        try {
            return LocalDate.parse(valor);
        } catch (java.time.format.DateTimeParseException e) {
            return ABONOS_POSTERIORES_TODOS_DESDE_DEFECTO;
        }
    }

    /**
     * D-302 (1) — la condición de fecha de los abonos posteriores, en UN solo lugar (la usan {@link #abonosPosterioresSql(boolean)} y
     * {@link #cuotasEliminadasPorAbonoSql()}): {@code PGPRFCHA >= :corteSig} y, salvo que el corte sea igual o posterior a
     * {@link #abonosPosterioresTodosDesde()} (es decir, {@code :corteSig > desde}), {@code PGPRFCHA < limite} (D-064).
     */
    static String condicionFechaAbonosPosteriores() {
        return "  AND PGPRFCHA >= :corteSig AND (PGPRFCHA < DATE '" + limiteAbonosPosteriores() + "'"
                + " OR :corteSig > DATE '" + abonosPosterioresTodosDesde() + "')";
    }

    /** La misma condición en Java, para las pruebas: ¿un abono con esa fecha se suma de vuelta al corte {@code corteSig - 1}? */
    public static boolean abonoPosteriorEntra(LocalDate fechaPago, LocalDate corteSig, LocalDate limite, LocalDate todosDesde) {
        return fechaPago != null && !fechaPago.isBefore(corteSig) && (fechaPago.isBefore(limite) || corteSig.isAfter(todosDesde));
    }

    /**
     * C27-B (2026-11-11) — ajuste de capital por los abonos a capital POSTERIORES al corte, como filas
     * {@code (DTPRCDGO, cap)} para unirlas ({@code UNION ALL}) a los pagos al corte de cada cuota: así
     * {@code GREATEST(DTPRCPTL - cap, 0)} devuelve el capital que cada cuota debía al corte sin tocar
     * ninguna otra consulta. Un {@code cap} negativo SUMA capital.
     *
     * <p>Por qué: la tabla de hoy ya refleja el abono (re-amortizada, o sin regenerar en C16b, donde
     * {@code Σ DTPRCPTL + Σ DTPRSLOT = monto}). Al corte anterior al abono ese capital todavía se
     * debía. Casos de la base del 9-nov-2026: operación 66940 (11.300,00 del 29-sep-2025) y 70473
     * (32.170,90 del 31-jul-2025) faltaban en el cálculo de jun–ago 2025 frente a su G48 y su balance.</p>
     *
     * <p>Cómo: el abono guarda la tabla de antes en {@code CRD.HDTP} (motivo ABONO_CAPITAL, mismo
     * {@code EVPRCDGO} que el pago). Para el PRIMER abono posterior al corte de cada préstamo:</p>
     * <ol>
     * <li>cada cuota viva al corte que existe en esa tabla anterior (mismo {@code DTPRNMCT}) toma su
     *     capital de antes: {@code cap = DTPRCPTL de hoy - DTPRCPTL de antes};</li>
     * <li>las cuotas de la tabla anterior que ya no existen (el abono acortó el plazo) van a la última
     *     cuota viva del préstamo (la cola);</li>
     * <li>si el abono no guardó tabla anterior (abonos sin {@code HDTP}), el {@code PGPRSLOT} de todos
     *     los abonos posteriores va a la cola (el total es exacto; la banda, aproximada).</li>
     * </ol>
     * <p>Con la tabla anterior las bandas también se reproducen: jun–sep 2025, cada cuenta 1.3 (menos
     * 1.3.99) al centavo con el balance. Las cuotas vivas al corte no pueden estar pagadas antes del
     * corte, así que la tabla guardada (posterior al corte) las contiene a todas.</p>
     *
     * <p>Solo abonos con fecha anterior a {@link #limiteAbonosPosteriores()} (ver su defecto), salvo que el corte sea igual o posterior a
     * {@link #abonosPosterioresTodosDesde()} (D-302 (1)): entonces entran todos.
     * Parámetro {@code :corteSig}; la fecha límite va como literal (viene de un {@link LocalDate}).</p>
     */
    public static String abonosPosterioresSql() {
        return abonosPosterioresSql(true);
    }

    /**
     * C27-B2 (2026-11-23): igual que {@link #abonosPosterioresSql()}, pero con
     * {@code eliminadasALaCola = false} omite la regla 2 (las cuotas de la tabla anterior que el abono
     * eliminó NO se suman a la cola). Lo usan solo las consultas que reparten por BANDA
     * ({@code CierreCarteraDaoServiceImpl#selectCuotasPendientesPorPrestamo} y
     * {@code #selectCapitalPorProductoYVencimiento}), que en su lugar agregan esas cuotas con su propia
     * fecha de vencimiento ({@link #cuotasEliminadasPorAbonoSql()}): el total por préstamo es el mismo y
     * cada cuota cae en la banda que tenía al corte. Caso: préstamo 3126 (abonos del 14-ago-2025, la
     * tabla pasó de 186 a 93 cuotas): al corte de jun y jul 2025 las cuotas 94–186 (85.401,39 en junio)
     * iban a la cuota 93 (91–180 días) en vez de 181–360 y más de 360, y el Resumen Financiero no
     * cuadraba por banda con el balance ni con el cierre de cartera de esos meses.
     */
    public static String abonosPosterioresSql(boolean eliminadasALaCola) {
        String viva = " v.DTPRFCVN IS NOT NULL AND NVL(v.DTPRESTD,0) <> " + EstadoCuotaPrestamo.ANULADA
                + " AND NOT (NVL(v.DTPRESTD,0) IN (" + EstadoCuotaPrestamo.PAGADA + ", "
                + EstadoCuotaPrestamo.CANCELADA_ANTICIPADA + ") AND NVL(v.DTPRFCPG, :corteSig) < :corteSig) ";
        // Abonos posteriores al corte por préstamo y el evento del primero.
        String ab = " (SELECT PRSTCDGO, SUM(PGPRSLOT) SLOT,"
                + "         MIN(EVPRCDGO) KEEP (DENSE_RANK FIRST ORDER BY PGPRFCHA, PGPRCDGO) EV"
                + "  FROM CRD.PGPR WHERE PGPRTPOO = '" + ProcesoPagoPrestamoService.TIPO_ABONO_CAPITAL + "'"
                + "  AND NVL(PGPRANUL,0) = 0 AND NVL(PGPRSLOT,0) > 0"
                + condicionFechaAbonosPosteriores()
                + "  GROUP BY PRSTCDGO) ";
        // Tabla anterior al primer abono posterior (CRD.HDTP), por número de cuota.
        String sn = " (SELECT h.PRSTCDGO, h.DTPRNMCT, SUM(NVL(h.DTPRCPTL,0)) CPTL, MIN(TRUNC(h.DTPRFCVN)) FCVN FROM CRD.HDTP h"
                + "  JOIN " + ab + " a1 ON a1.EV = h.EVPRCDGO AND a1.PRSTCDGO = h.PRSTCDGO"
                + "  GROUP BY h.PRSTCDGO, h.DTPRNMCT) ";
        // Última cuota viva al corte de los préstamos con abono posterior.
        String cola = " (SELECT v.PRSTCDGO,"
                + "         MAX(v.DTPRCDGO) KEEP (DENSE_RANK LAST ORDER BY TRUNC(v.DTPRFCVN), v.DTPRCDGO) DTPRCDGO"
                + "  FROM CRD.DTPR v WHERE " + viva
                + "  AND v.PRSTCDGO IN (SELECT a2.PRSTCDGO FROM " + ab + " a2)"
                + "  GROUP BY v.PRSTCDGO) ";
        if (!eliminadasALaCola) {
            return " SELECT v.DTPRCDGO, NVL(v.DTPRCPTL,0) - s.CPTL cap"
                    + " FROM CRD.DTPR v JOIN " + sn + " s ON s.PRSTCDGO = v.PRSTCDGO AND s.DTPRNMCT = v.DTPRNMCT"
                    + " WHERE " + viva
                    + " UNION ALL"
                    + " SELECT c.DTPRCDGO, -a3.SLOT FROM " + ab + " a3 JOIN " + cola + " c ON c.PRSTCDGO = a3.PRSTCDGO"
                    + " WHERE NOT EXISTS (SELECT 1 FROM CRD.HDTP h WHERE h.EVPRCDGO = a3.EV AND h.PRSTCDGO = a3.PRSTCDGO) ";
        }
        return " SELECT v.DTPRCDGO, NVL(v.DTPRCPTL,0) - s.CPTL cap"
                + " FROM CRD.DTPR v JOIN " + sn + " s ON s.PRSTCDGO = v.PRSTCDGO AND s.DTPRNMCT = v.DTPRNMCT"
                + " WHERE " + viva
                + " UNION ALL"
                + " SELECT c.DTPRCDGO, -SUM(s.CPTL) FROM " + sn + " s JOIN " + cola + " c ON c.PRSTCDGO = s.PRSTCDGO"
                + " WHERE NOT EXISTS (SELECT 1 FROM CRD.DTPR v WHERE v.PRSTCDGO = s.PRSTCDGO"
                + "                   AND v.DTPRNMCT = s.DTPRNMCT AND " + viva + ")"
                + " GROUP BY c.DTPRCDGO"
                + " UNION ALL"
                + " SELECT c.DTPRCDGO, -a3.SLOT FROM " + ab + " a3 JOIN " + cola + " c ON c.PRSTCDGO = a3.PRSTCDGO"
                + " WHERE NOT EXISTS (SELECT 1 FROM CRD.HDTP h WHERE h.EVPRCDGO = a3.EV AND h.PRSTCDGO = a3.PRSTCDGO) ";
    }

    /**
     * C27-B2 (2026-11-23): cuotas de la tabla anterior al primer abono posterior al corte
     * ({@code CRD.HDTP}) que el abono eliminó (hoy no existe una cuota viva con ese número), con su fecha
     * de vencimiento y su capital de antes: exactamente lo que la regla 2 de
     * {@link #abonosPosterioresSql()} suma a la cola. Columnas {@code PRSTCDGO, DTPRNMCT, FCVN, CPTL,
     * DTPRCDGO} (este último es el de la cola, para quien necesite un código de cuota real). Mismo
     * parámetro {@code :corteSig}.
     */
    public static String cuotasEliminadasPorAbonoSql() {
        String viva = " v.DTPRFCVN IS NOT NULL AND NVL(v.DTPRESTD,0) <> " + EstadoCuotaPrestamo.ANULADA
                + " AND NOT (NVL(v.DTPRESTD,0) IN (" + EstadoCuotaPrestamo.PAGADA + ", "
                + EstadoCuotaPrestamo.CANCELADA_ANTICIPADA + ") AND NVL(v.DTPRFCPG, :corteSig) < :corteSig) ";
        String ab = " (SELECT PRSTCDGO, MIN(EVPRCDGO) KEEP (DENSE_RANK FIRST ORDER BY PGPRFCHA, PGPRCDGO) EV"
                + "  FROM CRD.PGPR WHERE PGPRTPOO = '" + ProcesoPagoPrestamoService.TIPO_ABONO_CAPITAL + "'"
                + "  AND NVL(PGPRANUL,0) = 0 AND NVL(PGPRSLOT,0) > 0"
                + condicionFechaAbonosPosteriores()
                + "  GROUP BY PRSTCDGO) ";
        String sn = " (SELECT h.PRSTCDGO, h.DTPRNMCT, SUM(NVL(h.DTPRCPTL,0)) CPTL, MIN(TRUNC(h.DTPRFCVN)) FCVN FROM CRD.HDTP h"
                + "  JOIN " + ab + " a1 ON a1.EV = h.EVPRCDGO AND a1.PRSTCDGO = h.PRSTCDGO"
                + "  GROUP BY h.PRSTCDGO, h.DTPRNMCT) ";
        String cola = " (SELECT v.PRSTCDGO,"
                + "         MAX(v.DTPRCDGO) KEEP (DENSE_RANK LAST ORDER BY TRUNC(v.DTPRFCVN), v.DTPRCDGO) DTPRCDGO"
                + "  FROM CRD.DTPR v WHERE " + viva
                + "  AND v.PRSTCDGO IN (SELECT a2.PRSTCDGO FROM " + ab + " a2)"
                + "  GROUP BY v.PRSTCDGO) ";
        return " SELECT s.PRSTCDGO, s.DTPRNMCT, s.FCVN, s.CPTL, c.DTPRCDGO"
                + " FROM " + sn + " s JOIN " + cola + " c ON c.PRSTCDGO = s.PRSTCDGO"
                + " WHERE NOT EXISTS (SELECT 1 FROM CRD.DTPR v WHERE v.PRSTCDGO = s.PRSTCDGO"
                + "                   AND v.DTPRNMCT = s.DTPRNMCT AND " + viva + ") ";
    }

    /**
     * D-032 (29-oct-2026): propiedad que activa el neteo ⑥ y el complemento de apertura de cuotas
     * POR PRÉSTAMO: {@code siempre} | {@code nunca} | {@code auto} (defecto = cuando el mes se procesa
     * al corte, que es donde la apertura por préstamo se puede reproducir exacta).
     */
    public static final String PROPIEDAD_NETEO_POR_PRESTAMO = "saa.cartera.neteoPorPrestamo";

    private ModoCorteCartera() {
    }

    /**
     * D-032 — ¿el mes que termina en {@code finMes} usa el neteo y el complemento por préstamo?
     *
     * <p>{@code auto}: sí cuando el mes es "al corte" ({@code alCorte}, o si viene null
     * {@link #esAlCorte(LocalDate, Boolean)} con la regla de la propiedad). La apertura por préstamo
     * se reconstruye con la lectura al corte del mes anterior, que es la que usa el ③ de una corrida al
     * corte; el ③ de una corrida normal (estado de hoy) no se puede reconstruir después, por eso fuera
     * del modo al corte se mantiene el D-024 por cuenta salvo que se fuerce {@code siempre}.</p>
     */
    public static boolean neteoPorPrestamo(LocalDate finMes, Boolean alCorte) {
        String modo = System.getProperty(PROPIEDAD_NETEO_POR_PRESTAMO, "auto").trim().toLowerCase();
        if ("siempre".equals(modo)) {
            return true;
        }
        if ("nunca".equals(modo)) {
            return false;
        }
        return alCorte != null ? alCorte.booleanValue() : esAlCorte(finMes, null);
    }

    /**
     * Decide si una fecha de corte se procesa "al corte".
     *
     * @param corte    : Último día del mes que se procesa
     * @param explicito: Valor pedido por quien llama; null = regla de la propiedad / automática
     * @return         : true si hay que leer la cartera como estaba al corte
     */
    public static boolean esAlCorte(LocalDate corte, Boolean explicito) {
        if (explicito != null) {
            return explicito.booleanValue();
        }
        String modo = System.getProperty(PROPIEDAD_MODO, "auto").trim().toLowerCase();
        if ("siempre".equals(modo)) {
            return true;
        }
        if ("nunca".equals(modo)) {
            return false;
        }
        if (corte == null) {
            return false;
        }
        LocalDate primeroMesActual = LocalDate.now().withDayOfMonth(1);
        LocalDate finMesAnterior = primeroMesActual.minusDays(1);
        return corte.isBefore(finMesAnterior);
    }

    /**
     * Convención de vencimiento en modo al corte.
     *
     * @param explicito : Valor pedido por quien llama; null = propiedad (defecto true)
     * @return          : true si la cuota que vence el día del corte ya cuenta como vencida
     */
    public static boolean corteInclusivo(Boolean explicito) {
        return corteInclusivo(explicito, null);
    }

    /**
     * C42 (D-156, 24-nov-2026): propiedad con el primer corte en que rige la convención del SAA (la cuota que vence
     * el día del corte es POR VENCER). Defecto {@link #CORTE_EXCLUSIVO_DESDE_DEFECTO}.
     */
    public static final String PROPIEDAD_CORTE_EXCLUSIVO_DESDE = "saa.cartera.corteExclusivoDesde";

    /**
     * C42 (D-156): desde el cierre de agosto 2025. Junio y julio 2025 se presentaron a la Super con la convención
     * inclusiva y tienen que poder regenerarse igual.
     */
    public static final LocalDate CORTE_EXCLUSIVO_DESDE_DEFECTO = LocalDate.of(2025, 8, 1);

    /**
     * Convención de vencimiento en modo al corte, por fecha de corte.
     *
     * <p>C42 (D-156): «si vence el mismo día no está vencido sino por vencer». Rige desde
     * {@code saa.cartera.corteExclusivoDesde} (defecto 2025-08-01). Los cortes anteriores conservan la convención
     * inclusiva con la que se presentaron a la Super. {@code saa.cartera.corteInclusivo}, si está definida, manda sobre
     * la fecha (para ensayos).</p>
     *
     * @param explicito : Valor pedido por quien llama; null = propiedad o fecha
     * @param corte     : Fecha de corte; null = solo la propiedad (defecto true, como antes de C42)
     * @return          : true si la cuota que vence el día del corte ya cuenta como vencida
     */
    public static boolean corteInclusivo(Boolean explicito, LocalDate corte) {
        if (explicito != null) {
            return explicito.booleanValue();
        }
        String propiedad = System.getProperty(PROPIEDAD_CORTE_INCLUSIVO);
        if (propiedad != null && !propiedad.trim().isEmpty()) {
            return !"false".equalsIgnoreCase(propiedad.trim());
        }
        if (corte == null) {
            return true;
        }
        return corte.isBefore(corteExclusivoDesde());
    }

    /**
     * C43 (D-156 3 y a, 24-nov-2026): propiedad con la fecha (exclusiva) hasta la que ASOPREP NO cobró interés de mora en
     * los pagos. Sin la propiedad, la mora se cobra como siempre. En el reproceso: {@code 2026-05-01}, fecha aproximada
     * (ASOPREP empezó a cobrar la mora en mayo o junio de 2026; no hay fecha exacta).
     */
    public static final String PROPIEDAD_MORA_NO_COBRADA_HASTA = "saa.cartera.moraNoCobradaHasta";

    /** C43: fecha hasta la que no se cobró mora (exclusiva), o null si la propiedad no está. */
    public static LocalDate moraNoCobradaHasta() {
        String valor = System.getProperty(PROPIEDAD_MORA_NO_COBRADA_HASTA);
        if (valor == null || valor.trim().isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(valor.trim());
        } catch (RuntimeException e) {
            System.out.println("ModoCorteCartera WARN - " + PROPIEDAD_MORA_NO_COBRADA_HASTA + " inválida: " + valor);
            return null;
        }
    }

    /**
     * C43 (D-156): un pago con esta fecha NO cobra mora. Quien se puso al día o precanceló antes de que ASOPREP empezara
     * a cobrarla pagó sus cuotas sin mora; a quien no se puso al día se le cobró después la mora retroactiva, así que
     * la mora de una cuota que sigue impaga no se pierde: solo se retira cuando la cuota queda pagada sin ella.
     */
    public static boolean moraNoCobrable(java.time.LocalDateTime fechaPago) {
        LocalDate hasta = moraNoCobradaHasta();
        return hasta != null && fechaPago != null && fechaPago.toLocalDate().isBefore(hasta);
    }

    /**
     * Lote 7 (D-186): primer corte (AAAA-MM-DD) cuyo paso ⑦ topa la provisión de MORA a la mora contabilizada pendiente de cada
     * cuota (devengo 5 − 6 al corte, menos la mora cobrada, menos la mora condonada de los acuerdos aplicados). Sin la propiedad,
     * o con un corte anterior, el ⑦ es el de siempre byte a byte. La semilla de la corrida de arranque nunca lleva el tope.
     * En producción va el mismo valor que {@link #PROPIEDAD_DEVENGO_COMPLETO_DESDE}; en el reproceso, 2025-10-31.
     */
    public static final String PROPIEDAD_TOPE_PROVISION_MORA_DESDE = "saa.cartera.topeProvisionMoraDesde";

    /** Lote 7: valor de {@link #PROPIEDAD_TOPE_PROVISION_MORA_DESDE}, o null si no está definida. */
    public static LocalDate topeProvisionMoraDesde() throws IncomeException {
        return fechaPropiedad(PROPIEDAD_TOPE_PROVISION_MORA_DESDE);
    }

    /**
     * Lote 22 (2.4): propiedad de sistema que enciende el bloqueo de {@code /prdo/cerrar}: con el devengo completo activo al corte, no deja cerrar el período
     * contable si el control 1.4.02 = 1.4.99.05 tiene diferencia y no hay un ajuste de último recurso registrado. Apagada por defecto.
     */
    public static final String PROPIEDAD_BLOQUEO_CIERRE_PROVISION = "saa.cartera.bloqueoCierreProvision";

    /**
     * Lote 22 (2.3): propiedad de sistema que enciende el asiento automático del ajuste de último recurso en el cierre. Apagada por defecto: con ella apagada el
     * cierre calcula el control y registra la excepción, pero no asienta ni toca el libro.
     */
    public static final String PROPIEDAD_AJUSTE_ULTIMO_RECURSO = "saa.cartera.ajusteUltimoRecurso";

    /**
     * C49b (contador, 28-nov): propiedad que alinea la fecha del cobro del ④ y el ④b por cuota a la de la plantilla de conciliación 1.4.02 del cuadre (C27b), que usa {@code PGPRFCHA}. Apagada por
     * defecto: el ④ y el ④b siguen con {@code LEAST(PGPRFCHA, PGPRFCRG)} (C33). Solo toca esas dos lecturas; la prelación, el control del cierre, la G48 y las demás lecturas al corte ya usan {@code PGPRFCHA}.
     */
    public static final String PROPIEDAD_OBJETIVO_1402_PLANTILLA = "saa.cartera.objetivo1402Plantilla";

    /** C49b: ¿la fecha del cobro del ④/④b es la de la plantilla del cuadre ({@code PGPRFCHA})? */
    public static boolean objetivo1402PlantillaActivo() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD_OBJETIVO_1402_PLANTILLA, "false").trim());
    }

    /** C49b: la expresión SQL de la fecha del cobro del ④/④b por cuota (alias de columnas sin prefijo, sobre {@code CRD.PGPR}). */
    public static String fechaCobroSqlDevengo(boolean plantilla) {
        return plantilla ? "PGPRFCHA" : "LEAST(PGPRFCHA, NVL(PGPRFCRG, PGPRFCHA))";
    }

    /** C49b: igual que {@link #fechaCobroSqlDevengo(boolean)} según la propiedad. */
    public static String fechaCobroSqlDevengo() {
        return fechaCobroSqlDevengo(objetivo1402PlantillaActivo());
    }

    /** Lote 22: ¿está encendido el bloqueo de /prdo/cerrar por el control de la provisión? */
    public static boolean bloqueoCierreProvisionActivo() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD_BLOQUEO_CIERRE_PROVISION, "false").trim());
    }

    /**
     * E-A (acuerdo de condonación): propiedad de sistema que enciende el reverso del saldo de provisión QUE QUEDA en las cuotas que el acuerdo pasa a 7, después de lo cobrado
     * ({@code reversarCobradoEnCuotas}) y de lo condonado ({@code condonarProvision}), que solo bajan hasta esos montos. Apagada por defecto: el acuerdo es el de siempre.
     */
    public static final String PROPIEDAD_ACUERDO_REVERSA_PROVISION_RESIDUAL = "saa.cartera.acuerdoReversaProvisionResidual";

    /** E-A: ¿el acuerdo de condonación reversa la provisión residual de las cuotas que cierra? */
    public static boolean acuerdoReversaProvisionResidualActivo() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD_ACUERDO_REVERSA_PROVISION_RESIDUAL, "false").trim());
    }

    /**
     * E-C: propiedad de sistema que enciende el paso ⑮ del cierre: el reverso de la provisión de los pagos POSTERIORES al corte que ya estaban registrados cuando corrió el cierre.
     * Apagada por defecto: el cierre es el de siempre.
     */
    public static final String PROPIEDAD_REVERSO_PAGOS_POSTERIORES = "saa.cartera.reversoPagosPosterioresAlCorte";

    /** E-C: ¿el cierre reversa la provisión de los pagos posteriores al corte ya registrados? */
    public static boolean reversoPagosPosterioresActivo() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD_REVERSO_PAGOS_POSTERIORES, "false").trim());
    }

    /**
     * D-206 automático (paso ⑭ del cierre): propiedad de sistema que enciende el asiento que lleva la 1.4.02 por tipo y la 1.4.99.05 al objetivo del corte
     * (interés y mora devengados y no cobrados), como los D-206 manuales del contador. Apagada por defecto: con ella apagada el cierre no cambia en nada.
     */
    public static final String PROPIEDAD_AJUSTE_D206_AUTOMATICO = "saa.cartera.ajusteD206Automatico";

    /**
     * D-206 automático: tolerancia (en dólares, valor absoluto del ajuste de una cuenta) sobre la cual el ajuste se asienta igual pero queda como excepción
     * en la corrida y en el resultado. Por defecto 1000.00; un valor {@code <= 0} apaga la excepción.
     */
    public static final String PROPIEDAD_AJUSTE_D206_TOLERANCIA = "saa.cartera.ajusteD206Tolerancia";

    /** Tolerancia por defecto del D-206 automático. */
    public static final double AJUSTE_D206_TOLERANCIA_DEFECTO = 1000.00D;

    /** D-206 automático: ¿está encendido el paso ⑭? */
    public static boolean ajusteD206Activo() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD_AJUSTE_D206_AUTOMATICO, "false").trim());
    }

    /** D-206 automático: la tolerancia configurada (un valor que no es número cae al defecto). */
    public static double ajusteD206Tolerancia() {
        String valor = System.getProperty(PROPIEDAD_AJUSTE_D206_TOLERANCIA);
        if (valor == null || valor.trim().isEmpty()) {
            return AJUSTE_D206_TOLERANCIA_DEFECTO;
        }
        try {
            return Double.parseDouble(valor.trim());
        } catch (NumberFormatException e) {
            return AJUSTE_D206_TOLERANCIA_DEFECTO;
        }
    }

    /** Lote 22: ¿está encendido el asiento automático del ajuste de último recurso? */
    public static boolean ajusteUltimoRecursoActivo() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD_AJUSTE_ULTIMO_RECURSO, "false").trim());
    }

    /** Lote 7: ¿el ⑦ con este corte topa la provisión de mora? */
    public static boolean topeProvisionMoraActivo(LocalDate corte) throws IncomeException {
        LocalDate desde = topeProvisionMoraDesde();
        return desde != null && corte != null && !corte.isBefore(desde);
    }

    /**
     * Lote 3 (4.1, DS-06): {@code saa.cartera.timerMoraSuspendido=true} suspende la corrida automática de las 02:00 del
     * timer de mora mientras se re-procesa. Se lee en cada disparo. Sin la propiedad (o con otro valor), el timer corre como
     * siempre. El cálculo manual ({@code POST /rest/prst/calcularMora}) no se afecta.
     */
    public static final String PROPIEDAD_TIMER_MORA_SUSPENDIDO = "saa.cartera.timerMoraSuspendido";

    /** Lote 3: ¿el timer de mora está suspendido por la propiedad? */
    public static boolean timerMoraSuspendido() {
        return "true".equalsIgnoreCase(String.valueOf(System.getProperty(PROPIEDAD_TIMER_MORA_SUSPENDIDO)).trim());
    }

    /** C42: primer corte con la convención del SAA (vence el día del corte = por vencer). */
    public static LocalDate corteExclusivoDesde() {
        String valor = System.getProperty(PROPIEDAD_CORTE_EXCLUSIVO_DESDE);
        if (valor != null && !valor.trim().isEmpty()) {
            try {
                return LocalDate.parse(valor.trim());
            } catch (RuntimeException e) {
                System.out.println("ModoCorteCartera WARN - " + PROPIEDAD_CORTE_EXCLUSIVO_DESDE + " inválida: " + valor);
            }
        }
        return CORTE_EXCLUSIVO_DESDE_DEFECTO;
    }

    /**
     * C41/C42 (D-156): tipo de crédito de la Super a partir del nombre del producto: su inicial, con E (emergente) → Q.
     * Es el mismo criterio de la G48 (campo tipo de crédito).
     */
    public static String tipoCreditoSuper(String nombreProducto) {
        if (nombreProducto == null || nombreProducto.trim().isEmpty()) {
            return null;
        }
        char inicial = Character.toUpperCase(nombreProducto.trim().charAt(0));
        return String.valueOf(inicial == 'E' ? 'Q' : inicial);
    }

    /**
     * C41/C42 (D-156): días de mora hasta los que la Super exige «valor por vencer» mayor a cero cuando el préstamo no
     * tiene nada por vencer (error 12093): 60 en hipotecario, 30 en los demás.
     */
    public static int umbralMoraSinPorVencer(String tipoCreditoSuper) {
        return "H".equals(tipoCreditoSuper) ? 60 : 30;
    }

    /**
     * C42 (D-156 b): un préstamo sin nada por vencer, con saldo vencido y mora hasta el umbral de la Super, va todo
     * POR VENCER, en la contabilidad igual que en la G48.
     */
    public static boolean todoPorVencer(double porVencer, double vencido, long diasMora, String tipoCreditoSuper) {
        return porVencer <= 0.004 && vencido > 0.004 && diasMora <= umbralMoraSinPorVencer(tipoCreditoSuper);
    }

    /**
     * Clasificación de una cuota impaga al corte con la convención inclusiva.
     *
     * @param vencimiento : Fecha de vencimiento de la cuota
     * @param corte       : Fecha de corte
     * @return            : {tipoCartera ({@link TipoCarteraBanda}), días}
     */
    public static long[] tipoYDiasInclusivo(LocalDate vencimiento, LocalDate corte) {
        if (!vencimiento.isAfter(corte)) {
            return new long[]{TipoCarteraBanda.VENCIDO, ChronoUnit.DAYS.between(vencimiento, corte) + 1};
        }
        return new long[]{TipoCarteraBanda.POR_VENCER, ChronoUnit.DAYS.between(corte, vencimiento)};
    }

    /** Día siguiente al corte, para filtros {@code fecha < corte + 1} sobre columnas con hora. */
    public static LocalDate diaSiguiente(LocalDate corte) {
        return corte.plusDays(1);
    }

    // =====================================================================
    // C27b (D-172) — interés cobrado antes de su devengo. Tres propiedades del servidor.
    // =====================================================================

    /**
     * C27b: primer corte (AAAA-MM-DD) que se cierra con el devengo completo. Sin la propiedad, o con un corte
     * anterior, el paso ④ es exactamente el de siempre y los pasos ④b (11) y ⑪ (12) no corren. Es la fecha que el
     * cuadre fija por escrito: el reproceso carga un asiento manual C27b, y sin esta propiedad el código nuevo lo
     * contabilizaría dos veces.
     */
    public static final String PROPIEDAD_DEVENGO_COMPLETO_DESDE = "saa.cartera.devengoCompletoDesde";

    /**
     * C27b: fecha de corte (AAAA-MM-DD) de la corrida de ARRANQUE EJECUTADA de la empresa. Es la ancla: lo cobrado antes
     * de ella ya está en el saldo de apertura. Obligatoria si {@link #PROPIEDAD_DEVENGO_COMPLETO_DESDE} está definida y
     * el corte la alcanza; se valida contra una corrida EJECUTADA con ese fechaCorte.
     */
    public static final String PROPIEDAD_ANCLA_ARRANQUE = "saa.cartera.anclaArranque";

    /**
     * C27b: base de transición del ⑪, por tipo de préstamo, con el formato {@code TPPRCDGO:valor;TPPRCDGO:valor}
     * (ejemplo {@code 1:123.45;2:0;3:67.80}, punto decimal). Es lo que el asiento manual C27b del reproceso dejó en la
     * cuenta al corte anterior a {@link #PROPIEDAD_DEVENGO_COMPLETO_DESDE}; la entrega el cuadre. Obligatoria para el
     * ⑪ cuando el devengo completo está activo: no hay cero por defecto.
     */
    public static final String PROPIEDAD_ANTICIPADO_BASE_TRANSICION = "saa.cartera.anticipadoBaseTransicion";

    /** Lee una propiedad de fecha; null si no está definida; {@link IncomeException} si no es AAAA-MM-DD. */
    private static LocalDate fechaPropiedad(String nombre) throws IncomeException {
        String valor = System.getProperty(nombre);
        if (valor == null || valor.trim().isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(valor.trim());
        } catch (RuntimeException e) {
            throw new IncomeException("La propiedad del servidor " + nombre + " vale '" + valor
                    + "' y no es una fecha AAAA-MM-DD.");
        }
    }

    /** C27b: valor de {@link #PROPIEDAD_DEVENGO_COMPLETO_DESDE}, o null si no está definida. */
    public static LocalDate devengoCompletoDesde() throws IncomeException {
        return fechaPropiedad(PROPIEDAD_DEVENGO_COMPLETO_DESDE);
    }

    /** C27b: ¿el cierre con este corte usa el devengo completo (④ nuevo, ④b y ⑪)? */
    public static boolean devengoCompletoActivo(LocalDate corte) throws IncomeException {
        LocalDate desde = devengoCompletoDesde();
        return desde != null && corte != null && !corte.isBefore(desde);
    }

    /** C27b: valor de {@link #PROPIEDAD_ANCLA_ARRANQUE}, o null si no está definida. */
    public static LocalDate anclaArranque() throws IncomeException {
        return fechaPropiedad(PROPIEDAD_ANCLA_ARRANQUE);
    }

    /**
     * C27b: base de transición del ⑪ por tipo de préstamo ({@link #PROPIEDAD_ANTICIPADO_BASE_TRANSICION}), o null si la
     * propiedad no está definida.
     *
     * @throws IncomeException si el formato no es {@code TPPRCDGO:valor;...}
     */
    public static java.util.Map<Long, Double> anticipadoBaseTransicion() throws IncomeException {
        String valor = System.getProperty(PROPIEDAD_ANTICIPADO_BASE_TRANSICION);
        if (valor == null || valor.trim().isEmpty()) {
            return null;
        }
        java.util.Map<Long, Double> base = new java.util.TreeMap<Long, Double>();
        for (String par : valor.split(";")) {
            if (par.trim().isEmpty()) {
                continue;
            }
            String[] partes = par.split(":");
            try {
                if (partes.length != 2) {
                    throw new NumberFormatException();
                }
                base.put(Long.valueOf(partes[0].trim()), Double.valueOf(partes[1].trim()));
            } catch (NumberFormatException e) {
                throw new IncomeException("La propiedad del servidor " + PROPIEDAD_ANTICIPADO_BASE_TRANSICION
                        + " tiene el par '" + par.trim() + "': el formato es TPPRCDGO:valor;TPPRCDGO:valor"
                        + " (ejemplo 1:123.45;2:0;3:67.80).");
            }
        }
        return base;
    }
}
