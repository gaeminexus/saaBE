package com.saa.ejb.rpr.util;

/**
 * Tildes (28-nov-2026): las G se escriben en ASCII (la Superintendencia lo exige), pero los datos del SAA guardan la ortografía correcta
 * (MUÑOZ). Esta clase pura arma el {@code UPDATE ... TRANSLATE} que, SOLO sobre las filas CGxx de una ejecución, deja MUNOZ. Las listas se
 * escriben con {@code UNISTR} para no depender de la codificación del cliente ni del archivo fuente. Lo que no está en la lista (º, ´, el
 * carácter de reemplazo...) QUEDA y lo marca la regla ASCII de N-11: no se borra en silencio. Los datos de origen no se tocan.
 *
 * <p>Detrás de la propiedad {@code saa.rpr.gTransliterarAscii}, FALSE por defecto (condición del integrador: todo lo nuevo apagado hasta su
 * prueba; se enciende en el pase junto con {@code saa.rpr.gSoloAscii=true}).</p>
 */
public final class TransliteracionAscii {

    /** Propiedad de sistema; apagada por defecto. */
    public static final String PROPIEDAD = "saa.rpr.gTransliterarAscii";

    /** Letras con tilde, diéresis, tilde circunflejo, grave, Ñ y Ç (mayúsculas y minúsculas), en este orden. */
    private static final String DESDE =
            "ÁÀÄÂ" + "ÉÈËÊ" + "ÍÌÏÎ" + "ÓÒÖÔ"
            + "ÚÙÜÛ" + "Ñ" + "Ç"
            + "áàäâ" + "éèëê" + "íìïî" + "óòöô"
            + "úùüû" + "ñ" + "ç";

    /** La letra ASCII de cada carácter de {@link #DESDE}, uno a uno (TRANSLATE traduce por posición). */
    private static final String HASTA =
            "AAAA" + "EEEE" + "IIII" + "OOOO" + "UUUU" + "N" + "C"
            + "aaaa" + "eeee" + "iiii" + "oooo" + "uuuu" + "n" + "c";

    private TransliteracionAscii() {
    }

    /** {@code true} si {@link #PROPIEDAD} está encendida. */
    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    /** Los caracteres a reemplazar. */
    public static String listaDesde() {
        return DESDE;
    }

    /** Los caracteres que los reemplazan, uno por uno (misma longitud que {@link #listaDesde()}). */
    public static String listaHasta() {
        return HASTA;
    }

    /** {@code UNISTR('\00C1\00C0...')}: cada carácter como su escape hexadecimal de cuatro dígitos. */
    public static String unistr(String texto) {
        StringBuilder sb = new StringBuilder("UNISTR('");
        for (int i = 0; i < texto.length(); i++) {
            sb.append(String.format("\\%04X", (int) texto.charAt(i)));
        }
        return sb.append("')").toString();
    }

    /** Un tipo de reporte G (G40 a G51): el único que tiene una tabla CGxx con su columna de ejecución. */
    public static boolean esTipoG(String tipoReporte) {
        return tipoReporte != null && tipoReporte.matches("G\\d{2}");
    }

    /** Las columnas de texto: VARCHAR2 y CHAR (de ALL_TAB_COLUMNS.DATA_TYPE). */
    public static boolean esColumnaTexto(String dataType) {
        return "VARCHAR2".equals(dataType) || "CHAR".equals(dataType);
    }

    /** Un identificador de Oracle sin nada raro (mayúsculas, dígitos y guion bajo): lo único que se concatena en el SQL. */
    public static boolean esIdentificadorSeguro(String nombre) {
        return nombre != null && nombre.matches("[A-Z0-9_]+");
    }

    /**
     * El {@code UPDATE} de una columna: solo las filas de la ejecución ({@code <tabla>EJRD = ?}) y solo las que tienen algún carácter fuera del
     * ASCII imprimible ({@link CondicionAscii#fueraDeAscii}: ASCIISTR y {@code [[:cntrl:]]}, sin rango de regex, que da ORA-12728 con NLS_SORT=SPANISH).
     * El parámetro es el código del detalle de ejecución (EJRD).
     */
    public static String sqlActualizar(String tabla, String columna) {
        return "UPDATE RPR." + tabla + " SET " + columna + " = TRANSLATE(" + columna + ", " + unistr(DESDE) + ", " + unistr(HASTA) + ")"
                + " WHERE " + tabla + "EJRD = ? AND " + CondicionAscii.fueraDeAscii(columna);
    }

    /** El equivalente en Java de {@code TRANSLATE(texto, DESDE, HASTA)}: lo usan las pruebas para comprobar las listas. */
    public static String transliterar(String texto) {
        if (texto == null) {
            return null;
        }
        StringBuilder sb = new StringBuilder(texto.length());
        for (int i = 0; i < texto.length(); i++) {
            char c = texto.charAt(i);
            int k = DESDE.indexOf(c);
            sb.append(k >= 0 ? HASTA.charAt(k) : c);
        }
        return sb.toString();
    }
}
