package com.saa.ejb.rpr.serviceImpl;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.saa.ejb.rpr.service.dto.ObservacionValidacionG;
import com.saa.ejb.rpr.util.TextoBytes;
import com.saa.model.rpr.SujetoReportadoG45;

/**
 * Regresion de prod-1130: (1) el balance de parentesis de TODAS las consultas de las reglas de la validacion (L-3, N-11 y las de siempre), armadas con
 * las propiedades en true y en false; (2) el aislamiento de una regla que falla; (3) el balance de las consultas de L-6; (4) truncar por BYTES.
 * Correr: {@code sh tools/pruebas/correr-pruebas-fix1130.sh}.
 */
public class ValidacionSqlPruebas {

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

    /** La validacion sin base: captura cada SQL y responde con datos de mentira. Opcionalmente hace fallar las consultas que contengan un texto. */
    static class Falsa extends ValidacionEstructurasGServiceImpl {
        final List<String> capturadas = new ArrayList<>();
        String fallarSi = null;

        @Override
        List<Object[]> filas(String sql, Object... parametros) throws SQLException {
            capturadas.add(sql);
            if (fallarSi != null && sql.contains(fallarSi)) {
                throw new SQLException("ORA-00907: falta el parentesis derecho (simulado)");
            }
            List<Object[]> r = new ArrayList<>();
            if (sql.contains("ALL_TAB_COLUMNS")) {
                String tabla = String.valueOf(parametros[0]);
                r.add(new Object[] { tabla + "EJRD", "NUMBER" });
                r.add(new Object[] { tabla + "VLOR", "NUMBER" });
                r.add(new Object[] { tabla + "NMOP", "VARCHAR2" });
                r.add(new Object[] { tabla + "NMBR", "VARCHAR2" });
                r.add(new Object[] { tabla + "TPPR", "CHAR" });
            } else if (sql.startsWith("select count(*)")) {
                r.add(new Object[] { 1L });
            } else if (sql.contains("EJRDCNRG")) {
                r.add(new Object[] { 5L });
            } else if (sql.contains("from CNT.RPRT")) {
                r.add(new Object[] { 1L });
            } else if (sql.startsWith("select distinct to_char")) {
                r.add(new Object[] { "EJEMPLO" });
            }
            return r;
        }
    }

    private static Map<String, Long> detalles(long base) {
        Map<String, Long> m = new HashMap<>();
        for (int g = 40; g <= 51; g++) {
            m.put("G" + g, base + g);
        }
        return m;
    }

    private static String valor(String p, boolean encendida) {
        return encendida ? "true" : "false";
    }

