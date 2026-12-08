package com.saa.ejb.crd.service;

import java.time.LocalDate;

/**
 * Congelamiento del préstamo de un fallecido a la fecha del deceso (DISENO-FALLECIMIENTO-PARTICIPE.md §2). UNA sola fecha
 * efectiva, que leen la mora (Java y SQL), el interés de las cuotas posteriores (cierre ④ y provisión ⑦) y el estado de las
 * cuotas, para que no se desfasen entre sí:
 * <ul>
 * <li>Propiedad {@code saa.crd.fallecimiento.congelarPrestamos}, apagada: apagada ninguna de estas funciones cambia nada (el
 * SQL es el mismo String de siempre).</li>
 * <li>La fecha de congelamiento es {@code CRD.PRST.PRSTFCCG} (nula salvo fallecidos). La mora se calcula como máximo a esa
 * fecha; el interés de las cuotas con vencimiento POSTERIOR se trata como condonado (el mismo mecanismo de cálculo de
 * plazo vencido, D25: no se persiste, solo no se devenga ni se provisiona); la cuota vencida antes del deceso queda como está.</li>
 * <li>En plazo vencido (8) manda la fecha más temprana: el interés ya lo condona la declaración desde su fecha; esta regla suma
 * la del deceso con OR, así que rige la que llegue primero. La mora no se condona en plazo vencido: solo la limita el deceso.</li>
 * <li>Cierre histórico: un corte anterior al deceso no ve el congelamiento ({@code LEAST(corte, PRSTFCCG) = corte}).</li>
 * </ul>
 *
 * <p><b>Reanudación (R1, DISENO-FALLECIMIENTO-PARTICIPE.md §6.1, garante con saldo vivo).</b> Con {@code saa.crd.fallecimiento.garanteSaldoVivo}
 * (apagada) y una fecha de reanudación {@code PRSTFCRN}, el período {@code [PRSTFCCG, PRSTFCRN)} queda congelado PARA SIEMPRE (nadie lo recalcula) y
 * desde {@code PRSTFCRN} el devengo corre normal, sin retroactivo: {@code PRSTFCCG} nunca se borra. Los días de mora de una cuota son los días entre su
 * vencimiento y el corte MENOS los que caen dentro del período congelado; el interés de una cuota se condona si su vencimiento cae en
 * {@code (PRSTFCCG, PRSTFCRN]} (la primera cuota que vence después de reanudar devenga completa: simplificación a confirmar con el contador). Con la
 * propiedad apagada o con {@code PRSTFCRN} nula, cada función de abajo es EXACTAMENTE la de antes.</p>
 */
public final class ReglaCongelamientoFallecido {

    public static final String PROPIEDAD = "saa.crd.fallecimiento.congelarPrestamos";

    /** Habilita la reanudación (PRSTFCRN) y el flujo GARANTE_SALDO_VIVO; exige además el congelamiento. */
    public static final String PROPIEDAD_REANUDACION = "saa.crd.fallecimiento.garanteSaldoVivo";

    /** Columna de CRD.PRST con la fecha de reanudación (alias {@code p} en las consultas del cierre). */
    public static final String COLUMNA_REANUDACION_SQL = "p.PRSTFCRN";

    /** Columna de CRD.PRST con la fecha de congelamiento (alias {@code p} en las consultas del cierre). */
    public static final String COLUMNA_SQL = "p.PRSTFCCG";

    private ReglaCongelamientoFallecido() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    public static boolean reanudacionActiva() {
        return activa() && Boolean.parseBoolean(System.getProperty(PROPIEDAD_REANUDACION, "false").trim());
    }

    /**
     * Nivel PRÉSTAMO: la fecha con la que se listan las cuotas exigibles. Con reanudación y {@code fecha >= PRSTFCRN} no se limita (el devengo corrió
     * normal desde allí); si no, la de siempre ({@code min(fecha, PRSTFCCG)}).
     */
    public static LocalDate fechaEfectivaPrestamo(LocalDate fecha, LocalDate fechaCongelamiento, LocalDate fechaReanudacion) {
        return fechaEfectivaPrestamo(activa(), reanudacionActiva(), fecha, fechaCongelamiento, fechaReanudacion);
    }

    public static LocalDate fechaEfectivaPrestamo(boolean activa, boolean reanudacion, LocalDate fecha, LocalDate fechaCongelamiento, LocalDate fechaReanudacion) {
        if (activa && reanudacion && fecha != null && fechaReanudacion != null && !fecha.isBefore(fechaReanudacion)) {
            return fecha;
        }
        return fechaEfectiva(activa, fecha, fechaCongelamiento);
    }

    /**
     * Nivel CUOTA: la fecha efectiva para contar días de mora desde el vencimiento: {@code fecha − días del período congelado que caen entre el
     * vencimiento y la fecha}. Sin reanudación es la de siempre.
     */
    public static LocalDate fechaEfectivaCuota(LocalDate fecha, LocalDate vencimiento, LocalDate fechaCongelamiento, LocalDate fechaReanudacion) {
        return fechaEfectivaCuota(activa(), reanudacionActiva(), fecha, vencimiento, fechaCongelamiento, fechaReanudacion);
    }

