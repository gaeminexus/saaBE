package com.saa.ejb.crd.service;

/**
 * D-325: la mora BRUTA de una cuota al corte, por tramos (sobre el capital pendiente de cada tramo), en SQL de Oracle.
 * Es la misma cuenta que {@code PrelacionCuotas.moraSobreCapitalPendiente} y {@code ProcesoMoraPrestamoServiceImpl.moraDeCuota}
 * (proceso diario), para que al corte la mora del cierre, la del proceso diario y la del G48 coincidan.
 *
 * <p>Con {@code P(t)} = capital pendiente de la cuota en el día {@code t} = {@code max(0, C − pagos de capital con fecha <= t)}:
 * {@code f(x) = tasaDiaria × Σ P(t)} para los días {@code t} entre el vencimiento y {@code x}. Como {@code P} es constante entre
 * pagos, {@code Σ P(t) = P0 × (x − V) + Σ_i ΔP_i × (x − F_i)} sobre los pagos {@code i} con fecha {@code F_i} entre el vencimiento
 * {@code V} y {@code x}, con {@code ΔP_i = P_i − P_(i−1)} (cero o negativo) y {@code P0 = max(0, C − pagos hasta V)}. El tope en 0
 * (capital sobre-pagado) sale de calcular {@code P_i = max(0, C − acumulado)} ANTES de la diferencia; los pagos del mismo día se
 * agrupan por fecha.</p>
 *
 * <p>La mora bruta de la cuota al corte {@code ce} (corte efectivo) es:
 * {@code base + max(0, f(ce) − f(ini2))}, con {@code base = max(0, mora neta cobrada)} solo si la cuota tiene algún PGPR vigente
 * con mora &gt; 0 (si no, 0), {@code ini2 = max(vencimiento, DTPRFCIM, [inicio de devengo], fecha del último PGPR con mora &gt; 0)}; con
 * {@code base} y sin capital pendiente, solo {@code base}. Es {@code moraDeCuota}. Sin cobros ni DTPRFCIM: {@code f(ce)}.</p>
 *
 * <p>Uso: {@link #vista} es una tabla derivada SIN correlación (una fila por cuota con pagos) que se une por
 * {@code DTPRCDGO} a una consulta con los alias {@code d} (CRD.DTPR) y {@code p} (CRD.PRST); {@link #brutaSql} es la expresión de
 * la mora bruta sobre las columnas de esa vista. Parámetros: {@code :corte}, {@code :corteSig} y, con {@code conInicioMora},
 * {@code :inicioMora}. Se usa solo con corte {@code >= saa.cartera.moraSobreCapitalPendienteDesde}
 * ({@link PrelacionCuotas#moraPorTramosAplica}); antes, el SQL de siempre.</p>
 */
public final class MoraTramosSql {

    private MoraTramosSql() {
    }

