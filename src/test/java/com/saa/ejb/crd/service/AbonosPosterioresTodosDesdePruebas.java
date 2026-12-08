package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * D-302 (1): abonos a capital posteriores al corte (C27-B). Desde el corte {@code saa.cartera.abonosPosterioresTodosDesde} (defecto 30-nov-2026,
 * inclusivo) entran todos; antes de él rige el tope de {@code saa.cartera.abonosPosterioresHasta} (D-064, defecto 1-ago-2026). La condición de
 * fecha del SQL se lee del texto que arma {@link ModoCorteCartera} y se evalúa en Java, así que la prueba mide el SQL real, no una copia.
 * Sin JUnit ni base. Correr: {@code sh tools/pruebas/correr-pruebas-abonosposteriores.sh}. Sale con 1 si algo falla.
 */
public class AbonosPosterioresTodosDesdePruebas {

    private static int pruebas;
    private static int fallos;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static final Pattern CONDICION = Pattern.compile(
            "PGPRFCHA >= :corteSig AND \\(PGPRFCHA < DATE '(\\d{4}-\\d{2}-\\d{2})' OR :corteSig > DATE '(\\d{4}-\\d{2}-\\d{2})'\\)");

    /** ¿Entra un abono con esa fecha cuando el corte es {@code corte}? Evalúa la condición que trae el SQL de abonosPosterioresSql. */
    private static boolean entraSegunSql(String sql, LocalDate fechaPago, LocalDate corte) {
        Matcher m = CONDICION.matcher(sql);
        if (!m.find()) throw new IllegalStateException("el SQL no trae la condición de fecha: " + sql);
        LocalDate limite = LocalDate.parse(m.group(1));
        LocalDate todosDesde = LocalDate.parse(m.group(2));
        LocalDate corteSig = corte.plusDays(1);
        return !fechaPago.isBefore(corteSig) && (fechaPago.isBefore(limite) || corteSig.isAfter(todosDesde));
    }

    private static int cuenta(String s, String parte) {
        int n = 0;
        for (int i = s.indexOf(parte); i >= 0; i = s.indexOf(parte, i + 1)) n++;
        return n;
    }

    public static void main(String[] args) {
        System.clearProperty(ModoCorteCartera.PROPIEDAD_ABONOS_POSTERIORES_TODOS_DESDE);
        System.clearProperty(ModoCorteCartera.PROPIEDAD_LIMITE_ABONOS_POSTERIORES);
        String sql = ModoCorteCartera.abonosPosterioresSql();
        LocalDate abonoDic = LocalDate.of(2026, 12, 3);

        // 1) Corte 30-nov-2026 (corteSig 1-dic): el abono del 3-dic entra.
        verifica("1) corte 30-nov: el abono del 3-dic entra", entraSegunSql(sql, abonoDic, LocalDate.of(2026, 11, 30)));
        verifica("1) el espejo en Java dice lo mismo", ModoCorteCartera.abonoPosteriorEntra(abonoDic, LocalDate.of(2026, 12, 1),
                ModoCorteCartera.limiteAbonosPosteriores(), ModoCorteCartera.abonosPosterioresTodosDesde()));
        verifica("1) corte 30-nov: un abono anterior al corte no entra", !entraSegunSql(sql, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 11, 30)));

        // 2) Corte 31-oct-2026: el mismo abono no entra, igual que hoy (D-064).
        verifica("2) corte 31-oct: el abono del 3-dic no entra", !entraSegunSql(sql, abonoDic, LocalDate.of(2026, 10, 31)));
        verifica("2) corte 29-nov (el día anterior a la fecha): sigue con el tope", !entraSegunSql(sql, abonoDic, LocalDate.of(2026, 11, 29)));
        verifica("2) el espejo en Java dice lo mismo", !ModoCorteCartera.abonoPosteriorEntra(abonoDic, LocalDate.of(2026, 11, 1),
                ModoCorteCartera.limiteAbonosPosteriores(), ModoCorteCartera.abonosPosterioresTodosDesde()));

