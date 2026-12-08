package com.saa.ejb.rpr.util;

import java.util.List;
import java.util.Locale;

/**
 * P3-e2 I15: la condicion «G48 con saldo menor a 20 USD» en UN solo lugar. La usan la regla ADVERTENCIA de {@code ValidacionEstructurasGServiceImpl}
 * (observaciones de la ejecucion G) y el control {@code G48_SALDO_MENOR_20} del semaforo del cierre ({@code ControlCierreServiceImpl}), para que las dos
 * midan lo mismo. Un prestamo al que le quedan menos de 20 USD seguramente se dio por pagado (cobrando de la cuenta individual o condonando).
 */
public final class CondicionesG48 {

    /** Tope de operaciones que se listan en el detalle del control. */
    public static final int MAXIMO_LISTADAS = 30;

    /** Por vencer + vencido, mayor a 0,004 y menor a 20. El alias de la tabla es {@code x} ({@code RPR.CG48 x}). */
    public static final String SALDO_MENOR_20 =
            "nvl(x.CG48VPVN, 0) + nvl(x.CG48VLVN, 0) > 0.004 and nvl(x.CG48VPVN, 0) + nvl(x.CG48VLVN, 0) < 20";

    private CondicionesG48() {
    }

    /** Cuenta las operaciones de la ejecucion (parametro ?). */
    public static String sqlConteoSaldoMenor20() {
        return "select count(*) from RPR.CG48 x where x.CG48EJRD = ? and " + SALDO_MENOR_20;
    }

    /** Las primeras {@link #MAXIMO_LISTADAS} operaciones y su saldo (parametro ?). Solo numero de operacion, sin nombres. */
    public static String sqlEjemplosSaldoMenor20() {
        return "select x.CG48NMOP, nvl(x.CG48VPVN, 0) + nvl(x.CG48VLVN, 0) from RPR.CG48 x where x.CG48EJRD = ? and " + SALDO_MENOR_20
                + " order by x.CG48NMOP fetch first " + MAXIMO_LISTADAS + " rows only";
    }

    /**
     * El detalle del control: «N operación(es) de la G48 con saldo &lt; 20 USD — confirmar si se dio por pagado: op (saldo); …», con tope de 30 y
     * «… y N más». Sin operaciones devuelve null.
     *
     * @param total		: Cantidad de operaciones que cumplen la condicion
     * @param ejemplos	: Filas {numero de operacion, saldo}; se listan como maximo {@link #MAXIMO_LISTADAS}
     */
    public static String armaTexto(long total, List<Object[]> ejemplos) {
        if (total <= 0) {
            return null;
        }
        StringBuilder sb = new StringBuilder().append(total).append(" operación(es) de la G48 con saldo < 20 USD — confirmar si se dio por pagado:");
        int n = 0;
        if (ejemplos != null) {
            for (Object[] f : ejemplos) {
                if (n >= MAXIMO_LISTADAS) {
                    break;
                }
                double saldo = f[1] instanceof Number ? ((Number) f[1]).doubleValue() : 0D;
                sb.append(n == 0 ? " " : "; ").append(f[0] != null ? String.valueOf(f[0]).trim() : "?")
                        .append(" (").append(String.format(Locale.US, "%.2f", saldo)).append(")");
                n++;
            }
        }
        if (total > n) {
            sb.append(" … y ").append(total - n).append(" más");
        }
        return sb.append('.').toString();
    }
}
