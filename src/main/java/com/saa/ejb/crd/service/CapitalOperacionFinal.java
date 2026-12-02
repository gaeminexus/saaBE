package com.saa.ejb.crd.service;

/**
 * Columna 57 del reporte de prestamos cancelados, {@code capitalOperacionFinal}: el capital cobrado por la operacion que cancelo el prestamo
 * (definicion del lider: «el capital pagado para cancelar el prestamo, es decir, el ultimo capital pagado»). La operacion final es la misma de
 * {@code valorOperacionFinal} (el evento, o los pagos sin evento del mismo prestamo y la misma fecha).
 * <ul>
 * <li>capital de las cuotas = SUM(PGPRCPPG) de los pagos vigentes de la operacion (una cuota, o las de una puesta al dia);</li>
 * <li>capital futuro de una precancelacion o abono a capital = SUM(PGPRSLOT) de los pagos vigentes con PGPRCPPG = 0 y tipo PRECANCELACION o ABONO_CAPITAL;</li>
 * <li>5/13 (novacion o reestructuracion): la sustitucion guarda solo el valor total, no el desglose de capital: null con observacion;</li>
 * <li>condonacion: solo el capital cobrado; lo condonado no entra (tiene su columna) y la observacion lo avisa.</li>
 * </ul>
 */
public final class CapitalOperacionFinal {

    private CapitalOperacionFinal() {
    }

    public static final class Resultado {
        /** Null = sin dato (la observacion dice por que). */
        public final Double valor;
        public final String nota;

        Resultado(Double valor, String nota) {
            this.valor = valor;
            this.nota = nota;
        }
    }

    /**
     * @param sustitucion    el prestamo es 5/13
     * @param capitalCuotas  SUM(PGPRCPPG) de la operacion, o null si no hay pagos vigentes
     * @param capitalFuturo  SUM(PGPRSLOT) del capital futuro de la operacion, o null si no hay pagos vigentes
     * @param valorCondonado ACCNVLCN de la operacion (0 si no hay acuerdo)
     */
    public static Resultado deOperacion(boolean sustitucion, Double capitalCuotas, Double capitalFuturo, double valorCondonado) {
        if (sustitucion) {
            return new Resultado(null, "capitalOperacionFinal sin dato: la sustitucion no guarda el desglose de capital registrado");
        }
        if (capitalCuotas == null && capitalFuturo == null) {
            return new Resultado(null, "capitalOperacionFinal sin dato: la operacion final no tiene pagos vigentes con desglose de capital");
        }
        double valor = redondear((capitalCuotas != null ? capitalCuotas : 0.0) + (capitalFuturo != null ? capitalFuturo : 0.0));
        String nota = valorCondonado > 0.005
            ? "hubo valor condonado en la operacion final: el capital condonado no entra en capitalOperacionFinal (solo el capital cobrado)" : null;
        return new Resultado(Double.valueOf(valor), nota);
    }

    /** Suma de los capitales de las cuotas que pago la operacion (una puesta al dia de varias cuotas suma todas). */
    public static double sumar(double... capitalesPorPago) {
        double s = 0.0;
        for (double c : capitalesPorPago) {
            s += c;
        }
        return redondear(s);
    }

    private static double redondear(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