        // 3) Cortes de jun-2025 a jul-2026: entre el corte y 2026-08-01 entra; desde ago-2026 no (D-064 intacto).
        LocalDate[] cortes = { LocalDate.of(2025, 6, 30), LocalDate.of(2025, 12, 31), LocalDate.of(2026, 5, 31), LocalDate.of(2026, 7, 31) };
        for (LocalDate corte : cortes) {
            LocalDate antesDelLimite = LocalDate.of(2026, 7, 31).isAfter(corte) ? LocalDate.of(2026, 7, 31) : corte.plusDays(1);
            verifica("3) corte " + corte + ": abono posterior anterior al 1-ago-2026 " + (antesDelLimite.isBefore(LocalDate.of(2026, 8, 1)) ? "entra" : "(sin caso)"),
                    !antesDelLimite.isBefore(LocalDate.of(2026, 8, 1)) || entraSegunSql(sql, antesDelLimite, corte));
            verifica("3) corte " + corte + ": abono del 1-ago-2026 no entra", !entraSegunSql(sql, LocalDate.of(2026, 8, 1), corte));
            verifica("3) corte " + corte + ": abono de oct-2026 no entra", !entraSegunSql(sql, LocalDate.of(2026, 10, 15), corte));
        }
        verifica("3) corte 30-jun-2025: abono del 15-mar-2026 entra", entraSegunSql(sql, LocalDate.of(2026, 3, 15), LocalDate.of(2025, 6, 30)));
        verifica("3) corte 31-jul-2026: abono del 31-jul-2026 (anterior al corte) no entra", !entraSegunSql(sql, LocalDate.of(2026, 7, 31), LocalDate.of(2026, 7, 31)));

        // 4) La propiedad: con valor, sin valor e inválida.
        System.clearProperty(ModoCorteCartera.PROPIEDAD_ABONOS_POSTERIORES_TODOS_DESDE);
        verifica("4) sin valor: el defecto 2026-11-30", LocalDate.of(2026, 11, 30).equals(ModoCorteCartera.abonosPosterioresTodosDesde())
                && ModoCorteCartera.ABONOS_POSTERIORES_TODOS_DESDE_DEFECTO.equals(ModoCorteCartera.abonosPosterioresTodosDesde()));
        System.setProperty(ModoCorteCartera.PROPIEDAD_ABONOS_POSTERIORES_TODOS_DESDE, "  ");
        verifica("4) en blanco: el defecto", LocalDate.of(2026, 11, 30).equals(ModoCorteCartera.abonosPosterioresTodosDesde()));
        System.setProperty(ModoCorteCartera.PROPIEDAD_ABONOS_POSTERIORES_TODOS_DESDE, "2026-12-31");
        verifica("4) con valor: lo respeta", LocalDate.of(2026, 12, 31).equals(ModoCorteCartera.abonosPosterioresTodosDesde()));
        String conValor = ModoCorteCartera.abonosPosterioresSql();
        verifica("4) con valor 2026-12-31: el corte 30-nov vuelve al tope", !entraSegunSql(conValor, abonoDic, LocalDate.of(2026, 11, 30)));
        verifica("4) con valor 2026-12-31: el corte 31-dic ya suma todo", entraSegunSql(conValor, LocalDate.of(2027, 1, 5), LocalDate.of(2026, 12, 31)));
        for (String malo : new String[] { "no-es-fecha", "2026-13-45", "30/11/2026", "2026-11-3x" }) {
            System.setProperty(ModoCorteCartera.PROPIEDAD_ABONOS_POSTERIORES_TODOS_DESDE, malo);
            verifica("4) inválida '" + malo + "': el defecto, sin excepción", LocalDate.of(2026, 11, 30).equals(ModoCorteCartera.abonosPosterioresTodosDesde()));
        }
        System.clearProperty(ModoCorteCartera.PROPIEDAD_ABONOS_POSTERIORES_TODOS_DESDE);

        // El tope D-064 sigue leyéndose de su propiedad y la condición sale en los tres SQL, una vez cada uno.
        System.setProperty(ModoCorteCartera.PROPIEDAD_LIMITE_ABONOS_POSTERIORES, "2026-09-01");
        verifica("el tope D-064 sigue siendo configurable", ModoCorteCartera.abonosPosterioresSql().contains("PGPRFCHA < DATE '2026-09-01'"));
        System.clearProperty(ModoCorteCartera.PROPIEDAD_LIMITE_ABONOS_POSTERIORES);
        String[] todos = { ModoCorteCartera.abonosPosterioresSql(true), ModoCorteCartera.abonosPosterioresSql(false), ModoCorteCartera.cuotasEliminadasPorAbonoSql() };
        String condicion = ModoCorteCartera.condicionFechaAbonosPosteriores();
        for (int i = 0; i < todos.length; i++) {
            verifica("SQL " + i + ": trae la condición de fecha", todos[i].contains(condicion));
            verifica("SQL " + i + ": ya no queda el tope suelto 'PGPRFCHA < DATE' fuera de la condición",
                    cuenta(todos[i], "PGPRFCHA < DATE '") == cuenta(todos[i], condicion));
            verifica("SQL " + i + ": paréntesis balanceados", cuenta(todos[i], "(") == cuenta(todos[i], ")"));
        }

        System.out.println("AbonosPosterioresTodosDesde: " + pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