    public static LocalDate fechaEfectivaCuota(boolean activa, boolean reanudacion, LocalDate fecha, LocalDate vencimiento, LocalDate fechaCongelamiento,
            LocalDate fechaReanudacion) {
        if (!activa || !reanudacion || fecha == null || fechaReanudacion == null || fechaCongelamiento == null || vencimiento == null) {
            return fechaEfectiva(activa, fecha, fechaCongelamiento);
        }
        LocalDate desde = vencimiento.isAfter(fechaCongelamiento) ? vencimiento : fechaCongelamiento;
        LocalDate hasta = fecha.isBefore(fechaReanudacion) ? fecha : fechaReanudacion;
        long solape = java.time.temporal.ChronoUnit.DAYS.between(desde, hasta);
        return solape > 0 ? fecha.minusDays(solape) : fecha;
    }

    /** La fecha con la que se calcula la mora: la dada, o la de congelamiento si es anterior. Apagada o sin congelamiento, la dada. */
    public static LocalDate fechaEfectiva(LocalDate fecha, LocalDate fechaCongelamiento) {
        return fechaEfectiva(activa(), fecha, fechaCongelamiento);
    }

    public static LocalDate fechaEfectiva(boolean activa, LocalDate fecha, LocalDate fechaCongelamiento) {
        if (!activa || fecha == null || fechaCongelamiento == null) {
            return fecha;
        }
        return fechaCongelamiento.isBefore(fecha) ? fechaCongelamiento : fecha;
    }

    /** {@code true} si el interés de la cuota (vencimiento posterior al deceso) no se devenga ni se provisiona. */
    public static boolean interesCondonado(LocalDate vencimiento, LocalDate fechaCongelamiento) {
        return interesCondonado(activa(), vencimiento, fechaCongelamiento);
    }

    public static boolean interesCondonado(boolean activa, LocalDate vencimiento, LocalDate fechaCongelamiento) {
        return activa && vencimiento != null && fechaCongelamiento != null && vencimiento.isAfter(fechaCongelamiento);
    }

    /** El interés de la cuota no se devenga: su vencimiento cae en {@code (PRSTFCCG, PRSTFCRN]} (sin reanudación, la regla de siempre: posterior a PRSTFCCG). */
    public static boolean interesCondonado(LocalDate vencimiento, LocalDate fechaCongelamiento, LocalDate fechaReanudacion) {
        return interesCondonado(activa(), reanudacionActiva(), vencimiento, fechaCongelamiento, fechaReanudacion);
    }

    public static boolean interesCondonado(boolean activa, boolean reanudacion, LocalDate vencimiento, LocalDate fechaCongelamiento, LocalDate fechaReanudacion) {
        if (!interesCondonado(activa, vencimiento, fechaCongelamiento)) {
            return false;
        }
        return !(reanudacion && fechaReanudacion != null && vencimiento.isAfter(fechaReanudacion));
    }

    /**
     * SQL: la fecha de corte efectiva de la mora. Apagada devuelve la expresión tal cual (el SQL no cambia); encendida,
     * {@code LEAST(corte, NVL(p.PRSTFCCG, corte))}.
     */
    public static String sqlCorteEfectivo(String corteExpr) {
        return sqlCorteEfectivo(activa(), reanudacionActiva(), corteExpr);
    }

    public static String sqlCorteEfectivo(boolean activa, String corteExpr) {
        return sqlCorteEfectivo(activa, false, corteExpr);
    }

    /**
     * Con reanudación, por FILA (usa el alias {@code d} de la cuota): sin PRSTFCRN la misma {@code LEAST} de siempre; con ella,
     * {@code corte − días del período congelado entre el vencimiento y el corte}.
     */
    public static String sqlCorteEfectivo(boolean activa, boolean reanudacion, String corteExpr) {
        if (!activa) {
            return corteExpr;
        }
        String antes = "LEAST(" + corteExpr + ", NVL(" + COLUMNA_SQL + ", " + corteExpr + "))";
        if (!reanudacion) {
            return antes;
        }
        return "(CASE WHEN " + COLUMNA_REANUDACION_SQL + " IS NULL THEN " + antes + " ELSE (" + corteExpr + " - GREATEST(0, LEAST(" + corteExpr + ", "
            + COLUMNA_REANUDACION_SQL + ") - GREATEST(TRUNC(d.DTPRFCVN), NVL(" + COLUMNA_SQL + ", " + corteExpr + ")))) END)";
    }

    /** SQL: la condición extra de interés condonado (para unir con OR a la de plazo vencido). Apagada, cadena vacía. */
    public static String sqlInteresCondonadoExtra() {
        return sqlInteresCondonadoExtra(activa(), reanudacionActiva());
    }

    public static String sqlInteresCondonadoExtra(boolean activa) {
        return sqlInteresCondonadoExtra(activa, false);
    }

    /** Con reanudación, la cuota que vence DESPUÉS de PRSTFCRN ya no se condona. Sin ella, la cadena de siempre. */
    public static String sqlInteresCondonadoExtra(boolean activa, boolean reanudacion) {
        if (!activa) {
            return "";
        }
        String ventana = reanudacion ? " AND (" + COLUMNA_REANUDACION_SQL + " IS NULL OR d.DTPRFCVN <= " + COLUMNA_REANUDACION_SQL + ")" : "";
        return " OR (" + COLUMNA_SQL + " IS NOT NULL AND d.DTPRFCVN > " + COLUMNA_SQL + ventana + ") ";
    }

    /** Envuelve la condición de interés condonado con la extra; sin extra devuelve la misma cadena. */
    public static String conInteresCondonadoExtra(String condicion, boolean activa) {
        return conInteresCondonadoExtra(condicion, activa, false);
    }

    public static String conInteresCondonadoExtra(String condicion, boolean activa, boolean reanudacion) {
        String extra = sqlInteresCondonadoExtra(activa, reanudacion);
        return extra.isEmpty() ? condicion : " (" + condicion + extra + ") ";
    }
}
