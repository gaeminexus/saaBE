package com.saa.ejb.crd.service;

import java.time.LocalDate;

/** Pruebas de MemoCobroTardio: mismo resultado que consultar siempre, pero una sola carga por clave dentro de una carga. Sin framework: sale con 1 si algo falla. */
public class MemoCobroTardioPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;
    private static int cargas;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    public static void main(String[] args) throws Throwable {
        LocalDate dic = LocalDate.of(2026, 12, 1);
        LocalDate ene = LocalDate.of(2027, 1, 1);

        // Fuera de una carga: no memoriza, consulta cada vez (comportamiento de siempre)
        MemoCobroTardio.cerrar();
        cargas = 0;
        for (int i = 0; i < 3; i++) {
            MemoCobroTardio.corrida(1L, dic, () -> { cargas++; return "C1"; });
        }
        verifica("sin memoria abierta consulta cada vez", cargas == 3 && !MemoCobroTardio.abierta());

        // Dentro de una carga: una vez por (empresa, mes)
        MemoCobroTardio.abrir();
        cargas = 0;
        String a = null;
        for (int i = 0; i < 100; i++) {
            a = MemoCobroTardio.corrida(1L, dic, () -> { cargas++; return "C1"; });
        }
        verifica("100 cuotas del mismo mes: una sola consulta y el mismo valor", cargas == 1 && "C1".equals(a));
        MemoCobroTardio.corrida(1L, ene, () -> { cargas++; return "C2"; });
        MemoCobroTardio.corrida(2L, dic, () -> { cargas++; return "C3"; });
        verifica("otro mes u otra empresa es otra clave", cargas == 3);
        verifica("cada clave devuelve su valor", "C2".equals(MemoCobroTardio.corrida(1L, ene, () -> { cargas++; return "X"; }))
            && "C3".equals(MemoCobroTardio.corrida(2L, dic, () -> { cargas++; return "X"; })) && cargas == 3);

        // Sin corrida (nulo) tambien se memoriza
        cargas = 0;
        Object sin1 = MemoCobroTardio.corrida(9L, dic, () -> { cargas++; return null; });
        Object sin2 = MemoCobroTardio.corrida(9L, dic, () -> { cargas++; return "no deberia"; });
        verifica("un mes sin corrida (nulo) se memoriza y sigue siendo nulo", sin1 == null && sin2 == null && cargas == 1);

        // existeAlgunoByCorrida
        cargas = 0;
        boolean e1 = MemoCobroTardio.corridaConMovimientos(5L, () -> { cargas++; return Boolean.TRUE; });
        boolean e2 = MemoCobroTardio.corridaConMovimientos(5L, () -> { cargas++; return Boolean.FALSE; });
        boolean e3 = MemoCobroTardio.corridaConMovimientos(6L, () -> { cargas++; return Boolean.FALSE; });
        boolean e4 = MemoCobroTardio.corridaConMovimientos(6L, () -> { cargas++; return Boolean.TRUE; });
        verifica("existeAlguno: una consulta por corrida y mismo valor", cargas == 2 && e1 && e2 && !e3 && !e4);

        // Un error del cargador sube y NO se memoriza
        cargas = 0;
        try {
            MemoCobroTardio.corrida(7L, dic, () -> { cargas++; throw new IllegalStateException("falla de consulta"); });
            verifica("el error del cargador sube", false);
        } catch (IllegalStateException e) {
            verifica("el error del cargador sube", true);
        }
        String reintento = MemoCobroTardio.corrida(7L, dic, () -> { cargas++; return "C7"; });
        verifica("tras un error no queda memorizado: se reintenta", cargas == 2 && "C7".equals(reintento));

        // Cerrar limpia: la siguiente carga no ve lo de la anterior
        MemoCobroTardio.cerrar();
        MemoCobroTardio.abrir();
        cargas = 0;
        MemoCobroTardio.corrida(1L, dic, () -> { cargas++; return "C1-nueva"; });
        verifica("una carga nueva empieza vacia", cargas == 1 && MemoCobroTardio.abierta());
        MemoCobroTardio.cerrar();
        verifica("cerrar deja el hilo sin memoria", !MemoCobroTardio.abierta());

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