    public static void main(String[] args) throws Exception {
        System.out.println("(a) parentesisBalanceados");
        verifica("simple", ValidacionEstructurasGServiceImpl.parentesisBalanceados("select (1 + (2 * 3)) from dual"));
        verifica("sin parentesis", ValidacionEstructurasGServiceImpl.parentesisBalanceados("select 1 from dual"));
        verifica("falta un cierre", !ValidacionEstructurasGServiceImpl.parentesisBalanceados("select (1 + (2 * 3) from dual"));
        verifica("sobra un cierre", !ValidacionEstructurasGServiceImpl.parentesisBalanceados("select (1 + 2)) from dual"));
        verifica("cierra antes de abrir", !ValidacionEstructurasGServiceImpl.parentesisBalanceados("select )1( from dual"));
        verifica("un parentesis dentro de un literal NO cuenta", ValidacionEstructurasGServiceImpl.parentesisBalanceados("select (x) from t where a = '(' and b = ')'"));
        verifica("literales con comilla doble ('')", ValidacionEstructurasGServiceImpl.parentesisBalanceados("select 'O''NEIL (x' from dual"));
        verifica("un parentesis real despues de un literal con parentesis", ValidacionEstructurasGServiceImpl.parentesisBalanceados("where (a = '(') and (b = ')')"));
        verifica("comilla sin cerrar: no balanceado", !ValidacionEstructurasGServiceImpl.parentesisBalanceados("select 'abc from dual"));
        verifica("nulo: no balanceado", !ValidacionEstructurasGServiceImpl.parentesisBalanceados(null));
        // El defecto de la regresion: la regla G46 contra G45 de N-11 (d) dejaba "))" donde hacian falta tres cierres.
        String roto = "not ( exists (select 1 from RPR.SG45 s where s.SG45IDSJ = x.CG46IDSJ and (s.SG45ORGN in ('HM45', 'CONFIRMADO')))"; // lo que armaba N-11 (d) con la propiedad en true: tres cierres para cuatro aperturas
        verifica("el SQL del defecto (not ( ... )) no esta balanceado: lo atrapa", !ValidacionEstructurasGServiceImpl.parentesisBalanceados(roto));
        verifica("con el cierre que faltaba si lo esta", ValidacionEstructurasGServiceImpl.parentesisBalanceados(roto + ")"));

        System.out.println("(b) todas las consultas de las reglas, con las propiedades en true y en false");
        String[] propiedades = { SujetoReportadoG45.PROPIEDAD_PENDIENTE_REQUIERE_ACUSE, ValidacionEstructurasGServiceImpl.PROPIEDAD_G49_CONTRA_PRESENTADAS,
            ValidacionEstructurasGServiceImpl.PROPIEDAD_SOLO_ASCII };
        String[] antes = new String[propiedades.length];
        for (int i = 0; i < propiedades.length; i++) antes[i] = System.getProperty(propiedades[i]);
        int totalSql = 0;
        try {
            for (int combo = 0; combo < 8; combo++) {
                for (int i = 0; i < propiedades.length; i++) {
                    System.setProperty(propiedades[i], (combo & (1 << i)) != 0 ? "true" : "false");
                }
                Falsa v = new Falsa();
                List<ObservacionValidacionG> obs = v.evaluarReglas(2026, 7, detalles(1000), detalles(2000));
                boolean todasBalanceadas = true;
                String primera = null;
                for (String sql : v.capturadas) {
                    if (!ValidacionEstructurasGServiceImpl.parentesisBalanceados(sql)) {
                        todasBalanceadas = false;
                        if (primera == null) primera = sql.length() > 200 ? sql.substring(0, 200) : sql;
                    }
                }
                boolean sinMalArmado = obs.stream().noneMatch(o -> o.getRegla().contains("SQL mal armado"));
                boolean sinFallas = obs.stream().noneMatch(o -> o.getRegla().contains("no se pudo evaluar"));
                totalSql += v.capturadas.size();
                verifica("combinacion " + combo + " (acuse=" + ((combo & 1) != 0) + ", g49=" + ((combo & 2) != 0) + ", ascii=" + ((combo & 4) != 0) + "): "
                        + v.capturadas.size() + " consultas balanceadas" + (primera != null ? " [PRIMERA MALA: " + primera + "]" : ""),
                        todasBalanceadas && sinMalArmado && sinFallas && !v.capturadas.isEmpty());
            }
        } finally {
            for (int i = 0; i < propiedades.length; i++) {
                if (antes[i] != null) System.setProperty(propiedades[i], antes[i]); else System.clearProperty(propiedades[i]);
            }
        }
        verifica("se probaron muchas consultas (mas de 800 entre las ocho combinaciones): " + totalSql, totalSql > 800);

        System.out.println("(c) la regla G46 contra G45, con la propiedad en true y en false");
        for (String valorProp : new String[] { "true", "false" }) {
            System.setProperty(SujetoReportadoG45.PROPIEDAD_PENDIENTE_REQUIERE_ACUSE, valorProp);
            Falsa v = new Falsa();
            v.evaluarReglas(2026, 7, detalles(1000), detalles(2000));
            String regla = v.capturadas.stream().filter(s -> s.contains("RPR.SG45 s where s.SG45IDSJ = x.CG46IDSJ")).findFirst().orElse(null);
            verifica("acuse=" + valorProp + ": la consulta existe y esta balanceada", regla != null && ValidacionEstructurasGServiceImpl.parentesisBalanceados(regla));
            verifica("acuse=" + valorProp + (valorProp.equals("true") ? ": sin la rama EJECUCION/PENDIENTE" : ": con la rama EJECUCION/PENDIENTE"),
                    regla != null && regla.contains("'EJECUCION'") == "false".equals(valorProp));
        }
        System.clearProperty(SujetoReportadoG45.PROPIEDAD_PENDIENTE_REQUIERE_ACUSE);

        System.out.println("(d) una regla que falla no tumba las demas");
        Falsa f = new Falsa();
        f.fallarSi = "RPR.CG42 a where a.CG42EJRD";   // la regla N-11 (b) G42 -> G43/G44
        List<ObservacionValidacionG> obs = f.evaluarReglas(2026, 7, detalles(1000), detalles(2000));
        long falladas = obs.stream().filter(o -> o.getRegla().contains("no se pudo evaluar") && o.getRegla().contains("ORA-00907")).count();
        verifica("la regla que falla da UN error 'no se pudo evaluar' con el mensaje", falladas == 1);
        verifica("ese error es ERROR (la ejecucion queda en 4)", obs.stream().filter(o -> o.getRegla().contains("no se pudo evaluar"))
                .allMatch(o -> ObservacionValidacionG.ERROR.equals(o.getNivel())));
        verifica("las reglas de despues siguieron: hay consultas de la G48 y de la G49 despues del fallo",
                f.capturadas.stream().anyMatch(s -> s.contains("RPR.CG48 x")) && f.capturadas.stream().anyMatch(s -> s.contains("RPR.CG49 x")));
        verifica("y siguieron dando sus observaciones normales (las demas reglas con filas)", obs.stream().anyMatch(o -> !o.getRegla().contains("no se pudo evaluar")));
        Falsa mal = new Falsa();
        List<ObservacionValidacionG> o2 = new ArrayList<>();
        mal.ejecutaRegla(o2, "G46", ObservacionValidacionG.ERROR, "regla de prueba", " from RPR.CG46 x where x.CG46EJRD = 1 and not (a = 1", "x.CG46NMOP");
        verifica("un SQL mal armado NO se ejecuta y se informa", mal.capturadas.isEmpty() && o2.size() == 1
                && o2.get(0).getRegla().equals("la regla regla de prueba no se pudo evaluar: SQL mal armado")
                && ObservacionValidacionG.ERROR.equals(o2.get(0).getNivel()));

        System.out.println("(e) las consultas de L-6 (datos faltantes)");
        String[] l6 = { DatosFaltantesGServiceImpl.SQL_CABECERA, DatosFaltantesGServiceImpl.SQL_DETALLES, DatosFaltantesGServiceImpl.SQL_G41,
            DatosFaltantesGServiceImpl.SQL_G45, DatosFaltantesGServiceImpl.SQL_G43, DatosFaltantesGServiceImpl.SQL_G44 };
        boolean ok6 = true;
        for (String q : l6) ok6 &= ValidacionEstructurasGServiceImpl.parentesisBalanceados(q);
        verifica("las seis consultas de L-6 estan balanceadas", ok6);

        System.out.println("(f) truncar por BYTES (EJRCOBSR mide 500 bytes)");
        StringBuilder sb = new StringBuilder();
        while (sb.length() < 600) sb.append("Cuadre contable de la Super: MÚÑOZ ÁLVAREZ ñoño áéíóú; ");
        String largo = sb.substring(0, 600);
        String cortado = TextoBytes.truncarBytes(largo, 490);
        int bytes = cortado.getBytes(StandardCharsets.UTF_8).length;
        verifica("600 caracteres con tildes: " + bytes + " bytes, tope 490", bytes <= 490 && bytes > 480);
        verifica("termina en '...'", cortado.endsWith("..."));
        verifica("el corte no parte un caracter por la mitad (los bytes se leen como UTF-8 valido, idem)",
                new String(cortado.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8).equals(cortado) && cortado.indexOf('�') < 0);
        verifica("lo que llevaba tildes ocupa mas bytes que caracteres (el error de la regresion)", largo.getBytes(StandardCharsets.UTF_8).length > 600);
        verifica("cortar por caracteres a 497 + '...' (lo de antes) pasaba de 500 bytes", (largo.substring(0, 497) + "...").getBytes(StandardCharsets.UTF_8).length > 500);
        verifica("un texto corto se devuelve tal cual", "corto".equals(TextoBytes.truncarBytes("corto", 490)));
        verifica("justo en el tope no se corta", "x".repeat(490).equals(TextoBytes.truncarBytes("x".repeat(490), 490)));
        verifica("un byte mas: se corta a 490 con '...'", TextoBytes.bytesUtf8(TextoBytes.truncarBytes("x".repeat(491), 490)) == 490
                && TextoBytes.truncarBytes("x".repeat(491), 490).endsWith("..."));
        verifica("nulo queda nulo", TextoBytes.truncarBytes(null, 490) == null);
        String emojis = "😀".repeat(200); // 4 bytes cada uno
        String ce = TextoBytes.truncarBytes(emojis, 490);
        verifica("caracteres de 4 bytes: no se parte el par sustituto", TextoBytes.bytesUtf8(ce) <= 490 && ce.endsWith("...")
                && ce.indexOf('�') < 0 && ce.substring(0, ce.length() - 3).codePoints().allMatch(cp -> cp == 0x1F600));
        String aviso = "REGENERADA SIN PEDIRLO: la ejecucion 890 tenia errores de validacion. " + "ñ".repeat(600);
        verifica("el aviso C50/L-3 largo con tildes tambien cabe", TextoBytes.bytesUtf8(TextoBytes.truncarBytes(aviso, 490)) <= 490);

        System.out.println("(g) prod-1130c: la regla ASCII sin rango de regex");
        String cond = com.saa.ejb.rpr.util.CondicionAscii.fueraDeAscii("x.COL");
        verifica("la condicion no trae '[^ -~]'", !cond.contains("[^ -~]"));
        verifica("ni un '-' dentro de corchetes (rango)", !java.util.regex.Pattern.compile("\\[[^\\]]*-[^\\]]*\\]").matcher(cond.replace("[[:cntrl:]]", "")).find());
        verifica("tiene ASCIISTR, REPLACE(..., '\\') y [[:cntrl:]]", cond.contains("ASCIISTR(") && cond.contains("REPLACE(x.COL, '\\')") && cond.contains("[[:cntrl:]]"));
        verifica("sus parentesis estan balanceados", ValidacionEstructurasGServiceImpl.parentesisBalanceados(cond));
        for (String valorAscii : new String[] { "true", "false" }) {
            System.setProperty(ValidacionEstructurasGServiceImpl.PROPIEDAD_SOLO_ASCII, valorAscii);
            Falsa va = new Falsa();
            va.evaluarReglas(2026, 7, detalles(1000), detalles(2000));
            long conAscii = va.capturadas.stream().filter(s -> s.startsWith("select count(*)") && s.contains("ASCIISTR(REPLACE(x.")).count();
            boolean sinRegex = va.capturadas.stream().noneMatch(s -> s.contains("[^ -~]"));
            verifica("ascii=" + valorAscii + ": la regla ASCII usa CondicionAscii (" + conAscii + " consultas) y ninguna trae '[^ -~]'", conAscii > 0 && sinRegex);
        }
        System.clearProperty(ValidacionEstructurasGServiceImpl.PROPIEDAD_SOLO_ASCII);
        verifica("noSePudoEvaluar con ADVERTENCIA da ADVERTENCIA",
                ObservacionValidacionG.ADVERTENCIA.equals(ValidacionEstructurasGServiceImpl.noSePudoEvaluar("G46", ObservacionValidacionG.ADVERTENCIA, "r", "m").getNivel()));
        verifica("noSePudoEvaluar con ERROR da ERROR",
                ObservacionValidacionG.ERROR.equals(ValidacionEstructurasGServiceImpl.noSePudoEvaluar("G46", ObservacionValidacionG.ERROR, "r", new RuntimeException("x")).getNivel()));
        Falsa adv = new Falsa();
        List<ObservacionValidacionG> o3 = new ArrayList<>();
        adv.ejecutaRegla(o3, "G46", ObservacionValidacionG.ADVERTENCIA, "regla advertencia", " from RPR.CG46 x where not (a = 1", "x.CG46NMOP");
        verifica("una regla ADVERTENCIA con SQL mal armado agrega ADVERTENCIA, no ERROR", o3.size() == 1 && ObservacionValidacionG.ADVERTENCIA.equals(o3.get(0).getNivel()));
        Falsa adv2 = new Falsa();
        adv2.fallarSi = "from RPR.CG46 x";
        List<ObservacionValidacionG> o4 = new ArrayList<>();
        adv2.ejecutaRegla(o4, "G46", ObservacionValidacionG.ADVERTENCIA, "regla advertencia", " from RPR.CG46 x where x.A = 1", "x.CG46NMOP");
        verifica("una regla ADVERTENCIA cuya consulta falla agrega ADVERTENCIA, no ERROR", o4.size() == 1 && ObservacionValidacionG.ADVERTENCIA.equals(o4.get(0).getNivel()));
        // La ejecucion sin gSoloAscii: si todo falla en la regla ASCII, ningun ERROR (la ejecucion no queda en 4 por ella).
        Falsa sinAscii = new Falsa();
        sinAscii.fallarSi = "ASCIISTR(";
        List<ObservacionValidacionG> o5 = sinAscii.evaluarReglas(2026, 7, detalles(1000), detalles(2000));
        verifica("con gSoloAscii apagada, que falle la regla ASCII no da ningun ERROR 'no se pudo evaluar'",
                o5.stream().noneMatch(o -> ObservacionValidacionG.ERROR.equals(o.getNivel()) && o.getRegla().contains("no se pudo evaluar")));
        verifica("pero si deja ADVERTENCIA 'no se pudo evaluar'",
                o5.stream().anyMatch(o -> ObservacionValidacionG.ADVERTENCIA.equals(o.getNivel()) && o.getRegla().contains("no se pudo evaluar")));

        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
