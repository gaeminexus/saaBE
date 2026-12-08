package com.saa.ejb.crd.service;

import com.saa.ejb.rhh.util.ObservacionNomina;
import com.saa.ejb.rpr.util.TextoBytes;

/** R1130e: tope de 500 BYTES de las observaciones de nomina (sin framework; sale con 1 si algo falla). */
public class R1130ePruebas {
    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String n, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + n);
        }
    }

    public static void main(String[] args) {
        StringBuilder sb = new StringBuilder("Motivo: ");
        while (sb.length() < 480) {
            sb.append("aprobación según resolución ");
        }
        String largo = sb.toString();
        verifica("el texto de prueba pesa mas de 500 bytes", TextoBytes.bytesUtf8(largo) > 500 && largo.length() < 500 + 200);
        String ajustado = ObservacionNomina.ajustar("Excluido por usuario: " + largo);
        verifica("con tildes cabe en 500 bytes", TextoBytes.bytesUtf8(ajustado) <= 500);
        verifica("y queda marcado el corte", ajustado.endsWith("..."));
        verifica("no corta una tilde por la mitad", !ajustado.contains("�") && ajustado.equals(new String(ajustado.getBytes(java.nio.charset.StandardCharsets.UTF_8), java.nio.charset.StandardCharsets.UTF_8)));
        verifica("un texto corto queda igual", "Excluido por u: corto".equals(ObservacionNomina.ajustar("Excluido por u: corto")));
        verifica("nulo queda nulo", ObservacionNomina.ajustar(null) == null);
        StringBuilder exacto = new StringBuilder();
        while (exacto.length() < 500) {
            exacto.append('a');
        }
        verifica("500 bytes exactos no se tocan", exacto.toString().equals(ObservacionNomina.ajustar(exacto.toString())));
        verifica("501 bytes se ajustan", TextoBytes.bytesUtf8(ObservacionNomina.ajustar(exacto + "a")) <= 500);

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
