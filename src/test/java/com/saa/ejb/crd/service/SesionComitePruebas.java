package com.saa.ejb.crd.service;

import java.time.LocalDate;

/** Pruebas de ReglaSesionComite (pura). Sin framework: sale con 1 si algo falla. */
public class SesionComitePruebas {

    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String nombre, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + nombre);
        }
    }

    private static com.saa.model.crd.AsistenteSesionComite asistente(String nombre, String cargo, String correo) {
        com.saa.model.crd.AsistenteSesionComite a = new com.saa.model.crd.AsistenteSesionComite();
        a.setNombre(nombre);
        a.setCargo(cargo);
        a.setCorreo(correo);
        return a;
    }

    public static void main(String[] args) {
        LocalDate f = LocalDate.of(2026, 12, 3);
        verifica("sesion valida", ReglaSesionComite.errorDeSesion("FCPC-CRE-ACT-COM-012-2026", f, 1L, "09:00", "11:30") == null);
        verifica("sin horas es valida", ReglaSesionComite.errorDeSesion("X-1", f, 2L, null, "") == null);
        verifica("sin numero", ReglaSesionComite.errorDeSesion("  ", f, 1L, null, null) != null);
        verifica("sin fecha", ReglaSesionComite.errorDeSesion("X-1", null, 1L, null, null) != null);
        verifica("tipo invalido", ReglaSesionComite.errorDeSesion("X-1", f, 3L, null, null) != null && ReglaSesionComite.errorDeSesion("X-1", f, null, null, null) != null);
        verifica("hora mal formada", ReglaSesionComite.errorDeSesion("X-1", f, 1L, "9:00", null) != null && ReglaSesionComite.errorDeSesion("X-1", f, 1L, null, "25:00") != null);
        verifica("fin antes que inicio", ReglaSesionComite.errorDeSesion("X-1", f, 1L, "11:00", "10:59") != null);
        verifica("fin igual a inicio vale", ReglaSesionComite.errorDeSesion("X-1", f, 1L, "11:00", "11:00") == null);
        StringBuilder largo = new StringBuilder();
        for (int i = 0; i < 61; i++) largo.append('A');
        verifica("numero de mas de 60", ReglaSesionComite.errorDeSesion(largo.toString(), f, 1L, null, null) != null);

        verifica("aprobado sin razon vale", ReglaSesionComite.errorDeResolucion(1L, null) == null);
        verifica("negado exige razon", ReglaSesionComite.errorDeResolucion(2L, " ") != null && ReglaSesionComite.errorDeResolucion(2L, "No cumple") == null);
        verifica("con condiciones exige condiciones", ReglaSesionComite.errorDeResolucion(3L, null) != null && ReglaSesionComite.errorDeResolucion(3L, "Garante") == null);
        verifica("resolucion fuera de rango", ReglaSesionComite.errorDeResolucion(0L, "x") != null && ReglaSesionComite.errorDeResolucion(4L, "x") != null && ReglaSesionComite.errorDeResolucion(null, "x") != null);

        verifica("nombres de resolucion", "APROBADO".equals(ReglaSesionComite.nombreResolucion(1L)) && "NEGADO".equals(ReglaSesionComite.nombreResolucion(2L))
                && "APROBADO CON CONDICIONES".equals(ReglaSesionComite.nombreResolucion(3L)) && "PENDIENTE".equals(ReglaSesionComite.nombreResolucion(null)));
        verifica("texto del acta en blanco si pendiente", "".equals(ReglaSesionComite.textoDeActa(null, "algo")));
        verifica("texto del acta con razon", "NEGADO: No cumple".equals(ReglaSesionComite.textoDeActa(2L, " No cumple ")));
        verifica("texto del acta aprobado sin razon", "APROBADO".equals(ReglaSesionComite.textoDeActa(1L, null)));
        verifica("tipo y estado", "ORDINARIA".equals(ReglaSesionComite.nombreTipo(1L)) && "EXTRAORDINARIA".equals(ReglaSesionComite.nombreTipo(2L))
                && "ABIERTA".equals(ReglaSesionComite.nombreEstado(1L)) && "CERRADA".equals(ReglaSesionComite.nombreEstado(2L)));

        verifica("cierre con pendientes", ReglaSesionComite.errorDeCierre(2) != null && ReglaSesionComite.errorDeCierre(0) == null);
        verifica("sesion cerrada no admite cambios", ReglaSesionComite.errorSiCerrada(2L) != null && ReglaSesionComite.errorSiCerrada(1L) == null && ReglaSesionComite.errorSiCerrada(null) == null);

        // 443: asistentes y compromisos (solo para el acta)
        verifica("asistentes nulos = sin cambios", ReglaSesionComite.errorDeAsistentes(null) == null);
        verifica("lista vacia vale (limpia los asistentes)", ReglaSesionComite.errorDeAsistentes(new java.util.ArrayList<com.saa.model.crd.AsistenteSesionComite>()) == null);
        verifica("asistente completo vale", ReglaSesionComite.errorDeAsistentes(java.util.Arrays.asList(asistente("Ana Prueba", "Presidenta", "ana.prueba@example.com"))) == null);
        verifica("cargo y correo son opcionales", ReglaSesionComite.errorDeAsistentes(java.util.Arrays.asList(asistente("Ana Prueba", null, null), asistente("Luis Prueba", " ", " "))) == null);
        verifica("nombre obligatorio", ReglaSesionComite.errorDeAsistentes(java.util.Arrays.asList(asistente("  ", "Presidenta", null))) != null
                && ReglaSesionComite.errorDeAsistentes(java.util.Arrays.asList(asistente(null, null, null))) != null);
        verifica("correo con formato invalido", ReglaSesionComite.errorDeAsistentes(java.util.Arrays.asList(asistente("Ana", null, "sin-arroba"))) != null
                && ReglaSesionComite.errorDeAsistentes(java.util.Arrays.asList(asistente("Ana", null, "a@b"))) != null
                && ReglaSesionComite.errorDeAsistentes(java.util.Arrays.asList(asistente("Ana", null, "a b@c.com"))) != null);
        java.util.List<com.saa.model.crd.AsistenteSesionComite> treinta = new java.util.ArrayList<com.saa.model.crd.AsistenteSesionComite>();
        for (int i = 1; i <= 30; i++) treinta.add(asistente("Asistente " + i, null, null));
        verifica("30 asistentes valen", ReglaSesionComite.errorDeAsistentes(treinta) == null);
        treinta.add(asistente("Uno mas", null, null));
        verifica("mas de 30 no", ReglaSesionComite.errorDeAsistentes(treinta) != null);
        verifica("el mensaje dice cual asistente falla", ReglaSesionComite.errorDeAsistentes(java.util.Arrays.asList(asistente("Ana", null, null), asistente("", null, null))).contains("asistente 2"));
        StringBuilder cmp = new StringBuilder();
        for (int i = 0; i < 4000; i++) cmp.append('c');
        verifica("compromisos hasta 4000", ReglaSesionComite.errorDeCompromisos(cmp.toString()) == null && ReglaSesionComite.errorDeCompromisos(null) == null);
        cmp.append('c');
        verifica("compromisos de mas de 4000 no", ReglaSesionComite.errorDeCompromisos(cmp.toString()) != null);

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
