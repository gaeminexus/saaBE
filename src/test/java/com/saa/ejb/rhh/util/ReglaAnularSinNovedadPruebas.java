package com.saa.ejb.rhh.util;

/** Pruebas puras de anular la aprobación de vacaciones sin novedad. Sin framework: sale con 1 si algo falla. */
public class ReglaAnularSinNovedadPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    public static void main(String[] args) {
        verifica("periodo null: se puede", ReglaAnularSinNovedad.sePuedeAnular(null));
        for (long estado = 1; estado <= 5; estado++) {
            verifica("estado " + estado + " (antes de PAGADO): se puede", ReglaAnularSinNovedad.sePuedeAnular(Long.valueOf(estado)));
        }
        verifica("estado 6 PAGADO: no se puede", !ReglaAnularSinNovedad.sePuedeAnular(Long.valueOf(6)));
        verifica("estado 7 CERRADO: no se puede", !ReglaAnularSinNovedad.sePuedeAnular(Long.valueOf(7)));
        verifica("estado superior: no se puede", !ReglaAnularSinNovedad.sePuedeAnular(Long.valueOf(9)));
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        System.exit(fallos == 0 ? 0 : 1);
    }
}
