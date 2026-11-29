package com.saa.ejb.rpr.util;

import java.nio.charset.StandardCharsets;

/** Lote 56: el texto de EJCC.EJCCOBSR (500 bytes) y de ASNT.ASNTOBSR (2000) se trunca por bytes UTF-8 con «…». Pruebas puras: sale con codigo 1 si falla. */
public class TextoBytesEjccPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
        }
        System.out.println((ok ? "  ok: " : "  FALLA: ") + nombre);
    }

    private static int bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8).length;
    }

    public static void main(String[] args) {
        StringBuilder largo = new StringBuilder("CCPM: ERROR - ");
        for (int i = 0; i < 400; i++) {
            largo.append("á");
        }
        String r = TextoBytes.truncarBytes(largo.toString(), 490);
        verifica("con tildes largas: dentro de 490 bytes", bytes(r) <= 490);
        verifica("termina en puntos suspensivos", r.endsWith("…") || r.endsWith("..."));
        verifica("no parte un caracter de 2 bytes (se decodifica sin reemplazo)", !new String(r.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8).contains("�"));
        verifica("490 caracteres de 1 byte pasan sin cambio", TextoBytes.truncarBytes("a".repeat(490), 490).equals("a".repeat(490)));
        verifica("texto corto no cambia", "Generación automática de reportes CPRM, CJBM y CCPM".equals(TextoBytes.truncarBytes("Generación automática de reportes CPRM, CJBM y CCPM", 490)));
        verifica("null pasa", TextoBytes.truncarBytes(null, 490) == null);
        verifica("1990 para asientos: 2100 bytes quedan dentro", bytes(TextoBytes.truncarBytes("é".repeat(1050), 1990)) <= 1990);
        System.out.println();
        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
