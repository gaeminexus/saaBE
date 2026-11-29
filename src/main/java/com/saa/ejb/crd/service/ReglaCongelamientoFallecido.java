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
 */
public final class ReglaCongelamientoFallecido {

    public static final String PROPIEDAD = "saa.crd.fallecimiento.congelarPrestamos";

    /** Columna de CRD.PRST con la fecha de congelamiento (alias {@code p} en las consultas del cierre). */
    public static final String COLUMNA_SQL = "p.PRSTFCCG";

    private ReglaCongelamientoFallecido() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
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

    /**
     * SQL: la fecha de corte efectiva de la mora. Apagada devuelve la expresión tal cual (el SQL no cambia); encendida,
     * {@code LEAST(corte, NVL(p.PRSTFCCG, corte))}.
     */
    public static String sqlCorteEfectivo(String corteExpr) {
        return sqlCorteEfectivo(activa(), corteExpr);
    }

    public static String sqlCorteEfectivo(boolean activa, String corteExpr) {
        return activa ? "LEAST(" + corteExpr + ", NVL(" + COLUMNA_SQL + ", " + corteExpr + "))" : corteExpr;
    }

    /** SQL: la condición extra de interés condonado (para unir con OR a la de plazo vencido). Apagada, cadena vacía. */
    public static String sqlInteresCondonadoExtra() {
        return sqlInteresCondonadoExtra(activa());
    }

    public static String sqlInteresCondonadoExtra(boolean activa) {
        return activa ? " OR (" + COLUMNA_SQL + " IS NOT NULL AND d.DTPRFCVN > " + COLUMNA_SQL + ") " : "";
    }

    /** Envuelve la condición de interés condonado con la extra; sin extra devuelve la misma cadena. */
    public static String conInteresCondonadoExtra(String condicion, boolean activa) {
        String extra = sqlInteresCondonadoExtra(activa);
        return extra.isEmpty() ? condicion : " (" + condicion + extra + ") ";
    }
}
