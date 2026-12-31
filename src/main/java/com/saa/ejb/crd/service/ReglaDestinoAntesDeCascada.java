package com.saa.ejb.crd.service;

import com.saa.rubros.DestinoSobrante;

/**
 * P5 / P5b (2026-12-31): el destino del sobrante elegido por el operador (CRD.DSSB) actúa ANTES de la cascada del motor, no
 * solo sobre lo que el motor no logra colocar. Rige siempre: ya no hay propiedad que lo encienda ni lo apague.
 * <ul>
 * <li>Con un destino activo de tipo 3 (devolución) o 2 (aporte), al motor va solo lo exigible al corte de la carga (saldo de las
 * cuotas que vencen hasta el último día del mes de afectación); lo que sobre pasa por {@code aplicarDestinoSobrante}.</li>
 * <li>Con varios préstamos en la fila, lo recibido se reparte entre ellos sobre lo exigible de cada uno
 * ({@link #repartirSobreExigibles}); solo lo que queda después de cubrirlos a todos es sobrante.</li>
 * <li>En aportes (AH) con esos destinos el devengo no anticipa meses posteriores al de la carga: el exceso va al destino.</li>
 * <li>Destino «aporte»: una sola fila APRT EXCEDENTE_PETRO sin devengo y con la marca del producto.</li>
 * <li>Al registrar un destino «aporte» se valida que el partícipe tenga ese tipo (vigencia o aportes previos).</li>
 * <li>Un destino que no aplica nada es una novedad bloqueante explícita, nunca silencio.</li>
 * </ul>
 * Con destino 1 (siguiente cuota), sin destino, o en reproceso, todo queda exactamente como antes.
 */
public final class ReglaDestinoAntesDeCascada {

    private ReglaDestinoAntesDeCascada() {
    }

    /**
     * P5b (varios préstamos en la fila): reparte lo recibido sobre lo exigible de cada préstamo, en el orden dado. Devuelve un
     * arreglo de largo n+1: las posiciones [0..n-1] son lo que va a cada préstamo, {@code min(restante, exigible_i)} a
     * centavos (un exigible negativo cuenta como 0); la posición [n] es el sobrante, 0 si no pasa de 0,01. Nunca cascada hacia
     * cuotas futuras: ningún préstamo recibe más que su exigible.
     */
    public static double[] repartirSobreExigibles(double recibido, double[] exigiblesEnOrden) {
        int n = exigiblesEnOrden == null ? 0 : exigiblesEnOrden.length;
        double[] partes = new double[n + 1];
        double restante = Math.round(recibido * 100.0) / 100.0;
        for (int i = 0; i < n; i++) {
            double exigible = Math.max(0.0, Math.round(exigiblesEnOrden[i] * 100.0) / 100.0);
            double parte = Math.max(0.0, Math.min(restante, exigible));
            partes[i] = Math.round(parte * 100.0) / 100.0;
            restante = Math.round((restante - partes[i]) * 100.0) / 100.0;
        }
        partes[n] = restante > 0.01 ? restante : 0.0;
        return partes;
    }

    /**
     * P5b: orden del reparto entre varios préstamos de una fila. Primero {@code primero} (el préstamo de la primera cuota con
     * saldo, con el que se validó el HS) y después los demás de {@code lista} en el orden en que vienen, sin repetir el primero.
     * La usan la aplicación de la carga y la estimación, para que no puedan divergir.
     */
    public static <T> java.util.List<T> ordenDelReparto(T primero, java.util.List<T> lista, java.util.function.Function<T, Long> id) {
        java.util.List<T> orden = new java.util.ArrayList<>();
        orden.add(primero);
        Long idPrimero = id.apply(primero);
        if (lista != null) {
            for (T t : lista) {
                Long i = t != null ? id.apply(t) : null;
                if (i != null && !i.equals(idPrimero)) {
                    orden.add(t);
                }
            }
        }
        return orden;
    }

    /** ¿El tipo de destino se ejecuta antes de la cascada? Solo devolución (3) y aporte (2); la siguiente cuota (1) no. */
    public static boolean actuaAntesDeLaCascada(int tipoDestino) {
        return tipoDestino == DestinoSobrante.DEVOLUCION || tipoDestino == DestinoSobrante.APORTE;
    }

    /** Lo que sobra sobre lo exigible, a centavos; 0 si lo recibido no pasa de lo exigible (o no hay dato). */
    public static double sobranteSobreExigible(double recibido, double exigible) {
        double sobra = Math.round((recibido - Math.max(0.0, exigible)) * 100.0) / 100.0;
        return sobra > 0.01 ? sobra : 0.0;
    }

    /** ¿Una cuota cuenta como exigible al corte? Vence en o antes del corte (sin fecha de vencimiento: no cuenta). */
    public static boolean exigibleAlCorte(java.time.LocalDateTime vencimiento, java.time.LocalDateTime corte) {
        return vencimiento != null && corte != null && !vencimiento.isAfter(corte);
    }

    /** ¿El partícipe tiene el tipo de aporte? Con una vigencia de ese tipo, o con aportes previos de ese tipo. */
    public static boolean tieneTipoAporte(boolean conVigenciaDelTipo, double aportadoDelTipo) {
        return conVigenciaDelTipo || aportadoDelTipo > 0.005;
    }

    /** Mensaje de la novedad bloqueante cuando el destino elegido no aplicó (todo o parte) de lo que le tocaba. */
    public static String mensajeSinEfecto(int tipoDestino, double debia, double aplicado, String contexto) {
        double faltan = Math.round((debia - aplicado) * 100.0) / 100.0;
        return "Destino elegido sin efecto: el destino del sobrante («" + nombreDestino(tipoDestino) + "») debía recibir $"
            + String.format(java.util.Locale.ROOT, "%.2f", debia) + " (" + contexto + ") y aplicó $"
            + String.format(java.util.Locale.ROOT, "%.2f", aplicado) + "; faltan $" + String.format(java.util.Locale.ROOT, "%.2f", faltan)
            + ". Requiere distribución manual (AVPC).";
    }

    public static String nombreDestino(int tipoDestino) {
        switch (tipoDestino) {
        case DestinoSobrante.SIGUIENTE_CUOTA:
            return "siguiente cuota";
        case DestinoSobrante.APORTE:
            return "aporte";
        case DestinoSobrante.DEVOLUCION:
            return "devolución";
        default:
            return "tipo " + tipoDestino;
        }
    }
}
