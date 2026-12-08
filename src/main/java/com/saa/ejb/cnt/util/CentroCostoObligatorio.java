package com.saa.ejb.cnt.util;

/**
 * N-8 (b): el centro de costo obligatorio. UNA sola propiedad, {@code saa.cxp.centroCostoObligatorio} (apagada por defecto), gobierna las
 * compras, los gastos y el asiento manual. La consulta el endpoint {@code GET /rest/cncs/obligatorio} (para que el frontend sepa si exigir el
 * selector) y las validaciones del backend, que son la última palabra cuando está encendida.
 */
public final class CentroCostoObligatorio {

    /** Propiedad de sistema; apagada por defecto. */
    public static final String PROPIEDAD = "saa.cxp.centroCostoObligatorio";

    private CentroCostoObligatorio() {
    }

    /** {@code true} si {@link #PROPIEDAD} esta encendida. */
    public static boolean activo() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }
}
