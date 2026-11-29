package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Comportamiento de pago del partícipe para la pantalla del comité (DISENO-MODULO-SOLICITUDES.md §12.1): de las cuotas que
 * vencieron en los últimos 12 o 24 meses, cuántas se pagaron a tiempo y cuántas con atraso. Regla pura.
 *
 * <p><b>La fecha de pago sale de los PAGOS (CRD.PGPR vigentes), no de la cuota:</b> {@code DTPRFCPG} está en nulo en miles de
 * cuotas PAGADAS (restos de la migración, ver {@code CierreCarteraDaoService}). La fecha de pago de una cuota es la del ÚLTIMO pago
 * vigente aplicado a ella. Una cuota pagada sin ningún pago registrado no se puede juzgar: se cuenta aparte
 * ({@code SIN_FECHA_DE_PAGO}) y no entra al porcentaje.</p>
 */
public final class ReglaComportamientoPago {

    public static final String A_TIEMPO = "A_TIEMPO";
    public static final String ATRASADA_PAGADA = "ATRASADA_PAGADA";
    public static final String VENCIDA_IMPAGA = "VENCIDA_IMPAGA";
    public static final String SIN_FECHA_DE_PAGO = "SIN_FECHA_DE_PAGO";

    private ReglaComportamientoPago() {
    }

    /**
     * Cómo quedó una cuota.
     *
     * @param pagada     la cuota está liquidada (PAGADA o CANCELADA_ANTICIPADA)
     * @param ultimoPago fecha del último pago vigente aplicado a la cuota, o {@code null}
     * @param diasGracia días después del vencimiento que aún cuentan «a tiempo» (Petro descuenta a fin de mes)
     * @return una de las constantes, o {@code null} si la cuota todavía no vence (no cuenta)
     */
    public static String clasifica(LocalDate vencimiento, boolean pagada, LocalDate ultimoPago, LocalDate hoy, int diasGracia) {
        if (vencimiento == null || hoy == null) {
            return null;
        }
        LocalDate limite = vencimiento.plusDays(Math.max(0, diasGracia));
        if (pagada) {
            if (ultimoPago == null) {
                return SIN_FECHA_DE_PAGO;
            }
            return ultimoPago.isAfter(limite) ? ATRASADA_PAGADA : A_TIEMPO;
        }
        return limite.isBefore(hoy) ? VENCIDA_IMPAGA : null;
    }

    /** Días de atraso de una cuota ya clasificada (0 si fue a tiempo o no se puede medir). */
    public static long diasDeAtraso(String clase, LocalDate vencimiento, LocalDate ultimoPago, LocalDate hoy) {
        if (ATRASADA_PAGADA.equals(clase) && ultimoPago != null) {
            return Math.max(0, ChronoUnit.DAYS.between(vencimiento, ultimoPago));
        }
        if (VENCIDA_IMPAGA.equals(clase)) {
            return Math.max(0, ChronoUnit.DAYS.between(vencimiento, hoy));
        }
        return 0L;
    }

    /** {@code true} si el vencimiento cae en la ventana de los últimos {@code meses} meses (hasta hoy, sin contar el futuro). */
    public static boolean enVentana(LocalDate vencimiento, LocalDate hoy, int meses) {
        if (vencimiento == null || hoy == null) {
            return false;
        }
        return !vencimiento.isAfter(hoy) && !vencimiento.isBefore(hoy.minusMonths(meses));
    }

    /** El porcentaje de cuotas a tiempo sobre las que se pudieron juzgar (a tiempo + atrasadas + impagas); {@code null} si ninguna. */
    public static Double porcentajeATiempo(long aTiempo, long atrasadas, long impagas) {
        long base = aTiempo + atrasadas + impagas;
        return base == 0 ? null : Math.round(aTiempo * 10000.0 / base) / 100.0;
    }
}
