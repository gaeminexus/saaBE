package com.saa.ejb.crd.service;

import com.saa.rubros.EstadoPeriodos;

/**
 * R1130e-b: reabrir (reversar) la cartera de un mes exige que el periodo contable de cada asiento de cierre que se va a anular NO este
 * MAYORIZADO. Con el periodo mayorizado, {@code anulaAsiento} no anula: reversa en el primer periodo abierto (dia 1 del mes siguiente) y al
 * corte quedan contados dos veces la mora y los intereses anticipados del ultimo dia. Propiedad {@code saa.cartera.reabrirExigeDesmayorizado},
 * apagada por defecto: apagada, todo sigue como hoy.
 */
public final class ReglaReabrirExigeDesmayorizado {
    public static final String PROPIEDAD = "saa.cartera.reabrirExigeDesmayorizado";
    public static final String CODIGO = "PERIODO_MAYORIZADO";

    private ReglaReabrirExigeDesmayorizado() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    /**
     * Rechaza (mensaje) o deja pasar ({@code null}) por un periodo de un asiento. Un periodo con cierre contable no se evalua aqui: manda el
     * {@code PERIODO_CERRADO} que ya existe.
     */
    public static String error(boolean contabilidadActiva, Long estadoPeriodo, boolean cerradoContable, Long mes, Long anio) {
        if (!activa() || !contabilidadActiva || cerradoContable || estadoPeriodo == null
                || estadoPeriodo.longValue() != EstadoPeriodos.MAYORIZADO) {
            return null;
        }
        return CODIGO + ": el período contable " + mes + "/" + anio + " está mayorizado. Desmayorízalo (Contabilidad → Períodos → "
            + "Desmayorizar) antes de reabrir la cartera; si no, los asientos del corte se reversan al día 1 y quedan contados dos veces.";
    }

    /** ¿El mensaje es de esta regla? (el REST lo responde 409). */
    public static boolean esDeEstaRegla(String mensaje) {
        return mensaje != null && mensaje.startsWith(CODIGO + ":");
    }
}
