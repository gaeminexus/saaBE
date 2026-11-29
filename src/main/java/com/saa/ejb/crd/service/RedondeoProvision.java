package com.saa.ejb.crd.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * L-8: redondeo de la provision de cartera POR OPERACION. Con {@link #PROPIEDAD} encendida (apagada por defecto), el paso ⑧ del cierre de cartera suma, por cuenta de
 * provision, la provision de cada operacion redondeada a 2 decimales (la cifra con la que la G48 guarda CG48PRRO / CG48PRCN: la columna es de 2 decimales) en vez de
 * redondear el total. Asi 1.3.99.xx = G48 al centavo y un re-cierre no abre diferencia. Contrato: docs/logica-negocio/crd/L8-PROVISION-Y-1402-AL-CENTAVO.md.
 */
public final class RedondeoProvision {

    /** Propiedad del servidor: {@code true} suma la provision redondeada por operacion en el ⑧. Cambia el asiento del ⑧: apagada por defecto. */
    public static final String PROPIEDAD = "saa.cartera.provisionRedondeadaPorOperacion";

    private RedondeoProvision() {
    }

    public static boolean porOperacionActivo() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    /** A centavos, mitad hacia arriba sobre la representacion decimal del double (la misma que CarteraAlCorteServiceImpl.redondear). */
    public static double aCentavos(double valor) {
        return BigDecimal.valueOf(valor).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    /** Valor de una operacion para el ⑧: redondeado a centavos con la propiedad encendida; tal cual sin ella (comportamiento de siempre). */
    public static double valorParaElPaso8(double provisionRequerida) {
        return porOperacionActivo() ? aCentavos(provisionRequerida) : provisionRequerida;
    }
}
