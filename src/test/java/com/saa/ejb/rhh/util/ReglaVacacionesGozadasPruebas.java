package com.saa.ejb.rhh.util;

/** Pruebas puras del valor de las vacaciones gozadas. Sin framework: sale con 1 si algo falla. */
public class ReglaVacacionesGozadasPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static void casi(String nombre, double esperado, Double real) {
        verifica(nombre + " (esperado=" + esperado + ", real=" + real + ")", real != null && Math.abs(esperado - real.doubleValue()) < 0.0001);
    }

    private static Double d(double v) {
        return Double.valueOf(v);
    }

    private static boolean lanza(Double salario, Double diasMes) {
        try {
            ReglaVacacionesGozadas.valorNovedad(true, salario, diasMes, d(4), d(10));
            return false;
        } catch (IllegalArgumentException e) {
            return e.getMessage() != null && e.getMessage().contains(ReglaVacacionesGozadas.PROPIEDAD);
        }
    }

    public static void main(String[] args) {
        Double v700 = ReglaVacacionesGozadas.valorNovedad(true, d(700), d(30), d(4), d(99));
        casi("700, 4 días", 93.33, v700);
        casi("700: sueldo de 26 días + vacaciones = 700", 700.00, Double.valueOf(606.67 + v700.doubleValue()));
        Double v2200 = ReglaVacacionesGozadas.valorNovedad(true, d(2200), d(30), d(4), d(99));
        casi("2.200, 4 días", 293.33, v2200);
        casi("2.200: 1.906,67 + vacaciones = 2.200", 2200.00, Double.valueOf(1906.67 + v2200.doubleValue()));
        casi("2.000, 4 días", 266.67, ReglaVacacionesGozadas.valorNovedad(true, d(2000), d(30), d(4), d(99)));
        casi("482, 1 día", 16.07, ReglaVacacionesGozadas.valorNovedad(true, d(482), d(30), d(1), d(99)));

        casi("apagada: días × valor 1/24", 4 * 65.4321 > 0 ? 261.73 : 0, ReglaVacacionesGozadas.valorNovedad(false, d(700), d(30), d(4), d(65.4321)));
        casi("apagada ignora salario null", 40.00, ReglaVacacionesGozadas.valorNovedad(false, null, null, d(4), d(10)));
        casi("apagada con valor del día null", 0, ReglaVacacionesGozadas.valorNovedad(false, d(700), d(30), d(4), null));

        verifica("encendida con salario null lanza", lanza(null, d(30)));
        verifica("encendida con diasMes null lanza", lanza(d(700), null));
        verifica("encendida con diasMes 0 lanza", lanza(d(700), d(0)));

        // La propiedad se lee del sistema y es apagada por defecto.
        String previo = System.getProperty(ReglaVacacionesGozadas.PROPIEDAD);
        System.clearProperty(ReglaVacacionesGozadas.PROPIEDAD);
        verifica("apagada por defecto", !ReglaVacacionesGozadas.estaEncendida());
        System.setProperty(ReglaVacacionesGozadas.PROPIEDAD, " true ");
        verifica("encendida con true (con espacios)", ReglaVacacionesGozadas.estaEncendida());
        System.setProperty(ReglaVacacionesGozadas.PROPIEDAD, "false");
        verifica("apagada con false", !ReglaVacacionesGozadas.estaEncendida());
        if (previo != null) {
            System.setProperty(ReglaVacacionesGozadas.PROPIEDAD, previo);
        } else {
            System.clearProperty(ReglaVacacionesGozadas.PROPIEDAD);
        }

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        System.exit(fallos == 0 ? 0 : 1);
    }
}
