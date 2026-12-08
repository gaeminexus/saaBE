package com.saa.ejb.cnt.service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import com.saa.ejb.cnt.service.ReglaCierreEjercicio.Linea;
import com.saa.ejb.cnt.service.ReglaCierreEjercicio.Plan;

/** N-1: pruebas sin framework de {@link ReglaCierreEjercicio} (cierre del ejercicio y traslado del resultado). Correr: {@code sh tools/pruebas/correr-pruebas-n1.sh}. */
public class ReglaCierreEjercicioPruebas {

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

    private static Linea de(Plan p, String cuenta, int papel) {
        for (Linea l : p.lineas) {
            if ((cuenta != null && cuenta.equals(l.cuenta)) || (cuenta == null && l.cuenta == null && l.papel == papel)) {
                return l;
            }
        }
        return null;
    }

    public static void main(String[] args) {
        System.out.println("(a) fecha y marcas");
        verifica("los asientos van el 1 de enero siguiente (D-068)", ReglaCierreEjercicio.fechaAsientos(2026).equals(LocalDate.of(2027, 1, 1)));
        verifica("codigo CIE del cargador del cuadre", "#CIE-2026-12-001".equals(ReglaCierreEjercicio.codigoCie(2026, 1)) && "#CIE-2026-12-002".equals(ReglaCierreEjercicio.codigoCie(2026, 2)));
        verifica("el codigo CIE lo excluye el control de saldo contrario (C52)", ReglaCierreEjercicio.codigoCie(2026, 1).contains(ReglaSaldoContrario.MARCA_CIERRE_EJERCICIO));

        System.out.println("(b) cierre con excedente: gastos 4 (saldo deudor) e ingresos 5 (saldo acreedor)");
        Map<String, Long> saldos = new LinkedHashMap<String, Long>();
        saldos.put("4.1.01", 10000L);
        saldos.put("4.1.02", 5000L);
        saldos.put("5.1.01", -20000L);
        saldos.put("5.2.01", 0L);
        Plan c = ReglaCierreEjercicio.cierre(saldos);
        verifica("excedente 50.00", c.resultado == 5000L);
        verifica("cierra 3 cuentas (la de saldo cero no)", c.cuentasCerradas == 3);
        verifica("el gasto se acredita y el ingreso se debita", de(c, "4.1.01", 0).haber == 10000L && de(c, "5.1.01", 0).debe == 20000L);
        verifica("el excedente va al HABER del papel 1 (3.4.03)", de(c, null, ReglaCierreEjercicio.PAPEL_EXCEDENTE_EJERCICIO).haber == 5000L);
        verifica("no hay linea de perdida", de(c, null, ReglaCierreEjercicio.PAPEL_PERDIDA_EJERCICIO) == null);
        verifica("el asiento cuadra", c.totalDebe() == c.totalHaber());

        System.out.println("(c) cierre con perdida");
        saldos.put("5.1.01", -8000L);
        Plan p = ReglaCierreEjercicio.cierre(saldos);
        verifica("perdida 70.00", p.resultado == -7000L);
        verifica("la perdida va al DEBE del papel 2 (3.4.04)", de(p, null, ReglaCierreEjercicio.PAPEL_PERDIDA_EJERCICIO).debe == 7000L);
        verifica("el asiento cuadra", p.totalDebe() == p.totalHaber());

        System.out.println("(d) resultado nulo y sin saldos");
        Map<String, Long> nulo = new LinkedHashMap<String, Long>();
        nulo.put("4.1.01", 10000L);
        nulo.put("5.1.01", -10000L);
        Plan n = ReglaCierreEjercicio.cierre(nulo);
        verifica("resultado nulo: cierra las dos cuentas y no pone cuenta de resultado", n.resultado == 0 && n.lineas.size() == 2 && n.totalDebe() == n.totalHaber());
        verifica("sin saldos: asiento vacio", ReglaCierreEjercicio.cierre(new LinkedHashMap<String, Long>()).vacio());

        System.out.println("(e) traslado: excedente D 3.4.03 / H 3.4.01");
        Plan t = ReglaCierreEjercicio.traslado(-5000L, 0L);
        verifica("D papel 1 y H papel 3 por 50.00", de(t, null, ReglaCierreEjercicio.PAPEL_EXCEDENTE_EJERCICIO).debe == 5000L && de(t, null, ReglaCierreEjercicio.PAPEL_EXCEDENTE_ACUMULADO).haber == 5000L);
        verifica("dos lineas y cuadra", t.lineas.size() == 2 && t.totalDebe() == t.totalHaber());

        System.out.println("(f) traslado: perdida H 3.4.04 / D 3.4.02");
        Plan tp = ReglaCierreEjercicio.traslado(0L, 7000L);
        verifica("H papel 2 y D papel 4 por 70.00", de(tp, null, ReglaCierreEjercicio.PAPEL_PERDIDA_EJERCICIO).haber == 7000L && de(tp, null, ReglaCierreEjercicio.PAPEL_PERDIDA_ACUMULADA).debe == 7000L);
        verifica("sin saldos: traslado vacio (idempotencia por saldo)", ReglaCierreEjercicio.traslado(0L, 0L).vacio());

        System.out.println("(g) del cierre pendiente al traslado, sin esperar a que el cierre este grabado");
        long[] efecto = ReglaCierreEjercicio.efectoDelCierreEnLasCuentas(c.resultado);
        verifica("un excedente deja 3.4.03 acreedor", efecto[0] == -5000L && efecto[1] == 0L);
        long[] efectoP = ReglaCierreEjercicio.efectoDelCierreEnLasCuentas(p.resultado);
        verifica("una perdida deja 3.4.04 deudor", efectoP[0] == 0L && efectoP[1] == 7000L);
        Plan tt = ReglaCierreEjercicio.traslado(efecto[0], efecto[1]);
        verifica("el traslado simulado lleva el resultado del cierre", de(tt, null, ReglaCierreEjercicio.PAPEL_EXCEDENTE_ACUMULADO).haber == c.resultado);

        System.out.println("(h) diciembre 2025 (cifras de los renglones del B17): 5 - 4 = 234.640,87 y 3401 = 802.589,67 en enero");
        Map<String, Long> d25 = new LinkedHashMap<String, Long>();
        d25.put("4", ReglaCierreEjercicio.centavos(3725049.28));
        d25.put("5", -ReglaCierreEjercicio.centavos(3959690.15));
        Plan cierre25 = ReglaCierreEjercicio.cierre(d25);
        verifica("resultado 234.640,87", cierre25.resultado == 23464087L);
        Plan traslado25 = ReglaCierreEjercicio.traslado(ReglaCierreEjercicio.efectoDelCierreEnLasCuentas(cierre25.resultado)[0], 0L);
        long acumuladoAntes = ReglaCierreEjercicio.centavos(567948.80); // 3401 de noviembre
        long acumuladoDespues = acumuladoAntes + de(traslado25, null, ReglaCierreEjercicio.PAPEL_EXCEDENTE_ACUMULADO).haber;
        verifica("3401 despues del traslado = 802.589,67", acumuladoDespues == ReglaCierreEjercicio.centavos(802589.67));
        verifica("3403 queda en 0 despues del traslado (cierre H - traslado D)", de(cierre25, null, 1).haber - de(traslado25, null, 1).debe == 0L);

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
