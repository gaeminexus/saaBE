package com.saa.ejb.cnt.service;

/**
 * A21 (P3-e1): reapertura con mayorizacion COLGANTE (PRDOMYRZ apunta a una mayorizacion que ya no existe). Con {@code saa.periodos.toleraMayorizacionColgante} (APAGADA por defecto) la
 * reapertura limpia esa referencia (queda constancia en la bitacora) y deja el periodo DESMAYORIZADO si estaba MAYORIZADO; apagada, la reapertura es la de siempre. La
 * desmayorizacion ya tolera la referencia colgante desde DS-21 y no depende de esta propiedad.
 */
public final class ReglaMayorizacionColgante {

    public static final String PROPIEDAD = "saa.periodos.toleraMayorizacionColgante";

    private ReglaMayorizacionColgante() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    /** Colgante: hay referencia (PRDOMYRZ no nulo) pero la mayorizacion ya no existe. */
    public static boolean esColgante(Long idMayorizacion, boolean laMayorizacionExiste) {
        return idMayorizacion != null && !laMayorizacionExiste;
    }

    /** Nota para la bitacora de la reapertura. */
    public static String nota(Long idMayorizacion) {
        return " [referencia PRDOMYRZ colgante limpiada: " + idMayorizacion + "]";
    }
}
