package com.saa.ejb.cxp.service;

import java.util.Set;

/**
 * Decisiones puras del sustento tributario (ATS, Tabla 5) y de la cuenta del IVA por CENTRO DE COSTO en compras.
 *
 * <p>Dos propiedades de sistema, apagadas por defecto (apagadas, todo se comporta como antes del cambio):</p>
 * <ul>
 *   <li>{@code saa.cxp.sustentoPorCentroCosto}: el centro de costo viaja en la cabecera del documento y, si tiene codigos de sustento
 *       configurados (CNT.CCSS), el sustento debe ser uno de ellos.</li>
 *   <li>{@code saa.cxp.ivaPorCentroCosto}: si el centro tiene cuenta del IVA para la tarifa (CNT.CCIV), el IVA va a esa cuenta; si no,
 *       a la de PGS.TSRI tabla 17 como siempre.</li>
 * </ul>
 */
public final class SustentoCentroCosto {

    public static final String PROPIEDAD_SUSTENTO = "saa.cxp.sustentoPorCentroCosto";
    public static final String PROPIEDAD_IVA = "saa.cxp.ivaPorCentroCosto";

    private SustentoCentroCosto() {
    }

    public static boolean sustentoActivo() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD_SUSTENTO, "false").trim());
    }

    public static boolean ivaActivo() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD_IVA, "false").trim());
    }

    /** El centro del documento: el de su cabecera si ya lo tiene; si no, el del contexto del registro (el que escogio el usuario). */
    public static Long centroEfectivo(Long centroCabecera, Long centroContexto) {
        return centroCabecera != null ? centroCabecera : centroContexto;
    }

    /** Resultado de decidir el sustento: {@code sustento} a guardar (puede ser null = queda pendiente) o {@code error} que rechaza. */
    public static final class Decision {
        public final String sustento;
        public final String error;
        public final boolean pendiente;

        Decision(String sustento, String error, boolean pendiente) {
            this.sustento = sustento;
            this.error = error;
            this.pendiente = pendiente;
        }
    }

    /**
     * El sustento de un documento.
     *
     * @param permitidos codigos del centro (vacio o null = el centro no restringe: comportamiento de siempre)
     * @param escogido   el que escogio el usuario (null = no escogio)
     * @param automatico el que da la regla automatica (null = no la hay)
     */
    public static Decision decidir(Set<String> permitidos, String escogido, String automatico) {
        String esc = escogido != null && !escogido.trim().isEmpty() ? escogido.trim() : null;
        boolean restringe = permitidos != null && !permitidos.isEmpty();
        if (!restringe) {
            return esc != null ? new Decision(esc, null, false)
                    : new Decision(automatico, null, automatico == null);
        }
        if (esc != null) {
            return permitidos.contains(esc) ? new Decision(esc, null, false)
                    : new Decision(null, "El sustento " + esc + " no esta entre los permitidos del centro de costo " + permitidos + ".", true);
        }
        if (automatico != null && permitidos.contains(automatico)) {
            return new Decision(automatico, null, false);
        }
        return new Decision(null, null, true);
    }

    /** Validacion previa al registro (la hace el REST antes de crear nada): con codigos configurados, el usuario tiene que escoger uno de la lista. */
    public static String errorDeEleccion(Long idCentro, Set<String> permitidos, String escogido) {
        if (idCentro == null || permitidos == null || permitidos.isEmpty()) {
            return null;
        }
        if (escogido == null || escogido.trim().isEmpty()) {
            return "El centro de costo exige escoger el sustento tributario entre " + permitidos + ".";
        }
        return permitidos.contains(escogido.trim()) ? null
                : "El sustento " + escogido.trim() + " no esta entre los permitidos del centro de costo " + permitidos + ".";
    }

    /** El sustento sugerido para el centro: el automatico si esta dentro de la lista; si la lista esta vacia, el automatico tal cual. */
    public static String sugerido(Set<String> permitidos, String automatico) {
        if (permitidos == null || permitidos.isEmpty()) {
            return automatico;
        }
        return automatico != null && permitidos.contains(automatico) ? automatico : null;
    }

    /** La cuenta del IVA: la del centro si hay (y la propiedad esta encendida); si no, {@code null} y se usa la de TSRI tabla 17. */
    public static boolean usaCuentaDelCentro(Long idCentro) {
        return ivaActivo() && idCentro != null;
    }
}
