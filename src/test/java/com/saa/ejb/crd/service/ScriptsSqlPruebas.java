package com.saa.ejb.crd.service;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sintaxis BASICA de los scripts SQL 427 a 441, sin Oracle. No reemplaza correrlos en la copia: solo atrapa lo burdo. Por cada script presente en el directorio:
 * cada sentencia termina en {@code ;} y cada bloque PL/SQL (DECLARE o BEGIN) en una linea {@code /}; ninguna sentencia es un COMMIT o un ROLLBACK suelto (el COMMIT va a mano y
 * comentado); toda variable de sustitucion {@code &NOMBRE} tiene su DEFINE antes; los parentesis y las comillas simples cuadran dentro de cada sentencia.
 * Uso: {@code java ScriptsSqlPruebas [directorio]} (por defecto docs/logica-negocio/crd/sql). Un script que no esta en este arbol no se revisa y no falla.
 */
public class ScriptsSqlPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;
    private static final int DESDE = 427;
    private static final int HASTA = 443;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    public static void main(String[] args) throws Exception {
        File dir = new File(args.length > 0 ? args[0] : "docs/logica-negocio/crd/sql");
        File[] todos = dir.listFiles();
        int vistos = 0;
        if (todos != null) {
            java.util.Arrays.sort(todos);
            for (File f : todos) {
                Matcher m = Pattern.compile("^(\\d{3})_.*\\.sql$").matcher(f.getName());
                if (m.matches() && Integer.parseInt(m.group(1)) >= DESDE && Integer.parseInt(m.group(1)) <= HASTA) {
                    revisa(f);
                    vistos++;
                }
            }
        }
        System.out.println(vistos + " scripts revisados en " + dir.getPath() + " (los que no estan en este arbol no se revisan)");
        verifica("hay al menos un script " + DESDE + "-" + HASTA + " en " + dir.getPath(), vistos > 0);
        // El propio revisor: casos malos conocidos.
        verifica("el revisor ve una sentencia sin punto y coma", !errores("SELECT 1 FROM DUAL\n").isEmpty());
        verifica("el revisor ve un COMMIT suelto", !errores("COMMIT;\n").isEmpty());
        verifica("el revisor ve un bloque PL/SQL sin barra", !errores("BEGIN\n  NULL;\nEND;\n").isEmpty());
        verifica("el revisor ve un &VAR sin DEFINE", !errores("SELECT '&FALTA' FROM DUAL;\n").isEmpty());
        verifica("el revisor ve parentesis sin cerrar", !errores("SELECT (1 FROM DUAL;\n").isEmpty());
        verifica("el revisor ve comillas sin cerrar", !errores("SELECT 'a FROM DUAL;\n").isEmpty());
        verifica("el revisor ve un literal que no cabe (UPDATE directo)", !literalesQueNoCaben("ALTER TABLE T ADD (ABCDCDAL VARCHAR2(10));\nUPDATE T SET ABCDCDAL = 'DIEZ_Y_MAS_CARACTERES' WHERE X = 1;\n").isEmpty());
        verifica("el revisor ve un literal que no cabe (INSERT con VALUES)", !literalesQueNoCaben("CREATE TABLE T (ABCDNMBR VARCHAR2(5), ABCDVLR NUMBER);\nINSERT INTO T (ABCDNMBR, ABCDVLR) VALUES ('SEIS_X', 1);\n").isEmpty());
        verifica("el revisor ve un literal que no cabe (INSERT con SELECT)", !literalesQueNoCaben("ALTER TABLE T ADD (ABCDCDAL VARCHAR2(8));\nINSERT INTO T (ABCDNMBR, ABCDCDAL) SELECT 'x', 'NUEVE_CAR' FROM DUAL;\n").isEmpty());
        verifica("el revisor ve un literal que no cabe (procedimiento local)", !literalesQueNoCaben(
                "ALTER TABLE T ADD (ABCDCDAL VARCHAR2(10));\nDECLARE\n  PROCEDURE codigo(p_id NUMBER, p_cdal VARCHAR2) IS\n  BEGIN\n    UPDATE T SET ABCDCDAL = p_cdal WHERE ABCDCDGO = p_id;\n  END;\nBEGIN\n  codigo(1, 'ESTE_ES_MUY_LARGO');\nEND;\n/\n").isEmpty());
        verifica("el revisor acepta literales que caben", literalesQueNoCaben("ALTER TABLE T ADD (ABCDCDAL VARCHAR2(60));\nUPDATE T SET ABCDCDAL = 'PARTICIPE_ACTIVO_INACTIVO_REFINANCIAMIENTO' WHERE X = 1;\n").isEmpty());
        verifica("la columna ensanchada con MODIFY manda sobre la anterior", literalesQueNoCaben("ALTER TABLE T ADD (ABCDCDAL VARCHAR2(10));\nALTER TABLE T MODIFY (ABCDCDAL VARCHAR2(60));\nUPDATE T SET ABCDCDAL = 'UN_LITERAL_DE_MAS_DE_DIEZ' WHERE X = 1;\n").isEmpty());
        verifica("el revisor acepta un script bueno", errores("DEFINE X = '1'\nSELECT '&X' FROM DUAL;\nBEGIN\n  NULL;\nEND;\n/\n-- COMMIT;\n").isEmpty());
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }

    private static void revisa(File f) throws Exception {
        String texto = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        List<String> errores = errores(texto);
        for (String e : errores) {
            verifica(f.getName() + ": " + e, false);
        }
        verifica(f.getName() + ": sintaxis basica", errores.isEmpty());
        List<String> largos = literalesQueNoCaben(texto);
        for (String e : largos) {
            verifica(f.getName() + ": " + e, false);
        }
        verifica(f.getName() + ": los literales caben en las columnas VARCHAR2(n) del mismo script", largos.isEmpty());
    }

    /** Los problemas de sintaxis basica de un script; vacio si no hay. */
    static List<String> errores(String texto) {
        List<String> errores = new ArrayList<String>();
        String sinBloque = texto.replaceAll("(?s)/\\*.*?\\*/", "");
        Set<String> definidas = new HashSet<String>();
        StringBuilder sentencia = new StringBuilder();
        boolean enBloque = false;
        int linea = 0;
        int inicio = 0;
        for (String cruda : sinBloque.split("\r?\n", -1)) {
            linea++;
            String l = quitaComentario(cruda).trim();
            if (l.isEmpty()) {
                continue;
            }
            String mayus = l.toUpperCase();
            if (!enBloque && sentencia.length() == 0 && esComandoSqlPlus(mayus)) {
                Matcher d = Pattern.compile("^DEFINE\\s+(\\w+)\\s*=").matcher(mayus);
                if (d.find()) {
                    definidas.add(d.group(1));
                }
                revisaSustituciones(l, definidas, linea, errores);
                continue;
            }
            if (!enBloque && sentencia.length() == 0 && (mayus.startsWith("DECLARE") || mayus.startsWith("BEGIN"))) {
                enBloque = true;
                inicio = linea;
            }
            if (enBloque) {
                if (l.equals("/")) {
                    enBloque = false;
                    verificaSentencia(sentencia.toString(), inicio, definidas, errores, true);
                    sentencia.setLength(0);
                } else {
                    sentencia.append(l).append('\n');
                }
                continue;
            }
            if (sentencia.length() == 0) {
                inicio = linea;
            }
            sentencia.append(l).append('\n');
            if (l.endsWith(";")) {
                verificaSentencia(sentencia.toString(), inicio, definidas, errores, false);
                sentencia.setLength(0);
            }
        }
        if (enBloque) {
            errores.add("el bloque PL/SQL de la linea " + inicio + " no termina en una linea con una barra");
        } else if (sentencia.toString().trim().length() > 0) {
            errores.add("la sentencia de la linea " + inicio + " no termina en punto y coma: " + resumen(sentencia.toString()));
        }
        return errores;
    }

    /**
     * Longitud de cada literal que el script mete en una columna VARCHAR2(n) DEFINIDA EN EL MISMO SCRIPT (CREATE/ALTER ... ADD o MODIFY; la ultima definicion manda).
     * Cubre {@code COL = 'literal'}, {@code INSERT INTO t (cols) VALUES|SELECT literales} (posicional) y los procedimientos locales cuyo parametro va a una columna
     * ({@code UPDATE .. SET COL = p_x} y despues {@code proc(1, 'literal')}). Mide en caracteres (VARCHAR2(n CHAR) y n BYTE se tratan igual: es una guia, no un parser).
     * Lo que no puede resolver, lo deja pasar. Lo habria atrapado el ORA-12899 de 'PARTICIPE_ACTIVO_INACTIVO_REFINANCIAMIENTO' (42) en TPRQCDAL VARCHAR2(40).
     */
    static List<String> literalesQueNoCaben(String texto) {
        List<String> errores = new ArrayList<String>();
        StringBuilder sb = new StringBuilder();
        for (String cruda : texto.replaceAll("(?s)/\\*.*?\\*/", "").split("\r?\n", -1)) {
            sb.append(quitaComentario(cruda)).append('\n');
        }
        String t = sb.toString();
        java.util.Map<String, Integer> ancho = new java.util.HashMap<String, Integer>();
        Matcher w = Pattern.compile("\\b([A-Za-z][A-Za-z0-9]{7})\\s+VARCHAR2\\s*\\(\\s*(\\d+)", Pattern.CASE_INSENSITIVE).matcher(t);
        while (w.find()) {
            ancho.put(w.group(1).toUpperCase(), Integer.valueOf(w.group(2)));
        }
        // COL = 'literal'
        Matcher ig = Pattern.compile("\\b([A-Za-z][A-Za-z0-9]{7})\\s*=\\s*'((?:[^']|'')*)'", Pattern.CASE_INSENSITIVE).matcher(t);
        while (ig.find()) {
            revisaLiteral(ancho, ig.group(1), ig.group(2), errores);
        }
        // INSERT INTO t (c1, c2) VALUES (...) | SELECT ... FROM
        Matcher ins = Pattern.compile("INSERT\\s+INTO\\s+[\\w.]+\\s*\\(([^)]*)\\)\\s*(VALUES\\s*\\(|SELECT\\s+)", Pattern.CASE_INSENSITIVE).matcher(t);
        while (ins.find()) {
            String[] cols = ins.group(1).trim().split("\\s*,\\s*");
            List<String> valores = valoresDesde(t, ins.end(), ins.group(2).toUpperCase().startsWith("VALUES"));
            for (int i = 0; i < cols.length && i < valores.size(); i++) {
                String v = valores.get(i);
                if (v.length() >= 2 && v.startsWith("'") && v.endsWith("'")) {
                    revisaLiteral(ancho, cols[i], v.substring(1, v.length() - 1), errores);
                }
            }
        }
        // PROCEDURE nombre(p_a TIPO, p_b VARCHAR2) IS BEGIN ... UPDATE .. SET COL = p_b ...; y nombre(1, 'literal')
        Matcher pr = Pattern.compile("PROCEDURE\\s+(\\w+)\\s*\\(([^)]*)\\)\\s*IS\\b(.*?)\\bEND\\s*;", Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(t);
        while (pr.find()) {
            String[] params = pr.group(2).trim().split("\\s*,\\s*");
            for (int i = 0; i < params.length; i++) {
                String p = params[i].trim().split("\\s+")[0];
                Matcher dest = Pattern.compile("\\b([A-Za-z][A-Za-z0-9]{7})\\s*=\\s*" + Pattern.quote(p) + "\\b", Pattern.CASE_INSENSITIVE).matcher(pr.group(3));
                if (!dest.find()) {
                    continue;
                }
                Matcher llamada = Pattern.compile("(?<![\\w.])" + Pattern.quote(pr.group(1)) + "\\s*\\(", Pattern.CASE_INSENSITIVE).matcher(t);
                while (llamada.find()) {
                    if (t.substring(Math.max(0, llamada.start() - 10), llamada.start()).toUpperCase().contains("PROCEDURE")) {
                        continue;
                    }
                    List<String> args = valoresDesde(t, llamada.end(), true);
                    if (i < args.size() && args.get(i).length() >= 2 && args.get(i).startsWith("'") && args.get(i).endsWith("'")) {
                        revisaLiteral(ancho, dest.group(1), args.get(i).substring(1, args.get(i).length() - 1), errores);
                    }
                }
            }
        }
        return errores;
    }

    private static void revisaLiteral(java.util.Map<String, Integer> ancho, String columna, String literal, List<String> errores) {
        Integer n = ancho.get(columna.trim().toUpperCase());
        int largo = literal.replace("''", "'").length();
        if (n != null && largo > n.intValue()) {
            errores.add("el literal '" + literal + "' (" + largo + " caracteres) no cabe en " + columna.trim().toUpperCase() + " VARCHAR2(" + n + ")");
        }
    }

    /** Los valores separados por coma al nivel superior desde {@code desde}, hasta el parentesis que cierra (VALUES o llamada) o hasta FROM (SELECT). */
    private static List<String> valoresDesde(String t, int desde, boolean hastaParentesis) {
        List<String> r = new ArrayList<String>();
        StringBuilder actual = new StringBuilder();
        int nivel = 0;
        boolean cadena = false;
        for (int i = desde; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c == '\'') {
                cadena = !cadena;
            }
            if (!cadena) {
                if (c == '(') {
                    nivel++;
                } else if (c == ')') {
                    if (nivel == 0) {
                        break;
                    }
                    nivel--;
                } else if (c == ',' && nivel == 0) {
                    r.add(actual.toString().trim());
                    actual.setLength(0);
                    continue;
                } else if (c == ';' && nivel == 0) {
                    break;
                } else if (!hastaParentesis && nivel == 0 && Character.isWhitespace(c) && t.regionMatches(true, i, " FROM ", 0, 6)) {
                    break;
                } else if (!hastaParentesis && nivel == 0 && Character.isWhitespace(c) && t.regionMatches(true, i, "\nFROM ", 0, 6)) {
                    break;
                }
            }
            actual.append(c);
        }
        r.add(actual.toString().trim());
        return r;
    }

    private static boolean esComandoSqlPlus(String mayus) {
        return mayus.startsWith("SET ") || mayus.startsWith("DEFINE ") || mayus.startsWith("WHENEVER ") || mayus.startsWith("PROMPT") || mayus.startsWith("SPOOL")
            || mayus.startsWith("ACCEPT ") || mayus.equals("EXIT") || mayus.startsWith("UNDEFINE ");
    }

    private static void verificaSentencia(String s, int linea, Set<String> definidas, List<String> errores, boolean bloque) {
        String t = s.trim();
        String mayus = t.toUpperCase();
        if (!bloque && (mayus.startsWith("COMMIT") || mayus.startsWith("ROLLBACK"))) {
            errores.add("linea " + linea + ": " + (mayus.startsWith("COMMIT") ? "COMMIT" : "ROLLBACK") + " sin comentar (el COMMIT va a mano)");
        }
        if (!bloque && !t.endsWith(";")) {
            errores.add("linea " + linea + ": la sentencia no termina en punto y coma");
        }
        revisaSustituciones(t, definidas, linea, errores);
        int comillas = 0;
        for (char c : t.toCharArray()) {
            if (c == '\'') {
                comillas++;
            }
        }
        if (comillas % 2 != 0) {
            errores.add("linea " + linea + ": comillas simples sin cerrar");
        }
        String sinCadenas = t.replaceAll("'[^']*'", "");
        int nivel = 0;
        for (char c : sinCadenas.toCharArray()) {
            nivel += c == '(' ? 1 : c == ')' ? -1 : 0;
            if (nivel < 0) {
                break;
            }
        }
        if (nivel != 0) {
            errores.add("linea " + linea + ": parentesis sin cuadrar");
        }
    }

    private static void revisaSustituciones(String s, Set<String> definidas, int linea, List<String> errores) {
        Matcher m = Pattern.compile("(?<!&)&([A-Za-z_]\\w*)").matcher(s);
        while (m.find()) {
            if (!definidas.contains(m.group(1).toUpperCase())) {
                errores.add("linea " + linea + ": &" + m.group(1) + " sin DEFINE antes");
            }
        }
    }

    /** Quita el comentario de linea {@code --} que no este dentro de una cadena. */
    private static String quitaComentario(String l) {
        boolean cadena = false;
        for (int i = 0; i < l.length() - 1; i++) {
            char c = l.charAt(i);
            if (c == '\'') {
                cadena = !cadena;
            } else if (!cadena && c == '-' && l.charAt(i + 1) == '-') {
                return l.substring(0, i);
            }
        }
        return l;
    }

    private static String resumen(String s) {
        String t = s.trim().replaceAll("\\s+", " ");
        return t.length() > 80 ? t.substring(0, 80) + "..." : t;
    }
}
