package com.saa.ejb.cnt.util;

import com.saa.basico.util.IncomeException;

/**
 * N-8 (b): el centro de costo falta (con {@code saa.cxp.centroCostoObligatorio} encendida) o no sirve. El mensaje empieza con el código:
 * {@code CENTRO_COSTO_OBLIGATORIO: <documento>: N linea(s) sin centro de costo} o {@code CENTRO_COSTO_INVALIDO: <id>}. Los REST la responden
 * con 400 y el texto tal cual. Es una {@link IncomeException}: pasa los límites de EJB sin envolverse y revierte la transacción ("no se graba nada").
 */
public class CentroCostoException extends IncomeException {

    private static final long serialVersionUID = 1L;

    public static final String OBLIGATORIO = "CENTRO_COSTO_OBLIGATORIO";
    public static final String INVALIDO = "CENTRO_COSTO_INVALIDO";
    /** El sustento tributario escogido no sirve para el centro de costo o falta escogerlo: saa.cxp.sustentoPorCentroCosto. */
    public static final String SUSTENTO = "CENTRO_COSTO_SUSTENTO";

    public CentroCostoException(String mensaje) {
        super(mensaje);
    }

    /** {@code CENTRO_COSTO_OBLIGATORIO: <documento>: N linea(s) sin centro de costo}. */
    public static String mensajeObligatorio(String documento, int lineas) {
        return OBLIGATORIO + ": " + (documento == null ? "?" : documento) + ": " + lineas + " linea(s) sin centro de costo";
    }

    /** {@code CENTRO_COSTO_INVALIDO: <id>}. */
    public static String mensajeInvalido(Long id) {
        return INVALIDO + ": " + id;
    }

    /**
     * {@code true} si {@code e} o alguna de sus causas es una de estas excepciones, o su mensaje empieza con uno de los dos códigos (hay
     * capas que envuelven la excepción en una {@code Exception} con el mismo mensaje y se pierde el tipo).
     */
    public static boolean esDe(Throwable e) {
        Throwable t = e;
        int vueltas = 0;
        while (t != null && vueltas++ < 10) {
            if (t instanceof CentroCostoException) {
                return true;
            }
            String m = t.getMessage();
            if (m != null && (m.startsWith(OBLIGATORIO) || m.startsWith(INVALIDO) || m.startsWith(SUSTENTO))) {
                return true;
            }
            t = t.getCause();
        }
        return false;
    }
}
