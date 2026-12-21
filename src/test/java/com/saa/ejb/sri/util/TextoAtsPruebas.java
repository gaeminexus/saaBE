package com.saa.ejb.sri.util;

/** Pruebas puras de las reglas de texto del ATS. Sin framework: sale con 1 si algo falla. */
public class TextoAtsPruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static void igual(String nombre, String esperado, String real) {
        verifica(nombre + " (esperado=" + esperado + ", real=" + real + ")",
                esperado == null ? real == null : esperado.equals(real));
    }

    public static void main(String[] args) {
        igual("punto", "FOTON MOTOR INTERNACIONAL CO LTD",
                TextoAts.normalizarDenominacion("FOTON MOTOR INTERNACIONAL CO.LTD"));
        igual("tildes, ñ y signos", "Compania Nandu Cia S A",
                TextoAts.normalizarDenominacion("Compañía Ñandú & Cía. S.A."));
        igual("espacios y guiones", "A B", TextoAts.normalizarDenominacion("  A--B  "));
        igual("solo signos", null, TextoAts.normalizarDenominacion("..."));
        igual("vacío", null, TextoAts.normalizarDenominacion(""));
        igual("null", null, TextoAts.normalizarDenominacion(null));
        igual("ya válido no cambia", "Empresa Uno 2", TextoAts.normalizarDenominacion("Empresa Uno 2"));
        igual("mayúsculas sin tocar", "aBc DEF", TextoAts.normalizarDenominacion("aBc  DEF"));
        StringBuilder largo = new StringBuilder();
        for (int i = 0; i < 600; i++) {
            largo.append('A');
        }
        String r = TextoAts.normalizarDenominacion(largo.toString());
        verifica("600 caracteres se truncan a 500", r != null && r.length() == 500);
        StringBuilder palabras = new StringBuilder();
        for (int i = 0; i < 300; i++) {
            palabras.append("AB ");
        }
        r = TextoAts.normalizarDenominacion(palabras.toString());
        verifica("truncado sin espacio final", r != null && r.length() <= 500 && !r.endsWith(" "));

        verifica("15 dígitos inválida", !TextoAts.identificacionValida("110000010458755"));
        verifica("RUC de 13 válida", TextoAts.identificacionValida("1790012345001"));
        verifica("AB inválida", !TextoAts.identificacionValida("AB"));
        verifica("12-34 inválida", !TextoAts.identificacionValida("12-34"));
        verifica("X1234567 válida", TextoAts.identificacionValida("X1234567"));
        verifica("null inválida", !TextoAts.identificacionValida(null));
        verifica("vacía inválida", !TextoAts.identificacionValida(""));
        verifica("con espacios alrededor se recorta", TextoAts.identificacionValida("  1790012345001 "));
        verifica("3 caracteres válida", TextoAts.identificacionValida("ABC"));
        verifica("14 caracteres inválida", !TextoAts.identificacionValida("12345678901234"));

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        System.exit(fallos == 0 ? 0 : 1);
    }
}
