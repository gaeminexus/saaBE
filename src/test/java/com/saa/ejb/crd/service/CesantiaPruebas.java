package com.saa.ejb.crd.service;

import java.time.LocalDate;

/** saa.crd.accionesCesante: pruebas puras de ReglaCesantia (sin framework; sale con 1 si algo falla). */
public class CesantiaPruebas {
    private static int pruebas = 0;
    private static int fallos = 0;

    private static void verifica(String n, boolean ok) {
        pruebas++;
        if (!ok) {
            fallos++;
            System.out.println("FALLA: " + n);
        }
    }

    private static final LocalDate HOY = LocalDate.of(2026, 11, 29);

    private static String pasar(long estado, LocalDate salida, boolean doc, int vigentes, boolean confirmar) {
        return ReglaCesantia.errorDePasarACesante(estado, salida, HOY, doc, vigentes, confirmar);
    }

    public static void main(String[] args) {
        System.clearProperty(ReglaCesantia.PROPIEDAD);
        verifica("apagada por defecto", !ReglaCesantia.activa());
        verifica("apagada: la accion responde ACCION_NO_HABILITADA", ReglaCesantia.errorSiApagada().startsWith("ACCION_NO_HABILITADA"));
        System.setProperty(ReglaCesantia.PROPIEDAD, "true");
        verifica("encendida: sin error", ReglaCesantia.activa() && ReglaCesantia.errorSiApagada() == null);
        System.clearProperty(ReglaCesantia.PROPIEDAD);
        verifica("la propiedad se llama saa.crd.accionesCesante", "saa.crd.accionesCesante".equals(ReglaCesantia.PROPIEDAD));

        // ---- pasar a cesante: orígenes
        verifica("desde ACTIVO (1): pasa", pasar(1, HOY, true, 0, false) == null);
        verifica("desde ACTIVO EN MORA (8): pasa", pasar(8, HOY, true, 0, false) == null);
        verifica("desde NUEVO (9): pasa", pasar(9, HOY, true, 0, false) == null);
        verifica("ya cesante (2): YA_CESANTE", pasar(2, HOY, true, 0, false).startsWith("YA_CESANTE"));
        for (long e : new long[] { 3, 4, 5, 6, 7 }) {
            verifica("desde " + e + " no se pasa a cesante", pasar(e, HOY, true, 0, false).startsWith("ESTADO_NO_PERMITE"));
        }
        // ---- fecha y documento
        verifica("sin fecha de salida: FECHA_INVALIDA", pasar(1, null, true, 0, false).startsWith("FECHA_INVALIDA"));
        verifica("fecha de salida futura: FECHA_INVALIDA", pasar(1, HOY.plusDays(1), true, 0, false).startsWith("FECHA_INVALIDA"));
        verifica("fecha de salida de hoy: pasa", pasar(1, HOY, true, 0, false) == null);
        verifica("sin documento: DOCUMENTO_OBLIGATORIO", pasar(1, HOY, false, 0, false).startsWith("DOCUMENTO_OBLIGATORIO"));
        // ---- préstamos vigentes: se advierte, no se bloquea
        verifica("con prestamos vigentes y sin confirmar: CONFIRMACION_REQUERIDA", pasar(1, HOY, true, 2, false).startsWith("CONFIRMACION_REQUERIDA"));
        verifica("el mensaje dice cuantos y que Petro deja de descontar", pasar(1, HOY, true, 2, false).contains("2 préstamo(s)") && pasar(1, HOY, true, 2, false).contains("Petro"));
        verifica("con prestamos vigentes y confirmado: pasa", pasar(1, HOY, true, 2, true) == null);
        verifica("sin prestamos no hace falta confirmar", pasar(1, HOY, true, 0, false) == null);

        // ---- reintegrar
        LocalDate salida = LocalDate.of(2026, 10, 1);
        verifica("reintegro desde CESANTE: pasa", ReglaCesantia.errorDeReintegro(2L, HOY, salida, HOY, "Reingreso a la filial", true) == null);
        for (long e : new long[] { 1, 3, 4, 5, 8, 9 }) {
            verifica("reintegro desde " + e + ": no", ReglaCesantia.errorDeReintegro(e, HOY, salida, HOY, "x", true).startsWith("ESTADO_NO_PERMITE"));
        }
        verifica("reingreso anterior a la salida: FECHA_INVALIDA", ReglaCesantia.errorDeReintegro(2L, salida.minusDays(1), salida, HOY, "x", true).startsWith("FECHA_INVALIDA"));
        verifica("reingreso futuro: FECHA_INVALIDA", ReglaCesantia.errorDeReintegro(2L, HOY.plusDays(1), salida, HOY, "x", true).startsWith("FECHA_INVALIDA"));
        verifica("reingreso sin fecha: FECHA_INVALIDA", ReglaCesantia.errorDeReintegro(2L, null, salida, HOY, "x", true).startsWith("FECHA_INVALIDA"));
        verifica("reingreso sin motivo: PARAMETRO_INVALIDO", ReglaCesantia.errorDeReintegro(2L, HOY, salida, HOY, " ", true).startsWith("PARAMETRO_INVALIDO"));
        verifica("reingreso sin documento: DOCUMENTO_OBLIGATORIO", ReglaCesantia.errorDeReintegro(2L, HOY, salida, HOY, "x", false).startsWith("DOCUMENTO_OBLIGATORIO"));
        verifica("sin fecha de salida guardada no se compara", ReglaCesantia.errorDeReintegro(2L, HOY, null, HOY, "x", true) == null);
        verifica("sin cuotas en mora vuelve a ACTIVO (1)", ReglaCesantia.estadoAlReintegrar(0) == 1L);
        verifica("con cuotas en mora vuelve a ACTIVO EN MORA (8)", ReglaCesantia.estadoAlReintegrar(3) == 8L);

        // ---- el dato anterior no se pierde
        String texto = ReglaCesantia.motivoDespuesDeReintegro(salida, "Renuncia", HOY, "Volvio a la filial");
        verifica("el motivo conserva la fecha y el motivo de la salida anterior",
            texto.contains("Salida anterior: 2026-10-01") && texto.contains("Renuncia") && texto.contains("reintegrado el 2026-11-29") && texto.contains("Volvio a la filial"));
        verifica("sin fecha ni motivo anteriores no revienta", ReglaCesantia.motivoDespuesDeReintegro(null, null, HOY, "x").contains("sin fecha"));

        // ---- documento
        verifica("PDF", "application/pdf".equals(ReglaCesantia.mimeDe("acta.PDF")));
        verifica("JPG y JPEG", "image/jpeg".equals(ReglaCesantia.mimeDe("a.jpg")) && "image/jpeg".equals(ReglaCesantia.mimeDe("a.jpeg")));
        verifica("PNG", "image/png".equals(ReglaCesantia.mimeDe("a.png")));
        verifica("otras extensiones no", ReglaCesantia.mimeDe("a.exe") == null && ReglaCesantia.mimeDe(null) == null);
        verifica("los tipos de adjunto se llaman como los crea la semilla 430",
            "DOCUMENTO DE CESANTIA".equals(ReglaCesantia.ADJUNTO_CESANTIA) && "DOCUMENTO DE REINGRESO".equals(ReglaCesantia.ADJUNTO_REINGRESO));

        System.out.println(pruebas + " verificaciones, " + fallos + " fallos");
        if (fallos > 0) {
            System.exit(1);
        }
    }
}
