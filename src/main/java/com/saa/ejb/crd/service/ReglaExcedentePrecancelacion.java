package com.saa.ejb.crd.service;

/**
 * D14 (P3-e1, decision del usuario 2026-11-29; D-157): excedente de una precancelacion. Hoy una precancelacion cuyo valor enviado no coincide con el de precancelacion se rechaza
 * ({@code MONTO_NO_COINCIDE}). Con {@code saa.precancelacion.excedentePorComponente} (APAGADA por defecto), si lo enviado supera lo que la precancelacion cobra a la fecha real, la precancelacion
 * se acepta, cubre PRIMERO todo lo exigible a esa fecha por componente (capital, interes, mora, seguros, otros: el motor de pagos lo aplica de una vez, de modo que ningun componente queda corto)
 * y el sobrante va COMPLETO a la cuenta por pagar al participe (linea {@code DEVOLUCION_DESCUENTO_PARTICIPE} de la plantilla 21, 2.3.01.15.04 por plantilla). Solo por la via de aportes
 * (sin cobro CBCR): un faltante nunca se acepta.
 */
public final class ReglaExcedentePrecancelacion {

    public static final String PROPIEDAD = "saa.precancelacion.excedentePorComponente";

    private ReglaExcedentePrecancelacion() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    /** El sobrante (> tolerancia) de lo enviado sobre lo que cobra la precancelacion, o 0 si no hay o la propiedad esta apagada. */
    public static double excedente(boolean propiedadEncendida, double valorEnviado, double valorTotal, double tolerancia) {
        if (!propiedadEncendida) {
            return 0.0;
        }
        double e = Math.round((valorEnviado - valorTotal) * 100.0) / 100.0;
        return e > tolerancia ? e : 0.0;
    }

    /** Error si hay excedente por una via que no lo soporta (cobro CBCR), o {@code null}. */
    public static String errorDeVia(double excedente, boolean conCobroCbcr) {
        if (excedente > 0.0 && conCobroCbcr) {
            return "El excedente de una precancelación pagada con cobro (CBCR) no está soportado: registre el cobro por el valor exacto de la precancelación.";
        }
        return null;
    }
}
