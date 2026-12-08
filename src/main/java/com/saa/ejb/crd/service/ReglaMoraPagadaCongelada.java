package com.saa.ejb.crd.service;

import java.time.LocalDate;

/**
 * C19 (P3-e1, decision del usuario 2026-11-29): la mora PAGADA de una cuota con pago parcial se CONGELA a la fecha del pago, y desde ahi la mora corre solo sobre el SALDO PENDIENTE (capital
 * de la cuota menos el capital ya pagado). Y {@code calcularMora} a una fecha PASADA nunca toca una cuota con mora pagada. Detras de {@code saa.mora.respetarMoraPagada} (APAGADA por defecto):
 * apagada, el calculo es el de siempre (la mora nueva tras el ultimo cobro sobre el capital completo de la cuota y la fecha pasada tambien recalcula las cuotas con mora pagada).
 */
public final class ReglaMoraPagadaCongelada {

    public static final String PROPIEDAD = "saa.mora.respetarMoraPagada";

    private ReglaMoraPagadaCongelada() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    /** ¿Se omite la cuota al calcular a una fecha pasada? Con la propiedad encendida, una cuota con mora pagada no se toca si la fecha es anterior a hoy. */
    public static boolean omiteCuotaAFechaPasada(boolean propiedadEncendida, LocalDate fecha, LocalDate hoy, double moraPagada) {
        return propiedadEncendida && fecha != null && fecha.isBefore(hoy) && moraPagada > 0.0;
    }

    /** La mora de una cuota con mora pagada: lo pagado (congelado) mas la mora desde el ultimo cobro solo sobre el capital pendiente. */
    public static double moraTrasCobro(double moraPagada, double capitalPendiente, double tasaDiaria, long diasDesdeUltimoCobro) {
        double nueva = capitalPendiente > 0.0 && diasDesdeUltimoCobro > 0 ? capitalPendiente * tasaDiaria * diasDesdeUltimoCobro : 0.0;
        return Math.round((moraPagada + nueva) * 100.0) / 100.0;
    }
}
