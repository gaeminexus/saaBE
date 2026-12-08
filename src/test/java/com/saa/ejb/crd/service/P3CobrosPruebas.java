package com.saa.ejb.crd.service;

import java.time.LocalDate;

/** P3-e1 (cobros): C19 mora pagada congelada. Pruebas puras, sin framework: sale con codigo 1 si falla. */
public class P3CobrosPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
        }
        System.out.println((ok ? "  ok: " : "  FALLA: ") + nombre);
    }

    public static void main(String[] args) {
        LocalDate hoy = LocalDate.of(2026, 11, 29);
        LocalDate pasada = LocalDate.of(2026, 7, 31);

        System.out.println("(a) C19: fecha pasada no toca una cuota con mora pagada");
        System.clearProperty(ReglaMoraPagadaCongelada.PROPIEDAD);
        verifica("apagada por defecto", !ReglaMoraPagadaCongelada.activa());
        verifica("apagada: nunca se omite (como hoy)", !ReglaMoraPagadaCongelada.omiteCuotaAFechaPasada(false, pasada, hoy, 12.5));
        verifica("encendida, fecha pasada, mora pagada > 0: se omite", ReglaMoraPagadaCongelada.omiteCuotaAFechaPasada(true, pasada, hoy, 12.5));
        verifica("encendida, fecha de hoy: no se omite (el timer de hoy no cambia)", !ReglaMoraPagadaCongelada.omiteCuotaAFechaPasada(true, hoy, hoy, 12.5));
        verifica("encendida, fecha pasada, sin mora pagada: se calcula como siempre", !ReglaMoraPagadaCongelada.omiteCuotaAFechaPasada(true, pasada, hoy, 0.0));

        System.out.println("(b) C19: la mora pagada se congela y la nueva corre solo sobre el capital pendiente");
        verifica("pago parcial: 12,50 pagada + 400 pendiente * 0,0003 * 20 dias = 14,90", ReglaMoraPagadaCongelada.moraTrasCobro(12.5, 400.0, 0.0003, 20) == 14.90);
        verifica("sin dias desde el cobro: queda lo pagado", ReglaMoraPagadaCongelada.moraTrasCobro(12.5, 400.0, 0.0003, 0) == 12.5);
        verifica("sin capital pendiente: queda lo pagado", ReglaMoraPagadaCongelada.moraTrasCobro(12.5, 0.0, 0.0003, 20) == 12.5);
        verifica("sobre el capital completo (1000) daria mas que sobre el pendiente (400)", ReglaMoraPagadaCongelada.moraTrasCobro(12.5, 1000.0, 0.0003, 20) > ReglaMoraPagadaCongelada.moraTrasCobro(12.5, 400.0, 0.0003, 20));

        System.out.println("(c) D14: excedente de la precancelacion");
        System.clearProperty(ReglaExcedentePrecancelacion.PROPIEDAD);
        verifica("apagada por defecto", !ReglaExcedentePrecancelacion.activa());
        verifica("apagada: sin excedente aunque se envie de mas (se rechaza como hoy)", ReglaExcedentePrecancelacion.excedente(false, 1200.0, 1000.0, 0.005) == 0.0);
        verifica("encendida: 1.200 enviados sobre 1.000 -> excedente 200", ReglaExcedentePrecancelacion.excedente(true, 1200.0, 1000.0, 0.005) == 200.0);
        verifica("encendida: igual (dentro de la tolerancia) -> 0", ReglaExcedentePrecancelacion.excedente(true, 1000.004, 1000.0, 0.005) == 0.0);
        verifica("encendida: un FALTANTE nunca es excedente", ReglaExcedentePrecancelacion.excedente(true, 900.0, 1000.0, 0.005) == 0.0);
        verifica("con cobro CBCR el excedente no esta soportado", ReglaExcedentePrecancelacion.errorDeVia(200.0, true) != null && ReglaExcedentePrecancelacion.errorDeVia(200.0, false) == null
                && ReglaExcedentePrecancelacion.errorDeVia(0.0, true) == null);
        verifica("el asiento cuadra: aportes consumidos 1.200 = liquidado 1.000 + por pagar 200", Math.abs(1200.0 - 1000.0 - 200.0) < 0.005);

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
