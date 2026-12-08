package com.saa.ejb.rpr.util;

/**
 * Tildes: pruebas sin framework del armado del TRANSLATE de las G en ASCII: las dos listas (misma longitud, cada letra a su ASCII), el UNISTR, el
 * UPDATE y la propiedad. El UPDATE contra la base lo prueba el lider en su copia. Correr: {@code sh tools/pruebas/correr-pruebas-tildes.sh}.
 */
public class TransliteracionAsciiPruebas {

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

    private static boolean esAscii(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) < ' ' || s.charAt(i) > '~') return false;
        }
        return true;
    }

    public static void main(String[] args) {
        System.out.println("(a) las listas");
        String desde = TransliteracionAscii.listaDesde(), hasta = TransliteracionAscii.listaHasta();
        verifica("misma longitud (TRANSLATE traduce por posicion)", desde.length() == hasta.length() && desde.length() == 44);
        verifica("la lista de destino es toda ASCII", esAscii(hasta));
        verifica("la lista de origen no tiene repetidos", desde.chars().distinct().count() == desde.length());
        verifica("ninguna letra de origen es ASCII", desde.chars().noneMatch(c -> c < 128));

        System.out.println("(b) lo que traduce");
        verifica("MUÑOZ -> MUNOZ", "MUNOZ".equals(TransliteracionAscii.transliterar("MUÑOZ")));
        verifica("muñoz -> munoz", "munoz".equals(TransliteracionAscii.transliterar("muñoz")));
        verifica("ÁÀÄÂ -> AAAA", "AAAA".equals(TransliteracionAscii.transliterar("ÁÀÄÂ")));
        verifica("ÉÈËÊ -> EEEE", "EEEE".equals(TransliteracionAscii.transliterar("ÉÈËÊ")));
        verifica("ÍÌÏÎ -> IIII", "IIII".equals(TransliteracionAscii.transliterar("ÍÌÏÎ")));
        verifica("ÓÒÖÔ -> OOOO", "OOOO".equals(TransliteracionAscii.transliterar("ÓÒÖÔ")));
        verifica("ÚÙÜÛ -> UUUU", "UUUU".equals(TransliteracionAscii.transliterar("ÚÙÜÛ")));
        verifica("Ç -> C y ç -> c", "Cc".equals(TransliteracionAscii.transliterar("Çç")));
        verifica("minusculas: áéíóú -> aeiou", "aeiou".equals(TransliteracionAscii.transliterar("áéíóú")));
        verifica("minusculas: àèìòù äëïöü âêîôû -> aeiou aeiou aeiou", "aeiou aeiou aeiou".equals(TransliteracionAscii.transliterar(
                "àèìòù äëïöü âêîôû")));
        verifica("un nombre completo: MARÍA JOSÉ NÚÑEZ PEÑA -> MARIA JOSE NUNEZ PENA",
                "MARIA JOSE NUNEZ PENA".equals(TransliteracionAscii.transliterar("MARÍA JOSÉ NÚÑEZ PEÑA")));
        verifica("lo ASCII queda igual (puntuacion, digitos, espacios)", "AV. 10 DE AGOSTO #1-23".equals(TransliteracionAscii.transliterar("AV. 10 DE AGOSTO #1-23")));
        verifica("nulo queda nulo", TransliteracionAscii.transliterar(null) == null);

        System.out.println("(c) lo que NO traduce queda (lo marca la regla ASCII)");
        verifica("º queda", "Nº 5".equals(TransliteracionAscii.transliterar("Nº 5")));
        verifica("´ queda", "O´NEIL".equals(TransliteracionAscii.transliterar("O´NEIL")));
        verifica("el caracter de reemplazo U+FFFD queda", "MU�OZ".equals(TransliteracionAscii.transliterar("MU�OZ")));
        verifica("la ß queda", "STRAßE".equals(TransliteracionAscii.transliterar("STRAßE")));
        verifica("lo que queda sigue siendo no ASCII (para que la regla lo vea)", !esAscii(TransliteracionAscii.transliterar("Nº 5")));

        System.out.println("(d) UNISTR");
        verifica("UNISTR de Ñ y n", "UNISTR('\\00D1\\006E')".equals(TransliteracionAscii.unistr("Ñn")));
        String u = TransliteracionAscii.unistr(TransliteracionAscii.listaDesde());
        verifica("el UNISTR de la lista es ASCII (no depende de la codificacion del cliente)", esAscii(u));
        verifica("empieza por Á (00C1), À (00C0), Ä (00C4), Â (00C2)", u.startsWith("UNISTR('\\00C1\\00C0\\00C4\\00C2"));
        verifica("termina en ç (00E7)", u.endsWith("\\00E7')"));

        System.out.println("(e) el UPDATE");
        String sql = TransliteracionAscii.sqlActualizar("CG41", "CG41NMBR");
        verifica("actualiza la tabla y la columna dadas", sql.startsWith("UPDATE RPR.CG41 SET CG41NMBR = TRANSLATE(CG41NMBR, UNISTR("));
        verifica("limitado a la ejecucion (CG41EJRD = ?)", sql.contains(" WHERE CG41EJRD = ? "));
        verifica("y a las filas con caracteres no ASCII (CondicionAscii)", sql.contains(CondicionAscii.fueraDeAscii("CG41NMBR")));
        verifica("sin '[^ -~]' ni rango de regex (ORA-12728 con NLS_SORT=SPANISH)", !sql.contains("[^ -~]")
                && !sql.replace("[[:cntrl:]]", "").matches("(?s).*\\[[^\\]]*-[^\\]]*\\].*"));
        verifica("con ASCIISTR y [[:cntrl:]]", sql.contains("ASCIISTR(") && sql.contains("[[:cntrl:]]"));
        verifica("las dos listas van con UNISTR", sql.indexOf("UNISTR(") >= 0 && sql.lastIndexOf("UNISTR(") > sql.indexOf("UNISTR("));
        verifica("el SQL entero es ASCII", esAscii(sql));

        System.out.println("(f) tipos y columnas");
        verifica("G40 a G51 son tipos G", TransliteracionAscii.esTipoG("G40") && TransliteracionAscii.esTipoG("G51"));
        verifica("CJBM, CCPM, nulo y G4 no son tipos G", !TransliteracionAscii.esTipoG("CJBM") && !TransliteracionAscii.esTipoG("CCPM")
                && !TransliteracionAscii.esTipoG(null) && !TransliteracionAscii.esTipoG("G4"));
        verifica("VARCHAR2 y CHAR son texto; NUMBER, DATE y CLOB no", TransliteracionAscii.esColumnaTexto("VARCHAR2") && TransliteracionAscii.esColumnaTexto("CHAR")
                && !TransliteracionAscii.esColumnaTexto("NUMBER") && !TransliteracionAscii.esColumnaTexto("DATE") && !TransliteracionAscii.esColumnaTexto("CLOB"));
        verifica("identificador seguro: CG41NMBR si; con comillas, espacio o minusculas no", TransliteracionAscii.esIdentificadorSeguro("CG41NMBR")
                && !TransliteracionAscii.esIdentificadorSeguro("A\"B") && !TransliteracionAscii.esIdentificadorSeguro("A B") && !TransliteracionAscii.esIdentificadorSeguro("a"));

        System.out.println("(g) la propiedad: apagada por defecto");
        String antes = System.getProperty(TransliteracionAscii.PROPIEDAD);
        try {
            verifica("el nombre", "saa.rpr.gTransliterarAscii".equals(TransliteracionAscii.PROPIEDAD));
            System.clearProperty(TransliteracionAscii.PROPIEDAD);
            verifica("sin propiedad: false", !TransliteracionAscii.activa());
            System.setProperty(TransliteracionAscii.PROPIEDAD, "true");
            verifica("true: encendida", TransliteracionAscii.activa());
            System.setProperty(TransliteracionAscii.PROPIEDAD, "basura");
            verifica("un valor que no es booleano: apagada", !TransliteracionAscii.activa());
        } finally {
            if (antes != null) System.setProperty(TransliteracionAscii.PROPIEDAD, antes); else System.clearProperty(TransliteracionAscii.PROPIEDAD);
        }

        System.out.println();
        System.out.println("Pruebas: " + pruebas + ", fallos: " + fallos);
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
