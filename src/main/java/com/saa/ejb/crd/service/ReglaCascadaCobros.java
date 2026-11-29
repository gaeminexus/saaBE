package com.saa.ejb.crd.service;

import java.util.Locale;

/**
 * D11 y D16, FASE 1 (P3-e1, decision del usuario 2026-11-29): reverso en cascada de cobros (D11) y abono con pagos posteriores (D16). La fase 1 NO re-aplica nada: solo dice, en una vista previa de
 * solo lectura y en los rechazos, que eventos posteriores serian re-aplicables y CUAL lo impide. Un evento es re-aplicable solo si es un pago DIRECTO (ventanilla {@code PAGO_MANUAL},
 * {@code PAGO_APORTES} del pago con aportes y los de Petro, que pasan por el mismo motor), no viene de un cobro CBCR y su mes esta abierto para cartera y para contabilidad. Un acuerdo de
 * condonacion, un abono, una precancelacion, una reestructuracion o novacion, un cobro CBCR o un mes cerrado lo impiden, y el mensaje lo nombra. La re-aplicacion (fase 2) va en el EAR siguiente,
 * despues de que el cuadre la pruebe.
 */
public final class ReglaCascadaCobros {

    /** Propiedad (apagada): el rechazo ERR_EVENTO_POSTERIOR_VIGENTE nombra al evento que impide y por que (con ella apagada el texto es el de siempre). */
    public static final String PROPIEDAD_MENSAJE = "saa.cobros.mensajeImpedimentoCascada";

    private ReglaCascadaCobros() {
    }

    public static boolean mensajeDetalladoActivo() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD_MENSAJE, "false").trim());
    }

    /** ¿El tipo de evento es un pago directo (re-aplicable en la fase 2)? */
    public static boolean esPagoDirecto(String tipoOperacion) {
        return "PAGO_MANUAL".equals(tipoOperacion) || "PAGO_APORTES".equals(tipoOperacion);
    }

    /** Nombre legible del tipo para el mensaje. */
    public static String nombreDelTipo(String tipoOperacion) {
        String t = tipoOperacion == null ? "" : tipoOperacion.toUpperCase(Locale.ROOT);
        switch (t) {
        case "ACUERDO_CONDONACION": return "un acuerdo de condonación";
        case "ABONO_CAPITAL": return "un abono a capital";
        case "PRECANCELACION": return "una precancelación";
        case "REESTRUCTURACION": return "una reestructuración";
        case "NOVACION": return "una novación";
        case "PAGO_MANUAL": return "un pago de ventanilla";
        case "PAGO_APORTES": return "un pago con aportes";
        default: return t.isEmpty() ? "una operación sin tipo" : "una operación de tipo " + t;
        }
    }

    /** El motivo por el que el evento IMPIDE la re-aplicacion, o {@code null} si es re-aplicable. El mensaje nombra al evento. */
    public static String motivoQueImpide(Long idEvento, String tipoOperacion, boolean conCbcr, boolean carteraAbierta, boolean contableAbierta, String mes) {
        String quien = "El evento " + idEvento + " (" + nombreDelTipo(tipoOperacion) + ")";
        if (!esPagoDirecto(tipoOperacion)) {
            return quien + " no es un pago directo: solo se re-aplican pagos de ventanilla, con aportes o de Petro; " + nombreDelTipo(tipoOperacion) + " lo impide.";
        }
        if (conCbcr) {
            return quien + " viene de un cobro CBCR (depósito y asientos propios): los cobros CBCR no se re-aplican en cascada; se rechaza.";
        }
        if (!carteraAbierta) {
            return quien + " es de " + mes + ", mes cerrado para cartera: reabra la cartera de ese mes o no se puede re-aplicar.";
        }
        if (!contableAbierta) {
            return quien + " es de " + mes + ", mes cerrado para contabilidad: reabra el período contable de ese mes o no se puede re-aplicar.";
        }
        return null;
    }
}
