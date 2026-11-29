package com.saa.ejb.crd.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * N-4: reglas puras (sin EJB ni BD) de los dos topes del cierre de cartera, ambos por propiedad de sistema y SIN valor por defecto (sin la propiedad el cierre se comporta como
 * antes: solo avisa).
 * <ul>
 * <li>{@link #PROPIEDAD_TOPE_NETEO}: tope del residuo «sin explicar» del neteo ⑥. Con tope, |residuo| menor o igual al tope se asienta en la misma corrida; mayor, se bloquea.</li>
 * <li>{@link #PROPIEDAD_TOLERANCIA_BANDAS}: tolerancia del neto de un grupo del ajuste de bandas ⑨. Con tolerancia, un neto mayor se bloquea en vez de dejarse en la banda .25.</li>
 * </ul>
 */
public final class TopesCierreCartera {

    public static final String PROPIEDAD_TOPE_NETEO = "saa.cartera.topeNeteoSinExplicar";
    public static final String PROPIEDAD_TOLERANCIA_BANDAS = "saa.cartera.toleranciaBandas";
    /** Prefijo de los avisos que la ejecucion convierte en rechazo (la previsualizacion los muestra como advertencia). */
    public static final String PREFIJO_BLOQUEO = "N4_BLOQUEA: ";

    public enum AccionNeteo { SIN_RESIDUO, SOLO_AVISA, ASIENTA, BLOQUEA, ASIENTA_CON_EXCEPCION, EXCEPCION_SIN_MOTIVO }

    /** Prefijo de los avisos de una excepcion usada: la corrida los copia a su observacion como constancia. */
    public static final String PREFIJO_EXCEPCION = "N4_EXCEPCION: ";


    private TopesCierreCartera() {
    }

    /** Valor de la propiedad: nulo si no esta, esta en blanco, no es numero o es negativo (en cualquiera de esos casos el tope no rige). */
    public static Double leeLimite(String valor) {
        if (valor == null || valor.trim().isEmpty()) {
            return null;
        }
        try {
            double v = Double.parseDouble(valor.trim().replace(',', '.'));
            return v < 0 || Double.isNaN(v) || Double.isInfinite(v) ? null : Double.valueOf(v);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static Double topeNeteo() {
        return leeLimite(System.getProperty(PROPIEDAD_TOPE_NETEO));
    }

    public static Double toleranciaBandas() {
        return leeLimite(System.getProperty(PROPIEDAD_TOLERANCIA_BANDAS));
    }

    /**
     * Que hacer con el residuo sin explicar del neteo (positivo o negativo).
     *
     * @param minimo menor valor que se considera residuo (0,005)
     */
    public static AccionNeteo accionNeteo(double sinExplicar, Double tope, double minimo) {
        if (Math.abs(sinExplicar) < minimo) {
            return AccionNeteo.SIN_RESIDUO;
        }
        if (tope == null) {
            return AccionNeteo.SOLO_AVISA;
        }
        return Math.abs(sinExplicar) <= tope.doubleValue() ? AccionNeteo.ASIENTA : AccionNeteo.BLOQUEA;
    }

    /**
     * N-4b (contador, 28-nov): el residuo del neteo es lo que QUEDA en la cuenta por cobrar de prestamos despues del neteo, saldo - neteo (el «quedan en» del aviso), NO el «Sin explicar»
     * (que suma ademas el complemento de apertura que falta). Septiembre: Sin explicar +437,15 y queda -385,12; el asiento fue D 1.4.05.10 por 385,12.
     */
    public static double residuoQueQueda(double saldo, double neteo) {
        return Math.round((saldo - neteo) * 100.0) / 100.0;
    }

    /** El «Sin explicar» del aviso: lo que queda mas lo que falta del complemento de apertura (solo informativo). */
    public static double sinExplicar(double queda, double faltaComplemento) {
        return Math.round((queda + faltaComplemento) * 100.0) / 100.0;
    }

    /** Con la accion BLOQUEA: la excepcion con motivo la convierte en ASIENTA_CON_EXCEPCION; sin motivo, en EXCEPCION_SIN_MOTIVO. Otras acciones no cambian. */
    public static AccionNeteo conExcepcion(AccionNeteo accion, Boolean excepcion, String motivo) {
        if (accion != AccionNeteo.BLOQUEA || !Boolean.TRUE.equals(excepcion)) {
            return accion;
        }
        return motivo == null || motivo.trim().isEmpty() ? AccionNeteo.EXCEPCION_SIN_MOTIVO : AccionNeteo.ASIENTA_CON_EXCEPCION;
    }

    /** El residuo se corrige llevando a la cuenta por cobrar de prestamos lo que le falta o le sobra: residuo que queda NEGATIVO (la cuenta quedo corta) = D por cobrar / H por aplicar; POSITIVO = D por aplicar / H por cobrar. */
    public static boolean alDebePorCobrar(double sinExplicar) {
        return sinExplicar < 0;
    }

    /** El neto de un grupo del ⑨ supera la tolerancia (solo si hay tolerancia). */
    public static boolean excedeTolerancia(double neto, Double tolerancia) {
        return tolerancia != null && Math.abs(neto) > tolerancia.doubleValue();
    }

    /** Los {@code n} prestamos que mas aportan al neteo, de mayor a menor: «#3641 211.94; #69700 124.42». */
    public static String mayoresAportes(Map<Long, Double> neteoPorPrestamo, int n) {
        List<Map.Entry<Long, Double>> l = new ArrayList<Map.Entry<Long, Double>>(neteoPorPrestamo.entrySet());
        l.sort(Comparator.comparing((Map.Entry<Long, Double> e) -> e.getValue()).reversed().thenComparing(Map.Entry::getKey));
        StringBuilder sb = new StringBuilder();
        int k = 0;
        for (Map.Entry<Long, Double> e : l) {
            if (k++ >= n) {
                break;
            }
            sb.append(sb.length() > 0 ? "; " : "").append('#').append(e.getKey()).append(' ').append(String.format(Locale.US, "%.2f", e.getValue()));
        }
        return sb.toString();
    }

    /**
     * Operaciones a las que se puede atribuir un neto del ⑨ por coincidencia de monto: cuotas cuyo capital pendiente es el neto, y prestamos cuyo capital pendiente total lo es.
     * La contabilidad no guarda el capital por operacion, asi que esto es una pista (el monto coincide), no una prueba.
     *
     * @param cuotas filas {idPrestamo, numeroCuota, capitalPendiente}
     */
    public static List<String> coincidenciasDeMonto(List<double[]> cuotas, double neto, int maximo) {
        double objetivo = Math.abs(neto);
        List<String> r = new ArrayList<String>();
        java.util.Map<Long, Double> porPrestamo = new java.util.LinkedHashMap<Long, Double>();
        for (double[] c : cuotas) {
            porPrestamo.merge((long) c[0], c[2], Double::sum);
            if (Math.abs(c[2] - objetivo) <= 0.01 && r.size() < maximo) {
                r.add("préstamo " + (long) c[0] + " cuota " + (long) c[1] + " (capital pendiente " + String.format(Locale.US, "%.2f", c[2]) + ")");
            }
        }
        for (java.util.Map.Entry<Long, Double> e : porPrestamo.entrySet()) {
            if (Math.abs(e.getValue() - objetivo) <= 0.01 && r.size() < maximo) {
                r.add("préstamo " + e.getKey() + " (capital pendiente total " + String.format(Locale.US, "%.2f", e.getValue()) + ")");
            }
        }
        return r;
    }
}
