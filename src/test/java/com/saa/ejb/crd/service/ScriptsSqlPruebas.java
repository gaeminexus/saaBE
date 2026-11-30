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
 * Sintaxis BASICA de los scripts SQL 427 a 438, sin Oracle. No reemplaza correrlos en la copia: solo atrapa lo burdo. Por cada script presente en el directorio:
 * cada sentencia termina en {@code ;} y cada bloque PL/SQL (DECLARE o BEGIN) en una linea {@code /}; ninguna sentencia es un COMMIT o un ROLLBACK suelto (el COMMIT va a mano y
 * comentado); toda variable de sustitucion {@code &NOMBRE} tiene su DEFINE antes; los parentesis y las comillas simples cuadran dentro de cada sentencia.
 * Uso: {@code java ScriptsSqlPruebas [directorio]} (por defecto docs/logica-negocio/crd/sql). Un script que no esta en este arbol no se revisa y no falla.
 */
public class ScriptsSqlPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;
    private static final int DESDE = 427;
    private static final int HASTA = 438;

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
