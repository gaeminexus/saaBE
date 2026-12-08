package com.saa.ejb.rpr.util;

import java.nio.charset.StandardCharsets;

/**
 * Textos libres que se guardan en columnas VARCHAR2 medidas en BYTES (EJRCOBSR de 500, EJRDNVDD de 1000...). Cortar por CARACTERES no alcanza:
 * un texto con tildes ocupa más bytes que caracteres y Oracle rechaza el INSERT con ORA-12899 aunque el texto "mida" menos del límite.
 */
public final class TextoBytes {

    private static final String PUNTOS = "...";

    private TextoBytes() {
    }

    /** Los bytes que ocupa el texto en UTF-8 (cero si es nulo). */
    public static int bytesUtf8(String texto) {
        return texto == null ? 0 : texto.getBytes(StandardCharsets.UTF_8).length;
    }

    /**
     * Trunca {@code texto} para que ocupe como máximo {@code maxBytes} bytes en UTF-8, SIN cortar un carácter multibyte por la mitad (ni un par
     * sustituto), y deja el corte visible: si hubo que cortar, termina en «...». Nulo o que ya cabe se devuelve tal cual.
     *
     * @param maxBytes tope en bytes (incluidos los tres puntos), al menos 3
     */
    public static String truncarBytes(String texto, int maxBytes) {
        if (texto == null || bytesUtf8(texto) <= maxBytes) {
            return texto;
        }
        int presupuesto = Math.max(0, maxBytes - PUNTOS.length());
        StringBuilder sb = new StringBuilder();
        int usados = 0;
        int i = 0;
        while (i < texto.length()) {
            int cp = texto.codePointAt(i);
            int n = tamanoUtf8(cp);
            if (usados + n > presupuesto) {
                break;
            }
            sb.appendCodePoint(cp);
            usados += n;
            i += Character.charCount(cp);
        }
        return sb.append(PUNTOS).toString();
    }

    /**
     * Como {@link #truncarBytes} pero SIN «...»: para nombres y apellidos (un nombre cortado con puntos parece un error) y para identificadores.
     * Trunca para que ocupe como maximo {@code maxBytes} bytes en UTF-8, sin cortar un caracter multibyte ni un par sustituto. Nulo o que ya cabe
     * se devuelve tal cual.
     */
    public static String truncarBytesSinSufijo(String texto, int maxBytes) {
        if (texto == null || bytesUtf8(texto) <= maxBytes) {
            return texto;
        }
        StringBuilder sb = new StringBuilder();
        int usados = 0;
        int i = 0;
        while (i < texto.length()) {
            int cp = texto.codePointAt(i);
            int n = tamanoUtf8(cp);
            if (usados + n > maxBytes) {
                break;
            }
            sb.appendCodePoint(cp);
            usados += n;
            i += Character.charCount(cp);
        }
        return sb.toString();
    }

    private static int tamanoUtf8(int codePoint) {
        if (codePoint < 0x80) return 1;
        if (codePoint < 0x800) return 2;
        if (codePoint < 0x10000) return 3;
        return 4;
    }
}
