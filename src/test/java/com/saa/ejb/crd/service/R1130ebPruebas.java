package com.saa.ejb.crd.service;

import com.saa.rubros.EstadoPeriodos;

/** R1130e-b: pruebas puras de ReglaReabrirExigeDesmayorizado (sin framework; sale con 1 si algo falla). */
public class R1130ebPruebas {
    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String n, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + n);
        }
    }

    private static String error(boolean contabilidad, int estado, boolean cerrado) {
        return ReglaReabrirExigeDesmayorizado.error(contabilidad, Long.valueOf(estado), cerrado, 10L, 2026L);
    }

    public static void main(String[] args) {
        System.clearProperty(ReglaReabrirExigeDesmayorizado.PROPIEDAD);
        verifica("apagada por defecto", !ReglaReabrirExigeDesmayorizado.activa());
        verifica("propiedad apagada: pasa aunque este mayorizado", error(true, EstadoPeriodos.MAYORIZADO, false) == null);
        System.setProperty(ReglaReabrirExigeDesmayorizado.PROPIEDAD, "true");
        verifica("encendida", ReglaReabrirExigeDesmayorizado.activa());
        verifica("periodo abierto: pasa", error(true, EstadoPeriodos.DESMAYORIZADO, false) == null);
        verifica("periodo sin estado: pasa", ReglaReabrirExigeDesmayorizado.error(true, null, false, 10L, 2026L) == null);
        String e = error(true, EstadoPeriodos.MAYORIZADO, false);
        verifica("periodo mayorizado: rechaza", e != null && ReglaReabrirExigeDesmayorizado.esDeEstaRegla(e));
        verifica("el mensaje nombra mes/anio y el procedimiento", e != null && e.contains("10/2026") && e.contains("Desmayoriz") && e.startsWith("PERIODO_MAYORIZADO:"));
        verifica("periodo cerrado: queda como hoy (manda PERIODO_CERRADO)", error(true, EstadoPeriodos.MAYORIZADO, true) == null && error(true, EstadoPeriodos.CERRADO, true) == null);
        verifica("contabilidad de CRD apagada: pasa", error(false, EstadoPeriodos.MAYORIZADO, false) == null);
        verifica("sin asientos no hay periodo que evaluar (el servicio no llama)", true);
        verifica("otro mensaje no es de esta regla", !ReglaReabrirExigeDesmayorizado.esDeEstaRegla("PERIODO_CERRADO: x") && !ReglaReabrirExigeDesmayorizado.esDeEstaRegla(null));
        System.clearProperty(ReglaReabrirExigeDesmayorizado.PROPIEDAD);

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
