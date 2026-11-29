package com.saa.ejb.crd.service;

/** N-5: pruebas sin framework de la regla de normalizacion de DTPRSLOT ({@link ReglaNormalizacionSaldoOtros}). Correr: {@code sh tools/pruebas/correr-pruebas-n5.sh}. */
public class ReglaNormalizacionSaldoOtrosPruebas {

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
        System.out.println("(a) julio, prestamo 4185 cuota 48: DTPRSLOT 5.320,00 sin ningun pago que lo respalde");
        verifica("hay algo que normalizar", ReglaNormalizacionSaldoOtros.aNormalizar(5320.00, 0.0));
        verifica("el valor nuevo es 0", ReglaNormalizacionSaldoOtros.valorNuevo(5320.00, 0.0) == 0.0);
        verifica("el residuo que lista es 5.320,00", SaldoOtrosRespaldo.residuo(5320.00, 0.0) == 5320.00);
        verifica("texto del listado", "prestamo 4185 (op. 70607) cuota 48: 5320.00 -> 0.00".equals(ReglaNormalizacionSaldoOtros.texto(4185L, 70607L, 48L, 5320.00, 0.0)));

        System.out.println("(b) idempotencia: ya normalizado no se vuelve a tocar");
        verifica("DTPRSLOT = lo respaldado: nada que normalizar", !ReglaNormalizacionSaldoOtros.aNormalizar(0.0, 0.0) && !ReglaNormalizacionSaldoOtros.aNormalizar(30749.23, 30749.23));
        verifica("el valor nuevo de una cuota ya normalizada es el mismo", ReglaNormalizacionSaldoOtros.valorNuevo(30749.23, 30749.23) == 30749.23);

        System.out.println("(c) parcial: se deja lo respaldado (cuota 52 del 4818: 61.498,46 con 30.749,23 respaldado)");
        verifica("valor nuevo 30.749,23", ReglaNormalizacionSaldoOtros.valorNuevo(61498.46, 30749.23) == 30749.23);

        System.out.println("(d) solo se baja: con DTPRSLOT menor que lo respaldado no se toca (pagos DEP de la migracion)");
        verifica("no se normaliza ni se sube", !ReglaNormalizacionSaldoOtros.aNormalizar(10.0, 50.0) && ReglaNormalizacionSaldoOtros.valorNuevo(10.0, 50.0) == 10.0);
        verifica("un centavo o menos de diferencia es tolerancia", !ReglaNormalizacionSaldoOtros.aNormalizar(100.01, 100.00) && ReglaNormalizacionSaldoOtros.aNormalizar(100.02, 100.00));

        System.out.println("(e) reverso: solo si nadie toco la cuota despues de la normalizacion");
        verifica("DTPRSLOT sigue en lo respaldado: se puede revertir", ReglaNormalizacionSaldoOtros.puedeRevertir(0.0, 0.0));
        verifica("alguien lo cambio despues: no se revierte", !ReglaNormalizacionSaldoOtros.puedeRevertir(120.0, 0.0));
        verifica("el motivo de HDTP es el del script C35-02 y cabe en HDTPMTVO (30)", "SLOT_SIN_RESPALDO_C35".equals(ReglaNormalizacionSaldoOtros.MOTIVO_HDTP) && ReglaNormalizacionSaldoOtros.MOTIVO_HDTP.length() <= 30);

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