    /** Columnas de la vista: DTPRCDGO, TP0, TSC, TSI, TULT, TMNETA, TCPAG, TINI2. */
    public static String vista(boolean conInicioMora) {
        final String ce = ReglaCongelamientoFallecido.sqlCorteEfectivo(":corte");
        final String v = "TRUNC(d.DTPRFCVN)";
        final String ini = "GREATEST(" + v + ", NVL(TRUNC(d.DTPRFCIM), " + v + ")"
            + (conInicioMora ? ", :inicioMora" : "") + ")";
        // A: pagos vigentes con fecha <= corte, agrupados por cuota y día
        final String a = "SELECT q.DTPRCDGO DTPRCDGO, TRUNC(q.PGPRFCHA) F, SUM(NVL(q.PGPRCPPG,0)) C, SUM(NVL(q.PGPRMRPG,0)) M, "
            + "MAX(CASE WHEN NVL(q.PGPRMRPG,0) > 0 THEN 1 ELSE 0 END) CM "
            + "FROM CRD.PGPR q WHERE (q.PGPRANUL IS NULL OR q.PGPRANUL = 0) AND (q.PGPRFCHA IS NULL OR q.PGPRFCHA < :corteSig) "
            + "GROUP BY q.DTPRCDGO, TRUNC(q.PGPRFCHA)";
        // B: con la cuota; acumulados por cuota (pagos hasta el vencimiento, acumulado posterior, total, mora neta, último cobro)
        final String b = "SELECT a.DTPRCDGO DTPRCDGO, a.F F, a.C C, NVL(d.DTPRCPTL,0) C0, " + v + " V, " + ce + " XC, " + ini + " INI, "
            + "SUM(CASE WHEN a.F IS NULL OR a.F <= " + v + " THEN a.C ELSE 0 END) OVER (PARTITION BY a.DTPRCDGO) PRE, "
            + "SUM(CASE WHEN a.F > " + v + " THEN a.C ELSE 0 END) OVER (PARTITION BY a.DTPRCDGO ORDER BY a.F "
            + "ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) CUM, "
            + "SUM(a.C) OVER (PARTITION BY a.DTPRCDGO) CPAG, SUM(a.M) OVER (PARTITION BY a.DTPRCDGO) MNETA, "
            + "MAX(CASE WHEN a.CM = 1 THEN a.F END) OVER (PARTITION BY a.DTPRCDGO) ULT "
            + "FROM (" + a + ") a JOIN CRD.DTPR d ON d.DTPRCDGO = a.DTPRCDGO JOIN CRD.PRST p ON p.PRSTCDGO = d.PRSTCDGO";
        // C: capital pendiente antes de los pagos (P0), tras cada pago (P) e inicio efectivo (con el último cobro)
        final String c = "SELECT b.*, GREATEST(0, b.C0 - b.PRE) P0, GREATEST(0, b.C0 - b.PRE - b.CUM) P, "
            + "GREATEST(b.INI, NVL(b.ULT, b.INI)) INI2 FROM (" + b + ") b";
        // D: variación del capital pendiente en cada fecha de pago
        final String dd = "SELECT c.*, c.P - LAG(c.P, 1, c.P0) OVER (PARTITION BY c.DTPRCDGO ORDER BY c.F) DP FROM (" + c + ") c";
        // E: una fila por cuota
        return "SELECT e.DTPRCDGO DTPRCDGO, MAX(e.P0) TP0, "
            + "SUM(CASE WHEN e.F > e.V AND e.F < e.XC THEN e.DP * (e.XC - e.F) ELSE 0 END) TSC, "
            + "SUM(CASE WHEN e.F > e.V AND e.F < e.INI2 THEN e.DP * (e.INI2 - e.F) ELSE 0 END) TSI, "
            + "MAX(e.ULT) TULT, MAX(e.MNETA) TMNETA, MAX(e.CPAG) TCPAG, MAX(e.INI2) TINI2 "
            + "FROM (" + dd + ") e GROUP BY e.DTPRCDGO";
    }

    /**
     * Mora bruta al corte (redondeada a 2 decimales) de la cuota {@code d}, con las columnas de la vista unida como
     * {@code alias} (LEFT JOIN: una cuota sin pagos no tiene fila y vale como capital completo sin pagos).
     */
    public static String brutaSql(String alias, boolean conInicioMora) {
        final String ce = ReglaCongelamientoFallecido.sqlCorteEfectivo(":corte");
        final String v = "TRUNC(d.DTPRFCVN)";
        final String ini = "GREATEST(" + v + ", NVL(TRUNC(d.DTPRFCIM), " + v + ")"
            + (conInicioMora ? ", :inicioMora" : "") + ")";
        final String tasa = "(CASE WHEN NVL(p.PRSTINNM,0) > 0 THEN p.PRSTINNM ELSE 9 END) / 36000";
        final String p0 = "NVL(" + alias + ".TP0, NVL(d.DTPRCPTL,0))";
        final String rawCorte = "ROUND(" + tasa + " * (" + p0 + " * GREATEST(" + ce + " - " + v + ", 0) + NVL(" + alias + ".TSC, 0)), 2)";
        final String ini2 = "NVL(" + alias + ".TINI2, " + ini + ")";
        final String rawIni = "ROUND(" + tasa + " * (" + p0 + " * GREATEST(" + ini2 + " - " + v + ", 0) + NVL(" + alias + ".TSI, 0)), 2)";
        final String nueva = "GREATEST(0, " + rawCorte + " - " + rawIni + ")";
        return " ROUND(CASE WHEN " + alias + ".TULT IS NOT NULL THEN GREATEST(0, " + alias + ".TMNETA) + "
            + "(CASE WHEN NVL(d.DTPRCPTL,0) - NVL(" + alias + ".TCPAG, 0) <= 0.004 THEN 0 ELSE " + nueva + " END) "
            + "ELSE " + nueva + " END, 2) ";
    }
}
