package com.saa.ejb.rhh.util;

import com.saa.ejb.rpr.util.TextoBytes;

/**
 * R1130e: tope de las observaciones de nomina EN BYTES (UTF-8), no en caracteres. Oracle mide VARCHAR2(500) en bytes: un motivo largo con
 * tildes pesa mas que sus caracteres y reventaba con ORA-12899. Un solo lugar para todas las vias que escriben NMNAOBSR / PRDNOBSR.
 */
public final class ObservacionNomina {
    /** RHH.NMNA.NMNAOBSR y RHH.PRDN.PRDNOBSR: VARCHAR2(500). */
    public static final int MAXIMO_BYTES = 500;

    private ObservacionNomina() {
    }

    /** El texto cabe en 500 bytes (cortado sin partir un caracter y terminado en «...» si hubo que cortar). Nulo se devuelve nulo. */
    public static String ajustar(String texto) {
        return TextoBytes.truncarBytes(texto, MAXIMO_BYTES);
    }
}
