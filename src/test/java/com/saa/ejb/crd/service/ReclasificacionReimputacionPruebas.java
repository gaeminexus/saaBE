package com.saa.ejb.crd.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.saa.ejb.crd.service.ReclasificacionReimputacion.Asiento;
import com.saa.ejb.crd.service.ReclasificacionReimputacion.Linea;

/** N-3: pruebas sin framework del armado por componente de la reclasificación de una re-imputación ({@link ReclasificacionReimputacion}). Correr: {@code sh tools/pruebas/correr-pruebas-n3.sh}. */
public class ReclasificacionReimputacionPruebas {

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

    private static Linea h(String cuenta, double v) {
        return new Linea(cuenta, 0, Math.round(v * 100));
    }

    private static Linea de(Asiento a, String cuenta) {
        for (Linea l : a.lineas) {
            if (l.cuenta.equals(cuenta)) {
                return l;
            }
        }
        return null;
    }

    private static List<Linea> lista(Linea... ls) {
        List<Linea> r = new ArrayList<Linea>();
        for (Linea l : ls) {
            r.add(l);
        }
        return r;
    }

    public static void main(String[] args) {
        System.out.println("(a) julio: capital +62,22, interés −58,21, mora −4,01 → D 1.4.02.15 58,21 · D 5.1.02.15 4,01 · H 1.3.09.25 62,22");
        // pago original (importes ilustrativos) y su copia en otra cuota: capital +62,22, interés −58,21, mora −4,01 (la mora estaba toda a ingreso)
        List<Linea> anulado = lista(h("1.3.09.25", 100.00), h("1.4.02.15", 70.00), h("5.1.02.15", 10.00));
        List<Linea> nuevo = lista(h("1.3.09.25", 162.22), h("1.4.02.15", 11.79), h("5.1.02.15", 5.99));
        Asiento a = ReclasificacionReimputacion.asiento(ReclasificacionReimputacion.neto(nuevo, anulado));
        verifica("tres líneas", a.lineas.size() == 3);
        verifica("H 1.3.09.25 62,22", de(a, "1.3.09.25").haber == 6222L && de(a, "1.3.09.25").debe == 0L);
        verifica("D 1.4.02.15 58,21", de(a, "1.4.02.15").debe == 5821L && de(a, "1.4.02.15").haber == 0L);
        verifica("D 5.1.02.15 4,01", de(a, "5.1.02.15").debe == 401L && de(a, "5.1.02.15").haber == 0L);
        verifica("cuadra: 62,22 al Debe y al Haber", a.cuadra() && a.totalDebe == 6222L && a.totalHaber == 6222L);

        System.out.println("(b) mayo: el mismo patrón, solo capital contra interés (237,07 · 1,55 · 0,40)");
        double[] mayo = { 237.07, 1.55, 0.40 };
        for (double m : mayo) {
            Asiento am = ReclasificacionReimputacion.asiento(ReclasificacionReimputacion.neto(
                lista(h("1.3.09.25", 500.00 + m), h("1.4.02.15", 80.00 - m)), lista(h("1.3.09.25", 500.00), h("1.4.02.15", 80.00))));
            verifica("H 1.3.09.25 " + m + " contra D 1.4.02.15 " + m + " y cuadra",
                de(am, "1.3.09.25").haber == Math.round(m * 100) && de(am, "1.4.02.15").debe == Math.round(m * 100) && am.cuadra() && am.lineas.size() == 2);
        }

        System.out.println("(c) sin cambio de cuentas: no hay asiento");
        Asiento v = ReclasificacionReimputacion.asiento(ReclasificacionReimputacion.neto(
            lista(h("1.3.09.25", 50.00), h("1.4.02.15", 10.00)), lista(h("1.3.09.25", 30.00), h("1.3.09.25", 20.00), h("1.4.02.15", 10.00))));
        verifica("el capital repartido en dos líneas de la misma cuenta suma igual: vacío", v.vacio());

        System.out.println("(d) capital que cambia de banda entre dos cuentas");
        Asiento b = ReclasificacionReimputacion.asiento(ReclasificacionReimputacion.neto(
            lista(h("1.3.09.10", 40.00), h("1.3.09.25", 60.00)), lista(h("1.3.09.10", 90.00), h("1.3.09.25", 10.00))));
        verifica("D 1.3.09.10 50,00 / H 1.3.09.25 50,00", de(b, "1.3.09.10").debe == 5000L && de(b, "1.3.09.25").haber == 5000L && b.cuadra());

        System.out.println("(e) regla del contador: la mora devengada por el ⑩ en la cuota al corte anterior va a 1.4.02; el resto a ingreso 5.1.02");
        verifica("todo devengado: nada a ingreso", ReclasificacionReimputacion.moraAIngreso(599L, 1000L) == 0L);
        verifica("nada devengado: todo a ingreso", ReclasificacionReimputacion.moraAIngreso(599L, 0L) == 599L);
        verifica("devengado parcial: lo que falta a ingreso", ReclasificacionReimputacion.moraAIngreso(1000L, 350L) == 650L);
        verifica("exacto: nada a ingreso", ReclasificacionReimputacion.moraAIngreso(400L, 400L) == 0L);
        verifica("pendiente negativo se toma como 0; sin mora, 0", ReclasificacionReimputacion.moraAIngreso(300L, -50L) == 300L && ReclasificacionReimputacion.moraAIngreso(0L, 100L) == 0L);
        verifica("pendiente en 1.4.02: devengado del ⑩ menos lo que otros cobraron contra 1.4.02 (mora pagada − su excedente a ingreso)",
            ReclasificacionReimputacion.devengadoPendienteEn1402(1000L, 600L, 200L) == 600L && ReclasificacionReimputacion.devengadoPendienteEn1402(1000L, 0L, 0L) == 1000L);
        verifica("nunca negativo", ReclasificacionReimputacion.devengadoPendienteEn1402(100L, 500L, 0L) == 0L);
        // dos copias en la misma cuota: la segunda solo ve lo que dejo la primera
        long pendiente = 500L;
        long ingreso1 = ReclasificacionReimputacion.moraAIngreso(300L, pendiente);
        pendiente -= 300L - ingreso1;
        long ingreso2 = ReclasificacionReimputacion.moraAIngreso(400L, pendiente);
        verifica("dos copias en una cuota con 500 devengado: la 1.ª 0 a ingreso, la 2.ª 200 a ingreso (no usan dos veces lo mismo)", ingreso1 == 0L && ingreso2 == 200L);
        // criterio de aceptacion: 1.4.02 conserva exactamente lo devengado pendiente
        verifica("lo que va a 1.4.02 entre las dos copias es el devengado pendiente de la cuota (500)", (300L - ingreso1) + (400L - ingreso2) == 500L);

        System.out.println("(f) marca de la corrida e idempotencia");
        verifica("marca", "N3 RECLASIFICACION REIMPUTACION PRST 63344 PGPR 12".equals(ReclasificacionReimputacion.marca(63344L, 12L)));
        String obs12 = ReclasificacionReimputacion.marca(63344L, 12L) + " al 2026-07-31 | ...";
        String obs123 = ReclasificacionReimputacion.marca(63344L, 123L) + " al 2026-07-31 | ...";
        String pref12 = ReclasificacionReimputacion.patronMarca(63344L, 12L).replace("%", "");
        verifica("el patrón de PGPR 12 reconoce la suya", obs12.startsWith(pref12));
        verifica("el patrón de PGPR 12 no confunde PGPR 123", !obs123.startsWith(pref12));
        verifica("el patrón del préstamo reconoce las dos", obs12.startsWith(ReclasificacionReimputacion.patronPrestamo(63344L).replace("%", "")) && obs123.startsWith(ReclasificacionReimputacion.patronPrestamo(63344L).replace("%", "")));
        verifica("el patrón del préstamo 6334 no toma el 63344", !obs12.startsWith(ReclasificacionReimputacion.patronPrestamo(6334L).replace("%", "")));

        System.out.println("(g) neto por cuenta conserva el orden");
        Map<String, Long> n = ReclasificacionReimputacion.neto(lista(h("A", 1.00), h("B", 2.00)), lista(h("B", 0.50)));
        verifica("A +1,00 y B +1,50", n.get("A") == 100L && n.get("B") == 150L);
        verifica("texto de una línea", "D 1.4.02.15 58.21".equals(ReclasificacionReimputacion.texto(de(a, "1.4.02.15"))));

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
