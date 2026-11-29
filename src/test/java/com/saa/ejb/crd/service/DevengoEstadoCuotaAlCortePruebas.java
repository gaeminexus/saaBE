package com.saa.ejb.crd.service;

import java.time.LocalDate;

/**
 * C49e: el ④ lee el estado de la cuota AL CORTE (saa.cartera.devengoEstadoCuotaAlCorte). Pruebas puras, sin framework: sale con codigo 1 si falla.
 * Cubre la regla en Java ({@code ModoCorteCartera.cuotaCanceladaAlCorte}, {@code cuotaPruebaVivoAlCorte}) y el texto de las condiciones SQL.
 */
public class DevengoEstadoCuotaAlCortePruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
        }
        System.out.println((ok ? "  ok: " : "  FALLA: ") + nombre);
    }

    private static int cuenta(String s, char c) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == c) {
                n++;
            }
        }
        return n;
    }

    /** Prestamo cancelado al corte = ninguna cuota viva y ninguna que pruebe que seguia vivo (las 7 posteriores o sin fecha, solo con la propiedad). */
    private static boolean terminadoAlCorte(Long[] estados, LocalDate[] fechas, LocalDate corteSig, boolean alCorte) {
        for (int i = 0; i < estados.length; i++) {
            if (ModoCorteCartera.cuotaPruebaVivoAlCorte(estados[i], fechas[i], corteSig, alCorte)) {
                return false;
            }
        }
        return true;
    }

    public static void main(String[] args) {
        LocalDate corteSig = LocalDate.of(2026, 8, 1); // corte = 31-jul-2026
        Long siete = 7L;

        System.out.println("(a) la cuota 7 al corte, con la propiedad encendida");
        verifica("7 con fecha POSTERIOR al corte: no estaba cancelada, devenga", !ModoCorteCartera.cuotaCanceladaAlCorte(siete, LocalDate.of(2026, 10, 5), corteSig, true));
        verifica("7 con fecha ANTERIOR al corte: cancelada, no devenga", ModoCorteCartera.cuotaCanceladaAlCorte(siete, LocalDate.of(2026, 7, 15), corteSig, true));
        verifica("7 sin fecha: devenga", !ModoCorteCartera.cuotaCanceladaAlCorte(siete, null, corteSig, true));
        verifica("7 con fecha el mismo dia del corte: cancelada (< corteSig)", ModoCorteCartera.cuotaCanceladaAlCorte(siete, LocalDate.of(2026, 7, 31), corteSig, true));
        verifica("7 con fecha el 1 de agosto (= corteSig): estaba viva al corte", !ModoCorteCartera.cuotaCanceladaAlCorte(siete, LocalDate.of(2026, 8, 1), corteSig, true));
        verifica("una cuota que no es 7 nunca cuenta como cancelada", !ModoCorteCartera.cuotaCanceladaAlCorte(4L, LocalDate.of(2026, 7, 1), corteSig, true));

        System.out.println("(b) apagada: la regla de siempre (toda 7 cuenta)");
        verifica("7 con fecha posterior: cancelada", ModoCorteCartera.cuotaCanceladaAlCorte(siete, LocalDate.of(2026, 10, 5), corteSig, false));
        verifica("7 sin fecha: cancelada", ModoCorteCartera.cuotaCanceladaAlCorte(siete, null, corteSig, false));

        System.out.println("(c) prestamo en estado 3 con todas sus cuotas 7 posteriores al corte (caso 64561)");
        Long[] todas7 = { siete, siete, siete };
        LocalDate[] posteriores = { LocalDate.of(2026, 10, 5), LocalDate.of(2026, 10, 5), LocalDate.of(2026, 10, 5) };
        verifica("encendida: sigue en el universo (no esta terminado al corte)", !terminadoAlCorte(todas7, posteriores, corteSig, true));
        verifica("apagada: se da por terminado (el comportamiento actual)", terminadoAlCorte(todas7, posteriores, corteSig, false));
        LocalDate[] sinFecha = { null, null, null };
        verifica("encendida: 7 sin fecha tambien prueba que estaba vivo (caso 70263)", !terminadoAlCorte(todas7, sinFecha, corteSig, true));
        LocalDate[] anteriores = { LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 1) };
        verifica("encendida: 7 todas anteriores al corte: terminado de verdad", terminadoAlCorte(todas7, anteriores, corteSig, true));
        verifica("una PAGADA con fecha posterior prueba que estaba vivo, con o sin propiedad",
                !terminadoAlCorte(new Long[] { 4L }, new LocalDate[] { LocalDate.of(2026, 9, 1) }, corteSig, false)
                && !terminadoAlCorte(new Long[] { 4L }, new LocalDate[] { LocalDate.of(2026, 9, 1) }, corteSig, true));

        System.out.println("(d) apagada = SQL identico al actual");
        verifica("la condicion de la cuota 7 es la de siempre", ("NVL(d.DTPRESTD,0) = " + com.saa.rubros.EstadoCuotaPrestamo.CANCELADA_ANTICIPADA).equals(ModoCorteCartera.cuotaCanceladaDevengoSql(false)));
        verifica("el cancelado-terminado es la constante de siempre", ModoCorteCartera.CANCELADO_TERMINADO_AL_CORTE_SQL.equals(ModoCorteCartera.canceladoTerminadoDevengoSql(false)));
        System.clearProperty(ModoCorteCartera.PROPIEDAD_DEVENGO_ESTADO_CUOTA_AL_CORTE);
        verifica("sin propiedad: los metodos sin argumento dan lo de siempre",
                ModoCorteCartera.CANCELADO_TERMINADO_AL_CORTE_SQL.equals(ModoCorteCartera.canceladoTerminadoDevengoSql())
                && ModoCorteCartera.cuotaCanceladaDevengoSql(false).equals(ModoCorteCartera.cuotaCanceladaDevengoSql()));

        System.out.println("(e) encendida: el SQL");
        String c7 = ModoCorteCartera.cuotaCanceladaDevengoSql(true);
        verifica("la 7 exige fecha y fecha anterior al corte", c7.contains("d.DTPRFCPG IS NOT NULL") && c7.contains("d.DTPRFCPG < :corteSig"));
        verifica("parentesis balanceados (7)", cuenta(c7, '(') == cuenta(c7, ')'));
        String ct = ModoCorteCartera.canceladoTerminadoDevengoSql(true);
        verifica("agrega el NOT EXISTS de la 7 sin fecha o posterior", ct.contains("cw.DTPRESTD = 7") && ct.contains("cw.DTPRFCPG IS NULL OR cw.DTPRFCPG >= :corteSig"));
        verifica("conserva las condiciones anteriores (PAGADA posterior y pago posterior)", ct.contains("cy.DTPRFCPG >= :corteSig - 1") && ct.contains("cz.PGPRFCHA >= :corteSig"));
        verifica("parentesis balanceados (cancelado terminado)", cuenta(ct, '(') == cuenta(ct, ')'));
        verifica("es la constante original mas la condicion nueva", ct.startsWith(ModoCorteCartera.CANCELADO_TERMINADO_AL_CORTE_SQL.substring(0, ModoCorteCartera.CANCELADO_TERMINADO_AL_CORTE_SQL.lastIndexOf("))"))));

        System.out.println("(f) la propiedad");
        verifica("apagada por defecto", !ModoCorteCartera.devengoEstadoCuotaAlCorteActivo());
        System.setProperty(ModoCorteCartera.PROPIEDAD_DEVENGO_ESTADO_CUOTA_AL_CORTE, "true");
        verifica("encendida con true", ModoCorteCartera.devengoEstadoCuotaAlCorteActivo() && !ModoCorteCartera.cuotaCanceladaDevengoSql().equals(ModoCorteCartera.cuotaCanceladaDevengoSql(false)));
        System.clearProperty(ModoCorteCartera.PROPIEDAD_DEVENGO_ESTADO_CUOTA_AL_CORTE);

        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
