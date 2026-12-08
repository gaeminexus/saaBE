package com.saa.ejb.crd.service;

/** L-8: pruebas sin framework del redondeo de la provision por operacion ({@link RedondeoProvision}). Correr: {@code sh tools/pruebas/correr-pruebas-l8.sh}. */
public class RedondeoProvisionPruebas {

    private static int fallos = 0;
    private static int pruebas = 0;

    private static void verifica(String nombre, boolean condicion) {
        pruebas++;
        if (!condicion) {
            fallos++;
            System.out.println("  FALLA: " + nombre);
        } else {
            System.out.println("  ok: " + nombre);
        }
    }

    public static void main(String[] args) {
        System.out.println("(a) redondeo a centavos, mitad hacia arriba");
        verifica("0,125 -> 0,13", RedondeoProvision.aCentavos(0.125) == 0.13);
        verifica("2,675 -> 2,68 (sobre la representacion decimal, no la binaria)", RedondeoProvision.aCentavos(2.675) == 2.68);
        verifica("1,004 -> 1,00", RedondeoProvision.aCentavos(1.004) == 1.00);
        verifica("0 -> 0", RedondeoProvision.aCentavos(0.0) == 0.0);

        System.out.println("(b) la suma de operaciones redondeadas no es el redondeo de la suma");
        double[] ops = { 0.125, 0.125, 0.125, 0.125 };
        double porOperacion = 0.0;
        double crudo = 0.0;
        for (double o : ops) {
            porOperacion += RedondeoProvision.aCentavos(o);
            crudo += o;
        }
        verifica("por operacion: 4 x 0,13 = 0,52", Math.round(porOperacion * 100.0) == 52L);
        verifica("redondeo del total: 0,50 (la diferencia que los RPV corregian a mano)", RedondeoProvision.aCentavos(crudo) == 0.50);

        System.out.println("(c) la propiedad manda: apagada deja el valor tal cual");
        String anterior = System.getProperty(RedondeoProvision.PROPIEDAD);
        System.clearProperty(RedondeoProvision.PROPIEDAD);
        verifica("apagada por defecto", !RedondeoProvision.porOperacionActivo());
        verifica("apagada: valor sin redondear", RedondeoProvision.valorParaElPaso8(0.125) == 0.125);
        System.setProperty(RedondeoProvision.PROPIEDAD, "true");
        verifica("encendida", RedondeoProvision.porOperacionActivo());
        verifica("encendida: valor a centavos", RedondeoProvision.valorParaElPaso8(0.125) == 0.13);
        if (anterior != null) {
            System.setProperty(RedondeoProvision.PROPIEDAD, anterior);
        } else {
            System.clearProperty(RedondeoProvision.PROPIEDAD);
        }

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
